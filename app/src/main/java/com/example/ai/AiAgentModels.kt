package com.example.ai

import java.util.UUID

enum class AiChatRole {
    USER,
    ASSISTANT,
}

enum class AiToolKind(val label: String) {
    DRAW_ARTWORK("Draw Vectors"),
    CREATE_PRODUCTION("Full Animation"),
    CREATE_SYMBOL_ASSET("Save Asset"),
    GENERATE_IMAGE_ASSET("AI Image Asset"),
    SET_PALETTE("Set Palette"),
    ADD_PARTICLES("Particles FX"),
    ADD_ACTION_BURST("Action Burst"),
    ADD_CYCLE_GUIDE("Cycle Guide"),
    APPLY_SQUASH_STRETCH("Squash & Stretch"),
    ADD_CEL_SHADE("Cel Shade"),
    ADD_TRANSITION("Transition / Shake"),
    SET_STORYBOARD_MARKERS("Scene Markers"),
    SET_DIRECTOR_STYLE("Director Style"),
    BRIDGE_LOOP("Bridge Loop"),
    CLEANUP_LAYER("Cleanup Strokes"),
    EXPORT_VIDEO("Export Video"),
    REVIEW_VIDEO("Review Video"),
    CRITIQUE_FRAME("Frame Critique"),
    ADD_SCENE("Add Scene"),
    SWITCH_SCENE("Switch Scene"),
    ADD_KEYFRAME("Add Keyframe"),
    ADD_CAMERA_KEYFRAME("Camera Move"),
    COPY_FRAME_TO_ALL("Hold Across Frames"),
    SET_LAYER_PROPERTIES("Layer Style"),
    PAINT_ANIME_BACKDROP("Anime Backdrop"),
    DELETE_LAYER("Delete Layer"),
    RENAME_LAYER("Rename Layer"),
    DUPLICATE_FRAME("Duplicate Frame"),
    APPLY_LAYER_EFFECT("Adjust & FX"),
    RESIZE_TIMELINE("Resize Timeline"),
    SET_BRUSH("Brush & Tuning"),
    SET_COLOR("Color & Eyedropper"),
    FLOOD_FILL("Fill & Gradient"),
    SELECT_ELEMENTS("Select"),
    LASSO_CUTOUT("Freehand Lasso"),
    TRANSFORM_SELECTION("Transform Selection"),
    COPY_PASTE_ELEMENTS("Copy / Paste"),
    ADD_TEXT("Text Studio"),
    PLAYBACK_CONTROL("Playback / Run"),
    TRANSFORM_LAYER_FRAMES("Align Layer Frames"),
    PLACE_STUDIO_PROP("Studio Prop"),
    PLACE_ASSET_SYMBOL("Place Asset"),
}

data class AiToolExecutionBadge(
    val id: String = UUID.randomUUID().toString(),
    val kind: AiToolKind,
    val title: String,
    val detail: String,
    val succeeded: Boolean = true,
) {
    fun toToolCallBlock(): AiToolCallBlockItem = AiToolCallBlockItem(
        id = id,
        toolName = kind.name,
        displayTitle = title.ifBlank { kind.label },
        category = when (kind) {
            AiToolKind.DRAW_ARTWORK, AiToolKind.CREATE_PRODUCTION, AiToolKind.PAINT_ANIME_BACKDROP,
            AiToolKind.SET_BRUSH, AiToolKind.FLOOD_FILL, AiToolKind.ADD_TEXT,
            AiToolKind.PLACE_STUDIO_PROP -> "Draw"
            AiToolKind.CREATE_SYMBOL_ASSET, AiToolKind.PLACE_ASSET_SYMBOL -> "Asset"
            AiToolKind.GENERATE_IMAGE_ASSET -> "Media"
            AiToolKind.SET_PALETTE, AiToolKind.ADD_CEL_SHADE, AiToolKind.SET_DIRECTOR_STYLE,
            AiToolKind.SET_LAYER_PROPERTIES, AiToolKind.APPLY_LAYER_EFFECT, AiToolKind.SET_COLOR -> "Style"
            AiToolKind.ADD_PARTICLES, AiToolKind.ADD_ACTION_BURST, AiToolKind.ADD_TRANSITION -> "FX"
            AiToolKind.ADD_CYCLE_GUIDE, AiToolKind.APPLY_SQUASH_STRETCH, AiToolKind.ADD_KEYFRAME,
            AiToolKind.BRIDGE_LOOP, AiToolKind.COPY_FRAME_TO_ALL, AiToolKind.DUPLICATE_FRAME,
            AiToolKind.PLAYBACK_CONTROL, AiToolKind.TRANSFORM_LAYER_FRAMES -> "Motion"
            AiToolKind.ADD_CAMERA_KEYFRAME -> "Camera"
            AiToolKind.ADD_SCENE, AiToolKind.SWITCH_SCENE, AiToolKind.SET_STORYBOARD_MARKERS,
            AiToolKind.RESIZE_TIMELINE -> "Scene"
            AiToolKind.CLEANUP_LAYER, AiToolKind.DELETE_LAYER, AiToolKind.RENAME_LAYER,
            AiToolKind.SELECT_ELEMENTS, AiToolKind.LASSO_CUTOUT, AiToolKind.TRANSFORM_SELECTION,
            AiToolKind.COPY_PASTE_ELEMENTS -> "Edit"
            AiToolKind.EXPORT_VIDEO -> "Export"
            AiToolKind.REVIEW_VIDEO, AiToolKind.CRITIQUE_FRAME -> "Vision"
        },
        status = if (succeeded) AiToolCallStatus.DONE else AiToolCallStatus.ERROR,
        summary = detail.ifBlank { if (succeeded) "Completed" else "Failed" },
        detailLines = listOfNotNull(
            "Tool: ${kind.label}",
            detail.takeIf { it.isNotBlank() }?.let { "Outcome: $it" },
        ),
    )
}

