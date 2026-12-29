package com.decent.usbaudio

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import android.util.Log


/**
 * Manages the lifecycle of a USB Audio Class device for bit-perfect output.
 *
 * Responsibilities:
 * - Discover connected USB audio devices
 * - Request user permission via [UsbManager.requestPermission]
 * - Open the device and extract endpoint/interface info
 * - Provide the file descriptor and endpoint addresses to [UsbAudioStream]
 *
 * This class does NOT perform audio I/O — that's handled by the native layer
 * via [UsbAudioStream].
 *
 * @author DecentPlayer project
 */
class UsbAudioDevice private constructor(private val context: Context) {

    private val connectionLock = Any()
    private val lifecycleLock = Any()
    private var usbManager: UsbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
    @Volatile
    private var connection: UsbDeviceConnection? = null
    @Volatile
    private var currentDevice: UsbDevice? = null
    private var claimedInterface: UsbInterface? = null
    private var claimedControlInterface: UsbInterface? = null

    companion object {
        private const val TAG = "UsbAudioDevice"
        private const val ACTION_USB_PERMISSION_SUFFIX = ".USB_AUDIO_PERMISSION"

        @Volatile
        private var instance: UsbAudioDevice? = null

        /**
         * Get the singleton instance. All callers share the same connection
         * and fd, preventing ENODEV / EBUSY from competing opens.
         */
        fun getInstance(context: Context): UsbAudioDevice {
            return instance ?: synchronized(this) {
                instance ?: UsbAudioDevice(context.applicationContext).also { instance = it }
            }
        }
    }

    private fun hasIsochronousOutEndpoint(iface: UsbInterface): Boolean {
        for (e in 0 until iface.endpointCount) {
            val ep = iface.getEndpoint(e)
            if (ep.type == UsbConstants.USB_ENDPOINT_XFER_ISOC &&
                ep.direction == UsbConstants.USB_DIR_OUT
            ) {
                return true
            }
        }
        return false
    }

    /** Returns the Android [UsbDevice.getDeviceId] if a streaming connection is currently open. */
    fun getActiveDeviceId(): Int? = synchronized(connectionLock) {
        if (connection != null) currentDevice?.deviceId else null
    }

    /** Returns the cached [UsbAudioDeviceInfo] for the currently open device, if any. */
    fun getCachedDeviceInfo(): UsbAudioDeviceInfo? = cachedDeviceInfo

    /** Returns raw USB descriptors from the shared active connection if it matches [deviceId]. */
    fun getActiveRawDescriptors(deviceId: Int): ByteArray? = synchronized(connectionLock) {
        val conn = connection
        if (conn == null || currentDevice?.deviceId != deviceId) return null
        runCatching { conn.rawDescriptors }.getOrNull()
    }

    /**
     * Executes a serialized control transfer on the shared active [UsbDeviceConnection] when
     * [deviceId] matches the currently open device, avoiding competing `usbManager.openDevice()`
     * handles and `-EBUSY` failures on AudioControl interface 0.
     */
    fun controlTransferOnActiveConnection(
        deviceId: Int,
        requestType: Int,
        request: Int,
        value: Int,
        index: Int,
        buffer: ByteArray?,
        length: Int,
        timeoutMs: Int
    ): Int = synchronized(connectionLock) {
        val conn = connection
        if (conn == null || currentDevice?.deviceId != deviceId) return -1
        runCatching {
            conn.controlTransfer(requestType, request, value, index, buffer, length, timeoutMs)
        }.getOrDefault(-1)
    }

    /**
     * Find the first connected USB audio output device.
     *
     * Scans all USB devices for one with an AudioStreaming interface
     * (class=1, subclass=2) that has an isochronous OUT endpoint.
     *
     * @return The USB device, or null if none found.
     */
    fun findUsbAudioDevice(): UsbDevice? {
        for (device in usbManager.deviceList.values) {
            for (i in 0 until device.interfaceCount) {
                val iface = device.getInterface(i)
                // USB Audio Class: class=1 (Audio), subclass=2 (AudioStreaming) with ISO OUT
                if (iface.interfaceClass == UsbConstants.USB_CLASS_AUDIO &&
                    iface.interfaceSubclass == 2 &&
                    hasIsochronousOutEndpoint(iface)
                ) {
                    Log.i(TAG, "Found USB audio output device: ${device.productName} " +
                            "(vendor=0x${device.vendorId.toString(16)}, " +
                            "product=0x${device.productId.toString(16)}, iface=${iface.id})")
                    return device
                }
            }
        }
        Log.d(TAG, "No USB audio output device found")
        return null
    }

