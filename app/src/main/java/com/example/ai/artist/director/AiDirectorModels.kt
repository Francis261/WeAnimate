package com.example.ai.artist.director

import android.graphics.Bitmap
import com.example.ai.artist.ArtistLayerRole
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.ArtistViewportMode
import com.example.data.model.FrameTag
import com.example.engine.AnimationQcReport
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Explicit 7-state completion lifecycle required by the AI Animation Director.
 * Prevents declaring an assignment "ACCEPTED" merely because tool calls succeeded.
 */
enum class DirectorCompletionStatus(val label: String) {
    NOT_STARTED("Not started"),
    IN_PROGRESS("In progress"),
    BLOCKED("Blocked"),
    NEEDS_REVIEW("Needs review"),
    TECHNICALLY_COMPLETE("Technically complete"),
    VISUALLY_REVIEWED("Visually reviewed"),
    ACCEPTED("Accepted");

    val isAccepted: Boolean get() = this == ACCEPTED
    val isReadyForReview: Boolean get() = this == TECHNICALLY_COMPLETE || this == NEEDS_REVIEW
    val isTerminal: Boolean get() = this == ACCEPTED

    fun canTransitionTo(target: DirectorCompletionStatus): Boolean = when (this) {
        NOT_STARTED -> target in setOf(IN_PROGRESS, BLOCKED, NEEDS_REVIEW)
        IN_PROGRESS -> target in setOf(BLOCKED, NEEDS_REVIEW, TECHNICALLY_COMPLETE)
        BLOCKED -> target in setOf(IN_PROGRESS, NEEDS_REVIEW)
        NEEDS_REVIEW -> target in setOf(IN_PROGRESS, BLOCKED, TECHNICALLY_COMPLETE, VISUALLY_REVIEWED)
        TECHNICALLY_COMPLETE -> target in setOf(IN_PROGRESS, NEEDS_REVIEW, VISUALLY_REVIEWED)
        VISUALLY_REVIEWED -> target in setOf(IN_PROGRESS, NEEDS_REVIEW, ACCEPTED)
        ACCEPTED -> target == IN_PROGRESS // only if explicitly reopened by user/correction
    }
}

/**
 * Distinguishes what the AI intended, what executed, and what was verified against live state.
 */
enum class OperationPhase(val label: String) {
    PLANNED("Planned"),
    EXECUTED("Executed"),
    PARTIAL("Partial"),
    VERIFIED("Verified"),
    FAILED("Failed"),
    SKIPPED_DUPLICATE("Skipped duplicate"),
    CONFLICT_STALE_REVISION("Stale revision conflict"),
}

/**
 * Canonical animation pose phases grounded in classic animation principles.
 */
enum class AnimationPosePhase(val label: String) {
    CONTACT("Contact"),
    DOWN("Down"),
    PASSING("Passing"),
    UP("Up"),
    OPPOSITE_CONTACT("Opposite contact"),
    ANTICIPATION("Anticipation"),
    STRIKE("Strike"),
    IMPACT("Impact"),
    FOLLOW_THROUGH("Follow-through"),
    RECOVERY("Recovery"),
    IDLE("Idle"),
    CUSTOM("Custom"),
}

enum class DirectorActionKind(val label: String) {
    RUN("Run cycle"),
    WALK("Walk cycle"),
    JUMP("Jump"),
    ATTACK("Attack / Strike"),
    TURN("Turn"),
    FALL("Fall"),
    IDLE("Idle"),
    SCENE("General animation"),
}

data class DirectorPoseSpec(
    val frameIndex: Int,
    val phase: AnimationPosePhase,
    val description: String,
    val hipOffsetY: Float = 0f,
    val torsoLeanDeg: Float = 0f,
    val armSwingNorm: Float = 0f,
    val secondaryLagNorm: Float = 0f,
    val footPlanted: Boolean = false,
    val isKeyframe: Boolean = false,
)

data class DirectorCharacterSpec(
    val characterId: String,
    val name: String,
    val description: String,
    val outfitColorsHex: List<String> = emptyList(),
    val hairDescription: String = "",
    val clothingDescription: String = "",
    val accessories: List<String> = emptyList(),
    val headToBodyRatio: Float = 6.5f,
    val expectedNormalizedHeight: Float = 0.45f,
)

