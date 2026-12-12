package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.CameraPresetConfig
import com.example.model.CaptureMode
import com.example.model.ColorPreset
import com.example.model.CustomPresetSlot
import com.example.model.GridMode
import com.example.model.SaveFormat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.luminaDataStore: DataStore<Preferences> by preferencesDataStore(name = "luminapro_prefs")

data class StoredCameraPrefs(
    val selfieMirror: Boolean = true,
    val silentShutter: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val saveFormat: SaveFormat = SaveFormat.JPEG_100,
    val dateStampEnabled: Boolean = false,
    val autoEnhance: Boolean = true,
    val smartHdr: Boolean = true,
    val c1: CameraPresetConfig? = null,
    val c2: CameraPresetConfig? = null,
    val c3: CameraPresetConfig? = null
)

class PresetPreferencesRepository(private val context: Context) {

    private object Keys {
        val SELFIE_MIRROR = booleanPreferencesKey("selfie_mirror")
        val SILENT_SHUTTER = booleanPreferencesKey("silent_shutter")
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
        val SAVE_FORMAT = stringPreferencesKey("save_format")
        val DATE_STAMP = booleanPreferencesKey("date_stamp_enabled")
        val AUTO_ENHANCE = booleanPreferencesKey("auto_enhance")
        val SMART_HDR = booleanPreferencesKey("smart_hdr")

        fun slotPrefix(slot: CustomPresetSlot) = slot.name.lowercase()
        fun slotMode(slot: CustomPresetSlot) = stringPreferencesKey("${slotPrefix(slot)}_mode")
        fun slotFront(slot: CustomPresetSlot) = booleanPreferencesKey("${slotPrefix(slot)}_front")
        fun slotMirror(slot: CustomPresetSlot) = booleanPreferencesKey("${slotPrefix(slot)}_mirror")
        fun slotBeauty(slot: CustomPresetSlot) = intPreferencesKey("${slotPrefix(slot)}_beauty")
        fun slotColor(slot: CustomPresetSlot) = stringPreferencesKey("${slotPrefix(slot)}_color")
        fun slotGrid(slot: CustomPresetSlot) = stringPreferencesKey("${slotPrefix(slot)}_grid")
        fun slotEnhance(slot: CustomPresetSlot) = booleanPreferencesKey("${slotPrefix(slot)}_enhance")
        fun slotStack(slot: CustomPresetSlot) = booleanPreferencesKey("${slotPrefix(slot)}_stack")
    }

    val preferencesFlow: Flow<StoredCameraPrefs> = context.luminaDataStore.data.map { prefs ->
        StoredCameraPrefs(
            selfieMirror = prefs[Keys.SELFIE_MIRROR] ?: true,
            silentShutter = prefs[Keys.SILENT_SHUTTER] ?: false,
            hapticsEnabled = prefs[Keys.HAPTICS] ?: true,
            saveFormat = prefs[Keys.SAVE_FORMAT]?.let { runCatching { SaveFormat.valueOf(it) }.getOrNull() }
                ?: SaveFormat.JPEG_100,
            dateStampEnabled = prefs[Keys.DATE_STAMP] ?: false,
            autoEnhance = prefs[Keys.AUTO_ENHANCE] ?: true,
            smartHdr = prefs[Keys.SMART_HDR] ?: true,
            c1 = readSlot(prefs, CustomPresetSlot.C1),
            c2 = readSlot(prefs, CustomPresetSlot.C2),
            c3 = readSlot(prefs, CustomPresetSlot.C3)
        )
    }

    private fun readSlot(prefs: Preferences, slot: CustomPresetSlot): CameraPresetConfig? {
        val modeStr = prefs[Keys.slotMode(slot)] ?: return null
        val mode = runCatching { CaptureMode.valueOf(modeStr) }.getOrNull() ?: CaptureMode.PHOTO
        val color = prefs[Keys.slotColor(slot)]?.let { runCatching { ColorPreset.valueOf(it) }.getOrNull() }
            ?: ColorPreset.NATURAL
        val grid = prefs[Keys.slotGrid(slot)]?.let { runCatching { GridMode.valueOf(it) }.getOrNull() }
            ?: GridMode.RULE_OF_THIRDS
        return CameraPresetConfig(
            mode = mode,
            isFrontCamera = prefs[Keys.slotFront(slot)] ?: false,
            selfieMirrorEnabled = prefs[Keys.slotMirror(slot)] ?: true,
            beautyStrength = prefs[Keys.slotBeauty(slot)] ?: 0,
            colorPreset = color,
            gridMode = grid,
            autoEnhanceEnabled = prefs[Keys.slotEnhance(slot)] ?: true,
            multiFrameStackEnabled = prefs[Keys.slotStack(slot)] ?: false
        )
    }

    suspend fun updateSettings(
        selfieMirror: Boolean? = null,
        silentShutter: Boolean? = null,
        hapticsEnabled: Boolean? = null,
        saveFormat: SaveFormat? = null,
        dateStampEnabled: Boolean? = null,
        autoEnhance: Boolean? = null,
        smartHdr: Boolean? = null
    ) {
        context.luminaDataStore.edit { prefs ->
            selfieMirror?.let { prefs[Keys.SELFIE_MIRROR] = it }
            silentShutter?.let { prefs[Keys.SILENT_SHUTTER] = it }
            hapticsEnabled?.let { prefs[Keys.HAPTICS] = it }
            saveFormat?.let { prefs[Keys.SAVE_FORMAT] = it.name }
            dateStampEnabled?.let { prefs[Keys.DATE_STAMP] = it }
            autoEnhance?.let { prefs[Keys.AUTO_ENHANCE] = it }
            smartHdr?.let { prefs[Keys.SMART_HDR] = it }
        }
    }

    suspend fun saveCustomSlot(slot: CustomPresetSlot, config: CameraPresetConfig) {
        context.luminaDataStore.edit { prefs ->
            prefs[Keys.slotMode(slot)] = config.mode.name
            prefs[Keys.slotFront(slot)] = config.isFrontCamera
            prefs[Keys.slotMirror(slot)] = config.selfieMirrorEnabled
            prefs[Keys.slotBeauty(slot)] = config.beautyStrength
            prefs[Keys.slotColor(slot)] = config.colorPreset.name
            prefs[Keys.slotGrid(slot)] = config.gridMode.name
            prefs[Keys.slotEnhance(slot)] = config.autoEnhanceEnabled
            prefs[Keys.slotStack(slot)] = config.multiFrameStackEnabled
        }
    }
}
