package com.melody.app.data.parser

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class CueParserTest {

    @Test
    fun parse_extractsTracksAndConvertsFramesToMs() {
        val cue = """
            PERFORMER "Artist Name"
            TITLE "Album Title"
            FILE "album.flac" WAVE
              TRACK 01 AUDIO
                TITLE "Opening"
                INDEX 01 00:00:00
              TRACK 02 AUDIO
                TITLE "Second"
                INDEX 01 03:15:37
        """.trimIndent()

        val tracks = CueParser.parse(cue)
        assertThat(tracks).hasSize(2)
        assertThat(tracks[0].startMs).isEqualTo(0L)
        assertThat(tracks[1].title).isEqualTo("Second")
        assertThat(tracks[1].startMs).isEqualTo(195_493L)
    }
}
