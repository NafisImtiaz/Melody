package com.melody.app.audio

/**
 * Pure-Kotlin parser for USB Audio Class 2.0 (UAC 2.0) Feature Unit descriptors
 * from `UsbDeviceConnection.rawDescriptors`.
 */
data class Uac2FeatureUnit(
    val acInterfaceNumber: Int,
    val unitId: Int,
    val sourceId: Int,
    val hasMasterVolume: Boolean,
    val hasChannelVolume: Boolean,
    val hasMasterMute: Boolean,
    val isOutputPath: Boolean = false
) {
    val isWritableVolume: Boolean
        get() = hasMasterVolume || hasChannelVolume
}

object Uac2FeatureUnitParser {

    private const val USB_DESC_INTERFACE = 0x04
    private const val USB_DESC_CS_INTERFACE = 0x24
    private const val USB_CLASS_AUDIO = 0x01
    private const val USB_SUBCLASS_AUDIO_CONTROL = 0x01

    private const val AC_HEADER = 0x01
    private const val AC_INPUT_TERMINAL = 0x02
    private const val AC_OUTPUT_TERMINAL = 0x03
    private const val AC_MIXER_UNIT = 0x04
    private const val AC_SELECTOR_UNIT = 0x05
    private const val AC_FEATURE_UNIT = 0x06
    private const val AC_CLOCK_SELECTOR = 0x0B

    private data class ParsedOutputTerminal(
        val acInterfaceNumber: Int,
        val terminalType: Int,
        val sourceId: Int
    )

    private data class UnitLinks(
        val acInterfaceNumber: Int,
        val unitId: Int,
        val sourceIds: List<Int>
    )

