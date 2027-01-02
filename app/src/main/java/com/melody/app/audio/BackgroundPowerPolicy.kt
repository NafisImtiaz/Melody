package com.melody.app.audio

import android.app.Activity
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

enum class AospBatteryState {
    UNRESTRICTED,
    OPTIMIZED,
    RESTRICTED
}

enum class OemPowerFamily(
    val hasSeparateBackgroundControl: Boolean
) {
    OPLUS(hasSeparateBackgroundControl = true),
    XIAOMI(hasSeparateBackgroundControl = true),
    SAMSUNG(hasSeparateBackgroundControl = true),
    VIVO(hasSeparateBackgroundControl = true),
    HUAWEI_HONOR(hasSeparateBackgroundControl = true),
    STANDARD(hasSeparateBackgroundControl = false)
}

data class OemPowerProfile(
    val family: OemPowerFamily,
    val displayName: String,
    val instructions: String,
    val inspectionNotice: String
) {
    val hasSeparateBackgroundControl: Boolean
        get() = family.hasSeparateBackgroundControl
}

data class BackgroundPowerSnapshot(
    val aospState: AospBatteryState,
    val oemProfile: OemPowerProfile,
    val oemBackgroundActivityConfirmed: Boolean
) {
    val needsAospExemption: Boolean
        get() = aospState != AospBatteryState.UNRESTRICTED

    val needsOemBackgroundActivity: Boolean
        get() = oemProfile.hasSeparateBackgroundControl && !oemBackgroundActivityConfirmed

    fun shouldShowTrueSourceNotice(
        bitPerfectMode: Boolean,
        directUsbActive: Boolean
    ): Boolean {
        if (!bitPerfectMode && !directUsbActive) return false
        return needsAospExemption || needsOemBackgroundActivity
    }

    fun diagnosticSummary(): String {
        val aospLabel = aospState.name.lowercase()
        return if (oemProfile.hasSeparateBackgroundControl) {
            val oemLabel = if (oemBackgroundActivityConfirmed) "confirmed" else "unconfirmed"
            "aosp=$aospLabel, oem=${oemProfile.displayName} ($oemLabel)"
        } else {
            "aosp=$aospLabel, oem=standard"
        }
    }
}

object BackgroundPowerPolicy {

    fun resolveAospBatteryState(
        isIgnoringBatteryOptimizations: Boolean,
        isBackgroundRestricted: Boolean
    ): AospBatteryState = when {
        isBackgroundRestricted -> AospBatteryState.RESTRICTED
        isIgnoringBatteryOptimizations -> AospBatteryState.UNRESTRICTED
        else -> AospBatteryState.OPTIMIZED
    }

    fun detectOemProfile(
        manufacturer: String = Build.MANUFACTURER.orEmpty(),
        brand: String = Build.BRAND.orEmpty()
    ): OemPowerProfile {
        val brandNorm = brand.trim().lowercase()
        val mfgNorm = manufacturer.trim().lowercase()

        fun matches(vararg tokens: String): Boolean =
            tokens.any { token -> brandNorm.contains(token) || mfgNorm.contains(token) }

        return when {
            matches("oneplus") -> OemPowerProfile(
                family = OemPowerFamily.OPLUS,
                displayName = "OnePlus / ColorOS",
                instructions = "Required on OnePlus / ColorOS so screen-off TrueSource playback doesn't stop: tap Battery usage → select Allow background activity (not Smart mode).",
                inspectionNotice = "OnePlus / ColorOS: set Battery usage → Allow background activity (not Smart mode) so screen-off TrueSource playback doesn't stop"
            )
            matches("oppo") -> OemPowerProfile(
                family = OemPowerFamily.OPLUS,
                displayName = "OPPO / ColorOS",
                instructions = "Required on OPPO / ColorOS so screen-off TrueSource playback doesn't stop: tap Battery usage → select Allow background activity (not Smart mode).",
                inspectionNotice = "OPPO / ColorOS: set Battery usage → Allow background activity (not Smart mode) so screen-off TrueSource playback doesn't stop"
            )
            matches("realme") -> OemPowerProfile(
                family = OemPowerFamily.OPLUS,
                displayName = "Realme UI",
                instructions = "Required on Realme UI so screen-off TrueSource playback doesn't stop: tap Battery usage → select Allow background activity (not Smart mode).",
                inspectionNotice = "Realme UI: set Battery usage → Allow background activity (not Smart mode) so screen-off TrueSource playback doesn't stop"
            )
            matches("xiaomi", "redmi", "poco") -> OemPowerProfile(
                family = OemPowerFamily.XIAOMI,
                displayName = "Xiaomi / HyperOS",
                instructions = "Required on Xiaomi / HyperOS so screen-off TrueSource playback doesn't stop: tap Battery saver → select No restrictions (and enable Autostart if shown).",
                inspectionNotice = "Xiaomi / HyperOS: set Battery saver → No restrictions (and enable Autostart if shown) so screen-off TrueSource playback doesn't stop"
            )
            matches("samsung") -> OemPowerProfile(
                family = OemPowerFamily.SAMSUNG,
                displayName = "Samsung / One UI",
                instructions = "Recommended on Samsung / One UI for screen-off TrueSource playback: tap Battery → select Unrestricted, and keep Melody out of Sleeping apps.",
                inspectionNotice = "Samsung / One UI: set Battery → Unrestricted and exclude Melody from Sleeping apps for uninterrupted TrueSource playback"
            )
            matches("vivo", "iqoo") -> OemPowerProfile(
                family = OemPowerFamily.VIVO,
                displayName = "vivo / FuntouchOS",
                instructions = "Required on vivo / iQOO so screen-off TrueSource playback doesn't stop: tap Battery → select Unrestricted or allow High background power consumption.",
                inspectionNotice = "vivo / iQOO: set Battery → Unrestricted or allow High background power consumption for screen-off TrueSource playback"
            )
            matches("huawei", "honor") -> OemPowerProfile(
                family = OemPowerFamily.HUAWEI_HONOR,
                displayName = "Huawei / Honor",
                instructions = "Required on Huawei / Honor so screen-off TrueSource playback doesn't stop: open Battery / App launch → turn off Manage automatically and enable Run in background.",
                inspectionNotice = "Huawei / Honor: turn off Manage automatically and enable Run in background for screen-off TrueSource playback"
            )
            else -> OemPowerProfile(
                family = OemPowerFamily.STANDARD,
                displayName = "Android",
                instructions = "If screen-off playback stops, open App info → App battery usage → Allow background usage → Unrestricted.",
                inspectionNotice = "Battery optimization is active — allow unrestricted background usage for uninterrupted TrueSource playback"
            )
        }
    }

