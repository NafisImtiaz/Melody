package com.melody.app.widget

import android.content.Context
import android.content.SharedPreferences
import com.melody.app.ui.metro.MetroAccent
import com.melody.app.ui.metro.MetroThemeMode
import com.melody.app.ui.metro.NowPlayingControlStyle

data class MelodyWidgetState(
    // Playback snapshot
    val hasTrack: Boolean = false,
    val isPlaying: Boolean = false,
    val trackId: Long = 0L,
    val trackUri: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val albumArtUri: String? = null,

    // Appearance snapshot
    val themeMode: MetroThemeMode = MetroThemeMode.SYSTEM,
    val amoledPureBlack: Boolean = false,
    val accentArgb: Int = DEFAULT_ACCENT_ARGB,
    val controlStyle: NowPlayingControlStyle = NowPlayingControlStyle.WINDOWS_PHONE_8_1
) {
    companion object {
        const val DEFAULT_ACCENT_ARGB = 0xFFA20025.toInt() // MetroAccent.CRIMSON
    }
}

object MelodyWidgetStateStore {
    private const val PREFS_NAME = "melody_widget_state"

    private const val KEY_HAS_TRACK = "has_track"
    private const val KEY_IS_PLAYING = "is_playing"
    private const val KEY_TRACK_ID = "track_id"
    private const val KEY_TRACK_URI = "track_uri"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_ALBUM = "album"
    private const val KEY_DURATION_MS = "duration_ms"
    private const val KEY_ALBUM_ART_URI = "album_art_uri"

    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_AMOLED_PURE_BLACK = "amoled_pure_black"
    private const val KEY_ACCENT_ARGB = "accent_argb"
    private const val KEY_CONTROL_STYLE = "control_style"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(context: Context): MelodyWidgetState {
        val sp = prefs(context)
        val themeMode = sp.getString(KEY_THEME_MODE, null)
            ?.let { runCatching { MetroThemeMode.valueOf(it) }.getOrNull() }
            ?: MetroThemeMode.SYSTEM
        val controlStyle = sp.getString(KEY_CONTROL_STYLE, null)
            ?.let { runCatching { NowPlayingControlStyle.valueOf(it) }.getOrNull() }
            ?: NowPlayingControlStyle.WINDOWS_PHONE_8_1
        val defaultAccent = MetroAccent.CRIMSON.color.value.let { MelodyWidgetState.DEFAULT_ACCENT_ARGB }

        return MelodyWidgetState(
            hasTrack = sp.getBoolean(KEY_HAS_TRACK, false),
            isPlaying = sp.getBoolean(KEY_IS_PLAYING, false),
            trackId = sp.getLong(KEY_TRACK_ID, 0L),
            trackUri = sp.getString(KEY_TRACK_URI, "").orEmpty(),
            title = sp.getString(KEY_TITLE, "").orEmpty(),
            artist = sp.getString(KEY_ARTIST, "").orEmpty(),
            album = sp.getString(KEY_ALBUM, "").orEmpty(),
            durationMs = sp.getLong(KEY_DURATION_MS, 0L),
            albumArtUri = sp.getString(KEY_ALBUM_ART_URI, null)?.takeIf { it.isNotBlank() },
            themeMode = themeMode,
            amoledPureBlack = sp.getBoolean(KEY_AMOLED_PURE_BLACK, false),
            accentArgb = sp.getInt(KEY_ACCENT_ARGB, defaultAccent),
            controlStyle = controlStyle
        )
    }

    fun savePlayback(
        context: Context,
        hasTrack: Boolean,
        isPlaying: Boolean,
        trackId: Long,
        trackUri: String = "",
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        albumArtUri: String?
    ) {
        prefs(context).edit()
            .putBoolean(KEY_HAS_TRACK, hasTrack)
            .putBoolean(KEY_IS_PLAYING, isPlaying)
            .putLong(KEY_TRACK_ID, trackId)
            .putString(KEY_TRACK_URI, trackUri)
            .putString(KEY_TITLE, title)
            .putString(KEY_ARTIST, artist)
            .putString(KEY_ALBUM, album)
            .putLong(KEY_DURATION_MS, durationMs.coerceAtLeast(0L))
            .putString(KEY_ALBUM_ART_URI, albumArtUri.orEmpty())
            .apply()
    }

    fun updateIsPlaying(context: Context, isPlaying: Boolean) {
        prefs(context).edit()
            .putBoolean(KEY_IS_PLAYING, isPlaying)
            .apply()
    }

    fun clearPlayback(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_HAS_TRACK, false)
            .putBoolean(KEY_IS_PLAYING, false)
            .putLong(KEY_TRACK_ID, 0L)
            .putString(KEY_TRACK_URI, "")
            .putString(KEY_TITLE, "")
            .putString(KEY_ARTIST, "")
            .putString(KEY_ALBUM, "")
            .putLong(KEY_DURATION_MS, 0L)
            .putString(KEY_ALBUM_ART_URI, "")
            .apply()
    }

    fun saveAppearance(
        context: Context,
        themeMode: MetroThemeMode,
        amoledPureBlack: Boolean,
        accentArgb: Int,
        controlStyle: NowPlayingControlStyle
    ) {
        prefs(context).edit()
            .putString(KEY_THEME_MODE, themeMode.name)
            .putBoolean(KEY_AMOLED_PURE_BLACK, amoledPureBlack)
            .putInt(KEY_ACCENT_ARGB, accentArgb)
            .putString(KEY_CONTROL_STYLE, controlStyle.name)
            .apply()
    }
}
