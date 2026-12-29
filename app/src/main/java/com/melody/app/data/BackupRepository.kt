package com.melody.app.data

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.melody.app.audio.AudioDecoderPriority
import com.melody.app.audio.DspConfig
import com.melody.app.audio.EqMode
import com.melody.app.data.MelodyPreferenceKeys.KEY_DEVICE_DSP_PROFILES
import com.melody.app.data.MelodyPreferenceKeys.KEY_SAVED_CUSTOM_ACCENTS
import com.melody.app.data.parser.M3uSerializer
import com.melody.app.data.parser.ParametricEqPreset
import com.melody.app.ui.metro.CollectionScrollbarPosition
import com.melody.app.ui.metro.MetroAccent
import com.melody.app.ui.metro.MetroAnimationType
import com.melody.app.ui.metro.MetroStartupTab
import com.melody.app.ui.metro.MetroThemeMode
import com.melody.app.ui.metro.NowPlayingControlStyle
import com.melody.app.ui.metro.Wp10ButtonPlacement
import com.melody.app.ui.metro.normalizeHexColor
import com.melody.app.ui.viewmodel.DeviceDspProfile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

data class AppSettingsBackupSnapshot(
    val themeMode: MetroThemeMode,
    val accent: MetroAccent,
    val customAccentHex: String?,
    val savedCustomAccents: List<String>,
    val amoledPureBlack: Boolean,
    val albumGradientEnabled: Boolean,
    val artistWatermarkEnabled: Boolean,
    val animationType: MetroAnimationType,
    val startupTab: MetroStartupTab,
    val nowPlayingControlStyle: NowPlayingControlStyle,
    val wp10ButtonPlacement: Wp10ButtonPlacement,
    val showAudioQualityBadge: Boolean,
    val keepScreenOn: Boolean,
    val showRemainingTime: Boolean,
    val hiddenCollectionItems: Set<String>,
    val scrollbarPosition: CollectionScrollbarPosition,
    val decoderPriority: AudioDecoderPriority,
    val dspConfig: DspConfig,
    val activeParametricPresetName: String?,
    val userParametricPresets: List<ParametricEqPreset>,
    val activePresetName: String?,
    val deviceProfiles: Map<String, DeviceDspProfile>
)

data class ParsedAppSettingsBackup(
    val themeMode: MetroThemeMode?,
    val accent: MetroAccent?,
    val savedCustomAccents: List<String>?,
    val customAccentHex: String?,
    val amoledPureBlack: Boolean?,
    val albumGradientEnabled: Boolean?,
    val artistWatermarkEnabled: Boolean?,
    val animationType: MetroAnimationType?,
    val startupTab: MetroStartupTab?,
    val nowPlayingControlStyle: NowPlayingControlStyle?,
    val wp10ButtonPlacement: Wp10ButtonPlacement?,
    val showAudioQualityBadge: Boolean?,
    val keepScreenOn: Boolean?,
    val showRemainingTime: Boolean?,
    val hiddenCollectionItems: Set<String>?,
    val scrollbarPosition: CollectionScrollbarPosition?,
    val decoderPriority: AudioDecoderPriority?,
    val hasActivePresetName: Boolean,
    val activePresetName: String?,
    val hasPeqActivePreset: Boolean,
    val peqActivePreset: String?,
    val peqSavedPresets: List<ParametricEqPreset>?,
    val dspConfig: DspConfig,
    val deviceProfiles: Map<String, DeviceDspProfile>?,
    val deviceProfilesRaw: String?
)

