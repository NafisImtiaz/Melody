package com.melody.app.audio

/**
 * Pure policy helpers for Direct USB DoP safety (A1) and Direct USB vs. physical detach
 * route-change handling (A2).
 */
object DirectUsbDopPolicy {
    /**
     * DoP embeds 16-bit DSD payloads + alternating 0x05/0xFA markers inside 24-bit PCM samples.
     * Any sample-rate resampling or <24-bit truncation corrupts the DoP markers and emits
     * full-scale white noise. Only allow Direct USB DoP when the attached USB DAC natively
     * supports the exact [dopRateHz] AND at least 24-bit output.
     */
    fun canUseDirectUsbDop(
        dopRateHz: Int,
        supportedRatesHz: List<Int>,
        bestBitDepth: Int
    ): Boolean {
        if (dopRateHz <= 0 || bestBitDepth < 24) return false
        if (supportedRatesHz.isEmpty()) return false
        return dopRateHz in supportedRatesHz
    }
}

object UsbRouteDisconnectPolicy {
    /**
     * When Direct USB mode claims a DAC via `claimInterface(force = true)`, Linux unbinds
     * `snd-usb-audio` and Android's `AudioManager` reports the USB DAC as removed even though
     * the hardware is still physically plugged in. Ignore that synthetic AudioManager drop while
     * Direct USB is active/claimed AND a physical USB audio output device remains connected.
     */
    fun shouldTreatAudioRouteDropAsUnplug(
        wasUsbDac: Boolean,
        isUsbDacNow: Boolean,
        isDirectUsbClaimedOrActive: Boolean,
        hasPhysicalUsbAudioOutDevice: Boolean
    ): Boolean {
        if (!wasUsbDac || isUsbDacNow) return false
        if (isDirectUsbClaimedOrActive && hasPhysicalUsbAudioOutDevice) return false
        return true
    }
}
