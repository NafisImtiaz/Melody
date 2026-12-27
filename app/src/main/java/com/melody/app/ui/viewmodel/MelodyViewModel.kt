package com.melody.app.ui.viewmodel

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbManager
import android.media.AudioFormat
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import com.google.common.util.concurrent.ListenableFuture
import com.melody.app.BuildConfig
import com.melody.app.audio.ActiveOutputDevice
import com.melody.app.audio.AudioFocusMode
import com.melody.app.audio.AudioInspectionLogic
import com.melody.app.audio.AudioInspectionState
import com.melody.app.audio.AudioStreamTelemetry
import com.melody.app.audio.AudiophileDspProcessor
import com.melody.app.audio.BitPerfectOutputMode
import com.melody.app.audio.DefaultSleepTimerOption
import com.melody.app.audio.DirectUsbVolumeController
import com.melody.app.audio.DirectUsbVolumeMath
import com.melody.app.audio.DirectUsbVolumeMode
import com.melody.app.audio.DirectUsbVolumeState
import com.melody.app.audio.DsdConversionQuality
import com.melody.app.audio.DsdOutputMode
import com.melody.app.audio.DsdTargetPcmRate
import com.melody.app.audio.DspConfig
import com.melody.app.audio.EqBandConfig
import com.melody.app.audio.EqFilterType
import com.melody.app.audio.EqMode
import com.melody.app.audio.HeadsetButtonBehavior
import com.melody.app.audio.MelodyPlaybackService
import com.melody.app.audio.NotificationActionStyle
import com.melody.app.audio.PlaybackSettingsManager
import com.melody.app.audio.ReplayGainMode
import com.melody.app.audio.TrackTapBehavior
import com.melody.app.audio.UsbDacManager
import com.melody.app.audio.UsbInspectionTelemetry
import com.melody.app.data.AppUpdateManager
import com.melody.app.data.AppUpdatePolicy
import com.melody.app.data.FetchReleaseResult
import com.melody.app.data.GitHubRateLimitException
import com.melody.app.data.LibraryRepository
import com.melody.app.data.ReleaseInfo
import com.melody.app.data.parser.EqTextSerializer
import com.melody.app.data.parser.ParametricEqPreset
import com.melody.app.data.parser.M3uSerializer
import com.melody.app.data.scanner.AlbumArtPriority
import com.melody.app.ui.screens.AlbumSortOption
import com.melody.app.ui.screens.ArtistSortOption
import com.melody.app.ui.screens.GenreSortOption
import com.melody.app.ui.screens.LibraryDerivedState
import com.melody.app.ui.screens.PlaylistSortOption
import com.melody.app.ui.screens.TrackSortOption
import com.melody.app.ui.screens.buildArtistArtUris
import com.melody.app.ui.screens.buildFolderRowModels
import com.melody.app.ui.screens.buildGenreArtUris
import com.melody.app.ui.screens.buildGroupedRows
import com.melody.app.ui.screens.buildSectionHeaderIndexMap
import com.melody.app.ui.screens.sortAlbums
import com.melody.app.ui.screens.sortArtists
import com.melody.app.ui.screens.sortGenres
import com.melody.app.ui.screens.sortPlaylists
import com.melody.app.ui.screens.sortTracks
import com.melody.app.data.db.AlbumSummary
import com.melody.app.data.db.ArtistSummary
import com.melody.app.data.db.EqPresetEntity
import com.melody.app.data.db.ExcludedFolderEntity
import com.melody.app.data.db.GenreSummary
import com.melody.app.data.db.PlaylistEntity
import com.melody.app.data.db.SafFolderEntity
import com.melody.app.data.db.TrackEntity
import com.melody.app.data.parser.EmbeddedLyricsExtractor
import com.melody.app.data.parser.ExtractedLyrics
import com.melody.app.data.parser.LrcLine
import com.melody.app.data.parser.LrcParser
import com.melody.app.ui.metro.MetroAccent
import com.melody.app.ui.metro.normalizeHexColor
import com.melody.app.ui.metro.parseHexColor
import com.melody.app.ui.metro.MetroAnimationType
import com.melody.app.ui.metro.MetroStartupTab
import com.melody.app.ui.metro.MetroThemeMode
import com.melody.app.ui.metro.NowPlayingControlStyle
import com.melody.app.ui.metro.Wp10ButtonPlacement
import com.melody.app.ui.metro.extractAlbumAccentColor
import com.melody.app.widget.MelodyWidgetRenderer
import com.melody.app.widget.MelodyWidgetStateStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject

private val Context.playbackDataStore by preferencesDataStore(name = "playback_prefs")
private val KEY_LAST_TRACK_URI = stringPreferencesKey("last_track_uri")
private val KEY_LAST_POSITION_MS = longPreferencesKey("last_position_ms")
private val KEY_LAST_QUEUE_URIS = stringPreferencesKey("last_queue_uris")
private val KEY_MIN_TRACK_DURATION_SEC = intPreferencesKey("min_track_duration_sec")
private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
private val KEY_ACCENT = stringPreferencesKey("accent")
private val KEY_CUSTOM_ACCENT_HEX = stringPreferencesKey("custom_accent_hex")
private val KEY_SAVED_CUSTOM_ACCENTS = stringPreferencesKey("saved_custom_accents")
private val KEY_AMOLED_PURE_BLACK = booleanPreferencesKey("amoled_pure_black")
private val KEY_ALBUM_GRADIENT = booleanPreferencesKey("album_gradient_enabled")
private val KEY_ARTIST_WATERMARK = booleanPreferencesKey("artist_watermark_enabled")
private val KEY_ANIMATIONS_ENABLED = booleanPreferencesKey("animations_enabled")
private val KEY_ANIMATION_TYPE = stringPreferencesKey("animation_type")
private val KEY_STARTUP_TAB = stringPreferencesKey("startup_tab")
private val KEY_NOW_PLAYING_CONTROL_STYLE = stringPreferencesKey("now_playing_control_style")
private val KEY_WP10_BUTTON_PLACEMENT = stringPreferencesKey("wp10_button_placement")
private val KEY_SHOW_AUDIO_BADGE = booleanPreferencesKey("show_audio_quality_badge")
private val KEY_KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
private val KEY_BIT_PERFECT_MODE = booleanPreferencesKey("bit_perfect_mode")
private val KEY_DIRECT_USB_DRIVER = booleanPreferencesKey("direct_usb_driver_enabled")
private val KEY_DIRECT_USB_VOLUME_PERCENT = intPreferencesKey("direct_usb_volume_percent")
private val KEY_EQ_ENABLED = booleanPreferencesKey("eq_enabled")
private val KEY_EQ_BANDS_JSON = stringPreferencesKey("eq_bands_serialized")
private val KEY_EQ_PREAMP_DB = floatPreferencesKey("eq_preamp_db")
private val KEY_EQ_AUTO_PREAMP = booleanPreferencesKey("eq_auto_preamp")
private val KEY_ACTIVE_EQ_PRESET = stringPreferencesKey("active_eq_preset_name")
private val KEY_EQ_MODE = stringPreferencesKey("eq_mode")
private val KEY_PEQ_BANDS_JSON = stringPreferencesKey("peq_bands_json")
private val KEY_PEQ_PREAMP_DB = floatPreferencesKey("peq_preamp_db")
private val KEY_PEQ_ACTIVE_PRESET = stringPreferencesKey("peq_active_preset")
private val KEY_PEQ_SAVED_PRESETS_JSON = stringPreferencesKey("peq_saved_presets_json")
private val KEY_CROSSFEED_ENABLED = booleanPreferencesKey("crossfeed_enabled")
private val KEY_CROSSFEED_LEVEL = floatPreferencesKey("crossfeed_level")
private val KEY_STEREO_BALANCE = floatPreferencesKey("stereo_balance")
private val KEY_MONO_DOWNMIX = booleanPreferencesKey("mono_downmix_enabled")
private val KEY_SOFT_LIMITER_ENABLED = booleanPreferencesKey("soft_limiter_enabled")
private val KEY_RENEGOTIATE_ON_DAC_CONNECT = booleanPreferencesKey("renegotiate_on_dac_connect")
private val KEY_GAPLESS_PLAYBACK = booleanPreferencesKey("gapless_playback")
private val KEY_REPLAY_GAIN_MODE = stringPreferencesKey("replay_gain_mode")
private val KEY_REPLAY_GAIN_PREAMP = floatPreferencesKey("replay_gain_preamp_db")
private val KEY_CROSSFADE_SEC = intPreferencesKey("crossfade_sec")
private val KEY_AUDIO_FOCUS_MODE = stringPreferencesKey("audio_focus_mode")
private val KEY_DSD_QUALITY = stringPreferencesKey("dsd_conversion_quality")
private val KEY_DSD_TARGET_RATE = stringPreferencesKey("dsd_target_pcm_rate")
private val KEY_DSD_OUTPUT_MODE = stringPreferencesKey("dsd_output_mode")
private val KEY_RESUME_ON_LAUNCH = booleanPreferencesKey("resume_on_launch")
private val KEY_PAUSE_ON_DISCONNECT = booleanPreferencesKey("pause_on_disconnect")
private val KEY_AUTO_PLAY_ON_CONNECT = booleanPreferencesKey("auto_play_on_connect")
private val KEY_SWIPE_MINI_PLAYER = booleanPreferencesKey("swipe_mini_player_to_skip")
private val KEY_NOW_PLAYING_ARTWORK_GESTURES = booleanPreferencesKey("now_playing_artwork_gestures")
private val KEY_HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
private val KEY_HEADSET_BUTTON_BEHAVIOR = stringPreferencesKey("headset_button_behavior")
private val KEY_NOTIFICATION_ACTION_STYLE = stringPreferencesKey("notification_action_style")
private val KEY_DEFAULT_SLEEP_TIMER = stringPreferencesKey("default_sleep_timer")
private val KEY_FADE_OUT_ON_SLEEP_TIMER = booleanPreferencesKey("fade_out_on_sleep_timer")
private val KEY_SLEEP_TIMER_FINISH_CURRENT_SONG = booleanPreferencesKey("sleep_timer_finish_current_song")
private val KEY_INCLUDE_SETTINGS_IN_BACKUP = booleanPreferencesKey("include_settings_in_backup")
private val KEY_FADE_ON_PAUSE_RESUME = booleanPreferencesKey("fade_on_pause_resume")
private val KEY_TRACK_TAP_BEHAVIOR = stringPreferencesKey("track_tap_behavior")
private val KEY_PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
private val KEY_RESET_SPEED_ON_NEXT_TRACK = booleanPreferencesKey("reset_speed_on_next_track")
private val KEY_IGNORE_LEADING_ARTICLES = booleanPreferencesKey("ignore_leading_articles")
private val KEY_HIDE_CUE_BACKING_FILES = booleanPreferencesKey("hide_cue_backing_files")
private val KEY_SHOW_REMAINING_TIME = booleanPreferencesKey("show_remaining_time")
private val KEY_HIDDEN_COLLECTION_ITEMS = stringPreferencesKey("hidden_collection_items")
private val KEY_COLLECTION_SCROLLBAR_POSITION = stringPreferencesKey("collection_scrollbar_position")
private val KEY_AUTO_SCAN_ON_STARTUP = booleanPreferencesKey("auto_scan_on_startup")
private val KEY_ALBUM_ART_PRIORITY = stringPreferencesKey("album_art_priority")
private val KEY_SPLIT_MULTI_ARTIST = booleanPreferencesKey("split_multi_artist")
private val KEY_LOCAL_LYRICS = booleanPreferencesKey("local_lyrics")
private val KEY_ALBUMS_IS_GRID = booleanPreferencesKey("albums_is_grid")
private val KEY_ARTISTS_IS_GRID = booleanPreferencesKey("artists_is_grid")
private val KEY_GENRES_IS_GRID = booleanPreferencesKey("genres_is_grid")
private val KEY_ALBUM_SORT = stringPreferencesKey("album_sort_option")
private val KEY_ARTIST_SORT = stringPreferencesKey("artist_sort_option")
private val KEY_TRACK_SORT = stringPreferencesKey("track_sort_option")
private val KEY_GENRE_SORT = stringPreferencesKey("genre_sort_option")
private val KEY_PLAYLIST_SORT = stringPreferencesKey("playlist_sort_option")
private val KEY_ALBUM_SORT_ASC = booleanPreferencesKey("album_sort_asc")
private val KEY_ARTIST_SORT_ASC = booleanPreferencesKey("artist_sort_asc")
private val KEY_TRACK_SORT_ASC = booleanPreferencesKey("track_sort_asc")
private val KEY_GENRE_SORT_ASC = booleanPreferencesKey("genre_sort_asc")
private val KEY_PLAYLIST_SORT_ASC = booleanPreferencesKey("playlist_sort_asc")
private val KEY_AUTO_SWITCH_DSP = booleanPreferencesKey("auto_switch_dsp_by_device")
private val KEY_DEVICE_DSP_PROFILES = stringPreferencesKey("device_dsp_profiles_json")
private val KEY_UPDATE_SNOOZE_UNTIL_MS = longPreferencesKey("update_snooze_until_ms")
private val KEY_IGNORED_UPDATE_TAG = stringPreferencesKey("ignored_update_tag")
private val KEY_SKIPPED_UPDATE_TAG = stringPreferencesKey("skipped_update_tag")
private val KEY_SKIPPED_UPDATE_CODE = intPreferencesKey("skipped_update_code")
private val KEY_UPDATE_ETAG = stringPreferencesKey("update_etag")
private val KEY_UPDATE_LAST_MODIFIED = stringPreferencesKey("update_last_modified")
private val KEY_UPDATE_RATE_LIMIT_UNTIL_MS = longPreferencesKey("update_rate_limit_until_ms")
private val KEY_UPDATE_LAST_SUCCESS_MS = longPreferencesKey("update_last_success_ms")
private val KEY_CACHED_RELEASE_TAG = stringPreferencesKey("cached_release_tag")
private val KEY_CACHED_RELEASE_VERSION_NAME = stringPreferencesKey("cached_release_version_name")
private val KEY_CACHED_RELEASE_VERSION_CODE = intPreferencesKey("cached_release_version_code")
private val KEY_CACHED_RELEASE_NAME = stringPreferencesKey("cached_release_name")
private val KEY_CACHED_RELEASE_CHANGELOG = stringPreferencesKey("cached_release_changelog")
private val KEY_CACHED_RELEASE_HTML_URL = stringPreferencesKey("cached_release_html_url")
private val KEY_CACHED_RELEASE_APK_URL = stringPreferencesKey("cached_release_apk_url")
private val KEY_CACHED_RELEASE_APK_NAME = stringPreferencesKey("cached_release_apk_name")
private val KEY_CACHED_RELEASE_APK_SIZE = longPreferencesKey("cached_release_apk_size")
private val KEY_CURRENT_CHANGELOG_VERSION = stringPreferencesKey("current_changelog_version")
private val KEY_CURRENT_CHANGELOG_BODY = stringPreferencesKey("current_changelog_body")

@Immutable
data class AppUpdateUiState(
    val isChecking: Boolean = false,
    val release: ReleaseInfo? = null,
    val currentVersionChangelog: String? = null,
    val showOverlay: Boolean = false,
    val showHeaderUpdateIcon: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val downloadedApkPath: String? = null,
    val installTrigger: Int = 0,
    val aboutStatusMessage: String? = null,
    val errorMessage: String? = null
)

@Immutable
data class DeviceDspProfile(
    val deviceKey: String,
    val label: String,
    val eqEnabled: Boolean,
    val bandsSerialized: String,
    val preAmpDb: Float,
    val crossfeedEnabled: Boolean,
    val crossfeedLevel: Float,
    val balance: Float
)

val BUILT_IN_PARAMETRIC_PRESETS: List<ParametricEqPreset> = listOf(
    ParametricEqPreset(
        id = "builtin_harman_v",
        name = "harman / v-shape",
        preAmpDb = 0f,
        bands = listOf(
            EqBandConfig(0, 60f, 4.5f, 0.71f, EqFilterType.LOW_SHELF, true),
            EqBandConfig(1, 220f, -1.5f, 1.00f, EqFilterType.PEAKING, true),
            EqBandConfig(2, 1000f, -0.5f, 0.80f, EqFilterType.PEAKING, true),
            EqBandConfig(3, 3200f, 3.0f, 1.40f, EqFilterType.PEAKING, true),
            EqBandConfig(4, 10000f, 2.5f, 0.71f, EqFilterType.HIGH_SHELF, true)
        ),
        isBuiltIn = true
    ),
    ParametricEqPreset(
        id = "builtin_flat",
        name = "flat",
        preAmpDb = 0f,
        bands = DspConfig.defaultParametricBands(),
        isBuiltIn = true
    ),
    ParametricEqPreset(
        id = "builtin_bass_boost",
        name = "bass boost",
        preAmpDb = 0f,
        bands = listOf(
            EqBandConfig(0, 55f, 6.0f, 0.71f, EqFilterType.LOW_SHELF, true),
            EqBandConfig(1, 120f, 2.5f, 1.20f, EqFilterType.PEAKING, true),
            EqBandConfig(2, 350f, -1.5f, 1.00f, EqFilterType.PEAKING, true),
            EqBandConfig(3, 2500f, 0.5f, 1.00f, EqFilterType.PEAKING, true),
            EqBandConfig(4, 10000f, 0.5f, 0.71f, EqFilterType.HIGH_SHELF, true)
        ),
        isBuiltIn = true
    ),
    ParametricEqPreset(
        id = "builtin_vocal",
        name = "vocal",
        preAmpDb = 0f,
        bands = listOf(
            EqBandConfig(0, 80f, 0.0f, 0.71f, EqFilterType.LOW_CUT, true),
            EqBandConfig(1, 250f, -2.0f, 1.10f, EqFilterType.PEAKING, true),
            EqBandConfig(2, 1200f, 2.5f, 1.20f, EqFilterType.PEAKING, true),
            EqBandConfig(3, 3000f, 3.5f, 1.40f, EqFilterType.PEAKING, true),
            EqBandConfig(4, 9000f, -1.0f, 0.71f, EqFilterType.HIGH_SHELF, true)
        ),
        isBuiltIn = true
    ),
    ParametricEqPreset(
        id = "builtin_bright_air",
        name = "bright / air",
        preAmpDb = 0f,
        bands = listOf(
            EqBandConfig(0, 60f, -1.0f, 0.71f, EqFilterType.LOW_SHELF, true),
            EqBandConfig(1, 500f, -0.5f, 0.90f, EqFilterType.PEAKING, true),
            EqBandConfig(2, 3500f, 2.0f, 1.20f, EqFilterType.PEAKING, true),
            EqBandConfig(3, 8000f, 3.5f, 1.50f, EqFilterType.PEAKING, true),
            EqBandConfig(4, 13000f, 4.5f, 0.71f, EqFilterType.HIGH_SHELF, true)
        ),
        isBuiltIn = true
    )
)

@Immutable
data class ScanProgress(
    val isScanning: Boolean = false,
    val scanned: Int = 0,
    val total: Int = 0
)

@Immutable
data class CollectionScrollAnchor(
    val index: Int = 0,
    val offset: Int = 0
)

enum class CollectionScrollSlot {
    FAVORITES,
    ALBUMS_GRID,
    ALBUMS_LIST,
    ARTISTS_GRID,
    ARTISTS_LIST,
    TRACKS,
    GENRES_GRID,
    GENRES_LIST,
    PLAYLISTS,
    FOLDERS
}

@Immutable
data class PlaybackUiState(
    val isPlaying: Boolean = false,
    val currentTrack: TrackEntity? = null,
    val queue: List<TrackEntity> = emptyList(),
    val queueItemIds: List<Long> = emptyList(),
    val currentIndex: Int = -1,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val sleepTimerRemainingSec: Int = 0,
    val lrcLines: List<LrcLine> = emptyList(),
    val staticLyrics: List<String> = emptyList(),
    val playbackError: String? = null
)