    /**
     * Check if we already have permission to access the device.
     */
    fun hasPermission(device: UsbDevice): Boolean {
        return usbManager.hasPermission(device)
    }

    /**
     * Request permission from the user to access the USB device.
     *
     * @param device   The USB device to request access for.
     * @param callback Called with true if permission granted, false otherwise.
     */
    fun requestPermission(device: UsbDevice, callback: (Boolean) -> Unit) {
        if (usbManager.hasPermission(device)) {
            Log.i(TAG, "Permission already granted for ${device.productName}")
            callback(true)
            return
        }

        val intent = Intent(context.packageName + ACTION_USB_PERMISSION_SUFFIX)
        intent.setPackage(context.packageName)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE
        } else {
            0
        }
        val permissionIntent = PendingIntent.getBroadcast(
                context, 0,
                intent,
                flags
        )

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action == context.packageName + ACTION_USB_PERMISSION_SUFFIX) {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    Log.i(TAG, "USB permission result: granted=$granted for ${device.productName}")
                    context.unregisterReceiver(this)
                    callback(granted)
                }
            }
        }

        val filter = IntentFilter(context.packageName + ACTION_USB_PERMISSION_SUFFIX)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }

        usbManager.requestPermission(device, permissionIntent)
        Log.i(TAG, "Permission requested for ${device.productName}")
    }

    /**
     * Open the USB device and extract all information needed for audio I/O.
     *
     * Finds the AudioStreaming output interface, locates the isochronous OUT and
     * feedback IN endpoints on the highest bit-depth alternate setting, and returns
     * everything the native layer needs.
     *
     * @param device The USB audio device to open.
     * @return Device info with fd and endpoint addresses, or null on failure.
     */
    /** Cached device info from the last successful openDevice() call. */
    @Volatile
    private var cachedDeviceInfo: UsbAudioDeviceInfo? = null

    fun openDevice(device: UsbDevice): UsbAudioDeviceInfo? = synchronized(lifecycleLock) {
        // Return cached info if already open with valid connection
        val cached = cachedDeviceInfo
        if (cached != null && connection != null && currentDevice?.deviceId == device.deviceId) {
            Log.i(TAG, "Device already open, reusing fd=${cached.fd}")
            return cached
        }
        // Reuse existing connection after resetAndReopen() on the same device; otherwise close stale connection
        val conn = if (connection != null && currentDevice?.deviceId == device.deviceId) {
            Log.i(TAG, "Reusing existing connection fd=${connection?.fileDescriptor} after reset")
            connection!!
        } else {
            closeDevice()
            usbManager.openDevice(device)
        }
        if (conn == null) {
            Log.e(TAG, "Failed to open device ${device.productName}")
            return null
        }

        // Locate the AudioStreaming OUTPUT interface (must carry an isochronous USB_DIR_OUT endpoint).
        // Composite headset/mic DACs expose separate OUT and IN AudioStreaming interfaces; pinning
        // streamingInterfaceId guarantees we never claim or configure the microphone IN interface.
        var streamingInterface: UsbInterface? = null
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            if (iface.interfaceClass == UsbConstants.USB_CLASS_AUDIO &&
                iface.interfaceSubclass == 2 &&
                hasIsochronousOutEndpoint(iface)
            ) {
                streamingInterface = iface
                break
            }
        }

        if (streamingInterface == null) {
            Log.e(TAG, "No suitable AudioStreaming OUT interface/endpoint found")
            synchronized(connectionLock) {
                runCatching { conn.close() }
                if (connection === conn) {
                    connection = null
                    currentDevice = null
                }
            }
            return null
        }

        val interfaceId = streamingInterface.id
        var altSettingCount = 0
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            if (iface.interfaceClass == UsbConstants.USB_CLASS_AUDIO &&
                iface.interfaceSubclass == 2 &&
                iface.id == interfaceId
            ) {
                altSettingCount++
            }
        }

        // Claim the AudioControl interface (subclass=1) with force=true to disconnect kernel driver
        val controlInterface = (0 until device.interfaceCount)
                .map { device.getInterface(it) }
                .firstOrNull { it.interfaceClass == UsbConstants.USB_CLASS_AUDIO && it.interfaceSubclass == 1 }

        if (controlInterface != null) {
            val claimed = conn.claimInterface(controlInterface, true)
            if (claimed) claimedControlInterface = controlInterface
            Log.i(TAG, "Claimed AudioControl interface ${controlInterface.id} force=true: $claimed")
        }

        // Claim the AudioStreaming OUT interface with force=true to disconnect kernel driver (snd-usb-audio).
        val claimed = conn.claimInterface(streamingInterface, true)
        Log.i(TAG, "Claimed AudioStreaming interface ${streamingInterface.id} force=true: $claimed " +
                "(alt=${streamingInterface.alternateSetting}, endpoints=${streamingInterface.endpointCount})")
        if (!claimed) {
            Log.e(TAG, "Failed to claim streaming interface — kernel driver may still be active")
            claimedControlInterface?.let { ctrl ->
                runCatching { conn.releaseInterface(ctrl) }
                claimedControlInterface = null
            }
            synchronized(connectionLock) {
                runCatching { conn.close() }
                if (connection === conn) {
                    connection = null
                    currentDevice = null
                }
            }
            return null
        }
        claimedInterface = streamingInterface

        // Force alt=0 on THIS streaming interface to stop any streaming left by kernel driver
        val zeroAlt = (0 until device.interfaceCount)
                .map { device.getInterface(it) }
                .firstOrNull {
                    it.interfaceClass == UsbConstants.USB_CLASS_AUDIO &&
                        it.interfaceSubclass == 2 &&
                        it.id == interfaceId &&
                        it.alternateSetting == 0
                }
        if (zeroAlt != null) {
            conn.setInterface(zeroAlt)
            Log.i(TAG, "Reset streaming interface $interfaceId to alt=0 (zero-bandwidth)")
        }
        Thread.sleep(100)

        // Log all available alt settings on this AudioStreaming OUT interface
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            if (iface.interfaceClass == UsbConstants.USB_CLASS_AUDIO &&
                iface.interfaceSubclass == 2 &&
                iface.id == interfaceId
            ) {
                Log.d(TAG, "  AudioStreaming OUT alt=${iface.alternateSetting}: " +
                        "id=${iface.id}, endpoints=${iface.endpointCount}")
            }
        }

        val fd = conn.fileDescriptor

        synchronized(connectionLock) {
            connection = conn
            currentDevice = device
        }

        // Auto-detect Clock Source ID, AudioControl interface, supported rates, and best alt setting
        // restricted strictly to our claimed AudioStreaming OUT interfaceId.
        val (clockSourceId, acInterfaceId) = parseClockSourceId(conn)
        val (bestAlt, bestBits) = parseBestAltSetting(conn, interfaceId)
        val supportedRates = readSupportedSampleRates(conn, clockSourceId, acInterfaceId)

        // Extract endpoints and maxPacketSize from the SELECTED bestAlt interface (not alt=1),
        // because 24/32-bit alt settings often require a larger maxPacketSize than 16-bit alt=1.
        val selectedAltIface = (0 until device.interfaceCount)
            .map { device.getInterface(it) }
            .firstOrNull {
                it.interfaceClass == UsbConstants.USB_CLASS_AUDIO &&
                    it.interfaceSubclass == 2 &&
                    it.id == interfaceId &&
                    it.alternateSetting == bestAlt &&
                    hasIsochronousOutEndpoint(it)
            } ?: streamingInterface

        var endpointOut = -1
        var endpointFeedback = -1
        var maxPacketSize = 0
        for (e in 0 until selectedAltIface.endpointCount) {
            val ep = selectedAltIface.getEndpoint(e)
            when {
                ep.type == UsbConstants.USB_ENDPOINT_XFER_ISOC &&
                        ep.direction == UsbConstants.USB_DIR_OUT -> {
                    endpointOut = ep.address
                    maxPacketSize = ep.maxPacketSize
                    Log.i(TAG, "Selected alt=$bestAlt ISO OUT endpoint: address=0x${ep.address.toString(16)}, " +
                            "maxPacket=$maxPacketSize, interval=${ep.interval}")
                }
                ep.type == UsbConstants.USB_ENDPOINT_XFER_ISOC &&
                        ep.direction == UsbConstants.USB_DIR_IN -> {
                    endpointFeedback = ep.address
                    Log.i(TAG, "Selected alt=$bestAlt ISO IN (feedback) endpoint: address=0x${ep.address.toString(16)}, " +
                            "interval=${ep.interval}")
                }
            }
        }

        if (endpointOut < 0) {
            Log.e(TAG, "Selected alt=$bestAlt had no ISO OUT endpoint")
            closeDevice()
            return null
        }

        Log.i(TAG, "Device opened: ${device.productName}, fd=$fd, " +
                "iface=$interfaceId, epOut=0x${endpointOut.toString(16)}, " +
                "epFb=0x${endpointFeedback.toString(16)}, " +
                "maxPacket=$maxPacketSize, altSettings=$altSettingCount, " +
                "clockSourceId=0x${clockSourceId.toString(16)}, acIface=$acInterfaceId, " +
                "bestAlt=$bestAlt, bestBits=$bestBits, rates=$supportedRates")

        val info = UsbAudioDeviceInfo(
                connection = conn,
                fd = fd,
                deviceName = device.productName ?: "USB Audio Device",
                interfaceId = interfaceId,
                endpointOutAddress = endpointOut,
                endpointFeedbackAddress = endpointFeedback,
                maxPacketSize = maxPacketSize,
                altSettingCount = altSettingCount,
                clockSourceId = clockSourceId,
                bestAltSetting = bestAlt,
                bestBitDepth = bestBits,
                audioControlInterfaceId = acInterfaceId,
                supportedSampleRatesHz = supportedRates
        )
        cachedDeviceInfo = info
        return info
    }

    /**
     * Perform a USB device reset via native ioctl, then close and reopen.
     * This clears any stale clock/endpoint state left by the kernel driver.
     * After reset, the DAC reinitializes and will accept our SET_CUR.
     */
    fun resetAndReopen() {
        synchronized(lifecycleLock) {
            val conn = connection ?: return
            val fd = conn.fileDescriptor

            Log.i(TAG, "Performing REAL USBDEVFS_RESET on fd=$fd...")

            // Real USB port reset via native ioctl — resets DAC clock state
            val ret = UsbAudioStream.nativeUsbReset(fd)
            Log.i(TAG, "USBDEVFS_RESET result: $ret")

            // Reset releases all interface claims. The fd remains valid.
            // Clear cache so openDevice re-claims, but KEEP the connection
            // so the same fd is reused (native claims are on this fd).
            cachedDeviceInfo = null
            claimedInterface = null
            claimedControlInterface = null
            // DO NOT close connection — the fd from reset+native claim must be reused
            // The next openDevice() will see connection != null and skip re-opening
        }
    }

    /**
     * Halt streaming, release all claimed audio interfaces, trigger USBDEVFS_RESET
     * so the Linux kernel re-enumerates and re-binds snd-usb-audio, and close the
     * UsbDeviceConnection cleanly.
     */
    fun disconnectAndReleaseToKernel() {
        synchronized(lifecycleLock) {
            val conn = connection ?: return
            runCatching { setAltSetting(0) }
            synchronized(connectionLock) {
                claimedInterface?.let { iface ->
                    runCatching { conn.releaseInterface(iface) }
                }
                claimedControlInterface?.let { iface ->
                    runCatching { conn.releaseInterface(iface) }
                }
                runCatching {
                    val ret = UsbAudioStream.nativeUsbReset(conn.fileDescriptor)
                    Log.i(TAG, "disconnectAndReleaseToKernel: USBDEVFS_RESET result=$ret")
                }
                runCatching { conn.close() }
                connection = null
                currentDevice = null
                claimedInterface = null
                claimedControlInterface = null
                cachedDeviceInfo = null
            }
            Log.i(TAG, "disconnectAndReleaseToKernel: USB device released and closed")
        }
    }

    /**
     * Parse raw USB descriptors to find the UAC2 Clock Source entity ID.
     * This is the entity that controls the DAC's sample rate.
     *
     * Scans the AudioControl interface descriptors for a CLOCK_SOURCE
     * descriptor (bDescriptorSubtype = 0x0A) and returns its bClockID.
     *
     * @return Clock Source entity ID, or -1 if not found.
     */
    private fun parseClockSourceId(conn: UsbDeviceConnection): Pair<Int, Int> {
        val raw = conn.rawDescriptors ?: return Pair(-1, 0)

        var i = 0
        var inAudioControl = false
        var acInterfaceId = 0

        while (i + 1 < raw.size) {
            val bLength = raw[i].toInt() and 0xFF
            if (bLength < 2) break
            if (i + bLength > raw.size) break

            val bDescriptorType = raw[i + 1].toInt() and 0xFF

            // Interface descriptor (0x04)
            if (bDescriptorType == 0x04 && bLength >= 9) {
                val bInterfaceNumber = raw[i + 2].toInt() and 0xFF
                val bInterfaceClass = raw[i + 5].toInt() and 0xFF
                val bInterfaceSubClass = raw[i + 6].toInt() and 0xFF
                // AudioControl = class 1, subclass 1
                inAudioControl = (bInterfaceClass == 1 && bInterfaceSubClass == 1)
                if (inAudioControl) acInterfaceId = bInterfaceNumber
            }

            // CS_INTERFACE descriptor (0x24) inside AudioControl
            if (inAudioControl && bDescriptorType == 0x24 && bLength >= 3) {
                val bDescriptorSubtype = raw[i + 2].toInt() and 0xFF
                // CLOCK_SOURCE = 0x0A
                if (bDescriptorSubtype == 0x0A && bLength >= 5) {
                    val bClockID = raw[i + 3].toInt() and 0xFF
                    Log.i(TAG, "parseClockSourceId: found CLOCK_SOURCE bClockID=0x${bClockID.toString(16)} on acIface=$acInterfaceId")
                    return Pair(bClockID, acInterfaceId)
                }
            }

            i += bLength
        }

        Log.w(TAG, "parseClockSourceId: no CLOCK_SOURCE descriptor found")
        return Pair(-1, acInterfaceId)
    }

    /**
     * Query the DAC's supported sample rates via UAC 2.0 Clock Source RANGE request
     * (`bRequest = 0x02`, `CS_SAM_FREQ_CONTROL = 0x0100`), with UAC 1.0 descriptor fallback.
     */
    private fun readSupportedSampleRates(
        conn: UsbDeviceConnection,
        clockSourceId: Int,
        acInterfaceId: Int
    ): List<Int> {
        val data = ByteArray(256)
        val clockSourceIds = if (clockSourceId > 0) {
            intArrayOf(clockSourceId)
        } else {
            intArrayOf(0x05, 0x09, 0x0A, 0x0B, 0x0C, 0x28, 0x29)
        }
        for (csId in clockSourceIds) {
            val wIndex = (csId shl 8) or (acInterfaceId and 0xFF)
            val ret = conn.controlTransfer(
                0xA1,   // Device-to-Host, Class, Interface
                0x02,   // RANGE
                0x0100, // CS_SAM_FREQ_CONTROL
                wIndex,
                data,
                data.size,
                1000
            )
            if (ret >= 14) {
                val parsed = Uac2ClockRangeParser.parseSampleRateRange(data, ret)
                if (parsed.isNotEmpty()) {
                    Log.i(TAG, "readSupportedSampleRates: UAC2 RANGE csId=0x${csId.toString(16)} -> $parsed")
                    return parsed
                }
            }
        }
        val raw = conn.rawDescriptors
        if (raw != null) {
            val uac1Rates = Uac2ClockRangeParser.parseUac1DescriptorRates(raw)
            if (uac1Rates.isNotEmpty()) {
                Log.i(TAG, "readSupportedSampleRates: UAC1 descriptors -> $uac1Rates")
                return uac1Rates
            }
        }
        Log.w(TAG, "readSupportedSampleRates: unable to query DAC sample rates")
        return emptyList()
    }

    /**
     * Parse raw USB descriptors to find the best (highest bit depth) alt setting
     * for the AudioStreaming interface.
     *
     * Scans AS Format Type I descriptors (CS_INTERFACE 0x02) for bBitResolution
     * and returns the alt setting with the highest value.
     *
     * @return Pair(altSetting, bitDepth), or Pair(1, 16) as default.
     */
    /** Parsed alt setting: (altNumber, bitResolution) */
    private var parsedAltSettings: List<Pair<Int, Int>> = emptyList()

    private fun parseBestAltSetting(conn: UsbDeviceConnection, targetInterfaceId: Int): Pair<Int, Int> {
        val raw = conn.rawDescriptors ?: return Pair(1, 16)
        val altSettings = mutableListOf<Pair<Int, Int>>()

        var i = 0
        var currentAlt = 0
        var inAudioStreaming = false
        var bestAlt = 1
        var bestBits = 16

        while (i + 1 < raw.size) {
            val bLength = raw[i].toInt() and 0xFF
            if (bLength < 2) break
            if (i + bLength > raw.size) break

            val bDescriptorType = raw[i + 1].toInt() and 0xFF

            // Interface descriptor (0x04)
            if (bDescriptorType == 0x04 && bLength >= 9) {
                val bInterfaceNumber = raw[i + 2].toInt() and 0xFF
                val bAlternateSetting = raw[i + 3].toInt() and 0xFF
                val bInterfaceClass = raw[i + 5].toInt() and 0xFF
                val bInterfaceSubClass = raw[i + 6].toInt() and 0xFF
                inAudioStreaming = (
                    bInterfaceClass == 1 &&
                        bInterfaceSubClass == 2 &&
                        bInterfaceNumber == targetInterfaceId
                    )
                if (inAudioStreaming) currentAlt = bAlternateSetting
            }

            // CS_INTERFACE (0x24) in AudioStreaming — Format Type I (subtype 0x02)
            if (inAudioStreaming && bDescriptorType == 0x24 && bLength >= 6) {
                val bDescriptorSubtype = raw[i + 2].toInt() and 0xFF
                if (bDescriptorSubtype == 0x02) {
                    val bSubslotSize = raw[i + 4].toInt() and 0xFF
                    val bBitResolution = raw[i + 5].toInt() and 0xFF
                    Log.i(TAG, "parseBestAltSetting(iface=$targetInterfaceId): alt=$currentAlt subslotSize=$bSubslotSize bitResolution=$bBitResolution")

                    if (currentAlt > 0) {
                        altSettings.add(Pair(currentAlt, bBitResolution))
                    }
                    if (bBitResolution > bestBits && currentAlt > 0) {
                        bestBits = bBitResolution
                        bestAlt = currentAlt
                    }
                }
            }

            i += bLength
        }

        parsedAltSettings = altSettings
        Log.i(TAG, "parseBestAltSetting(iface=$targetInterfaceId): best alt=$bestAlt bits=$bestBits, all=$altSettings")
        return Pair(bestAlt, bestBits)
    }

    /**
     * Find the alt setting that matches the given source bit depth exactly.
     * If no exact match, returns the next higher bit depth.
     * Fallback: returns the best (highest) alt setting.
     *
     * @return Pair(altSetting, bitDepth)
     */
    fun findAltSettingForBitDepth(targetBitDepth: Int): Pair<Int, Int> {
        if (parsedAltSettings.isEmpty()) {
            val info = cachedDeviceInfo ?: return Pair(1, 16)
            return Pair(info.bestAltSetting, info.bestBitDepth)
        }

        // Exact match
        val exact = parsedAltSettings.firstOrNull { it.second == targetBitDepth }
        if (exact != null) {
            Log.i(TAG, "findAltSettingForBitDepth($targetBitDepth): exact match alt=${exact.first}")
            return exact
        }

        // Next higher
        val higher = parsedAltSettings
                .filter { it.second > targetBitDepth }
                .minByOrNull { it.second }
        if (higher != null) {
            Log.i(TAG, "findAltSettingForBitDepth($targetBitDepth): next higher alt=${higher.first} bits=${higher.second}")
            return higher
        }

        // Fallback to best
        val best = parsedAltSettings.maxByOrNull { it.second } ?: Pair(1, 16)
        Log.i(TAG, "findAltSettingForBitDepth($targetBitDepth): fallback to best alt=${best.first} bits=${best.second}")
        return best
    }

    /**
     * Close the USB device and release all resources.
     */
    fun closeDevice() {
        synchronized(lifecycleLock) {
            synchronized(connectionLock) {
                cachedDeviceInfo = null
                claimedInterface?.let { iface ->
                    runCatching { connection?.releaseInterface(iface) }
                    claimedInterface = null
                }
                claimedControlInterface?.let { iface ->
                    runCatching { connection?.releaseInterface(iface) }
                    claimedControlInterface = null
                }
                runCatching { connection?.close() }
                connection = null
                currentDevice = null
            }
            Log.i(TAG, "USB device closed")
        }
    }

    /**
     * Set the sample rate on a UAC2 Clock Source entity via SET_CUR control transfer.
     */
    fun setSampleRate(sampleRateHz: Int): Boolean = synchronized(connectionLock) {
        val conn = connection ?: return false

        val data = ByteArray(4)
        data[0] = (sampleRateHz and 0xFF).toByte()
        data[1] = ((sampleRateHz shr 8) and 0xFF).toByte()
        data[2] = ((sampleRateHz shr 16) and 0xFF).toByte()
        data[3] = ((sampleRateHz shr 24) and 0xFF).toByte()

        // Use auto-detected clock source ID from USB descriptors.
        // If not available, fall back to brute-force trying common IDs.
        val detectedId = cachedDeviceInfo?.clockSourceId ?: -1
        val clockSourceIds = if (detectedId > 0) {
            intArrayOf(detectedId)  // use the one we parsed from descriptors
        } else {
            intArrayOf(0x05, 0x09, 0x0A, 0x0B, 0x0C, 0x0D,
                    0x28, 0x29, 0x2A, 0x06, 0x07, 0x08,
                    0x10, 0x11, 0x12, 0x20, 0x21, 0x22)
        }

        val acIface = (cachedDeviceInfo?.audioControlInterfaceId ?: 0) and 0xFF
        for (csId in clockSourceIds) {
            val wIndex = (csId shl 8) or acIface
            val ret = conn.controlTransfer(
                    0x21,    // bmRequestType: Host-to-Device, Class, Interface
                    0x01,    // bRequest: SET_CUR
                    0x0100,  // wValue: CS_SAM_FREQ_CONTROL
                    wIndex,
                    data,
                    data.size,
                    1000     // timeout ms
            )
            if (ret >= 0) {
                Log.i(TAG, "setSampleRate($sampleRateHz Hz): SUCCESS with clockSourceId=0x${csId.toString(16)} (wIndex=0x${wIndex.toString(16)}, ret=$ret)")
                return true
            }
        }

        Log.w(TAG, "setSampleRate($sampleRateHz Hz): all clock source IDs failed, DAC may auto-detect")
        return false
    }

    /**
     * Read the current sample rate from the DAC via UAC2 GET_CUR.
     * This verifies whether our SET_CUR actually took effect.
     */
    fun readSampleRate(): Int = synchronized(connectionLock) {
        val conn = connection ?: return -1
        val data = ByteArray(4)

        val detectedId = cachedDeviceInfo?.clockSourceId ?: -1
        val clockSourceIds = if (detectedId > 0) intArrayOf(detectedId)
                else intArrayOf(0x05, 0x09, 0x0A, 0x0B, 0x0C, 0x28, 0x29)
        val acIface = (cachedDeviceInfo?.audioControlInterfaceId ?: 0) and 0xFF
        for (csId in clockSourceIds) {
            val wIndex = (csId shl 8) or acIface
            val ret = conn.controlTransfer(
                    0xA1,    // bmRequestType: Device-to-Host, Class, Interface
                    0x01,    // bRequest: GET_CUR (actually CUR is 0x01 for both)
                    0x0100,  // wValue: CS_SAM_FREQ_CONTROL
                    wIndex,
                    data,
                    data.size,
                    1000
            )
            if (ret >= 4) {
                val rate = (data[0].toInt() and 0xFF) or
                        ((data[1].toInt() and 0xFF) shl 8) or
                        ((data[2].toInt() and 0xFF) shl 16) or
                        ((data[3].toInt() and 0xFF) shl 24)
                Log.i(TAG, "readSampleRate: GET_CUR clockSourceId=0x${csId.toString(16)} " +
                        "returned $rate Hz (raw=${data.joinToString(",") { "0x${(it.toInt() and 0xFF).toString(16)}" }})")
                return rate
            }
        }
        Log.w(TAG, "readSampleRate: all GET_CUR attempts failed")
        return -1
    }

    /**
     * Read the CLOCK_VALID control from the DAC via UAC2 GET_CUR.
     */
    fun readClockValid(): Boolean = synchronized(connectionLock) {
        val conn = connection ?: return false
        val data = ByteArray(1)

        val detectedId = cachedDeviceInfo?.clockSourceId ?: -1
        val clockSourceIds = if (detectedId > 0) intArrayOf(detectedId)
                else intArrayOf(0x05, 0x09, 0x0A, 0x0B, 0x0C, 0x28, 0x29)
        val acIface = (cachedDeviceInfo?.audioControlInterfaceId ?: 0) and 0xFF
        for (csId in clockSourceIds) {
            val wIndex = (csId shl 8) or acIface
            val ret = conn.controlTransfer(
                    0xA1,    // bmRequestType: Device-to-Host, Class, Interface
                    0x01,    // bRequest: GET_CUR
                    0x0200,  // wValue: CS=0x02 (CLOCK_VALID_CONTROL), CN=0x00
                    wIndex,
                    data,
                    data.size,
                    1000
            )
            if (ret >= 1) {
                val valid = data[0].toInt() and 0x01
                Log.i(TAG, "readClockValid: clockSourceId=0x${csId.toString(16)} valid=$valid")
                return valid == 1
            }
        }
        Log.w(TAG, "readClockValid: all GET_CUR attempts failed")
        return false
    }

    /**
     * Set the alternate setting on the claimed AudioStreaming OUT interface via Java API.
     */
    fun setAltSetting(altSetting: Int): Boolean = synchronized(connectionLock) {
        val conn = connection ?: return false
        val device = currentDevice ?: return false
        val targetId = claimedInterface?.id ?: cachedDeviceInfo?.interfaceId

        // Find the UsbInterface matching BOTH the claimed OUT interface ID and requested alt setting
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            if (iface.interfaceClass == UsbConstants.USB_CLASS_AUDIO &&
                iface.interfaceSubclass == 2 &&
                (targetId == null || iface.id == targetId) &&
                iface.alternateSetting == altSetting
            ) {
                val result = conn.setInterface(iface)
                Log.i(TAG, "setAltSetting($altSetting) via Java API: $result " +
                        "(iface id=${iface.id}, endpoints=${iface.endpointCount})")
                return result
            }
        }

        Log.w(TAG, "setAltSetting($altSetting): no matching UsbInterface found for ifaceId=$targetId")
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            if (iface.interfaceClass == UsbConstants.USB_CLASS_AUDIO &&
                iface.interfaceSubclass == 2
            ) {
                Log.d(TAG, "  interface $i: id=${iface.id} alt=${iface.alternateSetting} " +
                        "endpoints=${iface.endpointCount}")
            }
        }

        return false
    }

}
