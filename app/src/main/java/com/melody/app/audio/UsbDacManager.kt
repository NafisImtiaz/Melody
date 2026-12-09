package com.melody.app.audio

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class ActiveOutputDevice(
    val name: String = "Device Speaker",
    val deviceKey: String = "Device Speaker",
    val isUsbDac: Boolean = false,
    val isBluetooth: Boolean = false,
    val isWiredHeadset: Boolean = false,
    val supportedSampleRates: List<Int> = emptyList(),
    val maxChannelCount: Int = 2,
    val bitPerfectCapable: Boolean = false,
    val dopSupportedPcmRates: Set<Int> = emptySet()
)

data class UsbInspectionTelemetry(
    val isUsbDac: Boolean = false,
    val deviceName: String = "Device Speaker",
    val deviceTypeLabel: String = "speaker",
    val audioDeviceTypeInt: Int = AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
    val connectEvents: Int = 0,
    val disconnectEvents: Int = 0,
    val supportedSampleRatesHz: List<Int> = emptyList(),
    val supportedBitDepths: List<Int> = emptyList(),
    val maxChannelCount: Int = 0,
    val bitPerfectSupported: Boolean = false,
    val bitPerfectSupportNote: String = "[UNKNOWN]",
    val bitPerfectMixerGranted: Boolean = false,
    val grantedMixerRateHz: Int = 0,
    val grantedMixerEncoding: Int = AudioFormat.ENCODING_INVALID,
    val grantedMixerChannelCount: Int = 0,
    val androidHardwareRateHz: Int = 0,
    val hardwareFramesPerBuffer: Int = 0,
    val volumePercent: Int = 0,
    val volumeRawStep: Int = 0,
    val volumeMaxStep: Int = 0,
    val volumeDb: Float? = null,
    val usbDescriptorsReport: String = "[UNKNOWN] tap usb descriptors to scan usb host api.",
    val events: List<String> = emptyList()
)

/**
 * Monitors Android AudioManager & UsbManager for connected USB Audio DACs,
 * wired headphones, Bluetooth audio sinks, real hardware properties, and bit-perfect mixer routing.
 */