@HiltViewModel
class MelodyViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: LibraryRepository,
    private val dspProcessor: AudiophileDspProcessor,
    private val playbackSettingsManager: PlaybackSettingsManager,
    private val usbDacManager: UsbDacManager,
    private val directUsbVolumeController: DirectUsbVolumeController,
    private val appUpdateManager: AppUpdateManager
) : ViewModel() {

    // Theme & Motion
    private val _themeMode = MutableStateFlow(MetroThemeMode.SYSTEM)
    val themeMode: StateFlow<MetroThemeMode> = _themeMode.asStateFlow()

    private val _accent = MutableStateFlow(MetroAccent.CRIMSON)
    val accent: StateFlow<MetroAccent> = _accent.asStateFlow()

    private val _customAccentHex = MutableStateFlow<String?>(null)
    val customAccentHex: StateFlow<String?> = _customAccentHex.asStateFlow()

    private val _savedCustomAccents = MutableStateFlow<List<String>>(emptyList())
    val savedCustomAccents: StateFlow<List<String>> = _savedCustomAccents.asStateFlow()

    private val _amoledPureBlack = MutableStateFlow(false)
    val amoledPureBlack: StateFlow<Boolean> = _amoledPureBlack.asStateFlow()

    private val _albumGradientEnabled = MutableStateFlow(true)
    val albumGradientEnabled: StateFlow<Boolean> = _albumGradientEnabled.asStateFlow()

    private val _artistWatermarkEnabled = MutableStateFlow(true)
    val artistWatermarkEnabled: StateFlow<Boolean> = _artistWatermarkEnabled.asStateFlow()

    private val _animationsEnabled = MutableStateFlow(true)
    val animationsEnabled: StateFlow<Boolean> = _animationsEnabled.asStateFlow()

    private val _animationType = MutableStateFlow(MetroAnimationType.TURNSTILE)
    val animationType: StateFlow<MetroAnimationType> = _animationType.asStateFlow()

    private val _startupTab = MutableStateFlow(MetroStartupTab.NOW_PLAYING)
    val startupTab: StateFlow<MetroStartupTab> = _startupTab.asStateFlow()

    private val _nowPlayingControlStyle = MutableStateFlow(NowPlayingControlStyle.WINDOWS_PHONE_8_1)
    val nowPlayingControlStyle: StateFlow<NowPlayingControlStyle> = _nowPlayingControlStyle.asStateFlow()

    private val _wp10ButtonPlacement = MutableStateFlow(Wp10ButtonPlacement.MIDDLE)
    val wp10ButtonPlacement: StateFlow<Wp10ButtonPlacement> = _wp10ButtonPlacement.asStateFlow()

    private val _showAudioQualityBadge = MutableStateFlow(false)
    val showAudioQualityBadge: StateFlow<Boolean> = _showAudioQualityBadge.asStateFlow()

    private val _keepScreenOn = MutableStateFlow(false)
    val keepScreenOn: StateFlow<Boolean> = _keepScreenOn.asStateFlow()

    // Audio & Playback Settings
    private val _gaplessPlayback = MutableStateFlow(true)
    val gaplessPlayback: StateFlow<Boolean> = _gaplessPlayback.asStateFlow()

    private val _crossfadeSec = MutableStateFlow(0)
    val crossfadeSec: StateFlow<Int> = _crossfadeSec.asStateFlow()

    private val _audioFocusMode = MutableStateFlow(AudioFocusMode.DUCK)
    val audioFocusMode: StateFlow<AudioFocusMode> = _audioFocusMode.asStateFlow()

    private val _dsdConversionQuality = MutableStateFlow(DsdConversionQuality.HIGH)
    val dsdConversionQuality: StateFlow<DsdConversionQuality> = _dsdConversionQuality.asStateFlow()

    private val _dsdTargetPcmRate = MutableStateFlow(DsdTargetPcmRate.RATE_88200)
    val dsdTargetPcmRate: StateFlow<DsdTargetPcmRate> = _dsdTargetPcmRate.asStateFlow()

    private val _dsdOutputMode = MutableStateFlow(DsdOutputMode.PCM)
    val dsdOutputMode: StateFlow<DsdOutputMode> = _dsdOutputMode.asStateFlow()

    private val _softLimiterEnabled = MutableStateFlow(true)
    val softLimiterEnabled: StateFlow<Boolean> = _softLimiterEnabled.asStateFlow()

    private val _renegotiateOnDacConnect = MutableStateFlow(true)
    val renegotiateOnDacConnect: StateFlow<Boolean> = _renegotiateOnDacConnect.asStateFlow()

    private val _directUsbDriverEnabled = MutableStateFlow(false)
    val directUsbDriverEnabled: StateFlow<Boolean> = _directUsbDriverEnabled.asStateFlow()

    private val _audioInspectionBanner = MutableStateFlow<String?>(null)
    val audioInspectionBanner: StateFlow<String?> = _audioInspectionBanner.asStateFlow()

    private val _resumeOnLaunch = MutableStateFlow(true)
    val resumeOnLaunch: StateFlow<Boolean> = _resumeOnLaunch.asStateFlow()

    private val _pauseOnDisconnect = MutableStateFlow(true)
    val pauseOnDisconnect: StateFlow<Boolean> = _pauseOnDisconnect.asStateFlow()

    private val _autoPlayOnConnect = MutableStateFlow(false)
    val autoPlayOnConnect: StateFlow<Boolean> = _autoPlayOnConnect.asStateFlow()

    private val _swipeMiniPlayerToSkip = MutableStateFlow(true)
    val swipeMiniPlayerToSkip: StateFlow<Boolean> = _swipeMiniPlayerToSkip.asStateFlow()

    // Controls & Gestures Settings
    private val _nowPlayingArtworkGestures = MutableStateFlow(true)
    val nowPlayingArtworkGestures: StateFlow<Boolean> = _nowPlayingArtworkGestures.asStateFlow()

    private val _hapticFeedback = MutableStateFlow(true)
    val hapticFeedback: StateFlow<Boolean> = _hapticFeedback.asStateFlow()

    private val _headsetButtonBehavior = MutableStateFlow(HeadsetButtonBehavior.STANDARD)
    val headsetButtonBehavior: StateFlow<HeadsetButtonBehavior> = _headsetButtonBehavior.asStateFlow()

    private val _notificationActionStyle = MutableStateFlow(NotificationActionStyle.STANDARD)
    val notificationActionStyle: StateFlow<NotificationActionStyle> = _notificationActionStyle.asStateFlow()

    private val _defaultSleepTimer = MutableStateFlow(DefaultSleepTimerOption.MIN_30)
    val defaultSleepTimer: StateFlow<DefaultSleepTimerOption> = _defaultSleepTimer.asStateFlow()

    private val _fadeOutOnSleepTimer = MutableStateFlow(true)
    val fadeOutOnSleepTimer: StateFlow<Boolean> = _fadeOutOnSleepTimer.asStateFlow()

    private val _sleepTimerFinishCurrentSong = MutableStateFlow(false)
    val sleepTimerFinishCurrentSong: StateFlow<Boolean> = _sleepTimerFinishCurrentSong.asStateFlow()

    // Backup & Data Settings
    private val _includeSettingsInBackup = MutableStateFlow(true)
    val includeSettingsInBackup: StateFlow<Boolean> = _includeSettingsInBackup.asStateFlow()

    // Additional Playback & Library & Appearance Settings
    private val _fadeOnPauseResume = MutableStateFlow(false)
    val fadeOnPauseResume: StateFlow<Boolean> = _fadeOnPauseResume.asStateFlow()

    private val _trackTapBehavior = MutableStateFlow(TrackTapBehavior.PLAY_ALL_FROM_HERE)
    val trackTapBehavior: StateFlow<TrackTapBehavior> = _trackTapBehavior.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _resetSpeedOnNextTrack = MutableStateFlow(true)
    val resetSpeedOnNextTrack: StateFlow<Boolean> = _resetSpeedOnNextTrack.asStateFlow()

    private val _ignoreLeadingArticles = MutableStateFlow(true)
    val ignoreLeadingArticles: StateFlow<Boolean> = _ignoreLeadingArticles.asStateFlow()

    private val _hideCueBackingFiles = MutableStateFlow(true)
    val hideCueBackingFiles: StateFlow<Boolean> = _hideCueBackingFiles.asStateFlow()

    private val _showRemainingTime = MutableStateFlow(false)
    val showRemainingTime: StateFlow<Boolean> = _showRemainingTime.asStateFlow()

    private val _hiddenCollectionItems = MutableStateFlow<Set<String>>(emptySet())
    val hiddenCollectionItems: StateFlow<Set<String>> = _hiddenCollectionItems.asStateFlow()

    private val _scrollbarPosition = MutableStateFlow(com.melody.app.ui.metro.CollectionScrollbarPosition.RIGHT)
    val scrollbarPosition: StateFlow<com.melody.app.ui.metro.CollectionScrollbarPosition> = _scrollbarPosition.asStateFlow()

    // In-session Collection scroll memory (plain map so saving scroll position never triggers recomposition)
    private val collectionScrollAnchors =
        mutableMapOf<CollectionScrollSlot, CollectionScrollAnchor>()

    fun getCollectionScrollAnchor(slot: CollectionScrollSlot): CollectionScrollAnchor =
        collectionScrollAnchors[slot] ?: CollectionScrollAnchor()

    fun saveCollectionScrollAnchor(slot: CollectionScrollSlot, index: Int, offset: Int) {
        collectionScrollAnchors[slot] = CollectionScrollAnchor(
            index = index.coerceAtLeast(0),
            offset = offset.coerceAtLeast(0)
        )
    }

    fun resetCollectionScrollAnchor(slot: CollectionScrollSlot) {
        collectionScrollAnchors[slot] = CollectionScrollAnchor()
    }

    // Library & Diagnostics Settings
    private val _autoScanOnStartup = MutableStateFlow(true)
    val autoScanOnStartup: StateFlow<Boolean> = _autoScanOnStartup.asStateFlow()

    private val _albumArtPriority = MutableStateFlow(AlbumArtPriority.EMBEDDED_FIRST)
    val albumArtPriority: StateFlow<AlbumArtPriority> = _albumArtPriority.asStateFlow()

    private val _splitMultiArtist = MutableStateFlow(false)
    val splitMultiArtist: StateFlow<Boolean> = _splitMultiArtist.asStateFlow()

    private val _localLyrics = MutableStateFlow(true)
    val localLyrics: StateFlow<Boolean> = _localLyrics.asStateFlow()

    private val _artworkCacheSizeBytes = MutableStateFlow(0L)
    val artworkCacheSizeBytes: StateFlow<Long> = _artworkCacheSizeBytes.asStateFlow()

    private val _lastPlaybackError = MutableStateFlow<String?>(null)
    val lastPlaybackError: StateFlow<String?> = _lastPlaybackError.asStateFlow()

    // Collection Sort & View Mode
    private val _albumsIsGrid = MutableStateFlow(true)
    val albumsIsGrid: StateFlow<Boolean> = _albumsIsGrid.asStateFlow()

    private val _artistsIsGrid = MutableStateFlow(true)
    val artistsIsGrid: StateFlow<Boolean> = _artistsIsGrid.asStateFlow()

    private val _genresIsGrid = MutableStateFlow(true)
    val genresIsGrid: StateFlow<Boolean> = _genresIsGrid.asStateFlow()

    private val _albumSort = MutableStateFlow(AlbumSortOption.NAME_ASC)
    val albumSort: StateFlow<AlbumSortOption> = _albumSort.asStateFlow()

    private val _artistSort = MutableStateFlow(ArtistSortOption.NAME_ASC)
    val artistSort: StateFlow<ArtistSortOption> = _artistSort.asStateFlow()

    private val _trackSort = MutableStateFlow(TrackSortOption.TITLE_ASC)
    val trackSort: StateFlow<TrackSortOption> = _trackSort.asStateFlow()

    private val _genreSort = MutableStateFlow(GenreSortOption.NAME_ASC)
    val genreSort: StateFlow<GenreSortOption> = _genreSort.asStateFlow()

    private val _playlistSort = MutableStateFlow(PlaylistSortOption.NAME_ASC)
    val playlistSort: StateFlow<PlaylistSortOption> = _playlistSort.asStateFlow()

    private val _albumSortAsc = MutableStateFlow(true)
    val albumSortAsc: StateFlow<Boolean> = _albumSortAsc.asStateFlow()

    private val _artistSortAsc = MutableStateFlow(true)
    val artistSortAsc: StateFlow<Boolean> = _artistSortAsc.asStateFlow()

    private val _trackSortAsc = MutableStateFlow(true)
    val trackSortAsc: StateFlow<Boolean> = _trackSortAsc.asStateFlow()

    private val _genreSortAsc = MutableStateFlow(true)
    val genreSortAsc: StateFlow<Boolean> = _genreSortAsc.asStateFlow()

    private val _playlistSortAsc = MutableStateFlow(true)
    val playlistSortAsc: StateFlow<Boolean> = _playlistSortAsc.asStateFlow()

    // Auto-switching DSP Profiles per Output Device
    private val _autoSwitchDsp = MutableStateFlow(true)
    val autoSwitchDsp: StateFlow<Boolean> = _autoSwitchDsp.asStateFlow()

    private val _deviceProfiles = MutableStateFlow<Map<String, DeviceDspProfile>>(emptyMap())
    val deviceProfiles: StateFlow<Map<String, DeviceDspProfile>> = _deviceProfiles.asStateFlow()

    private val _activePresetName = MutableStateFlow<String?>("Flat")
    val activePresetName: StateFlow<String?> = _activePresetName.asStateFlow()

    private val _userParametricPresets = MutableStateFlow<List<ParametricEqPreset>>(emptyList())
    val parametricPresets: StateFlow<List<ParametricEqPreset>> = _userParametricPresets
        .map { userList -> BUILT_IN_PARAMETRIC_PRESETS + userList }
        .stateIn(viewModelScope, SharingStarted.Eagerly, BUILT_IN_PARAMETRIC_PRESETS)

    private val _activeParametricPresetName = MutableStateFlow<String?>("flat")
    val activeParametricPresetName: StateFlow<String?> = _activeParametricPresetName.asStateFlow()

    private val _dspBannerMessage = MutableStateFlow<String?>(null)
    val dspBannerMessage: StateFlow<String?> = _dspBannerMessage.asStateFlow()

    private var dspPrefsLoaded = false

    private val _albumDominantColor = MutableStateFlow<Color?>(null)
    val albumDominantColor: StateFlow<Color?> = _albumDominantColor.asStateFlow()

    private val _minTrackDurationSec = MutableStateFlow(0)
    val minTrackDurationSec: StateFlow<Int> = _minTrackDurationSec.asStateFlow()

    private val _uiReady = MutableStateFlow(false)
    val uiReady: StateFlow<Boolean> = _uiReady.asStateFlow()

    private val _entranceCompleted = MutableStateFlow(false)
    private val pendingControllerActions = mutableListOf<(MediaController) -> Unit>()
    private val _updateState = MutableStateFlow(AppUpdateUiState())
    val updateState: StateFlow<AppUpdateUiState> = _updateState.asStateFlow()
    private val nextQueueSlotUid = AtomicLong(1L)
    private val scanMutex = Mutex()
    @Volatile
    private var userInitiatedPlayback = false
    private var lyricsJob: Job? = null
    private var startupScanJob: Job? = null
    private var activeScanJob: Job? = null
    private var mediaStoreObserver: ContentObserver? = null
    private var mediaStoreDebounceJob: Job? = null
    private var missingFileNoticeUntilMs: Long = 0L
    private var updateCheckJob: Job? = null
    private var updateDownloadJob: Job? = null
    private var sessionDismissedTag: String? = null

    private data class InitialPreloadResult(
        val prefs: androidx.datastore.preferences.core.Preferences,
        val lastTrack: TrackEntity?,
        val nextTrack: TrackEntity?,
        val lastPosMs: Long,
        val albumDominantColor: Color?
    )

    init {
        viewModelScope.launch {
            delay(400L)
            _uiReady.value = true
        }
        viewModelScope.launch {
            preloadInitialUiState()
            _uiReady.value = true
        }
        viewModelScope.launch {
            playbackSettingsManager.settings.collect { engineSettings ->
                val speed = engineSettings.playbackSpeed.coerceIn(0.5f, 2.0f)
                if (_playbackSpeed.value != speed) {
                    _playbackSpeed.value = speed
                }
            }
        }
    }

    private suspend fun preloadInitialUiState() {
        val preloaded = withContext(Dispatchers.IO) {
            val prefs = context.playbackDataStore.data.first()
            val resumeLaunch = prefs[KEY_RESUME_ON_LAUNCH] ?: true
            val lastTrackUri = prefs[KEY_LAST_TRACK_URI]
            val lastPosMs = (prefs[KEY_LAST_POSITION_MS] ?: 0L).coerceAtLeast(0L)
            val albumGradient = prefs[KEY_ALBUM_GRADIENT] ?: true
            val minDurSec = (prefs[KEY_MIN_TRACK_DURATION_SEC] ?: 0).coerceIn(0, 60)

            val canPreloadLastTrack = resumeLaunch &&
                !lastTrackUri.isNullOrBlank() &&
                (!lastTrackUri.startsWith("content://media/") || hasAudioStoragePermission())
            val lastTrack = if (canPreloadLastTrack) {
                repository.getTrackByUri(lastTrackUri!!)?.takeIf {
                    minDurSec <= 0 || it.durationMs >= minDurSec * 1000L
                }
            } else null

            val nextTrack = if (lastTrack != null) {
                val queueUris = prefs[KEY_LAST_QUEUE_URIS].orEmpty()
                    .split("\n")
                    .filter { it.isNotBlank() }
                val currentIdx = queueUris.indexOf(lastTrack.uri)
                if (currentIdx >= 0) {
                    var resolvedNext: TrackEntity? = null
                    for (i in (currentIdx + 1) until queueUris.size) {
                        val candidate = repository.getTrackByUri(queueUris[i])?.takeIf {
                            minDurSec <= 0 || it.durationMs >= minDurSec * 1000L
                        }
                        if (candidate != null) {
                            resolvedNext = candidate
                            break
                        }
                    }
                    resolvedNext
                } else null
            } else null

            // Warm Coil ImageLoader on IO and extract dominant color within splash budget
            Coil.imageLoader(context)
            val dominantColor = if (albumGradient && lastTrack?.albumArtUri != null) {
                withTimeoutOrNull(200L) {
                    extractAlbumAccentColor(context, lastTrack.albumArtUri)
                }
            } else null

            InitialPreloadResult(prefs, lastTrack, nextTrack, lastPosMs, dominantColor)
        }

        val prefs = preloaded.prefs
        _minTrackDurationSec.value = (prefs[KEY_MIN_TRACK_DURATION_SEC] ?: 0).coerceIn(0, 60)
        prefs[KEY_THEME_MODE]?.let { raw ->
            runCatching { MetroThemeMode.valueOf(raw) }.getOrNull()?.let { _themeMode.value = it }
        }
        val savedAccentRaw = prefs[KEY_ACCENT]
        if (savedAccentRaw != null) {
            runCatching { MetroAccent.valueOf(savedAccentRaw) }.getOrNull()?.let { _accent.value = it }
        } else {
            val pkgInfo = runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0)
            }.getOrNull()
            val isUpgradedInstall = pkgInfo != null && pkgInfo.lastUpdateTime > pkgInfo.firstInstallTime
            val isExistingInstall = prefs.asMap().isNotEmpty() || isUpgradedInstall
            val resolvedDefaultAccent = if (isExistingInstall) MetroAccent.CYAN else MetroAccent.CRIMSON
            _accent.value = resolvedDefaultAccent
            viewModelScope.launch(Dispatchers.IO) {
                context.playbackDataStore.edit { it[KEY_ACCENT] = resolvedDefaultAccent.name }
            }
        }
        _customAccentHex.value = prefs[KEY_CUSTOM_ACCENT_HEX]?.let { normalizeHexColor(it) }
        _savedCustomAccents.value = prefs[KEY_SAVED_CUSTOM_ACCENTS]
            ?.lines()
            ?.mapNotNull { normalizeHexColor(it) }
            ?.distinct()
            .orEmpty()
        _amoledPureBlack.value = prefs[KEY_AMOLED_PURE_BLACK] ?: false
        _albumGradientEnabled.value = prefs[KEY_ALBUM_GRADIENT] ?: true
        _artistWatermarkEnabled.value = prefs[KEY_ARTIST_WATERMARK] ?: true
        _animationsEnabled.value = true
        _animationType.value = MetroAnimationType.fromKey(prefs[KEY_ANIMATION_TYPE])
        prefs[KEY_STARTUP_TAB]?.let { raw ->
            runCatching { MetroStartupTab.valueOf(raw) }.getOrNull()?.let { _startupTab.value = it }
        }
        prefs[KEY_NOW_PLAYING_CONTROL_STYLE]?.let { raw ->
            runCatching { NowPlayingControlStyle.valueOf(raw) }.getOrNull()?.let {
                _nowPlayingControlStyle.value = it
            }
        }
        prefs[KEY_WP10_BUTTON_PLACEMENT]?.let { raw ->
            runCatching { Wp10ButtonPlacement.valueOf(raw) }.getOrNull()?.let {
                _wp10ButtonPlacement.value = it
            }
        }
        _showAudioQualityBadge.value = prefs[KEY_SHOW_AUDIO_BADGE] ?: false
        _keepScreenOn.value = prefs[KEY_KEEP_SCREEN_ON] ?: false

        val bitPerfect = prefs[KEY_BIT_PERFECT_MODE] ?: false
        val directUsbDriver = prefs[KEY_DIRECT_USB_DRIVER] ?: false
        val directUsbVolPercent = (prefs[KEY_DIRECT_USB_VOLUME_PERCENT]
            ?: DirectUsbVolumeMath.DEFAULT_SAFE_PERCENT).coerceIn(0, 100)
        val eqEnabled = prefs[KEY_EQ_ENABLED] ?: false
        val eqMode = prefs[KEY_EQ_MODE]?.let { raw ->
            runCatching { EqMode.valueOf(raw) }.getOrNull()
        } ?: EqMode.GRAPHIC
        val savedBands = prefs[KEY_EQ_BANDS_JSON]?.let { deserializeBands(it) }?.takeIf { it.size == 10 }
            ?: DspConfig.defaultEqBands()
        val preAmpDb = (prefs[KEY_EQ_PREAMP_DB] ?: 0f).coerceIn(-12f, 12f)
        val savedPeqBands = prefs[KEY_PEQ_BANDS_JSON]
            ?.let { deserializeParametricBandsJson(it) }
            ?.takeIf { it.isNotEmpty() }
            ?: DspConfig.defaultParametricBands()
        val peqPreAmpDb = (prefs[KEY_PEQ_PREAMP_DB] ?: 0f).coerceIn(-18f, 6f)
        val savedPeqActivePreset = if (prefs.contains(KEY_PEQ_ACTIVE_PRESET)) {
            prefs[KEY_PEQ_ACTIVE_PRESET]?.takeIf { it.isNotBlank() }
        } else {
            "flat"
        }
        _activeParametricPresetName.value = savedPeqActivePreset
        _userParametricPresets.value = prefs[KEY_PEQ_SAVED_PRESETS_JSON]
            ?.let { deserializeParametricPresetsJson(it) }
            ?: emptyList()
        val autoPreAmp = prefs[KEY_EQ_AUTO_PREAMP] ?: true
        val monoDownmix = prefs[KEY_MONO_DOWNMIX] ?: false
        val savedActivePreset = if (prefs.contains(KEY_ACTIVE_EQ_PRESET)) {
            prefs[KEY_ACTIVE_EQ_PRESET]?.takeIf { it.isNotBlank() }
        } else {
            "Flat"
        }
        _activePresetName.value = savedActivePreset
        val crossfeedEnabled = prefs[KEY_CROSSFEED_ENABLED] ?: false
        val crossfeedLevel = (prefs[KEY_CROSSFEED_LEVEL] ?: 0.35f).coerceIn(0f, 0.75f)
        val stereoBalance = (prefs[KEY_STEREO_BALANCE] ?: 0f).coerceIn(-1f, 1f)
        val softLimiter = prefs[KEY_SOFT_LIMITER_ENABLED] ?: true
        val renegotiateDac = prefs[KEY_RENEGOTIATE_ON_DAC_CONNECT] ?: true
        val gapless = prefs[KEY_GAPLESS_PLAYBACK] ?: true
        val rgMode = prefs[KEY_REPLAY_GAIN_MODE]?.let { raw ->
            runCatching { ReplayGainMode.valueOf(raw) }.getOrNull()
        } ?: ReplayGainMode.OFF
        val rgPreAmp = (prefs[KEY_REPLAY_GAIN_PREAMP] ?: 0f).coerceIn(-6f, 6f)
        val crossfade = (prefs[KEY_CROSSFADE_SEC] ?: 0).coerceIn(0, 12)
        val focusMode = prefs[KEY_AUDIO_FOCUS_MODE]?.let { raw ->
            runCatching { AudioFocusMode.valueOf(raw) }.getOrNull()
        } ?: AudioFocusMode.DUCK
        val dsdQuality = DsdConversionQuality.fromKey(prefs[KEY_DSD_QUALITY])
        val dsdTargetRate = DsdTargetPcmRate.fromKey(prefs[KEY_DSD_TARGET_RATE])
        val dsdOutMode = DsdOutputMode.fromKey(prefs[KEY_DSD_OUTPUT_MODE])
        val resumeLaunch = prefs[KEY_RESUME_ON_LAUNCH] ?: true
        val pauseDisconnect = prefs[KEY_PAUSE_ON_DISCONNECT] ?: true
        val autoPlayConnect = prefs[KEY_AUTO_PLAY_ON_CONNECT] ?: false
        val swipeMini = prefs[KEY_SWIPE_MINI_PLAYER] ?: true

        _gaplessPlayback.value = gapless
        _crossfadeSec.value = crossfade
        _audioFocusMode.value = focusMode
        _dsdConversionQuality.value = dsdQuality
        _dsdTargetPcmRate.value = dsdTargetRate
        _dsdOutputMode.value = dsdOutMode
        _softLimiterEnabled.value = softLimiter
        _renegotiateOnDacConnect.value = renegotiateDac
        _directUsbDriverEnabled.value = directUsbDriver
        directUsbVolumeController.initializePersistedPercent(directUsbVolPercent)
        _resumeOnLaunch.value = resumeLaunch
        _pauseOnDisconnect.value = pauseDisconnect
        _autoPlayOnConnect.value = autoPlayConnect
        _swipeMiniPlayerToSkip.value = swipeMini

        val artworkGestures = prefs[KEY_NOW_PLAYING_ARTWORK_GESTURES] ?: true
        val haptics = prefs[KEY_HAPTIC_FEEDBACK] ?: true
        val headsetBehavior = HeadsetButtonBehavior.fromKey(prefs[KEY_HEADSET_BUTTON_BEHAVIOR])
        val notifStyle = NotificationActionStyle.fromKey(prefs[KEY_NOTIFICATION_ACTION_STYLE])
        val defaultSleep = DefaultSleepTimerOption.fromKey(prefs[KEY_DEFAULT_SLEEP_TIMER])
        val fadeSleep = prefs[KEY_FADE_OUT_ON_SLEEP_TIMER] ?: true
        val finishCurrentSong = prefs[KEY_SLEEP_TIMER_FINISH_CURRENT_SONG] ?: false
        val includeSettingsBackup = prefs[KEY_INCLUDE_SETTINGS_IN_BACKUP] ?: true
        val fadePauseResume = prefs[KEY_FADE_ON_PAUSE_RESUME] ?: false
        val tapBehavior = TrackTapBehavior.fromKey(prefs[KEY_TRACK_TAP_BEHAVIOR])
        val speed = (prefs[KEY_PLAYBACK_SPEED] ?: 1.0f).coerceIn(0.5f, 2.0f)
        val resetSpeedNext = prefs[KEY_RESET_SPEED_ON_NEXT_TRACK] ?: true
        val ignoreArticles = prefs[KEY_IGNORE_LEADING_ARTICLES] ?: true
        val hideCue = prefs[KEY_HIDE_CUE_BACKING_FILES] ?: true
        val remainingTime = prefs[KEY_SHOW_REMAINING_TIME] ?: false
        val hiddenCollection = prefs[KEY_HIDDEN_COLLECTION_ITEMS]
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it in com.melody.app.ui.metro.HomeCollectionOptionalItem.validKeys }
            ?.toSet()
            ?: emptySet()

        _nowPlayingArtworkGestures.value = artworkGestures
        _hapticFeedback.value = haptics
        _headsetButtonBehavior.value = headsetBehavior
        _notificationActionStyle.value = notifStyle
        _defaultSleepTimer.value = defaultSleep
        _fadeOutOnSleepTimer.value = fadeSleep
        playbackSettingsManager.setFadeOutOnSleepTimer(fadeSleep)
        _sleepTimerFinishCurrentSong.value = finishCurrentSong
        _includeSettingsInBackup.value = includeSettingsBackup
        _fadeOnPauseResume.value = fadePauseResume
        _trackTapBehavior.value = tapBehavior
        _playbackSpeed.value = speed
        _resetSpeedOnNextTrack.value = resetSpeedNext
        _ignoreLeadingArticles.value = ignoreArticles
        _hideCueBackingFiles.value = hideCue
        _showRemainingTime.value = remainingTime
        _hiddenCollectionItems.value = hiddenCollection
        _scrollbarPosition.value = com.melody.app.ui.metro.CollectionScrollbarPosition.fromKey(
            prefs[KEY_COLLECTION_SCROLLBAR_POSITION]
        )

        _autoScanOnStartup.value = prefs[KEY_AUTO_SCAN_ON_STARTUP] ?: true
        prefs[KEY_ALBUM_ART_PRIORITY]?.let { raw ->
            runCatching { AlbumArtPriority.valueOf(raw) }.getOrNull()?.let { _albumArtPriority.value = it }
        }
        _splitMultiArtist.value = prefs[KEY_SPLIT_MULTI_ARTIST] ?: false
        _localLyrics.value = prefs[KEY_LOCAL_LYRICS] ?: true
        _albumsIsGrid.value = prefs[KEY_ALBUMS_IS_GRID] ?: true
        _artistsIsGrid.value = prefs[KEY_ARTISTS_IS_GRID] ?: true
        _genresIsGrid.value = prefs[KEY_GENRES_IS_GRID] ?: true
        prefs[KEY_ALBUM_SORT]?.let { raw ->
            runCatching { AlbumSortOption.valueOf(raw) }.getOrNull()?.let { _albumSort.value = it }
        }
        prefs[KEY_ARTIST_SORT]?.let { raw ->
            runCatching { ArtistSortOption.valueOf(raw) }.getOrNull()?.let { _artistSort.value = it }
        }
        prefs[KEY_TRACK_SORT]?.let { raw ->
            runCatching { TrackSortOption.valueOf(raw) }.getOrNull()?.let { _trackSort.value = it }
        }
        prefs[KEY_GENRE_SORT]?.let { raw ->
            runCatching { GenreSortOption.valueOf(raw) }.getOrNull()?.let { _genreSort.value = it }
        }
        prefs[KEY_PLAYLIST_SORT]?.let { raw ->
            runCatching { PlaylistSortOption.valueOf(raw) }.getOrNull()?.let { _playlistSort.value = it }
        }
        _albumSortAsc.value = prefs[KEY_ALBUM_SORT_ASC]
            ?: (_albumSort.value == AlbumSortOption.NAME_ASC || _albumSort.value == AlbumSortOption.ARTIST)
        _artistSortAsc.value = prefs[KEY_ARTIST_SORT_ASC]
            ?: (_artistSort.value == ArtistSortOption.NAME_ASC)
        _trackSortAsc.value = prefs[KEY_TRACK_SORT_ASC]
            ?: (_trackSort.value == TrackSortOption.TITLE_ASC || _trackSort.value == TrackSortOption.ARTIST || _trackSort.value == TrackSortOption.ALBUM)
        _genreSortAsc.value = prefs[KEY_GENRE_SORT_ASC]
            ?: (_genreSort.value == GenreSortOption.NAME_ASC)
        _playlistSortAsc.value = prefs[KEY_PLAYLIST_SORT_ASC]
            ?: (_playlistSort.value == PlaylistSortOption.NAME_ASC)
        val loadedProfiles = parseDeviceProfilesJson(prefs[KEY_DEVICE_DSP_PROFILES].orEmpty())
        _deviceProfiles.value = loadedProfiles
        _autoSwitchDsp.value = prefs[KEY_AUTO_SWITCH_DSP] ?: true
        dspPrefsLoaded = true

        if (preloaded.lastTrack != null) {
            val safePos = preloaded.lastPosMs.coerceIn(0L, preloaded.lastTrack.durationMs.coerceAtLeast(0L))
            _positionMs.value = safePos
            val currentPlayback = _playback.value
            val initialQueue = if (currentPlayback.queue.isEmpty()) {
                listOfNotNull(preloaded.lastTrack, preloaded.nextTrack)
            } else {
                currentPlayback.queue
            }
            val initialQueueIds = if (currentPlayback.queue.isEmpty()) {
                List(initialQueue.size) { allocateQueueSlotUid() }
            } else {
                ensureQueueItemIds(currentPlayback.queueItemIds, initialQueue.size)
            }
            val initialIndex = if (currentPlayback.queue.isEmpty()) 0 else currentPlayback.currentIndex
            _playback.value = currentPlayback.copy(
                isPlaying = false,
                queue = initialQueue,
                queueItemIds = initialQueueIds,
                currentIndex = initialIndex,
                currentTrack = preloaded.lastTrack,
                durationMs = preloaded.lastTrack.durationMs
            )
            if (preloaded.albumDominantColor != null) {
                _albumDominantColor.value = preloaded.albumDominantColor
            }
        }

        updateDspConfig(
            _dspConfig.value.copy(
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
                replayGainPreAmpDb = rgPreAmp,
                currentTrackReplayGainDb = preloaded.lastTrack?.replayGainTrackDb ?: _dspConfig.value.currentTrackReplayGainDb,
                currentAlbumReplayGainDb = preloaded.lastTrack?.replayGainAlbumDb ?: _dspConfig.value.currentAlbumReplayGainDb
            )
        )
        playbackSettingsManager.update {
            it.copy(
                bitPerfectMode = bitPerfect,
                directUsbDriverEnabled = directUsbDriver,
                gaplessPlayback = gapless,
                crossfadeSec = crossfade,
                audioFocusMode = focusMode,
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
        }
        if (preloaded.lastTrack != null && !MelodyWidgetStateStore.load(context).hasTrack) {
            val t = preloaded.lastTrack
            MelodyWidgetStateStore.savePlayback(
                context = context,
                hasTrack = true,
                isPlaying = false,
                trackId = t.id,
                trackUri = t.uri,
                title = t.title,
                artist = t.artist,
                album = t.album,
                durationMs = t.durationMs,
                albumArtUri = t.albumArtUri
            )
        }
        syncWidgetAppearance()
    }

    private fun Flow<List<TrackEntity>>.filterByMinDuration(): Flow<List<TrackEntity>> =
        combine(this, _minTrackDurationSec, _hideCueBackingFiles) { tracks, minSec, hideCue ->
            val cueBackedUris = if (hideCue) {
                tracks.asSequence()
                    .filter { it.cueStartMs > 0L || it.cueEndMs > 0L }
                    .map { it.uri }
                    .toHashSet()
            } else {
                emptySet()
            }
            if (minSec <= 0 && cueBackedUris.isEmpty()) {
                tracks
            } else {
                tracks.filter { track ->
                    val durationOk = minSec <= 0 || track.durationMs >= minSec * 1000L
                    val cueOk = cueBackedUris.isEmpty() ||
                        track.cueStartMs > 0L || track.cueEndMs > 0L ||
                        track.uri !in cueBackedUris
                    durationOk && cueOk
                }
            }
        }

    // Library State (kept warm eagerly so destination screens swing in pre-populated on frame 1)
    val allTracks: StateFlow<List<TrackEntity>> = repository.allTracks
        .filterByMinDuration()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val albums: StateFlow<List<AlbumSummary>> = combine(repository.albums, _minTrackDurationSec, allTracks) { repoAlbums, minSec, tracks ->
        if (minSec <= 0) repoAlbums
        else tracks.groupBy { it.album }
            .map { (album, list) ->
                AlbumSummary(
                    album = album,
                    albumArtist = list.firstOrNull()?.albumArtist ?: "",
                    year = list.maxOfOrNull { it.year } ?: 0,
                    trackCount = list.size,
                    albumArtUri = list.firstNotNullOfOrNull { it.albumArtUri }
                )
            }
            .sortedBy { it.album.lowercase() }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val artistSplitRegex = Regex("""\s*(?:,|;|/|feat\.|ft\.)\s*""", RegexOption.IGNORE_CASE)

    private fun splitArtistNames(raw: String): List<String> =
        raw.split(artistSplitRegex).map { it.trim() }.filter { it.isNotBlank() }.ifEmpty { listOf(raw) }

    val artists: StateFlow<List<ArtistSummary>> = combine(
        repository.artists,
        _minTrackDurationSec,
        _splitMultiArtist,
        allTracks
    ) { repoArtists, minSec, splitArtists, tracks ->
        if (minSec <= 0 && !splitArtists) {
            repoArtists
        } else {
            val grouped = HashMap<String, MutableList<TrackEntity>>()
            tracks.forEach { track ->
                val names = if (splitArtists) splitArtistNames(track.artist) else listOf(track.artist)
                names.forEach { name ->
                    grouped.getOrPut(name) { ArrayList() }.add(track)
                }
            }
            grouped.map { (artist, list) ->
                ArtistSummary(
                    artist = artist,
                    albumCount = list.map { it.album }.distinct().size,
                    trackCount = list.size,
                    albumArtUri = list.firstNotNullOfOrNull { it.albumArtUri }
                )
            }.sortedBy { it.artist.lowercase() }
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val genres: StateFlow<List<GenreSummary>> = combine(repository.genres, _minTrackDurationSec, allTracks) { repoGenres, minSec, tracks ->
        if (minSec <= 0) repoGenres
        else tracks.groupBy { it.genre.ifBlank { "Unknown Genre" } }
            .map { (genre, list) -> GenreSummary(genre = genre, trackCount = list.size) }
            .sortedBy { it.genre.lowercase() }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val favourites: StateFlow<List<TrackEntity>> = repository.favourites
        .filterByMinDuration()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val recentlyAdded: StateFlow<List<TrackEntity>> = repository.recentlyAdded
        .filterByMinDuration()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val mostPlayed: StateFlow<List<TrackEntity>> = repository.mostPlayed
        .filterByMinDuration()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val playHistory: StateFlow<List<TrackEntity>> = repository.playHistory
        .filterByMinDuration()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val playlists: StateFlow<List<PlaylistEntity>> = repository.playlists
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val playlistTrackCounts: StateFlow<Map<Long, Int>> = repository.playlistTrackCounts
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val eqPresets: StateFlow<List<EqPresetEntity>> = repository.eqPresets
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val safFolders: StateFlow<List<SafFolderEntity>> = repository.safFolders
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val excludedFolders: StateFlow<List<ExcludedFolderEntity>> = repository.excludedFolders
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val filteredTracks: StateFlow<List<TrackEntity>> = combine(allTracks, _searchQuery) { tracks, q ->
        if (q.isBlank()) tracks
        else tracks.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.artist.contains(q, ignoreCase = true) ||
                it.album.contains(q, ignoreCase = true)
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Pre-computed Library pivot sorting, art maps, alphabetical section headers, and folder models
    // kept warm eagerly on Dispatchers.Default so entering Collections never sorts on the main thread
    // and never flashes an empty placeholder on frame 1.
    private val albumsDerivedFlow = combine(
        combine(albums, _albumSort, _albumSortAsc, _searchQuery, _ignoreLeadingArticles) { list, sort, asc, q, ignoreArticles ->
            sortAlbums(list, sort, asc, q, ignoreArticles)
        },
        _albumsIsGrid,
        _albumSort
    ) { sorted, isGrid, sort ->
        val alpha = !isGrid && (sort == AlbumSortOption.NAME_ASC || sort == AlbumSortOption.NAME_DESC)
        Triple(
            sorted,
            if (alpha) buildSectionHeaderIndexMap(sorted) { it.album } else emptyMap(),
            buildGroupedRows(sorted, alpha) { it.album }
        )
    }.flowOn(Dispatchers.Default)

    private val artistsDerivedFlow = combine(
        combine(artists, _artistSort, _artistSortAsc, _searchQuery, _ignoreLeadingArticles) { list, sort, asc, q, ignoreArticles ->
            sortArtists(list, sort, asc, q, ignoreArticles)
        },
        _artistsIsGrid,
        _artistSort
    ) { sorted, isGrid, sort ->
        val alpha = !isGrid && (sort == ArtistSortOption.NAME_ASC || sort == ArtistSortOption.NAME_DESC)
        Triple(
            sorted,
            if (alpha) buildSectionHeaderIndexMap(sorted) { it.artist } else emptyMap(),
            buildGroupedRows(sorted, alpha) { it.artist }
        )
    }.flowOn(Dispatchers.Default)

    private val tracksDerivedFlow = combine(
        filteredTracks,
        _trackSort,
        _trackSortAsc
    ) { list, sort, asc ->
        val sorted = sortTracks(list, sort, asc)
        val alpha = sort == TrackSortOption.TITLE_ASC || sort == TrackSortOption.TITLE_DESC
        Triple(
            sorted,
            if (alpha) buildSectionHeaderIndexMap(sorted) { it.title } else emptyMap(),
            buildGroupedRows(sorted, alpha) { it.title }
        )
    }.flowOn(Dispatchers.Default)

    private val genresAndPlaylistsDerivedFlow = combine(
        combine(genres, _genreSort, _genreSortAsc, _searchQuery) { list, sort, asc, q ->
            sortGenres(list, sort, asc, q)
        },
        combine(playlists, playlistTrackCounts, _playlistSort, _playlistSortAsc, _searchQuery) { list, counts, sort, asc, q ->
            sortPlaylists(list, counts, sort, asc, q)
        }
    ) { sortedGenres, sortedPlaylists ->
        sortedGenres to sortedPlaylists
    }.flowOn(Dispatchers.Default)

    private val trackMapsAndFoldersFlow = combine(
        filteredTracks,
        safFolders
    ) { list, safs ->
        Triple(
            buildArtistArtUris(list),
            buildGenreArtUris(list),
            buildFolderRowModels(list, safs)
        )
    }.flowOn(Dispatchers.Default)

    val libraryDerivedState: StateFlow<LibraryDerivedState> = combine(
        albumsDerivedFlow,
        artistsDerivedFlow,
        tracksDerivedFlow,
        genresAndPlaylistsDerivedFlow,
        trackMapsAndFoldersFlow
    ) { albumsTriple, artistsTriple, tracksTriple, genresPlaylistsPair, mapsFoldersTriple ->
        LibraryDerivedState(
            sortedAlbums = albumsTriple.first,
            sortedArtists = artistsTriple.first,
            sortedTracks = tracksTriple.first,
            sortedGenres = genresPlaylistsPair.first,
            sortedPlaylists = genresPlaylistsPair.second,
            artistArtUris = mapsFoldersTriple.first,
            genreArtUris = mapsFoldersTriple.second,
            albumHeaderIndices = albumsTriple.second,
            artistHeaderIndices = artistsTriple.second,
            trackHeaderIndices = tracksTriple.second,
            albumRows = albumsTriple.third,
            artistRows = artistsTriple.third,
            trackRows = tracksTriple.third,
            folderModels = mapsFoldersTriple.third
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, LibraryDerivedState())

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scanProgress = MutableStateFlow(ScanProgress())
    val scanProgress: StateFlow<ScanProgress> = _scanProgress.asStateFlow()

    // DSP & Output Device
    private val _dspConfig = MutableStateFlow(dspProcessor.getConfig())
    val dspConfig: StateFlow<DspConfig> = _dspConfig.asStateFlow()

    val bitPerfectOutputMode: StateFlow<BitPerfectOutputMode> = combine(
        _dspConfig,
        _directUsbDriverEnabled
    ) { dsp, direct ->
        BitPerfectOutputMode.fromFlags(dsp.bitPerfectMode, direct)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, BitPerfectOutputMode.OFF)

    val spectrumBars: StateFlow<FloatArray> = dspProcessor.spectrumFlow
    val autoHeadroomDb: StateFlow<Float> = dspProcessor.autoHeadroomDbFlow
    val outputDevice: StateFlow<ActiveOutputDevice> = usbDacManager.outputDevice

    // Playback State
    private val _playback = MutableStateFlow(PlaybackUiState())
    val playback: StateFlow<PlaybackUiState> = _playback.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    val sleepTimerRemainingSec: StateFlow<Int> = playbackSettingsManager.sleepTimerRemainingSec

    val audioInspectionState: StateFlow<AudioInspectionState> = combine(
        combine(usbDacManager.telemetry, playbackSettingsManager.streamTelemetry) { u, s -> u to s },
        directUsbVolumeController.state,
        _dspConfig,
        _playback,
        _positionMs
    ) { (usbTel, streamTel), directUsbVol, dspCfg, pb, _ ->
        buildAudioInspectionState(usbTel, streamTel, directUsbVol, dspCfg, pb)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AudioInspectionState())

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var restoredOnce = false
    @Volatile
    private var uiForegroundActive = true
    private val controllerReady = MutableStateFlow(false)
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        startPositionTicker()
        observeAlbumArtColor()
        observePlaybackRestore()
        observeOutputDeviceProfileSwitch()
        observeDirectUsbVolumePersistence()
        observeDirectUsbReleaseNotices()
        registerMediaStoreObserver()
        viewModelScope.launch {
            delay(1500L)
            onHomeEntranceComplete()
        }
    }

    fun onHomeEntranceComplete() {
        if (_entranceCompleted.value) return
        _entranceCompleted.value = true
        ensureMediaControllerConnected()
        refreshArtworkCacheSize()
        _playback.value.currentTrack?.let { track ->
            if (_playback.value.lrcLines.isEmpty() && _playback.value.staticLyrics.isEmpty()) {
                loadLyricsForTrack(track)
            }
        }
        schedulePostStartupUpdateCheck()
    }

    private fun observeDirectUsbReleaseNotices() {
        viewModelScope.launch {
            playbackSettingsManager.directUsbReleaseNotice.collect { notice ->
                if (!notice.isNullOrBlank()) {
                    showAudioInspectionBanner(notice)
                    playbackSettingsManager.postDirectUsbReleaseNotice(null)
                }
            }
        }
    }

    private fun observeDirectUsbVolumePersistence() {
        viewModelScope.launch {
            directUsbVolumeController.state
                .map { it.percent }
                .distinctUntilChanged()
                .collectLatest { percent ->
                    if (!dspPrefsLoaded) return@collectLatest
                    delay(250L)
                    withContext(Dispatchers.IO) {
                        context.playbackDataStore.edit {
                            it[KEY_DIRECT_USB_VOLUME_PERCENT] = percent.coerceIn(0, 100)
                        }
                    }
                }
        }
    }

    private fun observeOutputDeviceProfileSwitch() {
        viewModelScope.launch {
            usbDacManager.outputDevice
                .map { it.deviceKey }
                .distinctUntilChanged()
                .collect { deviceKey ->
                    if (!dspPrefsLoaded || !_autoSwitchDsp.value) return@collect
                    val profile = _deviceProfiles.value[deviceKey] ?: return@collect
                    if (_dspConfig.value.bitPerfectMode) {
                        showDspBanner("TrueSource active — ${profile.label} for $deviceKey bypassed")
                    } else {
                        applyDeviceProfile(profile)
                        showDspBanner("loaded preset: ${profile.label} for $deviceKey")
                    }
                }
        }
    }

    private fun showDspBanner(message: String) {
        _dspBannerMessage.value = message
        viewModelScope.launch {
            delay(3000L)
            if (_dspBannerMessage.value == message) {
                _dspBannerMessage.value = null
            }
        }
    }

    private fun observeAlbumArtColor() {
        viewModelScope.launch {
            _entranceCompleted.filter { it }.first()
            _playback
                .map { it.currentTrack?.albumArtUri }
                .distinctUntilChanged()
                .collect { artUri ->
                    _albumDominantColor.value = if (artUri == null) {
                        null
                    } else {
                        extractAlbumAccentColor(context, artUri)
                    }
                }
        }
    }

    private suspend fun extractDominantColor(artUri: String): Color? {
        return try {
            val request = ImageRequest.Builder(context)
                .data(artUri)
                .size(48, 48)
                .allowHardware(false)
                .build()
            val result = Coil.imageLoader(context).execute(request) as? SuccessResult ?: return null
            val bitmap = (result.drawable as? BitmapDrawable)?.bitmap ?: return null
            computeDominantColor(bitmap)
        } catch (_: Exception) {
            null
        }
    }

    private fun computeDominantColor(bitmap: Bitmap): Color {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val hsv = FloatArray(3)
        var rSum = 0f
        var gSum = 0f
        var bSum = 0f
        var weightSum = 0f
        var fallbackR = 0L
        var fallbackG = 0L
        var fallbackB = 0L
        var count = 0L

        for (px in pixels) {
            val a = (px ushr 24) and 0xFF
            if (a < 128) continue
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            fallbackR += r
            fallbackG += g
            fallbackB += b
            count++

            android.graphics.Color.RGBToHSV(r, g, b, hsv)
            val sat = hsv[1]
            val value = hsv[2]
            if (value in 0.12f..0.92f && sat >= 0.18f) {
                val weight = sat * (1f - kotlin.math.abs(value - 0.55f))
                rSum += r * weight
                gSum += g * weight
                bSum += b * weight
                weightSum += weight
            }
        }

        if (weightSum > 0f) {
            return Color(
                red = (rSum / weightSum / 255f).coerceIn(0f, 1f),
                green = (gSum / weightSum / 255f).coerceIn(0f, 1f),
                blue = (bSum / weightSum / 255f).coerceIn(0f, 1f)
            )
        }
        if (count > 0L) {
            return Color(
                red = (fallbackR.toFloat() / count / 255f).coerceIn(0f, 1f),
                green = (fallbackG.toFloat() / count / 255f).coerceIn(0f, 1f),
                blue = (fallbackB.toFloat() / count / 255f).coerceIn(0f, 1f)
            )
        }
        return Color.Black
    }

    private fun ensureMediaControllerConnected() {
        if (controllerFuture != null || mediaController != null) return
        val token = SessionToken(context, ComponentName(context, MelodyPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener({
            val controller = runCatching { future.get() }.getOrNull() ?: return@addListener
            mediaController = controller
            controller.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    _playback.value = _playback.value.copy(isPlaying = isPlaying)
                    if (!isPlaying) {
                        persistPlaybackState(controller.currentPosition.coerceAtLeast(0L))
                    }
                }

                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    val keepMissingNotice = _playback.value.playbackError == MISSING_FILE_ERROR_MESSAGE &&
                        System.currentTimeMillis() < missingFileNoticeUntilMs
                    _playback.value = _playback.value.copy(
                        playbackError = if (keepMissingNotice) MISSING_FILE_ERROR_MESSAGE else null
                    )
                    syncCurrentTrackFromPlayer()
                }

                override fun onPlayerError(error: PlaybackException) {
                    android.util.Log.e("MelodyPlayback", "Player error", error)
                    if (isFileNotFoundPlaybackError(error)) {
                        handleMissingTrackPlaybackError(controller)
                        return
                    }
                    if (isPermissionDeniedPlaybackError(error)) {
                        val currentUri = _playback.value.currentTrack?.uri
                        val friendlyMessage = if (
                            !hasAudioStoragePermission() &&
                            currentUri?.startsWith("content://media/") == true
                        ) {
                            PERMISSION_REQUIRED_ERROR_MESSAGE
                        } else {
                            ACCESS_DENIED_ERROR_MESSAGE
                        }
                        _lastPlaybackError.value = friendlyMessage
                        _playback.value = _playback.value.copy(
                            isPlaying = false,
                            playbackError = friendlyMessage
                        )
                        return
                    }
                    val chain = generateSequence<Throwable>(error) { it.cause }
                        .joinToString(" -> ") { "${it.javaClass.simpleName}: ${it.message}" }
                    _lastPlaybackError.value = chain
                    _playback.value = _playback.value.copy(
                        isPlaying = false,
                        playbackError = chain
                    )
                }

                override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                    syncQueueFromPlayer(controller)
                }

                override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                    _playback.value = _playback.value.copy(shuffleEnabled = shuffleModeEnabled)
                    syncQueueFromPlayer(controller)
                }

                override fun onRepeatModeChanged(repeatMode: Int) {
                    _playback.value = _playback.value.copy(repeatMode = repeatMode)
                }
            })
            if (pendingControllerActions.isNotEmpty()) {
                val actions = pendingControllerActions.toList()
                pendingControllerActions.clear()
                actions.forEach { it(controller) }
            }
            controllerReady.value = true
        }, ContextCompat.getMainExecutor(context))
    }

    private fun hasAudioStoragePermission(): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun canAccessTrackUri(uriString: String): Boolean {
        if (uriString.startsWith("content://media/") && !hasAudioStoragePermission()) {
            return false
        }
        return try {
            context.contentResolver.openAssetFileDescriptor(Uri.parse(uriString), "r")?.use { true } ?: false
        } catch (_: SecurityException) {
            false
        } catch (_: FileNotFoundException) {
            false
        } catch (_: Throwable) {
            false
        }
    }

    private fun isPermissionDeniedPlaybackError(error: PlaybackException): Boolean {
        if (error.errorCode == PlaybackException.ERROR_CODE_IO_NO_PERMISSION) return true
        return generateSequence<Throwable>(error) { it.cause }.any { cause ->
            cause is SecurityException
        }
    }

    private fun isFileNotFoundPlaybackError(error: PlaybackException): Boolean {
        if (error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND) return true
        return generateSequence<Throwable>(error) { it.cause }.any { cause ->
            cause is FileNotFoundException ||
                cause.message?.contains("ENOENT", ignoreCase = true) == true
        }
    }

    private fun handleMissingTrackPlaybackError(controller: MediaController) {
        val failedIndex = controller.currentMediaItemIndex
        val updatedQueue = _playback.value.queue.toMutableList()
        val updatedIds = ensureQueueItemIds(_playback.value.queueItemIds, updatedQueue.size).toMutableList()
        val failedTrack = updatedQueue.getOrNull(failedIndex) ?: _playback.value.currentTrack
        val trackIdToDelete = failedTrack?.id ?: controller.currentMediaItem?.mediaId?.toLongOrNull()

        if (trackIdToDelete != null) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { repository.deleteTrackById(trackIdToDelete) }
            }
        }

        if (failedIndex in updatedQueue.indices) {
            updatedQueue.removeAt(failedIndex)
            updatedIds.removeAt(failedIndex)
        } else if (failedTrack != null) {
            val idxToRemove = updatedQueue.indexOfFirst { it.id == failedTrack.id }
            if (idxToRemove >= 0) {
                updatedQueue.removeAt(idxToRemove)
                updatedIds.removeAt(idxToRemove)
            }
        }

        if (failedIndex in 0 until controller.mediaItemCount) {
            controller.removeMediaItem(failedIndex)
        }

        _lastPlaybackError.value = MISSING_FILE_ERROR_MESSAGE
        missingFileNoticeUntilMs = System.currentTimeMillis() + 3500L

        if (controller.mediaItemCount > 0 && updatedQueue.isNotEmpty()) {
            val nextIndex = failedIndex.coerceIn(0, controller.mediaItemCount - 1)
            val nextTrack = updatedQueue.getOrNull(nextIndex)
            _playback.value = _playback.value.copy(
                queue = updatedQueue,
                queueItemIds = updatedIds,
                currentIndex = nextIndex,
                currentTrack = nextTrack,
                durationMs = nextTrack?.durationMs ?: 0L,
                playbackError = MISSING_FILE_ERROR_MESSAGE
            )
            controller.seekTo(nextIndex, 0L)
            controller.prepare()
            controller.play()
            viewModelScope.launch {
                delay(3500L)
                if (_playback.value.playbackError == MISSING_FILE_ERROR_MESSAGE &&
                    _playback.value.currentTrack != null
                ) {
                    _playback.value = _playback.value.copy(playbackError = null)
                }
            }
        } else {
            lyricsJob?.cancel()
            controller.stop()
            controller.clearMediaItems()
            _positionMs.value = 0L
            _playback.value = _playback.value.copy(
                isPlaying = false,
                queue = emptyList(),
                queueItemIds = emptyList(),
                currentIndex = -1,
                currentTrack = null,
                durationMs = 0L,
                lrcLines = emptyList(),
                staticLyrics = emptyList(),
                playbackError = MISSING_FILE_ERROR_MESSAGE
            )
        }
    }

    private fun registerMediaStoreObserver() {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                scheduleMediaStoreRescan()
            }
        }
        runCatching {
            context.contentResolver.registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                true,
                observer
            )
            mediaStoreObserver = observer
        }
    }

    private fun scheduleMediaStoreRescan() {
        mediaStoreDebounceJob?.cancel()
        mediaStoreDebounceJob = viewModelScope.launch {
            delay(MEDIASTORE_OBSERVER_DEBOUNCE_MS)
            if (activeScanJob?.isActive == true) {
                activeScanJob?.join()
            }
            rescanLibrary()
        }
    }

    private fun observePlaybackRestore() {
        viewModelScope.launch {
            combine(controllerReady, allTracks) { ready, tracks -> ready to tracks }
                .collect { (ready, tracks) ->
                    if (!ready || tracks.isEmpty() || restoredOnce) return@collect
                    val ctrl = mediaController ?: return@collect
                    if (ctrl.mediaItemCount > 0) {
                        restoredOnce = true
                        // Service is already alive with an active queue
                        val trackById = tracks.associateBy { it.id }
                        val activeQueue = ArrayList<TrackEntity>(ctrl.mediaItemCount)
                        val activeIds = ArrayList<Long>(ctrl.mediaItemCount)
                        val seenIds = HashSet<Long>(ctrl.mediaItemCount)
                        for (i in 0 until ctrl.mediaItemCount) {
                            val item = ctrl.getMediaItemAt(i)
                            val track = item.mediaId.toLongOrNull()?.let { trackById[it] } ?: continue
                            val rawUid = extractQueueSlotUid(item)
                            val uid = if (rawUid != null && seenIds.add(rawUid)) {
                                rawUid
                            } else {
                                allocateQueueSlotUid().also { seenIds.add(it) }
                            }
                            activeQueue.add(track)
                            activeIds.add(uid)
                        }
                        if (activeQueue.isNotEmpty()) {
                            _positionMs.value = ctrl.currentPosition.coerceAtLeast(0L)
                            _playback.value = _playback.value.copy(
                                queue = activeQueue,
                                queueItemIds = activeIds,
                                isPlaying = ctrl.isPlaying,
                                shuffleEnabled = ctrl.shuffleModeEnabled,
                                repeatMode = ctrl.repeatMode
                            )
                            syncCurrentTrackFromPlayer()
                        }
                    } else if (!userInitiatedPlayback) {
                        val completed = restorePlaybackState(ctrl, tracks)
                        if (completed) {
                            restoredOnce = true
                        }
                    } else {
                        restoredOnce = true
                    }
                }
        }
    }

    private suspend fun restorePlaybackState(ctrl: MediaController, tracks: List<TrackEntity>): Boolean {
        val prefs = withContext(Dispatchers.IO) {
            context.playbackDataStore.data.first()
        }
        val shouldResume = prefs[KEY_RESUME_ON_LAUNCH] ?: true
        if (!shouldResume) return true
        val lastTrackUri = prefs[KEY_LAST_TRACK_URI] ?: return true
        val hasAudioPerm = hasAudioStoragePermission()
        if (lastTrackUri.startsWith("content://media/") && !hasAudioPerm) {
            // Defer restore until audio permission is granted so we never prepare an unreadable URI.
            return false
        }
        val lastPosMs = (prefs[KEY_LAST_POSITION_MS] ?: 0L).coerceAtLeast(0L)
        val queueUrisStr = prefs[KEY_LAST_QUEUE_URIS].orEmpty()

        val restored = withContext(Dispatchers.Default) {
            val trackByUri = tracks
                .filter { hasAudioPerm || !it.uri.startsWith("content://media/") }
                .associateBy { it.uri }
            val restoredQueue = queueUrisStr.split("\n")
                .filter { it.isNotBlank() }
                .mapNotNull { trackByUri[it] }
                .ifEmpty { listOfNotNull(trackByUri[lastTrackUri]) }
            if (restoredQueue.isEmpty()) return@withContext null

            val startIdx = restoredQueue.indexOfFirst { it.uri == lastTrackUri }.coerceAtLeast(0)
            val track = restoredQueue[startIdx]
            val safePos = lastPosMs.coerceIn(0L, track.durationMs.coerceAtLeast(0L))
            val slotIds = List(restoredQueue.size) { allocateQueueSlotUid() }
            val items = restoredQueue.mapIndexed { idx, t -> t.toMediaItem(slotIds[idx]) }
            RestoredPlaybackData(restoredQueue, slotIds, startIdx, track, safePos, items)
        } ?: return true

        val canOpenTarget = withContext(Dispatchers.IO) {
            canAccessTrackUri(restored.track.uri)
        }
        if (!canOpenTarget) {
            // Skip stale or inaccessible restored tracks without surfacing a launch error banner.
            return true
        }

        // Re-check on main thread right before mutating MediaController so user-initiated playback
        // started while suspending is never overwritten. (Do NOT check _playback.currentTrack != null
        // because loadInitialPreferences preloads lastTrack into UI state before MediaController loads.)
        if (ctrl.mediaItemCount > 0 || ctrl.isPlaying || userInitiatedPlayback) return true

        ctrl.setMediaItems(restored.items, restored.startIdx, restored.safePos)
        ctrl.prepare()

        _positionMs.value = restored.safePos
        _playback.value = _playback.value.copy(
            isPlaying = false,
            queue = restored.queue,
            queueItemIds = restored.queueItemIds,
            currentIndex = restored.startIdx,
            currentTrack = restored.track,
            durationMs = restored.track.durationMs
        )
        mutateDspConfig {
            it.copy(
                currentTrackReplayGainDb = restored.track.replayGainTrackDb,
                currentAlbumReplayGainDb = restored.track.replayGainAlbumDb
            )
        }
        loadLyricsForTrack(restored.track)
        return true
    }

    private data class RestoredPlaybackData(
        val queue: List<TrackEntity>,
        val queueItemIds: List<Long>,
        val startIdx: Int,
        val track: TrackEntity,
        val safePos: Long,
        val items: List<MediaItem>
    )

    private fun persistPlaybackState(positionOverrideMs: Long? = null) {
        val state = _playback.value
        val track = state.currentTrack ?: return
        val posMs = (positionOverrideMs ?: _positionMs.value).coerceAtLeast(0L)
        val queueSnapshot = state.queue
        persistScope.launch {
            val queueUris = queueSnapshot.joinToString("\n") { it.uri }
            context.playbackDataStore.edit { prefs ->
                prefs[KEY_LAST_TRACK_URI] = track.uri
                prefs[KEY_LAST_POSITION_MS] = posMs
                prefs[KEY_LAST_QUEUE_URIS] = queueUris
            }
        }
    }

    fun setVisualizerActive(active: Boolean) {
        dspProcessor.visualizerActive = active
    }

    fun setUiForegroundActive(active: Boolean) {
        val wasForeground = uiForegroundActive
        uiForegroundActive = active
        if (!active && wasForeground) {
            dspProcessor.visualizerActive = false
            val ctrl = mediaController
            if (ctrl != null && ctrl.isPlaying) {
                persistPlaybackState(ctrl.currentPosition.coerceAtLeast(0L))
            }
        }
    }

    private fun startPositionTicker() {
        viewModelScope.launch {
            var tick = 0
            while (true) {
                if (!uiForegroundActive) {
                    delay(1000L)
                    continue
                }
                val ctrl = mediaController
                if (ctrl != null && ctrl.isPlaying) {
                    val pos = ctrl.currentPosition.coerceAtLeast(0L)
                    _positionMs.value = pos
                    val dur = ctrl.duration.coerceAtLeast(0L)
                    if (dur > 0L && dur != _playback.value.durationMs) {
                        _playback.value = _playback.value.copy(durationMs = dur)
                    }
                    tick++
                    if (tick % 20 == 0) {
                        persistPlaybackState(pos)
                    }
                }
                delay(250L)
            }
        }
    }

    private fun allocateQueueSlotUid(): Long = nextQueueSlotUid.getAndIncrement()

    private fun extractQueueSlotUid(item: MediaItem): Long? =
        item.mediaMetadata.extras?.getLong(EXTRA_QUEUE_SLOT_UID, -1L)?.takeIf { it > 0L }

    private fun ensureQueueItemIds(existing: List<Long>, size: Int): List<Long> {
        if (existing.size == size) return existing
        val result = ArrayList<Long>(size)
        val seen = HashSet<Long>(size)
        for (i in 0 until size) {
            val candidate = existing.getOrNull(i)
            val uid = if (candidate != null && candidate > 0L && seen.add(candidate)) {
                candidate
            } else {
                allocateQueueSlotUid().also { seen.add(it) }
            }
            result.add(uid)
        }
        return result
    }

    private fun syncQueueFromPlayer(ctrl: MediaController) {
        val count = ctrl.mediaItemCount
        if (count == 0) return
        val cur = _playback.value
        val lookup = HashMap<Long, TrackEntity>(allTracks.value.size + cur.queue.size)
        allTracks.value.forEach { lookup[it.id] = it }
        cur.queue.forEach { lookup[it.id] = it }
        val resolved = ArrayList<TrackEntity>(count)
        val resolvedIds = ArrayList<Long>(count)
        val seenUids = HashSet<Long>(count)
        for (i in 0 until count) {
            val item = ctrl.getMediaItemAt(i)
            val id = item.mediaId.toLongOrNull() ?: return
            val track = lookup[id] ?: return
            val embeddedUid = extractQueueSlotUid(item)
            val fallbackExistingUid = if (cur.queue.getOrNull(i)?.id == id) cur.queueItemIds.getOrNull(i) else null
            val uid = when {
                embeddedUid != null && seenUids.add(embeddedUid) -> embeddedUid
                fallbackExistingUid != null && fallbackExistingUid > 0L && seenUids.add(fallbackExistingUid) -> fallbackExistingUid
                else -> allocateQueueSlotUid().also { seenUids.add(it) }
            }
            resolved.add(track)
            resolvedIds.add(uid)
        }
        val rawIdx = ctrl.currentMediaItemIndex
        val safeIdx = if (rawIdx in resolved.indices) rawIdx else cur.currentIndex.coerceIn(0, resolved.lastIndex)
        val currentTrack = resolved.getOrNull(safeIdx)
        if (resolved != cur.queue ||
            resolvedIds != cur.queueItemIds ||
            safeIdx != cur.currentIndex ||
            currentTrack?.id != cur.currentTrack?.id
        ) {
            _playback.value = cur.copy(
                queue = resolved,
                queueItemIds = resolvedIds,
                currentIndex = safeIdx,
                currentTrack = currentTrack ?: cur.currentTrack,
                durationMs = currentTrack?.durationMs ?: cur.durationMs
            )
        }
    }

    private fun syncCurrentTrackFromPlayer() {
        val ctrl = mediaController ?: return
        syncQueueFromPlayer(ctrl)
        val idx = ctrl.currentMediaItemIndex
        val q = _playback.value.queue
        val track = q.getOrNull(idx)
        _playback.value = _playback.value.copy(
            currentIndex = idx,
            currentTrack = track,
            durationMs = track?.durationMs ?: ctrl.duration.coerceAtLeast(0L)
        )
        if (track != null) {
            mutateDspConfig {
                it.copy(
                    currentTrackReplayGainDb = track.replayGainTrackDb,
                    currentAlbumReplayGainDb = track.replayGainAlbumDb
                )
            }
            loadLyricsForTrack(track)
            viewModelScope.launch { repository.recordPlay(track.id) }
            persistPlaybackState(ctrl.currentPosition.coerceAtLeast(0L))
        }
    }

    private fun TrackEntity.toMediaItem(slotUid: Long = allocateQueueSlotUid()): MediaItem {
        val mediaArtUri = if (!albumArtUri.isNullOrBlank()) {
            com.melody.app.data.scanner.TrackArtworkFetcher.registerTrackArtUri(id, albumArtUri)
            com.melody.app.data.scanner.TrackArtworkFetcher.buildContentUri(context.packageName, id)
        } else {
            null
        }
        val extras = Bundle().apply {
            putLong(EXTRA_QUEUE_SLOT_UID, slotUid)
        }
        return MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(Uri.parse(uri))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .setArtworkUri(mediaArtUri)
                    .setExtras(extras)
                    .build()
            )
            .build()
    }

    private fun loadLyricsForTrack(track: TrackEntity) {
        lyricsJob?.cancel()
        if (!_localLyrics.value) {
            _playback.value = _playback.value.copy(lrcLines = emptyList(), staticLyrics = emptyList())
            return
        }
        lyricsJob = viewModelScope.launch {
            val resolved = withContext(Dispatchers.IO) {
                // (a) Matching .lrc sidecar or linked .lrc file
                val sidecarFile = track.lrcPath?.let { File(it) }?.takeIf { it.exists() }
                if (sidecarFile != null) {
                    val raw = runCatching { sidecarFile.readText() }.getOrNull().orEmpty()
                    val parsed = LrcParser.parse(raw)
                    if (parsed.isNotEmpty()) {
                        return@withContext ExtractedLyrics.Synced(parsed)
                    }
                    val plain = raw.lines().map { it.trimEnd() }
                    if (plain.any { it.isNotBlank() }) {
                        return@withContext ExtractedLyrics.Unsynced(plain)
                    }
                }
                // (b) Embedded SYLT / USLT / Vorbis LYRICS tags
                EmbeddedLyricsExtractor.extract(context, track.uri)
            }
            if (!_localLyrics.value || _playback.value.currentTrack?.id != track.id) return@launch
            when (resolved) {
                is ExtractedLyrics.Synced -> _playback.value = _playback.value.copy(
                    lrcLines = resolved.lines,
                    staticLyrics = emptyList()
                )
                is ExtractedLyrics.Unsynced -> _playback.value = _playback.value.copy(
                    lrcLines = emptyList(),
                    staticLyrics = resolved.lines
                )
                null -> _playback.value = _playback.value.copy(
                    lrcLines = emptyList(),
                    staticLyrics = emptyList()
                )
            }
        }
    }

    fun importLrcForCurrentTrack(uri: Uri) {
        val track = _playback.value.currentTrack ?: return
        viewModelScope.launch {
            val destPath = withContext(Dispatchers.IO) {
                val lyricsDir = File(context.filesDir, "lyrics").apply { mkdirs() }
                val dest = File(lyricsDir, "track_${track.id}.lrc")
                val copied = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        dest.outputStream().use { output -> input.copyTo(output) }
                    } != null
                }.getOrDefault(false)
                if (copied) {
                    repository.updateTrackLrcPath(track.id, dest.absolutePath)
                    dest.absolutePath
                } else null
            }
            if (destPath != null) {
                val liveCurrent = _playback.value.currentTrack
                if (liveCurrent != null && liveCurrent.id == track.id) {
                    val updatedTrack = liveCurrent.copy(lrcPath = destPath)
                    _playback.value = _playback.value.copy(currentTrack = updatedTrack)
                    loadLyricsForTrack(updatedTrack)
                }
            }
        }
    }

    private inline fun withController(crossinline block: (MediaController) -> Unit) {
        val ctrl = mediaController
        if (ctrl != null) {
            block(ctrl)
        } else {
            pendingControllerActions.add { connected -> block(connected) }
            ensureMediaControllerConnected()
        }
    }

    fun handleTrackTap(tracks: List<TrackEntity>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        val safeIdx = startIndex.coerceIn(0, tracks.lastIndex)
        when (_trackTapBehavior.value) {
            TrackTapBehavior.PLAY_ALL_FROM_HERE -> playTracks(tracks, safeIdx)
            TrackTapBehavior.PLAY_SINGLE_TRACK -> playTracks(listOf(tracks[safeIdx]), 0)
            TrackTapBehavior.PLAY_NEXT -> {
                if (_playback.value.currentTrack == null) {
                    playTracks(listOf(tracks[safeIdx]), 0)
                } else {
                    playNext(listOf(tracks[safeIdx]))
                }
            }
        }
    }

    fun playTracks(tracks: List<TrackEntity>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        userInitiatedPlayback = true
        val safeIdx = startIndex.coerceIn(0, tracks.lastIndex)
        val slotIds = List(tracks.size) { allocateQueueSlotUid() }
        val shuffleActive = mediaController?.shuffleModeEnabled == true
        _playback.value = _playback.value.copy(
            queue = tracks,
            queueItemIds = slotIds,
            currentIndex = if (shuffleActive) 0 else safeIdx,
            currentTrack = tracks[safeIdx],
            durationMs = tracks[safeIdx].durationMs
        )
        withController { ctrl ->
            val items = tracks.mapIndexed { idx, t -> t.toMediaItem(slotIds[idx]) }
            ctrl.setMediaItems(items, safeIdx, 0L)
            ctrl.prepare()
            ctrl.play()
            syncCurrentTrackFromPlayer()
        }
    }

    fun togglePlayPause() {
        withController { ctrl ->
            if (ctrl.isPlaying) ctrl.pause() else ctrl.play()
        }
    }

    fun skipNext() {
        withController { it.seekToNextMediaItem() }
    }

    fun skipPrevious() {
        withController { it.seekToPreviousMediaItem() }
    }

    fun skipToQueueIndex(index: Int) {
        val queue = _playback.value.queue
        if (index !in queue.indices) return
        withController { ctrl ->
            if (index < ctrl.mediaItemCount) {
                ctrl.seekTo(index, 0L)
                if (!ctrl.isPlaying) ctrl.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val safePos = positionMs.coerceAtLeast(0L)
        _positionMs.value = safePos
        persistPlaybackState(safePos)
        withController { it.seekTo(safePos) }
    }

    fun toggleShuffle() {
        withController { ctrl ->
            ctrl.shuffleModeEnabled = !ctrl.shuffleModeEnabled
        }
    }

    fun cycleRepeatMode() {
        withController { ctrl ->
            ctrl.repeatMode = when (ctrl.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }

    fun removeFromQueue(index: Int) {
        val ctrl = mediaController ?: return
        val q = _playback.value.queue.toMutableList()
        val ids = ensureQueueItemIds(_playback.value.queueItemIds, q.size).toMutableList()
        if (index !in q.indices) return
        userInitiatedPlayback = true
        q.removeAt(index)
        ids.removeAt(index)
        ctrl.removeMediaItem(index)
        _playback.value = _playback.value.copy(
            queue = q,
            queueItemIds = ids,
            currentIndex = ctrl.currentMediaItemIndex
        )
    }

    fun insertQueueItem(index: Int, track: TrackEntity) {
        val ctrl = mediaController ?: return
        userInitiatedPlayback = true
        val q = _playback.value.queue.toMutableList()
        val ids = ensureQueueItemIds(_playback.value.queueItemIds, q.size).toMutableList()
        val safeIdx = index.coerceIn(0, q.size)
        val freshUid = allocateQueueSlotUid()
        q.add(safeIdx, track)
        ids.add(safeIdx, freshUid)
        ctrl.addMediaItem(safeIdx, track.toMediaItem(freshUid))
        if (ctrl.playbackState == Player.STATE_IDLE) {
            ctrl.prepare()
        }
        _playback.value = _playback.value.copy(
            queue = q,
            queueItemIds = ids,
            currentIndex = ctrl.currentMediaItemIndex
        )
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val ctrl = mediaController ?: return
        val q = _playback.value.queue.toMutableList()
        val ids = ensureQueueItemIds(_playback.value.queueItemIds, q.size).toMutableList()
        if (fromIndex !in q.indices || toIndex !in q.indices || fromIndex == toIndex) return
        userInitiatedPlayback = true
        val moved = q.removeAt(fromIndex)
        val movedId = ids.removeAt(fromIndex)
        q.add(toIndex, moved)
        ids.add(toIndex, movedId)
        ctrl.moveMediaItem(fromIndex, toIndex)
        _playback.value = _playback.value.copy(
            queue = q,
            queueItemIds = ids,
            currentIndex = ctrl.currentMediaItemIndex
        )
    }

    fun clearQueue() {
        val ctrl = mediaController ?: return
        userInitiatedPlayback = true
        lyricsJob?.cancel()
        ctrl.clearMediaItems()
        _positionMs.value = 0L
        _playback.value = _playback.value.copy(
            isPlaying = false,
            queue = emptyList(),
            queueItemIds = emptyList(),
            currentIndex = -1,
            currentTrack = null,
            durationMs = 0L,
            lrcLines = emptyList(),
            staticLyrics = emptyList()
        )
    }

    fun playNext(tracks: List<TrackEntity>) {
        if (tracks.isEmpty()) return
        userInitiatedPlayback = true
        withController { ctrl ->
            val q = _playback.value.queue.toMutableList()
            if (q.isEmpty() || ctrl.mediaItemCount == 0) {
                playTracks(tracks, 0)
                return@withController
            }
            val ids = ensureQueueItemIds(_playback.value.queueItemIds, q.size).toMutableList()
            val insertIdx = (ctrl.currentMediaItemIndex + 1).coerceIn(0, q.size)
            val newIds = List(tracks.size) { allocateQueueSlotUid() }
            val items = tracks.mapIndexed { idx, t -> t.toMediaItem(newIds[idx]) }
            q.addAll(insertIdx, tracks)
            ids.addAll(insertIdx, newIds)
            ctrl.addMediaItems(insertIdx, items)
            _playback.value = _playback.value.copy(queue = q, queueItemIds = ids)
        }
    }

    fun addToQueue(tracks: List<TrackEntity>) {
        if (tracks.isEmpty()) return
        userInitiatedPlayback = true
        withController { ctrl ->
            val q = _playback.value.queue.toMutableList()
            if (q.isEmpty() || ctrl.mediaItemCount == 0) {
                playTracks(tracks, 0)
                return@withController
            }
            val ids = ensureQueueItemIds(_playback.value.queueItemIds, q.size).toMutableList()
            val newIds = List(tracks.size) { allocateQueueSlotUid() }
            val items = tracks.mapIndexed { idx, t -> t.toMediaItem(newIds[idx]) }
            q.addAll(tracks)
            ids.addAll(newIds)
            ctrl.addMediaItems(items)
            _playback.value = _playback.value.copy(queue = q, queueItemIds = ids)
        }
    }

    fun clearQueueAfterCurrent() {
        val ctrl = mediaController ?: return
        val currentIdx = ctrl.currentMediaItemIndex
        val q = _playback.value.queue
        val ids = ensureQueueItemIds(_playback.value.queueItemIds, q.size)
        if (currentIdx + 1 < q.size) {
            userInitiatedPlayback = true
            ctrl.removeMediaItems(currentIdx + 1, q.size)
            _playback.value = _playback.value.copy(
                queue = q.subList(0, currentIdx + 1).toList(),
                queueItemIds = ids.subList(0, currentIdx + 1).toList()
            )
        }
    }

    fun saveQueueAsPlaylist(name: String) {
        val ids = _playback.value.queue.map { it.id }.distinct()
        if (ids.isEmpty() || name.isBlank()) return
        viewModelScope.launch { repository.createPlaylist(name.trim(), ids) }
    }

    fun createPlaylist(
        name: String,
        trackIds: List<Long> = emptyList(),
        onCreated: ((Long) -> Unit)? = null
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val newId = repository.createPlaylist(trimmed, trackIds)
            onCreated?.invoke(newId)
        }
    }

    fun renamePlaylist(playlistId: Long, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch { repository.renamePlaylist(playlistId, trimmed) }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch { repository.deletePlaylist(playlistId) }
    }

    fun setPlaylistPinned(playlistId: Long, pinned: Boolean, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = repository.setPlaylistPinned(playlistId, pinned)
            onResult(ok)
        }
    }

    fun playlistTracks(playlistId: Long) = repository.playlistTracks(playlistId)

    fun addTracksToPlaylist(playlistId: Long, trackIds: List<Long>) {
        if (trackIds.isEmpty()) return
        viewModelScope.launch { repository.addTracksToPlaylist(playlistId, trackIds) }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch { repository.removeTrackFromPlaylist(playlistId, trackId) }
    }

    fun removeTracksFromPlaylist(playlistId: Long, trackIds: List<Long>) {
        if (trackIds.isEmpty()) return
        viewModelScope.launch {
            trackIds.forEach { trackId ->
                repository.removeTrackFromPlaylist(playlistId, trackId)
            }
        }
    }

    fun reorderPlaylistTracks(playlistId: Long, orderedTrackIds: List<Long>) {
        if (orderedTrackIds.isEmpty()) return
        viewModelScope.launch {
            repository.reorderPlaylistTracks(playlistId, orderedTrackIds)
        }
    }

    fun setPlaylistArtFromUri(playlistId: Long, sourceUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val artDir = File(context.filesDir, "playlist_art").apply { mkdirs() }
            artDir.listFiles { file -> file.name.startsWith("playlist_${playlistId}_") }
                ?.forEach { it.delete() }
            val dest = File(artDir, "playlist_${playlistId}_${System.currentTimeMillis()}.jpg")
            val copied = runCatching {
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                } != null
            }.getOrDefault(false)
            if (copied) {
                repository.updatePlaylistCoverArt(playlistId, Uri.fromFile(dest).toString())
            }
        }
    }

    fun clearPlaylistArt(playlistId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val artDir = File(context.filesDir, "playlist_art")
            artDir.listFiles { file -> file.name.startsWith("playlist_${playlistId}_") }
                ?.forEach { it.delete() }
            repository.updatePlaylistCoverArt(playlistId, null)
        }
    }

    fun setSleepTimer(
        minutes: Int,
        finishCurrentSong: Boolean = _sleepTimerFinishCurrentSong.value
    ) {
        if (minutes > 0 || finishCurrentSong) {
            ensureMediaControllerConnected()
        }
        playbackSettingsManager.requestSleepTimer(minutes, finishCurrentSong)
    }

    fun toggleFavourite(track: TrackEntity) {
        viewModelScope.launch {
            val nextFav = repository.toggleFavourite(track)
            val liveCurrent = _playback.value.currentTrack
            if (liveCurrent != null && liveCurrent.id == track.id) {
                _playback.value = _playback.value.copy(
                    currentTrack = liveCurrent.copy(isFavourite = nextFav)
                )
            }
        }
    }

    fun removeFavourites(trackIds: List<Long>) {
        if (trackIds.isEmpty()) return
        viewModelScope.launch {
            repository.removeFavourites(trackIds)
            val current = _playback.value.currentTrack
            if (current != null && current.id in trackIds && current.isFavourite) {
                _playback.value = _playback.value.copy(
                    currentTrack = current.copy(isFavourite = false, favouriteOrder = 0)
                )
            }
        }
    }

    fun reorderFavourites(orderedTrackIds: List<Long>) {
        if (orderedTrackIds.isEmpty()) return
        viewModelScope.launch {
            repository.reorderFavourites(orderedTrackIds)
        }
    }

    // Library actions
    fun setSearchQuery(query: String) {
        if (query != _searchQuery.value) {
            resetCollectionScrollAnchor(CollectionScrollSlot.ALBUMS_GRID)
            resetCollectionScrollAnchor(CollectionScrollSlot.ALBUMS_LIST)
            resetCollectionScrollAnchor(CollectionScrollSlot.ARTISTS_GRID)
            resetCollectionScrollAnchor(CollectionScrollSlot.ARTISTS_LIST)
            resetCollectionScrollAnchor(CollectionScrollSlot.TRACKS)
            resetCollectionScrollAnchor(CollectionScrollSlot.GENRES_GRID)
            resetCollectionScrollAnchor(CollectionScrollSlot.GENRES_LIST)
            resetCollectionScrollAnchor(CollectionScrollSlot.PLAYLISTS)
        }
        _searchQuery.value = query
    }

    fun markStartupAutoScanConsumed() {
        hasAutoScannedThisProcess.set(true)
    }

    fun autoScanIfEnabled() {
        if (startupScanJob?.isActive == true || scanMutex.isLocked) return
        if (!hasAutoScannedThisProcess.compareAndSet(false, true)) return
        startupScanJob = viewModelScope.launch {
            delay(450L)
            val enabled = withContext(Dispatchers.IO) {
                context.playbackDataStore.data.first()[KEY_AUTO_SCAN_ON_STARTUP] ?: true
            }
            if (enabled && scanMutex.tryLock()) {
                try {
                    activeScanJob = coroutineContext[Job]
                    performRescanLibraryLocked()
                } finally {
                    scanMutex.unlock()
                }
            }
        }
    }

    fun onAudioPermissionGranted() {
        if (_playback.value.playbackError == PERMISSION_REQUIRED_ERROR_MESSAGE) {
            _playback.value = _playback.value.copy(playbackError = null)
        }
        rescanLibrary()
        if (!restoredOnce && !userInitiatedPlayback) {
            val ctrl = mediaController
            val tracks = allTracks.value
            if (controllerReady.value && ctrl != null && tracks.isNotEmpty() && ctrl.mediaItemCount == 0) {
                viewModelScope.launch {
                    if (restorePlaybackState(ctrl, tracks)) {
                        restoredOnce = true
                    }
                }
            }
        }
    }

    fun rescanLibrary() {
        if (!scanMutex.tryLock()) return
        activeScanJob = viewModelScope.launch {
            try {
                performRescanLibraryLocked()
            } finally {
                scanMutex.unlock()
            }
        }
    }

    private suspend fun performRescanLibraryLocked() {
        _isScanning.value = true
        _scanProgress.value = ScanProgress(isScanning = true, scanned = 0, total = 0)
        try {
            withContext(Dispatchers.IO) {
                repository.rescanLibrary(
                    albumArtPriority = _albumArtPriority.value,
                    onProgress = { scanned, total ->
                        _scanProgress.value = ScanProgress(
                            isScanning = true,
                            scanned = scanned,
                            total = total
                        )
                    }
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            android.util.Log.e("MelodyViewModel", "Library rescan failed", t)
        } finally {
            _isScanning.value = false
            _scanProgress.value = ScanProgress()
        }
    }

    fun addSafFolder(uri: Uri, displayName: String) {
        viewModelScope.launch {
            scanMutex.withLock {
                activeScanJob = coroutineContext[Job]
                _isScanning.value = true
                _scanProgress.value = ScanProgress(isScanning = true, scanned = 0, total = 0)
                try {
                    withContext(Dispatchers.IO) {
                        repository.addSafFolder(
                            treeUri = uri.toString(),
                            displayName = displayName,
                            albumArtPriority = _albumArtPriority.value,
                            onProgress = { scanned, total ->
                                _scanProgress.value = ScanProgress(
                                    isScanning = true,
                                    scanned = scanned,
                                    total = total
                                )
                            }
                        )
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    android.util.Log.e("MelodyViewModel", "SAF folder scan failed", t)
                } finally {
                    _isScanning.value = false
                    _scanProgress.value = ScanProgress()
                }
            }
        }
    }

    fun removeSafFolder(treeUri: String) {
        viewModelScope.launch { repository.removeSafFolder(treeUri) }
    }

    fun addExcludedFolder(path: String) {
        viewModelScope.launch { repository.addExcludedFolder(path) }
    }

    fun removeExcludedFolder(path: String) {
        viewModelScope.launch {
            repository.removeExcludedFolder(path, rescan = false)
            scanMutex.withLock {
                activeScanJob = coroutineContext[Job]
                performRescanLibraryLocked()
            }
        }
    }

    private var eqPersistJob: Job? = null

    // DSP actions
    private fun mutateDspConfig(transform: (DspConfig) -> DspConfig) {
        var prev: DspConfig
        var next: DspConfig
        do {
            prev = _dspConfig.value
            next = transform(prev)
        } while (!_dspConfig.compareAndSet(prev, next))
        applyDspConfigSideEffects(prev, next)
    }

    fun setEqEnabled(enabled: Boolean) = mutateDspConfig { it.copy(eqEnabled = enabled) }

    fun setCrossfeedEnabled(enabled: Boolean) = mutateDspConfig { it.copy(crossfeedEnabled = enabled) }

    fun setCrossfeedLevel(level: Float) =
        mutateDspConfig { it.copy(crossfeedLevel = level.coerceIn(0f, 0.75f)) }

    fun setStereoBalance(balance: Float) =
        mutateDspConfig { it.copy(balance = balance.coerceIn(-1f, 1f)) }

    fun updateDspConfig(newConfig: DspConfig) {
        mutateDspConfig { newConfig }
    }

    private fun applyDspConfigSideEffects(prev: DspConfig, newConfig: DspConfig) {
        dspProcessor.updateConfig(newConfig)
        if (prev.bitPerfectMode != newConfig.bitPerfectMode) {
            playbackSettingsManager.update { it.copy(bitPerfectMode = newConfig.bitPerfectMode) }
            viewModelScope.launch(Dispatchers.IO) {
                context.playbackDataStore.edit { it[KEY_BIT_PERFECT_MODE] = newConfig.bitPerfectMode }
            }
        }
        if (prev.replayGainMode != newConfig.replayGainMode) {
            viewModelScope.launch(Dispatchers.IO) {
                context.playbackDataStore.edit { it[KEY_REPLAY_GAIN_MODE] = newConfig.replayGainMode.name }
            }
        }
        if (prev.replayGainPreAmpDb != newConfig.replayGainPreAmpDb) {
            viewModelScope.launch(Dispatchers.IO) {
                context.playbackDataStore.edit { it[KEY_REPLAY_GAIN_PREAMP] = newConfig.replayGainPreAmpDb }
            }
        }
        if (prev.softLimiterEnabled != newConfig.softLimiterEnabled) {
            _softLimiterEnabled.value = newConfig.softLimiterEnabled
            viewModelScope.launch(Dispatchers.IO) {
                context.playbackDataStore.edit { it[KEY_SOFT_LIMITER_ENABLED] = newConfig.softLimiterEnabled }
            }
        }
        if (prev.eqEnabled != newConfig.eqEnabled ||
            prev.eqMode != newConfig.eqMode ||
            prev.bands != newConfig.bands ||
            prev.preAmpDb != newConfig.preAmpDb ||
            prev.parametricBands != newConfig.parametricBands ||
            prev.parametricPreAmpDb != newConfig.parametricPreAmpDb ||
            prev.autoPreAmpEnabled != newConfig.autoPreAmpEnabled ||
            prev.crossfeedEnabled != newConfig.crossfeedEnabled ||
            prev.crossfeedLevel != newConfig.crossfeedLevel ||
            prev.balance != newConfig.balance ||
            prev.monoDownmixEnabled != newConfig.monoDownmixEnabled
        ) {
            eqPersistJob?.cancel()
            eqPersistJob = viewModelScope.launch(Dispatchers.IO) {
                delay(200L)
                context.playbackDataStore.edit { prefs ->
                    prefs[KEY_EQ_ENABLED] = newConfig.eqEnabled
                    prefs[KEY_EQ_MODE] = newConfig.eqMode.name
                    prefs[KEY_EQ_BANDS_JSON] = serializeBands(newConfig.bands)
                    prefs[KEY_EQ_PREAMP_DB] = newConfig.preAmpDb
                    prefs[KEY_PEQ_BANDS_JSON] = serializeParametricBandsJson(newConfig.parametricBands)
                    prefs[KEY_PEQ_PREAMP_DB] = newConfig.parametricPreAmpDb
                    prefs[KEY_EQ_AUTO_PREAMP] = newConfig.autoPreAmpEnabled
                    prefs[KEY_CROSSFEED_ENABLED] = newConfig.crossfeedEnabled
                    prefs[KEY_CROSSFEED_LEVEL] = newConfig.crossfeedLevel
                    prefs[KEY_STEREO_BALANCE] = newConfig.balance
                    prefs[KEY_MONO_DOWNMIX] = newConfig.monoDownmixEnabled
                }
            }
        }
    }

    private fun setActivePresetName(name: String?) {
        _activePresetName.value = name
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { prefs ->
                prefs[KEY_ACTIVE_EQ_PRESET] = name.orEmpty()
            }
        }
    }

    fun setEqBandGain(index: Int, gainDb: Float) {
        setActivePresetName(null)
        val updated = _dspConfig.value.bands.map {
            if (it.index == index) it.copy(gainDb = gainDb.coerceIn(-12f, 12f)) else it
        }
        updateDspConfig(_dspConfig.value.copy(eqMode = EqMode.GRAPHIC, bands = updated))
    }

    fun setEqBandFrequency(index: Int, freqHz: Float) {
        setActivePresetName(null)
        val updated = _dspConfig.value.bands.map {
            if (it.index == index) it.copy(frequencyHz = freqHz.coerceIn(20f, 20000f)) else it
        }
        updateDspConfig(_dspConfig.value.copy(bands = updated))
    }

    fun setEqBandQ(index: Int, q: Float) {
        setActivePresetName(null)
        val updated = _dspConfig.value.bands.map {
            if (it.index == index) it.copy(q = q.coerceIn(0.3f, 10.0f)) else it
        }
        updateDspConfig(_dspConfig.value.copy(bands = updated))
    }

    fun setEqBandType(index: Int, type: EqFilterType) {
        setActivePresetName(null)
        val updated = _dspConfig.value.bands.map {
            if (it.index == index) it.copy(type = type) else it
        }
        updateDspConfig(_dspConfig.value.copy(bands = updated))
    }

    fun setEqBandEnabled(index: Int, enabled: Boolean) {
        setActivePresetName(null)
        val updated = _dspConfig.value.bands.map {
            if (it.index == index) it.copy(enabled = enabled) else it
        }
        updateDspConfig(_dspConfig.value.copy(bands = updated))
    }

    fun setPreAmpDb(db: Float) {
        setActivePresetName(null)
        updateDspConfig(_dspConfig.value.copy(eqMode = EqMode.GRAPHIC, preAmpDb = db.coerceIn(-12f, 12f)))
    }

    fun setAutoPreAmpEnabled(enabled: Boolean) {
        updateDspConfig(_dspConfig.value.copy(autoPreAmpEnabled = enabled))
    }

    fun setMonoDownmixEnabled(enabled: Boolean) {
        updateDspConfig(_dspConfig.value.copy(monoDownmixEnabled = enabled))
    }

    fun resetEffects() {
        updateDspConfig(
            _dspConfig.value.copy(
                replayGainMode = ReplayGainMode.OFF,
                replayGainPreAmpDb = 0f,
                softLimiterEnabled = true,
                crossfeedEnabled = false,
                crossfeedLevel = 0.35f,
                balance = 0f,
                monoDownmixEnabled = false
            )
        )
    }

    fun applyBuiltInEqPreset(name: String, gains: FloatArray) {
        val defaults = DspConfig.defaultEqBands()
        val updated = defaults.mapIndexed { idx, band ->
            val g = gains.getOrElse(idx) { 0f }.coerceIn(-12f, 12f)
            band.copy(gainDb = g, enabled = true, type = EqFilterType.PEAKING)
        }
        setActivePresetName(name)
        updateDspConfig(_dspConfig.value.copy(eqEnabled = true, eqMode = EqMode.GRAPHIC, bands = updated))
    }

    fun deleteEqPreset(preset: EqPresetEntity) {
        val wasActive = _activePresetName.value == preset.name
        viewModelScope.launch {
            repository.deleteEqPreset(preset.id)
        }
        if (wasActive) {
            resetEq()
        }
    }

    fun resetEq() {
        setActivePresetName("Flat")
        updateDspConfig(
            _dspConfig.value.copy(
                eqMode = EqMode.GRAPHIC,
                bands = DspConfig.defaultEqBands(),
                preAmpDb = 0f
            )
        )
    }

    fun saveEqPreset(name: String) {
        if (name.isBlank()) return
        val trimmed = name.trim()
        val cfg = _dspConfig.value
        val serialized = serializeBands(cfg.bands)
        setActivePresetName(trimmed)
        viewModelScope.launch {
            repository.saveEqPreset(
                EqPresetEntity(
                    name = trimmed,
                    bandsJson = serialized,
                    preAmpDb = cfg.preAmpDb.coerceIn(-12f, 12f),
                    crossfeedEnabled = cfg.crossfeedEnabled,
                    crossfeedLevel = cfg.crossfeedLevel
                )
            )
        }
    }

    fun renameCurrentEqPreset(existingPreset: EqPresetEntity?, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        if (existingPreset != null) {
            if (existingPreset.isBuiltIn) return
            setActivePresetName(trimmed)
            viewModelScope.launch {
                repository.saveEqPreset(existingPreset.copy(name = trimmed))
            }
        } else {
            saveEqPreset(trimmed)
        }
    }

    fun applyEqPreset(preset: EqPresetEntity) {
        val bands = deserializeBands(preset.bandsJson)
        if (bands.isNotEmpty()) {
            setActivePresetName(preset.name)
            updateDspConfig(
                _dspConfig.value.copy(
                    eqEnabled = true,
                    eqMode = EqMode.GRAPHIC,
                    bands = bands,
                    preAmpDb = preset.preAmpDb.coerceIn(-12f, 12f),
                    crossfeedEnabled = preset.crossfeedEnabled,
                    crossfeedLevel = preset.crossfeedLevel
                )
            )
        }
    }

    fun importEqFromUri(uri: Uri, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.bufferedReader(Charsets.UTF_8).readText()
                    } ?: throw IllegalStateException("unable to open file")
                    EqTextSerializer.parseFromText(raw).getOrThrow()
                }
            }
            result.onSuccess { imported ->
                val defaults = DspConfig.defaultEqBands()
                val updatedBands = defaults.mapIndexed { idx, band ->
                    val g = imported.bandGains.getOrElse(idx) { 0f }.coerceIn(-12f, 12f)
                    band.copy(gainDb = g, enabled = true, type = EqFilterType.PEAKING)
                }
                setActivePresetName("Imported")
                updateDspConfig(
                    _dspConfig.value.copy(
                        eqEnabled = true,
                        eqMode = EqMode.GRAPHIC,
                        preAmpDb = imported.preAmpDb.coerceIn(-12f, 12f),
                        bands = updatedBands
                    )
                )
                onResult("eq imported")
            }.onFailure { err ->
                val msg = err.message?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: "invalid eq file"
                onResult("import failed: $msg")
            }
        }
    }

    fun exportCurrentEqToUri(uri: Uri, onResult: (String) -> Unit) {
        val cfg = _dspConfig.value
        val activeName = _activePresetName.value
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val text = EqTextSerializer.exportToText(
                        presetName = activeName,
                        preAmpDb = cfg.preAmpDb,
                        bands = cfg.bands
                    )
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(text.toByteArray(Charsets.UTF_8))
                        stream.flush()
                    } ?: throw IllegalStateException("unable to write file")
                }
            }
            result.onSuccess {
                onResult("eq exported")
            }.onFailure { err ->
                val msg = err.message?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: "write error"
                onResult("export failed: $msg")
            }
        }
    }

    private fun setActiveParametricPresetName(name: String?) {
        _activeParametricPresetName.value = name
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { prefs ->
                prefs[KEY_PEQ_ACTIVE_PRESET] = name.orEmpty()
            }
        }
    }

    private fun persistUserParametricPresets(list: List<ParametricEqPreset>) {
        _userParametricPresets.value = list
        val serialized = serializeParametricPresetsJson(list)
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { prefs ->
                prefs[KEY_PEQ_SAVED_PRESETS_JSON] = serialized
            }
        }
    }

    fun setEqMode(mode: EqMode) {
        val cur = _dspConfig.value
        if (cur.eqMode == mode && cur.eqEnabled) return
        updateDspConfig(
            cur.copy(
                eqMode = mode,
                eqEnabled = true
            )
        )
    }

    fun setParametricBypass(bypass: Boolean) {
        updateDspConfig(_dspConfig.value.copy(parametricBypass = bypass))
    }

    fun setParametricPreAmpDb(db: Float) {
        setActiveParametricPresetName(null)
        updateDspConfig(
            _dspConfig.value.copy(
                eqMode = EqMode.PARAMETRIC,
                eqEnabled = true,
                parametricPreAmpDb = db.coerceIn(-18f, 6f)
            )
        )
    }

    fun addParametricBand(): Int {
        val cur = _dspConfig.value
        val existing = cur.parametricBands
        if (existing.size >= DspConfig.MAX_EQ_BANDS) return -1

        val candidateFreqs = floatArrayOf(
            40f, 80f, 125f, 180f, 350f, 500f, 750f, 1500f,
            2000f, 3000f, 5000f, 6500f, 8000f, 12000f, 14000f, 16000f
        )
        val chosenFreq = candidateFreqs.maxByOrNull { cand ->
            val logC = kotlin.math.ln(cand.toDouble())
            existing.minOfOrNull { kotlin.math.abs(logC - kotlin.math.ln(it.frequencyHz.coerceIn(20f, 20000f).toDouble())) }
                ?: Double.MAX_VALUE
        } ?: 1000f

        val newIdx = existing.size
        val updated = existing + EqBandConfig(
            index = newIdx,
            frequencyHz = chosenFreq,
            gainDb = 0f,
            q = 1.0f,
            type = EqFilterType.PEAKING,
            enabled = true
        )
        setActiveParametricPresetName(null)
        updateDspConfig(
            cur.copy(
                eqMode = EqMode.PARAMETRIC,
                eqEnabled = true,
                parametricBands = updated
            )
        )
        return newIdx
    }

    fun removeParametricBand(index: Int) {
        val cur = _dspConfig.value
        if (cur.parametricBands.size <= 1 || index !in cur.parametricBands.indices) return
        val updated = cur.parametricBands
            .filterIndexed { i, _ -> i != index }
            .mapIndexed { newIdx, band -> band.copy(index = newIdx) }
        setActiveParametricPresetName(null)
        updateDspConfig(
            cur.copy(
                eqMode = EqMode.PARAMETRIC,
                eqEnabled = true,
                parametricBands = updated
            )
        )
    }

    fun updateParametricBand(index: Int, transform: (EqBandConfig) -> EqBandConfig) {
        val cur = _dspConfig.value
        if (index !in cur.parametricBands.indices) return
        val updated = cur.parametricBands.mapIndexed { idx, band ->
            if (idx == index) {
                val next = transform(band)
                next.copy(
                    index = idx,
                    frequencyHz = next.frequencyHz.coerceIn(20f, 20000f),
                    gainDb = if (next.type.supportsGain) next.gainDb.coerceIn(-15f, 15f) else 0f,
                    q = next.q.coerceIn(0.1f, 18.0f)
                )
            } else {
                band
            }
        }
        setActiveParametricPresetName(null)
        updateDspConfig(
            cur.copy(
                eqMode = EqMode.PARAMETRIC,
                eqEnabled = true,
                parametricBands = updated
            )
        )
    }

    fun resetParametricEq() {
        setActiveParametricPresetName("flat")
        updateDspConfig(
            _dspConfig.value.copy(
                eqMode = EqMode.PARAMETRIC,
                parametricBands = DspConfig.defaultParametricBands(),
                parametricPreAmpDb = 0f,
                parametricBypass = false
            )
        )
    }

    fun applyParametricPreset(preset: ParametricEqPreset) {
        val sanitized = preset.bands
            .take(DspConfig.MAX_EQ_BANDS)
            .mapIndexed { idx, b ->
                b.copy(
                    index = idx,
                    frequencyHz = b.frequencyHz.coerceIn(20f, 20000f),
                    gainDb = if (b.type.supportsGain) b.gainDb.coerceIn(-15f, 15f) else 0f,
                    q = b.q.coerceIn(0.1f, 18.0f)
                )
            }
            .ifEmpty { DspConfig.defaultParametricBands() }
        setActiveParametricPresetName(preset.name)
        updateDspConfig(
            _dspConfig.value.copy(
                eqMode = EqMode.PARAMETRIC,
                eqEnabled = true,
                parametricBands = sanitized,
                parametricPreAmpDb = preset.preAmpDb.coerceIn(-18f, 6f),
                parametricBypass = false
            )
        )
    }

    fun saveParametricPreset(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val cfg = _dspConfig.value
        val existingList = _userParametricPresets.value
        val existingMatch = existingList.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }
        val entry = ParametricEqPreset(
            id = existingMatch?.id ?: "user_${System.currentTimeMillis()}",
            name = trimmed,
            preAmpDb = cfg.parametricPreAmpDb.coerceIn(-18f, 6f),
            bands = cfg.parametricBands.take(DspConfig.MAX_EQ_BANDS).mapIndexed { idx, b -> b.copy(index = idx) },
            isBuiltIn = false
        )
        val nextList = if (existingMatch != null) {
            existingList.map { if (it.id == existingMatch.id) entry else it }
        } else {
            existingList + entry
        }
        persistUserParametricPresets(nextList)
        setActiveParametricPresetName(trimmed)
    }

    fun deleteParametricPreset(presetId: String) {
        val target = _userParametricPresets.value.firstOrNull { it.id == presetId && !it.isBuiltIn } ?: return
        val wasActive = _activeParametricPresetName.value == target.name
        persistUserParametricPresets(_userParametricPresets.value.filterNot { it.id == presetId })
        if (wasActive) {
            setActiveParametricPresetName(null)
        }
    }

    fun importParametricEqFromUri(uri: Uri, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.bufferedReader(Charsets.UTF_8).readText()
                    } ?: throw IllegalStateException("unable to open file")
                    EqTextSerializer.parseParametricFromText(raw).getOrThrow()
                }
            }
            result.onSuccess { imported ->
                setActiveParametricPresetName("imported")
                updateDspConfig(
                    _dspConfig.value.copy(
                        eqMode = EqMode.PARAMETRIC,
                        eqEnabled = true,
                        parametricBypass = false,
                        parametricPreAmpDb = imported.preAmpDb.coerceIn(-18f, 6f),
                        parametricBands = imported.bands
                    )
                )
                onResult("imported ${imported.bands.size} peq bands")
            }.onFailure { err ->
                val msg = err.message?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: "invalid autoeq file"
                onResult("import failed: $msg")
            }
        }
    }

    fun exportParametricEqToUri(uri: Uri, onResult: (String) -> Unit) {
        val cfg = _dspConfig.value
        val activeName = _activeParametricPresetName.value
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val text = EqTextSerializer.exportParametricToText(
                        presetName = activeName,
                        preAmpDb = cfg.parametricPreAmpDb,
                        bands = cfg.parametricBands
                    )
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(text.toByteArray(Charsets.UTF_8))
                        stream.flush()
                    } ?: throw IllegalStateException("unable to write file")
                }
            }
            result.onSuccess {
                onResult("parametric eq exported")
            }.onFailure { err ->
                val msg = err.message?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: "write error"
                onResult("export failed: $msg")
            }
        }
    }

    fun setAutoSwitchDsp(enabled: Boolean) {
        _autoSwitchDsp.value = enabled
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_AUTO_SWITCH_DSP] = enabled }
        }
        if (enabled) {
            val deviceKey = outputDevice.value.deviceKey
            val profile = _deviceProfiles.value[deviceKey]
            if (profile != null && !_dspConfig.value.bitPerfectMode) {
                applyDeviceProfile(profile)
                showDspBanner("loaded preset: ${profile.label} for $deviceKey")
            }
        }
    }

    fun toggleLinkCurrentDevice(link: Boolean) {
        val deviceKey = outputDevice.value.deviceKey
        val updated = _deviceProfiles.value.toMutableMap()
        if (link) {
            val cfg = _dspConfig.value
            val label = _activePresetName.value ?: "custom eq"
            updated[deviceKey] = DeviceDspProfile(
                deviceKey = deviceKey,
                label = label,
                eqEnabled = cfg.eqEnabled,
                bandsSerialized = serializeBands(cfg.bands),
                preAmpDb = cfg.preAmpDb.coerceIn(-12f, 12f),
                crossfeedEnabled = cfg.crossfeedEnabled,
                crossfeedLevel = cfg.crossfeedLevel,
                balance = cfg.balance
            )
            if (!_autoSwitchDsp.value) {
                _autoSwitchDsp.value = true
                viewModelScope.launch(Dispatchers.IO) {
                    context.playbackDataStore.edit { it[KEY_AUTO_SWITCH_DSP] = true }
                }
            }
            showDspBanner("linked $label to $deviceKey")
        } else {
            updated.remove(deviceKey)
            showDspBanner("unlinked $deviceKey")
        }
        _deviceProfiles.value = updated
        persistDeviceProfiles(updated)
    }

    private fun applyDeviceProfile(profile: DeviceDspProfile) {
        val bands = deserializeBands(profile.bandsSerialized).ifEmpty { _dspConfig.value.bands }
        setActivePresetName(profile.label.takeIf { it != "custom eq" })
        updateDspConfig(
            _dspConfig.value.copy(
                eqEnabled = profile.eqEnabled,
                bands = bands,
                preAmpDb = profile.preAmpDb.coerceIn(-12f, 12f),
                crossfeedEnabled = profile.crossfeedEnabled,
                crossfeedLevel = profile.crossfeedLevel,
                balance = profile.balance
            )
        )
    }

    private fun serializeBands(bands: List<EqBandConfig>): String =
        bands.joinToString(";") { "${it.frequencyHz},${it.gainDb},${it.q},${it.type.name},${if (it.enabled) 1 else 0}" }

    private fun deserializeBands(raw: String): List<EqBandConfig> =
        raw.split(";").mapIndexedNotNull { idx, token ->
            val parts = token.split(",")
            if (parts.size < 4) null
            else EqBandConfig(
                index = idx,
                frequencyHz = parts[0].toFloatOrNull() ?: 1000f,
                gainDb = (parts[1].toFloatOrNull() ?: 0f).coerceIn(-12f, 12f),
                q = parts[2].toFloatOrNull() ?: 1.41f,
                type = runCatching { EqFilterType.valueOf(parts[3]) }.getOrDefault(EqFilterType.PEAKING),
                enabled = parts.getOrNull(4)?.let { it != "0" } ?: true
            )
        }

    private fun serializeParametricBandsJson(bands: List<EqBandConfig>): String {
        val arr = JSONArray()
        bands.take(DspConfig.MAX_EQ_BANDS).forEachIndexed { idx, band ->
            arr.put(
                JSONObject().apply {
                    put("index", idx)
                    put("frequencyHz", band.frequencyHz.toDouble())
                    put("gainDb", band.gainDb.toDouble())
                    put("q", band.q.toDouble())
                    put("type", band.type.name)
                    put("enabled", band.enabled)
                }
            )
        }
        return arr.toString()
    }

    private fun deserializeParametricBandsJson(raw: String): List<EqBandConfig> = runCatching {
        val arr = JSONArray(raw)
        val out = ArrayList<EqBandConfig>(arr.length().coerceAtMost(DspConfig.MAX_EQ_BANDS))
        for (i in 0 until minOf(arr.length(), DspConfig.MAX_EQ_BANDS)) {
            val obj = arr.optJSONObject(i) ?: continue
            val type = runCatching { EqFilterType.valueOf(obj.optString("type", "PEAKING")) }
                .getOrDefault(EqFilterType.PEAKING)
            out.add(
                EqBandConfig(
                    index = out.size,
                    frequencyHz = obj.optDouble("frequencyHz", 1000.0).toFloat().coerceIn(20f, 20000f),
                    gainDb = if (type.supportsGain) obj.optDouble("gainDb", 0.0).toFloat().coerceIn(-15f, 15f) else 0f,
                    q = obj.optDouble("q", 1.0).toFloat().coerceIn(0.1f, 18.0f),
                    type = type,
                    enabled = obj.optBoolean("enabled", true)
                )
            )
        }
        out
    }.getOrDefault(emptyList())

    private fun serializeParametricPresetsJson(presets: List<ParametricEqPreset>): String {
        val arr = JSONArray()
        presets.filterNot { it.isBuiltIn }.forEach { preset ->
            arr.put(
                JSONObject().apply {
                    put("id", preset.id)
                    put("name", preset.name)
                    put("preAmpDb", preset.preAmpDb.toDouble())
                    put("bands", JSONArray(serializeParametricBandsJson(preset.bands)))
                }
            )
        }
        return arr.toString()
    }

    private fun deserializeParametricPresetsJson(raw: String): List<ParametricEqPreset> = runCatching {
        val arr = JSONArray(raw)
        val out = ArrayList<ParametricEqPreset>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("name").trim()
            if (name.isEmpty()) continue
            val bandsRaw = obj.optJSONArray("bands")?.toString() ?: continue
            val bands = deserializeParametricBandsJson(bandsRaw)
            if (bands.isEmpty()) continue
            out.add(
                ParametricEqPreset(
                    id = obj.optString("id").takeIf { it.isNotBlank() } ?: "user_$i",
                    name = name,
                    preAmpDb = obj.optDouble("preAmpDb", 0.0).toFloat().coerceIn(-18f, 6f),
                    bands = bands,
                    isBuiltIn = false
                )
            )
        }
        out
    }.getOrDefault(emptyList())

    private fun serializeDeviceProfilesJson(profiles: Map<String, DeviceDspProfile>): String {
        val arr = JSONArray()
        profiles.values.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("deviceKey", p.deviceKey)
                    put("label", p.label)
                    put("eqEnabled", p.eqEnabled)
                    put("bandsSerialized", p.bandsSerialized)
                    put("preAmpDb", p.preAmpDb.toDouble())
                    put("crossfeedEnabled", p.crossfeedEnabled)
                    put("crossfeedLevel", p.crossfeedLevel.toDouble())
                    put("balance", p.balance.toDouble())
                }
            )
        }
        return arr.toString()
    }

    private fun persistDeviceProfiles(profiles: Map<String, DeviceDspProfile>) {
        val json = serializeDeviceProfilesJson(profiles)
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_DEVICE_DSP_PROFILES] = json }
        }
    }

    private fun parseDeviceProfilesJson(raw: String): Map<String, DeviceDspProfile> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            val map = LinkedHashMap<String, DeviceDspProfile>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val key = obj.optString("deviceKey")
                if (key.isBlank()) continue
                map[key] = DeviceDspProfile(
                    deviceKey = key,
                    label = obj.optString("label", "custom eq"),
                    eqEnabled = obj.optBoolean("eqEnabled", true),
                    bandsSerialized = obj.optString("bandsSerialized", ""),
                    preAmpDb = obj.optDouble("preAmpDb", 0.0).toFloat(),
                    crossfeedEnabled = obj.optBoolean("crossfeedEnabled", false),
                    crossfeedLevel = obj.optDouble("crossfeedLevel", 0.35).toFloat(),
                    balance = obj.optDouble("balance", 0.0).toFloat()
                )
            }
            map
        }.getOrDefault(emptyMap())
    }

    // Theme & Motion actions
    private fun syncWidgetAppearance() {
        val resolvedAccent = parseHexColor(_customAccentHex.value) ?: _accent.value.color
        MelodyWidgetStateStore.saveAppearance(
            context = context,
            themeMode = _themeMode.value,
            amoledPureBlack = _amoledPureBlack.value,
            accentArgb = resolvedAccent.toArgb(),
            controlStyle = _nowPlayingControlStyle.value
        )
        MelodyWidgetRenderer.updateAllWidgetsAsync(context)
    }

    fun setThemeMode(mode: MetroThemeMode) {
        _themeMode.value = mode
        syncWidgetAppearance()
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_THEME_MODE] = mode.name }
        }
    }

    fun setAccent(accent: MetroAccent) {
        selectPresetAccent(accent)
    }

    fun selectPresetAccent(accent: MetroAccent) {
        _accent.value = accent
        _customAccentHex.value = null
        syncWidgetAppearance()
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit {
                it[KEY_ACCENT] = accent.name
                it.remove(KEY_CUSTOM_ACCENT_HEX)
            }
        }
    }

    fun addCustomAccent(hex: String) {
        val normalized = normalizeHexColor(hex) ?: return
        val current = _savedCustomAccents.value
        if (normalized in current) return
        val updated = current + normalized
        _savedCustomAccents.value = updated
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit {
                it[KEY_SAVED_CUSTOM_ACCENTS] = updated.joinToString("\n")
            }
        }
    }

    fun selectCustomAccent(hex: String) {
        val normalized = normalizeHexColor(hex) ?: return
        _customAccentHex.value = normalized
        syncWidgetAppearance()
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit {
                it[KEY_CUSTOM_ACCENT_HEX] = normalized
            }
        }
    }

    fun removeCustomAccent(hex: String) {
        val normalized = normalizeHexColor(hex) ?: return
        val updated = _savedCustomAccents.value.filterNot { it == normalized }
        _savedCustomAccents.value = updated
        val wasActive = _customAccentHex.value == normalized
        if (wasActive) {
            _customAccentHex.value = null
            syncWidgetAppearance()
        }
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit {
                it[KEY_SAVED_CUSTOM_ACCENTS] = updated.joinToString("\n")
                if (wasActive) {
                    it.remove(KEY_CUSTOM_ACCENT_HEX)
                }
            }
        }
    }

    fun setAmoledPureBlack(enabled: Boolean) {
        _amoledPureBlack.value = enabled
        syncWidgetAppearance()
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_AMOLED_PURE_BLACK] = enabled }
        }
    }

    fun setAlbumGradientEnabled(enabled: Boolean) {
        _albumGradientEnabled.value = enabled
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_ALBUM_GRADIENT] = enabled }
        }
    }

    fun setArtistWatermarkEnabled(enabled: Boolean) {
        _artistWatermarkEnabled.value = enabled
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_ARTIST_WATERMARK] = enabled }
        }
    }

    fun stopPlaybackAndExit() {
        setSleepTimer(0)
        runCatching {
            mediaController?.let { ctrl ->
                ctrl.playWhenReady = false
                ctrl.stop()
                ctrl.clearMediaItems()
            }
        }
        val exitIntent = android.content.Intent(context, MelodyPlaybackService::class.java).apply {
            action = MelodyPlaybackService.ACTION_STOP_AND_EXIT
        }
        runCatching {
            context.startService(exitIntent)
        }.onFailure {
            runCatching { context.stopService(android.content.Intent(context, MelodyPlaybackService::class.java)) }
        }
    }

    fun setAnimationType(type: MetroAnimationType) {
        _animationType.value = type
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_ANIMATION_TYPE] = type.key }
        }
    }

    fun setStartupTab(tab: MetroStartupTab) {
        _startupTab.value = tab
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_STARTUP_TAB] = tab.name }
        }
    }

    fun setNowPlayingControlStyle(style: NowPlayingControlStyle) {
        _nowPlayingControlStyle.value = style
        syncWidgetAppearance()
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_NOW_PLAYING_CONTROL_STYLE] = style.name }
        }
    }

    fun setWp10ButtonPlacement(placement: Wp10ButtonPlacement) {
        _wp10ButtonPlacement.value = placement
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_WP10_BUTTON_PLACEMENT] = placement.name }
        }
    }

    fun setShowAudioQualityBadge(enabled: Boolean) {
        _showAudioQualityBadge.value = enabled
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_SHOW_AUDIO_BADGE] = enabled }
        }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        _keepScreenOn.value = enabled
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_KEEP_SCREEN_ON] = enabled }
        }
    }

    fun setMinTrackDurationSec(seconds: Int) {
        val clamped = seconds.coerceIn(0, 60)
        _minTrackDurationSec.value = clamped
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { prefs ->
                prefs[KEY_MIN_TRACK_DURATION_SEC] = clamped
            }
        }
    }

    // Audio & Playback settings actions
    fun setBitPerfectOutputMode(mode: BitPerfectOutputMode) {
        if (mode == BitPerfectOutputMode.DIRECT_USB) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                showAudioInspectionBanner("direct usb requires android 10+")
                return
            }
            val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            val attachedAudioDevice = usbManager?.deviceList?.values?.firstOrNull { dev ->
                (0 until dev.interfaceCount).any { idx ->
                    dev.getInterface(idx).interfaceClass == UsbConstants.USB_CLASS_AUDIO
                }
            }
            if (attachedAudioDevice != null && !usbManager.hasPermission(attachedAudioDevice)) {
                usbDacManager.requestUsbAudioPermission { granted ->
                    if (granted) {
                        applyBitPerfectOutputMode(BitPerfectOutputMode.DIRECT_USB)
                        playbackSettingsManager.notifyReprepareRequested()
                    } else {
                        showAudioInspectionBanner("usb permission denied")
                    }
                }
                return
            }
        }
        applyBitPerfectOutputMode(mode)
    }

    private fun applyBitPerfectOutputMode(target: BitPerfectOutputMode) {
        _directUsbDriverEnabled.value = target.directUsbDriverEnabled
        playbackSettingsManager.update {
            it.copy(
                bitPerfectMode = target.bitPerfectMode,
                directUsbDriverEnabled = target.directUsbDriverEnabled
            )
        }
        updateDspConfig(_dspConfig.value.copy(bitPerfectMode = target.bitPerfectMode))
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit {
                it[KEY_BIT_PERFECT_MODE] = target.bitPerfectMode
                it[KEY_DIRECT_USB_DRIVER] = target.directUsbDriverEnabled
            }
        }
    }

    fun onDirectUsbDeviceAttached() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && _directUsbDriverEnabled.value) {
            playbackSettingsManager.notifyReprepareRequested()
        }
    }

    fun setGaplessPlayback(enabled: Boolean) {
        _gaplessPlayback.value = enabled
        playbackSettingsManager.update { it.copy(gaplessPlayback = enabled) }
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_GAPLESS_PLAYBACK] = enabled }
        }
    }

    fun setReplayGainMode(mode: ReplayGainMode) {
        updateDspConfig(_dspConfig.value.copy(replayGainMode = mode))
    }

    fun setReplayGainPreAmpDb(db: Float) {
        val snapped = ((db.coerceIn(-6f, 6f) * 2f).let { kotlin.math.round(it) }) / 2f
        updateDspConfig(_dspConfig.value.copy(replayGainPreAmpDb = snapped))
    }

    fun setCrossfadeSec(seconds: Int) {
        val clamped = seconds.coerceIn(0, 12)
        _crossfadeSec.value = clamped
        playbackSettingsManager.update { it.copy(crossfadeSec = clamped) }
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_CROSSFADE_SEC] = clamped }
        }
    }

    fun setAudioFocusMode(mode: AudioFocusMode) {
        _audioFocusMode.value = mode
        playbackSettingsManager.update { it.copy(audioFocusMode = mode) }
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_AUDIO_FOCUS_MODE] = mode.name }
        }
    }

    fun setDsdConversionQuality(quality: DsdConversionQuality) {
        _dsdConversionQuality.value = quality
        playbackSettingsManager.update { it.copy(dsdConversionQuality = quality) }
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_DSD_QUALITY] = quality.key }
        }
    }

    fun setDsdTargetPcmRate(rate: DsdTargetPcmRate) {
        _dsdTargetPcmRate.value = rate
        playbackSettingsManager.update { it.copy(dsdTargetPcmRate = rate) }
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_DSD_TARGET_RATE] = rate.key }
        }
    }

    fun setDsdOutputMode(mode: DsdOutputMode) {
        _dsdOutputMode.value = mode
        playbackSettingsManager.update { it.copy(dsdOutputMode = mode) }
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_DSD_OUTPUT_MODE] = mode.key }
        }
    }

    fun setResumeOnLaunch(enabled: Boolean) {
        _resumeOnLaunch.value = enabled
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_RESUME_ON_LAUNCH] = enabled }
        }
    }

    fun setPauseOnDisconnect(enabled: Boolean) {
        _pauseOnDisconnect.value = enabled
        playbackSettingsManager.update { it.copy(pauseOnDisconnect = enabled) }
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_PAUSE_ON_DISCONNECT] = enabled }
        }
    }

    fun setAutoPlayOnConnect(enabled: Boolean) {
        _autoPlayOnConnect.value = enabled
        playbackSettingsManager.update { it.copy(autoPlayOnConnect = enabled) }
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_AUTO_PLAY_ON_CONNECT] = enabled }
        }
    }

    fun setSwipeMiniPlayerToSkip(enabled: Boolean) {
        _swipeMiniPlayerToSkip.value = enabled
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_SWIPE_MINI_PLAYER] = enabled }
        }
    }

    fun setNowPlayingArtworkGestures(enabled: Boolean) {
        _nowPlayingArtworkGestures.value = enabled
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_NOW_PLAYING_ARTWORK_GESTURES] = enabled }
        }
    }

    fun setHapticFeedback(enabled: Boolean) {
        _hapticFeedback.value = enabled
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_HAPTIC_FEEDBACK] = enabled }
        }
    }

    fun setHeadsetButtonBehavior(behavior: HeadsetButtonBehavior) {
        _headsetButtonBehavior.value = behavior
        playbackSettingsManager.update { it.copy(headsetButtonBehavior = behavior) }
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_HEADSET_BUTTON_BEHAVIOR] = behavior.key }
        }
    }

    fun setNotificationActionStyle(style: NotificationActionStyle) {
        _notificationActionStyle.value = style
        playbackSettingsManager.update { it.copy(notificationActionStyle = style) }
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_NOTIFICATION_ACTION_STYLE] = style.key }
        }
    }

    fun setDefaultSleepTimer(option: DefaultSleepTimerOption) {
        _defaultSleepTimer.value = option
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_DEFAULT_SLEEP_TIMER] = option.key }
        }
    }

    fun setFadeOutOnSleepTimer(enabled: Boolean) {
        _fadeOutOnSleepTimer.value = enabled
        playbackSettingsManager.setFadeOutOnSleepTimer(enabled)
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_FADE_OUT_ON_SLEEP_TIMER] = enabled }
        }
    }

    fun setSleepTimerFinishCurrentSong(enabled: Boolean) {
        _sleepTimerFinishCurrentSong.value = enabled
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_SLEEP_TIMER_FINISH_CURRENT_SONG] = enabled }
        }
    }

    fun setIncludeSettingsInBackup(enabled: Boolean) {
        _includeSettingsInBackup.value = enabled
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_INCLUDE_SETTINGS_IN_BACKUP] = enabled }
        }
    }

    fun setFadeOnPauseResume(enabled: Boolean) {
        _fadeOnPauseResume.value = enabled
        playbackSettingsManager.update { it.copy(fadeOnPauseResume = enabled) }
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_FADE_ON_PAUSE_RESUME] = enabled }
        }
    }

    fun setTrackTapBehavior(behavior: TrackTapBehavior) {
        _trackTapBehavior.value = behavior
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_TRACK_TAP_BEHAVIOR] = behavior.key }
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val snapped = ((speed * 20f).toInt() / 20f).coerceIn(0.5f, 2.0f)
        _playbackSpeed.value = snapped
        playbackSettingsManager.update { it.copy(playbackSpeed = snapped) }
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_PLAYBACK_SPEED] = snapped }
        }
    }

    fun setResetSpeedOnNextTrack(enabled: Boolean) {
        _resetSpeedOnNextTrack.value = enabled
        playbackSettingsManager.update { it.copy(resetSpeedOnNextTrack = enabled) }
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_RESET_SPEED_ON_NEXT_TRACK] = enabled }
        }
    }

    fun setIgnoreLeadingArticles(enabled: Boolean) {
        _ignoreLeadingArticles.value = enabled
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_IGNORE_LEADING_ARTICLES] = enabled }
        }
    }

    fun setHideCueBackingFiles(enabled: Boolean) {
        _hideCueBackingFiles.value = enabled
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_HIDE_CUE_BACKING_FILES] = enabled }
        }
    }

    fun setScrollbarPosition(position: com.melody.app.ui.metro.CollectionScrollbarPosition) {
        _scrollbarPosition.value = position
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_COLLECTION_SCROLLBAR_POSITION] = position.key }
        }
    }

    fun setShowRemainingTime(enabled: Boolean) {
        _showRemainingTime.value = enabled
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_SHOW_REMAINING_TIME] = enabled }
        }
    }

    fun setCollectionItemVisible(itemKey: String, visible: Boolean) {
        if (itemKey !in com.melody.app.ui.metro.HomeCollectionOptionalItem.validKeys) return
        val updated = _hiddenCollectionItems.value.toMutableSet().apply {
            if (visible) remove(itemKey) else add(itemKey)
        }.toSet()
        _hiddenCollectionItems.value = updated
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit {
                it[KEY_HIDDEN_COLLECTION_ITEMS] = updated.sorted().joinToString(",")
            }
        }
    }

    fun setHiddenCollectionItems(hiddenKeys: Set<String>) {
        val sanitized = hiddenKeys.filter { it in com.melody.app.ui.metro.HomeCollectionOptionalItem.validKeys }.toSet()
        _hiddenCollectionItems.value = sanitized
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit {
                it[KEY_HIDDEN_COLLECTION_ITEMS] = sanitized.sorted().joinToString(",")
            }
        }
    }

    fun setSoftLimiterEnabled(enabled: Boolean) {
        _softLimiterEnabled.value = enabled
        updateDspConfig(_dspConfig.value.copy(softLimiterEnabled = enabled))
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_SOFT_LIMITER_ENABLED] = enabled }
        }
    }

    fun setRenegotiateOnDacConnect(enabled: Boolean) {
        _renegotiateOnDacConnect.value = enabled
        playbackSettingsManager.update { it.copy(renegotiateOnDacConnect = enabled) }
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_RENEGOTIATE_ON_DAC_CONNECT] = enabled }
        }
    }

    fun isDirectUsbActive(): Boolean =
        playbackSettingsManager.streamTelemetry.value.directUsbActive

    fun adjustDirectUsbVolumeByDelta(deltaPercent: Int) {
        val current = directUsbVolumeController.state.value.percent
        directUsbVolumeController.setVolumePercent((current + deltaPercent).coerceIn(0, 100))
    }

    fun setMediaVolumePercent(percent: Int) {
        if (playbackSettingsManager.streamTelemetry.value.directUsbActive) {
            directUsbVolumeController.setVolumePercent(percent)
        } else {
            usbDacManager.setMediaVolumePercent(percent)
        }
    }

    fun refreshMediaVolume() {
        usbDacManager.refreshMediaVolume()
    }

    fun renegotiateAudioOutputNow() {
        val stream = playbackSettingsManager.streamTelemetry.value
        val track = _playback.value.currentTrack
        val rate = stream.sourceSampleRateHz.takeIf { it > 0 } ?: track?.sampleRateHz ?: 0
        val ch = stream.streamChannelCount.takeIf { it > 0 }
            ?: stream.sourceChannelCount.takeIf { it > 0 }
            ?: 2
        val bits = stream.sourceBitDepth.takeIf { it > 0 } ?: track?.bitDepth ?: 24
        val targetEncoding = stream.streamEncoding.takeIf { it != AudioFormat.ENCODING_INVALID }
            ?: AudioFormat.ENCODING_INVALID
        usbDacManager.renegotiateOutput(
            bitPerfectEnabled = _dspConfig.value.bitPerfectMode,
            sampleRateHz = rate,
            channelCount = ch,
            bitDepth = bits,
            audioFormatEncoding = targetEncoding
        )
        showAudioInspectionBanner("output re-negotiated")
    }

    fun resetBitPerfectRoute() {
        usbDacManager.resetBitPerfectRoute()
        showAudioInspectionBanner("TrueSource route reset")
    }

    fun readUsbDescriptors() {
        usbDacManager.readUsbDescriptors()
        showAudioInspectionBanner("usb descriptors scanned")
    }

    fun showAudioInspectionBanner(message: String) {
        _audioInspectionBanner.value = message
        viewModelScope.launch {
            delay(2500L)
            if (_audioInspectionBanner.value == message) {
                _audioInspectionBanner.value = null
            }
        }
    }

    fun buildAudioInspectionReportText(): String {
        val s = audioInspectionState.value
        return buildString {
            appendLine("MELODY AUDIO INSPECTION REPORT")
            appendLine("device: ${s.deviceName} (${s.deviceTypeLabel}, type=${s.audioDeviceTypeInt})")
            appendLine("events: connect=${s.connectEvents}, disconnect=${s.disconnectEvents}")
            appendLine(
                "capabilities: rates=${
                    if (s.supportedSampleRatesHz.isEmpty()) "[UNKNOWN]" else s.supportedSampleRatesHz.joinToString { "${it}Hz" }
                }, bits=${
                    if (s.supportedBitDepths.isEmpty()) "[UNKNOWN]" else s.supportedBitDepths.joinToString { "${it}b" }
                }, maxCh=${if (s.maxChannelCount > 0) s.maxChannelCount else "[UNKNOWN]"}"
            )
            appendLine("TrueSource support: ${s.bitPerfectSupportNote}")
            appendLine(
                "source: ${
                    if (!s.hasActiveTrack) "[UNKNOWN] no active track" else "${s.sourceSampleRateHz}Hz / ${if (s.sourceBitDepth > 0) "${s.sourceBitDepth}b" else "[UNKNOWN]"} / ${s.sourceChannelCount}ch (${s.sourceCodecLabel})"
                }"
            )
            appendLine(
                if (s.directUsbActive) {
                    "requested: direct usb uac 2.0"
                } else {
                    "requested TrueSource: ${s.requestedBitPerfect}"
                }
            )
            appendLine(
                "stream granted: ${
                    if (s.streamSampleRateHz > 0) "${s.streamSampleRateHz}Hz / ${s.streamChannelCount}ch (${s.streamEncodingLabel})" else "[UNKNOWN]"
                }"
            )
            appendLine("android hardware rate: ${if (s.androidHardwareRateHz > 0) "${s.androidHardwareRateHz}Hz" else "[UNKNOWN]"}")
            appendLine("resampling: ${s.resamplingSummary}")
            appendLine("bit-exact: ${s.isBitExact} (${s.bitPerfectReason})")
            appendLine("dsp: ${s.processingSummary} · modified ${s.dspModifiedBlocks} of ${s.dspTotalBlocks} blocks")
            appendLine(
                "buffer: hwFrames=${if (s.hardwareFramesPerBuffer > 0) s.hardwareFramesPerBuffer else "[UNKNOWN]"}, trackBytes=${if (s.audioTrackBufferBytes > 0) s.audioTrackBufferBytes else "[UNKNOWN]"}, ms=${s.audioTrackBufferMs?.let { String.format(java.util.Locale.US, "%.2f", it) } ?: "[UNKNOWN]"}, underruns=${s.underrunCount}"
            )
            appendLine(
                if (s.directUsbActive) {
                    "volume (direct usb ${s.directUsbVolumeMode.name.lowercase()}): ${s.directUsbVolumePercent}% (${AudioInspectionLogic.formatVolumeDb(s.directUsbVolumeDb)})"
                } else {
                    "volume: ${s.volumePercent}% (step ${s.volumeRawStep}/${s.volumeMaxStep}, ${AudioInspectionLogic.formatVolumeDb(s.volumeDb)})"
                }
            )
            appendLine("usb descriptors:")
            appendLine(s.usbDescriptorsReport)
            appendLine("log:")
            if (s.events.isEmpty()) {
                appendLine("none")
            } else {
                s.events.forEach { appendLine(it) }
            }
        }.trim()
    }

    private fun buildAudioInspectionState(
        usbTel: UsbInspectionTelemetry,
        streamTel: AudioStreamTelemetry,
        directUsbVol: DirectUsbVolumeState,
        dspCfg: DspConfig,
        pb: PlaybackUiState
    ): AudioInspectionState {
        val activeTrack = pb.currentTrack
        val hasTrack = activeTrack != null
        val srcRate = streamTel.sourceSampleRateHz.takeIf { it > 0 } ?: activeTrack?.sampleRateHz ?: 0
        val srcBits = streamTel.sourceBitDepth.takeIf { it > 0 } ?: activeTrack?.bitDepth ?: 0
        val srcCh = streamTel.sourceChannelCount.takeIf { it > 0 } ?: if (hasTrack) 2 else 0
        val srcCodec = if (streamTel.sourceCodecLabel != "[UNKNOWN]") {
            streamTel.sourceCodecLabel
        } else {
            activeTrack?.format?.lowercase()?.takeIf { it.isNotBlank() } ?: "[UNKNOWN]"
        }

        val effectiveStreamRate = if (streamTel.directUsbActive && streamTel.directUsbSampleRateHz > 0) {
            streamTel.directUsbSampleRateHz
        } else {
            streamTel.streamSampleRateHz
        }
        val effectiveStreamCh = if (streamTel.directUsbActive && streamTel.directUsbChannelCount > 0) {
            streamTel.directUsbChannelCount
        } else {
            streamTel.streamChannelCount
        }
        val effectiveEncodingLabel = if (streamTel.directUsbActive && streamTel.directUsbBitDepth > 0) {
            "uac2 pcm${streamTel.directUsbBitDepth}"
        } else {
            streamTel.streamEncodingLabel
        }

        val isDsdPcmConverted = streamTel.isDsdPcmConverted ||
            (hasTrack && !dspProcessor.dopPassthroughActive &&
                ((activeTrack?.sampleRateHz ?: 0) >= 2_822_400 ||
                    activeTrack?.format?.contains("DSD", ignoreCase = true) == true))

        val dspBypassed = dspProcessor.isDspBypassed()
        val isBitExact = AudioInspectionLogic.evaluateBitExact(
            sdkInt = Build.VERSION.SDK_INT,
            isUsbDac = usbTel.isUsbDac,
            bitPerfectMode = dspCfg.bitPerfectMode,
            bitPerfectMixerGranted = usbTel.bitPerfectMixerGranted,
            dspBypassed = dspBypassed,
            playerVolume = streamTel.playerVolume,
            sourceSampleRateHz = srcRate,
            streamSampleRateHz = effectiveStreamRate,
            grantedMixerRateHz = usbTel.grantedMixerRateHz,
            streamEncoding = streamTel.streamEncoding,
            grantedMixerEncoding = usbTel.grantedMixerEncoding,
            streamChannelCount = effectiveStreamCh,
            grantedMixerChannelCount = usbTel.grantedMixerChannelCount,
            directUsbActive = streamTel.directUsbActive,
            directUsbVolumeMode = directUsbVol.mode,
            directUsbVolumePercent = directUsbVol.percent,
            directUsbMuted = directUsbVol.muted,
            isDsdPcmConverted = isDsdPcmConverted
        )

        val bitPerfectReason = when {
            !hasTrack -> "[UNKNOWN] no active playback"
            streamTel.directUsbActive && !dspCfg.bitPerfectMode ->
                "[VERIFIED] TrueSource output request is off (os mixer)"
            streamTel.directUsbActive && !dspBypassed ->
                "[VERIFIED] dsp stage active (not bypassed)"
            streamTel.directUsbActive && isDsdPcmConverted && effectiveStreamRate > 0 ->
                "[VERIFIED] dsd converted to ${effectiveStreamRate}Hz pcm for dac compatibility"
            streamTel.directUsbActive &&
                directUsbVol.mode == DirectUsbVolumeMode.DIGITAL_32BIT &&
                (directUsbVol.muted || directUsbVol.percent < 100) ->
                "[VERIFIED] android resampling bypassed (uac 2.0), but 32-bit digital volume is attenuating at ${directUsbVol.percent}% (set 100% for bit-exact)"
            streamTel.directUsbActive && isBitExact ->
                "[VERIFIED] direct usb uac 2.0 bit-exact passthrough active at ${effectiveStreamRate}Hz"
            streamTel.directUsbActive ->
                "[UNKNOWN] awaiting direct usb stream lock (src=${srcRate}Hz, usb=${effectiveStreamRate}Hz)"
            Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                "[VERIFIED] android api ${Build.VERSION.SDK_INT} < 34 (no TrueSource mixer api)"
            !usbTel.isUsbDac -> "[VERIFIED] output is ${usbTel.deviceTypeLabel}, not a usb dac"
            !dspCfg.bitPerfectMode -> "[VERIFIED] TrueSource output request is off (os mixer)"
            !usbTel.bitPerfectMixerGranted -> "[VERIFIED] android TrueSource mixer not granted"
            !dspBypassed -> "[VERIFIED] dsp stage active (not bypassed)"
            streamTel.playerVolume != 1.0f -> "[VERIFIED] player gain != 1.0 (${streamTel.playerVolume})"
            effectiveStreamRate <= 0 || srcRate <= 0 -> "[UNKNOWN] awaiting audiotrack stream initialization"
            effectiveStreamRate != srcRate || effectiveStreamRate != usbTel.grantedMixerRateHz ->
                "[VERIFIED] rate mismatch (src=${srcRate}Hz, stream=${effectiveStreamRate}Hz, mixer=${usbTel.grantedMixerRateHz}Hz)"
            streamTel.streamEncoding == AudioFormat.ENCODING_INVALID || streamTel.streamEncoding != usbTel.grantedMixerEncoding ->
                "[VERIFIED] encoding mismatch (stream=${effectiveEncodingLabel}, mixer=${AudioInspectionLogic.formatAudioEncoding(usbTel.grantedMixerEncoding)})"
            effectiveStreamCh <= 0 || effectiveStreamCh != usbTel.grantedMixerChannelCount ->
                "[VERIFIED] channel mismatch (stream=${effectiveStreamCh}ch, mixer=${usbTel.grantedMixerChannelCount}ch)"
            else -> "[VERIFIED] bit-exact usb audio path active at ${effectiveStreamRate}Hz"
        }

        val resamplingSummary = AudioInspectionLogic.formatResamplingSummary(
            directUsbActive = streamTel.directUsbActive,
            hasActiveTrack = hasTrack,
            isBitExact = isBitExact,
            streamSampleRateHz = effectiveStreamRate,
            androidHardwareRateHz = usbTel.androidHardwareRateHz
        )

        val activeStages = buildList {
            if (dspCfg.preAmpDb != 0f) add("pre-amp")
            if (dspCfg.replayGainMode != ReplayGainMode.OFF) add("replaygain")
            if (dspCfg.eqEnabled && dspCfg.bands.any { it.enabled && (it.gainDb != 0f || it.type != EqFilterType.PEAKING) }) add("eq")
            if (dspCfg.crossfeedEnabled && dspCfg.crossfeedLevel > 0f) add("crossfeed")
            if (dspCfg.balance != 0f) add("balance")
            if (dspCfg.softLimiterEnabled) add("soft limiter")
        }
        val processingSummary = when {
            dspCfg.bitPerfectMode -> "[VERIFIED] bypassed (TrueSource mode)"
            activeStages.isEmpty() -> "[VERIFIED] float32 pass-through (all dsp stages off)"
            else -> "[VERIFIED] active: ${activeStages.joinToString(", ")}"
        }

        val bufferMs = AudioInspectionLogic.computeBufferMs(
            bufferBytes = streamTel.audioTrackBufferBytes,
            streamSampleRateHz = streamTel.streamSampleRateHz,
            streamChannelCount = streamTel.streamChannelCount,
            streamEncodingLabel = streamTel.streamEncodingLabel
        )

        return AudioInspectionState(
            isUsbDac = usbTel.isUsbDac,
            deviceName = usbTel.deviceName,
            deviceTypeLabel = usbTel.deviceTypeLabel,
            audioDeviceTypeInt = usbTel.audioDeviceTypeInt,
            connectEvents = usbTel.connectEvents,
            disconnectEvents = usbTel.disconnectEvents,
            supportedSampleRatesHz = usbTel.supportedSampleRatesHz,
            supportedBitDepths = usbTel.supportedBitDepths,
            maxChannelCount = usbTel.maxChannelCount,
            bitPerfectSupported = usbTel.bitPerfectSupported,
            bitPerfectSupportNote = usbTel.bitPerfectSupportNote,
            hasActiveTrack = hasTrack,
            isPlaying = pb.isPlaying,
            sourceSampleRateHz = srcRate,
            sourceBitDepth = srcBits,
            sourceChannelCount = srcCh,
            sourceCodecLabel = srcCodec,
            requestedBitPerfect = dspCfg.bitPerfectMode,
            streamSampleRateHz = effectiveStreamRate,
            streamChannelCount = effectiveStreamCh,
            streamEncodingLabel = effectiveEncodingLabel,
            androidHardwareRateHz = usbTel.androidHardwareRateHz,
            bitPerfectActive = (dspCfg.bitPerfectMode && usbTel.bitPerfectMixerGranted) || streamTel.directUsbActive,
            isBitExact = isBitExact,
            bitPerfectReason = bitPerfectReason,
            resamplingSummary = resamplingSummary,
            processingSummary = processingSummary,
            dspTotalBlocks = dspProcessor.getTotalBlocksProcessed(),
            dspModifiedBlocks = dspProcessor.getModifiedBlocksCount(),
            hardwareFramesPerBuffer = usbTel.hardwareFramesPerBuffer,
            audioTrackBufferBytes = streamTel.audioTrackBufferBytes,
            audioTrackBufferMs = bufferMs,
            underrunCount = streamTel.underrunCount,
            volumePercent = usbTel.volumePercent,
            volumeRawStep = usbTel.volumeRawStep,
            volumeMaxStep = usbTel.volumeMaxStep,
            volumeDb = usbTel.volumeDb,
            directUsbActive = streamTel.directUsbActive,
            directUsbVolumeMode = directUsbVol.mode,
            directUsbVolumePercent = directUsbVol.percent,
            directUsbVolumeDb = directUsbVol.currentDb,
            usbDescriptorsReport = usbTel.usbDescriptorsReport,
            events = usbTel.events
        )
    }

    // Library & Diagnostics actions
    fun setAutoScanOnStartup(enabled: Boolean) {
        _autoScanOnStartup.value = enabled
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_AUTO_SCAN_ON_STARTUP] = enabled }
        }
    }

    fun setAlbumArtPriority(priority: AlbumArtPriority) {
        _albumArtPriority.value = priority
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_ALBUM_ART_PRIORITY] = priority.name }
        }
        rescanLibrary()
    }

    fun setSplitMultiArtist(enabled: Boolean) {
        _splitMultiArtist.value = enabled
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_SPLIT_MULTI_ARTIST] = enabled }
        }
    }

    fun setLocalLyrics(enabled: Boolean) {
        _localLyrics.value = enabled
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_LOCAL_LYRICS] = enabled }
        }
        _playback.value.currentTrack?.let { loadLyricsForTrack(it) }
    }

    fun setAlbumsIsGrid(isGrid: Boolean) {
        _albumsIsGrid.value = isGrid
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_ALBUMS_IS_GRID] = isGrid }
        }
    }

    fun setArtistsIsGrid(isGrid: Boolean) {
        _artistsIsGrid.value = isGrid
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_ARTISTS_IS_GRID] = isGrid }
        }
    }

    fun setGenresIsGrid(isGrid: Boolean) {
        _genresIsGrid.value = isGrid
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit { it[KEY_GENRES_IS_GRID] = isGrid }
        }
    }

    fun setAlbumSort(option: AlbumSortOption, ascending: Boolean = _albumSortAsc.value) {
        val normalized = when (option) {
            AlbumSortOption.NAME_ASC, AlbumSortOption.NAME_DESC ->
                if (ascending) AlbumSortOption.NAME_ASC else AlbumSortOption.NAME_DESC
            else -> option
        }
        if (normalized != _albumSort.value || ascending != _albumSortAsc.value) {
            resetCollectionScrollAnchor(CollectionScrollSlot.ALBUMS_GRID)
            resetCollectionScrollAnchor(CollectionScrollSlot.ALBUMS_LIST)
        }
        _albumSort.value = normalized
        _albumSortAsc.value = ascending
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit {
                it[KEY_ALBUM_SORT] = normalized.name
                it[KEY_ALBUM_SORT_ASC] = ascending
            }
        }
    }

    fun setArtistSort(option: ArtistSortOption, ascending: Boolean = _artistSortAsc.value) {
        val normalized = when (option) {
            ArtistSortOption.NAME_ASC, ArtistSortOption.NAME_DESC ->
                if (ascending) ArtistSortOption.NAME_ASC else ArtistSortOption.NAME_DESC
            else -> option
        }
        if (normalized != _artistSort.value || ascending != _artistSortAsc.value) {
            resetCollectionScrollAnchor(CollectionScrollSlot.ARTISTS_GRID)
            resetCollectionScrollAnchor(CollectionScrollSlot.ARTISTS_LIST)
        }
        _artistSort.value = normalized
        _artistSortAsc.value = ascending
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit {
                it[KEY_ARTIST_SORT] = normalized.name
                it[KEY_ARTIST_SORT_ASC] = ascending
            }
        }
    }

    fun setTrackSort(option: TrackSortOption, ascending: Boolean = _trackSortAsc.value) {
        val normalized = when (option) {
            TrackSortOption.TITLE_ASC, TrackSortOption.TITLE_DESC ->
                if (ascending) TrackSortOption.TITLE_ASC else TrackSortOption.TITLE_DESC
            else -> option
        }
        if (normalized != _trackSort.value || ascending != _trackSortAsc.value) {
            resetCollectionScrollAnchor(CollectionScrollSlot.TRACKS)
        }
        _trackSort.value = normalized
        _trackSortAsc.value = ascending
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit {
                it[KEY_TRACK_SORT] = normalized.name
                it[KEY_TRACK_SORT_ASC] = ascending
            }
        }
    }

    fun setGenreSort(option: GenreSortOption, ascending: Boolean = _genreSortAsc.value) {
        val normalized = when (option) {
            GenreSortOption.NAME_ASC, GenreSortOption.NAME_DESC ->
                if (ascending) GenreSortOption.NAME_ASC else GenreSortOption.NAME_DESC
            else -> option
        }
        if (normalized != _genreSort.value || ascending != _genreSortAsc.value) {
            resetCollectionScrollAnchor(CollectionScrollSlot.GENRES_GRID)
            resetCollectionScrollAnchor(CollectionScrollSlot.GENRES_LIST)
        }
        _genreSort.value = normalized
        _genreSortAsc.value = ascending
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit {
                it[KEY_GENRE_SORT] = normalized.name
                it[KEY_GENRE_SORT_ASC] = ascending
            }
        }
    }

    fun setPlaylistSort(option: PlaylistSortOption, ascending: Boolean = _playlistSortAsc.value) {
        val normalized = when (option) {
            PlaylistSortOption.NAME_ASC, PlaylistSortOption.NAME_DESC ->
                if (ascending) PlaylistSortOption.NAME_ASC else PlaylistSortOption.NAME_DESC
            else -> option
        }
        if (normalized != _playlistSort.value || ascending != _playlistSortAsc.value) {
            resetCollectionScrollAnchor(CollectionScrollSlot.PLAYLISTS)
        }
        _playlistSort.value = normalized
        _playlistSortAsc.value = ascending
        viewModelScope.launch(Dispatchers.IO) {
            context.playbackDataStore.edit {
                it[KEY_PLAYLIST_SORT] = normalized.name
                it[KEY_PLAYLIST_SORT_ASC] = ascending
            }
        }
    }

    fun refreshArtworkCacheSize() {
        viewModelScope.launch(Dispatchers.IO) {
            val diskBytes = Coil.imageLoader(context).diskCache?.size ?: 0L
            _artworkCacheSizeBytes.value = diskBytes
        }
    }

    fun clearArtworkCache(onComplete: (String) -> Unit = {}) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val loader = Coil.imageLoader(context)
                loader.diskCache?.clear()
                loader.memoryCache?.clear()
                _artworkCacheSizeBytes.value = loader.diskCache?.size ?: 0L
            }
            onComplete("artwork cache cleared")
        }
    }

    fun exportBackupToUri(uri: Uri, onComplete: (String) -> Unit) {
        viewModelScope.launch {
            val includeSettings = _includeSettingsInBackup.value
            val msg = withContext(Dispatchers.IO) {
                runCatching {
                    val extraSettings = if (includeSettings) buildAppSettingsBackupJson() else null
                    val json = repository.exportBackupJson(extraAppSettings = extraSettings)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open destination file")
                    if (includeSettings) "backup exported (with settings & eq)" else "backup exported"
                }.getOrElse { "export failed: ${it.message ?: "unknown error"}" }
            }
            onComplete(msg)
        }
    }

    fun importBackupFromUri(uri: Uri, onComplete: (String) -> Unit) {
        viewModelScope.launch {
            val msg = withContext(Dispatchers.IO) {
                runCatching {
                    val json = context.contentResolver.openInputStream(uri)?.use { input ->
                        input.bufferedReader(Charsets.UTF_8).readText()
                    } ?: error("Unable to open backup file")
                    repository.importBackupJson(json) { settingsObj ->
                        restoreAppSettingsFromBackupJson(settingsObj)
                    }
                }.getOrElse { "import failed: ${it.message ?: "invalid backup"}" }
            }
            onComplete(msg)
        }
    }

    private fun buildAppSettingsBackupJson(): org.json.JSONObject = org.json.JSONObject().apply {
        put("themeMode", _themeMode.value.name)
        put("accent", _accent.value.name)
        _customAccentHex.value?.let { put("customAccentHex", it) }
        put("savedCustomAccents", org.json.JSONArray(_savedCustomAccents.value))
        put("amoledPureBlack", _amoledPureBlack.value)
        put("albumGradientEnabled", _albumGradientEnabled.value)
        put("artistWatermarkEnabled", _artistWatermarkEnabled.value)
        put("animationType", _animationType.value.name)
        put("startupTab", _startupTab.value.name)
        put("nowPlayingControlStyle", _nowPlayingControlStyle.value.name)
        put("wp10ButtonPlacement", _wp10ButtonPlacement.value.name)
        put("showAudioQualityBadge", _showAudioQualityBadge.value)
        put("keepScreenOn", _keepScreenOn.value)
        put("showRemainingTime", _showRemainingTime.value)
        put("hiddenCollectionItems", _hiddenCollectionItems.value.sorted().joinToString(","))
        put("scrollbarPosition", _scrollbarPosition.value.key)
        val dsp = _dspConfig.value
        put("eqEnabled", dsp.eqEnabled)
        put("eqMode", dsp.eqMode.name)
        put("eqBands", serializeBands(dsp.bands))
        put("eqPreAmpDb", dsp.preAmpDb.toDouble())
        put("peqBandsJson", serializeParametricBandsJson(dsp.parametricBands))
        put("peqPreAmpDb", dsp.parametricPreAmpDb.toDouble())
        _activeParametricPresetName.value?.let { put("peqActivePreset", it) }
        put("peqSavedPresetsJson", serializeParametricPresetsJson(_userParametricPresets.value))
        put("eqAutoPreAmp", dsp.autoPreAmpEnabled)
        _activePresetName.value?.let { put("activePresetName", it) }
        put("crossfeedEnabled", dsp.crossfeedEnabled)
        put("crossfeedLevel", dsp.crossfeedLevel.toDouble())
        put("stereoBalance", dsp.balance.toDouble())
        put("monoDownmix", dsp.monoDownmixEnabled)
        put("softLimiter", dsp.softLimiterEnabled)
        put("deviceProfilesJson", serializeDeviceProfilesJson(_deviceProfiles.value))
    }

    private suspend fun restoreAppSettingsFromBackupJson(obj: org.json.JSONObject) {
        obj.optString("themeMode").takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { MetroThemeMode.valueOf(raw) }.getOrNull()?.let { setThemeMode(it) }
        }
        obj.optString("accent").takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { MetroAccent.valueOf(raw) }.getOrNull()?.let { selectPresetAccent(it) }
        }
        obj.optJSONArray("savedCustomAccents")?.let { arr ->
            val list = ArrayList<String>()
            for (i in 0 until arr.length()) {
                normalizeHexColor(arr.optString(i))?.let { if (it !in list) list.add(it) }
            }
            if (list.isNotEmpty()) {
                _savedCustomAccents.value = list
                context.playbackDataStore.edit { it[KEY_SAVED_CUSTOM_ACCENTS] = list.joinToString("\n") }
            }
        }
        obj.optString("customAccentHex").takeIf { it.isNotBlank() }?.let { hex ->
            normalizeHexColor(hex)?.let { selectCustomAccent(it) }
        }
        if (obj.has("amoledPureBlack")) setAmoledPureBlack(obj.optBoolean("amoledPureBlack", false))
        if (obj.has("albumGradientEnabled")) setAlbumGradientEnabled(obj.optBoolean("albumGradientEnabled", true))
        if (obj.has("artistWatermarkEnabled")) setArtistWatermarkEnabled(obj.optBoolean("artistWatermarkEnabled", true))
        obj.optString("animationType").takeIf { it.isNotBlank() }?.let { raw ->
            val resolved = runCatching { MetroAnimationType.valueOf(raw) }.getOrNull()
                ?: if (raw.equals("TURNSTILE_WHOLE_PAGE", ignoreCase = true) ||
                    raw.equals("turnstile_whole_page", ignoreCase = true)
                ) {
                    MetroAnimationType.TURNSTILE
                } else {
                    null
                }
            resolved?.let { setAnimationType(it) }
        }
        obj.optString("startupTab").takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { MetroStartupTab.valueOf(raw) }.getOrNull()?.let { setStartupTab(it) }
        }
        obj.optString("nowPlayingControlStyle").takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { NowPlayingControlStyle.valueOf(raw) }.getOrNull()?.let { setNowPlayingControlStyle(it) }
        }
        obj.optString("wp10ButtonPlacement").takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { Wp10ButtonPlacement.valueOf(raw) }.getOrNull()?.let { setWp10ButtonPlacement(it) }
        }
        if (obj.has("showAudioQualityBadge")) setShowAudioQualityBadge(obj.optBoolean("showAudioQualityBadge", false))
        if (obj.has("keepScreenOn")) setKeepScreenOn(obj.optBoolean("keepScreenOn", false))
        if (obj.has("showRemainingTime")) setShowRemainingTime(obj.optBoolean("showRemainingTime", false))
        if (obj.has("hiddenCollectionItems")) {
            val parsedHidden = obj.optString("hiddenCollectionItems")
                .split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toSet()
            setHiddenCollectionItems(parsedHidden)
        }
        obj.optString("scrollbarPosition").takeIf { it.isNotBlank() }?.let { raw ->
            setScrollbarPosition(com.melody.app.ui.metro.CollectionScrollbarPosition.fromKey(raw))
        }

        val cur = _dspConfig.value
        val restoredBands = obj.optString("eqBands").takeIf { it.isNotBlank() }
            ?.let { deserializeBands(it) }
            ?.takeIf { it.size == 10 }
            ?: cur.bands
        val restoredEqMode = obj.optString("eqMode").takeIf { it.isNotBlank() }
            ?.let { raw -> runCatching { EqMode.valueOf(raw) }.getOrNull() }
            ?: cur.eqMode
        val restoredPeqBands = obj.optString("peqBandsJson").takeIf { it.isNotBlank() }
            ?.let { deserializeParametricBandsJson(it) }
            ?.takeIf { it.isNotEmpty() }
            ?: cur.parametricBands
        obj.optString("peqActivePreset").takeIf { obj.has("peqActivePreset") }?.let { name ->
            setActiveParametricPresetName(name.takeIf { it.isNotBlank() })
        }
        obj.optString("peqSavedPresetsJson").takeIf { it.isNotBlank() }?.let { raw ->
            val parsed = deserializeParametricPresetsJson(raw)
            if (parsed.isNotEmpty()) {
                persistUserParametricPresets(parsed)
            }
        }
        updateDspConfig(
            cur.copy(
                eqEnabled = obj.optBoolean("eqEnabled", cur.eqEnabled),
                eqMode = restoredEqMode,
                bands = restoredBands,
                preAmpDb = obj.optDouble("eqPreAmpDb", cur.preAmpDb.toDouble()).toFloat().coerceIn(-12f, 12f),
                parametricBands = restoredPeqBands,
                parametricPreAmpDb = obj.optDouble("peqPreAmpDb", cur.parametricPreAmpDb.toDouble()).toFloat().coerceIn(-18f, 6f),
                autoPreAmpEnabled = obj.optBoolean("eqAutoPreAmp", cur.autoPreAmpEnabled),
                crossfeedEnabled = obj.optBoolean("crossfeedEnabled", cur.crossfeedEnabled),
                crossfeedLevel = obj.optDouble("crossfeedLevel", cur.crossfeedLevel.toDouble()).toFloat().coerceIn(0f, 0.75f),
                balance = obj.optDouble("stereoBalance", cur.balance.toDouble()).toFloat().coerceIn(-1f, 1f),
                monoDownmixEnabled = obj.optBoolean("monoDownmix", cur.monoDownmixEnabled),
                softLimiterEnabled = obj.optBoolean("softLimiter", cur.softLimiterEnabled)
            )
        )
        obj.optString("deviceProfilesJson").takeIf { it.isNotBlank() }?.let { raw ->
            val parsed = parseDeviceProfilesJson(raw)
            if (parsed.isNotEmpty()) {
                _deviceProfiles.value = parsed
                context.playbackDataStore.edit { it[KEY_DEVICE_DSP_PROFILES] = raw }
            }
        }
    }

    fun exportAllPlaylistsToTreeUri(treeUri: Uri, onComplete: (String) -> Unit) {
        viewModelScope.launch {
            val msg = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = DocumentFile.fromTreeUri(context, treeUri)
                        ?: error("Unable to open selected folder")
                    val playlists = repository.getAllPlaylistsWithTracks()
                    if (playlists.isEmpty()) return@runCatching "no playlists to export"
                    var exported = 0
                    playlists.forEach { (playlist, tracks) ->
                        val safeName = playlist.name
                            .replace(Regex("""[\\/:*?"<>|]"""), "_")
                            .trim()
                            .ifBlank { "playlist_${playlist.id}" }
                        val fileName = "$safeName.m3u8"
                        dir.findFile(fileName)?.delete()
                        val file = dir.createFile("audio/x-mpegurl", fileName)
                            ?: return@forEach
                        val content = M3uSerializer.export(tracks)
                        context.contentResolver.openOutputStream(file.uri)?.use { out ->
                            out.write(content.toByteArray(Charsets.UTF_8))
                        }
                        exported++
                    }
                    "exported $exported playlists (.m3u8)"
                }.getOrElse { "playlist export failed: ${it.message ?: "unknown error"}" }
            }
            onComplete(msg)
        }
    }

    fun importPlaylistsFromUris(uris: List<Uri>, onComplete: (String) -> Unit) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val msg = withContext(Dispatchers.IO) {
                runCatching {
                    var importedPlaylists = 0
                    var importedTracks = 0
                    uris.forEach { uri ->
                        val rawName = DocumentFile.fromSingleUri(context, uri)?.name
                            ?: uri.lastPathSegment?.substringAfterLast('/')
                            ?: "Imported Playlist"
                        val playlistName = rawName
                            .substringBeforeLast('.')
                            .ifBlank { rawName }
                        val content = context.contentResolver.openInputStream(uri)?.use { input ->
                            input.bufferedReader(Charsets.UTF_8).readText()
                        } ?: return@forEach
                        val count = repository.importM3uPlaylist(playlistName, content)
                        if (count > 0) {
                            importedPlaylists++
                            importedTracks += count
                        }
                    }
                    if (importedPlaylists > 0) {
                        "imported $importedPlaylists playlists ($importedTracks tracks)"
                    } else {
                        "no matching library tracks found in selected .m3u8 files"
                    }
                }.getOrElse { "playlist import failed: ${it.message ?: "unknown error"}" }
            }
            onComplete(msg)
        }
    }

    fun clearRecentlyPlayed(onComplete: (String) -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.clearRecentlyPlayed()
            }
            onComplete("recently played cleared")
        }
    }

    fun resetPlayCounts(onComplete: (String) -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.resetPlayCounts()
            }
            onComplete("play counts reset")
        }
    }

    fun buildDebugLog(): String {
        val dev = outputDevice.value
        val dsp = _dspConfig.value
        val err = _lastPlaybackError.value ?: _playback.value.playbackError ?: "None"
        return buildString {
            appendLine("=== Melody Debug Log ===")
            appendLine("Device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} (Android ${android.os.Build.VERSION.RELEASE})")
            appendLine("Output: ${dev.name} (USB DAC: ${dev.isUsbDac}, Max Ch: ${dev.maxChannelCount})")
            appendLine("Engine: Media3 / ExoPlayer | Pipeline: 32-bit float / 16-bit PCM")
            appendLine("TrueSource: ${dsp.bitPerfectMode} | ReplayGain: ${dsp.replayGainMode.label} (${dsp.replayGainPreAmpDb} dB)")
            appendLine("Last Playback Error: $err")
        }
    }

    private fun schedulePostStartupUpdateCheck() {
        if (!hasAutoCheckedThisProcess.compareAndSet(false, true)) return
        checkForUpdatesAfterStartup()
    }

    private data class UpdateCacheSnapshot(
        val release: ReleaseInfo?,
        val currentChangelogVersion: String,
        val currentChangelogBody: String,
        val etag: String?,
        val lastModified: String?,
        val rateLimitedUntilMs: Long,
        val skippedTag: String,
        val skippedCode: Int
    )

    private suspend fun readUpdateCache(): UpdateCacheSnapshot = withContext(Dispatchers.IO) {
        val p = context.playbackDataStore.data.first()
        val tag = p[KEY_CACHED_RELEASE_TAG].orEmpty()
        val release = if (tag.isBlank()) null else ReleaseInfo(
            tagName = tag,
            displayVersion = p[KEY_CACHED_RELEASE_VERSION_NAME].orEmpty().ifBlank { tag },
            name = p[KEY_CACHED_RELEASE_NAME].orEmpty(),
            changelog = p[KEY_CACHED_RELEASE_CHANGELOG].orEmpty(),
            htmlUrl = p[KEY_CACHED_RELEASE_HTML_URL].orEmpty(),
            apkDownloadUrl = p[KEY_CACHED_RELEASE_APK_URL]?.takeIf { it.isNotBlank() },
            apkAssetName = p[KEY_CACHED_RELEASE_APK_NAME]?.takeIf { it.isNotBlank() },
            apkSizeBytes = p[KEY_CACHED_RELEASE_APK_SIZE] ?: 0L,
            versionCode = p[KEY_CACHED_RELEASE_VERSION_CODE] ?: 0
        )
        UpdateCacheSnapshot(
            release = release,
            currentChangelogVersion = p[KEY_CURRENT_CHANGELOG_VERSION].orEmpty(),
            currentChangelogBody = p[KEY_CURRENT_CHANGELOG_BODY].orEmpty(),
            etag = p[KEY_UPDATE_ETAG]?.takeIf { it.isNotBlank() },
            lastModified = p[KEY_UPDATE_LAST_MODIFIED]?.takeIf { it.isNotBlank() },
            rateLimitedUntilMs = p[KEY_UPDATE_RATE_LIMIT_UNTIL_MS] ?: 0L,
            skippedTag = p[KEY_SKIPPED_UPDATE_TAG].orEmpty(),
            skippedCode = p[KEY_SKIPPED_UPDATE_CODE] ?: 0
        )
    }

    private suspend fun writeCurrentVersionChangelog(versionTag: String, changelog: String) {
        val clean = changelog.trim()
        if (clean.isBlank()) return
        withContext(Dispatchers.IO) {
            context.playbackDataStore.edit { p ->
                p[KEY_CURRENT_CHANGELOG_VERSION] = versionTag
                p[KEY_CURRENT_CHANGELOG_BODY] = clean
            }
        }
        _updateState.value = _updateState.value.copy(currentVersionChangelog = clean)
    }

    private suspend fun writeCachedRelease(release: ReleaseInfo?) {
        withContext(Dispatchers.IO) {
            context.playbackDataStore.edit { p ->
                if (release == null) {
                    p.remove(KEY_CACHED_RELEASE_TAG)
                    p.remove(KEY_CACHED_RELEASE_VERSION_NAME)
                    p.remove(KEY_CACHED_RELEASE_VERSION_CODE)
                    p.remove(KEY_CACHED_RELEASE_NAME)
                    p.remove(KEY_CACHED_RELEASE_CHANGELOG)
                    p.remove(KEY_CACHED_RELEASE_HTML_URL)
                    p.remove(KEY_CACHED_RELEASE_APK_URL)
                    p.remove(KEY_CACHED_RELEASE_APK_NAME)
                    p.remove(KEY_CACHED_RELEASE_APK_SIZE)
                } else {
                    p[KEY_CACHED_RELEASE_TAG] = release.tagName
                    p[KEY_CACHED_RELEASE_VERSION_NAME] = release.displayVersion
                    p[KEY_CACHED_RELEASE_VERSION_CODE] = release.versionCode
                    p[KEY_CACHED_RELEASE_NAME] = release.name
                    p[KEY_CACHED_RELEASE_CHANGELOG] = release.changelog
                    p[KEY_CACHED_RELEASE_HTML_URL] = release.htmlUrl
                    p[KEY_CACHED_RELEASE_APK_URL] = release.apkDownloadUrl.orEmpty()
                    p[KEY_CACHED_RELEASE_APK_NAME] = release.apkAssetName.orEmpty()
                    p[KEY_CACHED_RELEASE_APK_SIZE] = release.apkSizeBytes
                }
            }
        }
    }

    private fun shouldShowHeaderUpdateIcon(
        release: ReleaseInfo?,
        skippedTag: String,
        skippedCode: Int
    ): Boolean {
        if (release == null) return false
        return AppUpdatePolicy.isRemoteNewer(release, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE) &&
            !AppUpdatePolicy.isVersionSkipped(release, skippedTag, skippedCode)
    }

    private fun showUpdateOverlay(release: ReleaseInfo, showHeaderIcon: Boolean) {
        val prev = _updateState.value
        val preservedPath = prev.downloadedApkPath?.takeIf {
            prev.release?.tagName == release.tagName && File(it).exists()
        }
        _updateState.value = prev.copy(
            isChecking = false,
            release = release,
            showOverlay = true,
            showHeaderUpdateIcon = showHeaderIcon,
            isDownloading = false,
            downloadProgress = if (preservedPath != null) 1f else 0f,
            downloadedBytes = 0L,
            totalBytes = release.apkSizeBytes.coerceAtLeast(0L),
            downloadedApkPath = preservedPath,
            aboutStatusMessage = null,
            errorMessage = null
        )
    }

    fun openUpdateOverlay() {
        val current = _updateState.value
        if (current.release == null) return
        _updateState.value = current.copy(
            showOverlay = true,
            errorMessage = null
        )
    }

    /** Persists the outcome of a network check. Returns the pending newer release (if any). */
    private suspend fun applyFetchResult(
        result: FetchReleaseResult,
        cache: UpdateCacheSnapshot
    ): ReleaseInfo? {
        val now = System.currentTimeMillis()
        return when (result) {
            is FetchReleaseResult.Updated -> {
                withContext(Dispatchers.IO) {
                    context.playbackDataStore.edit { p ->
                        result.etag?.let { p[KEY_UPDATE_ETAG] = it } ?: p.remove(KEY_UPDATE_ETAG)
                        result.lastModified?.let { p[KEY_UPDATE_LAST_MODIFIED] = it } ?: p.remove(KEY_UPDATE_LAST_MODIFIED)
                        p[KEY_UPDATE_RATE_LIMIT_UNTIL_MS] = result.rateLimitedUntilEpochMs
                        p[KEY_UPDATE_LAST_SUCCESS_MS] = now
                    }
                }
                val newer = AppUpdatePolicy.isRemoteNewer(result.release, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
                if (!newer && result.release.changelog.isNotBlank()) {
                    writeCurrentVersionChangelog(BuildConfig.VERSION_NAME, result.release.changelog)
                }
                writeCachedRelease(if (newer) result.release else null)
                if (newer) result.release else null
            }
            is FetchReleaseResult.NotModified -> {
                withContext(Dispatchers.IO) {
                    context.playbackDataStore.edit { p ->
                        result.etag?.let { p[KEY_UPDATE_ETAG] = it }
                        result.lastModified?.let { p[KEY_UPDATE_LAST_MODIFIED] = it }
                        p[KEY_UPDATE_RATE_LIMIT_UNTIL_MS] = 0L
                        p[KEY_UPDATE_LAST_SUCCESS_MS] = now
                    }
                }
                cache.release?.takeIf {
                    AppUpdatePolicy.isRemoteNewer(it, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
                }
            }
            is FetchReleaseResult.Failure -> {
                if (result.rateLimitedUntilEpochMs > 0L) {
                    withContext(Dispatchers.IO) {
                        context.playbackDataStore.edit { p ->
                            p[KEY_UPDATE_RATE_LIMIT_UNTIL_MS] = result.rateLimitedUntilEpochMs
                        }
                    }
                }
                cache.release?.takeIf {
                    AppUpdatePolicy.isRemoteNewer(it, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
                }
            }
        }
    }

    private fun checkForUpdatesAfterStartup() {
        updateCheckJob = viewModelScope.launch {
            // Evaluate cached release immediately (before any network wait).
            var cache = readUpdateCache()
            if (cache.currentChangelogBody.isNotBlank() &&
                AppUpdateManager.normalizeVersionTag(cache.currentChangelogVersion) ==
                AppUpdateManager.normalizeVersionTag(BuildConfig.VERSION_NAME)
            ) {
                _updateState.value = _updateState.value.copy(
                    currentVersionChangelog = cache.currentChangelogBody
                )
            }
            if (AppUpdatePolicy.shouldClearCachedRelease(cache.release, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)) {
                val installedRelease = cache.release
                if (installedRelease != null && installedRelease.changelog.isNotBlank()) {
                    writeCurrentVersionChangelog(BuildConfig.VERSION_NAME, installedRelease.changelog)
                }
                writeCachedRelease(null)
                cache = cache.copy(release = null)
            }
            fun applyPendingRelease(r: ReleaseInfo?, skippedTag: String, skippedCode: Int) {
                val showIcon = shouldShowHeaderUpdateIcon(r, skippedTag, skippedCode)
                if (r != null && showIcon) {
                    val shouldPromptNow = !_updateState.value.showOverlay && AppUpdatePolicy.shouldPrompt(
                        r, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE,
                        skippedTag, skippedCode, sessionDismissedTag
                    )
                    _updateState.value = _updateState.value.copy(
                        release = r,
                        showHeaderUpdateIcon = true,
                        showOverlay = if (shouldPromptNow) true else _updateState.value.showOverlay,
                        errorMessage = if (shouldPromptNow) null else _updateState.value.errorMessage
                    )
                } else {
                    _updateState.value = _updateState.value.copy(
                        showHeaderUpdateIcon = false
                    )
                }
            }
            applyPendingRelease(cache.release, cache.skippedTag, cache.skippedCode)

            delay(600L)
            startupScanJob?.join()
            _isScanning.filter { !it }.first()
            withTimeoutOrNull(1500L) {
                controllerReady.filter { it }.first()
            }
            delay(800L)

            if (_updateState.value.isChecking) return@launch
            val freshCache = readUpdateCache()
            val result = appUpdateManager.fetchLatestReleaseWithCache(
                cachedETag = freshCache.etag,
                cachedLastModified = freshCache.lastModified,
                rateLimitedUntilEpochMs = freshCache.rateLimitedUntilMs,
                skipApiIfRateLimited = true
            )
            val pending = applyFetchResult(result, freshCache)
            val postFetchCache = readUpdateCache()
            applyPendingRelease(pending, postFetchCache.skippedTag, postFetchCache.skippedCode)
        }
    }

    fun checkForUpdatesManually() {
        hasAutoCheckedThisProcess.set(true)
        if (_updateState.value.isChecking) return
        updateCheckJob?.cancel()
        sessionDismissedTag = null
        updateCheckJob = viewModelScope.launch {
            _updateState.value = _updateState.value.copy(
                isChecking = true,
                aboutStatusMessage = "checking for updates...",
                errorMessage = null
            )
            val cache = readUpdateCache()
            val result = appUpdateManager.fetchLatestReleaseWithCache(
                cachedETag = cache.etag,
                cachedLastModified = cache.lastModified,
                rateLimitedUntilEpochMs = cache.rateLimitedUntilMs,
                skipApiIfRateLimited = false
            )
            val pending = applyFetchResult(result, cache)
            if (pending != null) {
                val showIcon = shouldShowHeaderUpdateIcon(pending, cache.skippedTag, cache.skippedCode)
                showUpdateOverlay(pending, showHeaderIcon = showIcon)
            } else if (result is FetchReleaseResult.Failure) {
                val err = result.error
                val msg = if (err is GitHubRateLimitException || result.rateLimitedUntilEpochMs > 0L) {
                    AppUpdateManager.formatRateLimitMessage(
                        (err as? GitHubRateLimitException)?.resetAtEpochMs ?: result.rateLimitedUntilEpochMs
                    )
                } else formatUpdateError(err)
                _updateState.value = _updateState.value.copy(isChecking = false, aboutStatusMessage = msg)
            } else {
                _updateState.value = _updateState.value.copy(
                    isChecking = false,
                    showHeaderUpdateIcon = false,
                    aboutStatusMessage = "you're up to date (v${BuildConfig.VERSION_NAME})",
                    errorMessage = null
                )
            }
        }
    }

    /** "later" / back / outside tap / dismissal: session-only, nothing persisted. */
    fun onCancelUpdate() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        sessionDismissedTag = _updateState.value.release?.tagName
        _updateState.value = _updateState.value.copy(
            showOverlay = false,
            isDownloading = false,
            downloadProgress = 0f,
            downloadedBytes = 0L,
            totalBytes = 0L,
            errorMessage = null
        )
    }

    /** Explicit "skip this version": persisted until a newer version is published. */
    fun onIgnoreUpdateVersion() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        val release = _updateState.value.release
        sessionDismissedTag = release?.tagName
        _updateState.value = _updateState.value.copy(
            showOverlay = false,
            showHeaderUpdateIcon = false,
            isDownloading = false,
            downloadProgress = 0f,
            downloadedBytes = 0L,
            totalBytes = 0L,
            errorMessage = null
        )
        if (release != null) {
            persistScope.launch {
                context.playbackDataStore.edit { prefs ->
                    prefs[KEY_SKIPPED_UPDATE_TAG] = release.tagName
                    prefs[KEY_SKIPPED_UPDATE_CODE] = release.versionCode
                }
            }
        }
    }

    fun onDownloadUpdate() {
        val current = _updateState.value
        val release = current.release ?: return
        if (current.isDownloading) return

        if (release.apkDownloadUrl.isNullOrBlank()) {
            AppUpdateManager.openReleasePage(context, release.htmlUrl).onFailure { err ->
                _updateState.value = _updateState.value.copy(errorMessage = formatUpdateError(err))
            }
            return
        }

        updateDownloadJob?.cancel()
        updateDownloadJob = viewModelScope.launch {
            _updateState.value = _updateState.value.copy(
                isDownloading = true,
                downloadProgress = 0f,
                downloadedBytes = 0L,
                totalBytes = release.apkSizeBytes.coerceAtLeast(0L),
                downloadedApkPath = null,
                errorMessage = null
            )
            val result = appUpdateManager.downloadApk(release) { prog ->
                _updateState.value = _updateState.value.copy(
                    downloadProgress = prog.progress,
                    downloadedBytes = prog.downloadedBytes,
                    totalBytes = prog.totalBytes
                )
            }
            result.onSuccess { file ->
                _updateState.value = _updateState.value.copy(
                    isDownloading = false,
                    downloadProgress = 1f,
                    downloadedApkPath = file.absolutePath,
                    installTrigger = _updateState.value.installTrigger + 1,
                    errorMessage = null
                )
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _updateState.value = _updateState.value.copy(
                    isDownloading = false,
                    errorMessage = formatUpdateError(err)
                )
            }
        }
    }

    fun setUpdateErrorMessage(message: String?) {
        _updateState.value = _updateState.value.copy(errorMessage = message)
    }

    private fun formatUpdateError(err: Throwable): String = when (err) {
        is UnknownHostException -> "unable to reach github — check your internet connection"
        is SocketTimeoutException -> "connection timed out — try again"
        is GitHubRateLimitException -> AppUpdateManager.formatRateLimitMessage(err.resetAtEpochMs)
        else -> (err.message?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: "update failed — try again")
    }

    override fun onCleared() {
        mediaStoreDebounceJob?.cancel()
        mediaStoreObserver?.let { observer ->
            runCatching { context.contentResolver.unregisterContentObserver(observer) }
            mediaStoreObserver = null
        }
        updateCheckJob?.cancel()
        updateDownloadJob?.cancel()
        mediaController?.let { persistPlaybackState(it.currentPosition.coerceAtLeast(0L)) }
        controllerFuture?.let { MediaController.releaseFuture(it) }
        super.onCleared()
    }

    companion object {
        private val hasAutoCheckedThisProcess = AtomicBoolean(false)
        private val hasAutoScannedThisProcess = AtomicBoolean(false)
        private const val MEDIASTORE_OBSERVER_DEBOUNCE_MS = 2000L
        private const val MISSING_FILE_ERROR_MESSAGE = "file not found on device — removed from library"
        private const val PERMISSION_REQUIRED_ERROR_MESSAGE = "storage permission required to play this track"
        private const val ACCESS_DENIED_ERROR_MESSAGE = "access denied for this track — rescan library or re-add folder"
        private const val EXTRA_QUEUE_SLOT_UID = "melody_queue_slot_uid"
    }
}
