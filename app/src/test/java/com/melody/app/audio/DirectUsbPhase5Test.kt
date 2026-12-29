package com.melody.app.audio

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.ByteArrayOutputStream

class DirectUsbPhase5Test {

    @Test
    fun directUsbDopPolicy_rejectsIncompatibleDacsAndAcceptsExact24BitRates() {
        val cx31993Rates = listOf(16_000, 32_000, 44_100, 48_000, 96_000, 192_000, 384_000)

        // CX31993 lacks 176.4 kHz and 352.8 kHz -> MUST reject DoP so it falls back to DSD->PCM
        assertThat(
            DirectUsbDopPolicy.canUseDirectUsbDop(
                dopRateHz = 176_400,
                supportedRatesHz = cx31993Rates,
                bestBitDepth = 32
            )
        ).isFalse()

        // 16-bit DAC cannot carry 24-bit DoP markers even if rate matches -> MUST reject DoP
        assertThat(
            DirectUsbDopPolicy.canUseDirectUsbDop(
                dopRateHz = 176_400,
                supportedRatesHz = listOf(44_100, 88_200, 176_400),
                bestBitDepth = 16
            )
        ).isFalse()

        // Unknown / empty DAC rate table -> fail safe (reject DoP)
        assertThat(
            DirectUsbDopPolicy.canUseDirectUsbDop(
                dopRateHz = 176_400,
                supportedRatesHz = emptyList(),
                bestBitDepth = 24
            )
        ).isFalse()

        // 24-bit / 32-bit DAC with exact 176.4 kHz support -> ALLOW DoP
        assertThat(
            DirectUsbDopPolicy.canUseDirectUsbDop(
                dopRateHz = 176_400,
                supportedRatesHz = listOf(44_100, 48_000, 88_200, 96_000, 176_400, 192_000),
                bestBitDepth = 24
            )
        ).isTrue()
    }

    @Test
    fun usbRouteDisconnectPolicy_ignoresSyntheticClaimDropButFlagsRealUnplug() {
        // Synthetic AudioManager drop right when Direct USB calls claimInterface(force=true),
        // while the physical USB audio output device is still connected -> DO NOT pause/tear down.
        assertThat(
            UsbRouteDisconnectPolicy.shouldTreatAudioRouteDropAsUnplug(
                wasUsbDac = true,
                isUsbDacNow = false,
                isDirectUsbClaimedOrActive = true,
                hasPhysicalUsbAudioOutDevice = true
            )
        ).isFalse()

        // Real physical unplug during Direct USB -> physical device gone -> MUST pause/tear down.
        assertThat(
            UsbRouteDisconnectPolicy.shouldTreatAudioRouteDropAsUnplug(
                wasUsbDac = true,
                isUsbDacNow = false,
                isDirectUsbClaimedOrActive = true,
                hasPhysicalUsbAudioOutDevice = false
            )
        ).isTrue()

        // Real unplug in Android 14+ native bit-perfect (non-Direct USB) -> MUST pause/reset.
        assertThat(
            UsbRouteDisconnectPolicy.shouldTreatAudioRouteDropAsUnplug(
                wasUsbDac = true,
                isUsbDacNow = false,
                isDirectUsbClaimedOrActive = false,
                hasPhysicalUsbAudioOutDevice = false
            )
        ).isTrue()

        // Still connected -> false
        assertThat(
            UsbRouteDisconnectPolicy.shouldTreatAudioRouteDropAsUnplug(
                wasUsbDac = true,
                isUsbDacNow = true,
                isDirectUsbClaimedOrActive = false,
                hasPhysicalUsbAudioOutDevice = true
            )
        ).isFalse()
    }

