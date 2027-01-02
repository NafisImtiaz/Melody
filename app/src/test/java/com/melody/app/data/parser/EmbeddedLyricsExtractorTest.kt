package com.melody.app.data.parser

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

class EmbeddedLyricsExtractorTest {

    private val bomLe = byteArrayOf(0xFF.toByte(), 0xFE.toByte())
    private val bomBe = byteArrayOf(0xFE.toByte(), 0xFF.toByte())

    private fun buildId3v24Tag(frameId: String, frameBody: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        // ID3v2.4 header: "ID3", version 4.0, flags 0, syncsafe size
        val tagSize = 10 + frameBody.size
        out.write("ID3".toByteArray(Charsets.ISO_8859_1))
        out.write(4)
        out.write(0)
        out.write(0)
        out.write(syncSafeBytes(tagSize))
        // Frame header
        out.write(frameId.toByteArray(Charsets.ISO_8859_1))
        out.write(syncSafeBytes(frameBody.size))
        out.write(byteArrayOf(0, 0))
        out.write(frameBody)
        return out.toByteArray()
    }

    private fun syncSafeBytes(value: Int): ByteArray = byteArrayOf(
        ((value shr 21) and 0x7F).toByte(),
        ((value shr 14) and 0x7F).toByte(),
        ((value shr 7) and 0x7F).toByte(),
        (value and 0x7F).toByte()
    )

    private fun bigEndianIntBytes(value: Int): ByteArray = byteArrayOf(
        ((value shr 24) and 0xFF).toByte(),
        ((value shr 16) and 0xFF).toByte(),
        ((value shr 8) and 0xFF).toByte(),
        (value and 0xFF).toByte()
    )

    private fun buildSyltFrame(
        encoding: Int,
        descriptorBytes: ByteArray,
        entries: List<Pair<ByteArray, Int>>
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(encoding)
        out.write("eng".toByteArray(Charsets.ISO_8859_1))
        out.write(2) // timestamp format: milliseconds
        out.write(1) // content type: lyrics
        out.write(descriptorBytes)
        val term = if (encoding == 1 || encoding == 2) byteArrayOf(0, 0) else byteArrayOf(0)
        for ((textBytes, ms) in entries) {
            out.write(textBytes)
            out.write(term)
            out.write(bigEndianIntBytes(ms))
        }
        return out.toByteArray()
    }

    private fun buildUsltFrame(
        encoding: Int,
        descriptorBytes: ByteArray,
        bodyBytes: ByteArray
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(encoding)
        out.write("eng".toByteArray(Charsets.ISO_8859_1))
        out.write(descriptorBytes)
        out.write(bodyBytes)
        return out.toByteArray()
    }

    private fun buildTxxxFrame(
        encoding: Int,
        descriptorBytes: ByteArray,
        valueBytes: ByteArray
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(encoding)
        out.write(descriptorBytes)
        out.write(valueBytes)
        return out.toByteArray()
    }

    private fun utf16Bytes(text: String, charset: Charset, includeBom: Boolean): ByteArray {
        val out = ByteArrayOutputStream()
        if (includeBom) {
            out.write(if (charset == Charsets.UTF_16BE) bomBe else bomLe)
        }
        out.write(text.toByteArray(charset))
        return out.toByteArray()
    }

    @Test
    fun syltEncoding1_descriptorHasBomLe_entry1OmitsBom_decodesCleanly() {
        val descriptor = bomLe + byteArrayOf(0x00, 0x00)
        val frame = buildSyltFrame(
            encoding = 1,
            descriptorBytes = descriptor,
            entries = listOf(
                utf16Bytes("First line in English", Charsets.UTF_16LE, includeBom = false) to 1000,
                utf16Bytes("Second line with café", Charsets.UTF_16LE, includeBom = true) to 3000
            )
        )
        val stream = ByteArrayInputStream(buildId3v24Tag("SYLT", frame))

        val result = EmbeddedLyricsExtractor.extractFromStream(stream)
        assertThat(result).isInstanceOf(ExtractedLyrics.Synced::class.java)
        val lines = (result as ExtractedLyrics.Synced).lines
        assertThat(lines).containsExactly(
            LrcLine(1000L, "First line in English"),
            LrcLine(3000L, "Second line with café")
        ).inOrder()
    }

