package com.decent.usbaudio

/**
 * Pure-Kotlin parser for UAC 2.0 Clock Source RANGE responses and UAC 1.0 Format Type I
 * descriptor sample rates.
 */
object Uac2ClockRangeParser {

    private val STANDARD_RATES_HZ = intArrayOf(
        8_000, 11_025, 16_000, 22_050, 32_000,
        44_100, 48_000, 88_200, 96_000,
        176_400, 192_000, 352_800, 384_000,
        705_600, 768_000
    )

    /**
     * Parses a UAC 2.0 `RANGE` control transfer payload for `CS_SAM_FREQ_CONTROL` (LAYOUT3):
     * - uint16 LE `wNumSubRanges` at offset 0
     * - `wNumSubRanges` subranges of 12 bytes each: `(dMIN: int32 LE, dMAX: int32 LE, dRES: int32 LE)`
     */
    fun parseSampleRateRange(data: ByteArray, length: Int = data.size): List<Int> {
        val validLen = length.coerceIn(0, data.size)
        if (validLen < 2) return emptyList()

        val numSubRanges = (data[0].toInt() and 0xFF) or ((data[1].toInt() and 0xFF) shl 8)
        if (numSubRanges <= 0) return emptyList()

        val rates = linkedSetOf<Int>()
        for (i in 0 until numSubRanges) {
            val off = 2 + i * 12
            if (off + 12 > validLen) break

            val dMin = readInt32Le(data, off)
            val dMax = readInt32Le(data, off + 4)
            val dRes = readInt32Le(data, off + 8)

            if (dMin <= 0 || dMax < dMin) continue

            if (dMin == dMax) {
                if (dMin in 8_000..768_000) rates.add(dMin)
            } else if (dRes > 0 && ((dMax - dMin) / dRes) <= 64) {
                var r = dMin
                while (r <= dMax) {
                    if (r in 8_000..768_000) rates.add(r)
                    r += dRes
                }
            } else {
                for (std in STANDARD_RATES_HZ) {
                    if (std in dMin..dMax) rates.add(std)
                }
            }
        }
        return rates.sorted()
    }

    /**
     * Fallback parser for UAC 1.0 Format Type I descriptors inside `rawDescriptors`.
     */
    fun parseUac1DescriptorRates(raw: ByteArray): List<Int> {
        if (raw.size < 2) return emptyList()
        val rates = linkedSetOf<Int>()
        var offset = 0
        while (offset + 2 <= raw.size) {
            val len = raw[offset].toInt() and 0xFF
            val type = raw[offset + 1].toInt() and 0xFF
            if (len < 2 || offset + len > raw.size) break

            if (type == 0x24 && len >= 11) {
                val subtype = raw[offset + 2].toInt() and 0xFF
                val formatType = raw[offset + 3].toInt() and 0xFF
                if (subtype == 0x02 && formatType == 1) {
                    val samFreqType = raw[offset + 7].toInt() and 0xFF
                    if (samFreqType == 0) {
                        if (offset + 14 <= offset + len) {
                            val minRate = read24BitLe(raw, offset + 8)
                            val maxRate = read24BitLe(raw, offset + 11)
                            for (std in STANDARD_RATES_HZ) {
                                if (std in minRate..maxRate) rates.add(std)
                            }
                        }
                    } else {
                        for (k in 0 until samFreqType) {
                            val rOff = offset + 8 + k * 3
                            if (rOff + 3 > offset + len) break
                            val r = read24BitLe(raw, rOff)
                            if (r in 8_000..768_000) rates.add(r)
                        }
                    }
                }
            }
            offset += len
        }
        return rates.sorted()
    }

    private fun readInt32Le(buf: ByteArray, off: Int): Int =
        (buf[off].toInt() and 0xFF) or
            ((buf[off + 1].toInt() and 0xFF) shl 8) or
            ((buf[off + 2].toInt() and 0xFF) shl 16) or
            ((buf[off + 3].toInt() and 0xFF) shl 24)

    private fun read24BitLe(buf: ByteArray, off: Int): Int =
        (buf[off].toInt() and 0xFF) or
            ((buf[off + 1].toInt() and 0xFF) shl 8) or
            ((buf[off + 2].toInt() and 0xFF) shl 16)
}
