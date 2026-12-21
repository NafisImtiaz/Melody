package com.melody.app.data.parser

import android.content.Context
import android.net.Uri
import java.io.InputStream
import java.nio.charset.Charset

sealed interface ExtractedLyrics {
    data class Synced(val lines: List<LrcLine>) : ExtractedLyrics
    data class Unsynced(val lines: List<String>) : ExtractedLyrics
}

/**
 * Lightweight zero-dependency reader for embedded synchronized (ID3v2 SYLT)
 * and unsynchronized (ID3v2 USLT, FLAC/Ogg Vorbis LYRICS/UNSYNCEDLYRICS) tags.
 */
object EmbeddedLyricsExtractor {

    fun extract(context: Context, uriString: String): ExtractedLyrics? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                extractFromStream(stream)
            }
        }.getOrNull()
    }

    private const val MAX_LYRICS_FRAME_BYTES = 2 * 1024 * 1024
    private const val MAX_VORBIS_COMMENT_BYTES = 2 * 1024 * 1024

    private fun extractFromStream(stream: InputStream): ExtractedLyrics? {
        val header = ByteArray(10)
        if (!readFullyInto(stream, header, 0, 10)) return null

        // Check ID3v2 header
        if (header[0] == 'I'.code.toByte() && header[1] == 'D'.code.toByte() && header[2] == '3'.code.toByte()) {
            val versionMajor = header[3].toInt() and 0xFF
            if (versionMajor !in 3..4) return null
            val flags = header[5].toInt() and 0xFF
            val tagSize = syncSafeInt(header[6], header[7], header[8], header[9])
            if (tagSize <= 0) return null
            return parseId3v2Stream(stream, versionMajor, flags, tagSize.toLong())
        }

        // Check FLAC "fLaC" header
        if (header[0] == 'f'.code.toByte() && header[1] == 'L'.code.toByte() &&
            header[2] == 'a'.code.toByte() && header[3] == 'C'.code.toByte()
        ) {
            return parseFlacVorbisComments(header, stream)
        }

        return null
    }

    private fun parseId3v2Stream(
        stream: InputStream,
        versionMajor: Int,
        flags: Int,
        totalTagBytes: Long
    ): ExtractedLyrics? {
        var remaining = totalTagBytes

        // Skip ID3v2 extended header when flag bit 6 (0x40) is set
        if ((flags and 0x40) != 0) {
            if (remaining < 4L) return null
            val extLenBuf = ByteArray(4)
            if (!readFullyInto(stream, extLenBuf, 0, 4)) return null
            remaining -= 4L
            val skipExtra = if (versionMajor >= 4) {
                val extSize = syncSafeInt(extLenBuf[0], extLenBuf[1], extLenBuf[2], extLenBuf[3])
                if (extSize < 6) return null
                (extSize - 4).toLong()
            } else {
                val extSize = bigEndianInt(extLenBuf, 0)
                if (extSize < 0) return null
                extSize.toLong()
            }
            if (skipExtra > remaining || !skipExact(stream, skipExtra)) return null
            remaining -= skipExtra
        }

        val frameHeader = ByteArray(10)
        var unsyncedFallback: ExtractedLyrics? = null

        while (remaining >= 10L) {
            if (!readFullyInto(stream, frameHeader, 0, 10)) break
            remaining -= 10L

            val frameId = String(frameHeader, 0, 4, Charsets.ISO_8859_1)
            if (frameId.all { it == '\u0000' }) break

            val frameSize = if (versionMajor >= 4) {
                syncSafeInt(frameHeader[4], frameHeader[5], frameHeader[6], frameHeader[7])
            } else {
                bigEndianInt(frameHeader, 4)
            }
            if (frameSize <= 0 || frameSize.toLong() > remaining) break

            val wantFrame = frameId == "SYLT" ||
                (unsyncedFallback == null && (frameId == "USLT" || frameId == "TXXX"))

            if (wantFrame && frameSize <= MAX_LYRICS_FRAME_BYTES) {
                val frameData = ByteArray(frameSize)
                if (!readFullyInto(stream, frameData, 0, frameSize)) break
                remaining -= frameSize.toLong()
                when (frameId) {
                    "SYLT" -> parseSyltFrame(frameData, 0, frameSize)?.let { return it }
                    "USLT" -> unsyncedFallback = parseUsltFrame(frameData, 0, frameSize)
                    "TXXX" -> unsyncedFallback = parseTxxxLyricsFrame(frameData, 0, frameSize)
                }
            } else {
                if (!skipExact(stream, frameSize.toLong())) break
                remaining -= frameSize.toLong()
            }
        }
        return unsyncedFallback
    }

    private fun parseSyltFrame(data: ByteArray, offset: Int, length: Int): ExtractedLyrics.Synced? {
        if (length < 7) return null
        val encoding = data[offset].toInt() and 0xFF
        val timeFormat = data[offset + 4].toInt() and 0xFF
        if (timeFormat != 2) return null // 2 = milliseconds

        var p = offset + 6
        val end = offset + length
        p = skipNullTerminated(data, p, end, encoding)
        if (p < 0) return null

        val lines = mutableListOf<LrcLine>()
        while (p < end) {
            val textStart = p
            val textEnd = findNullTerminator(data, p, end, encoding)
            if (textEnd < 0 || textEnd + terminatorWidth(encoding) + 4 > end) break
            val rawText = decodeText(data, textStart, textEnd - textStart, encoding)
            val text = LrcParser.cleanLineText(rawText)
            val tsOffset = textEnd + terminatorWidth(encoding)
            val ms = ((data[tsOffset].toLong() and 0xFF) shl 24) or
                ((data[tsOffset + 1].toLong() and 0xFF) shl 16) or
                ((data[tsOffset + 2].toLong() and 0xFF) shl 8) or
                (data[tsOffset + 3].toLong() and 0xFF)
            if (text.isNotEmpty()) {
                lines.add(LrcLine(timeMs = ms, text = text))
            }
            p = tsOffset + 4
        }
        return if (lines.isNotEmpty()) ExtractedLyrics.Synced(lines.sortedBy { it.timeMs }) else null
    }

    private fun parseUsltFrame(data: ByteArray, offset: Int, length: Int): ExtractedLyrics? {
        if (length < 5) return null
        val encoding = data[offset].toInt() and 0xFF
        var p = offset + 4 // encoding (1) + language (3)
        val end = offset + length
        p = skipNullTerminated(data, p, end, encoding)
        if (p < 0 || p >= end) return null
        val text = decodeText(data, p, end - p, encoding).trim()
        return classifyPlainOrLrc(text)
    }

    private fun parseTxxxLyricsFrame(data: ByteArray, offset: Int, length: Int): ExtractedLyrics? {
        if (length < 2) return null
        val encoding = data[offset].toInt() and 0xFF
        val end = offset + length
        val descEnd = findNullTerminator(data, offset + 1, end, encoding)
        if (descEnd < 0) return null
        val desc = decodeText(data, offset + 1, descEnd - (offset + 1), encoding).trim()
        if (!desc.equals("LYRICS", ignoreCase = true) && !desc.equals("UNSYNCEDLYRICS", ignoreCase = true)) {
            return null
        }
        val valStart = descEnd + terminatorWidth(encoding)
        if (valStart >= end) return null
        val text = decodeText(data, valStart, end - valStart, encoding).trim()
        return classifyPlainOrLrc(text)
    }

    private fun parseFlacVorbisComments(first10: ByteArray, stream: InputStream): ExtractedLyrics? {
        // After "fLaC" (4 bytes), first10[4..7] holds block #0's 4-byte header and
        // first10[8..9] holds the first 2 bytes of block #0's body (STREAMINFO).
        val blockHeader = ByteArray(4)
        System.arraycopy(first10, 4, blockHeader, 0, 4)
        val prefetchedBody = ByteArray(2)
        System.arraycopy(first10, 8, prefetchedBody, 0, 2)
        var hasPrefetched = true

        while (true) {
            val headerByte = blockHeader[0].toInt() and 0xFF
            val isLast = (headerByte and 0x80) != 0
            val blockType = headerByte and 0x7F
            val blockSize = ((blockHeader[1].toInt() and 0xFF) shl 16) or
                ((blockHeader[2].toInt() and 0xFF) shl 8) or
                (blockHeader[3].toInt() and 0xFF)

            val prefetchedLen = if (hasPrefetched) prefetchedBody.size else 0
            hasPrefetched = false

            if (blockType == 4 && blockSize in 8..MAX_VORBIS_COMMENT_BYTES) {
                val blockData = ByteArray(blockSize)
                val copyPrefetched = minOf(prefetchedLen, blockSize)
                if (copyPrefetched > 0) {
                    System.arraycopy(prefetchedBody, 0, blockData, 0, copyPrefetched)
                }
                val needFromStream = blockSize - copyPrefetched
                if (needFromStream > 0 && !readFullyInto(stream, blockData, copyPrefetched, needFromStream)) {
                    return null
                }
                return parseVorbisCommentBlock(blockData, 0, blockSize)
            } else {
                if (blockSize < prefetchedLen) return null
                val toSkip = (blockSize - prefetchedLen).toLong()
                if (toSkip > 0L && !skipExact(stream, toSkip)) return null
            }

            if (isLast) break
            if (!readFullyInto(stream, blockHeader, 0, 4)) break
        }
        return null
    }

    private fun parseVorbisCommentBlock(data: ByteArray, offset: Int, length: Int): ExtractedLyrics? {
        var p = offset
        val end = offset + length
        if (p + 4 > end) return null
        val vendorLen = littleEndianInt(data, p)
        p += 4
        if (vendorLen < 0 || vendorLen > end - p) return null
        p += vendorLen
        if (p + 4 > end) return null
        val commentCount = littleEndianInt(data, p)
        if (commentCount < 0) return null
        p += 4
        var fallback: ExtractedLyrics? = null
        for (i in 0 until commentCount.coerceAtMost(512)) {
            if (p + 4 > end) break
            val len = littleEndianInt(data, p)
            p += 4
            if (len < 0 || len > end - p) break
            val entry = String(data, p, len, Charsets.UTF_8)
            p += len
            val eqIdx = entry.indexOf('=')
            if (eqIdx > 0) {
                val key = entry.substring(0, eqIdx).trim().uppercase()
                val value = entry.substring(eqIdx + 1).trim()
                if (key == "SYNCEDLYRICS" || key == "LYRICS") {
                    val parsed = classifyPlainOrLrc(value)
                    if (parsed is ExtractedLyrics.Synced) return parsed
                    if (fallback == null) fallback = parsed
                } else if (key == "UNSYNCEDLYRICS" && fallback == null) {
                    fallback = classifyPlainOrLrc(value)
                }
            }
        }
        return fallback
    }

    private fun classifyPlainOrLrc(raw: String): ExtractedLyrics? {
        if (raw.isBlank()) return null
        val synced = LrcParser.parse(raw)
        if (synced.isNotEmpty()) return ExtractedLyrics.Synced(synced)
        val plain = raw.lines().map { LrcParser.cleanLineText(it) }
        return if (plain.any { it.isNotBlank() }) ExtractedLyrics.Unsynced(plain) else null
    }

    private fun syncSafeInt(b0: Byte, b1: Byte, b2: Byte, b3: Byte): Int =
        ((b0.toInt() and 0x7F) shl 21) or
            ((b1.toInt() and 0x7F) shl 14) or
            ((b2.toInt() and 0x7F) shl 7) or
            (b3.toInt() and 0x7F)

    private fun bigEndianInt(data: ByteArray, offset: Int): Int =
        ((data[offset].toInt() and 0xFF) shl 24) or
            ((data[offset + 1].toInt() and 0xFF) shl 16) or
            ((data[offset + 2].toInt() and 0xFF) shl 8) or
            (data[offset + 3].toInt() and 0xFF)

    private fun littleEndianInt(data: ByteArray, offset: Int): Int =
        (data[offset].toInt() and 0xFF) or
            ((data[offset + 1].toInt() and 0xFF) shl 8) or
            ((data[offset + 2].toInt() and 0xFF) shl 16) or
            ((data[offset + 3].toInt() and 0xFF) shl 24)

    private fun readFullyInto(stream: InputStream, dest: ByteArray, offset: Int, length: Int): Boolean {
        var read = 0
        while (read < length) {
            val n = stream.read(dest, offset + read, length - read)
            if (n <= 0) return false
            read += n
        }
        return true
    }

    private fun skipExact(stream: InputStream, bytesToSkip: Long): Boolean {
        var remaining = bytesToSkip
        var discardBuf: ByteArray? = null
        while (remaining > 0L) {
            val skipped = stream.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val buf = discardBuf ?: ByteArray(4096).also { discardBuf = it }
                val toRead = minOf(remaining, buf.size.toLong()).toInt()
                val n = stream.read(buf, 0, toRead)
                if (n <= 0) return false
                remaining -= n.toLong()
            }
        }
        return true
    }

    private fun terminatorWidth(encoding: Int): Int = if (encoding == 1 || encoding == 2) 2 else 1

    private fun findNullTerminator(data: ByteArray, start: Int, end: Int, encoding: Int): Int {
        var i = start
        if (encoding == 1 || encoding == 2) {
            while (i + 1 < end) {
                if (data[i].toInt() == 0 && data[i + 1].toInt() == 0) return i
                i += 2
            }
        } else {
            while (i < end) {
                if (data[i].toInt() == 0) return i
                i++
            }
        }
        return -1
    }

    private fun skipNullTerminated(data: ByteArray, start: Int, end: Int, encoding: Int): Int {
        val idx = findNullTerminator(data, start, end, encoding)
        return if (idx >= 0) idx + terminatorWidth(encoding) else -1
    }

    private fun decodeText(data: ByteArray, offset: Int, length: Int, encoding: Int): String {
        if (length <= 0) return ""
        val charset: Charset = when (encoding) {
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> Charsets.ISO_8859_1
        }
        return String(data, offset, length, charset).trimStart('\uFEFF')
    }
}
