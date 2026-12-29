package com.melody.app.audio

import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbManager
import android.util.Log
import com.decent.usbaudio.UsbAudioDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.pow
import kotlin.math.roundToInt

enum class DirectUsbVolumeMode {
    INACTIVE,
    HARDWARE_UAC2,
    DIGITAL_32BIT
}

data class DirectUsbVolumeState(
    val mode: DirectUsbVolumeMode = DirectUsbVolumeMode.INACTIVE,
    val percent: Int = 35,
    val muted: Boolean = false,
    val currentDb: Float? = null,
    val minDb: Float? = null,
    val maxDb: Float? = null
)

object DirectUsbVolumeMath {
    const val DEFAULT_SAFE_PERCENT = 35
    const val DIGITAL_MIN_DB = -60.0f
    const val DIGITAL_MAX_DB = 0.0f

    fun percentToDb(percent: Int, minDb: Float, maxDb: Float): Float {
        val clamped = percent.coerceIn(0, 100)
        val safeMax = minOf(maxDb, 0.0f)
        val safeMin = minOf(minDb, safeMax)
        if (clamped <= 0) return safeMin
        if (clamped >= 100) return safeMax
        val fraction = clamped / 100.0f
        return safeMin + (safeMax - safeMin) * fraction
    }

    fun dbToLinearGain(db: Float): Double {
        if (db >= 0.0f) return 1.0
        return 10.0.pow(db.toDouble() / 20.0)
    }

    fun percentToDigitalLinearGain(percent: Int, muted: Boolean): Double {
        val clamped = percent.coerceIn(0, 100)
        if (muted || clamped <= 0) return 0.0
        if (clamped >= 100) return 1.0
        val db = percentToDb(clamped, DIGITAL_MIN_DB, DIGITAL_MAX_DB)
        return dbToLinearGain(db)
    }

    fun dbToUac2Raw(db: Float, res256: Int): Short {
        val raw256 = (db * 256.0f).roundToInt()
        val snapped = if (res256 > 1) {
            (raw256 / res256) * res256
        } else {
            raw256
        }
        return snapped.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
}

internal interface Uac2ControlTransport {
    fun rawDescriptors(): ByteArray?
    fun controlTransfer(
        requestType: Int,
        request: Int,
        value: Int,
        index: Int,
        buffer: ByteArray,
        length: Int,
        timeoutMs: Int
    ): Int
    fun close()
}

@Singleton
class DirectUsbVolumeController @Inject constructor() {

    private companion object {
        const val TAG = "DirectUsbVolume"
        const val USB_RECIP_INTERFACE_IN = 0xA1
        const val USB_RECIP_INTERFACE_OUT = 0x21
        const val UAC2_REQ_CUR = 0x01
        const val UAC2_REQ_RANGE = 0x02
        const val FU_MUTE_CONTROL = 0x01
        const val FU_VOLUME_CONTROL = 0x02
        const val TIMEOUT_MS = 300
    }

    private val lock = Any()
    private var transport: Uac2ControlTransport? = null
    private var activeFeatureUnit: Uac2FeatureUnit? = null
    private var hwMinDb: Float = DirectUsbVolumeMath.DIGITAL_MIN_DB
    private var hwMaxDb: Float = DirectUsbVolumeMath.DIGITAL_MAX_DB
    private var hwRes256: Int = 1

    @Volatile
    private var digitalLinearGain: Double = 1.0

    private val _state = MutableStateFlow(
        DirectUsbVolumeState(
            mode = DirectUsbVolumeMode.INACTIVE,
            percent = DirectUsbVolumeMath.DEFAULT_SAFE_PERCENT
        )
    )
    val state: StateFlow<DirectUsbVolumeState> = _state.asStateFlow()

    fun initializePersistedPercent(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        synchronized(lock) {
            val current = _state.value
            _state.value = current.copy(percent = clamped)
            recomputeDigitalGainLocked()
        }
    }