@Singleton
class UsbDacManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var activeUsbDeviceInfo: AudioDeviceInfo? = null

    @Volatile
    private var callbackInitialized = false

    @Volatile
    private var connectCounter = 0

    @Volatile
    private var disconnectCounter = 0

    @Volatile
    private var grantedMixerRateHz = 0

    @Volatile
    private var grantedMixerEncoding = AudioFormat.ENCODING_INVALID

    @Volatile
    private var grantedMixerChannelCount = 0

    @Volatile
    private var bitPerfectMixerGranted = false

    @Volatile
    private var usbDescriptorsReportText = "[UNKNOWN] tap usb descriptors to scan usb host api."

    private val eventLock = Any()
    private val eventLog = ArrayDeque<String>(MAX_EVENTS)

    private val _outputDevice = MutableStateFlow(ActiveOutputDevice())
    val outputDevice: StateFlow<ActiveOutputDevice> = _outputDevice.asStateFlow()

    private val _telemetry = MutableStateFlow(UsbInspectionTelemetry())
    val telemetry: StateFlow<UsbInspectionTelemetry> = _telemetry.asStateFlow()

    private val mixerAudioAttributes = android.media.AudioAttributes.Builder()
        .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            if (!callbackInitialized) return
            val usbAdded = addedDevices?.any { isUsbAudioDevice(it) } == true
            if (usbAdded) {
                connectCounter++
                val name = addedDevices?.firstOrNull { isUsbAudioDevice(it) }?.productName?.toString()
                    ?.takeIf { it.isNotBlank() } ?: "usb audio device"
                appendEvent("usb dac connected: $name")
            }
            refresh()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            if (!callbackInitialized) return
            val usbRemoved = removedDevices?.any { isUsbAudioDevice(it) } == true
            if (usbRemoved) {
                disconnectCounter++
                clearGrantedMixerState()
                appendEvent("usb dac disconnected")
            }
            refresh()
        }
    }

    init {
        audioManager.registerAudioDeviceCallback(deviceCallback, null)
        callbackInitialized = true
        refresh()
    }

    fun refresh() {
        scope.launch {
            val (device, tel) = queryActiveState()
            _outputDevice.value = device
            _telemetry.value = tel
        }
    }

    fun refreshMediaVolume() {
        val currentTel = _telemetry.value
        val step = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val maxStep = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val percent = AudioInspectionLogic.stepToPercent(step, maxStep)
        val db = readStreamVolumeDb(step, currentTel.audioDeviceTypeInt)
        _telemetry.value = _telemetry.value.copy(
            volumePercent = percent,
            volumeRawStep = step,
            volumeMaxStep = maxStep,
            volumeDb = db
        )
    }

    fun setMediaVolumePercent(percent: Int) {
        val maxStep = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val targetStep = AudioInspectionLogic.percentToStep(percent, maxStep)
        runCatching {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep, 0)
        }
        refreshMediaVolume()
    }

    fun getActiveUsbAudioDeviceInfo(): AudioDeviceInfo? = activeUsbDeviceInfo

    fun configureBitPerfectDopMixer(dopPcmSampleRateHz: Int): Boolean {
        return findAndApplyBestBitPerfectMixer(
            sampleRateHz = dopPcmSampleRateHz,
            channelCount = 2,
            preferredEncodings = listOf(
                AudioFormat.ENCODING_PCM_24BIT_PACKED,
                AudioFormat.ENCODING_PCM_32BIT
            )
        ) != null
    }

    fun findAndApplyBestBitPerfectMixer(
        sampleRateHz: Int,
        channelCount: Int,
        preferredEncodings: List<Int>
    ): Int? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            clearGrantedMixerState()
            appendEvent("bit-perfect mixer unavailable (api < 34)")
            refreshTelemetrySnapshot()
            return null
        }
        val usb = activeUsbDeviceInfo
        if (usb == null) {
            clearGrantedMixerState()
            appendEvent("bit-perfect mixer skipped (no usb dac)")
            refreshTelemetrySnapshot()
            return null
        }
        if (preferredEncodings.isEmpty() || sampleRateHz <= 0 || channelCount <= 0) {
            clearGrantedMixerState()
            refreshTelemetrySnapshot()
            return null
        }
        val supportedEncodings = runCatching {
            audioManager.getSupportedMixerAttributes(usb)
                .asSequence()
                .filter { attrs ->
                    attrs.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT &&
                        attrs.format.sampleRate == sampleRateHz &&
                        attrs.format.channelCount == channelCount
                }
                .map { it.format.encoding }
                .toSet()
        }.getOrElse {
            clearGrantedMixerState()
            appendEvent("bit-perfect mixer query error: ${it.javaClass.simpleName}")
            refreshTelemetrySnapshot()
            return null
        }
        val chosenEncoding = preferredEncodings.firstOrNull { it in supportedEncodings }
        if (chosenEncoding == null) {
            clearGrantedMixerState()
            val prefLabels = preferredEncodings.joinToString(",") { AudioInspectionLogic.formatAudioEncoding(it) }
            appendEvent(
                "bit-perfect mixer refused (no match for ${sampleRateHz}Hz/${channelCount}ch in [$prefLabels])"
            )
            refreshTelemetrySnapshot()
            return null
        }
        return if (applyBitPerfectMixerForEncoding(sampleRateHz, channelCount, chosenEncoding)) {
            chosenEncoding
        } else {
            null
        }
    }

    private fun clearGrantedMixerState() {
        bitPerfectMixerGranted = false
        grantedMixerRateHz = 0
        grantedMixerEncoding = AudioFormat.ENCODING_INVALID
        grantedMixerChannelCount = 0
    }

    fun applyBitPerfectMixerForEncoding(
        sampleRateHz: Int,
        channelCount: Int,
        audioFormatEncoding: Int
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            clearGrantedMixerState()
            appendEvent("bit-perfect mixer unavailable (api < 34)")
            refreshTelemetrySnapshot()
            return false
        }
        val usb = activeUsbDeviceInfo
        if (usb == null) {
            clearGrantedMixerState()
            appendEvent("bit-perfect mixer skipped (no usb dac)")
            refreshTelemetrySnapshot()
            return false
        }
        if (bitPerfectMixerGranted &&
            grantedMixerRateHz == sampleRateHz &&
            grantedMixerEncoding == audioFormatEncoding &&
            grantedMixerChannelCount == channelCount
        ) {
            return true
        }
        val granted = runCatching {
            val match = audioManager.getSupportedMixerAttributes(usb).firstOrNull { attrs ->
                attrs.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT &&
                    attrs.format.sampleRate == sampleRateHz &&
                    attrs.format.encoding == audioFormatEncoding &&
                    attrs.format.channelCount == channelCount
            }

            if (match == null) {
                clearGrantedMixerState()
                appendEvent(
                    "bit-perfect mixer refused (no exact match for ${sampleRateHz}Hz/${channelCount}ch/enc=$audioFormatEncoding)"
                )
                return@runCatching false
            }

            val ok = audioManager.setPreferredMixerAttributes(mixerAudioAttributes, usb, match)
            if (ok) {
                bitPerfectMixerGranted = true
                grantedMixerRateHz = match.format.sampleRate
                grantedMixerEncoding = match.format.encoding
                grantedMixerChannelCount = match.format.channelCount
                appendEvent(
                    "bit-perfect mixer granted (${match.format.sampleRate}Hz/${match.format.channelCount}ch/${AudioInspectionLogic.formatAudioEncoding(match.format.encoding)})"
                )
                true
            } else {
                clearGrantedMixerState()
                appendEvent("bit-perfect mixer refused by audioManager")
                false
            }
        }.getOrElse {
            clearGrantedMixerState()
            appendEvent("bit-perfect mixer error: ${it.javaClass.simpleName}")
            false
        }
        refreshTelemetrySnapshot()
        return granted
    }

    fun applyBitPerfectMixer(sampleRateHz: Int, channelCount: Int, bitDepth: Int): Int? {
        val preferredEncoding = when (bitDepth) {
            16 -> AudioFormat.ENCODING_PCM_16BIT
            24 -> AudioFormat.ENCODING_PCM_24BIT_PACKED
            32 -> AudioFormat.ENCODING_PCM_32BIT
            else -> AudioFormat.ENCODING_PCM_24BIT_PACKED
        }
        return if (applyBitPerfectMixerForEncoding(sampleRateHz, channelCount, preferredEncoding)) {
            grantedMixerRateHz.takeIf { it > 0 }
        } else {
            null
        }
    }

    fun clearPreferredDopMixer() {
        resetBitPerfectRoute()
    }

    fun resetBitPerfectRoute() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val usb = activeUsbDeviceInfo
            if (usb != null) {
                runCatching {
                    audioManager.clearPreferredMixerAttributes(mixerAudioAttributes, usb)
                }
            }
        }
        clearGrantedMixerState()
        appendEvent("bit-perfect mixer attributes cleared")
        refreshTelemetrySnapshot()
    }

    fun renegotiateOutput(
        bitPerfectEnabled: Boolean,
        sampleRateHz: Int,
        channelCount: Int,
        bitDepth: Int = 16,
        audioFormatEncoding: Int = AudioFormat.ENCODING_INVALID
    ) {
        scope.launch {
            val (device, _) = queryActiveState()
            _outputDevice.value = device
            if (bitPerfectEnabled && device.isUsbDac && sampleRateHz > 0) {
                val ch = channelCount.coerceAtLeast(1)
                if (audioFormatEncoding != AudioFormat.ENCODING_INVALID) {
                    applyBitPerfectMixerForEncoding(sampleRateHz, ch, audioFormatEncoding)
                } else {
                    applyBitPerfectMixer(sampleRateHz, ch, bitDepth)
                }
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    activeUsbDeviceInfo?.let { usb ->
                        runCatching { audioManager.clearPreferredMixerAttributes(mixerAudioAttributes, usb) }
                    }
                }
                clearGrantedMixerState()
                appendEvent("output re-negotiated (${device.name})")
            }
            val (_, updatedTel) = queryActiveState()
            _telemetry.value = updatedTel
        }
    }

    fun readUsbDescriptors() {
        scope.launch {
            val audioUsbDevice = usbManager.deviceList.values.firstOrNull { dev ->
                (0 until dev.interfaceCount).any { idx ->
                    dev.getInterface(idx).interfaceClass == UsbConstants.USB_CLASS_AUDIO
                }
            }
            if (audioUsbDevice == null) {
                usbDescriptorsReportText = "[UNKNOWN] no usb audio device visible to the usb host api."
                appendEvent("usb descriptors: none visible")
                refreshTelemetrySnapshot()
                return@launch
            }

            if (usbManager.hasPermission(audioUsbDevice)) {
                inspectUsbDeviceDescriptors(audioUsbDevice)
            } else {
                requestUsbPermissionAndInspect(audioUsbDevice)
            }
        }
    }

    fun logEvent(message: String) {
        appendEvent(message)
        refreshTelemetrySnapshot()
    }

    private fun inspectUsbDeviceDescriptors(device: UsbDevice) {
        val sb = StringBuilder()
        val prod = device.productName?.takeIf { it.isNotBlank() } ?: "[UNKNOWN]"
        val mfg = device.manufacturerName?.takeIf { it.isNotBlank() } ?: "[UNKNOWN]"
        sb.appendLine("[VERIFIED] product: $prod · manufacturer: $mfg")
        sb.appendLine(
            String.format(
                Locale.US,
                "[VERIFIED] vid:pid = %04X:%04X · interfaces = %d",
                device.vendorId,
                device.productId,
                device.interfaceCount
            )
        )
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            if (iface.interfaceClass == UsbConstants.USB_CLASS_AUDIO) {
                val eps = (0 until iface.endpointCount).joinToString(", ") { epIdx ->
                    val ep = iface.getEndpoint(epIdx)
                    String.format(Locale.US, "0x%02X(%dB)", ep.address, ep.maxPacketSize)
                }.ifBlank { "none" }
                sb.appendLine("[VERIFIED] uac if#${iface.id} alt=${iface.alternateSetting} sub=${iface.interfaceSubclass}: eps=[$eps]")
            }
        }

        val rawSummary = runCatching {
            usbManager.openDevice(device)?.let { conn ->
                try {
                    val raw = conn.rawDescriptors
                    if (raw != null && raw.isNotEmpty()) {
                        AudioInspectionLogic.parseUacRawDescriptors(raw)
                    } else null
                } finally {
                    conn.close()
                }
            }
        }.getOrNull()

        if (rawSummary != null) {
            val bitsText = if (rawSummary.bitResolutions.isNotEmpty()) {
                "[${rawSummary.bitResolutions.joinToString(", ") { "${it}-bit" }}]"
            } else "[UNKNOWN]"
            val ratesText = if (rawSummary.sampleRatesHz.isNotEmpty()) {
                "[${rawSummary.sampleRatesHz.joinToString(", ") { "${it}Hz" }}]"
            } else "[UNKNOWN]"
            sb.append("[VERIFIED] uac format I: bits=$bitsText · rates=$ratesText")
            appendEvent("usb descriptors read: $prod")
        } else {
            sb.append("[UNKNOWN] raw uac descriptors unavailable")
            appendEvent("usb descriptors partial (no raw descriptors)")
        }

        usbDescriptorsReportText = sb.toString().trim()
        refreshTelemetrySnapshot()
    }

    private fun requestUsbPermissionAndInspect(device: UsbDevice) {
        val action = "${context.packageName}.USB_PERMISSION"
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != action) return
                runCatching { context.unregisterReceiver(this) }
                val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                if (granted && usbManager.hasPermission(device)) {
                    scope.launch { inspectUsbDeviceDescriptors(device) }
                } else {
                    usbDescriptorsReportText = buildDeviceSummaryWithoutRaw(device) +
                        "\n[UNKNOWN] usb host permission denied — raw descriptors unavailable."
                    appendEvent("usb descriptor permission denied")
                    refreshTelemetrySnapshot()
                }
            }
        }

        val filter = IntentFilter(action)
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        val permIntent = Intent(action).setPackage(context.packageName)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pi = PendingIntent.getBroadcast(context, 0, permIntent, flags)
        appendEvent("requesting usb host permission")
        usbDescriptorsReportText = buildDeviceSummaryWithoutRaw(device) +
            "\n[UNKNOWN] waiting for usb host permission..."
        refreshTelemetrySnapshot()
        runCatching { usbManager.requestPermission(device, pi) }.onFailure {
            runCatching { context.unregisterReceiver(receiver) }
            usbDescriptorsReportText = buildDeviceSummaryWithoutRaw(device) +
                "\n[UNKNOWN] could not request usb permission."
            refreshTelemetrySnapshot()
        }
    }

    fun requestUsbAudioPermission(onResult: (Boolean) -> Unit) {
        val device = usbManager.deviceList.values.firstOrNull { dev ->
            (0 until dev.interfaceCount).any { idx ->
                dev.getInterface(idx).interfaceClass == android.hardware.usb.UsbConstants.USB_CLASS_AUDIO
            }
        }
        if (device == null) {
            onResult(false)
            return
        }
        if (usbManager.hasPermission(device)) {
            onResult(true)
            return
        }
        val action = "${context.packageName}.USB_DIRECT_PERMISSION"
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != action) return
                runCatching { context.unregisterReceiver(this) }
                val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false) &&
                    usbManager.hasPermission(device)
                appendEvent(if (granted) "direct usb host permission granted" else "direct usb host permission denied")
                refreshTelemetrySnapshot()
                onResult(granted)
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(action),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        val permIntent = Intent(action).setPackage(context.packageName)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pi = PendingIntent.getBroadcast(context, 1, permIntent, flags)
        appendEvent("requesting direct usb host permission")
        runCatching { usbManager.requestPermission(device, pi) }.onFailure {
            runCatching { context.unregisterReceiver(receiver) }
            onResult(false)
        }
    }

    private fun buildDeviceSummaryWithoutRaw(device: UsbDevice): String {
        val prod = device.productName?.takeIf { it.isNotBlank() } ?: "[UNKNOWN]"
        val mfg = device.manufacturerName?.takeIf { it.isNotBlank() } ?: "[UNKNOWN]"
        return String.format(
            Locale.US,
            "[VERIFIED] product: %s · manufacturer: %s\n[VERIFIED] vid:pid = %04X:%04X · interfaces = %d",
            prod,
            mfg,
            device.vendorId,
            device.productId,
            device.interfaceCount
        )
    }

    private fun refreshTelemetrySnapshot() {
        val (_, tel) = queryActiveState()
        _telemetry.value = tel
    }

    private fun queryActiveState(): Pair<ActiveOutputDevice, UsbInspectionTelemetry> {
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val hwRate = audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull() ?: 0
        val hwFrames = audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull() ?: 0

        val usbAudio = devices.firstOrNull { isUsbAudioDevice(it) }
        activeUsbDeviceInfo = usbAudio

        val wired = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
        }
        val bt = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
        }
        val speaker = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }

        val activeDeviceInfo: AudioDeviceInfo? = usbAudio ?: wired ?: bt ?: speaker
        val rates = activeDeviceInfo?.sampleRates?.toList()?.filter { it > 0 }?.distinct()?.sorted() ?: emptyList()
        val bitDepths = extractBitDepths(activeDeviceInfo)
        val maxCh = activeDeviceInfo?.channelCounts?.maxOrNull() ?: 0

        val step = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val maxStep = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val volPercent = AudioInspectionLogic.stepToPercent(step, maxStep)

        if (usbAudio != null) {
            val supportedMixerAttrs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                runCatching {
                    audioManager.getSupportedMixerAttributes(usbAudio)
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }

            val dopRates = supportedMixerAttrs
                .filter { attrs ->
                    attrs.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT &&
                        (attrs.format.encoding == AudioFormat.ENCODING_PCM_24BIT_PACKED ||
                            attrs.format.encoding == AudioFormat.ENCODING_PCM_32BIT)
                }
                .map { it.format.sampleRate }
                .toSet()

            val usbBitPerfectRates = supportedMixerAttrs
                .filter { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }
                .map { it.format.sampleRate }
                .distinct()
                .sorted()

            val usbProductName = usbManager.deviceList.values.firstOrNull { dev ->
                (0 until dev.interfaceCount).any { idx ->
                    dev.getInterface(idx).interfaceClass == UsbConstants.USB_CLASS_AUDIO
                }
            }?.productName?.takeIf { it.isNotBlank() }
                ?: usbAudio.productName?.toString()?.takeIf { it.isNotBlank() }
                ?: "USB Audio DAC"

            val bitPerfectSupported = usbBitPerfectRates.isNotEmpty()
            val bpNote = when {
                Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                    "[UNKNOWN] api 34+ required for bit-perfect mixer"
                bitPerfectSupported ->
                    "[VERIFIED] android 14+ bit-perfect mixer rates: ${usbBitPerfectRates.joinToString { "${it}Hz" }}"
                else ->
                    "[VERIFIED] device reports no android 14 bit-perfect mixer attributes"
            }

            val deviceTypeInt = usbAudio.type
            val volDb = readStreamVolumeDb(step, deviceTypeInt)
            val active = ActiveOutputDevice(
                name = usbProductName,
                deviceKey = "$usbProductName · USB DAC",
                isUsbDac = true,
                supportedSampleRates = rates,
                maxChannelCount = maxCh.coerceAtLeast(2),
                bitPerfectCapable = bitPerfectSupported,
                dopSupportedPcmRates = dopRates
            )
            val tel = UsbInspectionTelemetry(
                isUsbDac = true,
                deviceName = usbProductName,
                deviceTypeLabel = "usb dac",
                audioDeviceTypeInt = deviceTypeInt,
                connectEvents = connectCounter,
                disconnectEvents = disconnectCounter,
                supportedSampleRatesHz = rates,
                supportedBitDepths = bitDepths,
                maxChannelCount = maxCh,
                bitPerfectSupported = bitPerfectSupported,
                bitPerfectSupportNote = bpNote,
                bitPerfectMixerGranted = bitPerfectMixerGranted,
                grantedMixerRateHz = grantedMixerRateHz,
                grantedMixerEncoding = grantedMixerEncoding,
                grantedMixerChannelCount = grantedMixerChannelCount,
                androidHardwareRateHz = hwRate,
                hardwareFramesPerBuffer = hwFrames,
                volumePercent = volPercent,
                volumeRawStep = step,
                volumeMaxStep = maxStep,
                volumeDb = volDb,
                usbDescriptorsReport = usbDescriptorsReportText,
                events = snapshotEvents()
            )
            return active to tel
        }

        val (name, key, label, isWired, isBt) = when {
            wired != null -> OutputLabel(
                wired.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Wired Headphones",
                "Wired Headphones",
                "wired",
                true,
                false
            )
            bt != null -> {
                val btName = bt.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth Audio"
                OutputLabel(btName, "$btName · Bluetooth", "bt", false, true)
            }
            else -> OutputLabel(
                speaker?.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Device Speaker",
                "Device Speaker",
                "speaker",
                false,
                false
            )
        }

        val deviceTypeInt = activeDeviceInfo?.type ?: AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        val volDb = readStreamVolumeDb(step, deviceTypeInt)
        val bpNote = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            "[UNKNOWN] api 34+ required for bit-perfect mixer"
        } else {
            "[VERIFIED] requires usb audio dac for bit-perfect mixer"
        }

        val active = ActiveOutputDevice(
            name = name,
            deviceKey = key,
            isUsbDac = false,
            isBluetooth = isBt,
            isWiredHeadset = isWired,
            supportedSampleRates = rates,
            maxChannelCount = maxCh.coerceAtLeast(2),
            bitPerfectCapable = false
        )
        val tel = UsbInspectionTelemetry(
            isUsbDac = false,
            deviceName = name,
            deviceTypeLabel = label,
            audioDeviceTypeInt = deviceTypeInt,
            connectEvents = connectCounter,
            disconnectEvents = disconnectCounter,
            supportedSampleRatesHz = rates,
            supportedBitDepths = bitDepths,
            maxChannelCount = maxCh,
            bitPerfectSupported = false,
            bitPerfectSupportNote = bpNote,
            bitPerfectMixerGranted = false,
            grantedMixerRateHz = 0,
            grantedMixerEncoding = AudioFormat.ENCODING_INVALID,
            grantedMixerChannelCount = 0,
            androidHardwareRateHz = hwRate,
            hardwareFramesPerBuffer = hwFrames,
            volumePercent = volPercent,
            volumeRawStep = step,
            volumeMaxStep = maxStep,
            volumeDb = volDb,
            usbDescriptorsReport = usbDescriptorsReportText,
            events = snapshotEvents()
        )
        return active to tel
    }

    private fun readStreamVolumeDb(step: Int, deviceType: Int): Float? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return runCatching {
            audioManager.getStreamVolumeDb(AudioManager.STREAM_MUSIC, step, deviceType)
        }.getOrNull()
    }

    private fun extractBitDepths(info: AudioDeviceInfo?): List<Int> {
        if (info == null) return emptyList()
        val depths = linkedSetOf<Int>()
        for (enc in info.encodings) {
            when (enc) {
                AudioFormat.ENCODING_PCM_8BIT -> depths.add(8)
                AudioFormat.ENCODING_PCM_16BIT -> depths.add(16)
                AudioFormat.ENCODING_PCM_24BIT_PACKED -> depths.add(24)
                AudioFormat.ENCODING_PCM_32BIT,
                AudioFormat.ENCODING_PCM_FLOAT -> depths.add(32)
            }
        }
        return depths.sorted()
    }

    private fun isUsbAudioDevice(info: AudioDeviceInfo): Boolean =
        info.type == AudioDeviceInfo.TYPE_USB_DEVICE || info.type == AudioDeviceInfo.TYPE_USB_HEADSET

    private fun appendEvent(msg: String) {
        val stamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        synchronized(eventLock) {
            if (eventLog.size >= MAX_EVENTS) {
                eventLog.removeLast()
            }
            eventLog.addFirst("$stamp $msg")
        }
    }

    private fun snapshotEvents(): List<String> = synchronized(eventLock) { eventLog.toList() }

    private data class OutputLabel(
        val name: String,
        val key: String,
        val label: String,
        val isWired: Boolean,
        val isBt: Boolean
    )

    companion object {
        private const val MAX_EVENTS = 30
    }
}
