package com.melody.app.quickplayer

import android.content.Intent
import android.net.Uri
import java.net.URLDecoder
import java.util.Locale

object QuickPlayerContract {
    const val EXTRA_OPEN_NOW_PLAYING = "com.melody.app.extra.OPEN_NOW_PLAYING"

    const val EXTERNAL_MEDIA_ID_PREFIX = "external:"
    const val EXTRA_EXTERNAL_URI = "melody_external_uri"
    const val EXTRA_EXTERNAL_FORMAT = "melody_external_format"
    const val EXTRA_EXTERNAL_SAMPLE_RATE = "melody_external_sample_rate"
    const val EXTRA_EXTERNAL_BIT_DEPTH = "melody_external_bit_depth"
    const val EXTRA_EXTERNAL_BITRATE = "melody_external_bitrate"
    const val EXTRA_EXTERNAL_DURATION_MS = "melody_external_duration_ms"
    const val EXTRA_EXTERNAL_FILE_SIZE = "melody_external_file_size"
    const val EXTRA_EXTERNAL_ART_URI = "melody_external_art_uri"
}

object QuickPlayerIntentParser {
    const val ACTION_VIEW = "android.intent.action.VIEW"
    private val ALLOWED_SCHEMES = setOf("content", "file")

    /**
     * Pure JVM-testable URI validator for external "Open with" intents.
     * Accepts only [ACTION_VIEW] intents with a non-empty `content://` or `file://` URI.
     */
    fun extractPlayableUriString(
        action: String?,
        dataString: String?,
        scheme: String? = null
    ): String? {
        if (action != ACTION_VIEW) return null
        val trimmed = dataString?.trim().orEmpty()
        if (trimmed.isEmpty()) return null

        val colonIndex = trimmed.indexOf(':')
        val resolvedScheme = (scheme?.trim()?.takeIf { it.isNotEmpty() }
            ?: if (colonIndex > 0) trimmed.substring(0, colonIndex) else "")
            .lowercase(Locale.US)
        if (resolvedScheme !in ALLOWED_SCHEMES) return null

        val remainder = if (colonIndex >= 0 && colonIndex + 1 < trimmed.length) {
            trimmed.substring(colonIndex + 1)
        } else {
            ""
        }
        val stripped = remainder.removePrefix("//").trim()
        if (stripped.isEmpty() || stripped == "/") return null

        return trimmed
    }

    fun extractPlayableUri(intent: Intent?): Uri? {
        val data = intent?.data ?: return null
        val validated = extractPlayableUriString(
            action = intent.action,
            dataString = data.toString(),
            scheme = data.scheme
        ) ?: return null
        return if (validated.isNotEmpty()) data else null
    }
}

data class TechSpecCell(
    val label: String,
    val value: String,
    val isAccent: Boolean = false
)

object ExternalAudioFormatting {
    private val LOSSY_CODECS = setOf("MP3", "AAC", "M4A", "OGG", "OPUS", "WMA", "AMR", "MP2")

    fun titleFromFileName(rawName: String?): String {
        val raw = rawName?.trim().orEmpty()
        if (raw.isEmpty()) return "Unknown Track"

        val decoded = runCatching {
            URLDecoder.decode(raw, Charsets.UTF_8.name())
        }.getOrDefault(raw)

        val leaf = decoded
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .substringAfterLast(':')
            .trim()
        if (leaf.isEmpty()) return "Unknown Track"

        val dotIndex = leaf.lastIndexOf('.')
        val stripped = if (dotIndex > 0 && dotIndex < leaf.lastIndex) {
            val ext = leaf.substring(dotIndex + 1)
            if (ext.length in 1..8 && ext.all { it.isLetterOrDigit() }) {
                leaf.substring(0, dotIndex).trim()
            } else {
                leaf
            }
        } else {
            leaf
        }
        return stripped.ifBlank { "Unknown Track" }
    }

    fun normalizeCodecLabel(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        return if (trimmed.isEmpty()) null else trimmed.uppercase(Locale.US)
    }

