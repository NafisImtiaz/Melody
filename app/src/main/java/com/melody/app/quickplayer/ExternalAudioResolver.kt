package com.melody.app.quickplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioFormat
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.kyant.taglib.TagLib
import com.melody.app.data.LibraryRepository
import com.melody.app.data.db.TrackEntity
import com.melody.app.data.scanner.AlbumArtPriority
import com.melody.app.data.scanner.TrackArtworkFetcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class ExternalAudioMetadata(
    val uri: Uri,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val codec: String?,
    val sampleRateHz: Int,
    val bitDepth: Int,
    val bitrateKbps: Int,
    val fileSizeBytes: Long,
    val artworkBytes: ByteArray?,
    val displayArtworkBitmap: Bitmap? = null,
    val notificationArtworkBytes: ByteArray?,
    val albumArtUri: String?,
    val libraryTrack: TrackEntity? = null
) {
    val compactSpecLine: String?
        get() = ExternalAudioFormatting.buildCompactSpecLine(
            codec = codec,
            bitDepth = bitDepth,
            sampleRateHz = sampleRateHz
        )

    val techSpecCells: List<TechSpecCell>
        get() = ExternalAudioFormatting.buildTechSpecCells(
            codec = codec,
            bitDepth = bitDepth,
            sampleRateHz = sampleRateHz,
            fileSizeBytes = fileSizeBytes
        )
}

sealed interface ExternalAudioResolveResult {
    data class Success(val metadata: ExternalAudioMetadata) : ExternalAudioResolveResult
    data class Error(val message: String) : ExternalAudioResolveResult
}

