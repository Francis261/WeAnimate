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
    CRITIQUE_FRAME("Frame Critique"),
    ADD_SCENE("Add Scene"),
    SWITCH_SCENE("Switch Scene"),
    ADD_KEYFRAME("Add Keyframe"),
}

data class AiToolExecutionBadge(
    val id: String = UUID.randomUUID().toString(),
    val kind: AiToolKind,
    val title: String,
    val detail: String,
    val succeeded: Boolean = true,
)

data class AiChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: AiChatRole,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val toolBadges: List<AiToolExecutionBadge> = emptyList(),
    val attachedFrameLabel: String? = null,
    val generatedImagePath: String? = null,
    val hasExportAction: Boolean = false,
    val isError: Boolean = false,
)

data class AiVectorPoint(
    val x: Float,
    val y: Float,
)

data class AiVectorElementSpec(
    val shape: String, // "LINE", "OVAL", "RECT", "TRIANGLE", "STAR", "ARROW", "PATH", "TEXT"
    val colorHex: String,
    val filled: Boolean = false,
    val strokeWidth: Float = 0.014f,
    val opacity: Float = 1f,
    val points: List<AiVectorPoint> = emptyList(),
    val text: String = "",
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
)

data class AiAgentTurnResult(
    val reply: String,
    val toolCalls: List<AiToolCall>,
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
    AiQuickToolPrompt("draw", "Draw", "Draw a cute stylized character hero in the center on a new layer"),
    AiQuickToolPrompt("animatic", "Animatic", "Plan a 3-scene animated storyboard script about a tiny robot finding a glowing flower in a rainy alley, with transitions, backgrounds, and keyframes"),
    AiQuickToolPrompt("multiscene", "Multi-Scene", "Create a 2-scene animated story: Scene 1 outside under a warm sky with a crossfade transition into Scene 2 inside a cozy glowing room with keyframes"),
    AiQuickToolPrompt("video", "Full Video", "Create a full 12-frame production animation of a rocket launching into a starry night sky with fire particles, camera shake, and scene markers"),
    AiQuickToolPrompt("asset", "Save Asset", "Create a reusable vector asset of a glowing magic potion bottle and save it to my symbol library"),
    AiQuickToolPrompt("image", "AI Image", "Generate an AI background image of a cozy lantern-lit rooftop at sunset"),
    AiQuickToolPrompt("critique", "Critique", "Critique my current frame for silhouette clarity, contrast, staging, and next-frame motion tip", attachFrame = true),
    AiQuickToolPrompt("fx", "Add FX", "Add dynamic rain particles, moody film grain, and 2.35:1 cinema letterbox bars"),
    AiQuickToolPrompt("walk", "Walk Cycle", "Add a walk cycle mannequin guide layer with smooth anticipation and bounce"),
    AiQuickToolPrompt("palette", "Palette", "Generate and apply a vibrant retro anime night palette"),
    AiQuickToolPrompt("export", "Export MP4", "Export my animation as an MP4 video"),
)
