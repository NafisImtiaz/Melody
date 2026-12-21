package com.melody.app.data.scanner

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.request.Options
import com.kyant.taglib.TagLib
import com.melody.app.data.db.MelodyDao
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import okio.Buffer
import java.io.ByteArrayOutputStream
import java.util.LinkedHashMap

/**
 * Custom Coil 2 [Fetcher] handling structured `melody-art://track` URIs so embedded artwork
 * (via TagLib, [MediaMetadataRetriever], or ContentResolver thumbnails), folder cover images,
 * and MediaStore album art all resolve with automatic priority-ordered fallback.
 *
 * Non-`melody-art://` URIs return `null` from [Factory.create], leaving default Coil fetchers
 * untouched for playlist art, `content://`, and `file://` loads.
 */
class TrackArtworkFetcher(
    private val context: Context,
    private val data: Uri,
    private val options: Options
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val bytes = resolveArtworkBytes(context, data)
        if (bytes == null || bytes.isEmpty()) return null

        return SourceResult(
            source = ImageSource(Buffer().write(bytes), options.context),
            mimeType = null,
            dataSource = DataSource.DISK
        )
    }

    class Factory(private val context: Context) : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (data.scheme != SCHEME) return null
            return TrackArtworkFetcher(context.applicationContext, data, options)
        }
    }

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface ArtworkDaoEntryPoint {
        fun melodyDao(): MelodyDao
    }

    companion object {
        const val SCHEME = "melody-art"
        private const val AUTHORITY = "track"
        private const val CONTENT_AUTHORITY_SUFFIX = ".artwork"
        private const val CONTENT_PATH_TRACK = "track"
        private const val PARAM_URI = "uri"
        private const val PARAM_FOLDER = "folder"
        private const val PARAM_MS = "ms"
        private const val PARAM_PRIO = "prio"

        private const val MAX_TRACK_ART_URI_CACHE_ENTRIES = 2048
        private const val MAX_ARTWORK_STREAM_BYTES = 16 * 1024 * 1024

        private val trackArtUriCacheLock = Any()
        private val trackArtUriCache = object : LinkedHashMap<Long, String>(128, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, String>?): Boolean =
                size > MAX_TRACK_ART_URI_CACHE_ENTRIES
        }

        fun registerTrackArtUri(trackId: Long, albumArtUri: String?) {
            synchronized(trackArtUriCacheLock) {
                if (albumArtUri.isNullOrBlank()) {
                    trackArtUriCache.remove(trackId)
                } else {
                    trackArtUriCache[trackId] = albumArtUri
                }
            }
        }

        fun invalidateTrackArtUri(trackId: Long) {
            synchronized(trackArtUriCacheLock) {
                trackArtUriCache.remove(trackId)
            }
        }

        fun clearTrackArtUriCache() {
            synchronized(trackArtUriCacheLock) {
                trackArtUriCache.clear()
            }
        }

        fun buildContentUri(packageName: String, trackId: Long): Uri =
            Uri.Builder()
                .scheme("content")
                .authority("$packageName$CONTENT_AUTHORITY_SUFFIX")
                .appendPath(CONTENT_PATH_TRACK)
                .appendPath(trackId.toString())
                .build()

        fun parseTrackIdFromContentUri(packageName: String, uri: Uri): Long? {
            if (uri.scheme != "content") return null
            if (uri.authority != "$packageName$CONTENT_AUTHORITY_SUFFIX") return null
            val segments = uri.pathSegments
            if (segments.size != 2 || segments[0] != CONTENT_PATH_TRACK) return null
            return segments[1].toLongOrNull()
        }

        fun resolveTrackArtworkBytes(context: Context, trackId: Long): ByteArray? {
            val appContext = context.applicationContext
            val artUriStr = synchronized(trackArtUriCacheLock) { trackArtUriCache[trackId] } ?: runCatching {
                val entryPoint = EntryPointAccessors.fromApplication(
                    appContext,
                    ArtworkDaoEntryPoint::class.java
                )
                entryPoint.melodyDao().getTrackByIdSync(trackId)?.albumArtUri?.also { uri ->
                    if (uri.isNotBlank()) {
                        synchronized(trackArtUriCacheLock) {
                            trackArtUriCache[trackId] = uri
                        }
                    }
                }
            }.getOrNull()

            if (artUriStr.isNullOrBlank()) return null
            val parsed = runCatching { Uri.parse(artUriStr) }.getOrNull() ?: return null
            return if (parsed.scheme == SCHEME) {
                resolveArtworkBytes(appContext, parsed)
            } else {
                loadStreamBytes(appContext, artUriStr)
            }
        }

        fun resolveArtworkBytes(context: Context, data: Uri): ByteArray? {
            val appContext = context.applicationContext
            val trackUri = data.getQueryParameter(PARAM_URI)
                ?.takeIf { it.isNotBlank() }
                ?.let { runCatching { Uri.parse(it) }.getOrNull() }
            val folderUri = data.getQueryParameter(PARAM_FOLDER)?.takeIf { it.isNotBlank() }
            val mediaStoreUri = data.getQueryParameter(PARAM_MS)?.takeIf { it.isNotBlank() }
            val priority = if (data.getQueryParameter(PARAM_PRIO) == AlbumArtPriority.FOLDER_FIRST.name) {
                AlbumArtPriority.FOLDER_FIRST
            } else {
                AlbumArtPriority.EMBEDDED_FIRST
            }

            return when (priority) {
                AlbumArtPriority.FOLDER_FIRST -> {
                    loadStreamBytes(appContext, folderUri)
                        ?: trackUri?.let { loadEmbeddedBytes(appContext, it) }
                        ?: loadStreamBytes(appContext, mediaStoreUri)
                }
                AlbumArtPriority.EMBEDDED_FIRST -> {
                    trackUri?.let { loadEmbeddedBytes(appContext, it) }
                        ?: loadStreamBytes(appContext, folderUri)
                        ?: loadStreamBytes(appContext, mediaStoreUri)
                }
            }
        }

        private fun loadEmbeddedBytes(context: Context, trackUri: Uri): ByteArray? {
            // 1. TagLib native picture extraction (supports FLAC, MP3, M4A, OGG, Opus, DSF, etc.)
            val tagLibBytes = runCatching {
                context.contentResolver.openFileDescriptor(trackUri, "r")?.use { pfd ->
                    val front = runCatching {
                        TagLib.getFrontCover(pfd.dup().detachFd())?.data?.takeIf { it.isNotEmpty() }
                    }.getOrNull()
                    if (front != null) return@use front

                    runCatching {
                        TagLib.getPictures(pfd.dup().detachFd())
                            .firstOrNull { it.data.isNotEmpty() }
                            ?.data
                    }.getOrNull()
                }
            }.getOrNull()
            if (tagLibBytes != null) return tagLibBytes

            // 2. Fallback: MediaMetadataRetriever embedded picture
            val mmrBytes = runCatching {
                val mmr = MediaMetadataRetriever()
                try {
                    mmr.setDataSource(context, trackUri)
                    mmr.embeddedPicture?.takeIf { it.isNotEmpty() }
                } finally {
                    runCatching { mmr.release() }
                }
            }.getOrNull()
            if (mmrBytes != null) return mmrBytes

            // 3. Fallback (API 29+): ContentResolver thumbnail
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val thumbBytes = runCatching {
                    val bitmap = context.contentResolver.loadThumbnail(trackUri, Size(512, 512), null)
                    try {
                        val baos = ByteArrayOutputStream()
                        if (bitmap.compress(Bitmap.CompressFormat.JPEG, 92, baos)) {
                            baos.toByteArray().takeIf { it.isNotEmpty() }
                        } else {
                            null
                        }
                    } finally {
                        bitmap.recycle()
                    }
                }.getOrNull()
                if (thumbBytes != null) return thumbBytes
            }

            return null
        }

        private fun loadStreamBytes(context: Context, uriString: String?): ByteArray? {
            if (uriString.isNullOrBlank()) return null
            return runCatching {
                val uri = Uri.parse(uriString)
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val read = stream.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_ARTWORK_STREAM_BYTES) return@use null
                        out.write(buf, 0, read)
                    }
                    out.toByteArray().takeIf { it.isNotEmpty() }
                }
            }.getOrNull()
        }

        fun buildUri(
            trackUri: Uri,
            folderArtUri: String?,
            mediaStoreArtUri: String?,
            priority: AlbumArtPriority
        ): String = Uri.Builder()
            .scheme(SCHEME)
            .authority(AUTHORITY)
            .appendQueryParameter(PARAM_URI, trackUri.toString())
            .appendQueryParameter(PARAM_FOLDER, folderArtUri.orEmpty())
            .appendQueryParameter(PARAM_MS, mediaStoreArtUri.orEmpty())
            .appendQueryParameter(PARAM_PRIO, priority.name)
            .build()
            .toString()
    }
}