    fun onDeviceAttached(
        device: UsbDevice,
        usbManager: UsbManager,
        sharedUsbAudioDevice: UsbAudioDevice? = null
    ) {
        synchronized(lock) {
            closeConnectionLocked()
            val safePercent = _state.value.percent.coerceIn(0, 100)
            val muted = _state.value.muted

            // Prefer reusing UsbAudioDevice's already-open connection (which holds AudioControl
            // interface 0) so we avoid opening a second competing UsbDeviceConnection (-EBUSY).
            val deviceId = device.deviceId
            val activeTransport: Uac2ControlTransport? =
                if (sharedUsbAudioDevice != null && sharedUsbAudioDevice.getActiveDeviceId() == deviceId) {
                    object : Uac2ControlTransport {
                        override fun rawDescriptors(): ByteArray? =
                            sharedUsbAudioDevice.getActiveRawDescriptors(deviceId)

                        override fun controlTransfer(
                            requestType: Int,
                            request: Int,
                            value: Int,
                            index: Int,
                            buffer: ByteArray,
                            length: Int,
                            timeoutMs: Int
                        ): Int = sharedUsbAudioDevice.controlTransferOnActiveConnection(
                            deviceId = deviceId,
                            requestType = requestType,
                            request = request,
                            value = value,
                            index = index,
                            buffer = buffer,
                            length = length,
                            timeoutMs = timeoutMs
                        )

                        // Never close the shared UsbAudioDevice streaming connection from volume controller.
                        override fun close() = Unit
                    }
                } else if (usbManager.hasPermission(device)) {
                    runCatching { usbManager.openDevice(device) }.getOrNull()?.let { conn ->
                        wrapOwnedConnection(conn)
                    }
                } else {
                    null
                }

            if (activeTransport == null) {
                engageDigitalFallbackLocked(safePercent, muted)
                return
            }

            attachWithTransportLocked(activeTransport, safePercent, muted)
        }
    }

    internal fun attachWithTransport(controlTransport: Uac2ControlTransport) {
        synchronized(lock) {
            closeConnectionLocked()
            val safePercent = _state.value.percent.coerceIn(0, 100)
            val muted = _state.value.muted
            attachWithTransportLocked(controlTransport, safePercent, muted)
        }
    }

    private fun wrapOwnedConnection(conn: UsbDeviceConnection): Uac2ControlTransport =
        object : Uac2ControlTransport {
            override fun rawDescriptors(): ByteArray? = runCatching { conn.rawDescriptors }.getOrNull()
            override fun controlTransfer(
                requestType: Int,
                request: Int,
                value: Int,
                index: Int,
                buffer: ByteArray,
                length: Int,
                timeoutMs: Int
            ): Int = runCatching {
                conn.controlTransfer(requestType, request, value, index, buffer, length, timeoutMs)
            }.getOrDefault(-1)

            override fun close() {
                runCatching { conn.close() }
            }
        }

    private fun attachWithTransportLocked(
        activeTransport: Uac2ControlTransport,
        safePercent: Int,
        muted: Boolean
    ) {
        val raw = runCatching { activeTransport.rawDescriptors() }.getOrNull()
        val fu = if (raw != null) Uac2FeatureUnitParser.selectBestOutputFeatureUnit(raw) else null
        if (fu == null) {
            activeTransport.close()
            engageDigitalFallbackLocked(safePercent, muted)
            return
        }

        val range = queryVolumeRange(activeTransport, fu)
        if (range == null) {
            activeTransport.close()
            engageDigitalFallbackLocked(safePercent, muted)
            return
        }

        val (minDb, maxDb, res256) = range
        transport = activeTransport
        activeFeatureUnit = fu
        hwMinDb = minDb
        hwMaxDb = minOf(maxDb, 0.0f)
        hwRes256 = res256.coerceAtLeast(1)

        val targetDb = DirectUsbVolumeMath.percentToDb(safePercent, hwMinDb, hwMaxDb)
        val hwSuccess = applyHardwareVolumeLocked(targetDb, muted || safePercent == 0)
        if (!hwSuccess) {
            closeConnectionLocked()
            engageDigitalFallbackLocked(safePercent, muted)
            return
        }

        digitalLinearGain = 1.0
        _state.value = DirectUsbVolumeState(
            mode = DirectUsbVolumeMode.HARDWARE_UAC2,
            percent = safePercent,
            muted = muted,
            currentDb = if (muted || safePercent == 0) Float.NEGATIVE_INFINITY else targetDb,
            minDb = hwMinDb,
            maxDb = hwMaxDb
        )
        runCatching {
            Log.i(TAG, "Engaged HARDWARE_UAC2 unit=${fu.unitId} range=[$hwMinDb, $hwMaxDb] dB at $safePercent%")
        }
    }