    @Test
    fun directUsbVolumeController_engagesHardwareUac2OverSharedControlTransportWithoutClosingIt() {
        val uac2Descriptors = buildMinimalUac2OutputFeatureUnitDescriptor(
            acInterface = 0,
            unitId = 5
        )
        var closeCount = 0
        var rangeQueries = 0
        val curWrites = mutableListOf<Pair<Int, ByteArray>>()

        val sharedTransport = object : Uac2ControlTransport {
            override fun rawDescriptors(): ByteArray = uac2Descriptors

            override fun controlTransfer(
                requestType: Int,
                request: Int,
                value: Int,
                index: Int,
                buffer: ByteArray,
                length: Int,
                timeoutMs: Int
            ): Int {
                // UAC2 RANGE query (0xA1, 0x02): return [-60 dB .. 0 dB, step 1 dB]
                if (requestType == 0xA1 && request == 0x02) {
                    rangeQueries++
                    val min256 = (-60 * 256).toShort()
                    val max256 = 0.toShort()
                    val res256 = 256.toShort()
                    buffer[0] = 1
                    buffer[1] = 0
                    buffer[2] = (min256.toInt() and 0xFF).toByte()
                    buffer[3] = ((min256.toInt() ushr 8) and 0xFF).toByte()
                    buffer[4] = (max256.toInt() and 0xFF).toByte()
                    buffer[5] = ((max256.toInt() ushr 8) and 0xFF).toByte()
                    buffer[6] = (res256.toInt() and 0xFF).toByte()
                    buffer[7] = ((res256.toInt() ushr 8) and 0xFF).toByte()
                    return 8
                }
                // UAC2 SET_CUR write (0x21, 0x01)
                if (requestType == 0x21 && request == 0x01) {
                    curWrites += value to buffer.copyOf(length)
                    return length
                }
                return -1
            }

            override fun close() {
                closeCount++
            }
        }

        val controller = DirectUsbVolumeController()
        controller.initializePersistedPercent(50)
        controller.attachWithTransport(sharedTransport)

        val state = controller.state.value
        assertThat(state.mode).isEqualTo(DirectUsbVolumeMode.HARDWARE_UAC2)
        assertThat(state.percent).isEqualTo(50)
        assertThat(state.minDb).isWithin(0.01f).of(-60f)
        assertThat(state.maxDb).isWithin(0.01f).of(0f)
        assertThat(state.currentDb).isWithin(0.1f).of(-30f)
        assertThat(rangeQueries).isEqualTo(1)
        assertThat(curWrites).isNotEmpty()
        assertThat(controller.getDigitalLinearGain(isDopActive = false)).isEqualTo(1.0)

        controller.setVolumePercent(80)
        assertThat(controller.state.value.mode).isEqualTo(DirectUsbVolumeMode.HARDWARE_UAC2)
        assertThat(controller.state.value.percent).isEqualTo(80)
        assertThat(controller.state.value.currentDb).isWithin(0.1f).of(-12f)

        controller.onDeviceDetached()
        assertThat(controller.state.value.mode).isEqualTo(DirectUsbVolumeMode.INACTIVE)
        assertThat(closeCount).isEqualTo(1)
    }

    private fun buildMinimalUac2OutputFeatureUnitDescriptor(
        acInterface: Int,
        unitId: Int
    ): ByteArray {
        val out = ByteArrayOutputStream()
        // Standard Interface Descriptor (9 bytes): AudioControl (class=1, subclass=1, proto=0x20 UAC2)
        out.write(byteArrayOf(9, 0x04, acInterface.toByte(), 0, 0, 1, 1, 0x20, 0))
        // UAC2 AC Header Descriptor (subtype 0x01, bcdADC = 0x0200)
        out.write(byteArrayOf(9, 0x24, 0x01, 0x00, 0x02, 0x01, 0x40, 0x00, 0x00))
        // UAC2 Input Terminal (subtype 0x02, id=1, type=0x0101 USB Streaming)
        out.write(byteArrayOf(17, 0x24, 0x02, 1, 0x01, 0x01, 0, 0, 2, 0, 0, 0, 0, 0, 0, 0, 0))
        // UAC2 Feature Unit (subtype 0x06, id=unitId, bSourceID=1, bmaControls(0) = mute(0x03) + vol(0x0C) = 0x0F)
        out.write(byteArrayOf(18, 0x24, 0x06, unitId.toByte(), 1, 0x0F, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0))
        // UAC2 Output Terminal (subtype 0x03, id=3, type=0x0302 Headphones, bSourceID=unitId)
        out.write(byteArrayOf(12, 0x24, 0x03, 3, 0x02, 0x03, 0, unitId.toByte(), 1, 0, 0, 0))
        return out.toByteArray()
    }
}
