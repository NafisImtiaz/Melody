package com.melody.app.data

import com.melody.app.data.db.AlbumSummary
import com.melody.app.data.db.ArtistSummary
import com.melody.app.data.db.EqPresetEntity
import com.melody.app.data.db.ExcludedFolderEntity
import com.melody.app.data.db.GenreSummary
import com.melody.app.data.db.MelodyDao
import com.melody.app.data.db.PlaylistEntity
import com.melody.app.data.db.SafFolderEntity
import com.melody.app.data.db.TrackEntity
import com.melody.app.data.scanner.AlbumArtPriority
import com.melody.app.data.scanner.MediaScanner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibraryRepository @Inject constructor(
    private val dao: MelodyDao,
    private val scanner: MediaScanner
) {
    val allTracks: Flow<List<TrackEntity>> = dao.observeAllTracks()
    val albums: Flow<List<AlbumSummary>> = dao.observeAlbums()
    val artists: Flow<List<ArtistSummary>> = dao.observeArtists()
    val genres: Flow<List<GenreSummary>> = dao.observeGenres()
    val favourites: Flow<List<TrackEntity>> = dao.observeFavourites()
    val recentlyAdded: Flow<List<TrackEntity>> = dao.observeRecentlyAdded()
    val mostPlayed: Flow<List<TrackEntity>> = dao.observeMostPlayed()
    val playHistory: Flow<List<TrackEntity>> = dao.observePlayHistory()
    val playlists: Flow<List<PlaylistEntity>> = dao.observePlaylists()
    val eqPresets: Flow<List<EqPresetEntity>> = dao.observeEqPresets()
    val safFolders: Flow<List<SafFolderEntity>> = dao.observeSafFolders()
    val excludedFolders: Flow<List<ExcludedFolderEntity>> = dao.observeExcludedFolders()

    fun tracksByAlbum(album: String): Flow<List<TrackEntity>> = dao.observeTracksByAlbum(album)
    fun tracksByArtist(artist: String): Flow<List<TrackEntity>> = dao.observeTracksByArtist(artist)
    fun tracksByGenre(genre: String): Flow<List<TrackEntity>> = dao.observeTracksByGenre(genre)
    fun playlistTracks(playlistId: Long): Flow<List<TrackEntity>> = dao.observePlaylistTracks(playlistId)
    fun search(query: String): Flow<List<TrackEntity>> = dao.searchTracks(query)

    suspend fun getTrackByUri(uri: String): TrackEntity? = dao.getTrackByUri(uri)

    suspend fun rescanLibrary(albumArtPriority: AlbumArtPriority = AlbumArtPriority.EMBEDDED_FIRST) {
        val folders = dao.observeSafFolders().first().map { it.treeUri }
        val excluded = dao.observeExcludedFolders().first().map { it.path }
        scanner.scanAll(
            safTreeUris = folders,
            excludedFolders = excluded,
            albumArtPriority = albumArtPriority,
            onBatch = { batch ->
                if (batch.isNotEmpty()) {
                    dao.upsertTracksPreservingState(batch)
                }
            }
        )
    }

    suspend fun addExcludedFolder(path: String) {
        val clean = path.trim()
        if (clean.isBlank()) return
        dao.insertExcludedFolder(ExcludedFolderEntity(path = clean))
        dao.deleteTracksByFolderPrefix(clean)
    }

    suspend fun removeExcludedFolder(path: String) {
        dao.deleteExcludedFolder(path)
        rescanLibrary()
    }

    suspend fun addSafFolder(treeUri: String, displayName: String) {
        dao.insertSafFolder(SafFolderEntity(treeUri = treeUri, displayName = displayName))
        rescanLibrary()
    }

    suspend fun removeSafFolder(treeUri: String) {
        dao.deleteSafFolder(treeUri)
    }

    suspend fun toggleFavourite(track: TrackEntity) {
        dao.setFavourite(track.id, !track.isFavourite)
    }

    suspend fun updateTrackLrcPath(trackId: Long, lrcPath: String?) {
        dao.updateTrackLrcPath(trackId, lrcPath)
    }

    suspend fun recordPlay(trackId: Long) {
        dao.incrementPlayCount(trackId, System.currentTimeMillis())
    }

    suspend fun createPlaylist(name: String, initialTrackIds: List<Long> = emptyList()): Long {
        val id = dao.insertPlaylist(PlaylistEntity(name = name))
        initialTrackIds.forEach { trackId ->
            dao.addTrackToPlaylist(id, trackId)
        }
        return id
    }

    suspend fun addTrackToPlaylist(playlistId: Long, trackId: Long) {
        dao.addTrackToPlaylist(playlistId, trackId)
    }

    suspend fun addTracksToPlaylist(playlistId: Long, trackIds: List<Long>) {
        dao.addTracksToPlaylist(playlistId, trackIds)
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        dao.removeTrackFromPlaylist(playlistId, trackId)
    }

    suspend fun updatePlaylistCoverArt(playlistId: Long, coverArtUri: String?) {
        dao.updatePlaylistCoverArt(playlistId, coverArtUri)
    }

    suspend fun renamePlaylist(playlistId: Long, name: String) = dao.renamePlaylist(playlistId, name)

    suspend fun deletePlaylist(playlistId: Long) = dao.deletePlaylist(playlistId)

    suspend fun saveEqPreset(preset: EqPresetEntity): Long = dao.upsertEqPreset(preset)

    suspend fun deleteEqPreset(id: Long) = dao.deleteEqPreset(id)

    suspend fun exportBackupJson(): String {
        val allTracks = dao.getAllTracksOnce()
        val playlists = dao.observePlaylists().first()

        val root = JSONObject()
        root.put("version", 1)

        val favsArr = JSONArray()
        val playsArr = JSONArray()
        allTracks.forEach { t ->
            if (t.isFavourite) favsArr.put(t.uri)
            if (t.playCount > 0 || t.lastPlayedAtMs > 0L) {
                playsArr.put(
                    JSONObject().apply {
                        put("uri", t.uri)
                        put("playCount", t.playCount)
                        put("lastPlayedAtMs", t.lastPlayedAtMs)
                    }
                )
            }
        }
        root.put("favourites", favsArr)
        root.put("playCounts", playsArr)

        val playlistsArr = JSONArray()
        playlists.forEach { p ->
            val tracks = dao.observePlaylistTracks(p.id).first()
            val urisArr = JSONArray().apply { tracks.forEach { put(it.uri) } }
            playlistsArr.put(
                JSONObject().apply {
                    put("name", p.name)
                    if (!p.coverArtUri.isNullOrBlank()) put("coverArtUri", p.coverArtUri)
                    put("trackUris", urisArr)
                }
            )
        }
        root.put("playlists", playlistsArr)
        return root.toString(2)
    }

    suspend fun importBackupJson(rawJson: String): String {
        val root = JSONObject(rawJson)
        val allTracks = dao.getAllTracksOnce()
        val trackByUri = allTracks.associateBy { it.uri }

        val favSet = HashSet<String>()
        root.optJSONArray("favourites")?.let { arr ->
            for (i in 0 until arr.length()) {
                val u = arr.optString(i)
                if (u.isNotBlank()) favSet.add(u)
            }
        }

        val playMap = HashMap<String, Pair<Int, Long>>()
        root.optJSONArray("playCounts")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val u = obj.optString("uri")
                if (u.isNotBlank()) {
                    playMap[u] = obj.optInt("playCount", 0) to obj.optLong("lastPlayedAtMs", 0L)
                }
            }
        }

        val updatedTracks = ArrayList<TrackEntity>()
        var favRestored = 0
        var playRestored = 0
        allTracks.forEach { track ->
            val newFav = track.isFavourite || (track.uri in favSet)
            val playEntry = playMap[track.uri]
            val newCount = maxOf(track.playCount, playEntry?.first ?: 0)
            val newPlayedAt = maxOf(track.lastPlayedAtMs, playEntry?.second ?: 0L)
            if (newFav != track.isFavourite || newCount != track.playCount || newPlayedAt != track.lastPlayedAtMs) {
                if (newFav && !track.isFavourite) favRestored++
                if (newCount > track.playCount) playRestored++
                updatedTracks.add(
                    track.copy(
                        isFavourite = newFav,
                        playCount = newCount,
                        lastPlayedAtMs = newPlayedAt
                    )
                )
            }
        }
        if (updatedTracks.isNotEmpty()) {
            dao.updateTracks(updatedTracks)
        }

        val existingPlaylists = dao.observePlaylists().first().associateBy { it.name.lowercase() }
        var playlistsRestored = 0
        root.optJSONArray("playlists")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name").trim()
                if (name.isBlank()) continue
                val coverUri = obj.optString("coverArtUri").takeIf { it.isNotBlank() }
                val trackIds = ArrayList<Long>()
                obj.optJSONArray("trackUris")?.let { uriArr ->
                    for (j in 0 until uriArr.length()) {
                        trackByUri[uriArr.optString(j)]?.let { trackIds.add(it.id) }
                    }
                }
                val existing = existingPlaylists[name.lowercase()]
                if (existing == null) {
                    val newId = dao.insertPlaylist(PlaylistEntity(name = name, coverArtUri = coverUri))
                    if (trackIds.isNotEmpty()) dao.addTracksToPlaylist(newId, trackIds)
                    playlistsRestored++
                } else if (trackIds.isNotEmpty()) {
                    val existingIds = dao.observePlaylistTracks(existing.id).first().map { it.id }.toSet()
                    val missing = trackIds.filter { it !in existingIds }
                    if (missing.isNotEmpty()) {
                        dao.addTracksToPlaylist(existing.id, missing)
                        playlistsRestored++
                    }
                }
            }
        }

        return "Restored $favRestored favourites, $playRestored play counts, $playlistsRestored playlists"
    }
}