@Singleton
class ExternalAudioResolver @Inject constructor(
    @ApplicationContext private val context: Context,
    private val libraryRepository: LibraryRepository
) {
    suspend fun resolve(uri: Uri): ExternalAudioResolveResult = withContext(Dispatchers.IO) {
        val uriString = uri.toString()
        val existingTrack = runCatching {
            libraryRepository.getTrackByUri(uriString)
        }.getOrNull()

        if (existingTrack != null) {
            val fileInfo = queryOpenableInfo(uri)
            val resolvedSize = if (existingTrack.fileSizeBytes > 0L) {
                existingTrack.fileSizeBytes
            } else {
                fileInfo.sizeBytes
            }
            val artworkBytes = runCatching {
                TrackArtworkFetcher.resolveTrackArtworkBytes(context, existingTrack.id)
            }.getOrNull() ?: extractArtworkBytes(uri)
            val effectiveBitDepth = if (ExternalAudioFormatting.isLossyCodec(existingTrack.format)) {
                0
            } else {
                existingTrack.bitDepth
            }
            return@withContext ExternalAudioResolveResult.Success(
                ExternalAudioMetadata(
                    uri = uri,
                    title = existingTrack.title.ifBlank { ExternalAudioFormatting.titleFromFileName(fileInfo.displayName ?: uri.lastPathSegment) },
                    artist = existingTrack.artist.ifBlank { "Unknown Artist" },
                    album = existingTrack.album,
                    durationMs = existingTrack.durationMs.coerceAtLeast(0L),
                    codec = ExternalAudioFormatting.normalizeCodecLabel(existingTrack.format)
                        ?: ExternalAudioFormatting.detectCodecLabel(fileInfo.displayName ?: uri.lastPathSegment, fileInfo.mimeType),
                    sampleRateHz = existingTrack.sampleRateHz.coerceAtLeast(0),
                    bitDepth = effectiveBitDepth.coerceAtLeast(0),
                    bitrateKbps = existingTrack.bitrateKbps.coerceAtLeast(0),
                    fileSizeBytes = resolvedSize.coerceAtLeast(0L),
                    artworkBytes = artworkBytes,
                    displayArtworkBitmap = artworkBytes?.let { decodeDisplayBitmap(it) },
                    notificationArtworkBytes = artworkBytes?.let { buildNotificationArtworkBytes(it) },
                    albumArtUri = existingTrack.albumArtUri,
                    libraryTrack = existingTrack
                )
            )
        }

        if (!canOpenUri(uri)) {
            return@withContext ExternalAudioResolveResult.Error("unable to read this audio file")
        }

        val fileInfo = queryOpenableInfo(uri)
        val tagMeta = readTagLibMetadata(uri)
        val mmrMeta = readRetrieverMetadata(uri)
        val extractorMeta = probeWithExtractor(uri)

        val fallbackName = fileInfo.displayName ?: uri.lastPathSegment
        val resolvedTitle = tagMeta?.title
            ?: mmrMeta.title
            ?: ExternalAudioFormatting.titleFromFileName(fallbackName)
        val resolvedArtist = tagMeta?.artist
            ?: mmrMeta.artist
            ?: "Unknown Artist"
        val resolvedAlbum = tagMeta?.album
            ?: mmrMeta.album
            ?: ""

        val resolvedCodec = ExternalAudioFormatting.detectCodecLabel(
            fileName = fallbackName,
            mimeType = extractorMeta.mimeType ?: fileInfo.mimeType
        )
        val resolvedDurationMs = when {
            mmrMeta.durationMs > 0L -> mmrMeta.durationMs
            extractorMeta.durationMs > 0L -> extractorMeta.durationMs
            else -> 0L
        }
        val resolvedSampleRate = when {
            extractorMeta.sampleRateHz > 0 -> extractorMeta.sampleRateHz
            mmrMeta.sampleRateHz > 0 -> mmrMeta.sampleRateHz
            else -> 0
        }
        val rawBitDepth = when {
            mmrMeta.bitDepth > 0 -> mmrMeta.bitDepth
            extractorMeta.bitDepth > 0 -> extractorMeta.bitDepth
            else -> 0
        }
        val resolvedBitDepth = if (ExternalAudioFormatting.isLossyCodec(resolvedCodec)) {
            0
        } else {
            rawBitDepth
        }
        val resolvedBitrateKbps = when {
            extractorMeta.bitrateKbps > 0 -> extractorMeta.bitrateKbps
            mmrMeta.bitrateKbps > 0 -> mmrMeta.bitrateKbps
            else -> 0
        }

        val artworkBytes = mmrMeta.embeddedArtwork
            ?: extractTagLibArtworkBytes(uri)
        val albumArtUri = TrackArtworkFetcher.buildUri(
            trackUri = uri,
            folderArtUri = null,
            mediaStoreArtUri = null,
            priority = AlbumArtPriority.EMBEDDED_FIRST
        )

        ExternalAudioResolveResult.Success(
            ExternalAudioMetadata(
                uri = uri,
                title = resolvedTitle,
                artist = resolvedArtist,
                album = resolvedAlbum,
                durationMs = resolvedDurationMs,
                codec = resolvedCodec,
                sampleRateHz = resolvedSampleRate,
                bitDepth = resolvedBitDepth,
                bitrateKbps = resolvedBitrateKbps,
                fileSizeBytes = fileInfo.sizeBytes.coerceAtLeast(0L),
                artworkBytes = artworkBytes,
                displayArtworkBitmap = artworkBytes?.let { decodeDisplayBitmap(it) },
                notificationArtworkBytes = artworkBytes?.let { buildNotificationArtworkBytes(it) },
                albumArtUri = albumArtUri,
                libraryTrack = null
            )
        )
    }

    private data class OpenableFileInfo(
        val displayName: String? = null,
        val sizeBytes: Long = 0L,
        val mimeType: String? = null
    )

    private data class TagLibTextMetadata(
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null
    )

    private data class RetrieverMetadata(
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null,
        val durationMs: Long = 0L,
        val sampleRateHz: Int = 0,
        val bitDepth: Int = 0,
        val bitrateKbps: Int = 0,
        val embeddedArtwork: ByteArray? = null
    )

    private data class ExtractorMetadata(
        val mimeType: String? = null,
        val sampleRateHz: Int = 0,
        val bitDepth: Int = 0,
        val bitrateKbps: Int = 0,
        val durationMs: Long = 0L
    )

    private fun canOpenUri(uri: Uri): Boolean {
        if ("file".equals(uri.scheme, ignoreCase = true)) {
            val path = uri.path ?: return false
            val file = File(path)
            return file.exists() && file.canRead()
        }
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        }.getOrDefault(false)
    }

    private fun queryOpenableInfo(uri: Uri): OpenableFileInfo {
        var displayName: String? = null
        var sizeBytes = 0L
        val mimeType = runCatching { context.contentResolver.getType(uri) }.getOrNull()

        if ("content".equals(uri.scheme, ignoreCase = true)) {
            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                            displayName = cursor.getString(nameIdx)?.trim()?.takeIf { it.isNotBlank() }
                        }
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            sizeBytes = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                        }
                    }
                }
            }
        } else if ("file".equals(uri.scheme, ignoreCase = true)) {
            uri.path?.let { path ->
                val file = File(path)
                if (file.exists()) {
                    displayName = file.name.takeIf { it.isNotBlank() }
                    sizeBytes = file.length().coerceAtLeast(0L)
                }
            }
        }

        if (sizeBytes <= 0L) {
            sizeBytes = runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    afd.length.takeIf { it > 0L } ?: 0L
                } ?: 0L
            }.getOrDefault(0L)
        }

        return OpenableFileInfo(
            displayName = displayName,
            sizeBytes = sizeBytes,
            mimeType = mimeType
        )
    }

    private fun readTagLibMetadata(uri: Uri): TagLibTextMetadata? {
        return runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val metadata = TagLib.getMetadata(
                    fd = pfd.dup().detachFd(),
                    readPictures = false
                ) ?: return@use null
                val propMap = metadata.propertyMap
                if (propMap.isEmpty()) return@use null

                val upperMap = HashMap<String, Array<String>>(propMap.size)
                for ((k, v) in propMap) {
                    upperMap[k.uppercase()] = v
                }

                fun firstValue(vararg keys: String): String? {
                    for (key in keys) {
                        val value = upperMap[key]?.firstOrNull { it.isNotBlank() }?.trim()
                        if (!value.isNullOrBlank()) return value
                    }
                    return null
                }

                TagLibTextMetadata(
                    title = firstValue("TITLE"),
                    artist = firstValue("ARTIST", "ALBUMARTIST", "ALBUM ARTIST"),
                    album = firstValue("ALBUM")
                )
            }
        }.getOrNull()
    }

    private fun extractTagLibArtworkBytes(uri: Uri): ByteArray? {
        return runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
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
    }

    private fun extractArtworkBytes(uri: Uri): ByteArray? {
        val mmrBytes = runCatching {
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(context, uri)
                mmr.embeddedPicture?.takeIf { it.isNotEmpty() }
            } finally {
                runCatching { mmr.release() }
            }
        }.getOrNull()
        return mmrBytes ?: extractTagLibArtworkBytes(uri)
    }

    private fun readRetrieverMetadata(uri: Uri): RetrieverMetadata {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(context, uri)
            val title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.trim()?.takeIf { it.isNotBlank() }
            val artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.trim()?.takeIf { it.isNotBlank() }
                ?: mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                    ?.trim()?.takeIf { it.isNotBlank() }
            val album = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.trim()?.takeIf { it.isNotBlank() }
            val durationMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val bitrateKbps = (mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toIntOrNull()?.coerceAtLeast(0) ?: 0) / 1000
            val sampleRateHz = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                    ?.toIntOrNull()?.coerceAtLeast(0) ?: 0
            } else {
                0
            }
            val bitDepth = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE)
                    ?.toIntOrNull()?.coerceAtLeast(0) ?: 0
            } else {
                0
            }
            val embeddedArtwork = runCatching {
                mmr.embeddedPicture?.takeIf { it.isNotEmpty() }
            }.getOrNull()

            RetrieverMetadata(
                title = title,
                artist = artist,
                album = album,
                durationMs = durationMs,
                sampleRateHz = sampleRateHz,
                bitDepth = bitDepth,
                bitrateKbps = bitrateKbps,
                embeddedArtwork = embeddedArtwork
            )
        } catch (_: Throwable) {
            RetrieverMetadata()
        } finally {
            runCatching { mmr.release() }
        }
    }

    private fun probeWithExtractor(uri: Uri): ExtractorMetadata {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            if (extractor.trackCount <= 0) return ExtractorMetadata()

            var selectedFmt: MediaFormat? = null
            for (idx in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(idx)
                val mime = if (candidate.containsKey(MediaFormat.KEY_MIME)) {
                    candidate.getString(MediaFormat.KEY_MIME)
                } else {
                    null
                }
                if (mime != null && mime.startsWith("audio/", ignoreCase = true)) {
                    selectedFmt = candidate
                    break
                }
            }
            val fmt = selectedFmt ?: extractor.getTrackFormat(0)
            val mime = if (fmt.containsKey(MediaFormat.KEY_MIME)) {
                fmt.getString(MediaFormat.KEY_MIME)
            } else {
                null
            }
            val sampleRate = if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(0)
            } else {
                0
            }
            val bitrateKbps = if (fmt.containsKey(MediaFormat.KEY_BIT_RATE)) {
                (fmt.getInteger(MediaFormat.KEY_BIT_RATE) / 1000).coerceAtLeast(0)
            } else {
                0
            }
            val durationMs = if (fmt.containsKey(MediaFormat.KEY_DURATION)) {
                (fmt.getLong(MediaFormat.KEY_DURATION) / 1000L).coerceAtLeast(0L)
            } else {
                0L
            }
            val bitDepth = when {
                fmt.containsKey("bits-per-sample") -> {
                    runCatching { fmt.getInteger("bits-per-sample") }.getOrDefault(0).coerceAtLeast(0)
                }
                fmt.containsKey(MediaFormat.KEY_PCM_ENCODING) -> {
                    when (fmt.getInteger(MediaFormat.KEY_PCM_ENCODING)) {
                        AudioFormat.ENCODING_PCM_8BIT -> 8
                        AudioFormat.ENCODING_PCM_16BIT -> 16
                        AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
                        AudioFormat.ENCODING_PCM_32BIT,
                        AudioFormat.ENCODING_PCM_FLOAT -> 32
                        else -> 0
                    }
                }
                else -> 0
            }

            ExtractorMetadata(
                mimeType = mime,
                sampleRateHz = sampleRate,
                bitDepth = bitDepth,
                bitrateKbps = bitrateKbps,
                durationMs = durationMs
            )
        } catch (_: Throwable) {
            ExtractorMetadata()
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun decodeDisplayBitmap(rawBytes: ByteArray): Bitmap? {
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
            val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
            if (maxDim <= 0) return@runCatching null
            var sampleSize = 1
            while (maxDim / sampleSize > DISPLAY_ART_MAX_DIM_PX * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
        }.getOrNull()
    }

    private fun buildNotificationArtworkBytes(rawBytes: ByteArray): ByteArray? {
        if (rawBytes.size <= MAX_NOTIFICATION_ART_BYTES) return rawBytes
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
            val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
            var sampleSize = 1
            while (maxDim / sampleSize > NOTIFICATION_ART_MAX_DIM_PX * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                ?: return@runCatching null
            try {
                val out = ByteArrayOutputStream()
                if (decoded.compress(Bitmap.CompressFormat.JPEG, 82, out)) {
                    out.toByteArray().takeIf { it.isNotEmpty() && it.size <= MAX_NOTIFICATION_ART_BYTES }
                } else {
                    null
                }
            } finally {
                decoded.recycle()
            }
        }.getOrNull()
    }

    companion object {
        private const val DISPLAY_ART_MAX_DIM_PX = 512
        private const val MAX_NOTIFICATION_ART_BYTES = 200 * 1024
        private const val NOTIFICATION_ART_MAX_DIM_PX = 384
    }
}