data class DirectorLayerSpec(
    val specId: String,
    val layerName: String,
    val purpose: String, // BACKGROUND | BASE_COLOR | LINE_ART | SECONDARY_MOTION | FX | PROP | SHADING | HIGHLIGHT
    val layerRole: ArtistLayerRole = ArtistLayerRole.DETAILS,
    val characterId: String = "",
    val orderPriority: Int = 0, // lower = further back
    val requiresIndependentLayer: Boolean = true,
    val sharedAcrossFrames: Boolean = true,
    val boundLayerId: String = "",
)

/**
 * Authoritative 6-state per-frame completion lifecycle derived strictly from
 * [DirectorComponentSpec]'s existing persisted frame sets and status.
 * Prevents equating populated artwork with completed/verified/reviewed frames.
 */
enum class FrameCompletionState(val label: String) {
    EMPTY("Empty"),
    IN_PROGRESS("In progress"),
    DRAWING_COMPLETE("Drawing complete"),
    TECHNICALLY_VERIFIED("Technically verified"),
    VISUALLY_REVIEWED("Visually reviewed"),
    ACCEPTED("Accepted"),
}

data class DirectorComponentSpec(
    val id: String,
    val title: String,
    val purpose: String,
    val layerSpecId: String,
    val targetLayerName: String,
    val characterId: String = "",
    val frameStart: Int,
    val frameEnd: Int,
    val keyframeIndices: List<Int> = emptyList(),
    val poses: List<DirectorPoseSpec> = emptyList(),
    val dependencies: List<String> = emptyList(),
    val parallelSafeGroup: String = "", // non-blank components sharing a group may be planned independently
    val priority: Int = 0,
    val requiresIndependentLayer: Boolean = true,
    val drawingRequirements: List<String> = emptyList(),
    val qualityRequirements: List<String> = emptyList(),
    val status: DirectorCompletionStatus = DirectorCompletionStatus.NOT_STARTED,
    val attempts: Int = 0,
    val maxAttempts: Int = 20,
    val outstandingCorrections: List<String> = emptyList(),
    // Distinct frame lifecycle tracking (never equate populated content with task completion!)
    val populatedFrames: Set<Int> = emptySet(),
    val drawnCompleteFrames: Set<Int> = emptySet(),
    val technicallyVerifiedFrames: Set<Int> = emptySet(),
    val visuallyReviewedFrames: Set<Int> = emptySet(),
) {
    val totalFrames: Int get() = (frameEnd - frameStart + 1).coerceAtLeast(1)
    val allPlannedFrames: Set<Int> get() = (frameStart..frameEnd.coerceAtLeast(frameStart)).toSet()
    val hasAllFramesDrawnComplete: Boolean get() = purpose == "POLISH" || allPlannedFrames.all { it in drawnCompleteFrames }
    val hasAllFramesTechnicallyVerified: Boolean
        get() = purpose == "POLISH" || allPlannedFrames.all { it in drawnCompleteFrames && it in technicallyVerifiedFrames }
    val hasAllFramesVisuallyReviewed: Boolean get() = purpose == "POLISH" || allPlannedFrames.all { it in visuallyReviewedFrames }

    val nextIncompleteFrame: Int?
        get() = allPlannedFrames.sorted().firstOrNull {
            it !in drawnCompleteFrames || it !in technicallyVerifiedFrames
        }

    fun frameCompletionState(frameIndex: Int): FrameCompletionState = when {
        status == DirectorCompletionStatus.ACCEPTED &&
            frameIndex in drawnCompleteFrames &&
            frameIndex in technicallyVerifiedFrames &&
            frameIndex in visuallyReviewedFrames -> FrameCompletionState.ACCEPTED
        frameIndex in visuallyReviewedFrames &&
            frameIndex in drawnCompleteFrames &&
            frameIndex in technicallyVerifiedFrames -> FrameCompletionState.VISUALLY_REVIEWED
        frameIndex in technicallyVerifiedFrames &&
            frameIndex in drawnCompleteFrames -> FrameCompletionState.TECHNICALLY_VERIFIED
        frameIndex in drawnCompleteFrames -> FrameCompletionState.DRAWING_COMPLETE
        frameIndex in populatedFrames -> FrameCompletionState.IN_PROGRESS
        else -> FrameCompletionState.EMPTY
    }

    fun frameStateSummary(): String = allPlannedFrames.sorted().joinToString(", ") { fi ->
        "F${fi + 1}=${frameCompletionState(fi).name}"
    }
}

