package com.melody.app.audio

import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.EOFException
import kotlin.math.abs

@UnstableApi
class DsfExtractorTest {

    @Test
    fun decimator_selectsExpectedRatiosForStandardAndFallbackRates() {
        assertThat(DsdToPcmDecimator.selectDecimationRatio(2_822_400)).isEqualTo(32)
        assertThat(DsdToPcmDecimator.selectDecimationRatio(5_644_800)).isEqualTo(64)
        assertThat(DsdToPcmDecimator.selectDecimationRatio(11_289_600)).isEqualTo(64)
        assertThat(DsdToPcmDecimator.selectDecimationRatio(22_579_200)).isEqualTo(128)

        val dsd64 = DsdToPcmDecimator(2_822_400, 2, lsbFirst = true)
        assertThat(dsd64.outputSampleRateHz).isEqualTo(88_200)
        assertThat(dsd64.bytesPerOutputSample).isEqualTo(4)

        val dsd128 = DsdToPcmDecimator(5_644_800, 2, lsbFirst = true)
        assertThat(dsd128.outputSampleRateHz).isEqualTo(88_200)
        assertThat(dsd128.bytesPerOutputSample).isEqualTo(8)

        val dsd256Default = DsdToPcmDecimator(11_289_600, 2, lsbFirst = true)
        assertThat(dsd256Default.outputSampleRateHz).isEqualTo(88_200)

        val dsd256HighRate = DsdToPcmDecimator(
            11_289_600,
            2,
            lsbFirst = true,
            targetPcmRate = DsdTargetPcmRate.RATE_176400
        )
        assertThat(dsd256HighRate.outputSampleRateHz).isEqualTo(176_400)

        val dsd512HighRate = DsdToPcmDecimator(
            22_579_200,
            2,
            lsbFirst = true,
            targetPcmRate = DsdTargetPcmRate.RATE_176400
        )
        assertThat(dsd512HighRate.outputSampleRateHz).isEqualTo(176_400)
    }

    @Test
    fun sniff_acceptsValidDsfAndRejectsNonDsfOrInvalidChunkSize() {
        val extractor = DsfExtractor()
        val validDsf = buildSyntheticDsf(blockCount = 1, validSamplesPerChannel = 4096L * 8L)
        assertThat(extractor.sniff(ByteArrayExtractorInput(validDsf))).isTrue()

        val notDsf = "RIFF\u0024\u0000\u0000\u0000WAVEfmt ".toByteArray(Charsets.ISO_8859_1)
        assertThat(extractor.sniff(ByteArrayExtractorInput(notDsf))).isFalse()

        val badChunkSize = validDsf.copyOf()
        badChunkSize[4] = 99
        assertThat(extractor.sniff(ByteArrayExtractorInput(badChunkSize))).isFalse()

        assertThat(extractor.sniff(ByteArrayExtractorInput(ByteArray(4)))).isFalse()
    }

