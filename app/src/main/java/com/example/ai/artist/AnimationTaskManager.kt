package com.example.ai.artist

import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.ProjectData
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

/**
 * Explicit lifecycle status for a logical animation task or layer component.
 */
enum class AnimationTaskStatus(val label: String) {
    NOT_STARTED("Not started"),
    IN_PROGRESS("In progress"),
    BLOCKED("Blocked"),
    NEEDS_REVIEW("Needs review"),
    COMPLETED("Completed"),
}

/**
 * Rich identity and frame-progress record for a layer tracked by the Native AI Artist.
 * Always keyed by the real [LayerData.id] in [ProjectData].
 */
data class LayerRegistryEntry(
    val layerId: String,
    val name: String,
    val purpose: String = "",
    val characterOrObject: String = "",
    val orderIndex: Int = 0,
    val taskId: String = "",
    val frameStart: Int = 0,
    val frameEnd: Int = 0,
    val completedFrames: Set<Int> = emptySet(),
    val populatedFrames: Set<Int> = emptySet(),
    val status: AnimationTaskStatus = AnimationTaskStatus.NOT_STARTED,
    val isVisible: Boolean = true,
    val isLocked: Boolean = false,
    val isEditable: Boolean = true,
)

/**
 * Logical animation work unit that survives model turns, retries, context compression,
 * and interruptions. Prevents abandoning unfinished components or duplicating layers.
 *
 * Frame state separation:
 * - [populatedFrames] tracks frames that merely contain visible artwork (even 1 stroke).
 * - [completedFrames] tracks frames whose intended drawing work is authoritatively finished.
 * - [verifiedFrames] tracks frames that also passed technical execution verification.
 * - [expectedLayerId] remembers the originally bound layer ID even if deleted so reconciliation
 *   blocks instead of silently selecting an unrelated layer.
 */
data class AnimationTaskComponent(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val layerId: String = "",
    val layerName: String,
    val purpose: String = "",
    val characterOrObject: String = "",
    val frameStart: Int = 0,
    val frameEnd: Int = 0,
    val keyFrames: List<Int> = emptyList(),
    val completedFrames: Set<Int> = emptySet(),
    val populatedFrames: Set<Int> = emptySet(),
    val verifiedFrames: Set<Int> = emptySet(),
    val expectedLayerId: String = "",
    val dependencies: List<String> = emptyList(),
    val requiresIndependentLayer: Boolean = false,
    val status: AnimationTaskStatus = AnimationTaskStatus.NOT_STARTED,
    val outstandingCorrections: List<String> = emptyList(),
) {
    val totalPlannedFrames: Int
        get() = (frameEnd - frameStart + 1).coerceAtLeast(1)

    val completedFrameCount: Int
        get() = completedFrames.count { it in frameStart..frameEnd }

    val nextIncompleteFrame: Int?
        get() = (frameStart..frameEnd).firstOrNull { it !in completedFrames }
}

/**
 * Persistent idempotency ledger entry for executed side-effecting tool operations.
 */
data class OperationRecord(
    val operationId: String,
    val signature: String,
    val toolName: String,
    val returnedLayerId: String = "",
    val frameIndex: Int = -1,
    val timestampMs: Long = System.currentTimeMillis(),
    val succeeded: Boolean = true,
    val summary: String = "",
)

/**
 * Diagnostic summary returned whenever task memory is reconciled with real [ProjectData].
 */
data class ReconciliationReport(
    val missingLayerIds: List<String> = emptyList(),
    val renamedLayers: List<String> = emptyList(),
    val duplicateLayerNames: Map<String, List<String>> = emptyMap(),
    val discoveredProjectLayers: List<String> = emptyList(),
    val staleRevisionDetected: Boolean = false,
    val driftedFrameCounts: List<String> = emptyList(),
    val actionsTaken: List<String> = emptyList(),
) {
    val hasIssues: Boolean
        get() = missingLayerIds.isNotEmpty() || duplicateLayerNames.isNotEmpty() || staleRevisionDetected

    fun toSummaryLine(): String {
        val parts = mutableListOf<String>()
        if (discoveredProjectLayers.isNotEmpty()) parts.add("registered ${discoveredProjectLayers.size} existing layer(s)")
        if (renamedLayers.isNotEmpty()) parts.add("synced ${renamedLayers.size} rename(s)")
        if (missingLayerIds.isNotEmpty()) parts.add("${missingLayerIds.size} missing layer(s)")
        if (duplicateLayerNames.isNotEmpty()) parts.add("${duplicateLayerNames.size} duplicate name group(s)")
        if (driftedFrameCounts.isNotEmpty()) parts.add("${driftedFrameCounts.size} frame count sync(s)")
        if (staleRevisionDetected) parts.add("reconciled newer project revision")
        return parts.joinToString("; ")
    }
}

/**
 * Single source of truth inside Native AI Artist for persistent animation task planning,
 * stable [LayerData.id] identity & reuse, idempotency checking, project-state reconciliation,
 * and previous-frame geometric continuity. Does NOT store a competing layer list—[ProjectData]
 * always remains the authoritative document model.
 */
object AnimationTaskManager {

    private const val MAX_LEDGER_SIZE = 150
    private val TRAILING_DUP_SUFFIX = Regex("(?:\\s*\\(\\d+\\)|\\s+copy(?:\\s+\\d+)?|\\s+v?\\d+|_\\d+|_copy)$", RegexOption.IGNORE_CASE)

    fun normalizeLayerKey(raw: String): String {
        var s = raw.trim().lowercase(Locale.ROOT)
        if (s.isEmpty()) return ""
        while (true) {
            val stripped = s.replace(TRAILING_DUP_SUFFIX, "").trim()
            if (stripped == s || stripped.isEmpty()) break
            s = stripped
        }
        return s.replace(Regex("\\s+"), " ")
    }