data class AiChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: AiChatRole,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val mode: AiChatMode = AiChatMode.DRAW,
    val toolBadges: List<AiToolExecutionBadge> = emptyList(),
    val toolBlocks: List<AiToolCallBlockItem> = emptyList(),
    val planCard: AiPlanCardData? = null,
    val questionCard: AiQuestionCardData? = null,
    val attachedFrameLabel: String? = null,
    val visionPreviewPath: String? = null,
    val generatedImagePath: String? = null,
    val generatedFramePaths: List<String> = emptyList(),
    val generatedIsCutout: Boolean = false,
    val generatedTitle: String = "",
    val generatedFps: Int = 12,
    val modelLabel: String = "",
    val thought: String = "",
    val wasCompacted: Boolean = false,
    val hasExportAction: Boolean = false,
    val isError: Boolean = false,
    val isMaxTokenError: Boolean = false,
    val canRetry: Boolean = false,
    val isResumeTaskRetry: Boolean = false,
    val retryPrompt: String? = null,
    val retryAttachFrame: Boolean = false,
) {
    /** Unified list of tool call blocks (falls back to converting legacy badges). */
    val effectiveToolBlocks: List<AiToolCallBlockItem>
        get() = toolBlocks.ifEmpty { toolBadges.map { it.toToolCallBlock() } }
}

data class AiVectorPoint(
    val x: Float,
    val y: Float,
    val pressure: Float = 1f,
)

data class AiVectorElementSpec(
    val shape: String, // "LINE", "OVAL", "RECT", "TRIANGLE", "STAR", "ARROW", "PATH", "TEXT"
    val colorHex: String,
    val gradientEndHex: String = "",
    val gradientStyle: String = "", // NONE | LINEAR | RADIAL
    val brushStyle: String = "PEN",
    val filled: Boolean = false,
    val strokeWidth: Float = 0.014f,
    val opacity: Float = 1f,
    val points: List<AiVectorPoint> = emptyList(),
    val text: String = "",
    val tapered: Boolean = false,
    val alphaClipped: Boolean = false,
    val blurStrength: Float = 0.65f,
    val brushSpacing: Float? = null,
    val brushJitter: Float? = null,
    val brushTaper: Float? = null,
    val pressureResponse: Float? = null,
    val brushFlow: Float? = null,
    val label: String = "",
    val textSize: Float? = null,
    val textFont: String = "",
    val textStyle: String = "",
    val textEffect: String = "",
    val textEffectColorHex: String = "",
    val textAnimation: String = "",
    val textLetterSpacing: Float? = null,
    val textRotationDeg: Float? = null,
)

data class AiFrameSpec(
    val frameIndex: Int, // 0-based
    val elements: List<AiVectorElementSpec> = emptyList(),
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotationDeg: Float = 0f,
)