    @Test
    fun syltEncoding1_descriptorHasNoBom_entry1OmitsBom_inheritsFromEntry2() {
        val descriptor = byteArrayOf(0x00, 0x00)
        val frame = buildSyltFrame(
            encoding = 1,
            descriptorBytes = descriptor,
            entries = listOf(
                utf16Bytes("Je suis ici", Charsets.UTF_16LE, includeBom = false) to 500,
                utf16Bytes("Toujours là", Charsets.UTF_16LE, includeBom = true) to 2500
            )
        )
        val stream = ByteArrayInputStream(buildId3v24Tag("SYLT", frame))

        val result = EmbeddedLyricsExtractor.extractFromStream(stream)
        assertThat(result).isInstanceOf(ExtractedLyrics.Synced::class.java)
        val lines = (result as ExtractedLyrics.Synced).lines
        assertThat(lines).containsExactly(
            LrcLine(500L, "Je suis ici"),
            LrcLine(2500L, "Toujours là")
        ).inOrder()
    }

    @Test
    fun syltEncoding1_entry1HasLeadingNewlineBeforeBomLe_stripsBomAndDecodesCleanly() {
        val descriptor = byteArrayOf(0x00, 0x00)
        val entry1 = utf16Bytes("\n", Charsets.UTF_16LE, includeBom = false) +
            utf16Bytes("Opening lyric line", Charsets.UTF_16LE, includeBom = true)
        val frame = buildSyltFrame(
            encoding = 1,
            descriptorBytes = descriptor,
            entries = listOf(
                entry1 to 1000,
                utf16Bytes("Next lyric line", Charsets.UTF_16LE, includeBom = true) to 4000
            )
        )
        val stream = ByteArrayInputStream(buildId3v24Tag("SYLT", frame))

        val result = EmbeddedLyricsExtractor.extractFromStream(stream)
        assertThat(result).isInstanceOf(ExtractedLyrics.Synced::class.java)
        val lines = (result as ExtractedLyrics.Synced).lines
        assertThat(lines).hasSize(2)
        assertThat(lines[0].text).isEqualTo("Opening lyric line")
        assertThat(lines[0].text).doesNotContain("\uFEFF")
        assertThat(lines[1].text).isEqualTo("Next lyric line")
    }

    @Test
    fun syltEncoding1_singleNullEmptyDescriptorFollowedByBomLe_doesNotMisalign() {
        val descriptor = byteArrayOf(0x00) // non-compliant single null byte
        val frame = buildSyltFrame(
            encoding = 1,
            descriptorBytes = descriptor,
            entries = listOf(
                utf16Bytes("Aligned first line", Charsets.UTF_16LE, includeBom = true) to 1200,
                utf16Bytes("Aligned second line", Charsets.UTF_16LE, includeBom = true) to 3200
            )
        )
        val stream = ByteArrayInputStream(buildId3v24Tag("SYLT", frame))

        val result = EmbeddedLyricsExtractor.extractFromStream(stream)
        assertThat(result).isInstanceOf(ExtractedLyrics.Synced::class.java)
        val lines = (result as ExtractedLyrics.Synced).lines
        assertThat(lines).containsExactly(
            LrcLine(1200L, "Aligned first line"),
            LrcLine(3200L, "Aligned second line")
        ).inOrder()
    }