    fun inferPurpose(name: String, role: String = ""): String {
        val r = role.trim().uppercase(Locale.ROOT)
        if (r in setOf("BACKGROUND", "SKETCH", "BASE_COLOR", "LINE_ART", "SHADING", "HIGHLIGHT", "DETAILS", "FX", "POLISH")) {
            return r
        }
        val n = name.lowercase(Locale.ROOT)
        return when {
            listOf("bg", "background", "sky", "backdrop", "scene", "dojo", "city", "forest").any { it in n } -> "BACKGROUND"
            listOf("sketch", "rough", "guide", "construction").any { it in n } -> "SKETCH"
            listOf("shade", "shadow", "cel").any { it in n } -> "SHADING"
            listOf("highlight", "rim", "specular", "glow").any { it in n } -> "HIGHLIGHT"
            listOf("line", "ink", "contour", "outline").any { it in n } -> "LINE_ART"
            listOf("fx", "effect", "particle", "spark", "smoke", "dust", "speed", "burst", "motion").any { it in n } -> "FX"
            listOf("scarf", "cape", "hair", "ribbon", "cloth", "tail", "cloak").any { it in n } -> "SECONDARY_MOTION"
            listOf("prop", "table", "chair", "sword", "weapon", "item").any { it in n } -> "PROP"
            listOf("body", "torso", "hero", "ninja", "char", "character", "base", "color", "flat").any { it in n } -> "BASE_COLOR"
            else -> "DETAILS"
        }
    }

    /**
     * True when a task describes static environment artwork that must stay identical on
     * every frame of the shot (backgrounds, skies, ground planes, tables, rooms).
     */
    fun isStaticEnvironmentTask(purpose: String = "", layerName: String = ""): Boolean {
        if (purpose.equals("BACKGROUND", ignoreCase = true)) return true
        if (purpose.equals("ENVIRONMENT", ignoreCase = true)) return true
        return AiArtistQualityPolicy.isStaticEnvironmentLayer(layerName, purpose)
    }

    fun populatedFrameIndices(layer: LayerData): Set<Int> {
        val out = linkedSetOf<Int>()
        layer.frames.forEachIndexed { idx, frame ->
            if (frameHasVisibleArtwork(frame)) out.add(idx)
        }
        return out
    }

    fun frameHasVisibleArtwork(frame: FrameData): Boolean =
        !frame.backgroundImagePath.isNullOrBlank() ||
            frame.elements.any { !it.isHidden && !it.isEraser && it.points.isNotEmpty() }

    fun detectDuplicateLayers(project: ProjectData): Map<String, List<String>> =
        project.layers
            .groupBy { normalizeLayerKey(it.name) }
            .filter { (key, list) -> key.isNotEmpty() && list.size > 1 }
            .mapValues { (_, list) -> list.map { "${it.name} (${it.id})" } }

    /**
     * Converts stage-level plans into structured [AnimationTaskComponent] records aligned with
     * the actual project frame count and any pre-existing layers.
     */
    fun buildInitialAnimationTasks(
        stages: List<ArtistStage>,
        project: ProjectData,
        existingEntries: Map<String, LayerRegistryEntry> = emptyMap(),
    ): List<AnimationTaskComponent> {
        val maxFrame = (project.frameCount - 1).coerceAtLeast(0)
        val out = mutableListOf<AnimationTaskComponent>()
        stages.forEachIndexed { idx, st ->
            val purpose = inferPurpose(st.targetLayerName, st.layerRole.name)
            // A static environment layer (backdrop / ground / table / room / sky) holds the
            // SAME artwork on every frame. It must therefore be planned and reviewed as a
            // single reference frame instead of being walked frame-by-frame, which is what
            // used to make the AI redraw the background on every frame of the shot.
            val isStaticEnv = isStaticEnvironmentTask(purpose, st.targetLayerName)
            val isStaticBg = purpose == "BACKGROUND"
            val reqIndependent = purpose in setOf("BACKGROUND", "FX", "SECONDARY_MOTION", "PROP", "SHADING", "HIGHLIGHT", "LINE_ART")
            val match = existingEntries.values.firstOrNull {
                it.name.equals(st.targetLayerName.trim(), ignoreCase = true) ||
                    (it.name.isNotBlank() && normalizeLayerKey(it.name) == normalizeLayerKey(st.targetLayerName))
            } ?: project.layers.firstOrNull {
                it.name.equals(st.targetLayerName.trim(), ignoreCase = true) ||
                    normalizeLayerKey(it.name) == normalizeLayerKey(st.targetLayerName)
            }?.let { l ->
                val pop = populatedFrameIndices(l)
                LayerRegistryEntry(
                    layerId = l.id,
                    name = l.name,
                    purpose = inferPurpose(l.name, st.layerRole.name),
                    orderIndex = project.layers.indexOf(l),
                    frameStart = 0,
                    frameEnd = maxFrame,
                    completedFrames = emptySet(),
                    populatedFrames = pop,
                    status = if (pop.isNotEmpty()) AnimationTaskStatus.IN_PROGRESS else AnimationTaskStatus.NOT_STARTED,
                    isVisible = l.isVisible,
                    isLocked = l.isLocked,
                    isEditable = !l.isLocked,
                )
            }
            val popFrames = match?.populatedFrames.orEmpty()
            val completed = match?.completedFrames.orEmpty()
            val status = when {
                st.status == ArtistStageStatus.COMPLETED -> AnimationTaskStatus.COMPLETED
                st.status == ArtistStageStatus.NEEDS_MANUAL_REVIEW -> AnimationTaskStatus.BLOCKED
                st.status == ArtistStageStatus.NEEDS_REVISION -> AnimationTaskStatus.NEEDS_REVIEW
                completed.isNotEmpty() || popFrames.isNotEmpty() || st.status == ArtistStageStatus.IN_PROGRESS -> AnimationTaskStatus.IN_PROGRESS
                else -> AnimationTaskStatus.NOT_STARTED
            }
            val deps = if (idx > 0 && !isStaticBg) listOf(stages[idx - 1].id) else emptyList()
            val keyFrames = if (isStaticEnv) {
                listOf(0)
            } else if (maxFrame >= 3) {
                listOf(0, maxFrame / 4, maxFrame / 2, (maxFrame * 3) / 4, maxFrame).distinct()
            } else {
                (0..maxFrame).toList()
            }
            val taskFrameStart = 0
            val taskFrameEnd = if (isStaticEnv) 0 else maxFrame
            out.add(
                AnimationTaskComponent(
                    id = st.id,
                    title = st.title,
                    layerId = match?.layerId.orEmpty(),
                    layerName = match?.name ?: st.targetLayerName,
                    purpose = purpose,
                    frameStart = taskFrameStart,
                    frameEnd = taskFrameEnd,
                    keyFrames = keyFrames,
                    completedFrames = completed,
                    populatedFrames = popFrames,
                    expectedLayerId = match?.layerId.orEmpty(),
                    dependencies = deps,
                    requiresIndependentLayer = reqIndependent,
                    status = status,
                )
            )
        }
        return out
    }

