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

    private fun extractFromStream(stream: InputStream): ExtractedLyrics? {
        val header = ByteArray(10)
        if (stream.read(header) < 10) return null

        // Check ID3v2 header
        if (header[0] == 'I'.code.toByte() && header[1] == 'D'.code.toByte() && header[2] == '3'.code.toByte()) {
            val versionMajor = header[3].toInt() and 0xFF
            val tagSize = syncSafeInt(header[6], header[7], header[8], header[9]).coerceAtMost(4 * 1024 * 1024)
            if (tagSize <= 0) return null
            val body = readExact(stream, tagSize) ?: return null
            return parseId3v2Frames(body, versionMajor)
        }

        // Check FLAC "fLaC" header
        if (header[0] == 'f'.code.toByte() && header[1] == 'L'.code.toByte() &&
            header[2] == 'a'.code.toByte() && header[3] == 'C'.code.toByte()
        ) {
            return parseFlacVorbisComments(header, stream)
        }

        return null
    }

    private fun parseId3v2Frames(body: ByteArray, versionMajor: Int): ExtractedLyrics? {
        var pos = 0
        var unsyncedFallback: ExtractedLyrics? = null

        while (pos + 10 <= body.size) {
            val frameId = String(body, pos, 4, Charsets.ISO_8859_1)
            if (frameId.all { it == '\u0000' }) break

            val frameSize = if (versionMajor >= 4) {
                syncSafeInt(body[pos + 4], body[pos + 5], body[pos + 6], body[pos + 7])
            } else {
                ((body[pos + 4].toInt() and 0xFF) shl 24) or
                    ((body[pos + 5].toInt() and 0xFF) shl 16) or
                    ((body[pos + 6].toInt() and 0xFF) shl 8) or
                    (body[pos + 7].toInt() and 0xFF)
            }
            pos += 10
            if (frameSize <= 0 || pos + frameSize > body.size) break

            if (frameId == "SYLT") {
                parseSyltFrame(body, pos, frameSize)?.let { return it }
            } else if (frameId == "USLT" && unsyncedFallback == null) {
                unsyncedFallback = parseUsltFrame(body, pos, frameSize)
            } else if (frameId == "TXXX" && unsyncedFallback == null) {
                unsyncedFallback = parseTxxxLyricsFrame(body, pos, frameSize)
            }
            pos += frameSize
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
        // After "fLaC" (4 bytes), we already read 6 bytes of the first metadata block
        val buf = ByteArray(1024 * 1024)
        System.arraycopy(first10, 4, buf, 0, 6)
        var filled = 6
        while (filled < 4) {
            val r = stream.read(buf, filled, 4 - filled)
            if (r <= 0) return null
            filled += r
        }

        var pos = 0
        while (true) {
            while (pos + 4 > filled) {
                val r = stream.read(buf, filled, buf.size - filled)
                if (r <= 0) return null
                filled += r
            }
            val headerByte = buf[pos].toInt() and 0xFF
            val isLast = (headerByte and 0x80) != 0
            val blockType = headerByte and 0x7F
            val blockSize = ((buf[pos + 1].toInt() and 0xFF) shl 16) or
                ((buf[pos + 2].toInt() and 0xFF) shl 8) or
                (buf[pos + 3].toInt() and 0xFF)
            pos += 4

            if (blockType == 4 && blockSize in 8..(buf.size - pos)) {
                while (pos + blockSize > filled) {
                    val r = stream.read(buf, filled, buf.size - filled)
                    if (r <= 0) break
                    filled += r
                }
                if (pos + blockSize <= filled) {
                    return parseVorbisCommentBlock(buf, pos, blockSize)
                }
            } else {
                val alreadyHave = (filled - pos).coerceAtLeast(0)
                if (alreadyHave >= blockSize) {
                    pos += blockSize
                } else {
                    val toSkip = (blockSize - alreadyHave).toLong()
                    pos = filled
                    stream.skip(toSkip)
                }
            }
            if (isLast) break
        }
        return null
    }

    private fun parseVorbisCommentBlock(data: ByteArray, offset: Int, length: Int): ExtractedLyrics? {
        var p = offset
        val end = offset + length
        if (p + 4 > end) return null
        val vendorLen = littleEndianInt(data, p)
        p += 4 + vendorLen
        if (p + 4 > end) return null
        val commentCount = littleEndianInt(data, p)
        p += 4
        var fallback: ExtractedLyrics? = null
        for (i in 0 until commentCount.coerceAtMost(512)) {
            if (p + 4 > end) break
            val len = littleEndianInt(data, p)
            p += 4
            if (len < 0 || p + len > end) break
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

    private fun littleEndianInt(data: ByteArray, offset: Int): Int =
        (data[offset].toInt() and 0xFF) or
            ((data[offset + 1].toInt() and 0xFF) shl 8) or
            ((data[offset + 2].toInt() and 0xFF) shl 16) or
            ((data[offset + 3].toInt() and 0xFF) shl 24)

    private fun readExact(stream: InputStream, size: Int): ByteArray? {
        val out = ByteArray(size)
        var read = 0
        while (read < size) {
            val n = stream.read(out, read, size - read)
            if (n <= 0) break
            read += n
        }
        return if (read > 0) out.copyOf(read) else null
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