data class AiMarkerSpec(
    val frameNumber: Int, // 1-based
    val label: String,
)

data class AiToolCall(
    val tool: AiToolKind,
    val layerName: String = "",
    val assetName: String = "",
    val preset: String = "",
    val colorHex: String = "",
    val secondaryHex: String = "",
    val bgHex: String = "",
    val fps: Int = 0,
    val frameCount: Int = 0,
    val startFrame: Int = -1, // 0-based when >= 0
    val durationFrames: Int = 0,
    val intensity: Float = 0.7f,
    val prompt: String = "",
    val overlayMode: String = "",
    val letterbox: String = "",
    val safeZone: String = "",
    val hexColors: List<String> = emptyList(),
    val markers: List<AiMarkerSpec> = emptyList(),
    val elements: List<AiVectorElementSpec> = emptyList(),
    val frames: List<AiFrameSpec> = emptyList(),
    val sceneIndex: Int = -1,
    val transition: String = "",
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotationDeg: Float = 0f,
    val easing: String = "",
    val copyBg: Boolean = false,
    val mediaMode: String = "", // BACKGROUND | CUTOUT_ASSET | SPRITE_CLIP | RESTYLE_FRAME
    val quality: String = "", // FAST | STUDIO_PRO
    val artStyle: String = "", // ANIME_CEL | CARTOON_2D | WATERCOLOR | COMIC_INK | CHIBI | PIXEL_SPRITE | ISOMETRIC
    val motion: String = "", // WALK | RUN | IDLE | JUMP | ATTACK | CAST | FX_BURST | CUSTOM
    val spriteFrames: Int = 4, // 4 | 6 | 8
    val removeBg: Boolean = true,
    val applyToAllFrames: Boolean = false,
    val insertAtBottom: Boolean = false,
    val opacity: Float = 1f,
    val blendMode: String = "",
    val clipToBelow: Boolean = false,
    val zOrder: String = "", // TOP | BOTTOM | UP | DOWN
    val visible: Boolean = true,
    val zoom: Float = 1f,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    // Adjust & Creative FX params for APPLY_LAYER_EFFECT
    val brightness: Float? = null,     // -100..100
    val contrast: Float? = null,       // 0.2..2.2
    val clarity: Float? = null,        // -100..100
    val saturation: Float? = null,     // 0..2.2
    val shadows: Float? = null,        // -100..100
    val highlights: Float? = null,     // -100..100
    val temperature: Float? = null,    // -100..100
    val hueShiftDeg: Float? = null,    // -180..180
    val glowRadius: Float? = null,     // 0..24
    val dispersionAmount: Float? = null, // 0..1
    val reflectionMode: String = "",   // OFF|BOTTOM|TOP|LEFT|RIGHT
    val vignette: Float? = null,       // 0..1
    val chromaticShift: Float? = null, // 0..1
    // Human-parity interactive fields (brushes, tuning, eyedropper, select, lasso, copy/paste, text, playback)
    val hasOpacity: Boolean = false,
    val activeTool: String = "",       // DRAW|SELECT|SHAPES|TEXT|FILL|EYEDROPPER|ERASER
    val brushStyle: String = "",
    val strokeWidth: Float? = null,
    val brushStabilizer: Float? = null,
    val symmetryMode: String = "",     // OFF|HORIZONTAL|VERTICAL|QUAD
    val fillMode: String = "",         // BUCKET|LAYER
    val brushSpacing: Float? = null,
    val brushJitter: Float? = null,
    val brushTaper: Float? = null,
    val pressureResponse: Float? = null,
    val brushFlow: Float? = null,
    val gradientStyle: String = "",    // NONE|LINEAR|RADIAL
    val harmonyMode: String = "",      // COMPLEMENTARY|ANALOGOUS|TRIADIC|MONOCHROME
    val recolorFromHex: String = "",
    val pickX: Float? = null,
    val pickY: Float? = null,
    val selectMode: String = "",       // ALL|POINT|BY_COLOR|BY_BRUSH|BY_TEXT|BY_LABEL|BY_TRACKER_TAG|INVERT|CLEAR
    val lassoOp: String = "",          // REPLACE|ADD|SUBTRACT
    val scope: String = "",            // LAYER|ALL_LAYERS|PROJECT|SELECTION|FRAME
    val points: List<AiVectorPoint> = emptyList(),
    val transformOp: String = "",      // MOVE|SCALE|ROTATE|DELETE|LOCK|UNLOCK|GROUP|UNGROUP|RECOLOR
    val flipX: Boolean = false,
    val flipY: Boolean = false,
    val clipboardOp: String = "",      // COPY|CUT|PASTE|DUPLICATE
    val text: String = "",
    val textSize: Float? = null,
    val textFont: String = "",
    val textStyle: String = "",
    val textEffect: String = "",
    val textAnimation: String = "",
    val textLetterSpacing: Float = 0f,
    val playbackAction: String = "",   // PLAY|PAUSE|STOP|JUMP_FRAME|TOGGLE_LOOP|SET_FPS|TOGGLE_ONION|TOGGLE_CAMERA_PREVIEW
    val endFrame: Int = -1,            // 0-based inclusive end frame for TRANSFORM_LAYER_FRAMES
    val targetSurfaceY: Float? = null, // Normalized Y (0.1..0.96) to seat lowest frame contact point onto
    val alignLayerName: String = "",   // Optional existing layer to seat onto a newly placed PLACE_STUDIO_PROP surface
)

