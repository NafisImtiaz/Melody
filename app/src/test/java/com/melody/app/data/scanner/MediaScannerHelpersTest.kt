package com.melody.app.data.scanner

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MediaScannerHelpersTest {

    @Test
    fun isFolderExcluded_matchesMediaStoreAndSafRelativePaths() {
        val excludes = listOf(
            "/storage/emulated/0/music/podcasts",
            "/storage/1234-5678/audio/voice notes"
        )

        assertThat(MediaScanner.isFolderExcluded("/storage/emulated/0/Music/Podcasts", excludes)).isTrue()
        assertThat(MediaScanner.isFolderExcluded("/storage/emulated/0/Music/Podcasts/2026", excludes)).isTrue()
        assertThat(MediaScanner.isFolderExcluded("/storage/emulated/0/Music/PodcastsExtra", excludes)).isFalse()

        // SAF relative folder paths derived from DocumentFile tree traversal
        assertThat(MediaScanner.isFolderExcluded("Music/Podcasts", excludes)).isTrue()
        assertThat(MediaScanner.isFolderExcluded("Music/Podcasts/Episode 1", excludes)).isTrue()
        assertThat(MediaScanner.isFolderExcluded("Audio/Voice Notes", excludes)).isTrue()
        assertThat(MediaScanner.isFolderExcluded("Music/FLAC", excludes)).isFalse()
    }

    @Test
    fun parseReplayGainDb_parsesStandardFormatsAndClampsBounds() {
        assertThat(MediaScanner.parseReplayGainDb("-6.42 dB")).isWithin(0.001f).of(-6.42f)
        assertThat(MediaScanner.parseReplayGainDb("+1.75dB")).isWithin(0.001f).of(1.75f)
        assertThat(MediaScanner.parseReplayGainDb(" -3.5 ")).isWithin(0.001f).of(-3.5f)
        assertThat(MediaScanner.parseReplayGainDb("-40.0 dB")).isEqualTo(-24f)
        assertThat(MediaScanner.parseReplayGainDb("+30.0 dB")).isEqualTo(24f)
        assertThat(MediaScanner.parseReplayGainDb(null)).isEqualTo(0f)
        assertThat(MediaScanner.parseReplayGainDb("invalid")).isEqualTo(0f)
    }
}
