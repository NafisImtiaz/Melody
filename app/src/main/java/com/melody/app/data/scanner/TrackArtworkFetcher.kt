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
import okio.Buffer
import java.io.ByteArrayOutputStream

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

        val bytes: ByteArray? = when (priority) {
            AlbumArtPriority.FOLDER_FIRST -> {
                loadStreamBytes(folderUri)
                    ?: trackUri?.let { loadEmbeddedBytes(it) }
                    ?: loadStreamBytes(mediaStoreUri)
            }
            AlbumArtPriority.EMBEDDED_FIRST -> {
                trackUri?.let { loadEmbeddedBytes(it) }
                    ?: loadStreamBytes(folderUri)
                    ?: loadStreamBytes(mediaStoreUri)
            }
        }

        if (bytes == null || bytes.isEmpty()) return null

        return SourceResult(
            source = ImageSource(Buffer().write(bytes), options.context),
            mimeType = null,
            dataSource = DataSource.DISK
        )
    }

    private fun loadEmbeddedBytes(trackUri: Uri): ByteArray? {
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

    private fun loadStreamBytes(uriString: String?): ByteArray? {
        if (uriString.isNullOrBlank()) return null
        return runCatching {
            val uri = Uri.parse(uriString)
            context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.readBytes().takeIf { it.isNotEmpty() }
            }
        }.getOrNull()
    }

    class Factory(private val context: Context) : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (data.scheme != SCHEME) return null
            return TrackArtworkFetcher(context.applicationContext, data, options)
        }
    }

    companion object {
        const val SCHEME = "melody-art"
        private const val AUTHORITY = "track"
        private const val PARAM_URI = "uri"
        private const val PARAM_FOLDER = "folder"
        private const val PARAM_MS = "ms"
        private const val PARAM_PRIO = "prio"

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
