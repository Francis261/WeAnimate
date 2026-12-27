package com.example.ai

import android.graphics.Bitmap
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.withTimeout

/**
 * Production quality tier for Firebase AI Logic image & animation clip generation.
 */
enum class AiImageQuality(
    val label: String,
    val subtitle: String,
    val modelName: String,
    val imageSize: ImageSize,
    val timeoutMs: Long,
) {
    FAST(
        label = "Fast",
        subtitle = "Nano Banana 2.1 · Balanced",
        modelName = "gemini-nano-banana-2.1",
        imageSize = ImageSize.SIZE_1K,
        timeoutMs = 60_000L,
    ),
    STUDIO_PRO(
        label = "Studio Pro",
        subtitle = "Nano Banana Pro · 2K Detail",
        modelName = "gemini-3-pro-image",
        imageSize = ImageSize.SIZE_2K,
        timeoutMs = 95_000L,
    ),
}

/**
 * Art direction presets tuned for clean 2D animation production.
 */
enum class AiArtStylePreset(
    val label: String,
    val promptDirective: String,
) {
    ANIME_CEL(
        label = "Anime Cel",
        promptDirective = "modern Japanese 2D anime cel-shaded production art, crisp clean ink linework, vibrant studio color grading, expressive silhouettes, layered shadows and rim highlights",
    ),
    CARTOON_2D(
        label = "Cartoon 2D",
        promptDirective = "high-budget 2D feature animation cartoon style, appealing squash-and-stretch proportions, bold clean shapes, soft cel shading, rich palette",
    ),
    WATERCOLOR(
        label = "Painted",
        promptDirective = "hand-painted gouache and watercolor 2D animated film art, lush atmospheric lighting, delicate brush texture, painterly depth",
    ),
    COMIC_INK(
        label = "Comic Ink",
        promptDirective = "bold graphic novel comic art, dynamic variable-weight black ink contours, stylized cel shadows, dramatic contrast",
    ),
    CHIBI(
        label = "Chibi",
        promptDirective = "adorable chibi 2D game mascot art, big expressive eyes, crisp thick outlines, clean bright colors, compact readable silhouette",
    ),
    PIXEL_SPRITE(
        label = "Pixel Art",
        promptDirective = "crisp high-craft 32-bit indie game pixel art, clean pixel clusters, limited harmonious palette, sharp readable silhouette, no blurry anti-aliasing",
    ),
    ISOMETRIC(
        label = "Isometric",
        promptDirective = "clean stylized isometric 2D game illustration, crisp vector-like edges, cohesive soft lighting, architectural precision",
    ),
}

/**
 * Motion choreography presets for sprite-sheet animation clip generation.
 */
enum class AiMotionPreset(
    val label: String,
    val promptAction: String,
) {
    WALK("Walk Cycle", "smooth side-view walk cycle loop showing clear contact, down, passing, and high poses"),
    RUN("Run Cycle", "energetic side-view run cycle loop with strong forward lean, pumping arms, and dynamic stride"),
    IDLE("Idle Breathe", "subtle looping idle breathing pose with gentle chest rise, soft blink, and slight hair/cloth sway"),
    JUMP("Jump Arc", "complete jump sequence: crouch anticipation, upward launch stretch, airborne apex tuck, and soft landing squash"),
    ATTACK("Action Swing", "dynamic action swing sequence: wind-up anticipation, fast smear strike, impact follow-through, and recovery"),
    CAST("Magic Cast", "expressive spell-casting loop with glowing energy gathering, release burst, and gentle settle"),
    FX_BURST("FX Burst", "animated VFX loop of glowing energy, embers, or burst expanding smoothly and dissipating cleanly"),
    CUSTOM("Custom", "smooth looping motion sequence matching the description"),
}

/**
 * Mode selector for `GENERATE_IMAGE_ASSET` tool calls and AI Studio UI.
 */
