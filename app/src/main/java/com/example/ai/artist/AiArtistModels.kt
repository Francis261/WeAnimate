package com.example.ai.artist

import android.graphics.Bitmap
import java.util.UUID

/**
 * Explicit capability flags declared by each AI provider/model so the orchestrator
 * adapts automatically instead of assuming every model can generate images or see pixels.
 */
data class AiModelCapabilities(
    val providerName: String,
    val modelLabel: String,
    val supportsReasoning: Boolean = true,
    val supportsVision: Boolean = true,
    val supportsToolCalling: Boolean = true,
    val supportsDirectImageGen: Boolean = false,
    /**
     * Provider-reported model context window in tokens, or 0 when the provider does not
     * expose it. The orchestrator falls back to a configurable default in that case and
     * never assumes every provider supports the maximum allowed window.
     */
    val contextWindowTokens: Int = 0,
    /** Maximum tokens the provider allows the model to emit for one response. */
    val maxOutputTokens: Int = 8_192,
)

/**
 * User-selectable execution strategy for the Agentic AI Artist.
 */
enum class AiArtistRunMode(val label: String, val subtitle: String) {
    AUTO("Auto", "Direct gen when available, else Native Artist"),
    NATIVE_STUDIO("Native Artist", "Paint layer-by-layer with live vision"),
    DIRECT_IMAGE("Direct Image", "One-shot raster gen (falls back if unavailable)"),
}

enum class ArtistLayerRole(val label: String) {
    BACKGROUND("Background"),
    SKETCH("Sketch"),
    LINE_ART("Line Art"),
    BASE_COLOR("Base Color"),
    SHADING("Shading"),
    HIGHLIGHTS("Highlights"),
    DETAILS("Details"),
    FX("FX"),
    POLISH("Polish"),
}

enum class ArtistStageStatus(val label: String) {
    PENDING("Pending"),
    IN_PROGRESS("In progress"),
    NEEDS_REVISION("Revising"),
    NEEDS_MANUAL_REVIEW("Needs review"),
    COMPLETED("Completed"),
    SKIPPED("Skipped"),
    FAILED("Failed"),
}

enum class ArtistViewportMode {
    FULL_CANVAS,
    ZOOM_REGION,
    SINGLE_LAYER,
    SILHOUETTE,
    LINE_ART,
    COLOR_PASS,
    CHARACTER_ONLY,
    MOTION_PATH,
    CONTACT_SHEET,
    LOOP_SEAM,
    ONION_SKIN,
}

data class ArtistInspectionRequest(
    val mode: ArtistViewportMode = ArtistViewportMode.FULL_CANVAS,
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
    val layerName: String = "",
    val reason: String = "",
    val applyCamera: Boolean = true,
)

data class ArtistStage(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val layerRole: ArtistLayerRole = ArtistLayerRole.DETAILS,
    val targetLayerName: String,
    val goal: String,
    val status: ArtistStageStatus = ArtistStageStatus.PENDING,
    val notes: String = "",
    val attempts: Int = 0,
    val maxAttempts: Int = 20,
    val verified: Boolean = false,
    val lastQcScore: Int? = null,
)

data class ArtistPendingConfirmation(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val detail: String,
    val affectedLayerName: String,
    val toolKind: ArtistNativeToolKind,
    val opSignature: String = "",
    val affectedLayerId: String = "",
)

data class ArtistLayerChoice(
    val id: String,
    val name: String,
    val isLocked: Boolean = false,
    val isVisible: Boolean = true,
)

/**
 * Persistent structured working memory that survives context limits, pauses, retries,
 * and individual model turns.
 */
