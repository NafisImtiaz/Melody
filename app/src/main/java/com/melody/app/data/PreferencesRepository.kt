package com.melody.app.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

private val Context.playbackDataStore by preferencesDataStore(name = "playback_prefs")

object MelodyPreferenceKeys {
    val KEY_LAST_TRACK_URI = stringPreferencesKey("last_track_uri")
    val KEY_LAST_POSITION_MS = longPreferencesKey("last_position_ms")
    val KEY_LAST_QUEUE_URIS = stringPreferencesKey("last_queue_uris")
    val KEY_MIN_TRACK_DURATION_SEC = intPreferencesKey("min_track_duration_sec")
    val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
    val KEY_ACCENT = stringPreferencesKey("accent")
    val KEY_CUSTOM_ACCENT_HEX = stringPreferencesKey("custom_accent_hex")
    val KEY_SAVED_CUSTOM_ACCENTS = stringPreferencesKey("saved_custom_accents")
    val KEY_AMOLED_PURE_BLACK = booleanPreferencesKey("amoled_pure_black")
    val KEY_ALBUM_GRADIENT = booleanPreferencesKey("album_gradient_enabled")
    val KEY_ARTIST_WATERMARK = booleanPreferencesKey("artist_watermark_enabled")
    val KEY_ANIMATIONS_ENABLED = booleanPreferencesKey("animations_enabled")
    val KEY_ANIMATION_TYPE = stringPreferencesKey("animation_type")
    val KEY_STARTUP_TAB = stringPreferencesKey("startup_tab")
    val KEY_NOW_PLAYING_CONTROL_STYLE = stringPreferencesKey("now_playing_control_style")
    val KEY_WP10_BUTTON_PLACEMENT = stringPreferencesKey("wp10_button_placement")
    val KEY_SHOW_AUDIO_BADGE = booleanPreferencesKey("show_audio_quality_badge")
    val KEY_KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
    val KEY_BIT_PERFECT_MODE = booleanPreferencesKey("bit_perfect_mode")
    val KEY_DIRECT_USB_DRIVER = booleanPreferencesKey("direct_usb_driver_enabled")
    val KEY_DIRECT_USB_VOLUME_PERCENT = intPreferencesKey("direct_usb_volume_percent")
    val KEY_EQ_ENABLED = booleanPreferencesKey("eq_enabled")
    val KEY_EQ_BANDS_JSON = stringPreferencesKey("eq_bands_serialized")
    val KEY_EQ_PREAMP_DB = floatPreferencesKey("eq_preamp_db")
    val KEY_EQ_AUTO_PREAMP = booleanPreferencesKey("eq_auto_preamp")
    val KEY_ACTIVE_EQ_PRESET = stringPreferencesKey("active_eq_preset_name")
    val KEY_EQ_MODE = stringPreferencesKey("eq_mode")
    val KEY_PEQ_BANDS_JSON = stringPreferencesKey("peq_bands_json")
    val KEY_PEQ_PREAMP_DB = floatPreferencesKey("peq_preamp_db")
    val KEY_PEQ_ACTIVE_PRESET = stringPreferencesKey("peq_active_preset")
    val KEY_PEQ_SAVED_PRESETS_JSON = stringPreferencesKey("peq_saved_presets_json")
    val KEY_CROSSFEED_ENABLED = booleanPreferencesKey("crossfeed_enabled")
    val KEY_CROSSFEED_LEVEL = floatPreferencesKey("crossfeed_level")
    val KEY_STEREO_BALANCE = floatPreferencesKey("stereo_balance")
    val KEY_MONO_DOWNMIX = booleanPreferencesKey("mono_downmix_enabled")
    val KEY_SOFT_LIMITER_ENABLED = booleanPreferencesKey("soft_limiter_enabled")
    val KEY_RENEGOTIATE_ON_DAC_CONNECT = booleanPreferencesKey("renegotiate_on_dac_connect")
    val KEY_OEM_BACKGROUND_ACTIVITY_CONFIRMED = booleanPreferencesKey("oem_background_activity_confirmed")
    val KEY_DIRECT_USB_OEM_PROMPT_SHOWN = booleanPreferencesKey("direct_usb_oem_prompt_shown")
    val KEY_GAPLESS_PLAYBACK = booleanPreferencesKey("gapless_playback")
    val KEY_REPLAY_GAIN_MODE = stringPreferencesKey("replay_gain_mode")
    val KEY_REPLAY_GAIN_PREAMP = floatPreferencesKey("replay_gain_preamp_db")
    val KEY_CROSSFADE_SEC = intPreferencesKey("crossfade_sec")
    val KEY_AUDIO_FOCUS_MODE = stringPreferencesKey("audio_focus_mode")
    val KEY_DECODER_PRIORITY = stringPreferencesKey("decoder_priority")
    val KEY_DSD_QUALITY = stringPreferencesKey("dsd_conversion_quality")
    val KEY_DSD_TARGET_RATE = stringPreferencesKey("dsd_target_pcm_rate")
    val KEY_DSD_OUTPUT_MODE = stringPreferencesKey("dsd_output_mode")
    val KEY_RESUME_ON_LAUNCH = booleanPreferencesKey("resume_on_launch")
    val KEY_PAUSE_ON_DISCONNECT = booleanPreferencesKey("pause_on_disconnect")
    val KEY_AUTO_PLAY_ON_CONNECT = booleanPreferencesKey("auto_play_on_connect")
    val KEY_SWIPE_MINI_PLAYER = booleanPreferencesKey("swipe_mini_player_to_skip")
    val KEY_NOW_PLAYING_ARTWORK_GESTURES = booleanPreferencesKey("now_playing_artwork_gestures")
    val KEY_HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
    val KEY_HEADSET_BUTTON_BEHAVIOR = stringPreferencesKey("headset_button_behavior")
    val KEY_NOTIFICATION_ACTION_STYLE = stringPreferencesKey("notification_action_style")
    val KEY_DEFAULT_SLEEP_TIMER = stringPreferencesKey("default_sleep_timer")
    val KEY_FADE_OUT_ON_SLEEP_TIMER = booleanPreferencesKey("fade_out_on_sleep_timer")
    val KEY_SLEEP_TIMER_FINISH_CURRENT_SONG = booleanPreferencesKey("sleep_timer_finish_current_song")
    val KEY_INCLUDE_SETTINGS_IN_BACKUP = booleanPreferencesKey("include_settings_in_backup")
    val KEY_FADE_ON_PAUSE_RESUME = booleanPreferencesKey("fade_on_pause_resume")
    val KEY_TRACK_TAP_BEHAVIOR = stringPreferencesKey("track_tap_behavior")
    val KEY_PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
    val KEY_RESET_SPEED_ON_NEXT_TRACK = booleanPreferencesKey("reset_speed_on_next_track")
    val KEY_IGNORE_LEADING_ARTICLES = booleanPreferencesKey("ignore_leading_articles")
    val KEY_HIDE_CUE_BACKING_FILES = booleanPreferencesKey("hide_cue_backing_files")
    val KEY_SHOW_REMAINING_TIME = booleanPreferencesKey("show_remaining_time")
    val KEY_HIDDEN_COLLECTION_ITEMS = stringPreferencesKey("hidden_collection_items")
    val KEY_COLLECTION_SCROLLBAR_POSITION = stringPreferencesKey("collection_scrollbar_position")
    val KEY_AUTO_SCAN_ON_STARTUP = booleanPreferencesKey("auto_scan_on_startup")
    val KEY_ALBUM_ART_PRIORITY = stringPreferencesKey("album_art_priority")
    val KEY_SPLIT_MULTI_ARTIST = booleanPreferencesKey("split_multi_artist")
    val KEY_LOCAL_LYRICS = booleanPreferencesKey("local_lyrics")
    val KEY_ALBUMS_IS_GRID = booleanPreferencesKey("albums_is_grid")
    val KEY_ARTISTS_IS_GRID = booleanPreferencesKey("artists_is_grid")
    val KEY_GENRES_IS_GRID = booleanPreferencesKey("genres_is_grid")
    val KEY_ALBUM_SORT = stringPreferencesKey("album_sort_option")
    val KEY_ARTIST_SORT = stringPreferencesKey("artist_sort_option")
    val KEY_TRACK_SORT = stringPreferencesKey("track_sort_option")
    val KEY_GENRE_SORT = stringPreferencesKey("genre_sort_option")
    val KEY_PLAYLIST_SORT = stringPreferencesKey("playlist_sort_option")
    val KEY_ALBUM_SORT_ASC = booleanPreferencesKey("album_sort_asc")
    val KEY_ARTIST_SORT_ASC = booleanPreferencesKey("artist_sort_asc")
    val KEY_TRACK_SORT_ASC = booleanPreferencesKey("track_sort_asc")
    val KEY_GENRE_SORT_ASC = booleanPreferencesKey("genre_sort_asc")
    val KEY_PLAYLIST_SORT_ASC = booleanPreferencesKey("playlist_sort_asc")
    val KEY_AUTO_SWITCH_DSP = booleanPreferencesKey("auto_switch_dsp_by_device")
    val KEY_DEVICE_DSP_PROFILES = stringPreferencesKey("device_dsp_profiles_json")
    val KEY_UPDATE_SNOOZE_UNTIL_MS = longPreferencesKey("update_snooze_until_ms")
    val KEY_IGNORED_UPDATE_TAG = stringPreferencesKey("ignored_update_tag")
    val KEY_SKIPPED_UPDATE_TAG = stringPreferencesKey("skipped_update_tag")
    val KEY_SKIPPED_UPDATE_CODE = intPreferencesKey("skipped_update_code")
    val KEY_UPDATE_ETAG = stringPreferencesKey("update_etag")
    val KEY_UPDATE_LAST_MODIFIED = stringPreferencesKey("update_last_modified")
    val KEY_UPDATE_RATE_LIMIT_UNTIL_MS = longPreferencesKey("update_rate_limit_until_ms")
    val KEY_UPDATE_LAST_SUCCESS_MS = longPreferencesKey("update_last_success_ms")
    val KEY_CACHED_RELEASE_TAG = stringPreferencesKey("cached_release_tag")
    val KEY_CACHED_RELEASE_VERSION_NAME = stringPreferencesKey("cached_release_version_name")
    val KEY_CACHED_RELEASE_VERSION_CODE = intPreferencesKey("cached_release_version_code")
    val KEY_CACHED_RELEASE_NAME = stringPreferencesKey("cached_release_name")
    val KEY_CACHED_RELEASE_CHANGELOG = stringPreferencesKey("cached_release_changelog")
    val KEY_CACHED_RELEASE_HTML_URL = stringPreferencesKey("cached_release_html_url")
    val KEY_CACHED_RELEASE_APK_URL = stringPreferencesKey("cached_release_apk_url")
    val KEY_CACHED_RELEASE_APK_NAME = stringPreferencesKey("cached_release_apk_name")
    val KEY_CACHED_RELEASE_APK_SIZE = longPreferencesKey("cached_release_apk_size")
    val KEY_CACHED_RELEASE_APK_SHA256 = stringPreferencesKey("cached_release_apk_sha256")
    val KEY_CURRENT_CHANGELOG_VERSION = stringPreferencesKey("current_changelog_version")
    val KEY_CURRENT_CHANGELOG_BODY = stringPreferencesKey("current_changelog_body")
}

@Singleton
class PreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    val data: Flow<Preferences>
        get() = context.playbackDataStore.data

    suspend fun snapshot(): Preferences = data.first()

    suspend fun edit(transform: suspend (MutablePreferences) -> Unit) {
        context.playbackDataStore.edit(transform)
    }

    suspend fun <T> set(key: Preferences.Key<T>, value: T) {
        edit { prefs -> prefs[key] = value }
    }

    suspend fun remove(key: Preferences.Key<*>) {
        edit { prefs -> prefs.remove(key) }
    }
}