    fun parseFeatureUnits(raw: ByteArray): List<Uac2FeatureUnit> {
        if (raw.size < 4) return emptyList()

        val rawUnits = mutableListOf<Uac2FeatureUnit>()
        val outputTerminals = mutableListOf<ParsedOutputTerminal>()
        val links = mutableListOf<UnitLinks>()

        var currentAcInterface = -1
        var inAudioControlInterface = false
        var isUac2 = false
        var offset = 0

        while (offset + 2 <= raw.size) {
            val length = raw[offset].toInt() and 0xFF
            val type = raw[offset + 1].toInt() and 0xFF
            if (length < 2 || offset + length > raw.size) break

            when (type) {
                USB_DESC_INTERFACE -> {
                    if (length >= 9) {
                        val ifaceNum = raw[offset + 2].toInt() and 0xFF
                        val ifaceClass = raw[offset + 5].toInt() and 0xFF
                        val ifaceSubClass = raw[offset + 6].toInt() and 0xFF
                        inAudioControlInterface =
                            (ifaceClass == USB_CLASS_AUDIO && ifaceSubClass == USB_SUBCLASS_AUDIO_CONTROL)
                        if (inAudioControlInterface) {
                            currentAcInterface = ifaceNum
                            isUac2 = false
                        }
                    }
                }

                USB_DESC_CS_INTERFACE -> {
                    if (inAudioControlInterface && length >= 3) {
                        val subtype = raw[offset + 2].toInt() and 0xFF
                        when (subtype) {
                            AC_HEADER -> {
                                if (length >= 5) {
                                    val bcdAdc = leUint16(raw, offset + 3)
                                    isUac2 = bcdAdc >= 0x0200
                                }
                            }

                            AC_OUTPUT_TERMINAL -> {
                                if (isUac2 && length >= 8) {
                                    val terminalType = leUint16(raw, offset + 4)
                                    val sourceId = raw[offset + 7].toInt() and 0xFF
                                    outputTerminals += ParsedOutputTerminal(
                                        acInterfaceNumber = currentAcInterface,
                                        terminalType = terminalType,
                                        sourceId = sourceId
                                    )
                                }
                            }

                            AC_MIXER_UNIT -> {
                                if (isUac2 && length >= 6) {
                                    val unitId = raw[offset + 3].toInt() and 0xFF
                                    val numInputs = raw[offset + 4].toInt() and 0xFF
                                    if (offset + 5 + numInputs <= offset + length) {
                                        val srcs = (0 until numInputs).map { idx ->
                                            raw[offset + 5 + idx].toInt() and 0xFF
                                        }
                                        links += UnitLinks(currentAcInterface, unitId, srcs)
                                    }
                                }
                            }

                            AC_SELECTOR_UNIT -> {
                                if (isUac2 && length >= 6) {
                                    val unitId = raw[offset + 3].toInt() and 0xFF
                                    val numInputs = raw[offset + 4].toInt() and 0xFF
                                    if (offset + 5 + numInputs <= offset + length) {
                                        val srcs = (0 until numInputs).map { idx ->
                                            raw[offset + 5 + idx].toInt() and 0xFF
                                        }
                                        links += UnitLinks(currentAcInterface, unitId, srcs)
                                    }
                                }
                            }

                            AC_FEATURE_UNIT -> {
                                // UAC 2.0 Feature Unit:
                                // 0: bLength, 1: bDescriptorType (0x24), 2: bDescriptorSubtype (0x06),
                                // 3: bUnitID, 4: bSourceID, 5..: bmaControls(0..N) (4 bytes each), last: iFeature
                                if (isUac2 && length >= 10) {
                                    val unitId = raw[offset + 3].toInt() and 0xFF
                                    val sourceId = raw[offset + 4].toInt() and 0xFF
                                    val masterCtrl = leInt32(raw, offset + 5)
                                    val hasMasterMute = (masterCtrl and 0x03) == 0b11
                                    val hasMasterVolume = ((masterCtrl ushr 2) and 0x03) == 0b11

                                    // Channel 1 and Channel 2 controls start at offset + 9 and offset + 13
                                    val hasChannelVolume = if (length >= 18) {
                                        val ch1Ctrl = leInt32(raw, offset + 9)
                                        val ch2Ctrl = leInt32(raw, offset + 13)
                                        ((ch1Ctrl ushr 2) and 0x03) == 0b11 &&
                                            ((ch2Ctrl ushr 2) and 0x03) == 0b11
                                    } else {
                                        false
                                    }

                                    rawUnits += Uac2FeatureUnit(
                                        acInterfaceNumber = currentAcInterface,
                                        unitId = unitId,
                                        sourceId = sourceId,
                                        hasMasterVolume = hasMasterVolume,
                                        hasChannelVolume = hasChannelVolume,
                                        hasMasterMute = hasMasterMute
                                    )
                                    links += UnitLinks(currentAcInterface, unitId, listOf(sourceId))
                                }
                            }

                            AC_INPUT_TERMINAL, AC_CLOCK_SELECTOR -> Unit
                        }
                    }
                }
            }

            offset += length
        }

        if (rawUnits.isEmpty()) return emptyList()

        // Mark Feature Units reachable backwards from speaker/headphone Output Terminals (0x0301..0x0307)
        val outputPathUnitKeys = mutableSetOf<Pair<Int, Int>>()
        val linkMap = links.associateBy { it.acInterfaceNumber to it.unitId }

        for (out in outputTerminals) {
            if (out.terminalType in 0x0301..0x0307) {
                val queue = ArrayDeque<Int>()
                val visited = mutableSetOf<Int>()
                queue.add(out.sourceId)
                while (queue.isNotEmpty()) {
                    val id = queue.removeFirst()
                    if (!visited.add(id)) continue
                    outputPathUnitKeys += (out.acInterfaceNumber to id)
                    val upstream = linkMap[out.acInterfaceNumber to id]?.sourceIds.orEmpty()
                    for (src in upstream) {
                        if (src !in visited) queue.add(src)
                    }
                }
            }
        }

        return rawUnits.map { unit ->
            unit.copy(isOutputPath = (unit.acInterfaceNumber to unit.unitId) in outputPathUnitKeys)
        }
    }

    fun selectBestOutputFeatureUnit(raw: ByteArray): Uac2FeatureUnit? {
        val units = parseFeatureUnits(raw).filter { it.isWritableVolume }
        if (units.isEmpty()) return null
        return units.firstOrNull { it.isOutputPath && it.hasMasterVolume }
            ?: units.firstOrNull { it.isOutputPath }
            ?: units.firstOrNull { it.hasMasterVolume }
            ?: units.first()
    }

    private fun leUint16(raw: ByteArray, offset: Int): Int {
        return (raw[offset].toInt() and 0xFF) or ((raw[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun leInt32(raw: ByteArray, offset: Int): Int {
        return (raw[offset].toInt() and 0xFF) or
            ((raw[offset + 1].toInt() and 0xFF) shl 8) or
            ((raw[offset + 2].toInt() and 0xFF) shl 16) or
            ((raw[offset + 3].toInt() and 0xFF) shl 24)
    }
}