    @Test
    fun read_decodesStereoDsd64ToFloatPcmTrimsPaddingAndStopsBeforeId3() {
        // 2 blocks of 4096 bytes/channel; second block only has 2048 valid bytes (half-block) to test trimming
        val validSamples = (4096L + 2048L) * 8L
        val dsfBytes = buildSyntheticDsf(blockCount = 2, validSamplesPerChannel = validSamples)

        val extractor = DsfExtractor()
        val output = RecordingExtractorOutput()
        extractor.init(output)

        val input = ByteArrayExtractorInput(dsfBytes)
        val posHolder = PositionHolder()

        assertThat(extractor.read(input, posHolder)).isEqualTo(Extractor.RESULT_CONTINUE)
        assertThat(extractor.read(input, posHolder)).isEqualTo(Extractor.RESULT_CONTINUE)
        assertThat(extractor.read(input, posHolder)).isEqualTo(Extractor.RESULT_END_OF_INPUT)

        val format = output.track.format!!
        assertThat(format.sampleMimeType).isEqualTo(MimeTypes.AUDIO_RAW)
        assertThat(format.channelCount).isEqualTo(2)
        assertThat(format.sampleRate).isEqualTo(88_200)
        assertThat(format.pcmEncoding).isEqualTo(C.ENCODING_PCM_FLOAT)

        val seekMap = output.seekMap!!
        assertThat(seekMap.isSeekable).isTrue()
        assertThat(seekMap.durationUs).isEqualTo((validSamples * 1_000_000L) / 2_822_400L)

        // Expected total PCM samples per channel: (4096 / 4) + (2048 / 4) = 1024 + 512 = 1536
        // Total stereo float bytes = 1536 * 2 * 4 = 12288
        assertThat(output.track.chunks.size).isEqualTo(2)
        val block0Floats = decodeLittleEndianFloats(output.track.chunks[0].data)
        val block1Floats = decodeLittleEndianFloats(output.track.chunks[1].data)
        assertThat(block0Floats.size).isEqualTo(1024 * 2)
        assertThat(block1Floats.size).isEqualTo(512 * 2)

        // Block 0 is 0x69 silence -> decoded floats should be near 0.0f and finite
        for (sample in block0Floats) {
            assertThat(sample.isFinite()).isTrue()
            assertThat(abs(sample)).isLessThan(0.02f)
        }

        // Block 1 has modulated signal -> finite, bounded in [-1, 1], with non-zero energy
        var maxAbs = 0f
        for (sample in block1Floats) {
            assertThat(sample.isFinite()).isTrue()
            assertThat(sample).isAtLeast(-1.0f)
            assertThat(sample).isAtMost(1.0f)
            maxAbs = maxOf(maxAbs, abs(sample))
        }
        assertThat(maxAbs).isGreaterThan(0.05f)
    }

    @Test
    fun seek_movesToBlockBoundaryAndResetsDecimatorCleanly() {
        val validSamples = 2L * 4096L * 8L
        val dsfBytes = buildSyntheticDsf(blockCount = 2, validSamplesPerChannel = validSamples)

        val extractor = DsfExtractor()
        val output = RecordingExtractorOutput()
        extractor.init(output)

        val input = ByteArrayExtractorInput(dsfBytes)
        val posHolder = PositionHolder()
        assertThat(extractor.read(input, posHolder)).isEqualTo(Extractor.RESULT_CONTINUE)

        val seekMap = output.seekMap!!
        val targetUs = seekMap.durationUs / 2L + 1000L
        val seekPoint = seekMap.getSeekPoints(targetUs).first
        assertThat(seekPoint.position).isEqualTo(92L + 4096L * 2L)

        input.setPosition(seekPoint.position)
        extractor.seek(seekPoint.position, seekPoint.timeUs)

        output.track.chunks.clear()
        assertThat(extractor.read(input, posHolder)).isEqualTo(Extractor.RESULT_CONTINUE)
        assertThat(extractor.read(input, posHolder)).isEqualTo(Extractor.RESULT_END_OF_INPUT)

        assertThat(output.track.chunks.size).isEqualTo(1)
        assertThat(output.track.chunks[0].timeUs).isEqualTo(seekPoint.timeUs)
        val floats = decodeLittleEndianFloats(output.track.chunks[0].data)
        assertThat(floats.size).isEqualTo(1024 * 2)
        for (s in floats) {
            assertThat(s.isFinite()).isTrue()
            assertThat(s).isAtLeast(-1.0f)
            assertThat(s).isAtMost(1.0f)
        }
    }

    @Test
    fun decimator_supportsStandard64TapAndTarget176400Rate() {
        val dec = DsdToPcmDecimator(
            dsdSampleRateHz = 2_822_400,
            channelCount = 2,
            lsbFirst = true,
            quality = DsdConversionQuality.STANDARD,
            targetPcmRate = DsdTargetPcmRate.RATE_176400
        )
        assertThat(dec.decimationRatio).isEqualTo(16)
        assertThat(dec.outputSampleRateHz).isEqualTo(176_400)
        assertThat(dec.bytesPerOutputSample).isEqualTo(2)

        val silence = ByteArray(1024) { 0x69.toByte() }
        val pcm = FloatArray(512)
        val written = dec.decimateChannel(0, silence, 0, silence.size, pcm)
        assertThat(written).isEqualTo(512)
        for (sample in pcm) {
            assertThat(sample.isFinite()).isTrue()
            assertThat(abs(sample)).isLessThan(0.02f)
        }
    }