@Singleton
class BackupRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val libraryRepository: LibraryRepository,
    private val preferencesRepository: PreferencesRepository
) {
    suspend fun exportBackupToUri(
        uri: Uri,
        includeSettings: Boolean,
        settingsJsonProvider: () -> JSONObject
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val extraSettings = if (includeSettings) settingsJsonProvider() else null
            val json = libraryRepository.exportBackupJson(extraAppSettings = extraSettings)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            } ?: error("Unable to open destination file")
            if (includeSettings) "backup exported (with settings & eq)" else "backup exported"
        }
    }

    suspend fun importBackupFromUri(
        uri: Uri,
        onRestoreAppSettings: suspend (JSONObject) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val json = context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Unable to open backup file")
            libraryRepository.importBackupJson(json) { settingsObj ->
                onRestoreAppSettings(settingsObj)
            }
        }
    }

    suspend fun persistRestoredCustomAccents(accents: List<String>) {
        preferencesRepository.set(KEY_SAVED_CUSTOM_ACCENTS, accents.joinToString("\n"))
    }

    suspend fun persistRestoredDeviceProfilesRaw(rawJson: String) {
        preferencesRepository.set(KEY_DEVICE_DSP_PROFILES, rawJson)
    }

    suspend fun exportAllPlaylistsToTreeUri(treeUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = DocumentFile.fromTreeUri(context, treeUri)
                ?: error("Unable to open selected folder")
            val playlists = libraryRepository.getAllPlaylistsWithTracks()
            if (playlists.isEmpty()) return@runCatching "no playlists to export"
            var exported = 0
            playlists.forEach { (playlist, tracks) ->
                val safeName = playlist.name
                    .replace(Regex("""[\\/:*?"<>|]"""), "_")
                    .trim()
                    .ifBlank { "playlist_${playlist.id}" }
                val fileName = "$safeName.m3u8"
                dir.findFile(fileName)?.delete()
                val file = dir.createFile("audio/x-mpegurl", fileName)
                    ?: return@forEach
                val content = M3uSerializer.export(tracks)
                context.contentResolver.openOutputStream(file.uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                }
                exported++
            }
            "exported $exported playlists (.m3u8)"
        }
    }

    suspend fun importPlaylistsFromUris(uris: List<Uri>): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            var importedPlaylists = 0
            var importedTracks = 0
            uris.forEach { uri ->
                val rawName = DocumentFile.fromSingleUri(context, uri)?.name
                    ?: uri.lastPathSegment?.substringAfterLast('/')
                    ?: "Imported Playlist"
                val playlistName = rawName
                    .substringBeforeLast('.')
                    .ifBlank { rawName }
                val content = context.contentResolver.openInputStream(uri)?.use { input ->
                    input.bufferedReader(Charsets.UTF_8).readText()
                } ?: return@forEach
                val count = libraryRepository.importM3uPlaylist(playlistName, content)
                if (count > 0) {
                    importedPlaylists++
                    importedTracks += count
                }
            }
            if (importedPlaylists > 0) {
                "imported $importedPlaylists playlists ($importedTracks tracks)"
            } else {
                "no matching library tracks found in selected .m3u8 files"
            }
        }
    }

    companion object {
        fun buildAppSettingsBackupJson(snapshot: AppSettingsBackupSnapshot): JSONObject = JSONObject().apply {
            put("themeMode", snapshot.themeMode.name)
            put("accent", snapshot.accent.name)
            snapshot.customAccentHex?.let { put("customAccentHex", it) }
            put("savedCustomAccents", JSONArray(snapshot.savedCustomAccents))
            put("amoledPureBlack", snapshot.amoledPureBlack)
            put("albumGradientEnabled", snapshot.albumGradientEnabled)
            put("artistWatermarkEnabled", snapshot.artistWatermarkEnabled)
            put("animationType", snapshot.animationType.name)
            put("startupTab", snapshot.startupTab.name)
            put("nowPlayingControlStyle", snapshot.nowPlayingControlStyle.name)
            put("wp10ButtonPlacement", snapshot.wp10ButtonPlacement.name)
            put("showAudioQualityBadge", snapshot.showAudioQualityBadge)
            put("keepScreenOn", snapshot.keepScreenOn)
            put("showRemainingTime", snapshot.showRemainingTime)
            put("hiddenCollectionItems", snapshot.hiddenCollectionItems.sorted().joinToString(","))
            put("scrollbarPosition", snapshot.scrollbarPosition.key)
            put("decoderPriority", snapshot.decoderPriority.key)
            val dsp = snapshot.dspConfig
            put("eqEnabled", dsp.eqEnabled)
            put("eqMode", dsp.eqMode.name)
            put("eqBands", EqPresetRepository.serializeBands(dsp.bands))
            put("eqPreAmpDb", dsp.preAmpDb.toDouble())
            put("peqBandsJson", EqPresetRepository.serializeParametricBandsJson(dsp.parametricBands))
            put("peqPreAmpDb", dsp.parametricPreAmpDb.toDouble())
            snapshot.activeParametricPresetName?.let { put("peqActivePreset", it) }
            put("peqSavedPresetsJson", EqPresetRepository.serializeParametricPresetsJson(snapshot.userParametricPresets))
            put("eqAutoPreAmp", dsp.autoPreAmpEnabled)
            snapshot.activePresetName?.let { put("activePresetName", it) }
            put("crossfeedEnabled", dsp.crossfeedEnabled)
            put("crossfeedLevel", dsp.crossfeedLevel.toDouble())
            put("stereoBalance", dsp.balance.toDouble())
            put("monoDownmix", dsp.monoDownmixEnabled)
            put("softLimiter", dsp.softLimiterEnabled)
            put("deviceProfilesJson", EqPresetRepository.serializeDeviceProfilesJson(snapshot.deviceProfiles))
        }

        fun parseAppSettingsBackupJson(
            obj: JSONObject,
            currentDsp: DspConfig
        ): ParsedAppSettingsBackup {
            val themeMode = obj.optString("themeMode").takeIf { it.isNotBlank() }?.let { raw ->
                runCatching { MetroThemeMode.valueOf(raw) }.getOrNull()
            }
            val accent = obj.optString("accent").takeIf { it.isNotBlank() }?.let { raw ->
                runCatching { MetroAccent.valueOf(raw) }.getOrNull()
            }
            val savedCustomAccents = obj.optJSONArray("savedCustomAccents")?.let { arr ->
                val list = ArrayList<String>()
                for (i in 0 until arr.length()) {
                    normalizeHexColor(arr.optString(i))?.let { if (it !in list) list.add(it) }
                }
                list.takeIf { it.isNotEmpty() }
            }
            val customAccentHex = obj.optString("customAccentHex").takeIf { it.isNotBlank() }
                ?.let { normalizeHexColor(it) }
            val amoledPureBlack = if (obj.has("amoledPureBlack")) obj.optBoolean("amoledPureBlack", false) else null
            val albumGradientEnabled = if (obj.has("albumGradientEnabled")) obj.optBoolean("albumGradientEnabled", true) else null
            val artistWatermarkEnabled = if (obj.has("artistWatermarkEnabled")) obj.optBoolean("artistWatermarkEnabled", true) else null
            val animationType = obj.optString("animationType").takeIf { it.isNotBlank() }?.let { raw ->
                runCatching { MetroAnimationType.valueOf(raw) }.getOrNull()
                    ?: if (raw.equals("TURNSTILE_WHOLE_PAGE", ignoreCase = true) ||
                        raw.equals("turnstile_whole_page", ignoreCase = true)
                    ) {
                        MetroAnimationType.TURNSTILE
                    } else {
                        null
                    }
            }
            val startupTab = obj.optString("startupTab").takeIf { it.isNotBlank() }?.let { raw ->
                runCatching { MetroStartupTab.valueOf(raw) }.getOrNull()
            }
            val nowPlayingControlStyle = obj.optString("nowPlayingControlStyle").takeIf { it.isNotBlank() }?.let { raw ->
                runCatching { NowPlayingControlStyle.valueOf(raw) }.getOrNull()
            }
            val wp10ButtonPlacement = obj.optString("wp10ButtonPlacement").takeIf { it.isNotBlank() }?.let { raw ->
                runCatching { Wp10ButtonPlacement.valueOf(raw) }.getOrNull()
            }
            val showAudioQualityBadge = if (obj.has("showAudioQualityBadge")) obj.optBoolean("showAudioQualityBadge", false) else null
            val keepScreenOn = if (obj.has("keepScreenOn")) obj.optBoolean("keepScreenOn", false) else null
            val showRemainingTime = if (obj.has("showRemainingTime")) obj.optBoolean("showRemainingTime", false) else null
            val hiddenCollectionItems = if (obj.has("hiddenCollectionItems")) {
                obj.optString("hiddenCollectionItems")
                    .split(",")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .toSet()
            } else {
                null
            }
            val scrollbarPosition = obj.optString("scrollbarPosition").takeIf { it.isNotBlank() }?.let { raw ->
                CollectionScrollbarPosition.fromKey(raw)
            }
            val decoderPriority = if (obj.has("decoderPriority")) {
                AudioDecoderPriority.fromKey(obj.optString("decoderPriority"))
            } else {
                null
            }
            val hasActivePresetName = obj.has("activePresetName")
            val activePresetName = if (hasActivePresetName) {
                obj.optString("activePresetName").takeIf { it.isNotBlank() }
            } else {
                null
            }

            val restoredBands = obj.optString("eqBands").takeIf { it.isNotBlank() }
                ?.let { EqPresetRepository.deserializeBands(it) }
                ?.takeIf { it.size == 10 }
                ?: currentDsp.bands
            val restoredEqMode = obj.optString("eqMode").takeIf { it.isNotBlank() }
                ?.let { raw -> runCatching { EqMode.valueOf(raw) }.getOrNull() }
                ?: currentDsp.eqMode
            val restoredPeqBands = obj.optString("peqBandsJson").takeIf { it.isNotBlank() }
                ?.let { EqPresetRepository.deserializeParametricBandsJson(it) }
                ?.takeIf { it.isNotEmpty() }
                ?: currentDsp.parametricBands
            val hasPeqActivePreset = obj.has("peqActivePreset")
            val peqActivePreset = if (hasPeqActivePreset) {
                obj.optString("peqActivePreset").takeIf { it.isNotBlank() }
            } else {
                null
            }
            val peqSavedPresets = obj.optString("peqSavedPresetsJson").takeIf { it.isNotBlank() }
                ?.let { EqPresetRepository.deserializeParametricPresetsJson(it) }
                ?.takeIf { it.isNotEmpty() }

            val restoredDsp = currentDsp.copy(
                eqEnabled = obj.optBoolean("eqEnabled", currentDsp.eqEnabled),
                eqMode = restoredEqMode,
                bands = restoredBands,
                preAmpDb = obj.optDouble("eqPreAmpDb", currentDsp.preAmpDb.toDouble()).toFloat().coerceIn(-12f, 12f),
                parametricBands = restoredPeqBands,
                parametricPreAmpDb = obj.optDouble("peqPreAmpDb", currentDsp.parametricPreAmpDb.toDouble()).toFloat().coerceIn(-18f, 6f),
                autoPreAmpEnabled = obj.optBoolean("eqAutoPreAmp", currentDsp.autoPreAmpEnabled),
                crossfeedEnabled = obj.optBoolean("crossfeedEnabled", currentDsp.crossfeedEnabled),
                crossfeedLevel = obj.optDouble("crossfeedLevel", currentDsp.crossfeedLevel.toDouble()).toFloat().coerceIn(0f, 0.75f),
                balance = obj.optDouble("stereoBalance", currentDsp.balance.toDouble()).toFloat().coerceIn(-1f, 1f),
                monoDownmixEnabled = obj.optBoolean("monoDownmix", currentDsp.monoDownmixEnabled),
                softLimiterEnabled = obj.optBoolean("softLimiter", currentDsp.softLimiterEnabled)
            )

            val rawDeviceProfiles = obj.optString("deviceProfilesJson").takeIf { it.isNotBlank() }
            val parsedDeviceProfiles = rawDeviceProfiles
                ?.let { EqPresetRepository.parseDeviceProfilesJson(it) }
                ?.takeIf { it.isNotEmpty() }

            return ParsedAppSettingsBackup(
                themeMode = themeMode,
                accent = accent,
                savedCustomAccents = savedCustomAccents,
                customAccentHex = customAccentHex,
                amoledPureBlack = amoledPureBlack,
                albumGradientEnabled = albumGradientEnabled,
                artistWatermarkEnabled = artistWatermarkEnabled,
                animationType = animationType,
                startupTab = startupTab,
                nowPlayingControlStyle = nowPlayingControlStyle,
                wp10ButtonPlacement = wp10ButtonPlacement,
                showAudioQualityBadge = showAudioQualityBadge,
                keepScreenOn = keepScreenOn,
                showRemainingTime = showRemainingTime,
                hiddenCollectionItems = hiddenCollectionItems,
                scrollbarPosition = scrollbarPosition,
                decoderPriority = decoderPriority,
                hasActivePresetName = hasActivePresetName,
                activePresetName = activePresetName,
                hasPeqActivePreset = hasPeqActivePreset,
                peqActivePreset = peqActivePreset,
                peqSavedPresets = peqSavedPresets,
                dspConfig = restoredDsp,
                deviceProfiles = parsedDeviceProfiles,
                deviceProfilesRaw = if (parsedDeviceProfiles != null) rawDeviceProfiles else null
            )
        }
    }
}