    fun onDeviceDetached() {
        synchronized(lock) {
            closeConnectionLocked()
            digitalLinearGain = 1.0
            _state.value = _state.value.copy(
                mode = DirectUsbVolumeMode.INACTIVE,
                currentDb = null,
                minDb = null,
                maxDb = null
            )
        }
    }

    fun setVolumePercent(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        synchronized(lock) {
            val current = _state.value
            val nextMuted = if (clamped > 0 && current.muted) false else current.muted
            when (current.mode) {
                DirectUsbVolumeMode.HARDWARE_UAC2 -> {
                    val targetDb = DirectUsbVolumeMath.percentToDb(clamped, hwMinDb, hwMaxDb)
                    val ok = applyHardwareVolumeLocked(targetDb, nextMuted || clamped == 0)
                    if (!ok) {
                        closeConnectionLocked()
                        engageDigitalFallbackLocked(clamped, nextMuted)
                    } else {
                        digitalLinearGain = 1.0
                        _state.value = current.copy(
                            percent = clamped,
                            muted = nextMuted,
                            currentDb = if (nextMuted || clamped == 0) Float.NEGATIVE_INFINITY else targetDb
                        )
                    }
                }

                DirectUsbVolumeMode.DIGITAL_32BIT -> {
                    engageDigitalFallbackLocked(clamped, nextMuted)
                }

                DirectUsbVolumeMode.INACTIVE -> {
                    _state.value = current.copy(percent = clamped, muted = nextMuted)
                }
            }
        }
    }

    fun setMuted(muted: Boolean) {
        synchronized(lock) {
            val current = _state.value
            when (current.mode) {
                DirectUsbVolumeMode.HARDWARE_UAC2 -> {
                    val targetDb = DirectUsbVolumeMath.percentToDb(current.percent, hwMinDb, hwMaxDb)
                    val ok = applyHardwareVolumeLocked(targetDb, muted || current.percent == 0)
                    if (!ok) {
                        closeConnectionLocked()
                        engageDigitalFallbackLocked(current.percent, muted)
                    } else {
                        digitalLinearGain = 1.0
                        _state.value = current.copy(
                            muted = muted,
                            currentDb = if (muted || current.percent == 0) Float.NEGATIVE_INFINITY else targetDb
                        )
                    }
                }

                DirectUsbVolumeMode.DIGITAL_32BIT -> {
                    engageDigitalFallbackLocked(current.percent, muted)
                }

                DirectUsbVolumeMode.INACTIVE -> {
                    _state.value = current.copy(muted = muted)
                }
            }
        }
    }

    fun getDigitalLinearGain(isDopActive: Boolean = false): Double {
        if (isDopActive) return 1.0
        return digitalLinearGain
    }

    private fun engageDigitalFallbackLocked(percent: Int, muted: Boolean) {
        val clamped = percent.coerceIn(0, 100)
        val db = if (muted || clamped == 0) {
            Float.NEGATIVE_INFINITY
        } else {
            DirectUsbVolumeMath.percentToDb(
                clamped,
                DirectUsbVolumeMath.DIGITAL_MIN_DB,
                DirectUsbVolumeMath.DIGITAL_MAX_DB
            )
        }
        digitalLinearGain = DirectUsbVolumeMath.percentToDigitalLinearGain(clamped, muted)
        _state.value = DirectUsbVolumeState(
            mode = DirectUsbVolumeMode.DIGITAL_32BIT,
            percent = clamped,
            muted = muted,
            currentDb = db,
            minDb = DirectUsbVolumeMath.DIGITAL_MIN_DB,
            maxDb = DirectUsbVolumeMath.DIGITAL_MAX_DB
        )
    }