    @Test
    fun dopPacker_alternatesMarkersAndReversesLsbFirstBits() {
        val packer = DsdDopPacker(lsbFirst = true)
        // Channel 0: [0x80, 0x01], Channel 1: [0x0F, 0xF0] -> bit reversed: Ch0=[0x01, 0x80], Ch1=[0xF0, 0x0F]
        val buf = byteArrayOf(
            0x80.toByte(), 0x01.toByte(), 0x80.toByte(), 0x01.toByte(),
            0x0F.toByte(), 0xF0.toByte(), 0x0F.toByte(), 0xF0.toByte()
        )
        val out = ByteArray(24)
        val written = packer.packInterleaved24Bit(
            channelBuffer = buf,
            channelOffsets = intArrayOf(0, 4),
            bytesPerChannel = 4,
            channelCount = 2,
            outBytes = out
        )
        assertThat(written).isEqualTo(12)
        // Frame 0: marker 0x05, Ch0=[0x80, 0x01, 0x05], Ch1=[0x0F, 0xF0, 0x05]
        assertThat(out[0]).isEqualTo(0x80.toByte())
        assertThat(out[1]).isEqualTo(0x01.toByte())
        assertThat(out[2]).isEqualTo(DsdDopPacker.MARKER_05)
        assertThat(out[3]).isEqualTo(0x0F.toByte())
        assertThat(out[4]).isEqualTo(0xF0.toByte())
        assertThat(out[5]).isEqualTo(DsdDopPacker.MARKER_05)
        // Frame 1: marker 0xFA
        assertThat(out[8]).isEqualTo(DsdDopPacker.MARKER_FA)
        assertThat(out[11]).isEqualTo(DsdDopPacker.MARKER_FA)
    }

    @Test
    fun dsfExtractor_dopModeEmits24Bit176400HzWithAlternatingMarkers() {
        val validSamples = 4096L * 8L
        val dsfBytes = buildSyntheticDsf(blockCount = 1, validSamplesPerChannel = validSamples)
        var dopActive = false
        val extractor = DsfExtractor(
            dopActivator = { rate -> rate == 176_400 },
            onDopStateChanged = { dopActive = it }
        )
        val output = RecordingExtractorOutput()
        extractor.init(output)

        val input = ByteArrayExtractorInput(dsfBytes)
        val posHolder = PositionHolder()
        assertThat(extractor.read(input, posHolder)).isEqualTo(Extractor.RESULT_CONTINUE)
        assertThat(extractor.read(input, posHolder)).isEqualTo(Extractor.RESULT_END_OF_INPUT)

        assertThat(dopActive).isTrue()
        val format = output.track.format!!
        assertThat(format.pcmEncoding).isEqualTo(C.ENCODING_PCM_24BIT)
        assertThat(format.sampleRate).isEqualTo(176_400)
        assertThat(format.channelCount).isEqualTo(2)

        val dopBytes = output.track.chunks[0].data
        // 4096 bytes / 2 bytes per DoP frame = 2048 frames * 2 ch * 3 bytes = 12288 bytes
        assertThat(dopBytes.size).isEqualTo(12_288)
        assertThat(dopBytes[2]).isEqualTo(DsdDopPacker.MARKER_05)
        assertThat(dopBytes[5]).isEqualTo(DsdDopPacker.MARKER_05)
        assertThat(dopBytes[8]).isEqualTo(DsdDopPacker.MARKER_FA)
        assertThat(dopBytes[11]).isEqualTo(DsdDopPacker.MARKER_FA)

        extractor.release()
        assertThat(dopActive).isFalse()
    }