    /**
     * Reconciles persistent task state and layer registry against the real [ProjectData].
     * Preserves user edits, catches renames/deletions/duplicates, and refreshes frame counts.
     */
    fun reconcile(
        task: ArtistTaskState,
        project: ProjectData,
        currentRevision: Long = task.projectRevision,
    ): Pair<ArtistTaskState, ReconciliationReport> {
        val layersById = project.layers.associateBy { it.id }
        val maxFrame = (project.frameCount - 1).coerceAtLeast(0)
        val missingIds = mutableListOf<String>()
        val renamed = mutableListOf<String>()
        val discovered = mutableListOf<String>()
        val driftedFrames = mutableListOf<String>()
        val actions = mutableListOf<String>()

        val staleRev = currentRevision > task.projectRevision && task.projectRevision > 0L
        if (staleRev) {
            actions.add("Synced project revision ${task.projectRevision} -> $currentRevision")
        }

        val nextEntries = linkedMapOf<String, LayerRegistryEntry>()
        // 1. Reconcile previously tracked entries against live layers
        for ((id, entry) in task.layerEntries) {
            val live = layersById[id]
            if (live == null) {
                missingIds.add(id)
                actions.add("Detected removed layer \"${entry.name}\" ($id)")
                continue
            }
            val liveIdx = project.layers.indexOfFirst { it.id == id }
            if (live.name != entry.name) {
                renamed.add("${entry.name} -> ${live.name}")
                actions.add("Synced layer rename \"${entry.name}\" -> \"${live.name}\"")
            }
            val liveFrames = populatedFrameIndices(live)
            if (liveFrames != entry.populatedFrames) {
                driftedFrames.add("${live.name}: ${entry.populatedFrames.size} -> ${liveFrames.size}F")
            }
            val fStart = entry.frameStart.coerceIn(0, maxFrame)
            val fEnd = if (entry.frameEnd > 0) entry.frameEnd.coerceIn(fStart, maxFrame) else maxFrame
            val needed = (fEnd - fStart + 1).coerceAtLeast(1)
            // Keep completedFrames strictly as confirmed-complete frames still populated on disk!
            val confirmedDone = entry.completedFrames.filter { it in liveFrames && it in fStart..fEnd }.toSet()
            val doneCount = confirmedDone.size
            val nextStatus = when {
                live.isLocked && entry.status != AnimationTaskStatus.COMPLETED -> AnimationTaskStatus.BLOCKED
                entry.status == AnimationTaskStatus.COMPLETED && doneCount >= needed -> AnimationTaskStatus.COMPLETED
                doneCount >= needed && liveFrames.isNotEmpty() -> AnimationTaskStatus.NEEDS_REVIEW
                liveFrames.isNotEmpty() || doneCount > 0 -> AnimationTaskStatus.IN_PROGRESS
                entry.status == AnimationTaskStatus.BLOCKED -> AnimationTaskStatus.NOT_STARTED
                else -> entry.status
            }
            nextEntries[id] = entry.copy(
                name = live.name,
                purpose = entry.purpose.ifBlank { inferPurpose(live.name) },
                orderIndex = liveIdx,
                frameStart = fStart,
                frameEnd = fEnd,
                completedFrames = confirmedDone,
                populatedFrames = liveFrames,
                status = nextStatus,
                isVisible = live.isVisible,
                isLocked = live.isLocked,
                isEditable = !live.isLocked,
            )
        }

        // 2. Discover any project layers not yet tracked (including user-authored/pre-existing layers)
        project.layers.forEachIndexed { idx, live ->
            if (live.id !in nextEntries) {
                val liveFrames = populatedFrameIndices(live)
                val status = if (liveFrames.isNotEmpty()) AnimationTaskStatus.IN_PROGRESS else AnimationTaskStatus.NOT_STARTED
                nextEntries[live.id] = LayerRegistryEntry(
                    layerId = live.id,
                    name = live.name,
                    purpose = inferPurpose(live.name),
                    orderIndex = idx,
                    frameStart = 0,
                    frameEnd = maxFrame,
                    completedFrames = emptySet(),
                    populatedFrames = liveFrames,
                    status = status,
                    isVisible = live.isVisible,
                    isLocked = live.isLocked,
                    isEditable = !live.isLocked,
                )
                discovered.add(live.name)
            }
        }

        // 3. Reconcile legacy layerRegistry map (name/role -> layerId), keeping only live IDs
        val nextLegacyReg = linkedMapOf<String, String>()
        task.layerRegistry.forEach { (k, v) ->
            if (v in layersById) nextLegacyReg[k] = v
        }
        nextEntries.values.forEach { e ->
            nextLegacyReg[e.name] = e.layerId
            if (e.purpose.isNotBlank() && e.purpose !in nextLegacyReg) {
                nextLegacyReg[e.purpose] = e.layerId
            }
        }

        // 4. Reconcile AnimationTaskComponent list
        val baseTasks = if (task.animationTasks.isNotEmpty()) {
            task.animationTasks
        } else if (task.stages.isNotEmpty()) {
            buildInitialAnimationTasks(task.stages, project, nextEntries)
        } else {
            emptyList()
        }
        val nextTasks = baseTasks.map { comp ->
            val boundId = comp.expectedLayerId.ifBlank { comp.layerId }
            val boundLayer = if (boundId.isNotBlank()) {
                // Strict identity: if a layer ID was bound and removed, NEVER silently hijack another layer by name!
                layersById[boundId]
            } else {
                project.layers.firstOrNull { it.name.equals(comp.layerName.trim(), ignoreCase = true) }
                    ?: project.layers.firstOrNull { normalizeLayerKey(it.name) == normalizeLayerKey(comp.layerName) && comp.layerName.isNotBlank() }
            }
            if (boundLayer != null) {
                val livePopulated = populatedFrameIndices(boundLayer)
                val fStart = comp.frameStart.coerceIn(0, maxFrame)
                val fEnd = if (comp.frameEnd > 0) comp.frameEnd.coerceIn(fStart, maxFrame) else maxFrame
                val needed = (fEnd - fStart + 1).coerceAtLeast(1)
                // NEVER equate populated frames with completed frames!
                val confirmedDone = comp.completedFrames.filter { it in livePopulated && it in fStart..fEnd }.toSet()
                val confirmedVerified = comp.verifiedFrames.filter { it in livePopulated && it in fStart..fEnd }.toSet()
                val nextStatus = when {
                    boundLayer.isLocked && comp.status != AnimationTaskStatus.COMPLETED -> AnimationTaskStatus.BLOCKED
                    comp.status == AnimationTaskStatus.COMPLETED && confirmedDone.size >= needed -> AnimationTaskStatus.COMPLETED
                    comp.outstandingCorrections.isNotEmpty() -> AnimationTaskStatus.NEEDS_REVIEW
                    confirmedDone.size >= needed && confirmedVerified.size >= needed -> AnimationTaskStatus.NEEDS_REVIEW
                    livePopulated.any { it in fStart..fEnd } || confirmedDone.isNotEmpty() -> AnimationTaskStatus.IN_PROGRESS
                    comp.status == AnimationTaskStatus.BLOCKED -> AnimationTaskStatus.NOT_STARTED
                    else -> comp.status
                }
                comp.copy(
                    layerId = boundLayer.id,
                    expectedLayerId = comp.expectedLayerId.ifBlank { boundLayer.id },
                    layerName = boundLayer.name,
                    frameStart = fStart,
                    frameEnd = fEnd,
                    completedFrames = confirmedDone,
                    populatedFrames = livePopulated.filter { it in fStart..fEnd }.toSet(),
                    verifiedFrames = confirmedVerified,
                    status = nextStatus,
                )
            } else if (boundId.isNotBlank()) {
                // Previously bound layer disappeared: ALWAYS BLOCK, preserve expectedLayerId, and never select another layer!
                val missingNote = "Missing target layer \"${comp.layerName}\" ($boundId) — reconciliation or manual review required."
                if (boundId !in missingIds) missingIds.add(boundId)
                actions.add("Blocked component \"${comp.title}\" — target layer $boundId missing")
                comp.copy(
                    layerId = "",
                    expectedLayerId = boundId,
                    completedFrames = emptySet(),
                    populatedFrames = emptySet(),
                    verifiedFrames = emptySet(),
                    status = AnimationTaskStatus.BLOCKED,
                    outstandingCorrections = (comp.outstandingCorrections + missingNote).distinct().takeLast(6),
                )
            } else {
                comp.copy(
                    frameStart = comp.frameStart.coerceIn(0, maxFrame),
                    frameEnd = if (comp.frameEnd > 0) comp.frameEnd.coerceIn(0, maxFrame) else maxFrame,
                )
            }
        }

        val hasBlockedMissingTask = nextTasks.any { it.status == AnimationTaskStatus.BLOCKED && it.expectedLayerId.isNotBlank() && it.layerId.isBlank() }
        val resolvedActiveLayerId = when {
            task.activeLayerId != null && task.activeLayerId in layersById -> task.activeLayerId
            hasBlockedMissingTask -> null // Never silently fall back to an unrelated layer!
            else -> nextTasks.firstOrNull { it.status == AnimationTaskStatus.IN_PROGRESS && it.layerId in layersById }?.layerId
                ?: project.layers.lastOrNull()?.id
        }
        val dupes = detectDuplicateLayers(project)
        val report = ReconciliationReport(
            missingLayerIds = missingIds,
            renamedLayers = renamed,
            duplicateLayerNames = dupes,
            discoveredProjectLayers = discovered,
            staleRevisionDetected = staleRev,
            driftedFrameCounts = driftedFrames,
            actionsTaken = actions,
        )
        val reconciledBase = task.copy(
            layerRegistry = nextLegacyReg,
            layerEntries = nextEntries,
            animationTasks = nextTasks,
            activeLayerId = resolvedActiveLayerId,
            activeFrameIndex = task.activeFrameIndex.coerceIn(0, maxFrame),
            projectRevision = max(task.projectRevision, currentRevision),
            lastReconciliationSummary = report.toSummaryLine().ifBlank { task.lastReconciliationSummary },
        )
        val progressLabel = formatProgressLabel(reconciledBase, project)
        return reconciledBase.copy(lastProgressLabel = progressLabel) to report
    }