    private fun recomputeDigitalGainLocked() {
        val current = _state.value
        digitalLinearGain = if (current.mode == DirectUsbVolumeMode.DIGITAL_32BIT) {
            DirectUsbVolumeMath.percentToDigitalLinearGain(current.percent, current.muted)
        } else {
            1.0
        }
    }

    private fun queryVolumeRange(
        activeTransport: Uac2ControlTransport,
        fu: Uac2FeatureUnit
    ): Triple<Float, Float, Int>? {
        val channel = if (fu.hasMasterVolume) 0 else 1
        val buf = ByteArray(64)
        val read = runCatching {
            activeTransport.controlTransfer(
                USB_RECIP_INTERFACE_IN,
                UAC2_REQ_RANGE,
                (FU_VOLUME_CONTROL shl 8) or channel,
                (fu.unitId shl 8) or fu.acInterfaceNumber,
                buf,
                buf.size,
                TIMEOUT_MS
            )
        }.getOrDefault(-1)

        // UAC2 RANGE response: 2-byte wNumSubRanges + (2-byte wMIN + 2-byte wMAX + 2-byte wRES)
        if (read < 8) return null
        val subRanges = (buf[0].toInt() and 0xFF) or ((buf[1].toInt() and 0xFF) shl 8)
        if (subRanges < 1) return null
        val min256 = leSigned16(buf, 2)
        val max256 = leSigned16(buf, 4)
        val res256 = leSigned16(buf, 6).coerceAtLeast(1)
        if (max256 <= min256) return null
        return Triple(min256 / 256.0f, max256 / 256.0f, res256)
    }

    private fun applyHardwareVolumeLocked(targetDb: Float, mute: Boolean): Boolean {
        val activeTransport = transport ?: return false
        val fu = activeFeatureUnit ?: return false

        if (fu.hasMasterMute) {
            val muteBuf = byteArrayOf(if (mute) 1 else 0)
            val muteRes = runCatching {
                activeTransport.controlTransfer(
                    USB_RECIP_INTERFACE_OUT,
                    UAC2_REQ_CUR,
                    (FU_MUTE_CONTROL shl 8) or 0,
                    (fu.unitId shl 8) or fu.acInterfaceNumber,
                    muteBuf,
                    1,
                    TIMEOUT_MS
                )
            }.getOrDefault(-1)
            if (muteRes < 0) return false
        }

        val effectiveDb = if (mute && !fu.hasMasterMute) hwMinDb else targetDb
        val raw = DirectUsbVolumeMath.dbToUac2Raw(effectiveDb, hwRes256)
        val payload = byteArrayOf(
            (raw.toInt() and 0xFF).toByte(),
            ((raw.toInt() ushr 8) and 0xFF).toByte()
        )

        val channels = if (fu.hasMasterVolume) intArrayOf(0) else intArrayOf(1, 2)
        for (ch in channels) {
            val res = runCatching {
                activeTransport.controlTransfer(
                    USB_RECIP_INTERFACE_OUT,
                    UAC2_REQ_CUR,
                    (FU_VOLUME_CONTROL shl 8) or ch,
                    (fu.unitId shl 8) or fu.acInterfaceNumber,
                    payload,
                    2,
                    TIMEOUT_MS
                )
            }.getOrDefault(-1)
            if (res < 0) return false
        }
        return true
    }

    private fun closeConnectionLocked() {
        runCatching { transport?.close() }
        transport = null
        activeFeatureUnit = null
    }

    private fun leSigned16(buf: ByteArray, offset: Int): Int {
        val v = (buf[offset].toInt() and 0xFF) or ((buf[offset + 1].toInt() and 0xFF) shl 8)
        return v.toShort().toInt()
    }
}
