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
import com.melody.app.data.parser.M3uSerializer
import com.melody.app.data.scanner.AlbumArtPriority
import com.melody.app.data.scanner.MediaScanner
import com.melody.app.data.scanner.TrackArtworkFetcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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
    val playlistTrackCounts: Flow<Map<Long, Int>> = dao.observePlaylistTrackCounts()
        .map { rows -> rows.associate { it.playlistId to it.trackCount } }
    val eqPresets: Flow<List<EqPresetEntity>> = dao.observeEqPresets()
    val safFolders: Flow<List<SafFolderEntity>> = dao.observeSafFolders()
    val excludedFolders: Flow<List<ExcludedFolderEntity>> = dao.observeExcludedFolders()

    fun tracksByAlbum(album: String): Flow<List<TrackEntity>> = dao.observeTracksByAlbum(album)
    fun tracksByArtist(artist: String): Flow<List<TrackEntity>> = dao.observeTracksByArtist(artist)
    fun tracksByGenre(genre: String): Flow<List<TrackEntity>> = dao.observeTracksByGenre(genre)
    fun playlistTracks(playlistId: Long): Flow<List<TrackEntity>> = dao.observePlaylistTracks(playlistId)
    fun search(query: String): Flow<List<TrackEntity>> = dao.searchTracks(query)

    suspend fun getTrackByUri(uri: String): TrackEntity? = dao.getTrackByUri(uri)

    suspend fun deleteTrackById(trackId: Long) {
        dao.deleteTrackAndRefs(trackId)
        TrackArtworkFetcher.invalidateTrackArtUri(trackId)
    }

    suspend fun rescanLibrary(
        albumArtPriority: AlbumArtPriority = AlbumArtPriority.EMBEDDED_FIRST,
        onProgress: ((scanned: Int, total: Int) -> Unit)? = null,
        forceFullScan: Boolean = false
    ) {
        val hasStoragePermission = scanner.hasStoragePermission()
        val folders = dao.observeSafFolders().first().map { it.treeUri }
        val excluded = dao.observeExcludedFolders().first().map { it.path }
        if (!hasStoragePermission && folders.isEmpty()) {
            return
        }
        val existingByUri = if (forceFullScan) {
            emptyMap()
        } else {
            dao.getAllTracksOnce().associateBy { it.uri }
        }
        val accessibleSafTrees = HashSet<String>()
        var upsertedAny = false
        val scanned = scanner.scanAll(
            safTreeUris = folders,
            excludedFolders = excluded,
            albumArtPriority = albumArtPriority,
            onBatch = { batch ->
                if (batch.isNotEmpty()) {
                    upsertedAny = true
                    dao.upsertTracksPreservingState(batch)
                }
            },
            onProgress = onProgress,
            onAccessibleSafTrees = { accessibleSafTrees.addAll(it) },
            existingTracksByUri = existingByUri,
            forceFullScan = forceFullScan
        )

        val scannedUris = scanned.mapTo(HashSet(scanned.size)) { it.uri }
        val allExisting = dao.getAllTracksOnce()
        val activeTreePrefixes = folders.map { it.trimEnd('/') + "/document/" }
        val accessibleTreePrefixes = accessibleSafTrees.map { it.trimEnd('/') + "/document/" }

        val staleIds = allExisting.asSequence()
            .filter { track ->
                if (track.uri in scannedUris) return@filter false
                val isMediaStore = track.uri.startsWith("content://media/")
                if (isMediaStore) {
                    // Only prune MediaStore tracks when storage permission is granted
                    hasStoragePermission
                } else {
                    // For SAF tracks, only prune if their tree was accessible during this scan
                    // or is no longer in the user's configured SAF folder list (protects unmounted SD cards).
                    val belongsToConfiguredTree = activeTreePrefixes.any { track.uri.startsWith(it) }
                    !belongsToConfiguredTree || accessibleTreePrefixes.any { track.uri.startsWith(it) }
                }
            }
            .map { it.id }
            .toList()
        if (staleIds.isNotEmpty()) {
            dao.deleteTracksAndRefsChunked(staleIds)
        }
        if (upsertedAny || staleIds.isNotEmpty() || forceFullScan) {
            TrackArtworkFetcher.clearTrackArtUriCache()
        }
    }

    suspend fun addExcludedFolder(path: String) {
        val raw = path.trim()
        if (raw.isBlank()) return
        val clean = if (raw == "/") "/" else raw.trimEnd('/')
        if (clean.isBlank()) return
        dao.insertExcludedFolder(ExcludedFolderEntity(path = clean))
        if (clean != "/") {
            dao.deleteTracksByFolderPrefix(clean, escapeSqlLike(clean))
            TrackArtworkFetcher.clearTrackArtUriCache()
        }
    }

    suspend fun removeExcludedFolder(path: String, rescan: Boolean = true) {
        dao.deleteExcludedFolder(path)
        if (rescan) {
            rescanLibrary()
        }
    }

    suspend fun addSafFolder(
        treeUri: String,
        displayName: String,
        albumArtPriority: AlbumArtPriority = AlbumArtPriority.EMBEDDED_FIRST,
        onProgress: ((scanned: Int, total: Int) -> Unit)? = null
    ) {
        dao.insertSafFolder(SafFolderEntity(treeUri = treeUri, displayName = displayName))
        rescanLibrary(albumArtPriority = albumArtPriority, onProgress = onProgress)
    }

    suspend fun removeSafFolder(treeUri: String) {
        dao.deleteSafFolder(treeUri)
        val cleanTreeUri = treeUri.trimEnd('/')
        if (cleanTreeUri.isNotBlank()) {
            val orphanIds = dao.getTrackIdsBySafTreeUriPrefix(escapeSqlLike(cleanTreeUri))
            if (orphanIds.isNotEmpty()) {
                dao.deleteTracksAndRefsChunked(orphanIds)
                orphanIds.forEach { TrackArtworkFetcher.invalidateTrackArtUri(it) }
            }
        }
    }

    suspend fun toggleFavourite(track: TrackEntity): Boolean {
        val nextFav = !track.isFavourite
        val order = if (nextFav) dao.nextFavouriteOrder() else 0
        dao.setFavouriteWithOrder(track.id, nextFav, order)
        return nextFav
    }

    suspend fun removeFavourites(trackIds: List<Long>) {
        if (trackIds.isEmpty()) return
        dao.removeFavouritesChunked(trackIds)
    }

    private fun escapeSqlLike(value: String): String =
        value.replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")

    suspend fun reorderFavourites(orderedTrackIds: List<Long>) {
        if (orderedTrackIds.isEmpty()) return
        dao.reorderFavourites(orderedTrackIds)
    }

    suspend fun updateTrackLrcPath(trackId: Long, lrcPath: String?) {
        dao.updateTrackLrcPath(trackId, lrcPath)
    }

    suspend fun recordPlay(trackId: Long) {
        dao.incrementPlayCount(trackId, System.currentTimeMillis())
    }

    suspend fun clearRecentlyPlayed() = dao.clearRecentlyPlayed()

    suspend fun resetPlayCounts() = dao.resetPlayCounts()

    suspend fun getAllPlaylistsWithTracks(): List<Pair<PlaylistEntity, List<TrackEntity>>> {
        val playlists = dao.observePlaylists().first()
        return playlists.map { pl -> pl to dao.observePlaylistTracks(pl.id).first() }
    }

    suspend fun importM3uPlaylist(name: String, content: String): Int {
        val entries = M3uSerializer.parseEntries(content)
        if (entries.isEmpty()) return 0
        val allTracks = dao.getAllTracksOnce()
        val byUri = allTracks.associateBy { it.uri }
        val byUriTail = allTracks.associateBy { it.uri.substringAfterLast('/').lowercase() }
        val byArtistTitle = allTracks.associateBy { "${it.artist.trim().lowercase()}|${it.title.trim().lowercase()}" }
        val byTitle = allTracks.associateBy { it.title.trim().lowercase() }
        val matchedIds = entries.mapNotNull { entry ->
            val raw = entry.uriOrPath
            val fileName = raw.substringAfterLast('/').substringAfterLast('\\').lowercase()
            val decodedFileName = runCatching { java.net.URLDecoder.decode(fileName, "UTF-8") }
                .getOrDefault(fileName)
            val stem = decodedFileName.substringBeforeLast('.').trim()
            val cleanedStem = stem.replace(Regex("""^\d+\s*[-._)]\s*"""), "").trim()
            val extKey = if (!entry.extinfArtist.isNullOrBlank() && !entry.extinfTitle.isNullOrBlank()) {
                "${entry.extinfArtist.lowercase()}|${entry.extinfTitle.lowercase()}"
            } else {
                null
            }
            byUri[raw]?.id
                ?: byUriTail[fileName]?.id
                ?: byUriTail[decodedFileName]?.id
                ?: extKey?.let { byArtistTitle[it]?.id }
                ?: entry.extinfTitle?.lowercase()?.let { byTitle[it]?.id }
                ?: byTitle[stem]?.id
                ?: byTitle[cleanedStem]?.id
        }.distinct()
        if (matchedIds.isEmpty()) return 0
        val cleanName = name.trim().ifBlank { "Imported Playlist" }
        val existing = dao.observePlaylists().first().firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
        if (existing == null) {
            val id = dao.insertPlaylist(PlaylistEntity(name = cleanName))
            dao.addTracksToPlaylist(id, matchedIds)
        } else {
            val existingIds = dao.observePlaylistTracks(existing.id).first().map { it.id }.toSet()
            val missing = matchedIds.filter { it !in existingIds }
            if (missing.isNotEmpty()) dao.addTracksToPlaylist(existing.id, missing)
        }
        return matchedIds.size
    }

    suspend fun createPlaylist(name: String, initialTrackIds: List<Long> = emptyList()): Long {
        val id = dao.insertPlaylist(PlaylistEntity(name = name))
        val uniqueIds = initialTrackIds.distinct()
        if (uniqueIds.isNotEmpty()) {
            dao.addTracksToPlaylist(id, uniqueIds)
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

    suspend fun reorderPlaylistTracks(playlistId: Long, orderedTrackIds: List<Long>) {
        dao.reorderPlaylistTracks(playlistId, orderedTrackIds)
    }

    suspend fun updatePlaylistCoverArt(playlistId: Long, coverArtUri: String?) {
        dao.updatePlaylistCoverArt(playlistId, coverArtUri)
    }

    suspend fun renamePlaylist(playlistId: Long, name: String) = dao.renamePlaylist(playlistId, name)

    suspend fun deletePlaylist(playlistId: Long) = dao.deletePlaylist(playlistId)

    suspend fun setPlaylistPinned(playlistId: Long, pinned: Boolean): Boolean =
        dao.setPlaylistPinned(playlistId, pinned)

    suspend fun saveEqPreset(preset: EqPresetEntity): Long = dao.upsertEqPreset(preset)

    suspend fun deleteEqPreset(id: Long) = dao.deleteEqPreset(id)

    suspend fun exportBackupJson(extraAppSettings: JSONObject? = null): String {
        val allTracks = dao.getAllTracksOnce()
        val playlists = dao.observePlaylists().first()

        val root = JSONObject()
        root.put("version", 2)

        val orderedFavs = allTracks
            .filter { it.isFavourite }
            .sortedWith(
                compareBy<TrackEntity> { if (it.favouriteOrder > 0) 0 else 1 }
                    .thenBy { it.favouriteOrder }
                    .thenBy { it.title.lowercase() }
            )
        val favsArr = JSONArray()
        val favOrdersObj = JSONObject()
        orderedFavs.forEachIndexed { idx, t ->
            favsArr.put(t.uri)
            val order = if (t.favouriteOrder > 0) t.favouriteOrder else idx + 1
            favOrdersObj.put(t.uri, order)
        }
        val playsArr = JSONArray()
        allTracks.forEach { t ->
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
        root.put("favouriteOrders", favOrdersObj)
        root.put("playCounts", playsArr)

        val playlistsArr = JSONArray()
        playlists.forEach { p ->
            val tracks = dao.observePlaylistTracks(p.id).first()
            val urisArr = JSONArray().apply { tracks.forEach { put(it.uri) } }
            playlistsArr.put(
                JSONObject().apply {
                    put("name", p.name)
                    if (!p.coverArtUri.isNullOrBlank()) put("coverArtUri", p.coverArtUri)
                    put("createdAtMs", p.createdAtMs)
                    put("modifiedAtMs", p.modifiedAtMs)
                    if (p.pinnedAtMs > 0L) put("pinnedAtMs", p.pinnedAtMs)
                    put("trackUris", urisArr)
                }
            )
        }
        root.put("playlists", playlistsArr)

        if (extraAppSettings != null) {
            val eqPresetsArr = JSONArray()
            dao.observeEqPresets().first()
                .filterNot { it.isBuiltIn }
                .forEach { preset ->
                    eqPresetsArr.put(
                        JSONObject().apply {
                            put("name", preset.name)
                            put("bandsJson", preset.bandsJson)
                            put("preAmpDb", preset.preAmpDb.toDouble())
                            put("crossfeedEnabled", preset.crossfeedEnabled)
                            put("crossfeedLevel", preset.crossfeedLevel.toDouble())
                            put("isBuiltIn", false)
                        }
                    )
                }
            root.put("eqPresets", eqPresetsArr)
            root.put("appSettings", extraAppSettings)
        }
        return root.toString(2)
    }

    suspend fun importBackupJson(
        rawJson: String,
        onRestoreAppSettings: (suspend (JSONObject) -> Unit)? = null
    ): String {
        val root = JSONObject(rawJson)
        val allTracks = dao.getAllTracksOnce()
        val trackByUri = allTracks.associateBy { it.uri }

        val favSet = LinkedHashSet<String>()
        val favOrderMap = HashMap<String, Int>()
        val favOrdersObj = root.optJSONObject("favouriteOrders")
        root.optJSONArray("favourites")?.let { arr ->
            for (i in 0 until arr.length()) {
                val u = arr.optString(i)
                if (u.isNotBlank()) {
                    favSet.add(u)
                    val explicitOrder = favOrdersObj?.optInt(u, 0) ?: 0
                    favOrderMap[u] = if (explicitOrder > 0) explicitOrder else (i + 1)
                }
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
            val inBackupFav = track.uri in favSet
            val newFav = track.isFavourite || inBackupFav
            val restoredOrder = favOrderMap[track.uri] ?: 0
            val newFavOrder = when {
                !newFav -> 0
                track.favouriteOrder > 0 -> track.favouriteOrder
                restoredOrder > 0 -> restoredOrder
                else -> 0
            }
            val playEntry = playMap[track.uri]
            val newCount = maxOf(track.playCount, playEntry?.first ?: 0)
            val newPlayedAt = maxOf(track.lastPlayedAtMs, playEntry?.second ?: 0L)
            if (newFav != track.isFavourite ||
                newFavOrder != track.favouriteOrder ||
                newCount != track.playCount ||
                newPlayedAt != track.lastPlayedAtMs
            ) {
                if (newFav && !track.isFavourite) favRestored++
                if (newCount > track.playCount) playRestored++
                updatedTracks.add(
                    track.copy(
                        isFavourite = newFav,
                        favouriteOrder = newFavOrder,
                        playCount = newCount,
                        lastPlayedAtMs = newPlayedAt
                    )
                )
            }
        }
        if (updatedTracks.isNotEmpty()) {
            updatedTracks.chunked(500).forEach { chunk ->
                dao.updateTracks(chunk)
            }
        }

        val existingPlaylists = dao.observePlaylists().first().associateBy { it.name.lowercase() }
        var pinnedCount = existingPlaylists.values.count { it.isPinned }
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
                val uniqueTrackIds = trackIds.distinct()
                if (existing == null) {
                    val now = System.currentTimeMillis()
                    val createdAt = obj.optLong("createdAtMs", 0L).takeIf { it > 0L } ?: now
                    val modifiedAt = obj.optLong("modifiedAtMs", 0L).takeIf { it > 0L } ?: createdAt
                    val requestedPinnedAt = obj.optLong("pinnedAtMs", 0L).coerceAtLeast(0L)
                    val pinnedAt = if (requestedPinnedAt > 0L && pinnedCount < PlaylistEntity.MAX_PINNED_PLAYLISTS) {
                        pinnedCount++
                        requestedPinnedAt
                    } else {
                        0L
                    }
                    val newId = dao.insertPlaylist(
                        PlaylistEntity(
                            name = name,
                            createdAtMs = createdAt,
                            coverArtUri = coverUri,
                            modifiedAtMs = modifiedAt,
                            pinnedAtMs = pinnedAt
                        )
                    )
                    if (uniqueTrackIds.isNotEmpty()) {
                        dao.addTracksToPlaylist(newId, uniqueTrackIds)
                        dao.touchPlaylistModified(newId, modifiedAt)
                    }
                    playlistsRestored++
                } else if (uniqueTrackIds.isNotEmpty()) {
                    val existingIds = dao.observePlaylistTracks(existing.id).first().map { it.id }.toSet()
                    val missing = uniqueTrackIds.filter { it !in existingIds }
                    if (missing.isNotEmpty()) {
                        dao.addTracksToPlaylist(existing.id, missing)
                        playlistsRestored++
                    }
                }
            }
        }

        val existingPresets = dao.observeEqPresets().first()
        val builtInNames = existingPresets
            .filter { it.isBuiltIn }
            .map { it.name.trim().lowercase() }
            .toSet()
        val existingCustomByName = existingPresets
            .filterNot { it.isBuiltIn }
            .associateBy { it.name.trim().lowercase() }
            .toMutableMap()
        var eqPresetsRestored = 0
        root.optJSONArray("eqPresets")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optBoolean("isBuiltIn", false)) continue
                val name = obj.optString("name").trim()
                val bands = obj.optString("bandsJson").ifBlank { obj.optString("bandsSerialized") }.trim()
                if (name.isBlank() || bands.isBlank()) continue
                val key = name.lowercase()
                if (key in builtInNames) continue
                val preAmp = obj.optDouble("preAmpDb", 0.0).toFloat()
                val crossfeedEnabled = obj.optBoolean("crossfeedEnabled", false)
                val crossfeedLevel = obj.optDouble("crossfeedLevel", 0.35).toFloat().coerceIn(0f, 0.75f)
                val existing = existingCustomByName[key]
                val entity = if (existing != null) {
                    existing.copy(
                        name = name,
                        bandsJson = bands,
                        preAmpDb = preAmp,
                        crossfeedEnabled = crossfeedEnabled,
                        crossfeedLevel = crossfeedLevel,
                        isBuiltIn = false
                    )
                } else {
                    EqPresetEntity(
                        name = name,
                        bandsJson = bands,
                        preAmpDb = preAmp,
                        crossfeedEnabled = crossfeedEnabled,
                        crossfeedLevel = crossfeedLevel,
                        isBuiltIn = false
                    )
                }
                val savedId = dao.upsertEqPreset(entity)
                existingCustomByName[key] = entity.copy(id = savedId)
                eqPresetsRestored++
            }
        }

        val settingsObj = root.optJSONObject("appSettings")
        val settingsRestored = if (settingsObj != null && onRestoreAppSettings != null) {
            onRestoreAppSettings(settingsObj)
            true
        } else {
            false
        }

        val extras = buildList {
            if (eqPresetsRestored > 0) add("$eqPresetsRestored eq presets")
            if (settingsRestored) add("settings")
        }
        val extraSuffix = if (extras.isNotEmpty()) ", ${extras.joinToString(", ")}" else ""
        return "Restored $favRestored favourites, $playRestored play counts, $playlistsRestored playlists$extraSuffix"
    }
}