/**
 * Interactive clarifying question rendered inside chat with one-tap selectable options
 * (e.g., Anime vs Cartoon, mood, length, camera style).
 */
data class AiQuestionCardData(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Quick Question",
    val question: String,
    val options: List<String>,
    val allowCustom: Boolean = true,
    val selectedOption: String? = null,
    val isAnswered: Boolean = false,
)

data class AiAgentTurnResult(
    val reply: String,
    val toolCalls: List<AiToolCall>,
    val planCard: AiPlanCardData? = null,
    val questionCard: AiQuestionCardData? = null,
    val achievedSummary: List<String> = emptyList(),
    val nextStepsSummary: List<String> = emptyList(),
    val modelLabel: String = "",
    val thought: String = "",
    val intent: String = "ACT",
    val isDone: Boolean = true,
)

data class AiAnimaticSceneSpec(
    val name: String,
    val narration: String,
    val bgHex: String,
    val bgImagePrompt: String,
    val frameCount: Int,
    val fps: Int,
    val transitionOut: String,
    val keyframeCue: String,
)

data class AiAnimaticPlan(
    val title: String,
    val logline: String,
    val scenes: List<AiAnimaticSceneSpec>,
)

data class AiQuickToolPrompt(
    val id: String,
    val label: String,
    val prefillPrompt: String,
    val attachFrame: Boolean = false,
)

val AI_QUICK_TOOL_PROMPTS = listOf(
    AiQuickToolPrompt("clip", "AI Clip", "Generate a Studio Pro 6-frame anime cel-shaded sprite-sheet animation clip of a brave fox knight running with a glowing scarf, transparent background"),
    AiQuickToolPrompt("cutout", "Cutout Asset", "Generate a Studio Pro transparent cutout character asset of a cute cyberpunk cat drone in crisp anime cel style"),
    AiQuickToolPrompt("image", "Painted BG", "Generate a Studio Pro painted 2D animated film background of a glowing lantern-lit rooftop at sunset"),
    AiQuickToolPrompt("restyle", "Restyle", "Restyle my current frame into polished anime cel-shaded production art while preserving the exact pose", attachFrame = true),
    AiQuickToolPrompt("animatic", "Animatic", "Plan a 3-scene animated storyboard script about a tiny robot finding a glowing flower in a rainy alley, with transitions, backgrounds, and keyframes"),
    AiQuickToolPrompt("video", "Vector Scene", "Create a smooth 12-frame production animation of a rocket launching into a starry night sky with gradient flames, fire particles, camera shake, and scene markers"),
    AiQuickToolPrompt("draw", "Draw", "Draw a cute stylized character hero in the center using layered gradients, highlights, and soft shadows"),
    AiQuickToolPrompt("critique", "Critique", "Critique my current frame for silhouette clarity, contrast, staging, and next-frame motion tip", attachFrame = true),
    AiQuickToolPrompt("fx", "Add FX", "Add dynamic rain particles, moody film grain, and 2.35:1 cinema letterbox bars"),
    AiQuickToolPrompt("palette", "Palette", "Generate and apply a vibrant retro anime night palette"),
    AiQuickToolPrompt("export", "Export MP4", "Export my animation as an MP4 video"),
)