/**
 * Machine-readable, schema-versioned, persistable animation production plan created before drawing.
 */
data class AnimationPlan(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val planId: String = UUID.randomUUID().toString(),
    val projectId: String = "",
    val sceneId: String = "scene_001",
    val originalRequest: String,
    val objective: String,
    val actionKind: DirectorActionKind = DirectorActionKind.SCENE,
    val totalFrames: Int,
    val fps: Int = 12,
    val styleNotes: String = "",
    val paletteHexes: List<String> = emptyList(),
    val characters: List<DirectorCharacterSpec> = emptyList(),
    val layerSpecs: List<DirectorLayerSpec> = emptyList(),
    val components: List<DirectorComponentSpec> = emptyList(),
    val continuityRules: List<String> = emptyList(),
    val qualityCriteria: List<String> = emptyList(),
    val expectedOutput: String = "Editable multi-layer native animation",
    val createdAtMs: Long = System.currentTimeMillis(),
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1

        fun toJson(plan: AnimationPlan): String {
            val o = JSONObject()
            o.put("schemaVersion", plan.schemaVersion)
            o.put("planId", plan.planId)
            o.put("projectId", plan.projectId)
            o.put("sceneId", plan.sceneId)
            o.put("originalRequest", plan.originalRequest)
            o.put("objective", plan.objective)
            o.put("actionKind", plan.actionKind.name)
            o.put("totalFrames", plan.totalFrames)
            o.put("fps", plan.fps)
            o.put("styleNotes", plan.styleNotes)
            o.put("paletteHexes", JSONArray(plan.paletteHexes))
            o.put("continuityRules", JSONArray(plan.continuityRules))
            o.put("qualityCriteria", JSONArray(plan.qualityCriteria))
            o.put("expectedOutput", plan.expectedOutput)
            o.put("createdAtMs", plan.createdAtMs)

            val charsArr = JSONArray()
            plan.characters.forEach { c ->
                charsArr.put(
                    JSONObject().apply {
                        put("characterId", c.characterId)
                        put("name", c.name)
                        put("description", c.description)
                        put("outfitColorsHex", JSONArray(c.outfitColorsHex))
                        put("hairDescription", c.hairDescription)
                        put("clothingDescription", c.clothingDescription)
                        put("accessories", JSONArray(c.accessories))
                        put("headToBodyRatio", c.headToBodyRatio.toDouble())
                        put("expectedNormalizedHeight", c.expectedNormalizedHeight.toDouble())
                    }
                )
            }
            o.put("characters", charsArr)

            val layersArr = JSONArray()
            plan.layerSpecs.forEach { l ->
                layersArr.put(
                    JSONObject().apply {
                        put("specId", l.specId)
                        put("layerName", l.layerName)
                        put("purpose", l.purpose)
                        put("layerRole", l.layerRole.name)
                        put("characterId", l.characterId)
                        put("orderPriority", l.orderPriority)
                        put("requiresIndependentLayer", l.requiresIndependentLayer)
                        put("sharedAcrossFrames", l.sharedAcrossFrames)
                        put("boundLayerId", l.boundLayerId)
                    }
                )
            }
            o.put("layerSpecs", layersArr)

            val compsArr = JSONArray()
            plan.components.forEach { c ->
                val posesArr = JSONArray()
                c.poses.forEach { p ->
                    posesArr.put(
                        JSONObject().apply {
                            put("frameIndex", p.frameIndex)
                            put("phase", p.phase.name)
                            put("description", p.description)
                            put("hipOffsetY", p.hipOffsetY.toDouble())
                            put("torsoLeanDeg", p.torsoLeanDeg.toDouble())
                            put("armSwingNorm", p.armSwingNorm.toDouble())
                            put("secondaryLagNorm", p.secondaryLagNorm.toDouble())
                            put("footPlanted", p.footPlanted)
                            put("isKeyframe", p.isKeyframe)
                        }
                    )
                }
                compsArr.put(
                    JSONObject().apply {
                        put("id", c.id)
                        put("title", c.title)
                        put("purpose", c.purpose)
                        put("layerSpecId", c.layerSpecId)
                        put("targetLayerName", c.targetLayerName)
                        put("characterId", c.characterId)
                        put("frameStart", c.frameStart)
                        put("frameEnd", c.frameEnd)
                        put("keyframeIndices", JSONArray(c.keyframeIndices))
                        put("poses", posesArr)
                        put("dependencies", JSONArray(c.dependencies))
                        put("parallelSafeGroup", c.parallelSafeGroup)
                        put("priority", c.priority)
                        put("requiresIndependentLayer", c.requiresIndependentLayer)
                        put("drawingRequirements", JSONArray(c.drawingRequirements))
                        put("qualityRequirements", JSONArray(c.qualityRequirements))
                        put("status", c.status.name)
                        put("attempts", c.attempts)
                        put("maxAttempts", c.maxAttempts)
                        put("outstandingCorrections", JSONArray(c.outstandingCorrections))
                        put("populatedFrames", JSONArray(c.populatedFrames.sorted()))
                        put("drawnCompleteFrames", JSONArray(c.drawnCompleteFrames.sorted()))
                        put("technicallyVerifiedFrames", JSONArray(c.technicallyVerifiedFrames.sorted()))
                        put("visuallyReviewedFrames", JSONArray(c.visuallyReviewedFrames.sorted()))
                    }
                )
            }
            o.put("components", compsArr)
            return o.toString()
        }

        fun fromJson(json: String): AnimationPlan {
            val o = JSONObject(json)
            fun JSONObject.strList(k: String): List<String> {
                val arr = optJSONArray(k) ?: return emptyList()
                return List(arr.length()) { arr.optString(it, "") }.filter { it.isNotBlank() }
            }
            fun JSONObject.intList(k: String): List<Int> {
                val arr = optJSONArray(k) ?: return emptyList()
                return List(arr.length()) { arr.optInt(it, 0) }
            }
            val chars = mutableListOf<DirectorCharacterSpec>()
            val cArr = o.optJSONArray("characters") ?: JSONArray()
            for (i in 0 until cArr.length()) {
                val c = cArr.optJSONObject(i) ?: continue
                chars.add(
                    DirectorCharacterSpec(
                        characterId = c.optString("characterId", "char_${i + 1}"),
                        name = c.optString("name", "Character"),
                        description = c.optString("description", ""),
                        outfitColorsHex = c.strList("outfitColorsHex"),
                        hairDescription = c.optString("hairDescription", ""),
                        clothingDescription = c.optString("clothingDescription", ""),
                        accessories = c.strList("accessories"),
                        headToBodyRatio = c.optDouble("headToBodyRatio", 6.5).toFloat(),
                        expectedNormalizedHeight = c.optDouble("expectedNormalizedHeight", 0.45).toFloat(),
                    )
                )
            }
            val layers = mutableListOf<DirectorLayerSpec>()
            val lArr = o.optJSONArray("layerSpecs") ?: JSONArray()
            for (i in 0 until lArr.length()) {
                val l = lArr.optJSONObject(i) ?: continue
                layers.add(
                    DirectorLayerSpec(
                        specId = l.optString("specId", "ls_${i + 1}"),
                        layerName = l.optString("layerName", "Layer ${i + 1}"),
                        purpose = l.optString("purpose", "DETAILS"),
                        layerRole = runCatching { ArtistLayerRole.valueOf(l.optString("layerRole")) }.getOrDefault(ArtistLayerRole.DETAILS),
                        characterId = l.optString("characterId", ""),
                        orderPriority = l.optInt("orderPriority", i),
                        requiresIndependentLayer = l.optBoolean("requiresIndependentLayer", true),
                        sharedAcrossFrames = l.optBoolean("sharedAcrossFrames", true),
                        boundLayerId = l.optString("boundLayerId", ""),
                    )
                )
            }
            val comps = mutableListOf<DirectorComponentSpec>()
            val cpArr = o.optJSONArray("components") ?: JSONArray()
            for (i in 0 until cpArr.length()) {
                val cp = cpArr.optJSONObject(i) ?: continue
                val poses = mutableListOf<DirectorPoseSpec>()
                val pArr = cp.optJSONArray("poses") ?: JSONArray()
                for (j in 0 until pArr.length()) {
                    val p = pArr.optJSONObject(j) ?: continue
                    poses.add(
                        DirectorPoseSpec(
                            frameIndex = p.optInt("frameIndex", j),
                            phase = runCatching { AnimationPosePhase.valueOf(p.optString("phase")) }.getOrDefault(AnimationPosePhase.CUSTOM),
                            description = p.optString("description", ""),
                            hipOffsetY = p.optDouble("hipOffsetY", 0.0).toFloat(),
                            torsoLeanDeg = p.optDouble("torsoLeanDeg", 0.0).toFloat(),
                            armSwingNorm = p.optDouble("armSwingNorm", 0.0).toFloat(),
                            secondaryLagNorm = p.optDouble("secondaryLagNorm", 0.0).toFloat(),
                            footPlanted = p.optBoolean("footPlanted", false),
                            isKeyframe = p.optBoolean("isKeyframe", false),
                        )
                    )
                }
                comps.add(
                    DirectorComponentSpec(
                        id = cp.optString("id", "comp_${i + 1}"),
                        title = cp.optString("title", "Component ${i + 1}"),
                        purpose = cp.optString("purpose", "DETAILS"),
                        layerSpecId = cp.optString("layerSpecId", ""),
                        targetLayerName = cp.optString("targetLayerName", ""),
                        characterId = cp.optString("characterId", ""),
                        frameStart = cp.optInt("frameStart", 0),
                        frameEnd = cp.optInt("frameEnd", 0),
                        keyframeIndices = cp.intList("keyframeIndices"),
                        poses = poses,
                        dependencies = cp.strList("dependencies"),
                        parallelSafeGroup = cp.optString("parallelSafeGroup", ""),
                        priority = cp.optInt("priority", i),
                        requiresIndependentLayer = cp.optBoolean("requiresIndependentLayer", true),
                        drawingRequirements = cp.strList("drawingRequirements"),
                        qualityRequirements = cp.strList("qualityRequirements"),
                        status = runCatching { DirectorCompletionStatus.valueOf(cp.optString("status")) }.getOrDefault(DirectorCompletionStatus.NOT_STARTED),
                        attempts = cp.optInt("attempts", 0),
                        maxAttempts = cp.optInt("maxAttempts", 20),
                        outstandingCorrections = cp.strList("outstandingCorrections"),
                        populatedFrames = cp.intList("populatedFrames").toSet(),
                        drawnCompleteFrames = cp.intList("drawnCompleteFrames").toSet(),
                        technicallyVerifiedFrames = cp.intList("technicallyVerifiedFrames").toSet(),
                        visuallyReviewedFrames = cp.intList("visuallyReviewedFrames").toSet(),
                    )
                )
            }
            return AnimationPlan(
                schemaVersion = o.optInt("schemaVersion", CURRENT_SCHEMA_VERSION),
                planId = o.optString("planId", UUID.randomUUID().toString()),
                projectId = o.optString("projectId", ""),
                sceneId = o.optString("sceneId", "scene_001"),
                originalRequest = o.optString("originalRequest", ""),
                objective = o.optString("objective", ""),
                actionKind = runCatching { DirectorActionKind.valueOf(o.optString("actionKind")) }.getOrDefault(DirectorActionKind.SCENE),
                totalFrames = o.optInt("totalFrames", 1).coerceAtLeast(1),
                fps = o.optInt("fps", 12).coerceIn(1, 60),
                styleNotes = o.optString("styleNotes", ""),
                paletteHexes = o.strList("paletteHexes"),
                characters = chars,
                layerSpecs = layers,
                components = comps,
                continuityRules = o.strList("continuityRules"),
                qualityCriteria = o.strList("qualityCriteria"),
                expectedOutput = o.optString("expectedOutput", "Editable multi-layer native animation"),
                createdAtMs = o.optLong("createdAtMs", 0L),
            )
        }
    }
}