data class ArtistTaskState(
    val taskId: String = UUID.randomUUID().toString(),
    val projectId: String = "",
    val originalRequest: String,
    val mainObjective: String,
    val styleNotes: String = "",
    val paletteHexes: List<String> = emptyList(),
    val completionCriteria: List<String> = emptyList(),
    val stages: List<ArtistStage> = emptyList(),
    val activeStageIndex: Int = 0,
    val layerRegistry: Map<String, String> = emptyMap(), // layerRole or name -> LayerData.id
    val aiAuthoredLayerIds: Set<String> = emptySet(),
    val aiAuthoredElementIds: Set<String> = emptySet(),
    val decisions: List<String> = emptyList(),
    val identifiedIssues: List<String> = emptyList(),
    val correctionsApplied: List<String> = emptyList(),
    val executedOpSignatures: Set<String> = emptySet(),
    val pendingUserNotes: List<String> = emptyList(),
    val iterationCount: Int = 0,
    val maxIterations: Int = 18,
    val recoveryAttempts: Int = 0,
    val lastOperation: String = "Planning artwork…",
    val lastCritique: String = "",
    val lastError: String? = null,
    val activeModelLabel: String = "",
    val fallbackNotice: String? = null,
    val lastInspectionMode: ArtistViewportMode = ArtistViewportMode.FULL_CANVAS,
    val lastInspectionLabel: String = "Full Canvas",
    val lastQcDocumentRevision: Long = -1L,
    val isPaused: Boolean = false,
    val isStopped: Boolean = false,
    val isCompleted: Boolean = false,
    val awaitingConfirmation: ArtistPendingConfirmation? = null,
    val updatedAtMs: Long = System.currentTimeMillis(),
    // Persistent Animation Task Manager state (backward-compatible defaults)
    val layerEntries: Map<String, LayerRegistryEntry> = emptyMap(),
    val animationTasks: List<AnimationTaskComponent> = emptyList(),
    val activeLayerId: String? = null,
    val activeFrameIndex: Int = 0,
    val operationLedger: List<OperationRecord> = emptyList(),
    val projectRevision: Long = 0L,
    val lastReconciliationSummary: String = "",
    val lastProgressLabel: String = "",
    // ------------------------------------------------------------------
    // Scene representation (Part 2) — the authoritative description of what
    // the shot contains, which objects are allowed to move, and which
    // background artwork has been accepted as the reference.
    // ------------------------------------------------------------------
    val sceneModel: AiArtistSceneModel = AiArtistSceneModel(),
    // ------------------------------------------------------------------
    // Renewable execution (Part 9) — a task runs in renewable batches. A batch
    // ending is NOT task completion; the loop automatically starts the next
    // batch while work remains.
    // ------------------------------------------------------------------
    val executionBatch: Int = 0,
    /** Model calls consumed inside the current batch. */
    val batchCallCount: Int = 0,
    /** Model calls consumed across the whole task. */
    val totalModelCalls: Int = 0,
    /** Hard safety ceiling on total model calls for one task. */
    val maxTotalModelCalls: Int = 240,
    /** Consecutive batches that produced no new artwork. */
    val noProgressBatches: Int = 0,
    /** Model calls consumed by the most recent batch. */
    val lastBatchCallCount: Int = 0,
    // ------------------------------------------------------------------
    // Context management (Part 10)
    // ------------------------------------------------------------------
    val contextCompactionCount: Int = 0,
    val contextEstimateTokens: Int = 0,
    val lastContextBudgetSource: String = "",
    /** Op signatures the user explicitly declined so the AI skips them and keeps working. */
    val declinedOpSignatures: Set<String> = emptySet(),
    /** High-water progress percent so blocking/stopping never drops the bar back to 0%. */
    val lastKnownProgressPercent: Int = 0,
) {
    val progressPercent: Int
        get() {
            if (isCompleted) return 100
            if (stages.isEmpty()) return lastKnownProgressPercent.coerceIn(0, 99)
            val done = stages.count {
                it.status == ArtistStageStatus.COMPLETED || it.status == ArtistStageStatus.SKIPPED
            }
            val activeStage = stages.any {
                it.status == ArtistStageStatus.IN_PROGRESS ||
                    it.status == ArtistStageStatus.NEEDS_REVISION ||
                    it.status == ArtistStageStatus.NEEDS_MANUAL_REVIEW
            }
            val frameFraction = if (animationTasks.isNotEmpty()) {
                val totalPlanned = animationTasks.sumOf { it.totalPlannedFrames.coerceAtLeast(1) }
                val totalDone = animationTasks.sumOf { it.completedFrameCount.coerceAtLeast(0) }
                if (totalPlanned > 0) (totalDone.toFloat() / totalPlanned.toFloat()).coerceIn(0f, 0.99f) else 0f
            } else 0f
            val stepFraction = when {
                activeStage && totalModelCalls > 0 -> (0.25f + (iterationCount.coerceAtLeast(1) * 0.08f)).coerceAtMost(0.85f)
                activeStage -> 0.35f
                else -> 0f
            }
            val stageProgress = (((done + stepFraction) / stages.size.coerceAtLeast(1)) * 100f).toInt()
            val animProgress = (frameFraction * 100f).toInt()
            return maxOf(lastKnownProgressPercent, stageProgress, animProgress).coerceIn(0, 99)
        }

    val currentStage: ArtistStage?
        get() = stages.getOrNull(activeStageIndex.coerceIn(0, (stages.size - 1).coerceAtLeast(0)))
}

