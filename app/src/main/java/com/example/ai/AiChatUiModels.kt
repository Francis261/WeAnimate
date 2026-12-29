package com.example.ai

import java.util.UUID

enum class AiChatRole {
    USER,
    ASSISTANT,
}

data class AiChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: AiChatRole,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val mode: AiChatMode = AiChatMode.DRAW,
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
    val retryPrompt: String? = null,
    val retryAttachFrame: Boolean = false,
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
