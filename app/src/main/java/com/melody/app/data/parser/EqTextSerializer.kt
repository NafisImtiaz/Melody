package com.melody.app.data.parser

import com.melody.app.audio.DspConfig
import com.melody.app.audio.EqBandConfig
import com.melody.app.audio.EqFilterType
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln

data class ImportedParametricEqData(
    val preAmpDb: Float,
    val bands: List<EqBandConfig>
)

data class ParametricEqPreset(
    val id: String,
    val name: String,
    val preAmpDb: Float,
    val bands: List<EqBandConfig>,
    val isBuiltIn: Boolean = false
)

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
    private const val PEQ_MIN_PREAMP_DB = -18f
    private const val PEQ_MAX_PREAMP_DB = 6f
    private const val PEQ_MIN_GAIN_DB = -15f
    private const val PEQ_MAX_GAIN_DB = 15f
    private const val PEQ_MIN_FREQ_HZ = 20f
    private const val PEQ_MAX_FREQ_HZ = 20000f
    private const val PEQ_MIN_Q = 0.1f
    private const val PEQ_MAX_Q = 18.0f
    private val STANDARD_FREQS = DspConfig.DEFAULT_FREQUENCIES

    private val PREAMP_REGEX = Regex(
        pattern = """(?i)^\s*preamp\s*:\s*([+-]?\d+(?:\.\d+)?)\s*(?:db)?\s*$"""
    )
    private val GRAPHIC_EQ_PREFIX = Regex(pattern = """(?i)^\s*graphiceq\s*:\s*(.+)$""")
    private val APO_FILTER_REGEX = Regex(
        pattern = """(?i)^\s*filter\s+\d*\s*:\s*(on|off)\b.*?\bfc\s+([0-9]+(?:\.[0-9]+)?)\s*(k?hz)?\b.*?\bgain\s+([+-]?\d+(?:\.\d+)?)\s*(?:db)?\b"""
    )
    private val PEQ_APO_HEADER_REGEX = Regex(
        pattern = """(?i)^\s*filter\s*\d*\s*:\s*(on|off)\s+([a-z]+)\b(.*)$"""
    )
    private val PEQ_FC_REGEX = Regex(
        pattern = """(?i)\bfc\s+([0-9]+(?:\.[0-9]+)?)\s*(k?hz)?\b"""
    )
    private val PEQ_GAIN_REGEX = Regex(
        pattern = """(?i)\bgain\s+([+-]?\d+(?:\.\d+)?)\s*(?:db)?\b"""
    )
    private val PEQ_Q_REGEX = Regex(
        pattern = """(?i)\bq\s+([0-9]+(?:\.[0-9]+)?)\b"""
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
        val normalized = raw.removePrefix("\uFEFF")
        if (normalized.isBlank()) {
            return Result.failure(IllegalArgumentException("EQ file is empty"))
        }

        var preAmpDb = 0f
        val gains = FloatArray(STANDARD_FREQS.size)
        var parsedBands = 0

        for (rawLine in normalized.lineSequence()) {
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

    fun exportParametricToText(
        presetName: String?,
        preAmpDb: Float,
        bands: List<EqBandConfig>
    ): String {
        val label = presetName?.trim()?.takeIf { it.isNotEmpty() } ?: "Custom"
        val clampedPreAmp = preAmpDb.coerceIn(PEQ_MIN_PREAMP_DB, PEQ_MAX_PREAMP_DB)
        return buildString {
            appendLine("# Melody Parametric EQ")
            appendLine("# Preset: $label")
            appendLine(String.format(Locale.US, "Preamp: %+.1f dB", clampedPreAmp))
            bands.take(DspConfig.MAX_EQ_BANDS).forEachIndexed { idx, band ->
                val state = if (band.enabled) "ON" else "OFF"
                val code = band.type.shortCode
                val freq = band.frequencyHz.coerceIn(PEQ_MIN_FREQ_HZ, PEQ_MAX_FREQ_HZ)
                val freqStr = if (freq == freq.toInt().toFloat()) "${freq.toInt()}" else String.format(Locale.US, "%.1f", freq)
                val q = band.q.coerceIn(PEQ_MIN_Q, PEQ_MAX_Q)
                if (band.type.supportsGain) {
                    val gain = band.gainDb.coerceIn(PEQ_MIN_GAIN_DB, PEQ_MAX_GAIN_DB)
                    appendLine(
                        String.format(
                            Locale.US,
                            "Filter %d: %s %s Fc %s Hz Gain %+.1f dB Q %.2f",
                            idx + 1,
                            state,
                            code,
                            freqStr,
                            gain,
                            q
                        )
                    )
                } else {
                    appendLine(
                        String.format(
                            Locale.US,
                            "Filter %d: %s %s Fc %s Hz Q %.2f",
                            idx + 1,
                            state,
                            code,
                            freqStr,
                            q
                        )
                    )
                }
            }
        }
    }

    fun parseParametricFromText(raw: String): Result<ImportedParametricEqData> {
        val normalized = raw.removePrefix("\uFEFF")
        if (normalized.isBlank()) {
            return Result.failure(IllegalArgumentException("EQ file is empty"))
        }

        var preAmpDb = 0f
        val parsedBands = ArrayList<EqBandConfig>(DspConfig.MAX_EQ_BANDS)

        for (rawLine in normalized.lineSequence()) {
            val line = rawLine.substringBefore('#').trim()
            if (line.isEmpty()) continue

            val preampMatch = PREAMP_REGEX.matchEntire(line)
            if (preampMatch != null) {
                preampMatch.groupValues[1].toFloatOrNull()?.let { v ->
                    preAmpDb = v.coerceIn(PEQ_MIN_PREAMP_DB, PEQ_MAX_PREAMP_DB)
                }
                continue
            }

            if (parsedBands.size >= DspConfig.MAX_EQ_BANDS) continue

            val headerMatch = PEQ_APO_HEADER_REGEX.matchEntire(line) ?: continue
            val enabled = headerMatch.groupValues[1].equals("ON", ignoreCase = true)
            val filterType = parseApoFilterType(headerMatch.groupValues[2]) ?: continue
            val tail = headerMatch.groupValues[3]

            val fcMatch = PEQ_FC_REGEX.find(tail) ?: continue
            val freqHz = parseFreqHz(fcMatch.groupValues[1], fcMatch.groupValues[2])
                ?.coerceIn(PEQ_MIN_FREQ_HZ, PEQ_MAX_FREQ_HZ)
                ?: continue

            val gainMatch = PEQ_GAIN_REGEX.find(tail)
            val rawGain = gainMatch?.groupValues?.get(1)?.toFloatOrNull()
            if (filterType.supportsGain && rawGain == null) continue
            val gainDb = if (filterType.supportsGain) {
                (rawGain ?: 0f).coerceIn(PEQ_MIN_GAIN_DB, PEQ_MAX_GAIN_DB)
            } else {
                0f
            }

            val qMatch = PEQ_Q_REGEX.find(tail)
            val defaultQ = if (filterType == EqFilterType.PEAKING) 1.0f else 0.71f
            val q = (qMatch?.groupValues?.get(1)?.toFloatOrNull() ?: defaultQ)
                .coerceIn(PEQ_MIN_Q, PEQ_MAX_Q)

            parsedBands.add(
                EqBandConfig(
                    index = parsedBands.size,
                    frequencyHz = freqHz,
                    gainDb = gainDb,
                    q = q,
                    type = filterType,
                    enabled = enabled
                )
            )
        }

        if (parsedBands.isEmpty()) {
            return Result.failure(IllegalArgumentException("No valid Parametric EQ filter lines found"))
        }

        return Result.success(ImportedParametricEqData(preAmpDb = preAmpDb, bands = parsedBands))
    }

    private fun parseApoFilterType(token: String): EqFilterType? = when (token.uppercase(Locale.US)) {
        "PK" -> EqFilterType.PEAKING
        "LS", "LSC", "LSQ" -> EqFilterType.LOW_SHELF
        "HS", "HSC", "HSQ" -> EqFilterType.HIGH_SHELF
        "HP", "HPF", "HPQ" -> EqFilterType.LOW_CUT
        "LP", "LPF", "LPQ" -> EqFilterType.HIGH_CUT
        "NO", "NOTCH" -> EqFilterType.NOTCH
        "BP", "BPF" -> EqFilterType.BAND_PASS
        else -> null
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
