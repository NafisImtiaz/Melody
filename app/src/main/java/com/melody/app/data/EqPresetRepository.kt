package com.melody.app.data

import android.content.Context
import android.net.Uri
import com.melody.app.audio.DspConfig
import com.melody.app.audio.EqBandConfig
import com.melody.app.audio.EqFilterType
import com.melody.app.data.MelodyPreferenceKeys.KEY_ACTIVE_EQ_PRESET
import com.melody.app.data.MelodyPreferenceKeys.KEY_CROSSFEED_ENABLED
import com.melody.app.data.MelodyPreferenceKeys.KEY_CROSSFEED_LEVEL
import com.melody.app.data.MelodyPreferenceKeys.KEY_DEVICE_DSP_PROFILES
import com.melody.app.data.MelodyPreferenceKeys.KEY_EQ_AUTO_PREAMP
import com.melody.app.data.MelodyPreferenceKeys.KEY_EQ_BANDS_JSON
import com.melody.app.data.MelodyPreferenceKeys.KEY_EQ_ENABLED
import com.melody.app.data.MelodyPreferenceKeys.KEY_EQ_MODE
import com.melody.app.data.MelodyPreferenceKeys.KEY_EQ_PREAMP_DB
import com.melody.app.data.MelodyPreferenceKeys.KEY_MONO_DOWNMIX
import com.melody.app.data.MelodyPreferenceKeys.KEY_PEQ_ACTIVE_PRESET
import com.melody.app.data.MelodyPreferenceKeys.KEY_PEQ_BANDS_JSON
import com.melody.app.data.MelodyPreferenceKeys.KEY_PEQ_PREAMP_DB
import com.melody.app.data.MelodyPreferenceKeys.KEY_PEQ_SAVED_PRESETS_JSON
import com.melody.app.data.MelodyPreferenceKeys.KEY_STEREO_BALANCE
import com.melody.app.data.db.EqPresetEntity
import com.melody.app.data.parser.EqTextSerializer
import com.melody.app.data.parser.ImportedEqData
import com.melody.app.data.parser.ImportedParametricEqData
import com.melody.app.data.parser.ParametricEqPreset
import com.melody.app.ui.viewmodel.DeviceDspProfile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EqPresetRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val libraryRepository: LibraryRepository,
    private val preferencesRepository: PreferencesRepository
) {
    suspend fun saveEqPreset(name: String, config: DspConfig) {
        libraryRepository.saveEqPreset(
            EqPresetEntity(
                name = name,
                bandsJson = serializeBands(config.bands),
                preAmpDb = config.preAmpDb.coerceIn(-12f, 12f),
                crossfeedEnabled = config.crossfeedEnabled,
                crossfeedLevel = config.crossfeedLevel
            )
        )
    }

    suspend fun saveEqPreset(preset: EqPresetEntity) {
        libraryRepository.saveEqPreset(preset)
    }

    suspend fun deleteEqPreset(id: Long) {
        libraryRepository.deleteEqPreset(id)
    }

    suspend fun renameEqPreset(existing: EqPresetEntity, newName: String) {
        libraryRepository.saveEqPreset(existing.copy(name = newName))
    }

    suspend fun saveActiveEqPresetName(name: String?) {
        preferencesRepository.set(KEY_ACTIVE_EQ_PRESET, name.orEmpty())
    }

    suspend fun saveActiveParametricPresetName(name: String?) {
        preferencesRepository.set(KEY_PEQ_ACTIVE_PRESET, name.orEmpty())
    }

    suspend fun saveUserParametricPresets(presets: List<ParametricEqPreset>) {
        val serialized = serializeParametricPresetsJson(presets)
        preferencesRepository.set(KEY_PEQ_SAVED_PRESETS_JSON, serialized)
    }

    suspend fun saveDeviceProfiles(profiles: Map<String, DeviceDspProfile>) {
        val json = serializeDeviceProfilesJson(profiles)
        preferencesRepository.set(KEY_DEVICE_DSP_PROFILES, json)
    }

    suspend fun saveDeviceProfilesRaw(rawJson: String) {
        preferencesRepository.set(KEY_DEVICE_DSP_PROFILES, rawJson)
    }

    suspend fun saveDspConfig(config: DspConfig) {
        preferencesRepository.edit { prefs ->
            prefs[KEY_EQ_ENABLED] = config.eqEnabled
            prefs[KEY_EQ_MODE] = config.eqMode.name
            prefs[KEY_EQ_BANDS_JSON] = serializeBands(config.bands)
            prefs[KEY_EQ_PREAMP_DB] = config.preAmpDb
            prefs[KEY_PEQ_BANDS_JSON] = serializeParametricBandsJson(config.parametricBands)
            prefs[KEY_PEQ_PREAMP_DB] = config.parametricPreAmpDb
            prefs[KEY_EQ_AUTO_PREAMP] = config.autoPreAmpEnabled
            prefs[KEY_CROSSFEED_ENABLED] = config.crossfeedEnabled
            prefs[KEY_CROSSFEED_LEVEL] = config.crossfeedLevel
            prefs[KEY_STEREO_BALANCE] = config.balance
            prefs[KEY_MONO_DOWNMIX] = config.monoDownmixEnabled
        }
    }

    suspend fun importEqFromUri(uri: Uri): Result<ImportedEqData> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader(Charsets.UTF_8).readText()
            } ?: throw IllegalStateException("unable to open file")
            EqTextSerializer.parseFromText(raw).getOrThrow()
        }
    }

    suspend fun exportEqToUri(
        uri: Uri,
        presetName: String?,
        preAmpDb: Float,
        bands: List<EqBandConfig>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val text = EqTextSerializer.exportToText(
                presetName = presetName,
                preAmpDb = preAmpDb,
                bands = bands
            )
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(text.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: throw IllegalStateException("unable to write file")
        }
    }

    suspend fun importParametricEqFromUri(uri: Uri): Result<ImportedParametricEqData> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader(Charsets.UTF_8).readText()
            } ?: throw IllegalStateException("unable to open file")
            EqTextSerializer.parseParametricFromText(raw).getOrThrow()
        }
    }

    suspend fun exportParametricEqToUri(
        uri: Uri,
        presetName: String?,
        preAmpDb: Float,
        bands: List<EqBandConfig>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val text = EqTextSerializer.exportParametricToText(
                presetName = presetName,
                preAmpDb = preAmpDb,
                bands = bands
            )
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(text.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: throw IllegalStateException("unable to write file")
        }
    }

    companion object {
        fun serializeBands(bands: List<EqBandConfig>): String =
            bands.joinToString(";") { "${it.frequencyHz},${it.gainDb},${it.q},${it.type.name},${if (it.enabled) 1 else 0}" }

        fun deserializeBands(raw: String): List<EqBandConfig> =
            raw.split(";").mapIndexedNotNull { idx, token ->
                val parts = token.split(",")
                if (parts.size < 4) null
                else EqBandConfig(
                    index = idx,
                    frequencyHz = parts[0].toFloatOrNull() ?: 1000f,
                    gainDb = (parts[1].toFloatOrNull() ?: 0f).coerceIn(-12f, 12f),
                    q = parts[2].toFloatOrNull() ?: 1.41f,
                    type = runCatching { EqFilterType.valueOf(parts[3]) }.getOrDefault(EqFilterType.PEAKING),
                    enabled = parts.getOrNull(4)?.let { it != "0" } ?: true
                )
            }

        fun serializeParametricBandsJson(bands: List<EqBandConfig>): String {
            val arr = JSONArray()
            bands.take(DspConfig.MAX_EQ_BANDS).forEachIndexed { idx, band ->
                arr.put(
                    JSONObject().apply {
                        put("index", idx)
                        put("frequencyHz", band.frequencyHz.toDouble())
                        put("gainDb", band.gainDb.toDouble())
                        put("q", band.q.toDouble())
                        put("type", band.type.name)
                        put("enabled", band.enabled)
                    }
                )
            }
            return arr.toString()
        }

        fun deserializeParametricBandsJson(raw: String): List<EqBandConfig> = runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<EqBandConfig>(arr.length().coerceAtMost(DspConfig.MAX_EQ_BANDS))
            for (i in 0 until minOf(arr.length(), DspConfig.MAX_EQ_BANDS)) {
                val obj = arr.optJSONObject(i) ?: continue
                val type = runCatching { EqFilterType.valueOf(obj.optString("type", "PEAKING")) }
                    .getOrDefault(EqFilterType.PEAKING)
                out.add(
                    EqBandConfig(
                        index = out.size,
                        frequencyHz = obj.optDouble("frequencyHz", 1000.0).toFloat().coerceIn(20f, 20000f),
                        gainDb = if (type.supportsGain) obj.optDouble("gainDb", 0.0).toFloat().coerceIn(-15f, 15f) else 0f,
                        q = obj.optDouble("q", 1.0).toFloat().coerceIn(0.1f, 18.0f),
                        type = type,
                        enabled = obj.optBoolean("enabled", true)
                    )
                )
            }
            out
        }.getOrDefault(emptyList())

        fun serializeParametricPresetsJson(presets: List<ParametricEqPreset>): String {
            val arr = JSONArray()
            presets.filterNot { it.isBuiltIn }.forEach { preset ->
                arr.put(
                    JSONObject().apply {
                        put("id", preset.id)
                        put("name", preset.name)
                        put("preAmpDb", preset.preAmpDb.toDouble())
                        put("bands", JSONArray(serializeParametricBandsJson(preset.bands)))
                    }
                )
            }
            return arr.toString()
        }

        fun deserializeParametricPresetsJson(raw: String): List<ParametricEqPreset> = runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<ParametricEqPreset>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name").trim()
                if (name.isEmpty()) continue
                val bandsRaw = obj.optJSONArray("bands")?.toString() ?: continue
                val bands = deserializeParametricBandsJson(bandsRaw)
                if (bands.isEmpty()) continue
                out.add(
                    ParametricEqPreset(
                        id = obj.optString("id").takeIf { it.isNotBlank() } ?: "user_$i",
                        name = name,
                        preAmpDb = obj.optDouble("preAmpDb", 0.0).toFloat().coerceIn(-18f, 6f),
                        bands = bands,
                        isBuiltIn = false
                    )
                )
            }
            out
        }.getOrDefault(emptyList())

        fun serializeDeviceProfilesJson(profiles: Map<String, DeviceDspProfile>): String {
            val arr = JSONArray()
            profiles.values.forEach { p ->
                arr.put(
                    JSONObject().apply {
                        put("deviceKey", p.deviceKey)
                        put("label", p.label)
                        put("eqEnabled", p.eqEnabled)
                        put("bandsSerialized", p.bandsSerialized)
                        put("preAmpDb", p.preAmpDb.toDouble())
                        put("crossfeedEnabled", p.crossfeedEnabled)
                        put("crossfeedLevel", p.crossfeedLevel.toDouble())
                        put("balance", p.balance.toDouble())
                    }
                )
            }
            return arr.toString()
        }

        fun parseDeviceProfilesJson(raw: String): Map<String, DeviceDspProfile> {
            if (raw.isBlank()) return emptyMap()
            return runCatching {
                val arr = JSONArray(raw)
                val map = LinkedHashMap<String, DeviceDspProfile>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val key = obj.optString("deviceKey")
                    if (key.isBlank()) continue
                    map[key] = DeviceDspProfile(
                        deviceKey = key,
                        label = obj.optString("label", "custom eq"),
                        eqEnabled = obj.optBoolean("eqEnabled", true),
                        bandsSerialized = obj.optString("bandsSerialized", ""),
                        preAmpDb = obj.optDouble("preAmpDb", 0.0).toFloat(),
                        crossfeedEnabled = obj.optBoolean("crossfeedEnabled", false),
                        crossfeedLevel = obj.optDouble("crossfeedLevel", 0.35).toFloat(),
                        balance = obj.optDouble("balance", 0.0).toFloat()
                    )
                }
                map
            }.getOrDefault(emptyMap())
        }
    }
}
