package com.melody.app.data.scanner

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import com.kyant.taglib.TagLib
import com.melody.app.data.db.TrackEntity
import com.melody.app.data.parser.EmbeddedLyricsExtractor
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.charset.Charset
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

enum class AlbumArtPriority(val label: String) {
    EMBEDDED_FIRST("embedded tags first"),
    FOLDER_FIRST("folder image first (cover.jpg)")
}

/**
 * Scans Android MediaStore and user-selected SAF folders for audio tracks,
 * probing sample rate, format, and sidecar .lrc / folder art files.
 */
@Singleton
class MediaScanner @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val audioExtensions = setOf("flac", "wav", "mp3", "m4a", "aac", "ogg", "opus", "wv", "aiff", "dsf", "dff")
    private val folderArtNames = setOf(
        "cover.jpg", "cover.jpeg", "cover.png", "cover.webp",
        "folder.jpg", "folder.jpeg", "folder.png", "folder.webp",
        "front.jpg", "front.jpeg", "front.png", "front.webp",
        "album.jpg", "album.jpeg", "album.png", "album.webp",
        "artwork.jpg", "artwork.jpeg", "artwork.png", "artwork.webp"
    )

    private data class ScannedItem(
        val track: TrackEntity,
        val fileName: String?,
        val reused: Boolean
    )

    fun hasStoragePermission(): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun mediaFileExists(dataPath: String, contentUri: Uri): Boolean {
        if (dataPath.isNotBlank()) {
            val file = File(dataPath)
            if (file.exists() && file.isFile) return true
        }
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(contentUri, "r")?.use { true } ?: false
        }.getOrDefault(false)
    }

    suspend fun scanAll(
        safTreeUris: List<String>,
        excludedFolders: List<String> = emptyList(),
        albumArtPriority: AlbumArtPriority = AlbumArtPriority.EMBEDDED_FIRST,
        onBatch: (suspend (List<TrackEntity>) -> Unit)? = null,
        onProgress: ((scanned: Int, total: Int) -> Unit)? = null,
        onAccessibleSafTrees: ((Set<String>) -> Unit)? = null,
        existingTracksByUri: Map<String, TrackEntity> = emptyMap(),
        forceFullScan: Boolean = false
    ): List<TrackEntity> = withContext(Dispatchers.IO) {
        val normalizedExcludes = excludedFolders.map { it.trimEnd('/').lowercase() }.filter { it.isNotBlank() }
        val isExcluded: (String) -> Boolean = { folderPath ->
            isFolderExcluded(folderPath, normalizedExcludes)
        }

        val result = LinkedHashMap<String, TrackEntity>()
        val seenDedupKeys = HashSet<String>()
        val pendingBatch = ArrayList<TrackEntity>(SCAN_BATCH_SIZE)
        val folderArtCache = ConcurrentHashMap<String, String>()

        suspend fun acceptTrack(item: ScannedItem) {
            val track = item.track
            if (isExcluded(track.folderPath)) return
            if (result.containsKey(track.uri)) return
            val dedupKey = buildDedupKey(item.fileName, track)
            if (!seenDedupKeys.add(dedupKey)) return
            result[track.uri] = track
            if (!item.reused && onBatch != null) {
                pendingBatch.add(track)
                if (pendingBatch.size >= SCAN_BATCH_SIZE) {
                    onBatch(pendingBatch.toList())
                    pendingBatch.clear()
                }
            }
        }

        val mediaRows = if (hasStoragePermission()) {
            snapshotMediaStoreRows()
        } else if (safTreeUris.isEmpty()) {
            throw SecurityException("Audio storage permission not granted")
        } else {
            emptyList()
        }
        val genreById = if (mediaRows.isNotEmpty()) queryGenreMap() else emptyMap()
        val safCandidates = ArrayList<SafCandidate>()
        val accessibleSafTrees = HashSet<String>()
        safTreeUris.forEach { treeUri ->
            runCatching { Uri.parse(treeUri) }.getOrNull()?.let { parsed ->
                if (collectSafCandidates(parsed, safCandidates)) {
                    accessibleSafTrees.add(treeUri)
                }
            }
        }
        onAccessibleSafTrees?.invoke(accessibleSafTrees)

        val totalCount = mediaRows.size + safCandidates.size
        var scannedCount = 0
        if (totalCount > 0) {
            onProgress?.invoke(0, totalCount)
        }
        fun reportProgress() {
            scannedCount++
            if (scannedCount == 1 || scannedCount % 10 == 0 || scannedCount == totalCount) {
                onProgress?.invoke(scannedCount, totalCount)
            }
        }

        processConcurrentlyInOrder(
            items = mediaRows,
            concurrency = SCAN_CONCURRENCY,
            probe = { row ->
                processMediaRow(
                    row = row,
                    genreById = genreById,
                    albumArtPriority = albumArtPriority,
                    folderArtCache = folderArtCache,
                    existingTracksByUri = existingTracksByUri,
                    forceFullScan = forceFullScan,
                    isExcluded = isExcluded
                )
            },
            onProcessed = { scanned ->
                if (scanned != null) {
                    acceptTrack(scanned)
                }
                reportProgress()
            }
        )

        processConcurrentlyInOrder(
            items = safCandidates,
            concurrency = SCAN_CONCURRENCY,
            probe = { candidate ->
                processSafCandidate(
                    candidate = candidate,
                    albumArtPriority = albumArtPriority,
                    existingTracksByUri = existingTracksByUri,
                    forceFullScan = forceFullScan,
                    isExcluded = isExcluded
                )
            },
            onProcessed = { scanned ->
                if (scanned != null) {
                    acceptTrack(scanned)
                }
                reportProgress()
            }
        )

        if (onBatch != null && pendingBatch.isNotEmpty()) {
            onBatch(pendingBatch.toList())
            pendingBatch.clear()
        }
        result.values.toList()
    }

    private suspend fun <T> processConcurrentlyInOrder(
        items: List<T>,
        concurrency: Int,
        probe: (T) -> ScannedItem?,
        onProcessed: suspend (ScannedItem?) -> Unit
    ) {
        if (items.isEmpty()) return
        val windowSize = (concurrency * 8).coerceAtLeast(concurrency)
        val semaphore = Semaphore(concurrency)
        for (start in items.indices step windowSize) {
            val end = minOf(start + windowSize, items.size)
            val chunkResults = coroutineScope {
                (start until end).map { index ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            probe(items[index])
                        }
                    }
                }.awaitAll()
            }
            for (item in chunkResults) {
                onProcessed(item)
            }
        }
    }

    private fun buildDedupKey(fileName: String?, track: TrackEntity): String {
        val cleanName = fileName?.trim()?.lowercase().orEmpty()
        val titleKey = track.title.trim().lowercase()
        val artistKey = track.artist.trim().lowercase()
        val albumKey = track.album.trim().lowercase()
        return if (cleanName.isNotBlank() && track.durationMs > 0L) {
            "$cleanName|${track.durationMs / 1000L}|$titleKey|$artistKey|$albumKey"
        } else {
            "$titleKey|$artistKey|$albumKey"
        }
    }

    private data class TagLibMetadata(
        val title: String? = null,
        val artist: String? = null,
        val albumArtist: String? = null,
        val album: String? = null,
        val genre: String? = null,
        val year: Int = 0,
        val trackNumber: Int = 0,
        val discNumber: Int = 0,
        val replayGainTrackDb: Float = 0f,
        val replayGainAlbumDb: Float = 0f
    )

    private fun readTagLibMetadata(uri: Uri): TagLibMetadata? {
        return runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val metadata = TagLib.getMetadata(
                    fd = pfd.dup().detachFd(),
                    readPictures = false
                ) ?: return@use null

                val propMap = metadata.propertyMap
                if (propMap.isEmpty()) return@use null

                val lowerMap = HashMap<String, Array<String>>(propMap.size)
                for ((k, v) in propMap) {
                    lowerMap[k.uppercase()] = v
                }

                fun firstValue(vararg keys: String): String? {
                    for (key in keys) {
                        val value = lowerMap[key]?.firstOrNull { it.isNotBlank() }?.trim()
                        if (!value.isNullOrBlank()) return value
                    }
                    return null
                }

                val yearRaw = firstValue("DATE", "YEAR")
                val year = yearRaw?.take(4)?.toIntOrNull() ?: 0
                val trackNumber = firstValue("TRACKNUMBER")
                    ?.substringBefore('/')
                    ?.trim()
                    ?.toIntOrNull() ?: 0
                val discNumber = firstValue("DISCNUMBER")
                    ?.substringBefore('/')
                    ?.trim()
                    ?.toIntOrNull() ?: 0
                val rgTrackDb = parseReplayGainDb(
                    firstValue("REPLAYGAIN_TRACK_GAIN", "R128_TRACK_GAIN")
                )
                val rgAlbumDb = parseReplayGainDb(
                    firstValue("REPLAYGAIN_ALBUM_GAIN", "R128_ALBUM_GAIN")
                )

                TagLibMetadata(
                    title = firstValue("TITLE"),
                    artist = firstValue("ARTIST"),
                    albumArtist = firstValue("ALBUMARTIST", "ALBUM ARTIST", "TPE2"),
                    album = firstValue("ALBUM"),
                    genre = firstValue("GENRE"),
                    year = year,
                    trackNumber = trackNumber,
                    discNumber = discNumber,
                    replayGainTrackDb = rgTrackDb,
                    replayGainAlbumDb = rgAlbumDb
                )
            }
        }.getOrNull()
    }

    private fun queryGenreMap(): Map<Long, String> {
        val map = HashMap<Long, String>()
        val genresUri = MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI
        val genreProj = arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME)
        runCatching {
            context.contentResolver.query(genresUri, genreProj, null, null, null)?.use { gCursor ->
                val idCol = gCursor.getColumnIndex(MediaStore.Audio.Genres._ID)
                val nameCol = gCursor.getColumnIndex(MediaStore.Audio.Genres.NAME)
                if (idCol < 0 || nameCol < 0) return@use
                while (gCursor.moveToNext()) {
                    runCatching {
                        val genreId = gCursor.getLong(idCol)
                        val genreName = gCursor.getString(nameCol)?.trim().orEmpty()
                        if (genreName.isBlank()) return@runCatching
                        val membersUri = MediaStore.Audio.Genres.Members.getContentUri("external", genreId)
                        context.contentResolver.query(
                            membersUri,
                            arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID),
                            null,
                            null,
                            null
                        )?.use { mCursor ->
                            val audioIdCol = mCursor.getColumnIndex(MediaStore.Audio.Genres.Members.AUDIO_ID)
                            if (audioIdCol < 0) return@use
                            while (mCursor.moveToNext()) {
                                map.putIfAbsent(mCursor.getLong(audioIdCol), genreName)
                            }
                        }
                    }
                }
            }
        }
        return map
    }

    private fun findFolderArtUri(folderPath: String): String? {
        if (folderPath.isBlank()) return null
        val dir = File(folderPath)
        if (!dir.isDirectory) return null
        val files = dir.listFiles() ?: return null
        val match = files.firstOrNull { file ->
            file.isFile && file.name.lowercase() in folderArtNames
        }
        return match?.let { Uri.fromFile(it).toString() }
    }

    private fun findFolderArtUriCached(
        folderPath: String,
        cache: ConcurrentHashMap<String, String>
    ): String? {
        if (folderPath.isBlank()) return null
        val cached = cache[folderPath]
        if (cached != null) {
            return cached.ifEmpty { null }
        }
        val resolved = findFolderArtUri(folderPath)
        cache.putIfAbsent(folderPath, resolved ?: "")
        return resolved
    }

    private data class RawMediaRow(
        val id: Long,
        val title: String?,
        val artist: String?,
        val albumArtist: String?,
        val album: String?,
        val genre: String?,
        val albumId: Long,
        val rawTrack: Int,
        val year: Int,
        val durationMs: Long,
        val path: String,
        val displayName: String,
        val fileName: String,
        val extLower: String,
        val dateAddedSec: Long,
        val dateModifiedSec: Long,
        val fileSizeBytes: Long,
        val isMusic: Boolean
    )

    private data class SafCandidate(
        val file: DocumentFile,
        val name: String,
        val extLower: String,
        val folderPath: String,
        val albumFallback: String,
        val folderArtUri: String?,
        val dateModifiedSec: Long = 0L,
        val fileSizeBytes: Long = 0L
    )

    private fun snapshotMediaStoreRows(): List<RawMediaRow> {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projectionList = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.IS_MUSIC,
            MediaStore.Audio.Media.DISPLAY_NAME
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            projectionList.add(MediaStore.Audio.Media.GENRE)
            projectionList.add(MediaStore.Audio.Media.ALBUM_ARTIST)
        }
        val projection = projectionList.toTypedArray()
        val selection = "${MediaStore.Audio.Media.IS_ALARM} == 0 AND ${MediaStore.Audio.Media.IS_NOTIFICATION} == 0 AND ${MediaStore.Audio.Media.IS_RINGTONE} == 0"

        val cursor = context.contentResolver.query(collection, projection, selection, null, null)
            ?: throw IllegalStateException("MediaStore audio query returned null")

        val rows = ArrayList<RawMediaRow>()
        cursor.use { c ->
            val idCol = c.getColumnIndex(MediaStore.Audio.Media._ID)
            if (idCol < 0) return emptyList()
            val titleCol = c.getColumnIndex(MediaStore.Audio.Media.TITLE)
            val artistCol = c.getColumnIndex(MediaStore.Audio.Media.ARTIST)
            val albumCol = c.getColumnIndex(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = c.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
            val trackCol = c.getColumnIndex(MediaStore.Audio.Media.TRACK)
            val yearCol = c.getColumnIndex(MediaStore.Audio.Media.YEAR)
            val durCol = c.getColumnIndex(MediaStore.Audio.Media.DURATION)
            val dataCol = c.getColumnIndex(MediaStore.Audio.Media.DATA)
            val addedCol = c.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
            val modifiedCol = c.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
            val sizeCol = c.getColumnIndex(MediaStore.Audio.Media.SIZE)
            val isMusicCol = c.getColumnIndex(MediaStore.Audio.Media.IS_MUSIC)
            val displayNameCol = c.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
            val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                c.getColumnIndex(MediaStore.Audio.Media.GENRE)
            } else -1
            val albumArtistCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                c.getColumnIndex(MediaStore.Audio.Media.ALBUM_ARTIST)
            } else -1

            while (c.moveToNext()) {
                runCatching {
                    val id = c.getLong(idCol)
                    val path = if (dataCol >= 0) c.getString(dataCol) ?: "" else ""
                    val displayName = if (displayNameCol >= 0) c.getString(displayNameCol) ?: "" else ""
                    val fileName = path.substringAfterLast('/').ifBlank { displayName }
                    val extLower = fileName.substringAfterLast('.', "").lowercase()
                    if (extLower !in audioExtensions) return@runCatching

                    val isMusic = if (isMusicCol >= 0) c.getInt(isMusicCol) != 0 else true
                    val isDsd = extLower == "dsf" || extLower == "dff"
                    val cursorDurMs = if (durCol >= 0) c.getLong(durCol) else 0L
                    if (!isMusic && !isDsd && cursorDurMs in 1L..999L) return@runCatching

                    rows.add(
                        RawMediaRow(
                            id = id,
                            title = if (titleCol >= 0) c.getString(titleCol)?.takeIf { it.isNotBlank() } else null,
                            artist = if (artistCol >= 0) c.getString(artistCol)?.takeIf { it.isNotBlank() } else null,
                            albumArtist = if (albumArtistCol >= 0) {
                                c.getString(albumArtistCol)?.takeIf { it.isNotBlank() }
                            } else null,
                            album = if (albumCol >= 0) c.getString(albumCol)?.takeIf { it.isNotBlank() } else null,
                            genre = if (genreCol >= 0) c.getString(genreCol)?.trim()?.takeIf { it.isNotBlank() } else null,
                            albumId = if (albumIdCol >= 0) c.getLong(albumIdCol) else 0L,
                            rawTrack = if (trackCol >= 0) c.getInt(trackCol) else 0,
                            year = if (yearCol >= 0) c.getInt(yearCol) else 0,
                            durationMs = cursorDurMs,
                            path = path,
                            displayName = displayName,
                            fileName = fileName,
                            extLower = extLower,
                            dateAddedSec = if (addedCol >= 0) c.getLong(addedCol) else 0L,
                            dateModifiedSec = if (modifiedCol >= 0) c.getLong(modifiedCol).coerceAtLeast(0L) else 0L,
                            fileSizeBytes = if (sizeCol >= 0) c.getLong(sizeCol).coerceAtLeast(0L) else 0L,
                            isMusic = isMusic
                        )
                    )
                }
            }
        }
        return rows
    }

    private fun processMediaRow(
        row: RawMediaRow,
        genreById: Map<Long, String>,
        albumArtPriority: AlbumArtPriority,
        folderArtCache: ConcurrentHashMap<String, String>,
        existingTracksByUri: Map<String, TrackEntity>,
        forceFullScan: Boolean,
        isExcluded: (String) -> Boolean
    ): ScannedItem? = runCatching {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val folderPath = File(row.path).parent ?: "/"
        if (isExcluded(folderPath)) return@runCatching null
        val isDsd = row.extLower == "dsf" || row.extLower == "dff"
        val resolvedGenre = row.genre.orEmpty().ifBlank { genreById[row.id].orEmpty() }.ifBlank { "Unknown Genre" }
        val uri = ContentUris.withAppendedId(collection, row.id)
        if (!mediaFileExists(row.path, uri)) return@runCatching null
        val ext = row.extLower.uppercase().ifBlank { "AUDIO" }
        val disc = if (row.rawTrack >= 1000) row.rawTrack / 1000 else 1
        val trackNum = if (row.rawTrack >= 1000) row.rawTrack % 1000 else row.rawTrack
        val mediaStoreArtUri = ContentUris.withAppendedId(
            Uri.parse("content://media/external/audio/albumart"),
            row.albumId
        ).toString()
        val folderArtUri = if (row.path.isNotBlank()) findFolderArtUriCached(folderPath, folderArtCache) else null
        val artUri = TrackArtworkFetcher.buildUri(
            trackUri = uri,
            folderArtUri = folderArtUri,
            mediaStoreArtUri = mediaStoreArtUri,
            priority = albumArtPriority
        )

        val lrcCandidate = if (row.path.isNotBlank()) {
            val lrcFile = File(row.path.substringBeforeLast('.') + ".lrc")
            if (lrcFile.exists()) lrcFile.absolutePath else null
        } else null

        val uriString = uri.toString()
        val existing = existingTracksByUri[uriString]
        if (canReuseExistingTrack(
                existing = existing,
                forceFullScan = forceFullScan,
                rowDateModifiedSec = row.dateModifiedSec,
                rowFileSizeBytes = row.fileSizeBytes,
                expectedFolderPath = folderPath,
                isFolderExcluded = false,
                expectedAlbumArtUri = artUri,
                expectedSidecarLrcPath = lrcCandidate
            )
        ) {
            return@runCatching ScannedItem(
                track = existing!!,
                fileName = row.fileName,
                reused = true
            )
        }

        val tagMeta = readTagLibMetadata(uri)
        val dsfMeta = when (ext) {
            "DSF" -> probeDsfMetadata(uri)
            "DFF" -> probeDffMetadata(uri)
            else -> null
        }
        val audioProps = if (dsfMeta != null) {
            ProbedAudio(
                sampleRateHz = dsfMeta.sampleRateHz,
                bitDepth = 1,
                bitrateKbps = dsfMeta.bitrateKbps,
                durationMs = dsfMeta.durationMs
            )
        } else {
            probeAudioFormat(uri)
        }

        val resolvedDurationMs = row.durationMs.takeIf { it > 0L } ?: audioProps.durationMs
        if (!row.isMusic && !isDsd && resolvedDurationMs < 1000L) return@runCatching null

        val resolvedArtist = tagMeta?.artist?.takeIf { it.isNotBlank() }
            ?: dsfMeta?.artist?.takeIf { it.isNotBlank() }
            ?: row.artist
            ?: "Unknown Artist"

        ScannedItem(
            track = TrackEntity(
                uri = uriString,
                title = tagMeta?.title?.takeIf { it.isNotBlank() }
                    ?: dsfMeta?.title?.takeIf { it.isNotBlank() }
                    ?: row.title
                    ?: row.fileName.substringBeforeLast('.').ifBlank { "Unknown Title" },
                artist = resolvedArtist,
                albumArtist = tagMeta?.albumArtist?.takeIf { it.isNotBlank() }
                    ?: dsfMeta?.albumArtist?.takeIf { it.isNotBlank() }
                    ?: row.albumArtist
                    ?: resolvedArtist,
                album = tagMeta?.album?.takeIf { it.isNotBlank() }
                    ?: dsfMeta?.album?.takeIf { it.isNotBlank() }
                    ?: row.album
                    ?: "Unknown Album",
                genre = tagMeta?.genre?.takeIf { it.isNotBlank() }
                    ?: dsfMeta?.genre?.takeIf { it.isNotBlank() }
                    ?: resolvedGenre,
                year = tagMeta?.year?.takeIf { it > 0 }
                    ?: dsfMeta?.year?.takeIf { it > 0 }
                    ?: row.year,
                trackNumber = tagMeta?.trackNumber?.takeIf { it > 0 }
                    ?: dsfMeta?.trackNumber?.takeIf { it > 0 }
                    ?: trackNum,
                discNumber = tagMeta?.discNumber?.takeIf { it > 0 }
                    ?: dsfMeta?.discNumber?.takeIf { it > 0 }
                    ?: disc,
                durationMs = resolvedDurationMs,
                sampleRateHz = audioProps.sampleRateHz,
                bitDepth = audioProps.bitDepth,
                bitrateKbps = audioProps.bitrateKbps,
                format = dsfMeta?.formatLabel ?: ext,
                folderPath = folderPath,
                albumArtUri = artUri,
                lrcPath = lrcCandidate,
                replayGainTrackDb = tagMeta?.replayGainTrackDb ?: 0f,
                replayGainAlbumDb = tagMeta?.replayGainAlbumDb ?: 0f,
                dateAddedSec = row.dateAddedSec,
                dateModifiedSec = row.dateModifiedSec,
                fileSizeBytes = row.fileSizeBytes
            ),
            fileName = row.fileName,
            reused = false
        )
    }.getOrNull()

    private fun collectSafCandidates(
        treeUri: Uri,
        out: MutableList<SafCandidate>
    ): Boolean {
        val root = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull()
            ?.takeIf { runCatching { it.exists() }.getOrDefault(false) }
            ?: return false
        walkDocumentTreeCollect(root, root.name ?: "Folder", out)
        return true
    }

    private fun walkDocumentTreeCollect(
        rootDir: DocumentFile,
        rootFolderPath: String,
        out: MutableList<SafCandidate>
    ) {
        val queue = ArrayDeque<Triple<DocumentFile, String, Int>>()
        val visited = HashSet<String>()
        visited.add(rootDir.uri.toString())
        queue.addLast(Triple(rootDir, rootFolderPath, 0))

        while (queue.isNotEmpty()) {
            val (dir, folderPath, depth) = queue.removeFirst()
            val children = runCatching { dir.listFiles() }.getOrNull() ?: continue
            val folderArt = runCatching {
                children.firstOrNull {
                    val n = it.name?.lowercase() ?: ""
                    n in folderArtNames
                }?.uri?.toString()
            }.getOrNull()
            val albumFallback = dir.name ?: "Folder"

            for (file in children) {
                if (!runCatching { file.exists() }.getOrDefault(false)) continue
                val isDir = runCatching { file.isDirectory }.getOrDefault(false)
                if (isDir) {
                    if (depth < MAX_SAF_TREE_DEPTH && visited.add(file.uri.toString())) {
                        queue.addLast(Triple(file, "$folderPath/${file.name ?: "sub"}", depth + 1))
                    }
                } else {
                    runCatching {
                        val name = file.name ?: return@runCatching
                        val ext = name.substringAfterLast('.', "").lowercase()
                        if (ext !in audioExtensions) return@runCatching
                        val dateModifiedSec = (runCatching { file.lastModified() }.getOrDefault(0L) / 1000L)
                            .coerceAtLeast(0L)
                        val fileSizeBytes = runCatching { file.length() }.getOrDefault(0L)
                            .coerceAtLeast(0L)
                        out.add(
                            SafCandidate(
                                file = file,
                                name = name,
                                extLower = ext,
                                folderPath = folderPath,
                                albumFallback = albumFallback,
                                folderArtUri = folderArt,
                                dateModifiedSec = dateModifiedSec,
                                fileSizeBytes = fileSizeBytes
                            )
                        )
                    }
                }
            }
        }
    }

    private fun processSafCandidate(
        candidate: SafCandidate,
        albumArtPriority: AlbumArtPriority,
        existingTracksByUri: Map<String, TrackEntity>,
        forceFullScan: Boolean,
        isExcluded: (String) -> Boolean
    ): ScannedItem? = runCatching {
        if (isExcluded(candidate.folderPath)) return@runCatching null
        val file = candidate.file
        if (!runCatching { file.exists() }.getOrDefault(false)) return@runCatching null
        val name = candidate.name
        val ext = candidate.extLower
        val artUri = TrackArtworkFetcher.buildUri(
            trackUri = file.uri,
            folderArtUri = candidate.folderArtUri,
            mediaStoreArtUri = null,
            priority = albumArtPriority
        )
        val uriString = file.uri.toString()
        val existing = existingTracksByUri[uriString]
        if (canReuseExistingTrack(
                existing = existing,
                forceFullScan = forceFullScan,
                rowDateModifiedSec = candidate.dateModifiedSec,
                rowFileSizeBytes = candidate.fileSizeBytes,
                expectedFolderPath = candidate.folderPath,
                isFolderExcluded = false,
                expectedAlbumArtUri = artUri,
                expectedSidecarLrcPath = null
            )
        ) {
            return@runCatching ScannedItem(
                track = existing!!,
                fileName = name,
                reused = true
            )
        }
        val tagMeta = readTagLibMetadata(file.uri)
        val dsfMeta = when (ext) {
            "dsf" -> probeDsfMetadata(file.uri)
            "dff" -> probeDffMetadata(file.uri)
            else -> null
        }
        val props = if (dsfMeta != null) {
            ProbedAudio(
                sampleRateHz = dsfMeta.sampleRateHz,
                bitDepth = 1,
                bitrateKbps = dsfMeta.bitrateKbps,
                durationMs = dsfMeta.durationMs
            )
        } else {
            probeAudioFormat(file.uri)
        }
        val resolvedArtist = tagMeta?.artist?.takeIf { it.isNotBlank() }
            ?: dsfMeta?.artist?.takeIf { it.isNotBlank() }
            ?: "Unknown Artist"
        ScannedItem(
            track = TrackEntity(
                uri = uriString,
                title = tagMeta?.title?.takeIf { it.isNotBlank() }
                    ?: dsfMeta?.title?.takeIf { it.isNotBlank() }
                    ?: name.substringBeforeLast('.'),
                artist = resolvedArtist,
                albumArtist = tagMeta?.albumArtist?.takeIf { it.isNotBlank() }
                    ?: dsfMeta?.albumArtist?.takeIf { it.isNotBlank() }
                    ?: resolvedArtist,
                album = tagMeta?.album?.takeIf { it.isNotBlank() }
                    ?: dsfMeta?.album?.takeIf { it.isNotBlank() }
                    ?: candidate.albumFallback,
                genre = tagMeta?.genre?.takeIf { it.isNotBlank() }
                    ?: dsfMeta?.genre?.takeIf { it.isNotBlank() }
                    ?: extractGenreRetriever(file.uri).ifBlank { "Unknown Genre" },
                year = tagMeta?.year?.takeIf { it > 0 }
                    ?: dsfMeta?.year?.takeIf { it > 0 }
                    ?: 0,
                trackNumber = tagMeta?.trackNumber?.takeIf { it > 0 }
                    ?: dsfMeta?.trackNumber?.takeIf { it > 0 }
                    ?: 0,
                discNumber = tagMeta?.discNumber?.takeIf { it > 0 }
                    ?: dsfMeta?.discNumber?.takeIf { it > 0 }
                    ?: 1,
                durationMs = props.durationMs,
                sampleRateHz = props.sampleRateHz,
                bitDepth = props.bitDepth,
                bitrateKbps = props.bitrateKbps,
                format = dsfMeta?.formatLabel ?: ext.uppercase(),
                folderPath = candidate.folderPath,
                albumArtUri = artUri,
                replayGainTrackDb = tagMeta?.replayGainTrackDb ?: 0f,
                replayGainAlbumDb = tagMeta?.replayGainAlbumDb ?: 0f,
                dateModifiedSec = candidate.dateModifiedSec,
                fileSizeBytes = candidate.fileSizeBytes
            ),
            fileName = name,
            reused = false
        )
    }.getOrNull()

    private fun extractGenreRetriever(uri: Uri): String {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(context, uri)
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)?.trim().orEmpty()
        } catch (_: Exception) {
            ""
        } finally {
            runCatching { mmr.release() }
        }
    }

    private data class ProbedAudio(
        val sampleRateHz: Int = 44100,
        val bitDepth: Int = 16,
        val bitrateKbps: Int = 0,
        val durationMs: Long = 0L
    )

    private fun probeAudioFormat(uri: Uri): ProbedAudio {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            if (extractor.trackCount > 0) {
                var selectedFmt: MediaFormat? = null
                for (trackIdx in 0 until extractor.trackCount) {
                    val candidate = extractor.getTrackFormat(trackIdx)
                    val mime = if (candidate.containsKey(MediaFormat.KEY_MIME)) {
                        candidate.getString(MediaFormat.KEY_MIME)
                    } else null
                    if (mime != null && mime.startsWith("audio/", ignoreCase = true)) {
                        selectedFmt = candidate
                        break
                    }
                }
                val fmt = selectedFmt ?: extractor.getTrackFormat(0)
                val sr = if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
                val br = if (fmt.containsKey(MediaFormat.KEY_BIT_RATE)) fmt.getInteger(MediaFormat.KEY_BIT_RATE) / 1000 else 0
                val dur = if (fmt.containsKey(MediaFormat.KEY_DURATION)) fmt.getLong(MediaFormat.KEY_DURATION) / 1000L else 0L
                val pcmEnc = if (fmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) fmt.getInteger(MediaFormat.KEY_PCM_ENCODING) else 2
                val bits = when (pcmEnc) {
                    21 -> 24
                    22, 4 -> 32
                    else -> 16
                }
                ProbedAudio(sampleRateHz = sr, bitDepth = bits, bitrateKbps = br, durationMs = dur)
            } else ProbedAudio()
        } catch (_: Exception) {
            ProbedAudio()
        } finally {
            extractor.release()
        }
    }

    private data class DsfProbedMetadata(
        val sampleRateHz: Int,
        val bitrateKbps: Int,
        val durationMs: Long,
        val formatLabel: String,
        val metadataOffset: Long = 0L,
        val title: String? = null,
        val artist: String? = null,
        val albumArtist: String? = null,
        val album: String? = null,
        val genre: String? = null,
        val trackNumber: Int = 0,
        val discNumber: Int = 1,
        val year: Int = 0
    )

    private fun probeDffMetadata(uri: Uri): DsfProbedMetadata? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val frm8 = ByteArray(16)
                if (!readExact(stream, frm8, 16)) return null
                if (frm8[0] != 'F'.code.toByte() || frm8[1] != 'R'.code.toByte() ||
                    frm8[2] != 'M'.code.toByte() || frm8[3] != '8'.code.toByte() ||
                    frm8[12] != 'D'.code.toByte() || frm8[13] != 'S'.code.toByte() ||
                    frm8[14] != 'D'.code.toByte() || frm8[15] != ' '.code.toByte()
                ) return null

                var sampleRate = 0
                var channels = 0
                var dataBytes = 0L
                val chunkHeader = ByteArray(12)
                while (readExact(stream, chunkHeader, 12)) {
                    val tag = String(chunkHeader, 0, 4, Charsets.US_ASCII)
                    val size = beLong(chunkHeader, 4)
                    if (size < 0L) break
                    when (tag) {
                        "PROP" -> {
                            val propLen = minOf(size, MAX_DFF_PROP_BYTES).toInt()
                            val prop = ByteArray(propLen)
                            if (propLen > 0 && !readExact(stream, prop, propLen)) break
                            if (propLen >= 4 && prop[0] == 'S'.code.toByte() && prop[1] == 'N'.code.toByte() &&
                                prop[2] == 'D'.code.toByte() && prop[3] == ' '.code.toByte()
                            ) {
                                var p = 4
                                while (p + 12 <= prop.size) {
                                    val subTag = String(prop, p, 4, Charsets.US_ASCII)
                                    val subSizeLong = beLong(prop, p + 4)
                                    val body = p + 12
                                    val available = (prop.size - body).toLong()
                                    if (subSizeLong < 0L || subSizeLong > available) break
                                    val subSize = subSizeLong.toInt()
                                    if (subTag == "FS  " && subSize >= 4) {
                                        sampleRate = beInt(prop, body)
                                    } else if (subTag == "CHNL" && subSize >= 2) {
                                        channels = ((prop[body].toInt() and 0xFF) shl 8) or (prop[body + 1].toInt() and 0xFF)
                                    }
                                    val paddedSub = if ((subSizeLong and 1L) != 0L) subSizeLong + 1L else subSizeLong
                                    val nextP = body.toLong() + paddedSub
                                    if (nextP > prop.size.toLong()) break
                                    p = nextP.toInt()
                                }
                            }
                            val unreadProp = (size - propLen.toLong()).coerceAtLeast(0L)
                            val pad = if ((size and 1L) != 0L) 1L else 0L
                            if (unreadProp + pad > 0L && !skipExact(stream, unreadProp + pad)) break
                        }
                        "DSD " -> {
                            dataBytes = size
                            break
                        }
                        else -> {
                            val pad = if ((size and 1L) != 0L && size < Long.MAX_VALUE) 1L else 0L
                            val skipCount = size + pad
                            if (skipCount > 0L && !skipExact(stream, skipCount)) break
                        }
                    }
                }
                if (sampleRate <= 0 || channels <= 0) return null
                val bytesPerCh = dataBytes / channels.toLong()
                val samplesPerCh = if (bytesPerCh > Long.MAX_VALUE / 8L) Long.MAX_VALUE else bytesPerCh * 8L
                val srLong = sampleRate.toLong()
                val durationMs = (samplesPerCh / srLong) * 1000L + ((samplesPerCh % srLong) * 1000L) / srLong
                val bitrateKbps = ((sampleRate.toLong() * channels.toLong()) / 1000L).toInt()
                val formatLabel = when (sampleRate) {
                    2_822_400 -> "DSD64"
                    5_644_800 -> "DSD128"
                    11_289_600 -> "DSD256"
                    22_579_200 -> "DSD512"
                    else -> "DFF"
                }
                DsfProbedMetadata(
                    sampleRateHz = sampleRate,
                    bitrateKbps = bitrateKbps,
                    durationMs = durationMs,
                    formatLabel = formatLabel
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun beInt(buf: ByteArray, offset: Int): Int =
        ((buf[offset].toInt() and 0xFF) shl 24) or
            ((buf[offset + 1].toInt() and 0xFF) shl 16) or
            ((buf[offset + 2].toInt() and 0xFF) shl 8) or
            (buf[offset + 3].toInt() and 0xFF)

    private fun beLong(buf: ByteArray, offset: Int): Long {
        var value = 0L
        for (i in 0 until 8) {
            value = (value shl 8) or (buf[offset + i].toLong() and 0xFFL)
        }
        return value
    }

    private fun probeDsfMetadata(uri: Uri): DsfProbedMetadata? {
        return try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { fis ->
                    val header = ByteArray(92)
                    if (!readExact(fis, header, 92)) return null
                    val parsed = parseDsfHeader(header) ?: return null
                    if (parsed.metadataOffset > 92L) {
                        runCatching {
                            fis.channel.position(parsed.metadataOffset)
                            parseTrailingId3v2(fis, parsed)
                        }.getOrNull() ?: parsed
                    } else {
                        parsed
                    }
                }
            } ?: context.contentResolver.openInputStream(uri)?.use { stream ->
                val header = ByteArray(92)
                if (!readExact(stream, header, 92)) return null
                parseDsfHeader(header)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseDsfHeader(header: ByteArray): DsfProbedMetadata? {
        if (header[0] != 'D'.code.toByte() || header[1] != 'S'.code.toByte() ||
            header[2] != 'D'.code.toByte() || header[3] != ' '.code.toByte()
        ) return null
        if (header[28] != 'f'.code.toByte() || header[29] != 'm'.code.toByte() ||
            header[30] != 't'.code.toByte() || header[31] != ' '.code.toByte()
        ) return null

        val channels = leInt(header, 52).coerceAtLeast(1)
        val sampleRate = leInt(header, 56)
        if (sampleRate <= 0) return null
        val metadataOffset = leLong(header, 20).coerceAtLeast(0L)
        val sampleCountPerCh = leLong(header, 64).coerceAtLeast(0L)
        val srLong = sampleRate.toLong()
        val durationMs = (sampleCountPerCh / srLong) * 1000L + ((sampleCountPerCh % srLong) * 1000L) / srLong
        val bitrateKbps = ((sampleRate.toLong() * channels.toLong()) / 1000L).toInt()
        val formatLabel = when (sampleRate) {
            2_822_400 -> "DSD64"
            5_644_800 -> "DSD128"
            11_289_600 -> "DSD256"
            22_579_200 -> "DSD512"
            else -> "DSF"
        }
        return DsfProbedMetadata(
            sampleRateHz = sampleRate,
            bitrateKbps = bitrateKbps,
            durationMs = durationMs,
            formatLabel = formatLabel,
            metadataOffset = metadataOffset
        )
    }

    private fun parseTrailingId3v2(stream: InputStream, base: DsfProbedMetadata): DsfProbedMetadata {
        val tagHeader = ByteArray(10)
        if (!readExact(stream, tagHeader, 10)) return base
        if (tagHeader[0] != 'I'.code.toByte() || tagHeader[1] != 'D'.code.toByte() || tagHeader[2] != '3'.code.toByte()) {
            return base
        }
        val majorVersion = tagHeader[3].toInt() and 0xFF
        if (majorVersion !in 3..4) return base

        val tagSize = ((tagHeader[6].toInt() and 0x7F) shl 21) or
            ((tagHeader[7].toInt() and 0x7F) shl 14) or
            ((tagHeader[8].toInt() and 0x7F) shl 7) or
            (tagHeader[9].toInt() and 0x7F)
        if (tagSize <= 0 || tagSize > 16 * 1024 * 1024) return base

        var title = base.title
        var artist = base.artist
        var albumArtist = base.albumArtist
        var album = base.album
        var genre = base.genre
        var trackNumber = base.trackNumber
        var discNumber = base.discNumber
        var year = base.year

        val frameHeader = ByteArray(10)
        var consumed = 0
        while (consumed + 10 <= tagSize) {
            if (!readExact(stream, frameHeader, 10)) break
            if (frameHeader[0] == 0.toByte()) break
            val frameId = String(frameHeader, 0, 4, Charsets.ISO_8859_1)
            val frameSize = if (majorVersion == 4) {
                ((frameHeader[4].toInt() and 0x7F) shl 21) or
                    ((frameHeader[5].toInt() and 0x7F) shl 14) or
                    ((frameHeader[6].toInt() and 0x7F) shl 7) or
                    (frameHeader[7].toInt() and 0x7F)
            } else {
                ((frameHeader[4].toInt() and 0xFF) shl 24) or
                    ((frameHeader[5].toInt() and 0xFF) shl 16) or
                    ((frameHeader[6].toInt() and 0xFF) shl 8) or
                    (frameHeader[7].toInt() and 0xFF)
            }
            consumed += 10
            if (frameSize <= 0 || consumed + frameSize > tagSize) break

            if (frameId.startsWith("T") && frameId != "TXXX" && frameSize <= 64 * 1024) {
                val frameBody = ByteArray(frameSize)
                if (!readExact(stream, frameBody, frameSize)) break
                val text = decodeId3Text(frameBody, 0, frameSize)
                when (frameId) {
                    "TIT2" -> title = text
                    "TPE1" -> artist = text
                    "TPE2" -> albumArtist = text
                    "TALB" -> album = text
                    "TCON" -> genre = text
                    "TRCK" -> trackNumber = text.substringBefore('/').toIntOrNull() ?: trackNumber
                    "TPOS" -> discNumber = text.substringBefore('/').toIntOrNull() ?: discNumber
                    "TYER", "TDRC" -> year = text.take(4).toIntOrNull() ?: year
                }
            } else {
                if (!skipExact(stream, frameSize.toLong())) break
            }
            consumed += frameSize
        }

        return base.copy(
            title = title,
            artist = artist,
            albumArtist = albumArtist,
            album = album,
            genre = genre,
            trackNumber = trackNumber,
            discNumber = discNumber,
            year = year
        )
    }

    private fun skipExact(stream: InputStream, count: Long): Boolean {
        var remaining = count
        val scratch = ByteArray(4096)
        while (remaining > 0L) {
            val skipped = stream.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val toRead = minOf(remaining, scratch.size.toLong()).toInt()
                val read = stream.read(scratch, 0, toRead)
                if (read <= 0) return false
                remaining -= read.toLong()
            }
        }
        return true
    }

    private fun decodeId3Text(data: ByteArray, offset: Int, length: Int): String {
        if (length <= 1) return ""
        val encoding = data[offset].toInt() and 0xFF
        val payloadOffset = offset + 1
        val payloadLength = length - 1
        if (encoding == 1) {
            val charset = EmbeddedLyricsExtractor.inferUtf16Charset(data, payloadOffset, payloadLength)
            val hasBom = EmbeddedLyricsExtractor.detectUtf16Bom(data, payloadOffset, payloadLength) != null
            val actualOffset = if (hasBom) payloadOffset + 2 else payloadOffset
            val actualLen = if (hasBom) payloadLength - 2 else payloadLength
            if (actualLen <= 0) return ""
            return String(data, actualOffset, actualLen, charset)
                .replace("\uFEFF", "")
                .trim('\u0000', ' ')
        }
        val charset: Charset = when (encoding) {
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> Charsets.ISO_8859_1
        }
        return String(data, payloadOffset, payloadLength, charset)
            .trim('\u0000', ' ')
    }

    private fun readExact(stream: InputStream, buffer: ByteArray, count: Int): Boolean {
        var total = 0
        while (total < count) {
            val read = stream.read(buffer, total, count - total)
            if (read <= 0) return false
            total += read
        }
        return true
    }

    private fun leInt(buf: ByteArray, offset: Int): Int =
        (buf[offset].toInt() and 0xFF) or
            ((buf[offset + 1].toInt() and 0xFF) shl 8) or
            ((buf[offset + 2].toInt() and 0xFF) shl 16) or
            ((buf[offset + 3].toInt() and 0xFF) shl 24)

    private fun leLong(buf: ByteArray, offset: Int): Long {
        var value = 0L
        for (i in 0 until 8) {
            value = value or ((buf[offset + i].toLong() and 0xFFL) shl (i * 8))
        }
        return value
    }

    companion object {
        private const val SCAN_BATCH_SIZE = 50
        private const val SCAN_CONCURRENCY = 4
        private const val MAX_SAF_TREE_DEPTH = 32
        private const val MAX_DFF_PROP_BYTES = 64L * 1024L

        internal fun canReuseExistingTrack(
            existing: TrackEntity?,
            forceFullScan: Boolean,
            rowDateModifiedSec: Long,
            rowFileSizeBytes: Long,
            expectedFolderPath: String,
            isFolderExcluded: Boolean,
            expectedAlbumArtUri: String?,
            expectedSidecarLrcPath: String?
        ): Boolean {
            if (forceFullScan) return false
            if (existing == null) return false
            if (isFolderExcluded) return false
            if (existing.dateModifiedSec <= 0L || existing.fileSizeBytes <= 0L) return false
            if (rowDateModifiedSec != existing.dateModifiedSec || rowFileSizeBytes != existing.fileSizeBytes) return false
            if (existing.sampleRateHz <= 0) return false
            if (existing.cueEndMs != 0L) return false
            if (existing.folderPath != expectedFolderPath) return false
            if (existing.albumArtUri != expectedAlbumArtUri) return false
            val isUserSavedLrc = existing.lrcPath?.contains("/lyrics/track_") == true
            if (!isUserSavedLrc && existing.lrcPath != expectedSidecarLrcPath) return false
            return true
        }

        private val STORAGE_ROOT_PREFIX_REGEX = Regex("""^/storage/(?:emulated/\d+|[^/]+)/""")
        private val REPLAY_GAIN_NUMBER_REGEX = Regex("""([+-]?\d+(?:\.\d+)?)""")

        internal fun isFolderExcluded(folderPath: String, normalizedExcludes: List<String>): Boolean {
            if (normalizedExcludes.isEmpty()) return false
            val norm = folderPath.trimEnd('/').lowercase()
            if (norm.isEmpty()) return false
            val isRelativeSafPath = !norm.startsWith("/")
            return normalizedExcludes.any { ex ->
                if (norm == ex || norm.startsWith("$ex/")) {
                    true
                } else if (isRelativeSafPath && ex.startsWith("/storage/")) {
                    val relEx = ex.replaceFirst(STORAGE_ROOT_PREFIX_REGEX, "").trim('/')
                    relEx.isNotEmpty() && (norm == relEx || norm.startsWith("$relEx/"))
                } else {
                    false
                }
            }
        }

        internal fun parseReplayGainDb(raw: String?): Float {
            if (raw.isNullOrBlank()) return 0f
            val match = REPLAY_GAIN_NUMBER_REGEX.find(raw.trim()) ?: return 0f
            val parsed = match.groupValues[1].toFloatOrNull() ?: return 0f
            return if (parsed.isFinite()) parsed.coerceIn(-24f, 24f) else 0f
        }
    }
}