    fun detectCodecLabel(fileName: String?, mimeType: String?): String? {
        val lowerMime = mimeType?.trim()?.lowercase(Locale.US).orEmpty()
        val leaf = fileName?.trim()
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.substringAfterLast(':')
            .orEmpty()
        val ext = leaf.substringAfterLast('.', missingDelimiterValue = "")
            .trim()
            .lowercase(Locale.US)

        val fromExt = when (ext) {
            "flac" -> "FLAC"
            "mp3" -> "MP3"
            "wav", "wave" -> "WAV"
            "alac" -> "ALAC"
            "m4a" -> when {
                lowerMime.contains("alac") -> "ALAC"
                lowerMime.contains("mp4a") || lowerMime.contains("aac") -> "AAC"
                else -> "M4A"
            }
            "aac" -> "AAC"
            "ogg", "oga" -> if (lowerMime.contains("opus")) "OPUS" else "OGG"
            "opus" -> "OPUS"
            "dsf", "dff" -> "DSD"
            "aiff", "aif" -> "AIFF"
            "wv" -> "WV"
            "ape" -> "APE"
            "wma" -> "WMA"
            "mp4", "m4b" -> if (lowerMime.contains("alac")) "ALAC" else "AAC"
            "amr" -> "AMR"
            "mp2" -> "MP2"
            else -> null
        }
        if (fromExt != null) return fromExt

        if (lowerMime.isEmpty()) return null
        return when {
            lowerMime.contains("flac") -> "FLAC"
            lowerMime.contains("alac") -> "ALAC"
            lowerMime.contains("opus") -> "OPUS"
            lowerMime.contains("ogg") || lowerMime.contains("vorbis") -> "OGG"
            lowerMime.contains("mpeg") || lowerMime.contains("mp3") -> "MP3"
            lowerMime.contains("mp4a") || lowerMime.contains("aac") -> "AAC"
            lowerMime.contains("wav") || lowerMime.contains("wave") || lowerMime.contains("audio/raw") -> "WAV"
            lowerMime.contains("aiff") -> "AIFF"
            lowerMime.contains("dsd") || lowerMime.contains("dsf") || lowerMime.contains("dff") -> "DSD"
            lowerMime.contains("wavpack") -> "WV"
            lowerMime.contains("ape") || lowerMime.contains("monkey") -> "APE"
            lowerMime.contains("wma") -> "WMA"
            else -> null
        }
    }

    fun isLossyCodec(codec: String?): Boolean {
        val upper = normalizeCodecLabel(codec) ?: return false
        return upper in LOSSY_CODECS
    }

    fun formatBitDepth(bitDepth: Int, codec: String? = null): String? {
        if (bitDepth <= 0 || isLossyCodec(codec)) return null
        return "${bitDepth}-BIT"
    }

    fun formatSampleRate(sampleRateHz: Int): String? {
        if (sampleRateHz <= 0) return null
        if (sampleRateHz >= 1_000_000) {
            val mhz = sampleRateHz / 1_000_000.0
            val formatted = String.format(Locale.US, "%.1f", mhz).removeSuffix(".0")
            return "$formatted MHZ"
        }
        return if (sampleRateHz % 1000 == 0) {
            "${sampleRateHz / 1000} KHZ"
        } else {
            val khz = sampleRateHz / 1000.0
            val formatted = String.format(Locale.US, "%.1f", khz).removeSuffix(".0")
            "$formatted KHZ"
        }
    }

    fun formatFileSize(sizeBytes: Long): String? {
        if (sizeBytes <= 0L) return null
        val kb = 1024L
        val mb = 1024L * 1024L
        val gb = 1024L * 1024L * 1024L
        return when {
            sizeBytes < kb -> "$sizeBytes B"
            sizeBytes < mb -> "${(sizeBytes + kb / 2) / kb} KB"
            sizeBytes < 10L * mb -> {
                val formatted = String.format(Locale.US, "%.1f", sizeBytes.toDouble() / mb)
                    .removeSuffix(".0")
                "$formatted MB"
            }
            sizeBytes < gb -> "${(sizeBytes + mb / 2) / mb} MB"
            else -> {
                val formatted = String.format(Locale.US, "%.1f", sizeBytes.toDouble() / gb)
                    .removeSuffix(".0")
                "$formatted GB"
            }
        }
    }

    fun buildCompactSpecLine(
        codec: String?,
        bitDepth: Int,
        sampleRateHz: Int
    ): String? {
        val parts = buildList {
            normalizeCodecLabel(codec)?.let { add(it) }
            formatBitDepth(bitDepth, codec)?.let { add(it) }
            formatSampleRate(sampleRateHz)?.let { add(it) }
        }
        return if (parts.isEmpty()) null else parts.joinToString(" · ")
    }

    fun buildTechSpecCells(
        codec: String?,
        bitDepth: Int,
        sampleRateHz: Int,
        fileSizeBytes: Long
    ): List<TechSpecCell> = buildList {
        normalizeCodecLabel(codec)?.let {
            add(TechSpecCell(label = "codec", value = it, isAccent = true))
        }
        formatBitDepth(bitDepth, codec)?.let {
            add(TechSpecCell(label = "depth", value = it, isAccent = false))
        }
        formatSampleRate(sampleRateHz)?.let {
            add(TechSpecCell(label = "rate", value = it, isAccent = false))
        }
        formatFileSize(fileSizeBytes)?.let {
            add(TechSpecCell(label = "size", value = it, isAccent = false))
        }
    }

    fun formatElapsedTime(positionMs: Long): String {
        val totalSec = (positionMs.coerceAtLeast(0L) / 1000L)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatRemainingTime(positionMs: Long, durationMs: Long): String {
        val safeDuration = durationMs.coerceAtLeast(0L)
        val safePosition = positionMs.coerceIn(0L, safeDuration)
        val remaining = (safeDuration - safePosition).coerceAtLeast(0L)
        return "-${formatElapsedTime(remaining)}"
    }
}
