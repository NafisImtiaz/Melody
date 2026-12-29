package com.melody.app.audio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.melody.app.data.scanner.TrackArtworkFetcher
import java.io.IOException
import java.util.concurrent.Executors

/**
 * Custom Media3 [BitmapLoader] that resolves `melody-art://` and `content://<pkg>.artwork/track/<id>`
 * URIs directly in-process via [TrackArtworkFetcher] (TagLib -> MediaMetadataRetriever ->
 * loadThumbnail / folder / MediaStore fallback) and decodes a bounded [Bitmap] for Android's
 * system media notification, lock screen, and Bluetooth AVRCP.
 *
 * All other URIs and raw byte arrays delegate to [DataSourceBitmapLoader].
 */
@UnstableApi
class MelodyArtworkBitmapLoader(
    context: Context
) : BitmapLoader {

    private val appContext: Context = context.applicationContext
    private val delegate: DataSourceBitmapLoader = DataSourceBitmapLoader.Builder(appContext).build()
    private val executor = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())

    override fun supportsMimeType(mimeType: String): Boolean =
        delegate.supportsMimeType(mimeType)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
        delegate.decodeBitmap(data)

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        val isCustomScheme = uri.scheme == TrackArtworkFetcher.SCHEME
        val providerTrackId = TrackArtworkFetcher.parseTrackIdFromContentUri(appContext.packageName, uri)

        if (!isCustomScheme && providerTrackId == null) {
            return delegate.loadBitmap(uri)
        }
        if (executor.isShutdown) {
            return Futures.immediateFailedFuture(IOException("Artwork loader closed"))
        }

        return executor.submit<Bitmap> {
            val bytes = when {
                isCustomScheme -> TrackArtworkFetcher.resolveArtworkBytes(appContext, uri)
                providerTrackId != null -> TrackArtworkFetcher.resolveTrackArtworkBytes(appContext, providerTrackId)
                else -> null
            } ?: throw IOException("No artwork available for $uri")

            decodeBoundedBitmap(bytes, MAX_NOTIFICATION_ART_PX)
                ?: throw IOException("Unable to decode artwork bitmap for $uri")
        }
    }

    fun close() {
        runCatching { executor.shutdownNow() }
    }

    private fun decodeBoundedBitmap(bytes: ByteArray, maxDimensionPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        var longest = maxOf(bounds.outWidth, bounds.outHeight)
        while (longest / 2 >= maxDimensionPx) {
            sampleSize *= 2
            longest /= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
    }

    companion object {
        private const val MAX_NOTIFICATION_ART_PX = 512
    }
}