enum class DirectorCheckpointKind(val label: String) {
    PLAN_CREATED("Plan created"),
    CHARACTER_SETUP("Character setup"),
    LAYER_SETUP("Layer setup"),
    COMPONENT_COMPLETE("Component complete"),
    FRAME_SEQUENCE_COMPLETE("Frame sequence complete"),
    VISUAL_INSPECTION_COMPLETE("Visual inspection complete"),
    MANUAL_USER_EDIT("Manual user edit"),
}

data class DirectorCheckpoint(
    val checkpointId: String = UUID.randomUUID().toString(),
    val kind: DirectorCheckpointKind,
    val label: String,
    val projectId: String,
    val projectRevision: Long,
    val taskSnapshot: ArtistTaskState,
    val planSnapshot: AnimationPlan? = null,
    val aiCreatedLayerIdsAtPoint: Set<String> = emptySet(),
    val aiCreatedElementIdsAtPoint: Set<String> = emptySet(),
    val createdAtMs: Long = System.currentTimeMillis(),
)

enum class ContinuityDefectKind(val label: String, val isBlocker: Boolean) {
    POSITION_JUMP("Position jump", true),
    SCALE_DRIFT("Scale drift", false),
    PROPORTION_DRIFT("Proportion drift", false),
    COLOR_SHIFT("Color shift", false),
    MISSING_FRAME_GAP("Missing frame gap", true),
    DISCONNECTED_BOUNDS("Disconnected bounds", false),
    LAYER_MISMATCH("Layer mismatch", true),
    DUPLICATE_LAYER("Duplicate layer", false),
    EMPTY_PLANNED_FRAME("Empty planned frame", true),
    FOOT_CONTACT_DRIFT("Foot contact drift", true),
}

