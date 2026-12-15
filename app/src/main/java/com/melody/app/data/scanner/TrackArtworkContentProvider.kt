package com.melody.app.data.scanner

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.FileNotFoundException
import java.io.FileOutputStream

/**
 * Read-only [ContentProvider] serving track artwork at `content://<package>.artwork/track/<trackId>`
 * so Android SystemUI, Android Auto, Bluetooth AVRCP, and third-party widgets can load artwork
 * resolved through [TrackArtworkFetcher] without exposing arbitrary file paths.
 */
class TrackArtworkContentProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String? {
        val ctx = context ?: return null
        return if (TrackArtworkFetcher.parseTrackIdFromContentUri(ctx.packageName, uri) != null) {
            "image/*"
        } else {
            null
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") {
            throw SecurityException("TrackArtworkContentProvider is read-only")
        }
        val ctx = context ?: throw FileNotFoundException("Provider context unavailable")
        val trackId = TrackArtworkFetcher.parseTrackIdFromContentUri(ctx.packageName, uri)
            ?: throw FileNotFoundException("Unsupported artwork URI: $uri")
        val bytes = TrackArtworkFetcher.resolveTrackArtworkBytes(ctx, trackId)
            ?.takeIf { it.isNotEmpty() }
            ?: throw FileNotFoundException("No artwork found for track $trackId")

        return openPipeHelper(uri, "image/*", null, bytes) { output, _, _, _, data ->
            try {
                FileOutputStream(output.fileDescriptor).use { fos ->
                    if (data != null) {
                        fos.write(data)
                        fos.flush()
                    }
                }
            } catch (_: Exception) {
                // Client closed pipe early; ignore.
            }
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0
}