enum class ArtistNativeToolKind {
    // Layers
    CREATE_LAYER,
    SELECT_LAYER,
    SET_LAYER_PROPS,
    DUPLICATE_LAYER,
    DELETE_LAYER,
    REORDER_LAYER,
    MERGE_LAYER_DOWN,
    FLATTEN_VISIBLE_LAYERS,
    CLEAR_LAYER,
    // Background, Palette & Drawing
    SET_BACKGROUND,
    SET_PALETTE,
    DRAW_ELEMENTS,
    // Editing, Selection & Grouping
    ERASE_REGION,
    RECOLOR_ELEMENTS,
    ADJUST_COLORS,
    TRANSFORM_ELEMENTS,
    DUPLICATE_ELEMENTS,
    MOVE_ELEMENTS_TO_LAYER,
    DELETE_ELEMENTS,
    GROUP_ELEMENTS,
    UNGROUP_ELEMENTS,
    // Cleanup & FX Studio
    APPLY_CLEANUP,
    ADD_CEL_SHADE,
    ADD_PARTICLES,
    ADD_ACTION_BURST,
    ADD_TRANSITION,
    SET_LAYER_FX,
    SET_DIRECTOR_STYLE,
    // Animation & Timeline
    SET_FRAME_SETTINGS,
    ADD_KEYFRAME,
    TWEEN_FRAMES,
    COPY_FRAME_ELEMENTS,
    APPLY_SQUASH_STRETCH,
    ADD_CYCLE_GUIDE,
    BRIDGE_LOOP,
    SET_STORYBOARD_MARKERS,
    // Scenes, Camera, Rigging & Guides
    ADD_SCENE,
    SWITCH_SCENE,
    SET_CAMERA_KEYFRAME,
    SET_LAYER_RIG,
    SET_STUDIO_GUIDES,
    // Asset Library
    SAVE_TO_ASSET_LIBRARY,
    PLACE_ASSET_SYMBOL,
    // Self-Correction, Vision, Flow & Export
    UNDO_LAST_STEP,
    INSPECT_CANVAS,
    UPDATE_STAGE,
    EXPORT_PROJECT,
    FINISH_TASK,
    // Path Editing, Canvas Notes, Skeletal IK, Clips & Motion QC (M2-M6)
    EDIT_PATH_POINTS,
    ADD_ANNOTATION,
    RESOLVE_ANNOTATION,
    SOLVE_IK,
    CREATE_ANIMATION_CLIP,
    ANALYZE_MOTION,
    // Character Identity & Model Sheets
    REGISTER_CHARACTER,
    CREATE_MODEL_SHEET,
    // Scene, Backdrop, Prop, Production, Review & Media
    PAINT_ANIME_BACKDROP,
    PLACE_STUDIO_PROP,
    PLACE_OBJECT_BLUEPRINT,
    ANIMATE_PARTS,
    SET_SCENE_LIGHTING,
    TRANSFORM_LAYER_FRAMES,
    CREATE_PRODUCTION,
    RENAME_LAYER,
    DUPLICATE_FRAME,
    RESIZE_TIMELINE,
    REVIEW_VIDEO,
    GENERATE_IMAGE_ASSET,
    // Human-Parity Interactive Tools
    SET_BRUSH,
    SET_COLOR,
    FLOOD_FILL,
    SELECT_ELEMENTS,
    LASSO_CUTOUT,
    TRANSFORM_SELECTION,
    COPY_PASTE_ELEMENTS,
    ADD_TEXT,
    PLAYBACK_CONTROL,
    // Director Bridge: Tracker Tags, Range FX & Motion Smear
    TAG_ELEMENTS_WITH_TRACKER,
    APPLY_TRACKER_FX_RANGE,
    CREATE_SMEAR_FRAME,
}

