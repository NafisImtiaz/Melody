package com.melody.app.navigation

import androidx.compose.runtime.saveable.Saver
import com.melody.app.ui.screens.SettingsCategory
import org.json.JSONArray
import org.json.JSONObject

sealed class MelodyRoute {
    data object Home : MelodyRoute()
    data class Library(val tab: Int = 0, val openSearch: Boolean = false) : MelodyRoute()
    data class AlbumDetail(val albumName: String, val albumArtist: String? = null) : MelodyRoute()
    data class ArtistDetail(val artistName: String) : MelodyRoute()
    data class GenreDetail(val genreName: String) : MelodyRoute()
    data class PlaylistDetail(val playlistId: Long) : MelodyRoute()
    data class FolderDetail(
        val folderPath: String,
        val displayName: String,
        val safTreeUri: String? = null
    ) : MelodyRoute()
    data object Favourites : MelodyRoute()
    data object MostPlayed : MelodyRoute()
    data object History : MelodyRoute()
    data object NowPlaying : MelodyRoute()
    data object Lyrics : MelodyRoute()
    data object Equalizer : MelodyRoute()
    data object Queue : MelodyRoute()
    data object Settings : MelodyRoute()
    data class SettingsDetail(val category: SettingsCategory) : MelodyRoute()
    data object AudioInspection : MelodyRoute()
}

fun MelodyRoute.hasBottomAppBar(): Boolean = when (this) {
    is MelodyRoute.Settings, is MelodyRoute.SettingsDetail, is MelodyRoute.Lyrics -> false
    else -> true
}

fun MelodyRoute.allowsMiniPlayer(homePage: Int): Boolean = when (this) {
    is MelodyRoute.Home -> homePage != 0
    is MelodyRoute.Library,
    is MelodyRoute.AlbumDetail,
    is MelodyRoute.ArtistDetail,
    is MelodyRoute.GenreDetail,
    is MelodyRoute.PlaylistDetail,
    is MelodyRoute.FolderDetail,
    is MelodyRoute.Favourites,
    is MelodyRoute.MostPlayed,
    is MelodyRoute.History,
    is MelodyRoute.AudioInspection -> true
    else -> false
}

val MelodyRouteBackStackSaver: Saver<List<MelodyRoute>, String> = Saver(
    save = { stack ->
        val arr = JSONArray()
        stack.forEach { route ->
            val obj = JSONObject()
            when (route) {
                is MelodyRoute.Home -> obj.put("type", "home")
                is MelodyRoute.Library -> {
                    obj.put("type", "library")
                    obj.put("tab", route.tab)
                    obj.put("openSearch", route.openSearch)
                }
                is MelodyRoute.AlbumDetail -> {
                    obj.put("type", "album_detail")
                    obj.put("albumName", route.albumName)
                    if (route.albumArtist != null) {
                        obj.put("albumArtist", route.albumArtist)
                    }
                }
                is MelodyRoute.ArtistDetail -> {
                    obj.put("type", "artist_detail")
                    obj.put("artistName", route.artistName)
                }
                is MelodyRoute.GenreDetail -> {
                    obj.put("type", "genre_detail")
                    obj.put("genreName", route.genreName)
                }
                is MelodyRoute.PlaylistDetail -> {
                    obj.put("type", "playlist_detail")
                    obj.put("playlistId", route.playlistId)
                }
                is MelodyRoute.FolderDetail -> {
                    obj.put("type", "folder_detail")
                    obj.put("folderPath", route.folderPath)
                    obj.put("displayName", route.displayName)
                    if (route.safTreeUri != null) {
                        obj.put("safTreeUri", route.safTreeUri)
                    }
                }
                is MelodyRoute.Favourites -> obj.put("type", "favourites")
                is MelodyRoute.MostPlayed -> obj.put("type", "most_played")
                is MelodyRoute.History -> obj.put("type", "history")
                is MelodyRoute.NowPlaying -> obj.put("type", "now_playing")
                is MelodyRoute.Lyrics -> obj.put("type", "lyrics")
                is MelodyRoute.Equalizer -> obj.put("type", "equalizer")
                is MelodyRoute.Queue -> obj.put("type", "queue")
                is MelodyRoute.Settings -> obj.put("type", "settings")
                is MelodyRoute.SettingsDetail -> {
                    obj.put("type", "settings_detail")
                    obj.put("category", route.category.name)
                }
                is MelodyRoute.AudioInspection -> obj.put("type", "audio_inspection")
            }
            arr.put(obj)
        }
        arr.toString()
    },
    restore = { saved ->
        runCatching {
            val arr = JSONArray(saved)
            val restored = ArrayList<MelodyRoute>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val route: MelodyRoute? = when (obj.optString("type")) {
                    "home" -> MelodyRoute.Home
                    "library" -> MelodyRoute.Library(
                        tab = obj.optInt("tab", 0),
                        openSearch = obj.optBoolean("openSearch", false)
                    )
                    "album_detail" -> {
                        val albumName = obj.optString("albumName")
                        if (albumName.isNotEmpty()) {
                            val albumArtist = if (obj.has("albumArtist") && !obj.isNull("albumArtist")) {
                                obj.optString("albumArtist")
                            } else {
                                null
                            }
                            MelodyRoute.AlbumDetail(albumName = albumName, albumArtist = albumArtist)
                        } else null
                    }
                    "artist_detail" -> {
                        val artistName = obj.optString("artistName")
                        if (artistName.isNotEmpty()) MelodyRoute.ArtistDetail(artistName) else null
                    }
                    "genre_detail" -> {
                        val genreName = obj.optString("genreName")
                        if (genreName.isNotEmpty()) MelodyRoute.GenreDetail(genreName) else null
                    }
                    "playlist_detail" -> {
                        if (obj.has("playlistId")) MelodyRoute.PlaylistDetail(obj.optLong("playlistId")) else null
                    }
                    "folder_detail" -> {
                        val folderPath = obj.optString("folderPath")
                        val displayName = obj.optString("displayName")
                        if (folderPath.isNotEmpty() && displayName.isNotEmpty()) {
                            val safTreeUri = if (obj.has("safTreeUri") && !obj.isNull("safTreeUri")) {
                                obj.optString("safTreeUri")
                            } else {
                                null
                            }
                            MelodyRoute.FolderDetail(
                                folderPath = folderPath,
                                displayName = displayName,
                                safTreeUri = safTreeUri
                            )
                        } else null
                    }
                    "favourites" -> MelodyRoute.Favourites
                    "most_played" -> MelodyRoute.MostPlayed
                    "history" -> MelodyRoute.History
                    "now_playing" -> MelodyRoute.NowPlaying
                    "lyrics" -> MelodyRoute.Lyrics
                    "equalizer" -> MelodyRoute.Equalizer
                    "queue" -> MelodyRoute.Queue
                    "settings" -> MelodyRoute.Settings
                    "settings_detail" -> {
                        val catName = obj.optString("category")
                        runCatching { SettingsCategory.valueOf(catName) }
                            .getOrNull()
                            ?.let { MelodyRoute.SettingsDetail(it) }
                    }
                    "audio_inspection" -> MelodyRoute.AudioInspection
                    else -> null
                }
                if (route != null) restored.add(route)
            }
            restored.ifEmpty { listOf(MelodyRoute.Home) }
        }.getOrElse { listOf(MelodyRoute.Home) }
    }
)
