package com.melody.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MelodyDao {

    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE ASC")
    fun observeAllTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE isFavourite = 1 ORDER BY CASE WHEN favouriteOrder > 0 THEN 0 ELSE 1 END ASC, favouriteOrder ASC, title COLLATE NOCASE ASC")
    fun observeFavourites(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks ORDER BY dateAddedSec DESC LIMIT 40")
    fun observeRecentlyAdded(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE playCount > 0 ORDER BY playCount DESC, lastPlayedAtMs DESC LIMIT 20")
    fun observeMostPlayed(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE lastPlayedAtMs > 0 ORDER BY lastPlayedAtMs DESC LIMIT 20")
    fun observePlayHistory(): Flow<List<TrackEntity>>

    @Query(
        """
        SELECT album,
               albumArtist,
               MAX(year) AS year,
               COUNT(*) AS trackCount,
               MAX(albumArtUri) AS albumArtUri
        FROM tracks
        GROUP BY album, albumArtist
        ORDER BY album COLLATE NOCASE ASC, albumArtist COLLATE NOCASE ASC
        """
    )
    fun observeAlbums(): Flow<List<AlbumSummary>>

    @Query(
        """
        SELECT artist,
               COUNT(DISTINCT album) AS albumCount,
               COUNT(*) AS trackCount,
               MAX(albumArtUri) AS albumArtUri
        FROM tracks
        GROUP BY artist
        ORDER BY artist COLLATE NOCASE ASC
        """
    )
    fun observeArtists(): Flow<List<ArtistSummary>>

    @Query(
        """
        SELECT CASE WHEN genre = '' THEN 'Unknown Genre' ELSE genre END AS genre,
               COUNT(*) AS trackCount
        FROM tracks
        GROUP BY CASE WHEN genre = '' THEN 'Unknown Genre' ELSE genre END
        ORDER BY genre COLLATE NOCASE ASC
        """
    )
    fun observeGenres(): Flow<List<GenreSummary>>

    @Query("SELECT * FROM tracks WHERE album = :album ORDER BY discNumber ASC, trackNumber ASC, title COLLATE NOCASE ASC")
    fun observeTracksByAlbum(album: String): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE album = :album AND albumArtist = :albumArtist ORDER BY discNumber ASC, trackNumber ASC, title COLLATE NOCASE ASC")
    fun observeTracksByAlbumAndArtist(album: String, albumArtist: String): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE artist = :artist ORDER BY album COLLATE NOCASE ASC, discNumber ASC, trackNumber ASC")
    fun observeTracksByArtist(artist: String): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE (CASE WHEN genre = '' THEN 'Unknown Genre' ELSE genre END) = :genre ORDER BY title COLLATE NOCASE ASC")
    fun observeTracksByGenre(genre: String): Flow<List<TrackEntity>>

    @Query(
        """
        SELECT * FROM tracks
        WHERE title LIKE '%' || :query || '%'
           OR artist LIKE '%' || :query || '%'
           OR album LIKE '%' || :query || '%'
        ORDER BY title COLLATE NOCASE ASC
        """
    )
    fun searchTracks(query: String): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks")
    suspend fun getAllTracksOnce(): List<TrackEntity>

    @Query("SELECT id FROM tracks")
    suspend fun getAllTrackIds(): List<Long>

    @Query("DELETE FROM tracks WHERE id IN (:ids)")
    suspend fun deleteTracksByIds(ids: List<Long>)

    @Query("DELETE FROM playlist_tracks WHERE trackId IN (:trackIds)")
    suspend fun deletePlaylistRefsForTracks(trackIds: List<Long>)

    @Query("DELETE FROM tracks WHERE id = :trackId")
    suspend fun deleteTrackById(trackId: Long)

    @Transaction
    suspend fun deleteTracksAndRefsChunked(staleIds: List<Long>) {
        if (staleIds.isEmpty()) return
        staleIds.chunked(500).forEach { chunk ->
            deletePlaylistRefsForTracks(chunk)
            deleteTracksByIds(chunk)
        }
    }

    @Transaction
    suspend fun deleteTrackAndRefs(trackId: Long) {
        deletePlaylistRefsForTracks(listOf(trackId))
        deleteTrackById(trackId)
    }

    @Query("SELECT * FROM tracks WHERE uri = :uri LIMIT 1")
    suspend fun getTrackByUri(uri: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE uri IN (:uris)")
    suspend fun getTracksByUris(uris: List<String>): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE id = :id LIMIT 1")
    fun getTrackByIdSync(id: Long): TrackEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTracksIgnore(tracks: List<TrackEntity>)

    @Update
    suspend fun updateTracks(tracks: List<TrackEntity>)

    @Transaction
    suspend fun upsertTracksPreservingState(scanned: List<TrackEntity>) {
        if (scanned.isEmpty()) return
        val existingByUri = HashMap<String, TrackEntity>(scanned.size)
        scanned.asSequence()
            .map { it.uri }
            .distinct()
            .chunked(500)
            .forEach { uriChunk ->
                getTracksByUris(uriChunk).forEach { existingByUri[it.uri] = it }
            }
        val toInsert = ArrayList<TrackEntity>()
        val toUpdate = ArrayList<TrackEntity>()
        for (track in scanned) {
            val existing = existingByUri[track.uri]
            if (existing == null) {
                toInsert.add(track)
            } else {
                val preservedLrcPath = existing.lrcPath?.takeIf { it.contains("/lyrics/track_") }
                    ?: track.lrcPath
                    ?: existing.lrcPath
                val merged = track.copy(
                    id = existing.id,
                    isFavourite = existing.isFavourite,
                    favouriteOrder = existing.favouriteOrder,
                    playCount = existing.playCount,
                    lastPlayedAtMs = existing.lastPlayedAtMs,
                    lrcPath = preservedLrcPath
                )
                if (merged != existing) {
                    toUpdate.add(merged)
                }
            }
        }
        if (toInsert.isNotEmpty()) insertTracksIgnore(toInsert)
        if (toUpdate.isNotEmpty()) updateTracks(toUpdate)
    }

    @Query("UPDATE tracks SET isFavourite = :favourite WHERE id = :trackId")
    suspend fun setFavourite(trackId: Long, favourite: Boolean)

    @Query("SELECT COALESCE(MAX(favouriteOrder), 0) + 1 FROM tracks WHERE isFavourite = 1")
    suspend fun nextFavouriteOrder(): Int

    @Query("UPDATE tracks SET isFavourite = :favourite, favouriteOrder = :order WHERE id = :trackId")
    suspend fun setFavouriteWithOrder(trackId: Long, favourite: Boolean, order: Int)

    @Query("UPDATE tracks SET isFavourite = 0, favouriteOrder = 0 WHERE id IN (:trackIds)")
    suspend fun removeFavourites(trackIds: List<Long>)

    @Transaction
    suspend fun removeFavouritesChunked(trackIds: List<Long>) {
        if (trackIds.isEmpty()) return
        trackIds.chunked(500).forEach { chunk ->
            removeFavourites(chunk)
        }
    }

    @Query("UPDATE tracks SET favouriteOrder = :order WHERE id = :trackId")
    suspend fun updateFavouriteOrder(trackId: Long, order: Int)

    @Transaction
    suspend fun reorderFavourites(orderedTrackIds: List<Long>) {
        orderedTrackIds.forEachIndexed { idx, id ->
            updateFavouriteOrder(id, idx + 1)
        }
    }

    @Query("UPDATE tracks SET lrcPath = :lrcPath WHERE id = :trackId")
    suspend fun updateTrackLrcPath(trackId: Long, lrcPath: String?)

    @Query("UPDATE tracks SET playCount = playCount + 1, lastPlayedAtMs = :playedAtMs WHERE id = :trackId")
    suspend fun incrementPlayCount(trackId: Long, playedAtMs: Long)

    @Query("UPDATE tracks SET lastPlayedAtMs = 0")
    suspend fun clearRecentlyPlayed()

    @Query("UPDATE tracks SET playCount = 0")
    suspend fun resetPlayCounts()

    @Query("DELETE FROM tracks")
    suspend fun clearAllTracks()

    // Playlists
    @Query("SELECT * FROM playlists ORDER BY CASE WHEN pinnedAtMs > 0 THEN 0 ELSE 1 END ASC, pinnedAtMs ASC, name COLLATE NOCASE ASC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query(
        """
        SELECT pt.playlistId AS playlistId, COUNT(pt.trackId) AS trackCount
        FROM playlist_tracks pt
        INNER JOIN tracks t ON t.id = pt.trackId
        GROUP BY pt.playlistId
        """
    )
    fun observePlaylistTrackCounts(): Flow<List<PlaylistTrackCount>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("UPDATE playlists SET name = :name, modifiedAtMs = :modifiedAtMs WHERE id = :playlistId")
    suspend fun renamePlaylist(
        playlistId: Long,
        name: String,
        modifiedAtMs: Long = System.currentTimeMillis()
    )

    @Query("UPDATE playlists SET coverArtUri = :coverArtUri, modifiedAtMs = :modifiedAtMs WHERE id = :playlistId")
    suspend fun updatePlaylistCoverArt(
        playlistId: Long,
        coverArtUri: String?,
        modifiedAtMs: Long = System.currentTimeMillis()
    )

    @Query("UPDATE playlists SET modifiedAtMs = :modifiedAtMs WHERE id = :playlistId")
    suspend fun touchPlaylistModified(
        playlistId: Long,
        modifiedAtMs: Long = System.currentTimeMillis()
    )

    @Query("SELECT COUNT(*) FROM playlists WHERE pinnedAtMs > 0")
    suspend fun countPinnedPlaylists(): Int

    @Query("SELECT pinnedAtMs FROM playlists WHERE id = :playlistId")
    suspend fun getPlaylistPinnedAt(playlistId: Long): Long?

    @Query("UPDATE playlists SET pinnedAtMs = :pinnedAtMs WHERE id = :playlistId")
    suspend fun updatePlaylistPinnedAt(playlistId: Long, pinnedAtMs: Long)

    @Transaction
    suspend fun setPlaylistPinned(
        playlistId: Long,
        pinned: Boolean,
        maxPinned: Int = PlaylistEntity.MAX_PINNED_PLAYLISTS,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val currentPinnedAt = getPlaylistPinnedAt(playlistId) ?: return false
        if (!pinned) {
            if (currentPinnedAt > 0L) {
                updatePlaylistPinnedAt(playlistId, 0L)
            }
            return true
        }
        if (currentPinnedAt > 0L) return true
        if (countPinnedPlaylists() >= maxPinned) return false
        updatePlaylistPinnedAt(playlistId, nowMs.coerceAtLeast(1L))
        return true
    }

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN playlist_tracks pt ON t.id = pt.trackId
        WHERE pt.playlistId = :playlistId
        ORDER BY pt.position ASC
        """
    )
    fun observePlaylistTracks(playlistId: Long): Flow<List<TrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylistTracks(refs: List<PlaylistTrackCrossRef>)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun nextPlaylistPosition(playlistId: Long): Int

    @Query("SELECT trackId FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun getPlaylistTrackIds(playlistId: Long): List<Long>

    @Transaction
    suspend fun addTrackToPlaylist(playlistId: Long, trackId: Long) {
        if (trackId in getPlaylistTrackIds(playlistId)) return
        val pos = nextPlaylistPosition(playlistId)
        insertPlaylistTracks(listOf(PlaylistTrackCrossRef(playlistId, trackId, pos)))
        touchPlaylistModified(playlistId)
    }

    @Transaction
    suspend fun addTracksToPlaylist(playlistId: Long, trackIds: List<Long>) {
        if (trackIds.isEmpty()) return
        val existingIds = getPlaylistTrackIds(playlistId).toHashSet()
        val toInsert = trackIds.distinct().filter { it !in existingIds }
        if (toInsert.isEmpty()) return
        var pos = nextPlaylistPosition(playlistId)
        val refs = toInsert.map { trackId ->
            PlaylistTrackCrossRef(playlistId, trackId, pos++)
        }
        insertPlaylistTracks(refs)
        touchPlaylistModified(playlistId)
    }

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun deletePlaylistTrackRow(playlistId: Long, trackId: Long): Int

    @Transaction
    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        if (deletePlaylistTrackRow(playlistId, trackId) > 0) {
            touchPlaylistModified(playlistId)
        }
    }

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun clearPlaylistTracks(playlistId: Long)

    @Transaction
    suspend fun reorderPlaylistTracks(playlistId: Long, orderedTrackIds: List<Long>) {
        clearPlaylistTracks(playlistId)
        val uniqueIds = orderedTrackIds.distinct()
        if (uniqueIds.isNotEmpty()) {
            insertPlaylistTracks(
                uniqueIds.mapIndexed { idx, trackId ->
                    PlaylistTrackCrossRef(playlistId, trackId, idx)
                }
            )
        }
        touchPlaylistModified(playlistId)
    }

    // EQ Presets
    @Query("SELECT * FROM eq_presets ORDER BY isBuiltIn DESC, name COLLATE NOCASE ASC")
    fun observeEqPresets(): Flow<List<EqPresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEqPreset(preset: EqPresetEntity): Long

    @Query("DELETE FROM eq_presets WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteEqPreset(id: Long)

    // SAF Folders
    @Query("SELECT * FROM saf_folders ORDER BY displayName COLLATE NOCASE ASC")
    fun observeSafFolders(): Flow<List<SafFolderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSafFolder(folder: SafFolderEntity)

    @Query("DELETE FROM saf_folders WHERE treeUri = :treeUri")
    suspend fun deleteSafFolder(treeUri: String)

    // Excluded Folders
    @Query("SELECT * FROM excluded_folders ORDER BY path COLLATE NOCASE ASC")
    fun observeExcludedFolders(): Flow<List<ExcludedFolderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExcludedFolder(folder: ExcludedFolderEntity)

    @Query("DELETE FROM excluded_folders WHERE path = :path")
    suspend fun deleteExcludedFolder(path: String)

    @Query(
        """
        SELECT id FROM tracks
        WHERE folderPath = :folderPrefix COLLATE NOCASE
           OR folderPath LIKE :escapedPrefix || '/%' ESCAPE '\'
        """
    )
    suspend fun getTrackIdsByFolderPrefix(folderPrefix: String, escapedPrefix: String): List<Long>

    @Transaction
    suspend fun deleteTracksByFolderPrefix(folderPrefix: String, escapedPrefix: String) {
        val ids = getTrackIdsByFolderPrefix(folderPrefix, escapedPrefix)
        if (ids.isNotEmpty()) {
            deleteTracksAndRefsChunked(ids)
        }
    }

    @Query("SELECT id FROM tracks WHERE uri LIKE :escapedTreeUri || '/document/%' ESCAPE '\\'")
    suspend fun getTrackIdsBySafTreeUriPrefix(escapedTreeUri: String): List<Long>
}