data class ContinuityDefect(
    val kind: ContinuityDefectKind,
    val layerId: String,
    val layerName: String,
    val frameIndex: Int,
    val previousFrameIndex: Int = -1,
    val severity: String, // BLOCKER | WARNING | INFO
    val measuredValue: Float = 0f,
    val tolerance: Float = 0f,
    val message: String,
    val suggestedFix: String,
)

data class ContinuityReport(
    val projectId: String,
    val projectRevision: Long,
    val layerId: String,
    val layerName: String,
    val analyzedFrameRange: IntRange,
    val defects: List<ContinuityDefect> = emptyList(),
) {
    val hasBlockers: Boolean get() = defects.any { it.severity == "BLOCKER" }
    val score: Int
        get() {
            var s = 100
            defects.forEach { d ->
                s -= when (d.severity) {
                    "BLOCKER" -> 25
                    "WARNING" -> 10
                    else -> 2
                }
            }
            return s.coerceIn(0, 100)
        }
}

data class LayerWorkspaceEntry(
    val layerId: String,
    val name: String,
    val orderIndex: Int,
    val purpose: String,
    val isVisible: Boolean,
    val isLocked: Boolean,
    val isBackgroundFill: Boolean,
    val populatedFrames: List<Int>,
    val keyframeIndices: List<Int>,
    val totalElementsAcrossFrames: Int,
    val aiOwned: Boolean,
)