enum class AiMediaMode(val label: String) {
    BACKGROUND("Background"),
    CUTOUT_ASSET("Cutout Asset"),
    SPRITE_CLIP("Animated Clip"),
    RESTYLE_FRAME("Restyle Frame"),
}

/**
 * Grid specification for consistent single-shot sprite-sheet animation generation.
 */
data class SpriteGridSpec(
    val cols: Int,
    val rows: Int,
) {
    val frameCount: Int get() = cols * rows
    val label: String get() = "$frameCount Frames (${cols}x${rows})"

    companion object {
        val FRAMES_4 = SpriteGridSpec(cols = 2, rows = 2)
        val FRAMES_6 = SpriteGridSpec(cols = 3, rows = 2)
        val FRAMES_8 = SpriteGridSpec(cols = 4, rows = 2)

        fun forCount(count: Int): SpriteGridSpec = when {
            count >= 7 -> FRAMES_8
            count >= 5 -> FRAMES_6
            else -> FRAMES_4
        }
    }
}

/**
 * Production-grade image & animation clip studio powered by Firebase AI Logic (`Firebase.ai`).
 *
 * Uses `gemini-nano-banana-2.1` (Fast) and `gemini-3-pro-image` (Studio Pro) with explicit
 * `ImageConfig` aspect ratio / resolution controls, art-directed prompt builders, single-shot
 * sprite-sheet animation strips, and image-to-image frame restyling.
 *
 * Strict mock ban: never fabricates procedural fallback art on API failure — real exceptions
 * propagate cleanly to the UI.
 */
object AiImageStudioEngine {

    private val modelCache = mutableMapOf<String, GenerativeModel>()

    @Volatile
    var preferredModelOption: AiImageModelOption = AiImageModelOption.DEFAULT

    /**
     * Maps a project's numeric width/height aspect ratio onto the closest supported Gemini
     * `AspectRatio` enum value.
     */
    fun mapAspectRatio(projectAspectRatio: Float): AspectRatio {
        val r = projectAspectRatio.coerceIn(0.3f, 3.0f)
        return when {
            r >= 1.55f -> AspectRatio.LANDSCAPE_16x9
            r >= 1.18f -> AspectRatio.LANDSCAPE_4x3
            r <= 0.65f -> AspectRatio.PORTRAIT_9x16
            r <= 0.85f -> AspectRatio.PORTRAIT_3x4
            else -> AspectRatio.SQUARE_1x1
        }
    }

    /**
     * Best sheet aspect ratio for a sprite-sheet grid so cells stay close to square.
     */
    fun aspectRatioForGrid(grid: SpriteGridSpec): AspectRatio = when {
        grid.cols == 4 && grid.rows == 2 -> AspectRatio.LANDSCAPE_16x9
        grid.cols == 3 && grid.rows == 2 -> AspectRatio.LANDSCAPE_3x2
        else -> AspectRatio.SQUARE_1x1
    }

    private fun getModel(
        quality: AiImageQuality,
        aspectRatio: AspectRatio,
        overrideSize: ImageSize? = null,
        overrideModelId: String? = null,
    ): GenerativeModel {
        val chosenModelId = overrideModelId?.takeIf { it.isNotBlank() }
            ?: if (quality == AiImageQuality.STUDIO_PRO) AiImageModelOption.PRO_IMAGE_2K.modelId
            else preferredModelOption.modelId
        val size = overrideSize ?: if (chosenModelId == AiImageModelOption.PRO_IMAGE_2K.modelId) ImageSize.SIZE_2K else quality.imageSize
        val key = "$chosenModelId|$aspectRatio|$size"
        return synchronized(modelCache) {
            modelCache.getOrPut(key) {
                val imgCfg = ImageConfig.builder()
                    .setAspectRatio(aspectRatio)
                    .setImageSize(size)
                    .build()
                Firebase.ai.generativeModel(
                    modelName = chosenModelId,
                    generationConfig = generationConfig {
                        responseModalities = listOf(ResponseModality.IMAGE)
                        imageConfig = imgCfg
                    },
                )
            }
        }
    }

