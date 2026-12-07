package com.melody.app.audio

/**
 * Packs 1-bit DSD audio into 24-bit DoP v1.1 (DSD over PCM) frames (`C.ENCODING_PCM_24BIT`).
 *
 * Each 24-bit PCM sample carries 16 consecutive DSD bits (2 DSD bytes) in the lower 16 bits
 * (MSB-first chronologically: first DSD byte -> bits 15..8, second DSD byte -> bits 7..0),
 * and an alternating `0x05` / `0xFA` DoP marker in the upper byte (bits 23..16), written as
 * little-endian 24-bit `[byteLow, byteHigh, marker]`.
 */
class DsdDopPacker(
    private val lsbFirst: Boolean
) {
    private var useAltMarker = false

    fun reset() {
        useAltMarker = false
    }

    /**
     * Packs [bytesPerChannel] DSD bytes per channel (must be even; 2 DSD bytes per PCM frame)
     * from [channelBuffer] (channel `ch` starting at `channelOffsets[ch]`) into interleaved
     * 24-bit little-endian DoP PCM in [outBytes]. Returns total bytes written.
     */
    fun packInterleaved24Bit(
        channelBuffer: ByteArray,
        channelOffsets: IntArray,
        bytesPerChannel: Int,
        channelCount: Int,
        outBytes: ByteArray
    ): Int {
        val frames = bytesPerChannel / 2
        if (frames <= 0) return 0

        var outIdx = 0
        for (frame in 0 until frames) {
            val marker = if (useAltMarker) MARKER_FA else MARKER_05
            useAltMarker = !useAltMarker
            val bytePairOffset = frame * 2
            for (ch in 0 until channelCount) {
                val base = channelOffsets[ch] + bytePairOffset
                val raw0 = channelBuffer[base].toInt() and 0xFF
                val raw1 = channelBuffer[base + 1].toInt() and 0xFF
                val msb0 = if (lsbFirst) BIT_REVERSE_LUT[raw0] else raw0.toByte()
                val msb1 = if (lsbFirst) BIT_REVERSE_LUT[raw1] else raw1.toByte()
                outBytes[outIdx++] = msb1 // bits 7..0 (second chronological DSD byte)
                outBytes[outIdx++] = msb0 // bits 15..8 (first chronological DSD byte)
                outBytes[outIdx++] = marker
            }
        }
        return outIdx
    }

    companion object {
        const val MARKER_05: Byte = 0x05
        const val MARKER_FA: Byte = 0xFA.toByte()

        fun dopPcmSampleRate(dsdSampleRateHz: Int): Int = dsdSampleRateHz / 16

        private val BIT_REVERSE_LUT = ByteArray(256) { v ->
            var b = v
            var r = 0
            for (bit in 0 until 8) {
                r = (r shl 1) or (b and 1)
                b = b ushr 1
            }
            r.toByte()
        }
    }
}
