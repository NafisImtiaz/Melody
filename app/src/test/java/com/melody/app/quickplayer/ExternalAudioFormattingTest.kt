package com.melody.app.quickplayer

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ExternalAudioFormattingTest {

    @Test
    fun titleFromFileName_stripsPathAndExtension() {
        assertThat(ExternalAudioFormatting.titleFromFileName("01 - Midnight City.flac"))
            .isEqualTo("01 - Midnight City")
        assertThat(ExternalAudioFormatting.titleFromFileName("/storage/emulated/0/Music/A.B.C.mp3"))
            .isEqualTo("A.B.C")
        assertThat(ExternalAudioFormatting.titleFromFileName("primary:Music/Track%20One.wav"))
            .isEqualTo("Track One")
    }

    @Test
    fun titleFromFileName_fallsBackWhenNullOrBlank() {
        assertThat(ExternalAudioFormatting.titleFromFileName(null)).isEqualTo("Unknown Track")
        assertThat(ExternalAudioFormatting.titleFromFileName("   ")).isEqualTo("Unknown Track")
        assertThat(ExternalAudioFormatting.titleFromFileName("TrackWithoutExtension"))
            .isEqualTo("TrackWithoutExtension")
    }

    @Test
    fun detectCodecLabel_resolvesExtensionsAndMimeFallbacks() {
        assertThat(ExternalAudioFormatting.detectCodecLabel("song.flac", null)).isEqualTo("FLAC")
        assertThat(ExternalAudioFormatting.detectCodecLabel("song.mp3", "audio/mpeg")).isEqualTo("MP3")
        assertThat(ExternalAudioFormatting.detectCodecLabel("song.m4a", "audio/alac")).isEqualTo("ALAC")
        assertThat(ExternalAudioFormatting.detectCodecLabel("song.dsf", null)).isEqualTo("DSD")
        assertThat(ExternalAudioFormatting.detectCodecLabel("document_123", "audio/ogg")).isEqualTo("OGG")
        assertThat(ExternalAudioFormatting.detectCodecLabel("document_456", "audio/opus")).isEqualTo("OPUS")
        assertThat(ExternalAudioFormatting.detectCodecLabel("unknown_file", null)).isNull()
    }

    @Test
    fun buildCompactSpecLine_formatsLosslessAndOmitsMissingFields() {
        assertThat(
            ExternalAudioFormatting.buildCompactSpecLine(
                codec = "flac",
                bitDepth = 24,
                sampleRateHz = 44100
            )
        ).isEqualTo("FLAC · 24-BIT · 44.1 KHZ")

        assertThat(
            ExternalAudioFormatting.buildCompactSpecLine(
                codec = "MP3",
                bitDepth = 16,
                sampleRateHz = 48000
            )
        ).isEqualTo("MP3 · 48 KHZ")

        assertThat(
            ExternalAudioFormatting.buildCompactSpecLine(
                codec = "WAV",
                bitDepth = 0,
                sampleRateHz = 96000
            )
        ).isEqualTo("WAV · 96 KHZ")

        assertThat(
            ExternalAudioFormatting.buildCompactSpecLine(
                codec = null,
                bitDepth = 0,
                sampleRateHz = 0
            )
        ).isNull()
    }

    @Test
    fun buildTechSpecCells_buildsOnlyKnownFieldsWithCodecAccented() {
        val cells = ExternalAudioFormatting.buildTechSpecCells(
            codec = "flac",
            bitDepth = 24,
            sampleRateHz = 44100,
            fileSizeBytes = 32L * 1024L * 1024L
        )
        assertThat(cells).containsExactly(
            TechSpecCell(label = "codec", value = "FLAC", isAccent = true),
            TechSpecCell(label = "depth", value = "24-BIT", isAccent = false),
            TechSpecCell(label = "rate", value = "44.1 KHZ", isAccent = false),
            TechSpecCell(label = "size", value = "32 MB", isAccent = false)
        ).inOrder()

        val lossyCells = ExternalAudioFormatting.buildTechSpecCells(
            codec = "mp3",
            bitDepth = 16,
            sampleRateHz = 48000,
            fileSizeBytes = 0L
        )
        assertThat(lossyCells).containsExactly(
            TechSpecCell(label = "codec", value = "MP3", isAccent = true),
            TechSpecCell(label = "rate", value = "48 KHZ", isAccent = false)
        ).inOrder()
    }

    @Test
    fun formatFileSize_handlesByteRangesAndZero() {
        assertThat(ExternalAudioFormatting.formatFileSize(0L)).isNull()
        assertThat(ExternalAudioFormatting.formatFileSize(-10L)).isNull()
        assertThat(ExternalAudioFormatting.formatFileSize(512L)).isEqualTo("512 B")
        assertThat(ExternalAudioFormatting.formatFileSize(4096L)).isEqualTo("4 KB")
        assertThat(ExternalAudioFormatting.formatFileSize((3.5 * 1024 * 1024).toLong())).isEqualTo("3.5 MB")
        assertThat(ExternalAudioFormatting.formatFileSize(32L * 1024L * 1024L)).isEqualTo("32 MB")
        assertThat(ExternalAudioFormatting.formatFileSize((1.5 * 1024 * 1024 * 1024).toLong())).isEqualTo("1.5 GB")
    }

    @Test
    fun formatElapsedAndRemainingTime_formatsCorrectly() {
        assertThat(ExternalAudioFormatting.formatElapsedTime(19_000L)).isEqualTo("00:19")
        assertThat(ExternalAudioFormatting.formatRemainingTime(19_000L, 310_000L)).isEqualTo("-04:51")
        assertThat(ExternalAudioFormatting.formatElapsedTime(3_665_000L)).isEqualTo("1:01:05")
        assertThat(ExternalAudioFormatting.formatRemainingTime(400_000L, 310_000L)).isEqualTo("-00:00")
    }
}