    @Test
    fun dffExtractor_sniffsDecodesAndSeeksStereoDsd64() {
        val dffBytes = buildSyntheticDff(bytesPerChannel = 8192)
        val extractor = DffExtractor()
        assertThat(extractor.sniff(ByteArrayExtractorInput(dffBytes))).isTrue()
        assertThat(extractor.sniff(ByteArrayExtractorInput(buildSyntheticDsf(1, 4096L * 8L)))).isFalse()

        val output = RecordingExtractorOutput()
        extractor.init(output)
        val input = ByteArrayExtractorInput(dffBytes)
        val posHolder = PositionHolder()

        assertThat(extractor.read(input, posHolder)).isEqualTo(Extractor.RESULT_CONTINUE)
        assertThat(extractor.read(input, posHolder)).isEqualTo(Extractor.RESULT_CONTINUE)
        assertThat(extractor.read(input, posHolder)).isEqualTo(Extractor.RESULT_END_OF_INPUT)

        val format = output.track.format!!
        assertThat(format.sampleMimeType).isEqualTo(MimeTypes.AUDIO_RAW)
        assertThat(format.channelCount).isEqualTo(2)
        assertThat(format.sampleRate).isEqualTo(88_200)
        assertThat(format.pcmEncoding).isEqualTo(C.ENCODING_PCM_FLOAT)

        val seekMap = output.seekMap!!
        assertThat(seekMap.isSeekable).isTrue()
        val seekPoint = seekMap.getSeekPoints(seekMap.durationUs / 2L).first
        input.setPosition(seekPoint.position)
        extractor.seek(seekPoint.position, seekPoint.timeUs)

        output.track.chunks.clear()
        assertThat(extractor.read(input, posHolder)).isEqualTo(Extractor.RESULT_CONTINUE)
        assertThat(output.track.chunks).isNotEmpty()
        for (s in decodeLittleEndianFloats(output.track.chunks[0].data)) {
            assertThat(s.isFinite()).isTrue()
            assertThat(s).isAtLeast(-1.0f)
            assertThat(s).isAtMost(1.0f)
        }
    }

    @Test
    fun read_supportsExtendedFmtChunkSizeGreaterThan52() {
        val blockSize = 4096
        val channels = 2
        val sampleRate = 2_822_400
        val extraFmtBytes = 12 // fmtChunkSize = 64 instead of 52
        val validSamples = blockSize.toLong() * 8L
        val audioBytes = channels * blockSize
        val headerSize = 28L + (52L + extraFmtBytes) + 12L

        val out = ByteArrayOutputStream()
        // DSD chunk (28 bytes)
        out.write("DSD ".toByteArray(Charsets.US_ASCII))
        writeLeLong(out, 28L)
        writeLeLong(out, headerSize + audioBytes)
        writeLeLong(out, 0L) // no metadata chunk

        // fmt chunk (64 bytes)
        out.write("fmt ".toByteArray(Charsets.US_ASCII))
        writeLeLong(out, 52L + extraFmtBytes)
        writeLeInt(out, 1)
        writeLeInt(out, 0)
        writeLeInt(out, 2)
        writeLeInt(out, channels)
        writeLeInt(out, sampleRate)
        writeLeInt(out, 1)
        writeLeLong(out, validSamples)
        writeLeInt(out, blockSize)
        writeLeInt(out, 0)
        out.write(ByteArray(extraFmtBytes) { 0x5A }) // vendor extension bytes

        // data chunk
        out.write("data".toByteArray(Charsets.US_ASCII))
        writeLeLong(out, 12L + audioBytes)
        out.write(ByteArray(audioBytes) { 0x69 })

        val extractor = DsfExtractor()
        val output = RecordingExtractorOutput()
        extractor.init(output)
        val input = ByteArrayExtractorInput(out.toByteArray())
        val posHolder = PositionHolder()

        assertThat(extractor.read(input, posHolder)).isEqualTo(Extractor.RESULT_CONTINUE)
        assertThat(extractor.read(input, posHolder)).isEqualTo(Extractor.RESULT_END_OF_INPUT)
        assertThat(output.track.chunks).hasSize(1)
        assertThat(output.seekMap!!.getSeekPoints(0L).first.position).isEqualTo(headerSize)
    }