    /**
     * Strict layer-reuse resolver prioritizing stable [LayerData.id] before exact name,
     * normalized duplicate-free name, and compatible purpose/character matching.
     */
    fun findReusableLayer(
        project: ProjectData,
        task: ArtistTaskState,
        requestedLayerId: String = "",
        requestedName: String = "",
        purpose: String = "",
        role: String = "",
        characterOrObject: String = "",
        allowIndependentCreate: Boolean = false,
    ): LayerData? {
        if (project.layers.isEmpty()) return null
        val byId = project.layers.associateBy { it.id }

        // 1. Explicit stable layerId
        val cleanId = requestedLayerId.trim()
        if (cleanId.isNotEmpty()) {
            byId[cleanId]?.let { return it }
        }

        // 2. Active task registry entry for requested name/role
        val cleanName = requestedName.trim()
        if (cleanName.isNotEmpty()) {
            task.layerRegistry[cleanName]?.let { regId -> byId[regId]?.let { return it } }
            project.layers.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }?.let { return it }
        }

        // 3. Normalized name (catches "Body", "Body 2", "body_copy", "Body (1)")
        val normReq = normalizeLayerKey(cleanName)
        if (normReq.isNotEmpty() && !allowIndependentCreate) {
            project.layers.firstOrNull { normalizeLayerKey(it.name) == normReq }?.let { return it }
        }

