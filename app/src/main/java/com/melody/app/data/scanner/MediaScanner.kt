package com.melody.app.data.scanner

import android.content.ContentUris
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.melody.app.data.db.TrackEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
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
    private val folderArtNames = listOf("cover.jpg", "cover.png", "folder.jpg", "folder.png", "front.jpg", "front.png")

    suspend fun scanAll(
        safTreeUris: List<String>,
        excludedFolders: List<String> = emptyList(),
        albumArtPriority: AlbumArtPriority = AlbumArtPriority.EMBEDDED_FIRST
    ): List<TrackEntity> = withContext(Dispatchers.IO) {
        val normalizedExcludes = excludedFolders.map { it.trimEnd('/').lowercase() }.filter { it.isNotBlank() }
        fun isExcluded(folderPath: String): Boolean {
            val norm = folderPath.trimEnd('/').lowercase()
            return normalizedExcludes.any { ex -> norm == ex || norm.startsWith("$ex/") }
        }

        val result = LinkedHashMap<String, TrackEntity>()
        scanMediaStore(albumArtPriority).forEach { if (!isExcluded(it.folderPath)) result[it.uri] = it }
        safTreeUris.forEach { treeUri ->
            scanSafTree(Uri.parse(treeUri)).forEach { track ->
                if (!isExcluded(track.folderPath)) {
                    result.putIfAbsent(track.uri, track)
                }
            }
        }
        result.values.toList()
    }

    private fun queryGenreMap(): Map<Long, String> {
        val map = HashMap<Long, String>()
        val genresUri = MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI
        val genreProj = arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME)
        context.contentResolver.query(genresUri, genreProj, null, null, null)?.use { gCursor ->
            val idCol = gCursor.getColumnIndexOrThrow(MediaStore.Audio.Genres._ID)
            val nameCol = gCursor.getColumnIndexOrThrow(MediaStore.Audio.Genres.NAME)
            while (gCursor.moveToNext()) {
                val genreId = gCursor.getLong(idCol)
                val genreName = gCursor.getString(nameCol)?.trim().orEmpty()
                if (genreName.isBlank()) continue
                val membersUri = MediaStore.Audio.Genres.Members.getContentUri("external", genreId)
                context.contentResolver.query(
                    membersUri,
                    arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID),
                    null,
                    null,
                    null
                )?.use { mCursor ->
                    val audioIdCol = mCursor.getColumnIndexOrThrow(MediaStore.Audio.Genres.Members.AUDIO_ID)
                    while (mCursor.moveToNext()) {
                        map.putIfAbsent(mCursor.getLong(audioIdCol), genreName)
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

    private fun scanMediaStore(albumArtPriority: AlbumArtPriority): List<TrackEntity> {
        val tracks = mutableListOf<TrackEntity>()
        val genreById = queryGenreMap()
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
            MediaStore.Audio.Media.DATE_ADDED
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            projectionList.add(MediaStore.Audio.Media.GENRE)
        }
        val projection = projectionList.toTypedArray()
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"

        context.contentResolver.query(collection, projection, selection, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
            val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val addedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
            } else -1

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val directGenre = if (genreCol >= 0) cursor.getString(genreCol)?.trim().orEmpty() else ""
                val resolvedGenre = directGenre.ifBlank { genreById[id].orEmpty() }.ifBlank { "Unknown Genre" }
                val uri = ContentUris.withAppendedId(collection, id)
                val path = cursor.getString(dataCol) ?: ""
                val ext = path.substringAfterLast('.', "").uppercase().ifBlank { "AUDIO" }
                val rawTrack = cursor.getInt(trackCol)
                val disc = if (rawTrack >= 1000) rawTrack / 1000 else 1
                val trackNum = if (rawTrack >= 1000) rawTrack % 1000 else rawTrack
                val albumId = cursor.getLong(albumIdCol)
                val embeddedArtUri = ContentUris.withAppendedId(
                    Uri.parse("content://media/external/audio/albumart"),
                    albumId
                ).toString()
                val folderPath = File(path).parent ?: "/"
                val folderArtUri = if (path.isNotBlank()) findFolderArtUri(folderPath) else null
                val artUri = when (albumArtPriority) {
                    AlbumArtPriority.FOLDER_FIRST -> folderArtUri ?: embeddedArtUri
                    AlbumArtPriority.EMBEDDED_FIRST -> embeddedArtUri
                }

                val lrcCandidate = if (path.isNotBlank()) {
                    val lrcFile = File(path.substringBeforeLast('.') + ".lrc")
                    if (lrcFile.exists()) lrcFile.absolutePath else null
                } else null

                val audioProps = probeAudioFormat(uri)

                tracks.add(
                    TrackEntity(
                        uri = uri.toString(),
                        title = cursor.getString(titleCol) ?: "Unknown Title",
                        artist = cursor.getString(artistCol) ?: "Unknown Artist",
                        albumArtist = cursor.getString(artistCol) ?: "Unknown Artist",
                        album = cursor.getString(albumCol) ?: "Unknown Album",
                        genre = resolvedGenre,
                        year = cursor.getInt(yearCol),
                        trackNumber = trackNum,
                        discNumber = disc,
                        durationMs = cursor.getLong(durCol),
                        sampleRateHz = audioProps.sampleRateHz,
                        bitDepth = audioProps.bitDepth,
                        bitrateKbps = audioProps.bitrateKbps,
                        format = ext,
                        folderPath = File(path).parent ?: "/",
                        albumArtUri = artUri,
                        lrcPath = lrcCandidate,
                        dateAddedSec = cursor.getLong(addedCol)
                    )
                )
            }
        }
        return tracks
    }

    private fun scanSafTree(treeUri: Uri): List<TrackEntity> {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return emptyList()
        val tracks = mutableListOf<TrackEntity>()
        walkDocumentTree(root, root.name ?: "Folder", tracks)
        return tracks
    }

    private fun walkDocumentTree(dir: DocumentFile, folderPath: String, out: MutableList<TrackEntity>) {
        val children = dir.listFiles()
        val folderArt = children.firstOrNull {
            val n = it.name?.lowercase() ?: ""
            n == "cover.jpg" || n == "cover.png" || n == "folder.jpg" || n == "front.jpg"
        }?.uri?.toString()

        children.forEach { file ->
            if (file.isDirectory) {
                walkDocumentTree(file, "$folderPath/${file.name ?: "sub"}", out)
            } else {
                val name = file.name ?: return@forEach
                val ext = name.substringAfterLast('.', "").lowercase()
                if (ext in audioExtensions) {
                    val props = probeAudioFormat(file.uri)
                    out.add(
                        TrackEntity(
                            uri = file.uri.toString(),
                            title = name.substringBeforeLast('.'),
                            artist = "Unknown Artist",
                            albumArtist = "Unknown Artist",
                            album = dir.name ?: "Folder",
                            genre = extractGenreRetriever(file.uri).ifBlank { "Unknown Genre" },
                            year = 0,
                            trackNumber = 0,
                            discNumber = 1,
                            durationMs = props.durationMs,
                            sampleRateHz = props.sampleRateHz,
                            bitDepth = props.bitDepth,
                            bitrateKbps = props.bitrateKbps,
                            format = ext.uppercase(),
                            folderPath = folderPath,
                            albumArtUri = folderArt
                        )
                    )
                }
            }
        }
    }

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
                val fmt = extractor.getTrackFormat(0)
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
}
