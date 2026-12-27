package com.example.data.local

import android.content.Context
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.SavedFxPreset
import com.example.ui.components.TimelineSheetMode
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lightweight SharedPreferences store for editor workspace preferences that should
 * survive leaving and reopening a project (timeline zoom, sheet collapse mode,
 * cloud sync time, and reusable FX presets).
 */
class EditorUiPrefs(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadTimelineZoom(defaultZoom: Float = 1f): Float =
        prefs.getFloat(KEY_TIMELINE_ZOOM, defaultZoom).coerceIn(0.6f, 2.5f)

    fun saveTimelineZoom(zoom: Float) {
        prefs.edit().putFloat(KEY_TIMELINE_ZOOM, zoom.coerceIn(0.6f, 2.5f)).apply()
    }

    fun loadTimelineSheetMode(defaultMode: TimelineSheetMode = TimelineSheetMode.NORMAL): TimelineSheetMode {
        val raw = prefs.getString(KEY_TIMELINE_SHEET_MODE, null) ?: return defaultMode
        return TimelineSheetMode.entries.firstOrNull { it.name == raw } ?: defaultMode
    }

    fun saveTimelineSheetMode(mode: TimelineSheetMode) {
        prefs.edit().putString(KEY_TIMELINE_SHEET_MODE, mode.name).apply()
    }

    fun loadLastCloudSyncMs(projectId: String): Long? {
        val v = prefs.getLong("${KEY_LAST_SYNC_PREFIX}$projectId", -1L)
        return if (v > 0L) v else null
    }

    fun saveLastCloudSyncMs(projectId: String, timestampMs: Long) {
        prefs.edit().putLong("${KEY_LAST_SYNC_PREFIX}$projectId", timestampMs).apply()
    }

    fun loadFxPresets(): List<SavedFxPreset> {
        val raw = prefs.getString(KEY_FX_PRESETS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val fxObj = o.optJSONObject("fx") ?: continue
                    val name = o.optString("name", "").trim()
                    if (name.isEmpty()) continue
                    add(
                        SavedFxPreset(
                            id = o.optString("id"),
                            name = name,
                            effects = AnimationJsonSerializer.parseLayerEffects(fxObj),
                            createdAt = o.optLong("ts", 0L),
                            defaultTagName = o.optString("tag", "").takeIf { it.isNotBlank() },
                            savedToAssets = o.optBoolean("asset", false),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveFxPresets(presets: List<SavedFxPreset>) {
        val arr = JSONArray()
        presets.take(50).forEach { preset ->
            arr.put(
                JSONObject().apply {
                    put("id", preset.id)
                    put("name", preset.name.trim().take(28))
                    put("ts", preset.createdAt)
                    put("fx", AnimationJsonSerializer.serializeLayerEffects(preset.effects))
                    if (!preset.defaultTagName.isNullOrBlank()) put("tag", preset.defaultTagName.trim().take(24))
                    if (preset.savedToAssets) put("asset", true)
                }
            )
        }
        prefs.edit().putString(KEY_FX_PRESETS, arr.toString()).apply()
    }

    fun loadRecentColors(): List<Long> {
        val raw = prefs.getString(KEY_RECENT_COLORS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(',')
            .mapNotNull { it.trim().toLongOrNull() }
            .distinct()
            .take(MAX_RECENT_COLORS)
    }

    fun recordRecentColor(argb: Long) {
        val opaque = (argb and 0x00FFFFFFL) or 0xFF000000L
        val updated = (listOf(opaque) + loadRecentColors().filter { it != opaque }).take(MAX_RECENT_COLORS)
        prefs.edit().putString(KEY_RECENT_COLORS, updated.joinToString(",")).apply()
    }

    fun loadAiModelId(defaultId: String = "gemini-4-hydrogen"): String =
        prefs.getString(KEY_AI_MODEL_ID, defaultId).orEmpty().ifBlank { defaultId }

    fun saveAiModelId(modelId: String) {
        prefs.edit().putString(KEY_AI_MODEL_ID, modelId.trim()).apply()
    }

    fun loadAiImageModelId(defaultId: String = "gemini-nano-banana-2.1"): String =
        prefs.getString(KEY_AI_IMAGE_MODEL_ID, defaultId).orEmpty().ifBlank { defaultId }

    fun saveAiImageModelId(modelId: String) {
        prefs.edit().putString(KEY_AI_IMAGE_MODEL_ID, modelId.trim()).apply()
    }

    fun loadAiChatMode(defaultMode: String = "DRAW"): String =
        prefs.getString(KEY_AI_CHAT_MODE, defaultMode).orEmpty().ifBlank { defaultMode }

    fun saveAiChatMode(modeName: String) {
        prefs.edit().putString(KEY_AI_CHAT_MODE, modeName.trim().uppercase()).apply()
    }

    companion object {
        private const val PREFS_NAME = "weanimate_editor_ui_prefs"
        private const val KEY_TIMELINE_ZOOM = "timeline_zoom"
        private const val KEY_TIMELINE_SHEET_MODE = "timeline_sheet_mode"
        private const val KEY_LAST_SYNC_PREFIX = "cloud_sync_ms_"
        private const val KEY_FX_PRESETS = "saved_fx_presets_json"
        private const val KEY_RECENT_COLORS = "recent_custom_colors_csv"
        private const val KEY_AI_MODEL_ID = "ai_selected_model_id"
        private const val KEY_AI_IMAGE_MODEL_ID = "ai_selected_image_model_id"
        private const val KEY_AI_CHAT_MODE = "ai_selected_chat_mode"
        private const val MAX_RECENT_COLORS = 12
    }
}