        // 4. Role registry match (only when name didn't ask for a distinct secondary element)
        val effectivePurpose = purpose.trim().uppercase(Locale.ROOT)
            .ifBlank { role.trim().uppercase(Locale.ROOT) }
        val reqPurposeInferred = if (cleanName.isNotEmpty()) inferPurpose(cleanName, effectivePurpose) else effectivePurpose
        val reqIsDistinctSecondary = normReq.isNotEmpty() &&
            project.layers.none { normalizeLayerKey(it.name) == normReq } &&
            reqPurposeInferred == "SECONDARY_MOTION"
        if (effectivePurpose.isNotEmpty() && !allowIndependentCreate && !reqIsDistinctSecondary) {
            task.layerEntries.values.firstOrNull { entry ->
                entry.layerId in byId &&
                    entry.isEditable &&
                    entry.purpose.equals(effectivePurpose, ignoreCase = true) &&
                    (characterOrObject.isBlank() || entry.characterOrObject.isBlank() ||
                        entry.characterOrObject.equals(characterOrObject, ignoreCase = true)) &&
                    (normReq.isEmpty() || normalizeLayerKey(entry.name) == normReq || entry.purpose == "BACKGROUND")
            }?.let { return byId[it.layerId] }
        }

        // 5. Paraphrased / shortened name match against active task layer or unique compatible layer
        // (e.g. "Ninja" vs "Ninja Body") — never merges independent FX/secondary/background layers.
        if (normReq.isNotEmpty() && !allowIndependentCreate && !reqIsDistinctSecondary && reqPurposeInferred != "FX") {
            val activeComp = nextActionableTask(task)
            val activeLayer = activeComp?.layerId?.takeIf { it.isNotBlank() }?.let { byId[it] }
            if (activeLayer != null && !activeLayer.isLocked && !activeLayer.isBackgroundFill) {
                val activeNorm = normalizeLayerKey(activeLayer.name)
                val activePurpose = inferPurpose(activeLayer.name, activeComp.purpose)
                val sharesPurpose = reqPurposeInferred == activePurpose ||
                    reqPurposeInferred == "DETAILS" ||
                    activePurpose == "DETAILS"
                val sharesToken = normReq.length >= 3 && activeNorm.length >= 3 &&
                    (activeNorm.contains(normReq) || normReq.contains(activeNorm))
                if (sharesPurpose && sharesToken) {
                    return activeLayer
                }
            }
        }

