package com.melody.app.audio

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

data class ActiveOutputDevice(
    val name: String = "Device Speaker",
    val deviceKey: String = "Device Speaker",
    val isUsbDac: Boolean = false,
    val isBluetooth: Boolean = false,
    val isWiredHeadset: Boolean = false,
    val supportedSampleRates: List<Int> = listOf(44100, 48000),
    val maxChannelCount: Int = 2,
    val bitPerfectCapable: Boolean = false,
    val dopSupportedPcmRates: Set<Int> = emptySet()
)

/**
 * Monitors Android AudioManager & UsbManager for connected USB Audio DACs,
 * wired headphones, and Bluetooth audio sinks.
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

    private val _outputDevice = MutableStateFlow(ActiveOutputDevice())
    val outputDevice: StateFlow<ActiveOutputDevice> = _outputDevice.asStateFlow()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refresh()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refresh()
        }
    }

    init {
        audioManager.registerAudioDeviceCallback(deviceCallback, null)
        refresh()
    }

    fun refresh() {
        scope.launch {
            _outputDevice.value = queryActiveOutput()
        }
    }

    private val mixerAudioAttributes = android.media.AudioAttributes.Builder()
        .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    fun configureBitPerfectDopMixer(dopPcmSampleRateHz: Int): Boolean {
        if (Build.VERSION.SDK_INT < 34) return false
        val usb = activeUsbDeviceInfo ?: return false
        return runCatching {
            val match = audioManager.getSupportedMixerAttributes(usb).firstOrNull { attrs ->
                attrs.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT &&
                    attrs.format.sampleRate == dopPcmSampleRateHz &&
                    (attrs.format.encoding == AudioFormat.ENCODING_PCM_24BIT_PACKED ||
                        attrs.format.encoding == AudioFormat.ENCODING_PCM_32BIT)
            } ?: return false
            audioManager.setPreferredMixerAttributes(mixerAudioAttributes, usb, match)
        }.getOrDefault(false)
    }

    fun clearPreferredDopMixer() {
        if (Build.VERSION.SDK_INT < 34) return
        val usb = activeUsbDeviceInfo ?: return
        runCatching {
            audioManager.clearPreferredMixerAttributes(mixerAudioAttributes, usb)
        }
    }

    private fun queryActiveOutput(): ActiveOutputDevice {
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val usbAudio = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }
        activeUsbDeviceInfo = usbAudio
        if (usbAudio != null) {
            val rates = usbAudio.sampleRates.toList().sorted().ifEmpty { listOf(44100, 48000, 96000, 192000) }
            val dopRates = if (Build.VERSION.SDK_INT >= 34) {
                runCatching {
                    audioManager.getSupportedMixerAttributes(usbAudio)
                        .filter { attrs ->
                            attrs.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT &&
                                (attrs.format.encoding == AudioFormat.ENCODING_PCM_24BIT_PACKED ||
                                    attrs.format.encoding == AudioFormat.ENCODING_PCM_32BIT)
                        }
                        .map { it.format.sampleRate }
                        .toSet()
                }.getOrDefault(emptySet())
            } else {
                emptySet()
            }
            val usbProductName = usbManager.deviceList.values.firstOrNull { dev ->
                (0 until dev.interfaceCount).any { idx ->
                    dev.getInterface(idx).interfaceClass == UsbConstants.USB_CLASS_AUDIO
                }
            }?.productName ?: usbAudio.productName?.toString() ?: "USB Audio DAC"

            return ActiveOutputDevice(
                name = usbProductName,
                deviceKey = "$usbProductName · USB DAC",
                isUsbDac = true,
                supportedSampleRates = rates,
                maxChannelCount = usbAudio.channelCounts.maxOrNull() ?: 2,
                bitPerfectCapable = true,
                dopSupportedPcmRates = dopRates
            )
        }

        val wired = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
        }
        if (wired != null) {
            return ActiveOutputDevice(
                name = "Wired Headphones",
                deviceKey = "Wired Headphones",
                isWiredHeadset = true,
                supportedSampleRates = wired.sampleRates.toList().sorted().ifEmpty { listOf(44100, 48000) },
                maxChannelCount = wired.channelCounts.maxOrNull() ?: 2,
                bitPerfectCapable = Build.VERSION.SDK_INT >= 34
            )
        }

        val bt = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
        }
        if (bt != null) {
            val btName = bt.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth Audio"
            return ActiveOutputDevice(
                name = btName,
                deviceKey = "$btName · Bluetooth",
                isBluetooth = true,
                supportedSampleRates = bt.sampleRates.toList().sorted().ifEmpty { listOf(44100, 48000) }
            )
        }

        return ActiveOutputDevice()
    }
}
