package com.melody.app.data.parser

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class LrcParserTest {

    @Test
    fun parse_handlesStandardAndMultiTimestampLines() {
        val raw = """
            [00:10.50]First line
            [00:20.00][01:05.250]Chorus line
        """.trimIndent()

        val parsed = LrcParser.parse(raw)
        assertThat(parsed).hasSize(3)
        assertThat(parsed[0]).isEqualTo(LrcLine(10_500L, "First line"))
        assertThat(parsed[1]).isEqualTo(LrcLine(20_000L, "Chorus line"))
        assertThat(parsed[2]).isEqualTo(LrcLine(65_250L, "Chorus line"))
        assertThat(LrcParser.activeLineIndex(parsed, 25_000L)).isEqualTo(1)
    }
}