    @Test
    fun read_clampsOversizedDataChunkToMetadataOffsetAndDecodesUnpaddedFinalBlock() {
        val blockSize = 4096
        val channels = 2
        val sampleRate = 2_822_400
        val partialPerCh = 1024 // unpadded final partial block (less than 4096)
        val actualAudioBytes = channels * blockSize + channels * partialPerCh
        val validSamples = (blockSize + partialPerCh).toLong() * 8L
        val id3Chunk = "ID3\u0003\u0000\u0000\u0000\u0000\u0000\u0000TAGDATA".toByteArray(Charsets.ISO_8859_1)
        val headerSize = 92L
        val metadataOffset = headerSize + actualAudioBytes.toLong()

        val out = ByteArrayOutputStream()
        out.write("DSD ".toByteArray(Charsets.US_ASCII))
        writeLeLong(out, 28L)
        writeLeLong(out, metadataOffset + id3Chunk.size)
        writeLeLong(out, metadataOffset)

        out.write("fmt ".toByteArray(Charsets.US_ASCII))
        writeLeLong(out, 52L)
        writeLeInt(out, 1)
        writeLeInt(out, 0)
        writeLeInt(out, 2)
        writeLeInt(out, channels)
        writeLeInt(out, sampleRate)
        writeLeInt(out, 1)
        writeLeLong(out, validSamples)
        writeLeInt(out, blockSize)
        writeLeInt(out, 0)

        // Malformed oversized dataChunkSize that would bleed into ID3 unless clamped to metadataOffset
        out.write("data".toByteArray(Charsets.US_ASCII))
        writeLeLong(out, 12L + actualAudioBytes.toLong() + id3Chunk.size.toLong() + 1024L)
        // Full block 0 (silence)
        out.write(ByteArray(channels * blockSize) { 0x69 })
        // Partial unpadded final block (1024 bytes ch0 + 1024 bytes ch1)
        out.write(ByteArray(channels * partialPerCh) { idx -> if ((idx / 8) % 2 == 0) 0xFF.toByte() else 0x00.toByte() })
        // Trailing ID3
        out.write(id3Chunk)

        val extractor = DsfExtractor()
        val output = RecordingExtractorOutput()
        extractor.init(output)
        val input = ByteArrayExtractorInput(out.toByteArray())
        val posHolder = PositionHolder()

        assertThat(extractor.read(input, posHolder)).isEqualTo(Extractor.RESULT_CONTINUE)
        assertThat(extractor.read(input, posHolder)).isEqualTo(Extractor.RESULT_CONTINUE)
        assertThat(extractor.read(input, posHolder)).isEqualTo(Extractor.RESULT_END_OF_INPUT)
        // Must have stopped right at metadataOffset without reading ID3
        assertThat(input.position).isEqualTo(metadataOffset)
        assertThat(output.track.chunks).hasSize(2)
        // Partial block decoded 1024 / 4 = 256 samples/ch * 2 ch = 512 floats
        val partialFloats = decodeLittleEndianFloats(output.track.chunks[1].data)
        assertThat(partialFloats.size).isEqualTo(256 * 2)
    }

    private fun buildSyntheticDsf(blockCount: Int, validSamplesPerChannel: Long): ByteArray {
        val blockSize = 4096
        val channels = 2
        val sampleRate = 2_822_400
        val audioBytes = blockCount * channels * blockSize
        val id3Chunk = "ID3\u0003\u0000\u0000\u0000\u0000\u0000\u0000".toByteArray(Charsets.ISO_8859_1)
        val metadataOffset = 92L + audioBytes.toLong()
        val totalFileSize = metadataOffset + id3Chunk.size

        val out = ByteArrayOutputStream()
        // 1. DSD chunk (28 bytes)
        out.write("DSD ".toByteArray(Charsets.US_ASCII))
        writeLeLong(out, 28L)
        writeLeLong(out, totalFileSize)
        writeLeLong(out, metadataOffset)

        // 2. fmt chunk (52 bytes)
        out.write("fmt ".toByteArray(Charsets.US_ASCII))
        writeLeLong(out, 52L)
        writeLeInt(out, 1) // formatVersion
        writeLeInt(out, 0) // formatId = DSD raw
        writeLeInt(out, 2) // channelType = stereo
        writeLeInt(out, channels)
        writeLeInt(out, sampleRate)
        writeLeInt(out, 1) // bitsPerSample = 1 (LSB first)
        writeLeLong(out, validSamplesPerChannel)
        writeLeInt(out, blockSize)
        writeLeInt(out, 0) // reserved

        // 3. data chunk (12-byte header + audioBytes)
        out.write("data".toByteArray(Charsets.US_ASCII))
        writeLeLong(out, 12L + audioBytes.toLong())

        for (b in 0 until blockCount) {
            for (ch in 0 until channels) {
                val block = ByteArray(blockSize)
                if (b == 0) {
                    // DSD silence pattern 0x69 / 0x96 alternating
                    for (i in block.indices) {
                        block[i] = if (i % 2 == 0) 0x69.toByte() else 0x96.toByte()
                    }
                } else {
                    // Low-frequency square-ish DSD modulation: alternating runs of 0xFF and 0x00 every 8 bytes (~22 kHz)
                    for (i in block.indices) {
                        block[i] = if ((i / 8) % 2 == 0) 0xFF.toByte() else 0x00.toByte()
                    }
                }
                out.write(block)
            }
        }

        // Trailing ID3 chunk (must never be read as audio)
        out.write(id3Chunk)
        return out.toByteArray()
    }