data class ArtistFrameSpec(
    val frameIndex: Int, // 0-based
    val elements: List<ArtistElementSpec> = emptyList(),
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotationDeg: Float = 0f,
)

data class ArtistPoint(
    val x: Float,
    val y: Float,
    val pressure: Float = 1f,
    val inHandleX: Float? = null,
    val inHandleY: Float? = null,
    val outHandleX: Float? = null,
    val outHandleY: Float? = null,
)

data class ArtistElementSpec(
    val shape: String = "PATH", // PATH | OVAL | RECT | TRIANGLE | STAR | ARROW | LINE | TEXT | ERASER_PATH
    val colorHex: String = "#16161D",
    val fillHex: String = "",
    val gradientEndHex: String = "",
    val gradientStyle: String = "NONE", // NONE | LINEAR | RADIAL
    val brushStyle: String = "PEN",
    val filled: Boolean = false,
    val smoothCurve: Boolean = true,
    val isClosedPath: Boolean = false,
    val tapered: Boolean = false,
    val alphaClipped: Boolean = false,
    val blurStrength: Float = 0f,
    val strokeWidth: Float = 0.012f,
    val opacity: Float = 1f,
    val brushSpacing: Float? = null,
    val brushJitter: Float? = null,
    val brushTaper: Float? = null,
    val pressureResponse: Float? = null,
    val brushFlow: Float? = null,
    val points: List<ArtistPoint> = emptyList(),
    val text: String = "",
    val textSize: Float = 0.08f,
    val textFont: String = "SANS",
    val textStyle: String = "BOLD",
    val textEffect: String = "NONE",
    val textEffectColorHex: String = "",
    val textAnimation: String = "NONE",
    val textLetterSpacing: Float = 0f,
    val textRotationDeg: Float = 0f,
    val label: String = "",
    val groupTag: String = "",
    val trackerTagName: String = "",
    val characterId: String = "",
    val partId: String = "",
    val correspondenceGroupId: String = "",
    val poseRole: String = "",
    // Optional hybrid spatial grid references (continuous points always take full precision)
    val regionCells: List<Int> = emptyList(),
    val gridResolution: String = "",
    val centerX: Float? = null,
    val centerY: Float? = null,
    val radius: Float? = null,
    // General-purpose landmark attachment, mirror symmetry & surface snapping (characters & objects!)
    val attachTo: String = "",
    val anchor: String = "",
    val anchorOffsetX: Float = 0f,
    val anchorOffsetY: Float = 0f,
    val mirrorX: Boolean = false,
    val snapToSurface: Boolean = false,
)

data class ArtistFxSpec(
    val brightness: Float = 0f,       // -100..100
    val contrast: Float = 1f,         // 0.2..2.2
    val clarity: Float = 0f,          // -100..100
    val saturation: Float = 1f,       // 0..2.2
    val shadows: Float = 0f,          // -100..100
    val highlights: Float = 0f,       // -100..100
    val temperature: Float = 0f,      // -100..100
    val hueShiftDeg: Float = 0f,      // -180..180
    val enhancePreset: String = "",
    val enhanceStrength: Float = 1f,
    val glowRadius: Float = 0f,
    val glowColorHex: String = "",
    val shadowOffsetX: Float = 0f,
    val shadowOffsetY: Float = 0f,
    val shadowBlur: Float = 0f,
    val shadowColorHex: String = "",
    val perspectiveTiltX: Float = 0f,
    val perspectiveTiltY: Float = 0f,
    val skewXDeg: Float = 0f,
    val skewYDeg: Float = 0f,
    val dispersionAmount: Float = 0f,
    val dispersionSpread: Float = 0.55f,
    val dispersionAngleDeg: Float = 0f,
    val dispersionSize: Float = 1f,
    val dispersionStyle: String = "",
    val reflectionMode: String = "",
    val reflectionOpacity: Float = 0.45f,
    val reflectionFade: Float = 0.72f,
    val reflectionGap: Float = 0.02f,
    val reflectionBlur: Float = 3f,
    val reflectionRipple: Float = 0f,
    val vignette: Float = 0f,
    val chromaticShift: Float = 0f,
    val pixelate: Float = 0f,
    val asKeyframe: Boolean = false,
)

