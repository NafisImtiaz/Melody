package com.melody.app.audio

import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import com.google.common.truth.Truth.assertThat
import org.junit.Test

@UnstableApi
class AudioDecoderPriorityTest {

    @Test
    fun playbackEngineSettings_defaultsToMediaCodec() {
        assertThat(PlaybackEngineSettings().decoderPriority)
            .isEqualTo(AudioDecoderPriority.MEDIA_CODEC)
    }

    @Test
    fun fromKey_parsesKnownKeysAndDefaultsToMediaCodec() {
        assertThat(AudioDecoderPriority.fromKey("media_codec"))
            .isEqualTo(AudioDecoderPriority.MEDIA_CODEC)
        assertThat(AudioDecoderPriority.fromKey("MEDIA_CODEC"))
            .isEqualTo(AudioDecoderPriority.MEDIA_CODEC)
        assertThat(AudioDecoderPriority.fromKey("ffmpeg"))
            .isEqualTo(AudioDecoderPriority.FFMPEG)
        assertThat(AudioDecoderPriority.fromKey("FFMPEG"))
            .isEqualTo(AudioDecoderPriority.FFMPEG)
        assertThat(AudioDecoderPriority.fromKey(null))
            .isEqualTo(AudioDecoderPriority.MEDIA_CODEC)
        assertThat(AudioDecoderPriority.fromKey(""))
            .isEqualTo(AudioDecoderPriority.MEDIA_CODEC)
        assertThat(AudioDecoderPriority.fromKey("unknown_decoder"))
            .isEqualTo(AudioDecoderPriority.MEDIA_CODEC)

        for (priority in AudioDecoderPriority.entries) {
            assertThat(AudioDecoderPriority.fromKey(priority.key)).isEqualTo(priority)
        }
    }

    @Test
    fun extensionRendererModeFor_mapsPrioritiesToExpectedMedia3Modes() {
        assertThat(MelodyPlaybackService.extensionRendererModeFor(AudioDecoderPriority.MEDIA_CODEC))
            .isEqualTo(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        assertThat(MelodyPlaybackService.extensionRendererModeFor(AudioDecoderPriority.FFMPEG))
            .isEqualTo(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
    }
}
