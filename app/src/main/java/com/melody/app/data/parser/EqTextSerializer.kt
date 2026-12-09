package com.melody.app.data.parser

import com.melody.app.audio.DspConfig
import com.melody.app.audio.EqBandConfig
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln

data class ImportedEqData(
    val preAmpDb: Float,
    val bandGains: FloatArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ImportedEqData) return false
        return preAmpDb == other.preAmpDb && bandGains.contentEquals(other.bandGains)
    }

    override fun hashCode(): Int = 31 * preAmpDb.hashCode() + bandGains.contentHashCode()
}

/**
 * Pure-Kotlin 10-band EQ text serializer & parser supporting Melody exports,
 * AutoEQ FixedBandEQ pairs, GraphicEQ inline lines, and EqualizerAPO filter lines.
 */
object EqTextSerializer {

    private const val MIN_GAIN_DB = -12f
    private const val MAX_GAIN_DB = 12f
    private val STANDARD_FREQS = DspConfig.DEFAULT_FREQUENCIES

    private val PREAMP_REGEX = Regex(
        pattern = """(?i)^\s*preamp\s*:\s*([+-]?\d+(?:\.\d+)?)\s*(?:db)?\s*$"""
    )
    private val GRAPHIC_EQ_PREFIX = Regex(pattern = """(?i)^\s*graphiceq\s*:\s*(.+)$""")
    private val APO_FILTER_REGEX = Regex(
        pattern = """(?i)^\s*filter\s+\d*\s*:\s*(on|off)\b.*?\bfc\s+([0-9]+(?:\.[0-9]+)?)\s*(k?hz)?\b.*?\bgain\s+([+-]?\d+(?:\.\d+)?)\s*(?:db)?\b"""
    )
    private val KEY_VALUE_REGEX = Regex(
        pattern = """(?i)^\s*([0-9]+(?:\.[0-9]+)?)\s*(k?hz)?\s*[:=]\s*([+-]?\d+(?:\.\d+)?)\s*(?:db)?\s*$"""
    )
    private val PAIR_REGEX = Regex(
        pattern = """(?i)^\s*([0-9]+(?:\.[0-9]+)?)\s*(k?hz)?\s+([+-]?\d+(?:\.\d+)?)\s*(?:db)?\s*$"""
    )

    fun exportToText(
        presetName: String?,
        preAmpDb: Float,
        bands: List<EqBandConfig>
    ): String {
        val label = presetName?.trim()?.takeIf { it.isNotEmpty() } ?: "Custom"
        val clampedPreAmp = preAmpDb.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
        return buildString {
            appendLine("# Melody 10-Band EQ")
            appendLine("# Preset: $label")
            appendLine(String.format(Locale.US, "Preamp: %+.1f dB", clampedPreAmp))
            for (idx in STANDARD_FREQS.indices) {
                val freq = STANDARD_FREQS[idx].toInt()
                val gain = bands.getOrNull(idx)?.gainDb?.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB) ?: 0f
                appendLine(String.format(Locale.US, "%d Hz: %+.1f dB", freq, gain))
            }
        }
    }

    fun parseFromText(raw: String): Result<ImportedEqData> {
        if (raw.isBlank()) {
            return Result.failure(IllegalArgumentException("EQ file is empty"))
        }

        var preAmpDb = 0f
        val gains = FloatArray(STANDARD_FREQS.size)
        var parsedBands = 0

        for (rawLine in raw.lineSequence()) {
            val line = rawLine.substringBefore('#').trim()
            if (line.isEmpty()) continue

            val preampMatch = PREAMP_REGEX.matchEntire(line)
            if (preampMatch != null) {
                preampMatch.groupValues[1].toFloatOrNull()?.let { v ->
                    preAmpDb = v.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
                }
                continue
            }

            val graphicEqMatch = GRAPHIC_EQ_PREFIX.matchEntire(line)
            if (graphicEqMatch != null) {
                val entries = graphicEqMatch.groupValues[1].split(';')
                for (entry in entries) {
                    val pair = PAIR_REGEX.matchEntire(entry.trim()) ?: continue
                    val freqHz = parseFreqHz(pair.groupValues[1], pair.groupValues[2]) ?: continue
                    val gainDb = pair.groupValues[3].toFloatOrNull() ?: continue
                    gains[nearestBandIndex(freqHz)] = gainDb.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
                    parsedBands++
                }
                continue
            }

            val apoMatch = APO_FILTER_REGEX.find(line)
            if (apoMatch != null) {
                if (apoMatch.groupValues[1].equals("ON", ignoreCase = true)) {
                    val freqHz = parseFreqHz(apoMatch.groupValues[2], apoMatch.groupValues[3])
                    val gainDb = apoMatch.groupValues[4].toFloatOrNull()
                    if (freqHz != null && gainDb != null) {
                        gains[nearestBandIndex(freqHz)] = gainDb.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
                        parsedBands++
                    }
                }
                continue
            }

            val kvMatch = KEY_VALUE_REGEX.matchEntire(line)
            if (kvMatch != null) {
                val freqHz = parseFreqHz(kvMatch.groupValues[1], kvMatch.groupValues[2])
                val gainDb = kvMatch.groupValues[3].toFloatOrNull()
                if (freqHz != null && gainDb != null) {
                    gains[nearestBandIndex(freqHz)] = gainDb.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
                    parsedBands++
                }
                continue
            }

            val pairMatch = PAIR_REGEX.matchEntire(line)
            if (pairMatch != null) {
                val freqHz = parseFreqHz(pairMatch.groupValues[1], pairMatch.groupValues[2])
                val gainDb = pairMatch.groupValues[3].toFloatOrNull()
                if (freqHz != null && gainDb != null) {
                    gains[nearestBandIndex(freqHz)] = gainDb.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
                    parsedBands++
                }
                continue
            }
        }

        if (parsedBands == 0) {
            return Result.failure(IllegalArgumentException("No valid EQ band entries found"))
        }

        return Result.success(ImportedEqData(preAmpDb = preAmpDb, bandGains = gains))
    }

    private fun parseFreqHz(valueStr: String, unitStr: String): Float? {
        val base = valueStr.toFloatOrNull() ?: return null
        if (base <= 0f || !base.isFinite()) return null
        val hz = if (unitStr.equals("khz", ignoreCase = true)) base * 1000f else base
        return hz.takeIf { it in 10f..25000f }
    }

    private fun nearestBandIndex(freqHz: Float): Int {
        val logF = ln(freqHz.toDouble())
        var bestIdx = 0
        var bestDist = Double.MAX_VALUE
        for (i in STANDARD_FREQS.indices) {
            val dist = abs(logF - ln(STANDARD_FREQS[i].toDouble()))
            if (dist < bestDist) {
                bestDist = dist
                bestIdx = i
            }
        }
        return bestIdx
    }
}
