package com.example.ai.artist.director

import com.example.ai.artist.AiArtistWorkingMemory
import com.example.ai.artist.ArtistTaskState
import com.example.data.model.ProjectData
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Persistent checkpointing, interruption recovery, schema-versioned state loading,
 * and safe user-preserving task rollback for the AI Animation Director.
 *
 * Strictly guarantees rollback never deletes user-authored layers/elements or unrelated edits.
 */
object AiRecoveryManager {

    const val MEMORY_SCHEMA_VERSION = 2
    private const val MAX_CHECKPOINTS = 12
    private const val CHECKPOINTS_FILE = "director_checkpoints.json"
    private const val ACTIVE_PLAN_FILE = "active_director_plan.json"

    fun savePlan(dir: File, plan: AnimationPlan) {
        dir.mkdirs()
        val file = File(dir, ACTIVE_PLAN_FILE)
        val tmp = File(dir, "$ACTIVE_PLAN_FILE.tmp")
        tmp.writeText(AnimationPlan.toJson(plan))
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText())
            tmp.delete()
        }
    }

    fun loadPlan(dir: File, expectedProjectId: String = ""): AnimationPlan? {
        val file = File(dir, ACTIVE_PLAN_FILE)
        if (!file.exists()) return null
        val plan = runCatching { AnimationPlan.fromJson(file.readText()) }.getOrNull() ?: return null
        if (expectedProjectId.isNotBlank() && plan.projectId.isNotBlank() && plan.projectId != expectedProjectId) {
            return null
        }
        return plan
    }

    fun clearPlan(dir: File) {
        runCatching { File(dir, ACTIVE_PLAN_FILE).delete() }
    }

    fun saveCheckpoint(dir: File, checkpoint: DirectorCheckpoint): List<DirectorCheckpoint> {
        dir.mkdirs()
        val existing = loadCheckpoints(dir).filterNot { it.checkpointId == checkpoint.checkpointId }
        val updated = (existing + checkpoint).takeLast(MAX_CHECKPOINTS)
        persistCheckpoints(dir, updated)
        return updated
    }

    fun loadCheckpoints(dir: File, projectId: String = ""): List<DirectorCheckpoint> {
        val file = File(dir, CHECKPOINTS_FILE)
        if (!file.exists()) return emptyList()
        return runCatching {
            val root = JSONObject(file.readText())
            val arr = root.optJSONArray("checkpoints") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val pId = o.optString("projectId", "")
                    if (projectId.isNotBlank() && pId.isNotBlank() && pId != projectId) continue
                    val taskJson = o.optString("taskSnapshot", "")
                    if (taskJson.isBlank()) continue
                    val task = runCatching { AiArtistWorkingMemory.fromJson(taskJson) }.getOrNull() ?: continue
                    val planJson = o.optString("planSnapshot", "")
                    val plan = if (planJson.isNotBlank()) runCatching { AnimationPlan.fromJson(planJson) }.getOrNull() else null
                    add(
                        DirectorCheckpoint(
                            checkpointId = o.optString("checkpointId"),
                            kind = runCatching { DirectorCheckpointKind.valueOf(o.optString("kind")) }
                                .getOrDefault(DirectorCheckpointKind.COMPONENT_COMPLETE),
                            label = o.optString("label", "Checkpoint"),
                            projectId = pId,
                            projectRevision = o.optLong("projectRevision", 0L),
                            taskSnapshot = task,
                            planSnapshot = plan,
                            aiCreatedLayerIdsAtPoint = o.optJSONArray("aiCreatedLayerIdsAtPoint").toStringSet(),
                            aiCreatedElementIdsAtPoint = o.optJSONArray("aiCreatedElementIdsAtPoint").toStringSet(),
                            createdAtMs = o.optLong("createdAtMs", 0L),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun clearCheckpoints(dir: File) {
        runCatching { File(dir, CHECKPOINTS_FILE).delete() }
    }

    /**
     * Safely rolls back AI-authored changes created AFTER [checkpoint] without deleting any
     * user-authored layers/elements or touching unrelated layers.
     */
    fun rollbackToCheckpoint(
        currentProject: ProjectData,
        currentTask: ArtistTaskState,
        checkpoint: DirectorCheckpoint,
    ): Pair<Pair<ProjectData, ArtistTaskState>, DirectorRollbackResult> {
        val aiLayersToRemove = (currentTask.aiAuthoredLayerIds - checkpoint.aiCreatedLayerIdsAtPoint)
            .filter { id -> currentProject.layers.any { it.id == id } }
            .toSet()
        val aiElementsToRemove = currentTask.aiAuthoredElementIds - checkpoint.aiCreatedElementIdsAtPoint

        val preservedUserLayerIds = currentProject.layers
            .filter { it.id !in currentTask.aiAuthoredLayerIds }
            .map { it.id }
            .toSet()

        var removedElCount = 0
        val nextLayers = currentProject.layers
            .filterNot { layer -> layer.id in aiLayersToRemove }
            .map { layer ->
                if (aiElementsToRemove.isEmpty() || layer.id in preservedUserLayerIds && layer.frames.none { f -> f.elements.any { it.id in aiElementsToRemove } }) {
                    layer
                } else {
                    val cleanedFrames = layer.frames.map { f ->
                        val kept = f.elements.filterNot { el ->
                            val remove = el.id in aiElementsToRemove
                            if (remove) removedElCount++
                            remove
                        }
                        if (kept.size == f.elements.size) f else f.copy(elements = kept)
                    }
                    layer.copy(frames = cleanedFrames)
                }
            }

        val safeProject = if (nextLayers.isNotEmpty()) {
            currentProject.copy(layers = nextLayers)
        } else {
            currentProject // Never leave a project with zero layers
        }
        val restoredTask = checkpoint.taskSnapshot.copy(
            projectRevision = maxOf(currentTask.projectRevision, checkpoint.projectRevision),
            isPaused = true,
            isCompleted = false,
            lastOperation = "Rolled back to checkpoint: ${checkpoint.label}",
            lastReconciliationSummary = "Removed ${aiLayersToRemove.size} AI layer(s) and $removedElCount AI element(s); preserved ${preservedUserLayerIds.size} user layer(s).",
        )
        val result = DirectorRollbackResult(
            succeeded = true,
            checkpointId = checkpoint.checkpointId,
            restoredRevision = restoredTask.projectRevision,
            removedAiLayerIds = aiLayersToRemove,
            removedAiElementCount = removedElCount,
            preservedUserLayerIds = preservedUserLayerIds,
            message = restoredTask.lastReconciliationSummary,
        )
        return (safeProject to restoredTask) to result
    }

    /**
     * Rolls back the AI's work for the current task back to the earliest saved checkpoint
     * (or removes all AI-owned layers/elements when no earlier checkpoint exists) while
     * strictly preserving user-owned content.
     */
    fun rollbackAiTask(
        dir: File,
        currentProject: ProjectData,
        currentTask: ArtistTaskState,
    ): Pair<Pair<ProjectData, ArtistTaskState>, DirectorRollbackResult> {
        val earliest = loadCheckpoints(dir, currentProject.id).firstOrNull()
        if (earliest != null) {
            return rollbackToCheckpoint(currentProject, currentTask, earliest)
        }
        val emptyCp = DirectorCheckpoint(
            kind = DirectorCheckpointKind.PLAN_CREATED,
            label = "Task start",
            projectId = currentProject.id,
            projectRevision = 0L,
            taskSnapshot = currentTask.copy(
                aiAuthoredLayerIds = emptySet(),
                aiAuthoredElementIds = emptySet(),
            ),
            aiCreatedLayerIdsAtPoint = emptySet(),
            aiCreatedElementIdsAtPoint = emptySet(),
        )
        return rollbackToCheckpoint(currentProject, currentTask, emptyCp)
    }

    private fun persistCheckpoints(dir: File, list: List<DirectorCheckpoint>) {
        val root = JSONObject()
        root.put("schemaVersion", MEMORY_SCHEMA_VERSION)
        val arr = JSONArray()
        list.forEach { cp ->
            arr.put(
                JSONObject().apply {
                    put("checkpointId", cp.checkpointId)
                    put("kind", cp.kind.name)
                    put("label", cp.label)
                    put("projectId", cp.projectId)
                    put("projectRevision", cp.projectRevision)
                    put("taskSnapshot", AiArtistWorkingMemory.toJson(cp.taskSnapshot))
                    if (cp.planSnapshot != null) put("planSnapshot", AnimationPlan.toJson(cp.planSnapshot))
                    put("aiCreatedLayerIdsAtPoint", JSONArray(cp.aiCreatedLayerIdsAtPoint.toList()))
                    put("aiCreatedElementIdsAtPoint", JSONArray(cp.aiCreatedElementIdsAtPoint.toList()))
                    put("createdAtMs", cp.createdAtMs)
                }
            )
        }
        root.put("checkpoints", arr)
        val file = File(dir, CHECKPOINTS_FILE)
        val tmp = File(dir, "$CHECKPOINTS_FILE.tmp")
        tmp.writeText(root.toString())
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText())
            tmp.delete()
        }
    }

    private fun JSONArray?.toStringSet(): Set<String> {
        if (this == null) return emptySet()
        return buildSet {
            for (i in 0 until length()) {
                val v = optString(i, "")
                if (v.isNotBlank()) add(v)
            }
        }
    }
}