    fun buildCutoutAssetPrompt(
        userPrompt: String,
        style: AiArtStylePreset,
        categoryLabel: String,
        forCutoutBg: Boolean,
    ): String {
        val bgClause = if (forCutoutBg) {
            "Isolated single centered subject on a completely solid pure flat white #FFFFFF seamless background with NO ground shadow, NO cast shadows, NO scenery, NO frame border, NO text, generous clean margin around all edges for clean cutout extraction."
        } else {
            "Cleanly framed single subject with cohesive studio presentation and balanced negative space. No text, no watermark."
        }
        return "Create a studio-quality 2D animation $categoryLabel asset: ${userPrompt.trim()}. " +
            "Art direction: ${style.promptDirective}. $bgClause"
    }

    fun buildBackgroundPlatePrompt(
        userPrompt: String,
        style: AiArtStylePreset,
    ): String {
        return "Create a breathtaking production-grade 2D animated film background plate: ${userPrompt.trim()}. " +
            "Art direction: ${style.promptDirective}. Strong foreground/midground/background depth layers, " +
            "cinematic lighting, harmonious color script, leave clear breathing room in the center for animated characters. " +
            "No characters unless explicitly requested, no text, no UI, no watermarks, no black bars."
    }

    fun buildSpriteSheetPrompt(
        userPrompt: String,
        style: AiArtStylePreset,
        motion: AiMotionPreset,
        grid: SpriteGridSpec,
        removeBg: Boolean,
    ): String {
        val bgClause = if (removeBg) {
            "Use a completely uniform, flat, solid pure white #FFFFFF background across EVERY cell with NO gradients, NO shadows on the floor, NO ground lines, and NO grid borders or dividing lines between cells."
        } else {
            "Keep the exact same simple, uncluttered background across every cell with NO grid lines, NO borders, NO frame numbers, and NO text."
        }
        return "Create a professional 2D animation sprite sheet arranged in an EXACT invisible ${grid.cols} columns by ${grid.rows} rows grid (${grid.frameCount} total equal-sized cells, read left-to-right, top-to-bottom). " +
            "Subject: ${userPrompt.trim()}. " +
            "Animation sequence: ${motion.promptAction}. Progress smoothly and sequentially across all ${grid.frameCount} frames so playback loops fluidly. " +
            "CRITICAL CONSISTENCY: Keep the EXACT same character design, proportions, clothing, colors, line weight, and camera scale centered inside each of the ${grid.frameCount} equal cells with generous margin inside every cell so limbs never clip cell edges. " +
            "Art direction: ${style.promptDirective}. $bgClause " +
            "NO text, NO numbers, NO arrows, NO labels, NO border lines, NO watermarks."
    }

    fun buildRestyleOrNextPosePrompt(
        instruction: String,
        style: AiArtStylePreset,
        asNextPose: Boolean,
    ): String {
        return if (asNextPose) {
            "Given this 2D animation frame, draw the NEXT sequential animation key pose following this action: ${instruction.trim()}. " +
                "Preserve the exact same character identity, colors, costume, framing, camera angle, and background so it plays smoothly after the input frame. " +
                "Art direction: ${style.promptDirective}. No text, no watermark."
        } else {
            "Transform and elevate this rough 2D animation frame into polished production-grade artwork while faithfully preserving the exact pose, silhouette, composition, framing, and proportions. " +
                "Style notes: ${style.promptDirective}. Extra direction: ${instruction.trim().ifBlank { "Clean professional linework, cel shading, and harmonious lighting" }}. " +
                "No text, no watermark."
        }
    }

    private suspend fun extractSingleImage(
        model: GenerativeModel,
        timeoutMs: Long,
        promptText: String,
        referenceBitmap: Bitmap? = null,
    ): Bitmap {
        val bitmap = withTimeout(timeoutMs) {
            val response = if (referenceBitmap != null) {
                model.generateContent(
                    content {
                        image(referenceBitmap)
                        text(promptText)
                    }
                )
            } else {
                model.generateContent(promptText)
            }
            response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
                ?.image
        }
        return bitmap ?: throw IllegalStateException(
            "No image was returned by the AI model. Try rephrasing your prompt or switching quality."
        )
    }