data class ArtistNativeToolCall(
    val tool: ArtistNativeToolKind,
    val layerId: String = "",
    val layerName: String = "",
    val targetLayerName: String = "", // destination for MOVE_ELEMENTS_TO_LAYER / parent layer name
    val layerRole: String = "",
    val layerPurpose: String = "",
    val taskId: String = "",
    val layerIndex: Int = -1, // for REORDER_LAYER
    val opacity: Float = -1f,
    val blendMode: String = "",
    val visible: Boolean? = null,
    val locked: Boolean? = null,
    val alphaLock: Boolean? = null,
    val clipToBelow: Boolean? = null,
    val parallaxDepth: Float = -1f,
    val trimStartFrame: Int = -1,
    val trimEndFrame: Int = -1,
    val colorHex: String = "",
    val secondaryHex: String = "",
    val gradientBottomHex: String = "",
    val hexColors: List<String> = emptyList(),
    val elements: List<ArtistElementSpec> = emptyList(),
    val targetLabel: String = "",
    val groupTag: String = "",
    val trackerTagName: String = "",
    val regionLeft: Float = 0f,
    val regionTop: Float = 0f,
    val regionRight: Float = 1f,
    val regionBottom: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotationDeg: Float = 0f,
    val flipX: Boolean = false,
    val flipY: Boolean = false,
    // Color adjustment deltas (used by ADJUST_COLORS)
    val hueShiftDeg: Float = 0f,
    val saturationMult: Float = 1f,
    val brightnessDelta: Float = 0f,
    // FX / Presets
    val fx: ArtistFxSpec? = null,
    val preset: String = "",
    val intensity: Float = 0.6f,
    val overlayMode: String = "",
    val letterbox: String = "",
    val safeZone: String = "",
    // Animation / Timeline / Scenes / Camera / Rig / Guides
    val frameIndex: Int = -1,      // 0-based target frame
    val endFrameIndex: Int = -1,   // 0-based end frame for ranges/tweening/copy
    val frameCount: Int = -1,
    val fps: Int = -1,
    val holdCount: Int = -1,
    val frameTag: String = "",     // NONE | KEY | BREAKDOWN | INBETWEEN
    val frameLabel: String = "",
    val loopInFrame: Int = -1,
    val loopOutFrame: Int = -1,
    val easing: String = "",       // KeyframeEasing or TweenEasing
    val transition: String = "",   // SceneTransition
    val sceneIndex: Int = -1,
    val sceneName: String = "",
    val copyBg: Boolean = true,
    val cameraCenterX: Float = 0.5f,
    val cameraCenterY: Float = 0.5f,
    val cameraZoom: Float = 1f,
    val rigPivotX: Float = 0.5f,
    val rigPivotY: Float = 0.65f,
    val rigJointX: Float = 0.5f,
    val rigJointY: Float = 0.35f,
    val rigSwingStartDeg: Float = -22f,
    val rigSwingEndDeg: Float = 22f,
    val bakeRigSwing: Boolean = false,
    val guideMode: String = "",
    val modelSheetPreset: String = "",
    val symmetryMode: String = "",
    val onionSkinEnabled: Boolean? = null,
    val markerLabels: List<String> = emptyList(),
    val markerFrames: List<Int> = emptyList(), // 0-based frame indices aligned with markerLabels
    // Asset Library
    val assetName: String = "",
    val assetFolder: String = "",
    val assetTags: String = "",
    // Stage & Vision & Control
    val stageStatus: String = "", // IN_PROGRESS | NEEDS_REVISION | COMPLETED | SKIPPED
    val stageNotes: String = "",
    val inspectionMode: String = "FULL_CANVAS", // FULL_CANVAS | ZOOM_REGION | SINGLE_LAYER
    val reason: String = "",
    val confirmed: Boolean = false,
    val operationId: String = "",
    // Path editing, annotations, skeleton IK, animation clips & motion analysis (M2-M6)
    val pathEditMode: String = "", // MOVE | INSERT | DELETE | SMOOTH | SIMPLIFY | TAPER | TRANSFORM_SEGMENT
    val pointIndex: Int = -1,
    val endPointIndex: Int = -1,
    val targetX: Float = 0.5f,
    val targetY: Float = 0.5f,
    val tolerance: Float = 0.004f,
    val annotationText: String = "",
    val annotationId: String = "",
    val skeletonName: String = "",
    val ikTargetName: String = "",
    val clipName: String = "",
    val clipActionType: String = "WALK",
    // Migrated Scene, Prop, Production, Review, Media & Interactive fields
    val applyToAllFrames: Boolean = false,
    val insertAtBottom: Boolean = false,
    val durationFrames: Int = 0,
    val prompt: String = "",
    val scope: String = "",
    val mediaMode: String = "",
    val quality: String = "",
    val artStyle: String = "",
    val motion: String = "",
    val spriteFrames: Int = 4,
    val removeBg: Boolean = true,
    val targetSurfaceY: Float? = null,
    val alignLayerName: String = "",
    val frames: List<ArtistFrameSpec> = emptyList(),
    val points: List<ArtistPoint> = emptyList(),
    val activeTool: String = "",
    val brushStyle: String = "",
    val strokeWidth: Float? = null,
    val brushStabilizer: Float? = null,
    val fillMode: String = "",
    val brushSpacing: Float? = null,
    val brushJitter: Float? = null,
    val brushTaper: Float? = null,
    val pressureResponse: Float? = null,
    val brushFlow: Float? = null,
    val gradientStyle: String = "",
    val harmonyMode: String = "",
    val recolorFromHex: String = "",
    val pickX: Float? = null,
    val pickY: Float? = null,
    val selectMode: String = "",
    val lassoOp: String = "",
    val transformOp: String = "",
    val clipboardOp: String = "",
    val text: String = "",
    val textSize: Float? = null,
    val textFont: String = "",
    val textStyle: String = "",
    val textEffect: String = "",
    val textAnimation: String = "",
    val textLetterSpacing: Float = 0f,
    val playbackAction: String = "",
    // Character Identity & Model Sheet fields
    val characterId: String = "",
    val characterName: String = "",
    val characterDescription: String = "",
    val headToBodyRatio: Float = 7.2f,
    val skinHex: String = "",
    val hairHex: String = "",
    val eyeHex: String = "",
    val outfitHex: String = "",
    val eyeShape: String = "",
    val hairstyle: String = "",
    val clothingDescription: String = "",
    val features: List<String> = emptyList(),
    val accessories: List<String> = emptyList(),
    // Optional hybrid spatial grid references for tool-level targeting & validation
    val regionCells: List<Int> = emptyList(),
    val gridResolution: String = "",
    val centerX: Float? = null,
    val centerY: Float? = null,
    val radius: Float? = null,
    // Tool-level defaults inherited by child DRAW_ELEMENTS specs
    val attachTo: String = "",
    val anchor: String = "",
    val mirrorX: Boolean = false,
    val snapToSurface: Boolean = false,
    // Relative scene composition, depth scaling, and collision-free overlap avoidance
    val placeRelation: String = "",
    val relativeTo: String = "",
    val depthPlane: String = "",
    val spacing: Float = 0.035f,
    val avoidOverlap: Boolean = true,
    val allowOverlap: Boolean = false,
    // Smart part motion & unified scene lighting parameters
    val motionCycles: Float = 1.0f,
    val motionTravelX: Float = 0f,
    val lightAngleDeg: Float? = null,
)