    @Test
    fun syltEncoding1_genuineUtf16BeWithBom_preservesChineseAndJapaneseLyrics() {
        val descriptor = bomBe + byteArrayOf(0x00, 0x00)
        val frame = buildSyltFrame(
            encoding = 1,
            descriptorBytes = descriptor,
            entries = listOf(
                utf16Bytes("你好世界", Charsets.UTF_16BE, includeBom = true) to 1000,
                utf16Bytes("こんにちは世界", Charsets.UTF_16BE, includeBom = false) to 3000
            )
        )
        val stream = ByteArrayInputStream(buildId3v24Tag("SYLT", frame))

        val result = EmbeddedLyricsExtractor.extractFromStream(stream)
        assertThat(result).isInstanceOf(ExtractedLyrics.Synced::class.java)
        val lines = (result as ExtractedLyrics.Synced).lines
        assertThat(lines).containsExactly(
            LrcLine(1000L, "你好世界"),
            LrcLine(3000L, "こんにちは世界")
        ).inOrder()
    }

    @Test
    fun usltEncoding1_descriptorHasBomLe_bodyOmitsBom_decodesCleanly() {
        val descriptor = bomLe + byteArrayOf(0x00, 0x00)
        val body = utf16Bytes("Line one\nLine two", Charsets.UTF_16LE, includeBom = false)
        val frame = buildUsltFrame(encoding = 1, descriptorBytes = descriptor, bodyBytes = body)
        val stream = ByteArrayInputStream(buildId3v24Tag("USLT", frame))

        val result = EmbeddedLyricsExtractor.extractFromStream(stream)
        assertThat(result).isInstanceOf(ExtractedLyrics.Unsynced::class.java)
        val lines = (result as ExtractedLyrics.Unsynced).lines
        assertThat(lines).containsExactly("Line one", "Line two").inOrder()
    }

    @Test
    fun txxxEncoding1_descriptorHasBomLe_valueOmitsBom_decodesCleanly() {
        val descriptor = utf16Bytes("LYRICS", Charsets.UTF_16LE, includeBom = true) + byteArrayOf(0x00, 0x00)
        val value = utf16Bytes("Verse one\nVerse two", Charsets.UTF_16LE, includeBom = false)
        val frame = buildTxxxFrame(encoding = 1, descriptorBytes = descriptor, valueBytes = value)
        val stream = ByteArrayInputStream(buildId3v24Tag("TXXX", frame))

        val result = EmbeddedLyricsExtractor.extractFromStream(stream)
        assertThat(result).isInstanceOf(ExtractedLyrics.Unsynced::class.java)
        val lines = (result as ExtractedLyrics.Unsynced).lines
        assertThat(lines).containsExactly("Verse one", "Verse two").inOrder()
    }

    @Test
    fun usltEncoding3_utf8_regressionTest() {
        val descriptor = byteArrayOf(0x00)
        val body = "Hello UTF-8 世界\nSecond line".toByteArray(Charsets.UTF_8)
        val frame = buildUsltFrame(encoding = 3, descriptorBytes = descriptor, bodyBytes = body)
        val stream = ByteArrayInputStream(buildId3v24Tag("USLT", frame))

        val result = EmbeddedLyricsExtractor.extractFromStream(stream)
        assertThat(result).isInstanceOf(ExtractedLyrics.Unsynced::class.java)
        val lines = (result as ExtractedLyrics.Unsynced).lines
        assertThat(lines).containsExactly("Hello UTF-8 世界", "Second line").inOrder()
    }

    @Test
    fun syltEncoding2_utf16Be_regressionTest() {
        val descriptor = byteArrayOf(0x00, 0x00)
        val frame = buildSyltFrame(
            encoding = 2,
            descriptorBytes = descriptor,
            entries = listOf(
                "UTF-16BE line".toByteArray(Charsets.UTF_16BE) to 1000,
                "日本語歌詞".toByteArray(Charsets.UTF_16BE) to 2500
            )
        )
        val stream = ByteArrayInputStream(buildId3v24Tag("SYLT", frame))

        val result = EmbeddedLyricsExtractor.extractFromStream(stream)
        assertThat(result).isInstanceOf(ExtractedLyrics.Synced::class.java)
        val lines = (result as ExtractedLyrics.Synced).lines
        assertThat(lines).containsExactly(
            LrcLine(1000L, "UTF-16BE line"),
            LrcLine(2500L, "日本語歌詞")
        ).inOrder()
    }
}