    private fun writeLeInt(out: ByteArrayOutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 24) and 0xFF)
    }

    private fun writeLeLong(out: ByteArrayOutputStream, value: Long) {
        for (i in 0 until 8) {
            out.write(((value ushr (i * 8)) and 0xFFL).toInt())
        }
    }

    private fun buildSyntheticDff(bytesPerChannel: Int): ByteArray {
        val channels = 2
        val sampleRate = 2_822_400
        val dsdPayloadBytes = bytesPerChannel * channels

        val prop = ByteArrayOutputStream().apply {
            write("SND ".toByteArray(Charsets.US_ASCII))
            // FS chunk (16 bytes total)
            write("FS  ".toByteArray(Charsets.US_ASCII))
            writeBeLong(this, 4L)
            writeBeInt(this, sampleRate)
            // CHNL chunk (2 bytes channelCount + 2*4 char IDs = 10 bytes)
            write("CHNL".toByteArray(Charsets.US_ASCII))
            writeBeLong(this, 10L)
            write((channels ushr 8) and 0xFF)
            write(channels and 0xFF)
            write("SLFT".toByteArray(Charsets.US_ASCII))
            write("SRGT".toByteArray(Charsets.US_ASCII))
            // CMPR chunk (4 bytes "DSD ")
            write("CMPR".toByteArray(Charsets.US_ASCII))
            writeBeLong(this, 4L)
            write("DSD ".toByteArray(Charsets.US_ASCII))
        }.toByteArray()

        val frm8Size = 4L + (12L + prop.size) + (12L + dsdPayloadBytes)
        val out = ByteArrayOutputStream()
        out.write("FRM8".toByteArray(Charsets.US_ASCII))
        writeBeLong(out, frm8Size)
        out.write("DSD ".toByteArray(Charsets.US_ASCII))

        out.write("PROP".toByteArray(Charsets.US_ASCII))
        writeBeLong(out, prop.size.toLong())
        out.write(prop)

        out.write("DSD ".toByteArray(Charsets.US_ASCII))
        writeBeLong(out, dsdPayloadBytes.toLong())
        // Byte-interleaved stereo DSD silence (first half) + modulated signal (second half)
        for (i in 0 until bytesPerChannel) {
            val b = if (i < bytesPerChannel / 2) {
                if (i % 2 == 0) 0x69.toByte() else 0x96.toByte()
            } else {
                if ((i / 8) % 2 == 0) 0xFF.toByte() else 0x00.toByte()
            }
            out.write(b.toInt())
            out.write(b.toInt())
        }
        return out.toByteArray()
    }

    private fun writeBeInt(out: ByteArrayOutputStream, value: Int) {
        out.write((value ushr 24) and 0xFF)
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private fun writeBeLong(out: ByteArrayOutputStream, value: Long) {
        for (i in 7 downTo 0) {
            out.write(((value ushr (i * 8)) and 0xFFL).toInt())
        }
    }

    private fun decodeLittleEndianFloats(bytes: ByteArray): FloatArray {
        val count = bytes.size / 4
        val result = FloatArray(count)
        for (i in 0 until count) {
            val base = i * 4
            val bits = (bytes[base].toInt() and 0xFF) or
                ((bytes[base + 1].toInt() and 0xFF) shl 8) or
                ((bytes[base + 2].toInt() and 0xFF) shl 16) or
                ((bytes[base + 3].toInt() and 0xFF) shl 24)
            result[i] = java.lang.Float.intBitsToFloat(bits)
        }
        return result
    }

    private class ByteArrayExtractorInput(private val data: ByteArray) : ExtractorInput {
        private var pos = 0
        private var peekPos = 0

        fun setPosition(newPos: Long) {
            pos = newPos.toInt().coerceIn(0, data.size)
            peekPos = pos
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            val avail = data.size - pos
            if (avail <= 0) return C.RESULT_END_OF_INPUT
            val toRead = minOf(avail, length)
            System.arraycopy(data, pos, buffer, offset, toRead)
            pos += toRead
            peekPos = pos
            return toRead
        }

        override fun readFully(target: ByteArray, offset: Int, length: Int, allowEndOfInput: Boolean): Boolean {
            if (pos + length > data.size) {
                if (allowEndOfInput) return false
                throw EOFException()
            }
            System.arraycopy(data, pos, target, offset, length)
            pos += length
            peekPos = pos
            return true
        }

        override fun readFully(target: ByteArray, offset: Int, length: Int) {
            readFully(target, offset, length, allowEndOfInput = false)
        }

        override fun skip(length: Int): Int {
            val avail = data.size - pos
            if (avail <= 0) return C.RESULT_END_OF_INPUT
            val toSkip = minOf(avail, length)
            pos += toSkip
            peekPos = pos
            return toSkip
        }

        override fun skipFully(length: Int, allowEndOfInput: Boolean): Boolean {
            if (pos + length > data.size) {
                if (allowEndOfInput) return false
                throw EOFException()
            }
            pos += length
            peekPos = pos
            return true
        }

        override fun skipFully(length: Int) {
            skipFully(length, allowEndOfInput = false)
        }

        override fun peek(target: ByteArray, offset: Int, length: Int): Int {
            val avail = data.size - peekPos
            if (avail <= 0) return C.RESULT_END_OF_INPUT
            val toRead = minOf(avail, length)
            System.arraycopy(data, peekPos, target, offset, toRead)
            peekPos += toRead
            return toRead
        }

        override fun peekFully(target: ByteArray, offset: Int, length: Int, allowEndOfInput: Boolean): Boolean {
            if (peekPos + length > data.size) {
                if (allowEndOfInput) return false
                throw EOFException()
            }
            System.arraycopy(data, peekPos, target, offset, length)
            peekPos += length
            return true
        }

        override fun peekFully(target: ByteArray, offset: Int, length: Int) {
            peekFully(target, offset, length, allowEndOfInput = false)
        }

        override fun advancePeekPosition(length: Int, allowEndOfInput: Boolean): Boolean {
            if (peekPos + length > data.size) {
                if (allowEndOfInput) return false
                throw EOFException()
            }
            peekPos += length
            return true
        }

        override fun advancePeekPosition(length: Int) {
            advancePeekPosition(length, allowEndOfInput = false)
        }

        override fun resetPeekPosition() {
            peekPos = pos
        }

        override fun getPeekPosition(): Long = peekPos.toLong()
        override fun getPosition(): Long = pos.toLong()
        override fun getLength(): Long = data.size.toLong()
        override fun <E : Throwable?> setRetryPosition(position: Long, e: E) {
            if (e != null) throw e
        }
    }

    private data class RecordedChunk(val timeUs: Long, val data: ByteArray)

    private class RecordingTrackOutput : TrackOutput {
        var format: Format? = null
        val chunks = mutableListOf<RecordedChunk>()
        private val pending = ByteArrayOutputStream()

        override fun format(format: Format) {
            this.format = format
        }

        override fun sampleData(
            input: DataReader,
            length: Int,
            allowEndOfInput: Boolean,
            sampleDataPart: Int
        ): Int {
            val buf = ByteArray(length)
            val read = input.read(buf, 0, length)
            if (read > 0) pending.write(buf, 0, read)
            return read
        }

        override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) {
            val buf = ByteArray(length)
            data.readBytes(buf, 0, length)
            pending.write(buf)
        }

        override fun sampleMetadata(
            timeUs: Long,
            flags: Int,
            size: Int,
            offset: Int,
            cryptoData: TrackOutput.CryptoData?
        ) {
            chunks.add(RecordedChunk(timeUs, pending.toByteArray()))
            pending.reset()
        }
    }

    private class RecordingExtractorOutput : ExtractorOutput {
        val track = RecordingTrackOutput()
        var seekMap: SeekMap? = null
        var ended = false

        override fun track(id: Int, type: Int): TrackOutput = track
        override fun endTracks() {
            ended = true
        }
        override fun seekMap(seekMap: SeekMap) {
            this.seekMap = seekMap
        }
    }
}
