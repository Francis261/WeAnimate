package com.example.cloud

import com.example.data.model.ProjectData
import java.io.File

/**
 * High-level status surfaced in the editor top bar so users always know whether
 * their animation is local-only, backed up, syncing, or referencing local/missing media files.
 */
enum class CloudSyncStatus {
    LOCAL_ONLY,
    SYNCING,
    SYNCED,
    MEDIA_WARNING,
    ERROR,
}

/**
 * Inspects a [ProjectData] graph for external device-local media files (audio, voiceover,
 * SFX, reference images, background/video frames) that either don't exist locally or won't
 * automatically travel with a JSON-only cloud backup.
 */
object CloudMediaInspector {

    data class MediaAudit(
        val totalReferencedFiles: Int,
        val missingPaths: List<String>,
        val localOnlyLabels: List<String>,
    ) {
        val hasWarnings: Boolean get() = missingPaths.isNotEmpty()
        val hasLocalOnlyMedia: Boolean get() = localOnlyLabels.isNotEmpty()
    }

    fun inspect(project: ProjectData, fileExists: (String) -> Boolean = { File(it).exists() }): MediaAudit {
        val seenPaths = linkedSetOf<String>()
        val missing = mutableListOf<String>()
        val localOnly = mutableListOf<String>()

        fun checkPath(path: String?, label: String) {
            if (path.isNullOrBlank()) return
            if (!seenPaths.add(path)) return
            if (!fileExists(path)) {
                missing.add(label)
            } else {
                localOnly.add(label)
            }
        }

        project.audioTrack?.let { checkPath(it.filePath, "Audio: ${it.displayName}") }
        project.voiceoverTrack?.let { checkPath(it.filePath, "Voiceover: ${it.displayName}") }
        project.sfxClips.forEach { checkPath(it.filePath, "SFX: ${it.displayName}") }
        checkPath(project.referenceImagePath, "Reference image")

        project.layers.forEach { layer ->
            checkPath(layer.staticImagePath, "Layer image: ${layer.name}")
            layer.frames.forEachIndexed { idx, frame ->
                checkPath(frame.backgroundImagePath, "${layer.name} F${idx + 1} image")
                frame.elements.forEach { el ->
                    checkPath(el.fillBitmapPath, "${layer.name} F${idx + 1} fill")
                }
            }
        }

        return MediaAudit(
            totalReferencedFiles = seenPaths.size,
            missingPaths = missing,
            localOnlyLabels = localOnly,
        )
    }

    fun resolveTopBarStatus(
        isSyncing: Boolean,
        hasError: Boolean,
        lastSyncedMs: Long?,
        missingMediaCount: Int,
    ): CloudSyncStatus = when {
        isSyncing -> CloudSyncStatus.SYNCING
        hasError -> CloudSyncStatus.ERROR
        missingMediaCount > 0 -> CloudSyncStatus.MEDIA_WARNING
        lastSyncedMs != null -> CloudSyncStatus.SYNCED
        else -> CloudSyncStatus.LOCAL_ONLY
    }
}