data class ArtistPlanResponse(
    val mainObjective: String,
    val styleNotes: String,
    val paletteHexes: List<String>,
    val completionCriteria: List<String>,
    val stages: List<ArtistStage>,
    val summary: String,
)

data class ArtistStepResponse(
    val observation: String,
    val critique: String,
    val detectedIssues: List<String>,
    val correctionsNote: String,
    val decisionNote: String,
    val toolCalls: List<ArtistNativeToolCall>,
    val nextInspection: ArtistInspectionRequest? = null,
    val stageComplete: Boolean = false,
    val taskFinished: Boolean = false,
    val modelLabel: String = "",
    val reply: String = "",
    val intent: String = "ACT",
    val questionCard: com.example.ai.AiQuestionCardData? = null,
    // Explicit per-frame drawing completion evidence reported by the model (0-based indices).
    // Never trusted blindly — always validated against live ProjectData and technical verification.
    val completedFrames: List<Int> = emptyList(),
    val frameComplete: Boolean = false,
)

/**
 * Lightweight UI summary of the active AI Animation Director session exposed to
 * the Floating HUD and Activity Panel without leaking full plan graphs into Compose.
 */
data class DirectorUiSummary(
    val overallStatusLabel: String = "",
    val isAccepted: Boolean = false,
    val hasUnfinishedResume: Boolean = false,
    val checkpointCount: Int = 0,
    val continuityDefectCount: Int = 0,
    val continuityHighlights: List<String> = emptyList(),
    val canRollback: Boolean = false,
    val aiLayerCount: Int = 0,
    val taggedElementCount: Int = 0,
    val visualReviewSource: String = "UNREVIEWED",
)