    /**
     * Generates a single studio-grade cutout asset (ideal for transparent PNG extraction).
     */
    suspend fun generateCutoutAsset(
        userPrompt: String,
        style: AiArtStylePreset = AiArtStylePreset.ANIME_CEL,
        categoryLabel: String = "Object",
        quality: AiImageQuality = AiImageQuality.FAST,
        forCutoutBg: Boolean = true,
    ): Bitmap {
        val clean = userPrompt.trim()
        require(clean.isNotEmpty()) { "Describe the asset you want to generate." }
        val model = getModel(quality, AspectRatio.SQUARE_1x1, overrideSize = ImageSize.SIZE_1K)
        val prompt = buildCutoutAssetPrompt(clean, style, categoryLabel, forCutoutBg)
        return extractSingleImage(model, quality.timeoutMs, prompt)
    }

    /**
     * Generates a painted 2D animation background plate matching the project's aspect ratio.
     */
    suspend fun generateBackgroundPlate(
        userPrompt: String,
        projectAspectRatio: Float = 16f / 9f,
        style: AiArtStylePreset = AiArtStylePreset.ANIME_CEL,
        quality: AiImageQuality = AiImageQuality.FAST,
    ): Bitmap {
        val clean = userPrompt.trim()
        require(clean.isNotEmpty()) { "Describe the background scene you want to paint." }
        val aspect = mapAspectRatio(projectAspectRatio)
        val model = getModel(quality, aspect)
        val prompt = buildBackgroundPlatePrompt(clean, style)
        return extractSingleImage(model, quality.timeoutMs, prompt)
    }

    /**
     * Generates a consistent multi-frame sprite sheet in a single call for slicing into
     * an animated layer or animated reusable asset.
     */
    suspend fun generateSpriteSheetClip(
        userPrompt: String,
        style: AiArtStylePreset = AiArtStylePreset.ANIME_CEL,
        motion: AiMotionPreset = AiMotionPreset.WALK,
        grid: SpriteGridSpec = SpriteGridSpec.FRAMES_4,
        quality: AiImageQuality = AiImageQuality.STUDIO_PRO,
        removeBg: Boolean = true,
    ): Bitmap {
        val clean = userPrompt.trim()
        require(clean.isNotEmpty()) { "Describe the character or action to animate." }
        val aspect = aspectRatioForGrid(grid)
        // Always favor 2K on Pro sprite sheets so every sliced frame stays sharp.
        val size = if (quality == AiImageQuality.STUDIO_PRO) ImageSize.SIZE_2K else ImageSize.SIZE_1K
        val model = getModel(quality, aspect, overrideSize = size)
        val prompt = buildSpriteSheetPrompt(clean, style, motion, grid, removeBg)
        return extractSingleImage(model, quality.timeoutMs, prompt)
    }

    /**
     * Image-to-image transformation: either polishes/restyles the current frame OR draws the next
     * consistent key pose from the supplied canvas bitmap.
     */
    suspend fun restyleOrAdvanceFrame(
        referenceFrame: Bitmap,
        instruction: String,
        projectAspectRatio: Float = 16f / 9f,
        style: AiArtStylePreset = AiArtStylePreset.ANIME_CEL,
        quality: AiImageQuality = AiImageQuality.FAST,
        asNextPose: Boolean = false,
    ): Bitmap {
        val aspect = mapAspectRatio(projectAspectRatio)
        val model = getModel(quality, aspect)
        val prompt = buildRestyleOrNextPosePrompt(instruction, style, asNextPose)
        return extractSingleImage(model, quality.timeoutMs, prompt, referenceBitmap = referenceFrame)
    }
}
