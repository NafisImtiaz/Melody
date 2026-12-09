package com.melody.app.audio

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class Uac2FeatureUnitParserTest {

    private fun interfaceDescriptor(ifaceNum: Int, ifaceClass: Int, subClass: Int): ByteArray =
        byteArrayOf(
            0x09, 0x04,
            ifaceNum.toByte(), 0x00, 0x00,
            ifaceClass.toByte(), subClass.toByte(), 0x20, 0x00
        )

    private fun uacHeader(bcdAdc: Int): ByteArray =
        byteArrayOf(
            0x09, 0x24, 0x01,
            (bcdAdc and 0xFF).toByte(), ((bcdAdc ushr 8) and 0xFF).toByte(),
            0x01, 0x40, 0x00, 0x00
        )

    private fun uac2OutputTerminal(terminalId: Int, terminalType: Int, sourceId: Int): ByteArray =
        byteArrayOf(
            0x0C, 0x24, 0x03,
            terminalId.toByte(),
            (terminalType and 0xFF).toByte(), ((terminalType ushr 8) and 0xFF).toByte(),
            0x00,
            sourceId.toByte(),
            0x01, 0x00, 0x00, 0x00
        )

    private fun uac2FeatureUnit(
        unitId: Int,
        sourceId: Int,
        masterCtrl: Int,
        ch1Ctrl: Int = 0,
        ch2Ctrl: Int = 0
    ): ByteArray = byteArrayOf(
        0x12, 0x24, 0x06,
        unitId.toByte(),
        sourceId.toByte(),
        (masterCtrl and 0xFF).toByte(), ((masterCtrl ushr 8) and 0xFF).toByte(),
        ((masterCtrl ushr 16) and 0xFF).toByte(), ((masterCtrl ushr 24) and 0xFF).toByte(),
        (ch1Ctrl and 0xFF).toByte(), ((ch1Ctrl ushr 8) and 0xFF).toByte(),
        ((ch1Ctrl ushr 16) and 0xFF).toByte(), ((ch1Ctrl ushr 24) and 0xFF).toByte(),
        (ch2Ctrl and 0xFF).toByte(), ((ch2Ctrl ushr 8) and 0xFF).toByte(),
        ((ch2Ctrl ushr 16) and 0xFF).toByte(), ((ch2Ctrl ushr 24) and 0xFF).toByte(),
        0x00
    )

    @Test
    fun parseFeatureUnits_extractsMasterAndChannelVolumeAndMuteBitmasks() {
        val raw = interfaceDescriptor(ifaceNum = 0, ifaceClass = 0x01, subClass = 0x01) +
            uacHeader(0x0200) +
            // Master mute (0b11 at bits 0..1) + Master volume (0b11 at bits 2..3) = 0x0F
            uac2FeatureUnit(unitId = 5, sourceId = 1, masterCtrl = 0x0F, ch1Ctrl = 0x0C, ch2Ctrl = 0x0C) +
            uac2OutputTerminal(terminalId = 3, terminalType = 0x0302, sourceId = 5)

        val units = Uac2FeatureUnitParser.parseFeatureUnits(raw)
        assertThat(units).hasSize(1)
        val fu = units.single()
        assertThat(fu.acInterfaceNumber).isEqualTo(0)
        assertThat(fu.unitId).isEqualTo(5)
        assertThat(fu.sourceId).isEqualTo(1)
        assertThat(fu.hasMasterMute).isTrue()
        assertThat(fu.hasMasterVolume).isTrue()
        assertThat(fu.hasChannelVolume).isTrue()
        assertThat(fu.isOutputPath).isTrue()
    }

    @Test
    fun selectBestOutputFeatureUnit_prefersOutputPathOverMicrophoneInputUnit() {
        val raw = interfaceDescriptor(ifaceNum = 0, ifaceClass = 0x01, subClass = 0x01) +
            uacHeader(0x0200) +
            // Input/microphone Feature Unit (unit 2 -> feeds USB Streaming Output Terminal 0x0101)
            uac2FeatureUnit(unitId = 2, sourceId = 10, masterCtrl = 0x0F) +
            uac2OutputTerminal(terminalId = 11, terminalType = 0x0101, sourceId = 2) +
            // Headphone Output Feature Unit (unit 6 -> feeds Headphones Output Terminal 0x0302)
            uac2FeatureUnit(unitId = 6, sourceId = 12, masterCtrl = 0x00, ch1Ctrl = 0x0C, ch2Ctrl = 0x0C) +
            uac2OutputTerminal(terminalId = 13, terminalType = 0x0302, sourceId = 6)

        val selected = Uac2FeatureUnitParser.selectBestOutputFeatureUnit(raw)
        assertThat(selected).isNotNull()
        assertThat(selected!!.unitId).isEqualTo(6)
        assertThat(selected.isOutputPath).isTrue()
        assertThat(selected.hasChannelVolume).isTrue()
    }

    @Test
    fun parseFeatureUnits_ignoresUac1AndMalformedBytesSafely() {
        val uac1Raw = interfaceDescriptor(ifaceNum = 0, ifaceClass = 0x01, subClass = 0x01) +
            uacHeader(0x0100) +
            uac2FeatureUnit(unitId = 5, sourceId = 1, masterCtrl = 0x0F)
        assertThat(Uac2FeatureUnitParser.parseFeatureUnits(uac1Raw)).isEmpty()

        assertThat(Uac2FeatureUnitParser.parseFeatureUnits(byteArrayOf())).isEmpty()
        assertThat(Uac2FeatureUnitParser.parseFeatureUnits(byteArrayOf(0x00, 0x24, 0x06))).isEmpty()
        assertThat(Uac2FeatureUnitParser.parseFeatureUnits(byteArrayOf(0x50, 0x24, 0x06, 0x01))).isEmpty()
    }
}