/**
 * Live UI state exposed to the AI Artist Activity Panel and floating mini-bar.
 */
data class AiArtistUiState(
    val isActive: Boolean = false,
    val isRunning: Boolean = false,
    val task: ArtistTaskState? = null,
    val runMode: AiArtistRunMode = AiArtistRunMode.AUTO,
    val latestVisionPath: String? = null,
    val capabilities: AiModelCapabilities? = null,
    val logFeed: List<String> = emptyList(),
    val directorSummary: DirectorUiSummary? = null,
    /** True when the user granted the AI full permission (destructive actions run unasked). */
    val autoApproveDestructive: Boolean = false,
)

/**
 * Model-agnostic provider interface separating reasoning, vision, tool-calling,
 * and direct image generation capabilities.
 */
interface AiArtistProvider {
    val capabilities: AiModelCapabilities

    suspend fun planArtwork(
        userRequest: String,
        studioSnapshot: String,
        currentCanvasBitmap: Bitmap?,
    ): ArtistPlanResponse

    suspend fun executeArtistStep(
        workingMemorySummary: String,
        studioSnapshot: String,
        canvasBitmap: Bitmap?,
        stageInstruction: String,
    ): ArtistStepResponse

    /**
     * Post-drawing visual inspection against the actual newly rendered bitmap.
     * Providers without vision support or unable to execute the inspection return null;
     * the caller must NEVER report "VISION_MODEL" unless a non-null record confirms
     * [com.example.ai.artist.director.VisionInspectionRecord.actualInspectionPerformed]
     * and [com.example.ai.artist.director.VisionInspectionRecord.imageDelivered] for the
     * current document revision.
     */
    suspend fun reviewRenderedArtwork(
        objective: String,
        frameIndices: List<Int>,
        componentIds: List<String>,
        renderedBitmap: Bitmap,
        projectRevision: Long,
        geometrySummary: String,
    ): com.example.ai.artist.director.VisionInspectionRecord? = null

    suspend fun planAnimatic(
        storyIdea: String,
        sceneCount: Int = 3,
    ): com.example.ai.AiAnimaticPlan = throw UnsupportedOperationException("${capabilities.providerName} does not support animatic planning.")

    suspend fun tryDirectImageGen(
        userRequest: String,
        projectAspectRatio: Float,
    ): Result<Bitmap> = Result.failure(UnsupportedOperationException("${capabilities.providerName} does not support direct image generation."))
}
