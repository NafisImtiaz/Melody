package com.melody.app.quickplayer

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class QuickPlayerIntentParserTest {

    @Test
    fun extractPlayableUriString_acceptsViewWithContentAndFileUris() {
        val contentUri = "content://com.android.externalstorage.documents/document/primary%3AMusic%2Ftrack.flac"
        assertThat(
            QuickPlayerIntentParser.extractPlayableUriString(
                action = QuickPlayerIntentParser.ACTION_VIEW,
                dataString = contentUri,
                scheme = "content"
            )
        ).isEqualTo(contentUri)

        val fileUri = "file:///storage/emulated/0/Music/track.mp3"
        assertThat(
            QuickPlayerIntentParser.extractPlayableUriString(
                action = QuickPlayerIntentParser.ACTION_VIEW,
                dataString = fileUri,
                scheme = "file"
            )
        ).isEqualTo(fileUri)
    }

    @Test
    fun extractPlayableUriString_infersSchemeWhenExplicitSchemeIsNull() {
        val contentUri = "CONTENT://media/external/audio/media/42"
        assertThat(
            QuickPlayerIntentParser.extractPlayableUriString(
                action = QuickPlayerIntentParser.ACTION_VIEW,
                dataString = contentUri,
                scheme = null
            )
        ).isEqualTo(contentUri)
    }

    @Test
    fun extractPlayableUriString_rejectsNonViewOrNullIntents() {
        val uri = "content://media/external/audio/media/42"
        assertThat(
            QuickPlayerIntentParser.extractPlayableUriString(
                action = "android.intent.action.MAIN",
                dataString = uri,
                scheme = "content"
            )
        ).isNull()

        assertThat(
            QuickPlayerIntentParser.extractPlayableUriString(
                action = null,
                dataString = uri,
                scheme = "content"
            )
        ).isNull()

        assertThat(
            QuickPlayerIntentParser.extractPlayableUriString(
                action = QuickPlayerIntentParser.ACTION_VIEW,
                dataString = null,
                scheme = null
            )
        ).isNull()
    }

    @Test
    fun extractPlayableUriString_rejectsUnsupportedOrMalformedUris() {
        assertThat(
            QuickPlayerIntentParser.extractPlayableUriString(
                action = QuickPlayerIntentParser.ACTION_VIEW,
                dataString = "https://example.com/song.mp3",
                scheme = "https"
            )
        ).isNull()

        assertThat(
            QuickPlayerIntentParser.extractPlayableUriString(
                action = QuickPlayerIntentParser.ACTION_VIEW,
                dataString = "content://",
                scheme = "content"
            )
        ).isNull()

        assertThat(
            QuickPlayerIntentParser.extractPlayableUriString(
                action = QuickPlayerIntentParser.ACTION_VIEW,
                dataString = "file:///",
                scheme = "file"
            )
        ).isNull()

        assertThat(
            QuickPlayerIntentParser.extractPlayableUriString(
                action = QuickPlayerIntentParser.ACTION_VIEW,
                dataString = "   ",
                scheme = "content"
            )
        ).isNull()
    }
}