data class FrameContentsSummary(
    val sceneId: String,
    val layerId: String,
    val layerName: String,
    val frameIndex: Int,
    val tag: FrameTag,
    val label: String,
    val elementCount: Int,
    val hasBackgroundImage: Boolean,
    val elementLabels: List<String>,
    val centroidX: Float?,
    val centroidY: Float?,
    val bboxWidth: Float?,
    val bboxHeight: Float?,
    val dominantColorsHex: List<String>,
)

data class AdjacentFramePreview(
    val layerId: String,
    val currentFrameIndex: Int,
    val previousFrameIndex: Int?,
    val nextFrameIndex: Int?,
    val previousSummary: FrameContentsSummary?,
    val currentSummary: FrameContentsSummary?,
    val nextSummary: FrameContentsSummary?,
    val onionSkinBitmap: Bitmap?,
    val previousBitmap: Bitmap?,
    val nextBitmap: Bitmap?,
    val geometricDeltaHint: String,
    val fromCache: Boolean = false,
)

data class WorkspaceSnapshot(
    val projectId: String,
    val projectTitle: String,
    val projectRevision: Long,
    val sceneId: String,
    val sceneIndex: Int,
    val sceneName: String,
    val currentFrameIndex: Int,
    val frameCount: Int,
    val fps: Int,
    val activeLayerId: String?,
    val activeLayerIndex: Int,
    val layers: List<LayerWorkspaceEntry>,
    val onionSkinEnabled: Boolean,
    val onionSkinPrevFrames: Int,
    val onionSkinNextFrames: Int,
    val onionSkinOpacity: Float,
    val activeTaskId: String?,
    val activeComponentId: String?,
    val completionStatus: DirectorCompletionStatus,
    val completedFrames: Set<Int>,
    val pendingFrames: Set<Int>,
    val completedComponents: List<String>,
    val pendingComponents: List<String>,
    val outstandingErrors: List<String>,
)

