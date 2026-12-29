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
 * Media3 [Extractor] for Sony DSF (DSD Stream File, `.dsf`) audio files.
 *
 * Parses the 28-byte `DSD ` chunk, 52-byte `fmt ` chunk, and 12-byte `data` chunk header,
 * decimates block-interleaved 1-bit DSD audio into 32-bit IEEE float PCM via [DsdToPcmDecimator],
 * emits `MimeTypes.AUDIO_RAW` (`C.ENCODING_PCM_FLOAT`), and supports block-accurate seeking
 * while stopping cleanly before any trailing ID3v2 metadata chunk.
 */
@UnstableApi
class DsfExtractor(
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
    private var sampleCountPerChannel = 0L
    private var blockSizePerChannel = 0
    private var frameBytes = 0
    private var samplesPerBlock = 0L
    private var dataStartPosition = 0L
    private var audioDataBytes = 0L
    private var durationUs = C.TIME_UNSET

    private var useDop = false
    private var dsdPcmConversionActive = false
    private var decimator: DsdToPcmDecimator? = null
    private var dopPacker: DsdDopPacker? = null
    private var channelOffsets = IntArray(0)
    private var frameBuffer = ByteArray(0)
    private var channelPcmBuffers = emptyArray<FloatArray>()
    private var pcmByteArray = ParsableByteArray()

    private var bytesReadFromData = 0L
    private var dsdSamplesEmitted = 0L
    private var currentPtsUs = 0L

    override fun sniff(input: ExtractorInput): Boolean {
        val header = ByteArray(12)
        val peeked = try {
            input.peekFully(header, 0, 12, /* allowEndOfInput= */ true)
        } catch (_: EOFException) {
            return false
        }
        if (!peeked) return false
        return matchesFourCc(header, 0, "DSD ") && readLittleEndianLong(header, 4) == DSD_CHUNK_SIZE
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
        val blockIdx = if (frameBytes > 0) {
            ((position - dataStartPosition).coerceAtLeast(0L)) / frameBytes.toLong()
        } else {
            0L
        }
        bytesReadFromData = blockIdx * frameBytes.toLong()
        dsdSamplesEmitted = (blockIdx * samplesPerBlock).coerceAtMost(sampleCountPerChannel)
        currentPtsUs = (dsdSamplesEmitted * 1_000_000L) / sampleRateHz
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        if (!headerParsed) {
            parseHeader(input)
        }

        if (bytesReadFromData >= audioDataBytes || dsdSamplesEmitted >= sampleCountPerChannel) {
            return Extractor.RESULT_END_OF_INPUT
        }

        val remainingDataBytes = audioDataBytes - bytesReadFromData
        if (remainingDataBytes <= 0L) {
            return Extractor.RESULT_END_OF_INPUT
        }

        val targetReadBytes = minOf(frameBytes.toLong(), remainingDataBytes).toInt()
        var totalRead = 0
        while (totalRead < targetReadBytes) {
            val n = input.read(frameBuffer, totalRead, targetReadBytes - totalRead)
            if (n == C.RESULT_END_OF_INPUT) break
            totalRead += n
        }
        if (totalRead <= 0) {
            return Extractor.RESULT_END_OF_INPUT
        }

        val actualBlockBytesPerChannel = if (totalRead == frameBytes) {
            blockSizePerChannel
        } else {
            totalRead / channelCount
        }
        if (actualBlockBytesPerChannel <= 0) {
            return Extractor.RESULT_END_OF_INPUT
        }

        val remainingDsdSamples = (sampleCountPerChannel - dsdSamplesEmitted).coerceAtLeast(0L)
        val availableDsdSamplesThisBlock = actualBlockBytesPerChannel.toLong() * 8L
        val validDsdSamplesThisBlock = minOf(availableDsdSamplesThisBlock, remainingDsdSamples)
        val rawValidBytesPerChannel = (validDsdSamplesThisBlock / 8L).toInt().coerceIn(0, actualBlockBytesPerChannel)

        if (useDop) {
            val packer = dopPacker!!
            val validBytesPerChannel = (rawValidBytesPerChannel / 2) * 2
            val outFrames = validBytesPerChannel / 2
            if (outFrames > 0) {
                val activeOffsets = if (actualBlockBytesPerChannel == blockSizePerChannel) {
                    channelOffsets
                } else {
                    IntArray(channelCount) { it * actualBlockBytesPerChannel }
                }
                val totalBytesOut = outFrames * channelCount * 3
                pcmByteArray.reset(totalBytesOut)
                val written = packer.packInterleaved24Bit(
                    channelBuffer = frameBuffer,
                    channelOffsets = activeOffsets,
                    bytesPerChannel = validBytesPerChannel,
                    channelCount = channelCount,
                    outBytes = pcmByteArray.data
                )
                pcmByteArray.setLimit(written)
                trackOutput.sampleData(pcmByteArray, written)
                trackOutput.sampleMetadata(
                    currentPtsUs,
                    C.BUFFER_FLAG_KEY_FRAME,
                    written,
                    0,
                    null
                )
            }
        } else {
            val dec = decimator!!
            val stepBytes = dec.bytesPerOutputSample
            val validBytesPerChannel = (rawValidBytesPerChannel / stepBytes) * stepBytes
            val outSamplesPerChannel = validBytesPerChannel / stepBytes

            if (outSamplesPerChannel > 0) {
                for (ch in 0 until channelCount) {
                    dec.decimateChannel(
                        channelIndex = ch,
                        dsdBytes = frameBuffer,
                        offset = ch * actualBlockBytesPerChannel,
                        byteCount = validBytesPerChannel,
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
                trackOutput.sampleMetadata(
                    currentPtsUs,
                    C.BUFFER_FLAG_KEY_FRAME,
                    totalBytesOut,
                    0,
                    null
                )
            }
        }

        bytesReadFromData += totalRead.toLong()
        dsdSamplesEmitted += validDsdSamplesThisBlock
        currentPtsUs = (dsdSamplesEmitted * 1_000_000L) / sampleRateHz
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
        // 1. DSD chunk (28 bytes)
        val dsdHeader = ByteArray(DSD_CHUNK_SIZE.toInt())
        input.readFully(dsdHeader, 0, dsdHeader.size)
        if (!matchesFourCc(dsdHeader, 0, "DSD ")) {
            throw ParserException.createForMalformedContainer("Invalid DSF header: missing 'DSD ' chunk", null)
        }
        val dsdChunkSize = readLittleEndianLong(dsdHeader, 4)
        if (dsdChunkSize != DSD_CHUNK_SIZE) {
            throw ParserException.createForMalformedContainer("Unexpected DSF DSD chunk size: $dsdChunkSize", null)
        }
        // bytes 12..19 = totalFileSize, bytes 20..27 = metadataOffset (0 if no ID3v2 chunk)
        val metadataOffset = readLittleEndianLong(dsdHeader, 20)

        // 2. fmt chunk (52 base bytes + optional vendor extension bytes)
        val fmtHeader = ByteArray(FMT_CHUNK_SIZE.toInt())
        input.readFully(fmtHeader, 0, fmtHeader.size)
        if (!matchesFourCc(fmtHeader, 0, "fmt ")) {
            throw ParserException.createForMalformedContainer("Invalid DSF header: missing 'fmt ' chunk", null)
        }
        val fmtChunkSize = readLittleEndianLong(fmtHeader, 4)
        if (fmtChunkSize < FMT_CHUNK_SIZE || fmtChunkSize > MAX_FMT_CHUNK_SIZE) {
            throw ParserException.createForMalformedContainer("Invalid DSF fmt chunk size: $fmtChunkSize", null)
        }
        val formatVersion = readLittleEndianInt(fmtHeader, 12)
        val formatId = readLittleEndianInt(fmtHeader, 16)
        if (formatVersion != 1 || formatId != 0) {
            throw ParserException.createForMalformedContainer("Unsupported DSF format: v$formatVersion id=$formatId", null)
        }
        val chCount = readLittleEndianInt(fmtHeader, 24)
        if (chCount !in 1..6) {
            throw ParserException.createForMalformedContainer("Unsupported DSF channel count: $chCount", null)
        }
        val sr = readLittleEndianInt(fmtHeader, 28)
        if (sr < MIN_DSD_SAMPLE_RATE_HZ || sr > MAX_DSD_SAMPLE_RATE_HZ) {
            throw ParserException.createForMalformedContainer("Invalid DSF sample rate: $sr", null)
        }
        val bitsPerSample = readLittleEndianInt(fmtHeader, 32)
        val lsbFirst = when (bitsPerSample) {
            1 -> true
            8 -> false
            else -> throw ParserException.createForMalformedContainer("Unsupported DSF bitsPerSample: $bitsPerSample", null)
        }
        val samplesPerCh = readLittleEndianLong(fmtHeader, 36)
        if (samplesPerCh < 0L) {
            throw ParserException.createForMalformedContainer("Invalid DSF sample count: $samplesPerCh", null)
        }
        val blockSize = readLittleEndianInt(fmtHeader, 44)
        if (blockSize <= 0 || blockSize > MAX_BLOCK_SIZE_BYTES) {
            throw ParserException.createForMalformedContainer("Invalid DSF block size: $blockSize", null)
        }
        val frameBytesLong = blockSize.toLong() * chCount.toLong()
        if (frameBytesLong <= 0L || frameBytesLong > MAX_FRAME_BYTES) {
            throw ParserException.createForMalformedContainer("Invalid DSF frame size: $frameBytesLong", null)
        }
        val extraFmtBytes = (fmtChunkSize - FMT_CHUNK_SIZE).toInt()
        if (extraFmtBytes > 0) {
            input.skipFully(extraFmtBytes)
        }

        // 3. data chunk header (12 bytes immediately after fmt chunk)
        val dataHeader = ByteArray(12)
        input.readFully(dataHeader, 0, dataHeader.size)
        if (!matchesFourCc(dataHeader, 0, "data")) {
            throw ParserException.createForMalformedContainer("Invalid DSF header: missing 'data' chunk", null)
        }
        val dataChunkSize = readLittleEndianLong(dataHeader, 4)
        if (dataChunkSize < 12L) {
            throw ParserException.createForMalformedContainer("Invalid DSF data chunk size: $dataChunkSize", null)
        }

        channelCount = chCount
        sampleRateHz = sr
        sampleCountPerChannel = samplesPerCh
        blockSizePerChannel = blockSize
        frameBytes = frameBytesLong.toInt()
        samplesPerBlock = blockSize.toLong() * 8L
        dataStartPosition = input.position
        var clampedAudioBytes = (dataChunkSize - 12L).coerceAtLeast(0L)
        if (metadataOffset > dataStartPosition) {
            clampedAudioBytes = minOf(clampedAudioBytes, metadataOffset - dataStartPosition)
        }
        val inputLen = input.length
        if (inputLen != C.LENGTH_UNSET.toLong() && inputLen > dataStartPosition) {
            clampedAudioBytes = minOf(clampedAudioBytes, inputLen - dataStartPosition)
        }
        audioDataBytes = clampedAudioBytes
        val srLong = sr.toLong()
        durationUs = (samplesPerCh / srLong) * 1_000_000L + ((samplesPerCh % srLong) * 1_000_000L) / srLong

        frameBuffer = ByteArray(frameBytes)
        channelOffsets = IntArray(chCount) { it * blockSize }

        val dopRate = DsdDopPacker.dopPcmSampleRate(sr)
        useDop = dopRate > 0 && dopActivator(dopRate)
        dsdPcmConversionActive = !useDop
        onDopStateChanged(useDop)
        onDsdPcmConversionChanged(dsdPcmConversionActive)

        if (useDop) {
            dopPacker = DsdDopPacker(lsbFirst = lsbFirst)
            decimator = null
            channelPcmBuffers = emptyArray()
            pcmByteArray = ParsableByteArray((blockSize / 2) * chCount * 3)
            trackOutput.format(
                Format.Builder()
                    .setSampleMimeType(MimeTypes.AUDIO_RAW)
                    .setChannelCount(chCount)
                    .setSampleRate(dopRate)
                    .setPcmEncoding(C.ENCODING_PCM_24BIT)
                    .setAverageBitrate(dopRate * chCount * 24)
                    .build()
            )
        } else {
            dopPacker = null
            val dec = DsdToPcmDecimator(
                dsdSampleRateHz = sr,
                channelCount = chCount,
                lsbFirst = lsbFirst,
                quality = qualityProvider(),
                targetPcmRate = targetRateProvider()
            )
            decimator = dec
            val maxSamplesPerBlock = (blockSize / dec.bytesPerOutputSample).coerceAtLeast(1)
            channelPcmBuffers = Array(chCount) { FloatArray(maxSamplesPerBlock) }
            pcmByteArray = ParsableByteArray(maxSamplesPerBlock * chCount * 4)

            val pcmSampleRate = dec.outputSampleRateHz
            trackOutput.format(
                Format.Builder()
                    .setSampleMimeType(MimeTypes.AUDIO_RAW)
                    .setChannelCount(chCount)
                    .setSampleRate(pcmSampleRate)
                    .setPcmEncoding(C.ENCODING_PCM_FLOAT)
                    .setAverageBitrate(pcmSampleRate * chCount * 32)
                    .build()
            )
        }
        extractorOutput.endTracks()
        extractorOutput.seekMap(DsfSeekMap())

        bytesReadFromData = 0L
        dsdSamplesEmitted = 0L
        currentPtsUs = 0L
        headerParsed = true
    }

    private inner class DsfSeekMap : SeekMap {
        override fun isSeekable(): Boolean = audioDataBytes >= frameBytes.toLong() && frameBytes > 0

        override fun getDurationUs(): Long = this@DsfExtractor.durationUs

        override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
            if (!isSeekable || durationUs <= 0L) {
                return SeekMap.SeekPoints(SeekPoint(0L, dataStartPosition))
            }
            val totalBlocks = (audioDataBytes / frameBytes.toLong()).coerceAtLeast(1L)
            val clampedTimeUs = timeUs.coerceIn(0L, durationUs)
            val targetDsdSample = (clampedTimeUs * sampleRateHz.toLong()) / 1_000_000L
            val blockIndex = (targetDsdSample / samplesPerBlock).coerceIn(0L, totalBlocks - 1L)
            val blockTimeUs = (blockIndex * samplesPerBlock * 1_000_000L) / sampleRateHz.toLong()
            val seekPos = dataStartPosition + blockIndex * frameBytes.toLong()
            return SeekMap.SeekPoints(SeekPoint(blockTimeUs, seekPos))
        }
    }

    companion object {
        private const val DSD_CHUNK_SIZE = 28L
        private const val FMT_CHUNK_SIZE = 52L
        private const val MAX_FMT_CHUNK_SIZE = 1024L * 1024L
        private const val MIN_DSD_SAMPLE_RATE_HZ = 64
        private const val MAX_DSD_SAMPLE_RATE_HZ = 100_000_000
        private const val MAX_BLOCK_SIZE_BYTES = 4 * 1024 * 1024
        private const val MAX_FRAME_BYTES = 16 * 1024 * 1024L

        private fun matchesFourCc(buf: ByteArray, offset: Int, tag: String): Boolean {
            if (offset + 4 > buf.size) return false
            return buf[offset] == tag[0].code.toByte() &&
                buf[offset + 1] == tag[1].code.toByte() &&
                buf[offset + 2] == tag[2].code.toByte() &&
                buf[offset + 3] == tag[3].code.toByte()
        }

        private fun readLittleEndianInt(buf: ByteArray, offset: Int): Int {
            return (buf[offset].toInt() and 0xFF) or
                ((buf[offset + 1].toInt() and 0xFF) shl 8) or
                ((buf[offset + 2].toInt() and 0xFF) shl 16) or
                ((buf[offset + 3].toInt() and 0xFF) shl 24)
        }

        private fun readLittleEndianLong(buf: ByteArray, offset: Int): Long {
            var value = 0L
            for (i in 0 until 8) {
                value = value or ((buf[offset + i].toLong() and 0xFFL) shl (i * 8))
            }
            return value
        }
    }
}
