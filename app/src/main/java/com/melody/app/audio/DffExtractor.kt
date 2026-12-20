package com.melody.app.audio

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.ParserException
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.TrackOutput
import java.io.EOFException

/**
 * Media3 [Extractor] for DSDIFF (`.dff`) uncompressed DSD audio files.
 *
 * Parses the big-endian `FRM8` / `DSD ` container, `PROP` (`SND ` -> `FS  `, `CHNL`, `CMPR`),
 * and `DSD ` audio data chunk, de-interleaves byte-interleaved MSB-first DSD samples into
 * per-channel buffers, and outputs either 32-bit float PCM via [DsdToPcmDecimator] or
 * 24-bit DoP v1.1 PCM via [DsdDopPacker] when bit-perfect DoP is active.
 */
@UnstableApi
class DffExtractor(
    private val qualityProvider: () -> DsdConversionQuality = { DsdConversionQuality.HIGH },
    private val targetRateProvider: () -> DsdTargetPcmRate = { DsdTargetPcmRate.RATE_88200 },
    private val dopActivator: (dopPcmSampleRateHz: Int) -> Boolean = { false },
    private val onDopStateChanged: (Boolean) -> Unit = {},
    private val onDsdPcmConversionChanged: (Boolean) -> Unit = {}
) : Extractor {

    private lateinit var extractorOutput: ExtractorOutput
    private lateinit var trackOutput: TrackOutput

    private var headerParsed = false
    private var channelCount = 0
    private var sampleRateHz = 0
    private var dataStartPosition = 0L
    private var audioDataBytes = 0L
    private var sampleCountPerChannel = 0L
    private var durationUs = C.TIME_UNSET
    private var frameAlignBytes = 1

    private var useDop = false
    private var dsdPcmConversionActive = false
    private var decimator: DsdToPcmDecimator? = null
    private var dopPacker: DsdDopPacker? = null
    private var interleavedBuffer = ByteArray(0)
    private var planarBuffer = ByteArray(0)
    private var channelOffsets = IntArray(0)
    private var channelPcmBuffers = emptyArray<FloatArray>()
    private var pcmByteArray = ParsableByteArray()

    private var bytesReadFromData = 0L
    private var dsdSamplesEmitted = 0L
    private var currentPtsUs = 0L

    override fun sniff(input: ExtractorInput): Boolean {
        val header = ByteArray(16)
        val peeked = try {
            input.peekFully(header, 0, 16, /* allowEndOfInput= */ true)
        } catch (_: EOFException) {
            return false
        }
        if (!peeked) return false
        return matchesFourCc(header, 0, "FRM8") && matchesFourCc(header, 12, "DSD ")
    }

    override fun init(output: ExtractorOutput) {
        extractorOutput = output
        trackOutput = output.track(0, C.TRACK_TYPE_AUDIO)
    }

    override fun seek(position: Long, timeUs: Long) {
        if (!headerParsed) {
            bytesReadFromData = 0L
            dsdSamplesEmitted = 0L
            currentPtsUs = 0L
            return
        }
        decimator?.reset()
        dopPacker?.reset()
        val rawOffset = (position - dataStartPosition).coerceIn(0L, audioDataBytes)
        val alignedOffset = (rawOffset / frameAlignBytes.toLong()) * frameAlignBytes.toLong()
        bytesReadFromData = alignedOffset
        dsdSamplesEmitted = ((alignedOffset / channelCount.toLong()) * 8L).coerceAtMost(sampleCountPerChannel)
        currentPtsUs = (dsdSamplesEmitted * 1_000_000L) / sampleRateHz.toLong()
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        if (!headerParsed) {
            parseHeader(input)
        }

        val remainingDataBytes = audioDataBytes - bytesReadFromData
        if (remainingDataBytes < frameAlignBytes.toLong()) {
            return Extractor.RESULT_END_OF_INPUT
        }

        val maxChunkBytes = minOf(remainingDataBytes, interleavedBuffer.size.toLong()).toInt()
        val toRead = (maxChunkBytes / frameAlignBytes) * frameAlignBytes
        if (toRead <= 0) return Extractor.RESULT_END_OF_INPUT

        val ok = input.readFully(interleavedBuffer, 0, toRead, /* allowEndOfInput= */ true)
        if (!ok) return Extractor.RESULT_END_OF_INPUT

        val bytesPerChannel = toRead / channelCount
        // De-interleave [Ch0_b0, Ch1_b0, ...] into planarBuffer[ch * BLOCK_BYTES_PER_CHANNEL + i]
        for (i in 0 until bytesPerChannel) {
            val baseIn = i * channelCount
            for (ch in 0 until channelCount) {
                planarBuffer[channelOffsets[ch] + i] = interleavedBuffer[baseIn + ch]
            }
        }

        if (useDop) {
            val packer = dopPacker!!
            val outFrames = bytesPerChannel / 2
            if (outFrames > 0) {
                val totalBytesOut = outFrames * channelCount * 3
                pcmByteArray.reset(totalBytesOut)
                val written = packer.packInterleaved24Bit(
                    channelBuffer = planarBuffer,
                    channelOffsets = channelOffsets,
                    bytesPerChannel = bytesPerChannel,
                    channelCount = channelCount,
                    outBytes = pcmByteArray.data
                )
                pcmByteArray.setLimit(written)
                trackOutput.sampleData(pcmByteArray, written)
                trackOutput.sampleMetadata(currentPtsUs, C.BUFFER_FLAG_KEY_FRAME, written, 0, null)
            }
        } else {
            val dec = decimator!!
            val outSamplesPerChannel = bytesPerChannel / dec.bytesPerOutputSample
            if (outSamplesPerChannel > 0) {
                for (ch in 0 until channelCount) {
                    dec.decimateChannel(
                        channelIndex = ch,
                        dsdBytes = planarBuffer,
                        offset = channelOffsets[ch],
                        byteCount = bytesPerChannel,
                        outPcm = channelPcmBuffers[ch],
                        outOffset = 0
                    )
                }
                val totalBytesOut = outSamplesPerChannel * channelCount * 4
                pcmByteArray.reset(totalBytesOut)
                val outBytes = pcmByteArray.data
                var outIdx = 0
                for (i in 0 until outSamplesPerChannel) {
                    for (ch in 0 until channelCount) {
                        val bits = java.lang.Float.floatToRawIntBits(channelPcmBuffers[ch][i])
                        outBytes[outIdx++] = (bits and 0xFF).toByte()
                        outBytes[outIdx++] = ((bits ushr 8) and 0xFF).toByte()
                        outBytes[outIdx++] = ((bits ushr 16) and 0xFF).toByte()
                        outBytes[outIdx++] = ((bits ushr 24) and 0xFF).toByte()
                    }
                }
                pcmByteArray.setLimit(totalBytesOut)
                trackOutput.sampleData(pcmByteArray, totalBytesOut)
                trackOutput.sampleMetadata(currentPtsUs, C.BUFFER_FLAG_KEY_FRAME, totalBytesOut, 0, null)
            }
        }

        bytesReadFromData += toRead.toLong()
        dsdSamplesEmitted += bytesPerChannel.toLong() * 8L
        currentPtsUs = (dsdSamplesEmitted * 1_000_000L) / sampleRateHz.toLong()
        return Extractor.RESULT_CONTINUE
    }

    override fun release() {
        if (useDop) {
            useDop = false
            onDopStateChanged(false)
        }
        if (dsdPcmConversionActive) {
            dsdPcmConversionActive = false
            onDsdPcmConversionChanged(false)
        }
    }

    private fun parseHeader(input: ExtractorInput) {
        val frm8 = ByteArray(16)
        input.readFully(frm8, 0, 16)
        if (!matchesFourCc(frm8, 0, "FRM8") || !matchesFourCc(frm8, 12, "DSD ")) {
            throw ParserException.createForMalformedContainer("Invalid DFF header: missing FRM8/DSD", null)
        }
        val frm8Size = readBigEndianLong(frm8, 4)
        if (frm8Size < 4L || frm8Size > Long.MAX_VALUE - 12L) {
            throw ParserException.createForMalformedContainer("Invalid DFF FRM8 size: $frm8Size", null)
        }
        val containerEnd = 12L + frm8Size

        var parsedSr = 0
        var parsedCh = 0
        var compressionTag = "DSD "
        var foundData = false
        var dsdDataSize = 0L

        val chunkHeader = ByteArray(12)
        while (input.position + 12L <= containerEnd) {
            input.readFully(chunkHeader, 0, 12)
            val chunkSize = readBigEndianLong(chunkHeader, 4)
            if (chunkSize < 0L) {
                throw ParserException.createForMalformedContainer("Invalid DFF chunk size: $chunkSize", null)
            }
            when {
                matchesFourCc(chunkHeader, 0, "PROP") -> {
                    if (chunkSize < 4L || chunkSize > MAX_PROP_CHUNK_BYTES) {
                        throw ParserException.createForMalformedContainer("Invalid DFF PROP chunk size: $chunkSize", null)
                    }
                    val propData = ByteArray(chunkSize.toInt())
                    input.readFully(propData, 0, propData.size)
                    if (!matchesFourCc(propData, 0, "SND ")) {
                        throw ParserException.createForMalformedContainer("Invalid DFF PROP chunk: missing SND", null)
                    }
                    var p = 4
                    while (p + 12 <= propData.size) {
                        val subSizeLong = readBigEndianLong(propData, p + 4)
                        val bodyStart = p + 12
                        val available = (propData.size - bodyStart).toLong()
                        if (subSizeLong < 0L || subSizeLong > available) break
                        val subSize = subSizeLong.toInt()
                        when {
                            matchesFourCc(propData, p, "FS  ") && subSize >= 4 -> {
                                parsedSr = readBigEndianInt(propData, bodyStart)
                            }
                            matchesFourCc(propData, p, "CHNL") && subSize >= 2 -> {
                                parsedCh = readBigEndianShort(propData, bodyStart)
                            }
                            matchesFourCc(propData, p, "CMPR") && subSize >= 4 -> {
                                compressionTag = String(propData, bodyStart, 4, Charsets.US_ASCII)
                            }
                        }
                        val paddedSubLong = if ((subSizeLong and 1L) != 0L) subSizeLong + 1L else subSizeLong
                        val nextP = bodyStart.toLong() + paddedSubLong
                        if (nextP > propData.size.toLong()) break
                        p = nextP.toInt()
                    }
                    if ((chunkSize and 1L) != 0L) input.skipFully(1)
                }
                matchesFourCc(chunkHeader, 0, "DSD ") -> {
                    dataStartPosition = input.position
                    dsdDataSize = chunkSize
                    foundData = true
                    break
                }
                else -> {
                    val pad = if ((chunkSize and 1L) != 0L && chunkSize < Long.MAX_VALUE) 1L else 0L
                    var remainingSkip = chunkSize + pad
                    while (remainingSkip > 0L) {
                        val step = minOf(remainingSkip, Int.MAX_VALUE.toLong()).toInt()
                        input.skipFully(step)
                        remainingSkip -= step.toLong()
                    }
                }
            }
        }

        if (!foundData) {
            throw ParserException.createForMalformedContainer("Invalid DFF file: missing DSD data chunk", null)
        }
        if (compressionTag != "DSD ") {
            throw ParserException.createForMalformedContainer("DST-compressed DFF is not supported ($compressionTag)", null)
        }
        if (parsedCh !in 1..6 || parsedSr < MIN_DSD_SAMPLE_RATE_HZ || parsedSr > MAX_DSD_SAMPLE_RATE_HZ) {
            throw ParserException.createForMalformedContainer("Invalid DFF stream params: ch=$parsedCh sr=$parsedSr", null)
        }

        channelCount = parsedCh
        sampleRateHz = parsedSr
        audioDataBytes = dsdDataSize
        sampleCountPerChannel = (dsdDataSize / parsedCh.toLong()) * 8L
        val srLong = parsedSr.toLong()
        durationUs = (sampleCountPerChannel / srLong) * 1_000_000L + ((sampleCountPerChannel % srLong) * 1_000_000L) / srLong

        val dopRate = DsdDopPacker.dopPcmSampleRate(parsedSr)
        useDop = dopRate > 0 && dopActivator(dopRate)
        dsdPcmConversionActive = !useDop
        onDopStateChanged(useDop)
        onDsdPcmConversionChanged(dsdPcmConversionActive)

        interleavedBuffer = ByteArray(BLOCK_BYTES_PER_CHANNEL * parsedCh)
        planarBuffer = ByteArray(BLOCK_BYTES_PER_CHANNEL * parsedCh)
        channelOffsets = IntArray(parsedCh) { it * BLOCK_BYTES_PER_CHANNEL }

        if (useDop) {
            dopPacker = DsdDopPacker(lsbFirst = false)
            decimator = null
            frameAlignBytes = parsedCh * 2
            channelPcmBuffers = emptyArray()
            pcmByteArray = ParsableByteArray((BLOCK_BYTES_PER_CHANNEL / 2) * parsedCh * 3)
            trackOutput.format(
                Format.Builder()
                    .setSampleMimeType(MimeTypes.AUDIO_RAW)
                    .setChannelCount(parsedCh)
                    .setSampleRate(dopRate)
                    .setPcmEncoding(C.ENCODING_PCM_24BIT)
                    .setAverageBitrate(dopRate * parsedCh * 24)
                    .build()
            )
        } else {
            dopPacker = null
            val dec = DsdToPcmDecimator(
                dsdSampleRateHz = parsedSr,
                channelCount = parsedCh,
                lsbFirst = false,
                quality = qualityProvider(),
                targetPcmRate = targetRateProvider()
            )
            decimator = dec
            frameAlignBytes = parsedCh * dec.bytesPerOutputSample
            val maxSamples = (BLOCK_BYTES_PER_CHANNEL / dec.bytesPerOutputSample).coerceAtLeast(1)
            channelPcmBuffers = Array(parsedCh) { FloatArray(maxSamples) }
            pcmByteArray = ParsableByteArray(maxSamples * parsedCh * 4)

            val pcmRate = dec.outputSampleRateHz
            trackOutput.format(
                Format.Builder()
                    .setSampleMimeType(MimeTypes.AUDIO_RAW)
                    .setChannelCount(parsedCh)
                    .setSampleRate(pcmRate)
                    .setPcmEncoding(C.ENCODING_PCM_FLOAT)
                    .setAverageBitrate(pcmRate * parsedCh * 32)
                    .build()
            )
        }

        extractorOutput.endTracks()
        extractorOutput.seekMap(DffSeekMap())

        bytesReadFromData = 0L
        dsdSamplesEmitted = 0L
        currentPtsUs = 0L
        headerParsed = true
    }

    private inner class DffSeekMap : SeekMap {
        override fun isSeekable(): Boolean = audioDataBytes >= frameAlignBytes.toLong() && frameAlignBytes > 0

        override fun getDurationUs(): Long = this@DffExtractor.durationUs

        override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
            if (!isSeekable || durationUs <= 0L) {
                return SeekMap.SeekPoints(SeekPoint(0L, dataStartPosition))
            }
            val clampedTimeUs = timeUs.coerceIn(0L, durationUs)
            val targetSample = (clampedTimeUs * sampleRateHz.toLong()) / 1_000_000L
            val rawByteOffset = (targetSample / 8L) * channelCount.toLong()
            val maxAligned = ((audioDataBytes / frameAlignBytes.toLong()) - 1L).coerceAtLeast(0L) * frameAlignBytes.toLong()
            val alignedOffset = ((rawByteOffset / frameAlignBytes.toLong()) * frameAlignBytes.toLong()).coerceIn(0L, maxAligned)
            val alignedSamples = (alignedOffset / channelCount.toLong()) * 8L
            val alignedTimeUs = (alignedSamples * 1_000_000L) / sampleRateHz.toLong()
            return SeekMap.SeekPoints(SeekPoint(alignedTimeUs, dataStartPosition + alignedOffset))
        }
    }

    companion object {
        private const val BLOCK_BYTES_PER_CHANNEL = 4096
        private const val MAX_PROP_CHUNK_BYTES = 1024L * 1024L
        private const val MIN_DSD_SAMPLE_RATE_HZ = 64
        private const val MAX_DSD_SAMPLE_RATE_HZ = 100_000_000

        private fun matchesFourCc(buf: ByteArray, offset: Int, tag: String): Boolean {
            if (offset + 4 > buf.size) return false
            return buf[offset] == tag[0].code.toByte() &&
                buf[offset + 1] == tag[1].code.toByte() &&
                buf[offset + 2] == tag[2].code.toByte() &&
                buf[offset + 3] == tag[3].code.toByte()
        }

        private fun readBigEndianShort(buf: ByteArray, offset: Int): Int {
            return ((buf[offset].toInt() and 0xFF) shl 8) or
                (buf[offset + 1].toInt() and 0xFF)
        }

        private fun readBigEndianInt(buf: ByteArray, offset: Int): Int {
            return ((buf[offset].toInt() and 0xFF) shl 24) or
                ((buf[offset + 1].toInt() and 0xFF) shl 16) or
                ((buf[offset + 2].toInt() and 0xFF) shl 8) or
                (buf[offset + 3].toInt() and 0xFF)
        }

        private fun readBigEndianLong(buf: ByteArray, offset: Int): Long {
            var value = 0L
            for (i in 0 until 8) {
                value = (value shl 8) or (buf[offset + i].toLong() and 0xFFL)
            }
            return value
        }
    }
}