        return null
    }

    /**
     * Authoritative completion gate for a stage's linked [AnimationTaskComponent].
     *
     * Rules (P0 correctness):
     * - NEVER returns `true` for a missing, deleted, locked, or unresolved target layer.
     * - NEVER equates populated frames (e.g. 1 accidental stroke per frame) with completed frames.
     * - Requires every planned frame to be authoritatively present in [AnimationTaskComponent.completedFrames]
     *   AND still populated on the live [LayerData].
     * - When [requireVerified] is true, every planned frame must also be in [AnimationTaskComponent.verifiedFrames].
     */
    fun canCompleteStage(
        task: ArtistTaskState,
        stageId: String,
        project: ProjectData,
        requireVerified: Boolean = false,
    ): Boolean {
        val comp = task.animationTasks.firstOrNull { it.id == stageId }
        if (comp == null) {
            val stage = task.stages.firstOrNull { it.id == stageId } ?: return false
            if (stage.layerRole == ArtistLayerRole.POLISH) return true
            val stageLayer = project.layers.firstOrNull {
                it.name.equals(stage.targetLayerName.trim(), ignoreCase = true)
            } ?: return false
            return !stageLayer.isLocked
        }
        if (comp.purpose.equals("POLISH", ignoreCase = true)) return true
        if (comp.status == AnimationTaskStatus.BLOCKED) return false
        val expectedId = comp.expectedLayerId.ifBlank { comp.layerId }
        val boundLayer = if (expectedId.isNotBlank()) {
            project.layers.firstOrNull { it.id == expectedId } ?: return false
        } else {
            project.layers.firstOrNull { it.name.equals(comp.layerName.trim(), ignoreCase = true) } ?: return false
        }
        if (boundLayer.isLocked) return false
        if (boundLayer.isBackgroundFill || isStaticEnvironmentTask(comp.purpose, comp.layerName)) {
            // Static environment artwork is identical on every frame, so a single
            // populated reference frame proves the environment exists.
            val livePop = populatedFrameIndices(boundLayer)
            return livePop.isNotEmpty() || comp.completedFrames.isNotEmpty()
        }
        val maxFrame = (project.frameCount - 1).coerceAtLeast(0)
        val fStart = comp.frameStart.coerceIn(0, maxFrame)
        val fEnd = comp.frameEnd.coerceIn(fStart, maxFrame)
        val livePopulated = populatedFrameIndices(boundLayer)
        val plannedRange = fStart..fEnd
        val allDrawnComplete = plannedRange.all { fi ->
            fi in livePopulated && fi in comp.completedFrames
        }
        if (!allDrawnComplete) return false
        if (requireVerified) {
            return plannedRange.all { fi -> fi in comp.verifiedFrames }
        }
        return true
    }

    /**
     * Returns true if [persistedTask] belongs to [currentProjectId], protecting recovery
     * from loading an active task onto the wrong project.
     */
    fun matchesProjectForRecovery(persistedTask: ArtistTaskState, currentProjectId: String): Boolean {
        if (persistedTask.isCompleted || persistedTask.isStopped) return false
        if (persistedTask.projectId.isNotBlank() && persistedTask.projectId != currentProjectId) return false
        return persistedTask.stages.isNotEmpty() || persistedTask.animationTasks.isNotEmpty()
    }

    fun registerLayer(
        task: ArtistTaskState,
        layer: LayerData,
        orderIndex: Int,
        frameCount: Int,
        purpose: String = "",
        role: String = "",
        characterOrObject: String = "",
        taskId: String = "",
        isNewlyCreated: Boolean = false,
    ): ArtistTaskState {
        val maxFrame = (frameCount - 1).coerceAtLeast(0)
        val existing = task.layerEntries[layer.id]
        val resolvedPurpose = purpose.ifBlank { existing?.purpose.orEmpty() }
            .ifBlank { inferPurpose(layer.name, role) }
        val resolvedChar = characterOrObject.ifBlank { existing?.characterOrObject.orEmpty() }
        val resolvedTaskId = taskId.ifBlank { existing?.taskId.orEmpty() }
            .ifBlank { task.currentStage?.id.orEmpty() }
        val liveFrames = populatedFrameIndices(layer)
        val preservedDone = existing?.completedFrames.orEmpty().filter { it in liveFrames }.toSet()
        val entry = LayerRegistryEntry(
            layerId = layer.id,
            name = layer.name,
            purpose = resolvedPurpose,
            characterOrObject = resolvedChar,
            orderIndex = orderIndex,
            taskId = resolvedTaskId,
            frameStart = existing?.frameStart?.coerceIn(0, maxFrame) ?: 0,
            frameEnd = existing?.frameEnd?.takeIf { it > 0 }?.coerceIn(0, maxFrame) ?: maxFrame,
            completedFrames = preservedDone,
            populatedFrames = liveFrames,
            status = when {
                layer.isLocked && existing?.status != AnimationTaskStatus.COMPLETED -> AnimationTaskStatus.BLOCKED
                existing?.status == AnimationTaskStatus.COMPLETED -> AnimationTaskStatus.COMPLETED
                liveFrames.isNotEmpty() -> AnimationTaskStatus.IN_PROGRESS
                else -> existing?.status ?: AnimationTaskStatus.NOT_STARTED
            },
            isVisible = layer.isVisible,
            isLocked = layer.isLocked,
            isEditable = !layer.isLocked,
        )
        val nextEntries = task.layerEntries.toMutableMap().apply { put(layer.id, entry) }
        val nextReg = task.layerRegistry.toMutableMap().apply {
            put(layer.name, layer.id)
            if (resolvedPurpose.isNotBlank()) put(resolvedPurpose, layer.id)
            if (role.isNotBlank()) put(role.uppercase(Locale.ROOT), layer.id)
        }
        val nextTasks = task.animationTasks.map { comp ->
            val matches = (resolvedTaskId.isNotBlank() && comp.id == resolvedTaskId) ||
                (comp.layerId.isBlank() && comp.expectedLayerId.isBlank() && normalizeLayerKey(comp.layerName) == normalizeLayerKey(layer.name))
            if (matches && comp.layerId.isBlank() && comp.expectedLayerId.isBlank()) {
                comp.copy(layerId = layer.id, expectedLayerId = layer.id, layerName = layer.name)
            } else comp
        }
        return task.copy(
            layerRegistry = nextReg,
            layerEntries = nextEntries,
            animationTasks = nextTasks,
            activeLayerId = layer.id,
            aiAuthoredLayerIds = if (isNewlyCreated) task.aiAuthoredLayerIds + layer.id else task.aiAuthoredLayerIds,
        )
    }

    fun recordFrameWork(
        task: ArtistTaskState,
        layer: LayerData,
        frameIndices: Iterable<Int>,
        frameCount: Int,
        taskId: String = "",
        markComplete: Boolean = false,
        markVerified: Boolean = false,
    ): ArtistTaskState {
        val maxFrame = (frameCount - 1).coerceAtLeast(0)
        val existing = task.layerEntries[layer.id]
        val livePopulated = populatedFrameIndices(layer)
        val validIndices = frameIndices.filter { it in 0..maxFrame && it in livePopulated }
        val mergedDone = if (markComplete) {
            (existing?.completedFrames.orEmpty().filter { it in livePopulated } + validIndices).toSortedSet()
        } else {
            existing?.completedFrames.orEmpty().filter { it in livePopulated }.toSortedSet()
        }
        val fStart = existing?.frameStart?.coerceIn(0, maxFrame) ?: 0
        val fEnd = existing?.frameEnd?.takeIf { it > 0 }?.coerceIn(fStart, maxFrame) ?: maxFrame
        val needed = (fEnd - fStart + 1).coerceAtLeast(1)
        val nextLayerStatus = when {
            existing?.status == AnimationTaskStatus.COMPLETED -> AnimationTaskStatus.COMPLETED
            mergedDone.count { it in fStart..fEnd } >= needed -> AnimationTaskStatus.NEEDS_REVIEW
            else -> AnimationTaskStatus.IN_PROGRESS
        }
        val updatedEntry = (existing ?: LayerRegistryEntry(
            layerId = layer.id,
            name = layer.name,
            purpose = inferPurpose(layer.name),
            frameStart = fStart,
            frameEnd = fEnd,
        )).copy(
            name = layer.name,
            completedFrames = mergedDone,
            populatedFrames = livePopulated,
            status = nextLayerStatus,
            isVisible = layer.isVisible,
            isLocked = layer.isLocked,
            isEditable = !layer.isLocked,
        )
        val nextEntries = task.layerEntries.toMutableMap().apply { put(layer.id, updatedEntry) }
        val nextTasks = task.animationTasks.map { comp ->
            val ownsLayer = comp.layerId == layer.id ||
                (comp.expectedLayerId.isBlank() && taskId.isNotBlank() && comp.id == taskId) ||
                (comp.layerId.isBlank() && comp.expectedLayerId.isBlank() && normalizeLayerKey(comp.layerName) == normalizeLayerKey(layer.name))
            if (!ownsLayer) comp
            else {
                val compPop = livePopulated.filter { it in comp.frameStart..comp.frameEnd }.toSet()
                val compDone = if (markComplete) {
                    (comp.completedFrames.filter { it in livePopulated } + validIndices.filter { it in comp.frameStart..comp.frameEnd }).toSet()
                } else {
                    comp.completedFrames.filter { it in livePopulated && it in comp.frameStart..comp.frameEnd }.toSet()
                }
                val compVerified = if (markVerified) {
                    (comp.verifiedFrames.filter { it in livePopulated } + validIndices.filter { it in comp.frameStart..comp.frameEnd }).toSet()
                } else {
                    comp.verifiedFrames.filter { it in livePopulated && it in comp.frameStart..comp.frameEnd }.toSet()
                }
                val compStatus = when {
                    comp.status == AnimationTaskStatus.COMPLETED && compDone.size >= comp.totalPlannedFrames -> AnimationTaskStatus.COMPLETED
                    compDone.size >= comp.totalPlannedFrames && compVerified.size >= comp.totalPlannedFrames -> AnimationTaskStatus.NEEDS_REVIEW
                    else -> AnimationTaskStatus.IN_PROGRESS
                }
                comp.copy(
                    layerId = layer.id,
                    expectedLayerId = comp.expectedLayerId.ifBlank { layer.id },
                    layerName = layer.name,
                    completedFrames = compDone,
                    populatedFrames = compPop,
                    verifiedFrames = compVerified,
                    status = compStatus,
                )
            }
        }
        val lastFrame = frameIndices.maxOrNull() ?: task.activeFrameIndex
        return task.copy(
            layerEntries = nextEntries,
            animationTasks = nextTasks,
            activeLayerId = layer.id,
            activeFrameIndex = lastFrame.coerceIn(0, maxFrame),
        )
    }

    fun recordOperation(
        task: ArtistTaskState,
        operationId: String,
        signature: String,
        toolName: String,
        returnedLayerId: String,
        frameIndex: Int,
        succeeded: Boolean,
        summary: String,
    ): ArtistTaskState {
        val rec = OperationRecord(
            operationId = operationId,
            signature = signature,
            toolName = toolName,
            returnedLayerId = returnedLayerId,
            frameIndex = frameIndex,
            succeeded = succeeded,
            summary = summary.take(120),
        )
        val nextLedger = (task.operationLedger.filterNot {
            it.operationId == operationId && operationId.isNotBlank()
        } + rec).takeLast(MAX_LEDGER_SIZE)
        val nextSigs = if (succeeded && signature.isNotBlank()) task.executedOpSignatures + signature else task.executedOpSignatures
        return task.copy(
            operationLedger = nextLedger,
            executedOpSignatures = nextSigs,
        )
    }

    fun findCompletedOperation(
        task: ArtistTaskState,
        operationId: String,
        signature: String,
    ): OperationRecord? {
        if (operationId.isNotBlank()) {
            task.operationLedger.lastOrNull { it.operationId == operationId && it.succeeded }?.let { return it }
        }
        if (signature.isNotBlank()) {
            task.operationLedger.lastOrNull { it.signature == signature && it.succeeded }?.let { return it }
        }
        return null
    }

    fun nextActionableTask(task: ArtistTaskState): AnimationTaskComponent? {
        if (task.animationTasks.isEmpty()) return null
        val completedIds = task.animationTasks.filter { it.status == AnimationTaskStatus.COMPLETED }.map { it.id }.toSet()
        // Finish any active IN_PROGRESS task first before switching!
        task.animationTasks.firstOrNull {
            it.status == AnimationTaskStatus.IN_PROGRESS &&
                it.dependencies.all { dep -> dep in completedIds }
        }?.let { return it }
        // Otherwise pick the earliest NEEDS_REVIEW or NOT_STARTED task whose dependencies are met
        task.animationTasks.firstOrNull {
            it.status == AnimationTaskStatus.NEEDS_REVIEW &&
                it.dependencies.all { dep -> dep in completedIds }
        }?.let { return it }
        return task.animationTasks.firstOrNull {
            it.status == AnimationTaskStatus.NOT_STARTED &&
                it.dependencies.all { dep -> dep in completedIds }
        }
    }

    fun updateTaskStatus(
        task: ArtistTaskState,
        taskId: String,
        newStatus: AnimationTaskStatus,
        correctionNote: String = "",
    ): ArtistTaskState {
        val next = task.animationTasks.map { comp ->
            if (comp.id != taskId && comp.layerId != taskId && !comp.layerName.equals(taskId, ignoreCase = true)) {
                comp
            } else {
                val corrs = when {
                    newStatus == AnimationTaskStatus.COMPLETED -> emptyList()
                    correctionNote.isNotBlank() -> (comp.outstandingCorrections + correctionNote).distinct().takeLast(6)
                    else -> comp.outstandingCorrections
                }
                comp.copy(status = newStatus, outstandingCorrections = corrs)
            }
        }
        return task.copy(animationTasks = next)
    }

    /**
     * Produces an honest, real-execution-state progress label for UI and logs, e.g.
     * `"Drawing Body frame 3 of 8"`.
     */
    fun formatProgressLabel(task: ArtistTaskState, project: ProjectData): String {
        if (task.isCompleted) return "Completed ${project.frameCount}F across ${project.layers.size} layer(s)"
        val activeComp = nextActionableTask(task)
            ?: task.animationTasks.firstOrNull { it.layerId == task.activeLayerId }
        if (activeComp != null) {
            val total = activeComp.totalPlannedFrames
            val nextF = activeComp.nextIncompleteFrame
            val done = activeComp.completedFrameCount
            return when {
                activeComp.status == AnimationTaskStatus.BLOCKED -> "Blocked on \"${activeComp.layerName}\""
                activeComp.status == AnimationTaskStatus.NEEDS_REVIEW -> "Reviewing \"${activeComp.layerName}\" ($done/$total F)"
                activeComp.status == AnimationTaskStatus.COMPLETED -> "Completed \"${activeComp.layerName}\" ($total/$total F)"
                nextF != null -> "Drawing \"${activeComp.layerName}\" frame ${nextF + 1} of $total"
                else -> "Drawing \"${activeComp.layerName}\" ($done/$total F)"
            }
        }
        val activeLayer = project.layers.firstOrNull { it.id == task.activeLayerId }
        return if (activeLayer != null) {
            "Drawing \"${activeLayer.name}\" frame ${task.activeFrameIndex + 1} of ${project.frameCount.coerceAtLeast(1)}"
        } else {
            task.currentStage?.title ?: task.lastOperation
        }
    }

    /**
     * Computes a compact geometric & part-level summary of frame [currentFrameIndex] - 1 so
     * the model has concrete pose continuity data alongside the visual onion-skin image.
     */
    fun computePreviousFrameSummary(
        project: ProjectData,
        layerId: String?,
        currentFrameIndex: Int,
    ): String {
        if (project.frameCount <= 1 || currentFrameIndex <= 0) return ""
        val prevIdx = (currentFrameIndex - 1).coerceIn(0, project.frameCount - 1)
        val layer = layerId?.let { id -> project.layers.firstOrNull { it.id == id } }
            ?: project.layers.lastOrNull { it.frames.getOrNull(prevIdx)?.let(::frameHasVisibleArtwork) == true }
            ?: return ""
        val prevFrame = layer.frames.getOrNull(prevIdx) ?: return ""
        val visibleEls = prevFrame.elements.filter { !it.isHidden && !it.isEraser && it.points.isNotEmpty() }
        if (visibleEls.isEmpty()) return "layer=\"${layer.name}\" id=${layer.id} prevFrame=F${prevIdx + 1} (empty)"

        var minX = 1f; var minY = 1f; var maxX = 0f; var maxY = 0f
        var sumX = 0f; var sumY = 0f; var count = 0
        visibleEls.forEach { el ->
            el.points.forEach { p ->
                val x = p.x + prevFrame.transform.offsetX
                val y = p.y + prevFrame.transform.offsetY
                minX = min(minX, x); maxX = max(maxX, x)
                minY = min(minY, y); maxY = max(maxY, y)
                sumX += x; sumY += y; count++
            }
        }
        val cx = if (count > 0) sumX / count else 0.5f
        val cy = if (count > 0) sumY / count else 0.5f
        val labels = visibleEls.mapNotNull { it.label?.takeIf(String::isNotBlank) ?: it.partId?.takeIf(String::isNotBlank) }
            .distinct().take(12)
        val partsStr = if (labels.isNotEmpty()) " parts=[${labels.joinToString(",")}]" else ""
        return "layer=\"${layer.name}\" id=${layer.id} prevFrame=F${prevIdx + 1} elements=${visibleEls.size} " +
            "bbox=[${"%.2f".format(Locale.ROOT, minX)}..${"%.2f".format(Locale.ROOT, maxX)}," +
            "${"%.2f".format(Locale.ROOT, minY)}..${"%.2f".format(Locale.ROOT, maxY)}] " +
            "centroid=(${"%.2f".format(Locale.ROOT, cx)},${"%.2f".format(Locale.ROOT, cy)})$partsStr"
    }
}
