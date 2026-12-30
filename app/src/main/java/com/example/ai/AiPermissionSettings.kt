package com.example.ai

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * Permissions the user grants to the AI.
 *
 * [autoApproveDestructiveActions] grants the AI *full permission*: destructive tool calls
 * (clearing or deleting existing artwork, erasing regions, merging layers, flattening visible
 * layers) run immediately instead of pausing the task for an approval.
 *
 * The default is OFF, so the user is always asked before the AI destroys anything.
 */
data class AiPermissionSettings(
    val autoApproveDestructiveActions: Boolean = false,
) {
    val summary: String
        get() = if (autoApproveDestructiveActions) {
            "Full permission - destructive AI actions run without asking."
        } else {
            "The AI asks before it deletes or clears existing artwork."
        }
}

/**
 * Persists [AiPermissionSettings] in app-private storage, next to the provider configuration.
 *
 * The settings are intentionally NOT secret: they only decide whether the user has to confirm
 * destructive operations, so a plain JSON file is enough.
 */
class AiPermissionStore(private val storageDir: File) {

    constructor(context: Context) : this(
        storageDir = File(context.applicationContext.noBackupFilesDir, "ai_permissions"),
    )

    private val settingsFile: File get() = File(storageDir, "ai_permissions.json")

    fun load(): AiPermissionSettings {
        val file = settingsFile
        if (!file.exists()) return AiPermissionSettings()
        return runCatching {
            val json = JSONObject(file.readText())
            AiPermissionSettings(
                autoApproveDestructiveActions = json.optBoolean("autoApproveDestructiveActions", false),
            )
        }.getOrElse { AiPermissionSettings() }
    }

    fun save(settings: AiPermissionSettings) {
        runCatching {
            storageDir.mkdirs()
            val json = JSONObject()
            json.put("autoApproveDestructiveActions", settings.autoApproveDestructiveActions)
            val tmp = File(storageDir, "${settingsFile.name}.tmp")
            tmp.writeText(json.toString())
            if (!tmp.renameTo(settingsFile)) {
                settingsFile.writeText(json.toString())
                tmp.delete()
            }
        }
    }
}