    fun inspect(
        context: Context,
        oemBackgroundActivityConfirmed: Boolean
    ): BackgroundPowerSnapshot {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isIgnoring = pm == null || pm.isIgnoringBatteryOptimizations(context.packageName)
        val isRestricted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            am?.isBackgroundRestricted == true
        } else {
            false
        }
        return BackgroundPowerSnapshot(
            aospState = resolveAospBatteryState(
                isIgnoringBatteryOptimizations = isIgnoring,
                isBackgroundRestricted = isRestricted
            ),
            oemProfile = detectOemProfile(),
            oemBackgroundActivityConfirmed = oemBackgroundActivityConfirmed
        )
    }

    fun shouldShowFirstTimeDirectUsbOemPrompt(
        targetMode: BitPerfectOutputMode,
        oemProfile: OemPowerProfile,
        oemBackgroundActivityConfirmed: Boolean,
        promptShown: Boolean
    ): Boolean {
        return targetMode == BitPerfectOutputMode.DIRECT_USB &&
            oemProfile.hasSeparateBackgroundControl &&
            !oemBackgroundActivityConfirmed &&
            !promptShown
    }

    /**
     * Keeps Direct USB's PARTIAL_WAKE_LOCK and foreground status continuous across brief
     * STATE_BUFFERING track-transition gaps while playWhenReady is true, while releasing
     * immediately on pause, stop, idle, ended, or Direct USB teardown.
     */
    fun shouldHoldDirectUsbWakeLock(
        directUsbActive: Boolean,
        isPlaying: Boolean,
        playWhenReady: Boolean,
        playbackState: Int
    ): Boolean {
        if (!directUsbActive) return false
        if (isPlaying) return true
        // Player.STATE_BUFFERING == 2, Player.STATE_READY == 3
        return playWhenReady && (playbackState == 2 || playbackState == 3)
    }
}

object BackgroundPowerIntents {

    fun requestDozeExemption(context: Context): Boolean {
        val intent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}")
        ).withNewTaskIfNeeded(context)
        if (tryStart(context, intent)) return true
        return openAppPowerSettings(context)
    }

    fun openAppPowerSettings(context: Context): Boolean {
        val oemProfile = BackgroundPowerPolicy.detectOemProfile()
        if (oemProfile.family == OemPowerFamily.XIAOMI) {
            val miuiIntent = Intent().apply {
                component = ComponentName(
                    "com.miui.powerkeeper",
                    "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"
                )
                putExtra("package_name", context.packageName)
                putExtra("package_label", context.applicationInfo.loadLabel(context.packageManager).toString())
            }.withNewTaskIfNeeded(context)
            if (tryStart(context, miuiIntent)) return true
        }

        val appDetailsIntent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).withNewTaskIfNeeded(context)
        if (tryStart(context, appDetailsIntent)) return true

        val fallbackIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            .withNewTaskIfNeeded(context)
        return tryStart(context, fallbackIntent)
    }

    private fun tryStart(context: Context, intent: Intent): Boolean =
        runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)

    private fun Intent.withNewTaskIfNeeded(context: Context): Intent = apply {
        if (context !is Activity) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
