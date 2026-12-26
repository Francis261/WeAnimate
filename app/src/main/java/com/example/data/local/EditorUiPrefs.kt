package com.example.data.local

import android.content.Context
import com.example.ui.components.TimelineSheetMode

/**
 * Lightweight SharedPreferences store for editor workspace preferences that should
 * survive leaving and reopening a project (timeline zoom, sheet collapse mode, cloud sync time).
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

    companion object {
        private const val PREFS_NAME = "weanimate_editor_ui_prefs"
        private const val KEY_TIMELINE_ZOOM = "timeline_zoom"
        private const val KEY_TIMELINE_SHEET_MODE = "timeline_sheet_mode"
        private const val KEY_LAST_SYNC_PREFIX = "cloud_sync_ms_"
    }
}