data class DirectorOperationIntent(
    val operationId: String = UUID.randomUUID().toString(),
    val taskId: String,
    val componentId: String = "",
    val sceneId: String = "scene_001",
    val targetLayerId: String = "",
    val targetFrameIndex: Int = 0,
    val expectedRevision: Long = 0L,
    val description: String,
    val toolCall: ArtistNativeToolCall,
)

data class VerificationResult(
    val operationId: String,
    val phase: OperationPhase,
    val intendedSummary: String,
    val executed: Boolean,
    val verified: Boolean,
    val targetLayerId: String,
    val targetFrameIndex: Int,
    val beforeElementCount: Int,
    val afterElementCount: Int,
    val pixelChangeRatio: Float = 0f,
    val createdObjectIds: Set<String> = emptySet(),
    val resultingRevision: Long = 0L,
    val discrepancyNote: String = "",
)

data class VisionInspectionFinding(
    val frameIndex: Int = -1,
    val componentId: String = "",
    val severity: String = "WARNING", // BLOCKER | WARNING | INFO
    val message: String,
    val suggestedFix: String = "",
)

/**
 * Authoritative record separating vision capability, actual image delivery,
 * and post-drawing vision model inspection from deterministic geometry analysis.
 */
data class VisionInspectionRecord(
    val visualCapabilitySupported: Boolean,
    val imageDelivered: Boolean,
    val actualInspectionPerformed: Boolean,
    val source: String, // VISION_MODEL | DETERMINISTIC_GEOMETRY | UNREVIEWED
    val projectRevision: Long,
    val frameIndices: List<Int> = emptyList(),
    val affectedComponentIds: List<String> = emptyList(),
    val passed: Boolean = true,
    val summary: String = "",
    val findings: List<VisionInspectionFinding> = emptyList(),
) {
    val isConfirmedVisionReviewForRevision: (Long) -> Boolean
        get() = { expectedRev ->
            visualCapabilitySupported &&
                imageDelivered &&
                actualInspectionPerformed &&
                source == "VISION_MODEL" &&
                projectRevision == expectedRev
        }
}

data class AiDirectorQualityEvaluation(
    val projectRevision: Long,
    val technicalScore: Int,
    val technicalPassed: Boolean,
    val artisticScore: Int,
    val artisticPassed: Boolean,
    val animationScore: Int,
    val animationPassed: Boolean,
    val qcReport: AnimationQcReport,
    val continuityReports: List<ContinuityReport>,
    val status: DirectorCompletionStatus,
    val defectSummary: List<String>,
    val suggestedFixes: List<String>,
    val visualReviewSource: String = "UNREVIEWED", // VISION_MODEL | DETERMINISTIC_GEOMETRY | UNREVIEWED
    val visionInspection: VisionInspectionRecord? = null,
) {
    val overallPassed: Boolean get() = technicalPassed && artisticPassed && animationPassed
}

data class DirectorProgressReport(
    val status: DirectorCompletionStatus,
    val currentActionLabel: String,
    val activeComponentTitle: String,
    val activeLayerId: String,
    val activeLayerName: String,
    val currentFrameIndex: Int,
    val totalFrames: Int,
    val completedFramesCount: Int,
    val completedComponentsCount: Int,
    val totalComponentsCount: Int,
    val overallPercent: Int,
    val needsCorrectionsCount: Int,
    val lastReconciliation: String,
)

data class DirectorStepDirective(
    val canProceed: Boolean,
    val status: DirectorCompletionStatus,
    val component: DirectorComponentSpec?,
    val targetLayerId: String,
    val targetLayerName: String,
    val targetFrameIndex: Int,
    val recommendedInspectMode: ArtistViewportMode,
    val poseInstruction: String,
    val progressLabel: String,
    val parallelReadyComponentIds: List<String> = emptyList(),
    val discrepancyResolvedNote: String = "",
    val blockReason: String = "",
)

data class DirectorError(
    val code: String,
    val message: String,
    val recoverable: Boolean = true,
    val relatedLayerId: String = "",
    val relatedFrameIndex: Int = -1,
)

data class DirectorRollbackResult(
    val succeeded: Boolean,
    val checkpointId: String,
    val restoredRevision: Long,
    val removedAiLayerIds: Set<String>,
    val removedAiElementCount: Int,
    val preservedUserLayerIds: Set<String>,
    val message: String,
)
