package com.example.ai.artist

import android.graphics.Bitmap
import android.util.Log
import com.example.ai.AiArtStylePreset
import com.example.ai.AiImageQuality
import com.example.ai.AiImageStudioEngine
import com.example.ai.AiStudioModelOption
import com.example.ai.isMaxTokenStop
import com.example.data.model.BrushStyle
import com.example.data.model.DispersionStyle
import com.example.data.model.EnhancePreset
import com.example.data.model.GuideMode
import com.example.data.model.LayerBlendMode
import com.example.data.model.ModelSheetPreset
import com.example.data.model.ReflectionMode
import com.example.data.model.SymmetryMode
import com.example.data.model.TextAnimationKind
import com.example.data.model.TextEffectKind
import com.example.data.model.TextFontFamily
import com.example.data.model.TextStylePreset
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "AiArtistProviders"
private const val PRIMARY_ARTIST_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_ARTIST_MODEL = "gemini-3.5-flash-lite"
private const val PLAN_TIMEOUT_MS = 30_000L
private const val STEP_TIMEOUT_MS = 45_000L

/**
 * Firebase AI Logic implementation of the model-agnostic [AiArtistProvider].
 * Declares reasoning, vision, tool-calling, and optional direct image generation capabilities.
 */
class FirebaseAiArtistProvider(
    val selectedModelOption: AiStudioModelOption = AiStudioModelOption.DEFAULT,
    override val capabilities: AiModelCapabilities = AiModelCapabilities(
        providerName = "Firebase AI",
        modelLabel = selectedModelOption.modelId,
        supportsReasoning = true,
        supportsVision = selectedModelOption.supportsVision,
        supportsToolCalling = true,
        supportsDirectImageGen = true,
        contextWindowTokens = selectedModelOption.contextWindowTokens,
        maxOutputTokens = selectedModelOption.maxOutputTokens,
    ),
) : AiArtistProvider {

    private fun buildModel(option: AiStudioModelOption, sys: String): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = option.modelId,
            generationConfig = generationConfig {
                // Use pure JSON MIME mode without deeply branching responseSchema constraints,
                // which avoids Gemini's "constraint has too much branching for serving" error
                // across ~80 optional studio tool parameters and large enum lists.
                responseMimeType = "application/json"
                maxOutputTokens = option.maxOutputTokens
                thinkingConfig = thinkingConfig {
                    thinkingLevel = option.thinkingLevel
                }
            },
            systemInstruction = content { text(sys) },
        )

    private val fallbackOption: AiStudioModelOption
        get() = if (selectedModelOption == AiStudioModelOption.GEMINI_3_5_FLASH_LITE) {
            AiStudioModelOption.GEMINI_3_8_FLASH
        } else {
            AiStudioModelOption.GEMINI_3_5_FLASH_LITE
        }

    private val primaryPlanModel by lazy { buildModel(selectedModelOption, AiArtistSystemPrompts.PLAN_SYSTEM_PROMPT) }
    private val fallbackPlanModel by lazy { buildModel(fallbackOption, AiArtistSystemPrompts.PLAN_SYSTEM_PROMPT) }
    private val primaryStepModel by lazy { buildModel(selectedModelOption, AiArtistSystemPrompts.STEP_SYSTEM_PROMPT) }
    private val fallbackStepModel by lazy { buildModel(fallbackOption, AiArtistSystemPrompts.STEP_SYSTEM_PROMPT) }
    private val primaryAnimaticModel by lazy { buildModel(selectedModelOption, AiArtistSystemPrompts.ANIMATIC_SYSTEM_PROMPT) }
    private val fallbackAnimaticModel by lazy { buildModel(fallbackOption, AiArtistSystemPrompts.ANIMATIC_SYSTEM_PROMPT) }

    private fun isTransient(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val m = e.message.orEmpty().lowercase()
            if ("app check" in m || "400" in m || "401" in m || "403" in m) return false
            return true
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        timeoutMs: Long,
        block: suspend (GenerativeModel) -> T,
    ): Pair<T, String> {
        try {
            return withTimeout(timeoutMs) { block(primary) } to selectedModelOption.modelId
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary artist model timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransient(e)) throw e
            Log.w(TAG, "Primary artist model transient error; falling back", e)
        }
        return withTimeout(timeoutMs + 10_000L) { block(fallback) } to fallbackOption.modelId
    }

    override suspend fun planArtwork(
        userRequest: String,
        studioSnapshot: String,
        currentCanvasBitmap: Bitmap?,
    ): ArtistPlanResponse {
        fun buildPlanPrompt(compact: Boolean) = content("user") {
            if (currentCanvasBitmap != null && !compact) image(currentCanvasBitmap)
            text(
                buildString {
                    appendLine(studioSnapshot.take(if (compact) 1200 else 2800))
                    appendLine()
                    appendLine("USER_REQUEST: $userRequest")
                    appendLine("Check existing layers/assets first so you reuse completed work instead of duplicating it. Create a structured, production-quality multi-layer drawing plan.")
                    if (compact) {
                        appendLine("COMPACT_MODE: Keep summary concise and return 4 to 5 short stages.")
                    }
                }
            )
        }
        val (rawJson, _) = try {
            runWithFallback(primaryPlanModel, fallbackPlanModel, PLAN_TIMEOUT_MS) { model ->
                val buf = StringBuilder()
                model.generateContentStream(buildPlanPrompt(false)).collect { buf.append(it.text.orEmpty()) }
                buf.toString()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!e.isMaxTokenStop()) throw e
            Log.w(TAG, "Artist planner hit max tokens; retrying compactly", e)
            withTimeout(PLAN_TIMEOUT_MS + 10_000L) {
                val buf = StringBuilder()
                fallbackPlanModel.generateContentStream(buildPlanPrompt(true)).collect { buf.append(it.text.orEmpty()) }
                buf.toString() to fallbackOption.modelId
            }
        }
        return runCatching { parsePlanJson(rawJson, userRequest) }.getOrElse {
            val retryRaw = withTimeout(PLAN_TIMEOUT_MS + 10_000L) {
                val buf = StringBuilder()
                fallbackPlanModel.generateContentStream(buildPlanPrompt(true)).collect { buf.append(it.text.orEmpty()) }
                buf.toString()
            }
            parsePlanJson(retryRaw, userRequest)
        }
    }

    override suspend fun executeArtistStep(
        workingMemorySummary: String,
        studioSnapshot: String,
        canvasBitmap: Bitmap?,
        stageInstruction: String,
    ): ArtistStepResponse {
        // The prompt is budgeted against the provider's real context window instead of
        // being cut at a fixed character offset. A blind cut used to delete the user's
        // own ORIGINAL_REQUEST from long tasks.
        val budget = AiArtistContextManager.budgetFor(capabilities)
        val memoryCap = budget.softTargetChars
        val snapshotCap = (budget.softTargetChars / 4).coerceAtLeast(4_000)

        fun buildStepPrompt(compact: Boolean) = content("user") {
            if (canvasBitmap != null) image(canvasBitmap)
            text(
                buildString {
                    appendLine(
                        AiArtistContextManager.trimPreservingHead(
                            workingMemorySummary,
                            if (compact) (budget.softTargetChars / 8).coerceAtLeast(2_000) else memoryCap,
                        ),
                    )
                    appendLine()
                    appendLine(
                        AiArtistContextManager.trimPreservingHead(
                            studioSnapshot,
                            if (compact) (snapshotCap / 3).coerceAtLeast(1_200) else snapshotCap,
                        ),
                    )
                    appendLine()
                    appendLine("CURRENT_STEP_GOAL: $stageInstruction")
                    if (compact) {
                        appendLine("COMPACT_MODE: Previous response hit max tokens. Emit 1-2 concise tool calls, max 8 elements, max 6 points per path, brief observation/critique. The task, layer ids and active frame above are still authoritative - never restart the task.")
                    } else {
                        if (canvasBitmap != null) {
                            appendLine("VISION_RULER: Single-frame views show subtle 0.2/0.4/0.6/0.8 edge ticks, faint 0.1 hairlines, and numbered Spatial Grid cell IDs matching SPATIAL_GRID (adaptive COARSE 6x6 / MEDIUM 10x10 / FINE 20x20). Read both edge ticks and numbered cell IDs (regionCells) directly off the image for exact placement.")
                        }
                        appendLine("The attached image is the CURRENT rendered canvas state. Execute high-craft native drawing/refinement tools (max 14 elements this turn for crisp pacing). Only claim what you can actually see in the image.")
                    }
                }
            )
        }
        val (rawJson, usedModel) = try {
            runWithFallback(primaryStepModel, fallbackStepModel, STEP_TIMEOUT_MS) { model ->
                val buf = StringBuilder()
                model.generateContentStream(buildStepPrompt(false)).collect { buf.append(it.text.orEmpty()) }
                buf.toString()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // An actual context-window overflow is not a generic failure: report it so the
            // orchestrator can compact the working memory and retry immediately.
            if (AiArtistContextManager.isContextLimitError(e)) {
                Log.w(TAG, "Artist step exceeded the model context window", e)
                throw AiContextLimitException(e.message ?: "context limit exceeded", e)
            }
            if (!e.isMaxTokenStop()) throw e
            Log.w(TAG, "Artist step hit max tokens; retrying compactly", e)
            withTimeout(STEP_TIMEOUT_MS + 10_000L) {
                val buf = StringBuilder()
                fallbackStepModel.generateContentStream(buildStepPrompt(true)).collect { buf.append(it.text.orEmpty()) }
                buf.toString() to "${fallbackOption.modelId} (compact)"
            }
        }
        return runCatching { parseStepJson(rawJson, usedModel) }.getOrElse {
            Log.w(TAG, "Artist step JSON truncated; retrying compactly", it)
            val retryRaw = withTimeout(STEP_TIMEOUT_MS + 10_000L) {
                val buf = StringBuilder()
                fallbackStepModel.generateContentStream(buildStepPrompt(true)).collect { buf.append(it.text.orEmpty()) }
                buf.toString()
            }
            parseStepJson(retryRaw, "${fallbackOption.modelId} (compact)")
        }
    }

    override suspend fun planAnimatic(
        storyIdea: String,
        sceneCount: Int,
    ): com.example.ai.AiAnimaticPlan {
        val clampedCount = sceneCount.coerceIn(2, 6)
        val prompt = content("user") {
            text(
                "Plan a $clampedCount-scene animated storyboard / animatic for:\n$storyIdea\n" +
                    "Return JSON with title, logline, and scenes array (name, narration, bgHex, bgImagePrompt, frameCount, fps, transitionOut, keyframeCue)."
            )
        }
        val (rawJson, _) = runWithFallback(primaryAnimaticModel, fallbackAnimaticModel, PLAN_TIMEOUT_MS) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { buf.append(it.text.orEmpty()) }
            buf.toString()
        }
        return parseAnimaticPlanJson(rawJson, storyIdea, clampedCount)
    }

    override suspend fun reviewRenderedArtwork(
        objective: String,
        frameIndices: List<Int>,
        componentIds: List<String>,
        renderedBitmap: Bitmap,
        projectRevision: Long,
        geometrySummary: String,
    ): com.example.ai.artist.director.VisionInspectionRecord? {
        if (!capabilities.supportsVision || renderedBitmap.isRecycled) return null
        val prompt = content("user") {
            image(renderedBitmap)
            text(
                buildString {
                    appendLine("POST_DRAWING_VISUAL_INSPECTION (honest critique against the actual rendered post-drawing pixels):")
                    appendLine("OBJECTIVE: $objective")
                    appendLine("FRAMES_SHOWN: ${frameIndices.sorted().joinToString(",") { "F${it + 1}" }}")
                    appendLine("COMPONENTS: ${componentIds.joinToString(",")}")
                    if (frameIndices.size == 1) {
                        appendLine("NOTE: Subtle 0.2/0.4/0.6/0.8 edge ticks and 0.1 hairlines are an AI-only coordinate ruler; cite exact normalized [0..1] positions for suggested fixes.")
                    }
                    if (geometrySummary.isNotBlank()) appendLine("GEOMETRY_SUMMARY: $geometrySummary")
                    appendLine("Return ONLY raw JSON (no markdown fences):")
                    appendLine("""{"passed":true,"summary":"...","findings":[{"frameIndex":0,"componentId":"","severity":"BLOCKER|WARNING|INFO","message":"...","suggestedFix":"..."}]}""")
                }
            )
        }
        return runCatching {
            val (rawJson, _) = runWithFallback(primaryStepModel, fallbackStepModel, STEP_TIMEOUT_MS) { model ->
                val buf = StringBuilder()
                model.generateContentStream(prompt).collect { buf.append(it.text.orEmpty()) }
                buf.toString()
            }
            parseVisionReviewJson(
                rawJson = rawJson,
                projectRevision = projectRevision,
                frameIndices = frameIndices,
                componentIds = componentIds,
            )
        }.onFailure {
            if (it is CancellationException) throw it
            Log.w(TAG, "Post-drawing vision review failed; reporting non-vision fallback honestly", it)
        }.getOrNull()
    }

    override suspend fun tryDirectImageGen(
        userRequest: String,
        projectAspectRatio: Float,
    ): Result<Bitmap> = runCatching {
        AiImageStudioEngine.generateBackgroundPlate(
            userPrompt = userRequest,
            projectAspectRatio = projectAspectRatio,
            style = AiArtStylePreset.CARTOON_2D,
            quality = AiImageQuality.FAST,
        )
    }.onFailure { if (it is CancellationException) throw it }

    companion object {
        fun resolveToolKindAlias(raw: String): ArtistNativeToolKind? {
            val upper = raw.trim().uppercase().replace('-', '_').replace(' ', '_')
            if (upper.isEmpty()) return null
            runCatching { ArtistNativeToolKind.valueOf(upper) }.getOrNull()?.let { return it }
            return when (upper) {
                "DRAW_ARTWORK", "DRAW", "SKETCH", "PAINT" -> ArtistNativeToolKind.DRAW_ELEMENTS
                "SET_BG_COLOR", "BG_COLOR" -> ArtistNativeToolKind.SET_DIRECTOR_STYLE
                "ANIME_BACKDROP" -> ArtistNativeToolKind.PAINT_ANIME_BACKDROP
                "ADD_CAMERA", "ADD_CAMERA_KEYFRAME", "CAMERA_MOVE" -> ArtistNativeToolKind.SET_CAMERA_KEYFRAME
                "HOLD_FRAME", "COPY_FRAME_TO_ALL", "HOLD_FRAMES" -> ArtistNativeToolKind.COPY_FRAME_ELEMENTS
                "SET_LAYER", "SET_LAYER_PROPERTIES", "LAYER_STYLE" -> ArtistNativeToolKind.SET_LAYER_PROPS
                "REMOVE_LAYER" -> ArtistNativeToolKind.DELETE_LAYER
                "SET_LAYER_NAME" -> ArtistNativeToolKind.RENAME_LAYER
                "COPY_FRAME" -> ArtistNativeToolKind.DUPLICATE_FRAME
                "COLOR_GRADE", "APPLY_LAYER_EFFECT", "LAYER_FX" -> ArtistNativeToolKind.SET_LAYER_FX
                "SET_DURATION" -> ArtistNativeToolKind.RESIZE_TIMELINE
                "WATCH_VIDEO" -> ArtistNativeToolKind.REVIEW_VIDEO
                "ALIGN_LAYER" -> ArtistNativeToolKind.TRANSFORM_LAYER_FRAMES
                "ADD_TABLE", "ADD_PROP" -> ArtistNativeToolKind.PLACE_STUDIO_PROP
                "ADD_OBJECT", "BLUEPRINT", "PLACE_BLUEPRINT", "DRAW_BLUEPRINT", "ADD_CHARACTER", "PLACE_CHARACTER" -> ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT
                "ANIMATE_OBJECT", "ANIMATE_LAYER", "SMART_ANIMATE", "PART_MOTION" -> ArtistNativeToolKind.ANIMATE_PARTS
                "SCENE_LIGHTING", "SET_LIGHTING", "UNIFIED_LIGHT", "LIGHT_SCENE" -> ArtistNativeToolKind.SET_SCENE_LIGHTING
                "CREATE_SYMBOL_ASSET", "SAVE_ASSET" -> ArtistNativeToolKind.SAVE_TO_ASSET_LIBRARY
                "REUSE_ASSET", "PLACE_ASSET" -> ArtistNativeToolKind.PLACE_ASSET_SYMBOL
                "CLEANUP_LAYER", "CLEANUP" -> ArtistNativeToolKind.APPLY_CLEANUP
                "EXPORT_VIDEO", "EXPORT" -> ArtistNativeToolKind.EXPORT_PROJECT
                "CRITIQUE_FRAME", "INSPECT" -> ArtistNativeToolKind.INSPECT_CANVAS
                "GENERATE_IMAGE", "IMAGE_GEN" -> ArtistNativeToolKind.GENERATE_IMAGE_ASSET
                "TAG_TRACKER", "TRACKER_TAG", "TAG_PART" -> ArtistNativeToolKind.TAG_ELEMENTS_WITH_TRACKER
                "APPLY_TAG_FX", "TRACKER_FX", "APPLY_FX_RANGE" -> ArtistNativeToolKind.APPLY_TRACKER_FX_RANGE
                "SMEAR_FRAME", "ADD_SMEAR", "SPEED_LINES", "MOTION_SMEAR" -> ArtistNativeToolKind.CREATE_SMEAR_FRAME
                else -> null
            }
        }

        fun parseAnimaticPlanJson(
            rawJson: String,
            fallbackIdea: String,
            sceneCount: Int = 3,
        ): com.example.ai.AiAnimaticPlan {
            val o = JSONObject(com.example.ai.AiJsonRepair.extractAndRepairJsonObject(rawJson) ?: rawJson)
            val arr = o.optJSONArray("scenes") ?: JSONArray()
            val scenes = mutableListOf<com.example.ai.AiAnimaticSceneSpec>()
            for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                scenes.add(
                    com.example.ai.AiAnimaticSceneSpec(
                        name = s.optString("name", "Scene ${i + 1}").trim().take(28),
                        narration = s.optString("narration", "").trim(),
                        bgHex = s.optString("bgHex", "#1E293B").trim().ifBlank { "#1E293B" },
                        bgImagePrompt = s.optString("bgImagePrompt", s.optString("narration", fallbackIdea)).trim(),
                        frameCount = s.optInt("frameCount", 12).coerceIn(4, 30),
                        fps = s.optInt("fps", 12).coerceIn(6, 24),
                        transitionOut = s.optString("transitionOut", "CROSSFADE").trim().uppercase(),
                        keyframeCue = s.optString("keyframeCue", "Opening shot").trim(),
                    )
                )
            }
            if (scenes.isEmpty()) {
                val fallback = sceneCount.coerceIn(2, 6)
                for (i in 0 until fallback) {
                    scenes.add(
                        com.example.ai.AiAnimaticSceneSpec(
                            name = "Scene ${i + 1}",
                            narration = "Beat ${i + 1}: $fallbackIdea",
                            bgHex = "#1E293B",
                            bgImagePrompt = "$fallbackIdea, scene ${i + 1} anime painted background",
                            frameCount = 12,
                            fps = 12,
                            transitionOut = "CROSSFADE",
                            keyframeCue = if (i == 0) "Establishing shot" else "Action beat ${i + 1}",
                        )
                    )
                }
            }
            return com.example.ai.AiAnimaticPlan(
                title = o.optString("title", "Animatic Plan").trim().ifBlank { "Animatic Plan" },
                logline = o.optString("logline", fallbackIdea).trim(),
                scenes = scenes.take(8),
            )
        }

        fun parsePlanJson(rawJson: String, fallbackRequest: String): ArtistPlanResponse {
            val o = JSONObject(com.example.ai.AiJsonRepair.extractAndRepairJsonObject(rawJson) ?: rawJson)
            val obj = o.optString("mainObjective", fallbackRequest).trim().ifBlank { fallbackRequest }
            val style = o.optString("styleNotes", "Crisp cel-shaded 2D illustration").trim()
            val palette = parseStringList(o.optJSONArray("paletteHexes")).take(8)
            val criteria = parseStringList(o.optJSONArray("completionCriteria")).take(6)
            val summary = o.optString("summary", "Planning multi-layer artwork.").trim()
            val arr = o.optJSONArray("stages") ?: JSONArray()
            val stages = mutableListOf<ArtistStage>()
            for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                stages.add(
                    ArtistStage(
                        title = s.optString("title", "Stage ${i + 1}").trim().take(36),
                        layerRole = runCatching { ArtistLayerRole.valueOf(s.optString("layerRole").uppercase()) }
                            .getOrDefault(ArtistLayerRole.DETAILS),
                        targetLayerName = s.optString("targetLayerName", "AI Layer ${i + 1}").trim().take(28),
                        goal = s.optString("goal", "").trim(),
                    )
                )
            }
            if (stages.isEmpty()) {
                stages.addAll(
                    listOf(
                        ArtistStage(title = "Background & Lighting", layerRole = ArtistLayerRole.BACKGROUND, targetLayerName = "AI Background", goal = "Paint atmosphere and background depth"),
                        ArtistStage(title = "Base Forms & Colors", layerRole = ArtistLayerRole.BASE_COLOR, targetLayerName = "AI Base Colors", goal = "Draw full layered subject silhouette and base palette"),
                        ArtistStage(title = "Line Art & Contours", layerRole = ArtistLayerRole.LINE_ART, targetLayerName = "AI Line Art", goal = "Add crisp tapered ink contours and expression"),
                        ArtistStage(title = "Shading & Highlights", layerRole = ArtistLayerRole.SHADING, targetLayerName = "AI Shading", goal = "Add shadows, rim light, and specular details"),
                        ArtistStage(title = "Final Inspection & FX", layerRole = ArtistLayerRole.POLISH, targetLayerName = "AI Polish", goal = "Verify proportions, contrast, and final atmosphere"),
                    )
                )
            }
            return ArtistPlanResponse(
                mainObjective = obj,
                styleNotes = style,
                paletteHexes = palette,
                completionCriteria = criteria,
                stages = stages.take(8),
                summary = summary,
            )
        }

        fun parseStepJson(rawJson: String, modelLabel: String): ArtistStepResponse {
            val repaired = com.example.ai.AiJsonRepair.extractAndRepairJsonObject(rawJson)
                ?: throw IllegalStateException("Model returned malformed JSON response.")
            if (hasInvalidBareJsonToken(repaired)) {
                throw IllegalStateException("Model returned malformed JSON response.")
            }
            val o = try {
                JSONObject(repaired)
            } catch (e: Exception) {
                throw IllegalStateException("Model returned malformed JSON response: ${e.message}", e)
            }
            val toolsArr = o.optJSONArray("tools") ?: JSONArray()
            val calls = mutableListOf<ArtistNativeToolCall>()
            var inspectReq: ArtistInspectionRequest? = null

            for (i in 0 until toolsArr.length()) {
                val t = toolsArr.optJSONObject(i) ?: continue
                val kind = resolveToolKindAlias(t.optString("tool")) ?: continue
                val frameIdxVal = when {
                    t.has("frameIndex") -> t.optInt("frameIndex", -1)
                    t.has("startFrame") -> t.optInt("startFrame", -1)
                    else -> -1
                }
                val endFrameVal = when {
                    t.has("endFrameIndex") -> t.optInt("endFrameIndex", -1)
                    t.has("endFrame") -> t.optInt("endFrame", -1)
                    else -> -1
                }
                val cxVal = when {
                    t.has("cameraCenterX") -> t.optDouble("cameraCenterX", 0.5)
                    t.has("centerX") -> t.optDouble("centerX", 0.5)
                    else -> 0.5
                }.toFloat().coerceIn(0.05f, 0.95f)
                val cyVal = when {
                    t.has("cameraCenterY") -> t.optDouble("cameraCenterY", 0.5)
                    t.has("centerY") -> t.optDouble("centerY", 0.5)
                    else -> 0.5
                }.toFloat().coerceIn(0.05f, 0.95f)
                val rawMediaMode = t.optString("mediaMode", "").trim().uppercase()
                val rawPreset = t.optString("preset", "").trim().uppercase()
                val call = ArtistNativeToolCall(
                    tool = kind,
                    layerId = t.optString("layerId", "").trim(),
                    layerName = t.optString("layerName", "").trim().take(28),
                    targetLayerName = t.optString("targetLayerName", "").trim().take(28),
                    layerRole = t.optString("layerRole", "").trim().uppercase(),
                    layerPurpose = t.optString("layerPurpose", "").trim().uppercase(),
                    taskId = t.optString("taskId", "").trim(),
                    layerIndex = when {
                        t.has("layerIndex") -> t.optInt("layerIndex", -1)
                        t.optString("zOrder").equals("BOTTOM", ignoreCase = true) -> 0
                        else -> -1
                    },
                    opacity = if (t.has("opacity")) t.optDouble("opacity", -1.0).toFloat() else -1f,
                    blendMode = t.optString("blendMode", "").trim().uppercase(),
                    visible = if (t.has("visible")) t.optBoolean("visible", true) else null,
                    locked = if (t.has("locked")) t.optBoolean("locked", false) else null,
                    alphaLock = if (t.has("alphaLock")) t.optBoolean("alphaLock", false) else null,
                    clipToBelow = if (t.has("clipToBelow")) t.optBoolean("clipToBelow", false) else null,
                    parallaxDepth = if (t.has("parallaxDepth")) t.optDouble("parallaxDepth", -1.0).toFloat() else -1f,
                    trimStartFrame = if (t.has("trimStartFrame")) t.optInt("trimStartFrame", -1) else -1,
                    trimEndFrame = if (t.has("trimEndFrame")) t.optInt("trimEndFrame", -1) else -1,
                    colorHex = t.optString("colorHex", "").trim(),
                    secondaryHex = t.optString("secondaryHex", "").trim(),
                    gradientBottomHex = t.optString("gradientBottomHex", t.optString("bgHex", "")).trim(),
                    hexColors = parseStringList(t.optJSONArray("hexColors")),
                    elements = parseElements(t.optJSONArray("elements")),
                    targetLabel = t.optString("targetLabel", "").trim(),
                    groupTag = t.optString("groupTag", "").trim(),
                    trackerTagName = t.optString("trackerTagName", "").trim(),
                    regionLeft = t.optDouble("regionLeft", 0.0).toFloat().coerceIn(0f, 1f),
                    regionTop = t.optDouble("regionTop", 0.0).toFloat().coerceIn(0f, 1f),
                    regionRight = t.optDouble("regionRight", 1.0).toFloat().coerceIn(0f, 1f),
                    regionBottom = t.optDouble("regionBottom", 1.0).toFloat().coerceIn(0f, 1f),
                    offsetX = t.optDouble("offsetX", 0.0).toFloat().coerceIn(-0.8f, 0.8f),
                    offsetY = t.optDouble("offsetY", 0.0).toFloat().coerceIn(-0.8f, 0.8f),
                    scaleX = t.optDouble("scaleX", 1.0).toFloat().coerceIn(0.2f, 3.0f),
                    scaleY = t.optDouble("scaleY", 1.0).toFloat().coerceIn(0.2f, 3.0f),
                    rotationDeg = t.optDouble("rotationDeg", 0.0).toFloat().coerceIn(-180f, 180f),
                    flipX = t.optBoolean("flipX", false),
                    flipY = t.optBoolean("flipY", false),
                    hueShiftDeg = t.optDouble("hueShiftDeg", 0.0).toFloat().coerceIn(-180f, 180f),
                    saturationMult = t.optDouble("saturationMult", 1.0).toFloat().coerceIn(0f, 2.5f),
                    brightnessDelta = t.optDouble("brightnessDelta", 0.0).toFloat().coerceIn(-1f, 1f),
                    fx = parseFxSpec(t.optJSONObject("fx")) ?: run {
                        val hasFlatFx = kind == ArtistNativeToolKind.SET_LAYER_FX &&
                            listOf(
                                "brightness", "contrast", "clarity", "saturation", "shadows", "highlights",
                                "temperature", "glowRadius", "dispersionAmount", "reflectionMode",
                                "vignette", "chromaticShift", "pixelate", "enhancePreset", "preset",
                            ).any { t.has(it) }
                        if (hasFlatFx) {
                            parseFxSpec(t)?.let { base ->
                                val ep = base.enhancePreset.ifBlank { rawPreset }
                                base.copy(
                                    enhancePreset = ep,
                                    enhanceStrength = if (t.has("enhanceStrength")) base.enhanceStrength else t.optDouble("intensity", 1.0).toFloat(),
                                    glowColorHex = base.glowColorHex.ifBlank { t.optString("colorHex", "").trim() },
                                )
                            }
                        } else null
                    },
                    preset = rawPreset,
                    intensity = t.optDouble("intensity", 0.6).toFloat().coerceIn(0.1f, 1f),
                    overlayMode = t.optString("overlayMode", "").trim().uppercase(),
                    letterbox = t.optString("letterbox", "").trim().uppercase(),
                    safeZone = t.optString("safeZone", "").trim().uppercase(),
                    frameIndex = frameIdxVal,
                    endFrameIndex = endFrameVal,
                    frameCount = if (t.has("frameCount")) t.optInt("frameCount", -1) else -1,
                    fps = if (t.has("fps")) t.optInt("fps", -1) else -1,
                    holdCount = if (t.has("holdCount")) t.optInt("holdCount", -1) else -1,
                    frameTag = t.optString("frameTag", "").trim().uppercase(),
                    frameLabel = t.optString("frameLabel", "").trim(),
                    loopInFrame = if (t.has("loopInFrame")) t.optInt("loopInFrame", -1) else -1,
                    loopOutFrame = if (t.has("loopOutFrame")) t.optInt("loopOutFrame", -1) else -1,
                    easing = t.optString("easing", "").trim().uppercase(),
                    transition = t.optString("transition", "").trim().uppercase(),
                    sceneIndex = if (t.has("sceneIndex")) t.optInt("sceneIndex", -1) else -1,
                    sceneName = t.optString("sceneName", "").trim(),
                    copyBg = t.optBoolean("copyBg", true),
                    cameraCenterX = cxVal,
                    cameraCenterY = cyVal,
                    cameraZoom = t.optDouble("cameraZoom", t.optDouble("zoom", 1.0)).toFloat().coerceIn(1f, 3f),
                    rigPivotX = t.optDouble("rigPivotX", 0.5).toFloat().coerceIn(0.05f, 0.95f),
                    rigPivotY = t.optDouble("rigPivotY", 0.65).toFloat().coerceIn(0.05f, 0.95f),
                    rigJointX = t.optDouble("rigJointX", 0.5).toFloat().coerceIn(0.05f, 0.95f),
                    rigJointY = t.optDouble("rigJointY", 0.35).toFloat().coerceIn(0.05f, 0.95f),
                    rigSwingStartDeg = t.optDouble("rigSwingStartDeg", -22.0).toFloat().coerceIn(-120f, 120f),
                    rigSwingEndDeg = t.optDouble("rigSwingEndDeg", 22.0).toFloat().coerceIn(-120f, 120f),
                    bakeRigSwing = t.optBoolean("bakeRigSwing", false),
                    guideMode = t.optString("guideMode", "").trim().uppercase(),
                    modelSheetPreset = t.optString("modelSheetPreset", "").trim().uppercase(),
                    symmetryMode = t.optString("symmetryMode", "").trim().uppercase(),
                    onionSkinEnabled = if (t.has("onionSkinEnabled")) t.optBoolean("onionSkinEnabled", true) else null,
                    markerLabels = parseStringList(t.optJSONArray("markerLabels")),
                    markerFrames = parseIntList(t.optJSONArray("markerFrames")),
                    assetName = t.optString("assetName", t.optString("name", "")).trim(),
                    assetFolder = t.optString("assetFolder", "").trim(),
                    assetTags = t.optString("assetTags", "").trim(),
                    stageStatus = t.optString("stageStatus", "").trim().uppercase(),
                    stageNotes = t.optString("stageNotes", "").trim(),
                    inspectionMode = t.optString("inspectionMode", "FULL_CANVAS").trim().uppercase(),
                    reason = t.optString("reason", "").trim(),
                    confirmed = t.optBoolean("confirmed", false),
                    operationId = t.optString("operationId", "").trim(),
                    pathEditMode = t.optString("pathEditMode", "").trim().uppercase(),
                    pointIndex = if (t.has("pointIndex")) t.optInt("pointIndex", -1) else -1,
                    endPointIndex = if (t.has("endPointIndex")) t.optInt("endPointIndex", -1) else -1,
                    targetX = t.optDouble("targetX", 0.5).toFloat().coerceIn(0f, 1f),
                    targetY = t.optDouble("targetY", 0.5).toFloat().coerceIn(0f, 1f),
                    tolerance = t.optDouble("tolerance", 0.004).toFloat().coerceIn(0.0005f, 0.08f),
                    annotationText = t.optString("annotationText", "").trim(),
                    annotationId = t.optString("annotationId", "").trim(),
                    skeletonName = t.optString("skeletonName", "").trim(),
                    ikTargetName = t.optString("ikTargetName", "").trim(),
                    clipName = t.optString("clipName", "").trim(),
                    clipActionType = t.optString("clipActionType", "WALK").trim().uppercase(),
                    // Migrated fields
                    applyToAllFrames = t.optBoolean("applyToAllFrames", false),
                    insertAtBottom = t.optBoolean("insertAtBottom", false),
                    durationFrames = t.optInt("durationFrames", 0),
                    prompt = t.optString("prompt", "").trim(),
                    scope = t.optString("scope", "").trim().uppercase(),
                    mediaMode = rawMediaMode.ifBlank { if (kind == ArtistNativeToolKind.GENERATE_IMAGE_ASSET && rawPreset in setOf("BACKGROUND", "CUTOUT_ASSET", "SPRITE_CLIP", "RESTYLE_FRAME")) rawPreset else "" },
                    quality = t.optString("quality", "").trim().uppercase(),
                    artStyle = t.optString("artStyle", "").trim().uppercase(),
                    motion = t.optString("motion", "").trim().uppercase(),
                    spriteFrames = t.optInt("spriteFrames", 4),
                    removeBg = t.optBoolean("removeBg", true),
                    targetSurfaceY = if (t.has("targetSurfaceY") && !t.isNull("targetSurfaceY")) t.optDouble("targetSurfaceY").toFloat().takeIf { it.isFinite() } else null,
                    alignLayerName = t.optString("alignLayerName", "").trim(),
                    frames = parseFrames(t.optJSONArray("frames")),
                    points = parsePoints(t.optJSONArray("points")),
                    activeTool = t.optString("activeTool", "").trim().uppercase(),
                    brushStyle = t.optString("brushStyle", "").trim().uppercase(),
                    strokeWidth = if (t.has("strokeWidth") && !t.isNull("strokeWidth")) t.optDouble("strokeWidth").toFloat().takeIf { it.isFinite() } else null,
                    brushStabilizer = if (t.has("brushStabilizer") && !t.isNull("brushStabilizer")) t.optDouble("brushStabilizer").toFloat().takeIf { it.isFinite() } else null,
                    fillMode = t.optString("fillMode", "").trim().uppercase(),
                    brushSpacing = if (t.has("brushSpacing") && !t.isNull("brushSpacing")) t.optDouble("brushSpacing").toFloat().takeIf { it.isFinite() } else null,
                    brushJitter = if (t.has("brushJitter") && !t.isNull("brushJitter")) t.optDouble("brushJitter").toFloat().takeIf { it.isFinite() } else null,
                    brushTaper = if (t.has("brushTaper") && !t.isNull("brushTaper")) t.optDouble("brushTaper").toFloat().takeIf { it.isFinite() } else null,
                    pressureResponse = if (t.has("pressureResponse") && !t.isNull("pressureResponse")) t.optDouble("pressureResponse").toFloat().takeIf { it.isFinite() } else null,
                    regionCells = parseIntList(t.optJSONArray("regionCells") ?: t.optJSONArray("region_cells")),
                    gridResolution = t.optString("gridResolution", t.optString("grid_resolution", "")).trim().uppercase(),
                    centerX = parseSpatialCenterCoord(t, isX = true),
                    centerY = parseSpatialCenterCoord(t, isX = false),
                    radius = if (t.has("radius") && !t.isNull("radius")) t.optDouble("radius").toFloat().takeIf { it.isFinite() } else null,
                    brushFlow = if (t.has("brushFlow") && !t.isNull("brushFlow")) t.optDouble("brushFlow").toFloat().takeIf { it.isFinite() } else null,
                    gradientStyle = t.optString("gradientStyle", "").trim().uppercase(),
                    harmonyMode = t.optString("harmonyMode", "").trim().uppercase(),
                    recolorFromHex = t.optString("recolorFromHex", "").trim(),
                    pickX = if (t.has("pickX") && !t.isNull("pickX")) t.optDouble("pickX").toFloat().takeIf { it.isFinite() } else null,
                    pickY = if (t.has("pickY") && !t.isNull("pickY")) t.optDouble("pickY").toFloat().takeIf { it.isFinite() } else null,
                    selectMode = t.optString("selectMode", "").trim().uppercase(),
                    lassoOp = t.optString("lassoOp", "").trim().uppercase(),
                    transformOp = t.optString("transformOp", "").trim().uppercase(),
                    clipboardOp = t.optString("clipboardOp", "").trim().uppercase(),
                    text = t.optString("text", "").trim(),
                    textSize = if (t.has("textSize") && !t.isNull("textSize")) t.optDouble("textSize").toFloat().takeIf { it.isFinite() } else null,
                    textFont = t.optString("textFont", "").trim().uppercase(),
                    textStyle = t.optString("textStyle", "").trim().uppercase(),
                    textEffect = t.optString("textEffect", "").trim().uppercase(),
                    textAnimation = t.optString("textAnimation", "").trim().uppercase(),
                    textLetterSpacing = t.optDouble("textLetterSpacing", 0.0).toFloat(),
                    playbackAction = t.optString("playbackAction", "").trim().uppercase(),
                    characterId = t.optString("characterId", "").trim(),
                    characterName = t.optString("characterName", t.optString("name", "")).trim(),
                    characterDescription = t.optString("characterDescription", t.optString("description", "")).trim(),
                    headToBodyRatio = t.optDouble("headToBodyRatio", 7.2).toFloat().coerceIn(2.0f, 9.0f),
                    skinHex = t.optString("skinHex", "").trim(),
                    hairHex = t.optString("hairHex", "").trim(),
                    eyeHex = t.optString("eyeHex", "").trim(),
                    outfitHex = t.optString("outfitHex", "").trim(),
                    eyeShape = t.optString("eyeShape", "").trim(),
                    hairstyle = t.optString("hairstyle", "").trim(),
                    clothingDescription = t.optString("clothingDescription", "").trim(),
                    features = parseStringList(t.optJSONArray("features")),
                    accessories = parseStringList(t.optJSONArray("accessories")),
                    attachTo = t.optString("attachTo", t.optString("attach_to", "")).trim(),
                    anchor = t.optString("anchor", "").trim().uppercase(),
                    mirrorX = t.optBoolean("mirrorX", t.optBoolean("mirror_x", false)),
                    snapToSurface = t.optBoolean("snapToSurface", t.optBoolean("snap_to_surface", false)),
                    placeRelation = t.optString("placeRelation", t.optString("place_relation", t.optString("relation", ""))).trim().uppercase(),
                    relativeTo = t.optString("relativeTo", t.optString("relative_to", "")).trim(),
                    depthPlane = t.optString("depthPlane", t.optString("depth_plane", t.optString("depth", ""))).trim().uppercase(),
                    spacing = t.optDouble("spacing", 0.035).toFloat().takeIf { it.isFinite() && it >= 0f }?.coerceIn(0f, 0.25f) ?: 0.035f,
                    avoidOverlap = t.optBoolean("avoidOverlap", t.optBoolean("avoid_overlap", true)),
                    allowOverlap = t.optBoolean("allowOverlap", t.optBoolean("allow_overlap", false)),
                    motionCycles = t.optDouble("motionCycles", t.optDouble("cycles", 1.0)).toFloat().takeIf { it.isFinite() }?.coerceIn(0.5f, 6f) ?: 1.0f,
                    motionTravelX = t.optDouble("motionTravelX", t.optDouble("travelX", t.optDouble("travel_x", 0.0))).toFloat().takeIf { it.isFinite() }?.coerceIn(-0.9f, 0.9f) ?: 0f,
                    lightAngleDeg = if (t.has("lightAngleDeg") || t.has("angleDeg")) t.optDouble("lightAngleDeg", t.optDouble("angleDeg", 0.0)).toFloat().takeIf { it.isFinite() } else null,
                )
                if (kind == ArtistNativeToolKind.INSPECT_CANVAS) {
                    val mode = runCatching { ArtistViewportMode.valueOf(call.inspectionMode) }.getOrDefault(ArtistViewportMode.FULL_CANVAS)
                    inspectReq = ArtistInspectionRequest(mode, call.regionLeft, call.regionTop, call.regionRight, call.regionBottom, call.layerName, call.reason)
                }
                calls.add(call)
            }

            val qObj = o.optJSONObject("question") ?: o.optJSONObject("questionCard") ?: o.optJSONObject("askUser")
            val qCard = qObj?.let { q ->
                val qText = q.optString("question", "").trim()
                val qOpts = parseStringList(q.optJSONArray("options")).take(6)
                if (qText.isNotEmpty() && qOpts.isNotEmpty()) {
                    com.example.ai.AiQuestionCardData(
                        title = q.optString("title", "Quick Question").trim().ifBlank { "Quick Question" },
                        question = qText,
                        options = qOpts,
                        allowCustom = q.optBoolean("allowCustom", true),
                    )
                } else null
            }

            val doneFlag = o.optBoolean("taskFinished", o.optBoolean("done", false)) || qCard != null
            val intentVal = if (qCard != null) "CHAT" else o.optString("intent", "ACT").trim().uppercase()
            val replyText = o.optString("reply", "").trim()
            val obsText = o.optString("observation", o.optString("thought", "")).trim()
            val completedFramesList = parseIntList(
                o.optJSONArray("completedFrames") ?: o.optJSONArray("completedFrameIndices")
            ).filter { it >= 0 }.distinct()
            return ArtistStepResponse(
                observation = obsText,
                critique = o.optString("critique", "").trim(),
                detectedIssues = parseStringList(o.optJSONArray("detectedIssues")),
                correctionsNote = o.optString("correctionsNote", "").trim(),
                decisionNote = o.optString("decisionNote", "").trim(),
                toolCalls = calls,
                nextInspection = inspectReq,
                stageComplete = o.optBoolean("stageComplete", false),
                taskFinished = doneFlag,
                modelLabel = modelLabel,
                reply = replyText,
                intent = intentVal,
                questionCard = qCard,
                completedFrames = completedFramesList,
                frameComplete = o.optBoolean("frameComplete", false),
            )
        }

        fun parseVisionReviewJson(
            rawJson: String,
            projectRevision: Long,
            frameIndices: List<Int>,
            componentIds: List<String>,
        ): com.example.ai.artist.director.VisionInspectionRecord {
            val repaired = com.example.ai.AiJsonRepair.extractAndRepairJsonObject(rawJson) ?: rawJson
            val o = JSONObject(repaired)
            val findingsArr = o.optJSONArray("findings") ?: JSONArray()
            val findings = mutableListOf<com.example.ai.artist.director.VisionInspectionFinding>()
            for (i in 0 until findingsArr.length()) {
                val f = findingsArr.optJSONObject(i) ?: continue
                val msg = f.optString("message", "").trim()
                if (msg.isEmpty()) continue
                findings.add(
                    com.example.ai.artist.director.VisionInspectionFinding(
                        frameIndex = f.optInt("frameIndex", -1),
                        componentId = f.optString("componentId", "").trim(),
                        severity = f.optString("severity", "WARNING").trim().uppercase()
                            .let { if (it in setOf("BLOCKER", "WARNING", "INFO")) it else "WARNING" },
                        message = msg,
                        suggestedFix = f.optString("suggestedFix", "").trim(),
                    )
                )
            }
            val hasBlocker = findings.any { it.severity == "BLOCKER" }
            val passed = o.optBoolean("passed", !hasBlocker) && !hasBlocker
            return com.example.ai.artist.director.VisionInspectionRecord(
                visualCapabilitySupported = true,
                imageDelivered = true,
                actualInspectionPerformed = true,
                source = "VISION_MODEL",
                projectRevision = projectRevision,
                frameIndices = frameIndices,
                affectedComponentIds = componentIds,
                passed = passed,
                summary = o.optString("summary", if (passed) "Visual inspection passed." else "Visual inspection found defects.").trim(),
                findings = findings,
            )
        }

        private fun parsePoints(arr: JSONArray?): List<ArtistPoint> {
            if (arr == null) return emptyList()
            val out = mutableListOf<ArtistPoint>()
            for (j in 0 until arr.length()) {
                val p = arr.optJSONObject(j) ?: continue
                val rawX = p.optDouble("x", Double.NaN).toFloat()
                val rawY = p.optDouble("y", Double.NaN).toFloat()
                if (!rawX.isFinite() || !rawY.isFinite()) continue
                out.add(
                    ArtistPoint(
                        // NOT clamped to [0..1] here. Clamping at parse time silently turned a
                        // pixel-space or percentage-space answer into a dot in the bottom-right
                        // corner and made the out-of-bounds validator warning unreachable.
                        // The executor normalizes the coordinate space using project context.
                        x = rawX.coerceIn(-4096f, 4096f),
                        y = rawY.coerceIn(-4096f, 4096f),
                        pressure = p.optDouble("pressure", 1.0).toFloat().coerceIn(0.05f, 1.5f),
                        inHandleX = if (p.has("inHandleX") && !p.isNull("inHandleX")) p.optDouble("inHandleX").toFloat().takeIf { it.isFinite() } else null,
                        inHandleY = if (p.has("inHandleY") && !p.isNull("inHandleY")) p.optDouble("inHandleY").toFloat().takeIf { it.isFinite() } else null,
                        outHandleX = if (p.has("outHandleX") && !p.isNull("outHandleX")) p.optDouble("outHandleX").toFloat().takeIf { it.isFinite() } else null,
                        outHandleY = if (p.has("outHandleY") && !p.isNull("outHandleY")) p.optDouble("outHandleY").toFloat().takeIf { it.isFinite() } else null,
                    )
                )
            }
            return out
        }

        private fun parseFrames(arr: JSONArray?): List<ArtistFrameSpec> {
            if (arr == null) return emptyList()
            val out = mutableListOf<ArtistFrameSpec>()
            for (i in 0 until arr.length()) {
                val f = arr.optJSONObject(i) ?: continue
                out.add(
                    ArtistFrameSpec(
                        frameIndex = f.optInt("frameIndex", i).coerceAtLeast(0),
                        elements = parseElements(f.optJSONArray("elements")),
                        offsetX = f.optDouble("offsetX", 0.0).toFloat().coerceIn(-0.8f, 0.8f),
                        offsetY = f.optDouble("offsetY", 0.0).toFloat().coerceIn(-0.8f, 0.8f),
                        scaleX = f.optDouble("scaleX", 1.0).toFloat().coerceIn(0.25f, 3.0f),
                        scaleY = f.optDouble("scaleY", 1.0).toFloat().coerceIn(0.25f, 3.0f),
                        rotationDeg = f.optDouble("rotationDeg", 0.0).toFloat().coerceIn(-180f, 180f),
                    )
                )
            }
            return out
        }

        private fun parseStringList(arr: JSONArray?): List<String> {
            if (arr == null) return emptyList()
            return List(arr.length()) { arr.optString(it, "").trim() }.filter { it.isNotEmpty() }
        }

        private fun parseIntList(arr: JSONArray?): List<Int> {
            if (arr == null) return emptyList()
            return List(arr.length()) { arr.optInt(it, 0) }
        }

        private fun parseSpatialCenterCoord(obj: JSONObject, isX: Boolean): Float? {
            val directKey = if (isX) "centerX" else "centerY"
            val snakeKey = if (isX) "center_x" else "center_y"
            if (obj.has(directKey) && !obj.isNull(directKey)) {
                return obj.optDouble(directKey).toFloat().takeIf { it.isFinite() }
            }
            if (obj.has(snakeKey) && !obj.isNull(snakeKey)) {
                return obj.optDouble(snakeKey).toFloat().takeIf { it.isFinite() }
            }
            val centerArr = obj.optJSONArray("center")
            if (centerArr != null && centerArr.length() >= 2) {
                val idx = if (isX) 0 else 1
                return centerArr.optDouble(idx).toFloat().takeIf { it.isFinite() }
            }
            val centerObj = obj.optJSONObject("center")
            if (centerObj != null) {
                val k = if (isX) "x" else "y"
                if (centerObj.has(k) && !centerObj.isNull(k)) {
                    return centerObj.optDouble(k).toFloat().takeIf { it.isFinite() }
                }
            }
            return null
        }

        private fun parseFxSpec(o: JSONObject?): ArtistFxSpec? {
            if (o == null) return null
            return ArtistFxSpec(
                brightness = o.optDouble("brightness", 0.0).toFloat(),
                contrast = o.optDouble("contrast", 1.0).toFloat(),
                clarity = o.optDouble("clarity", 0.0).toFloat(),
                saturation = o.optDouble("saturation", 1.0).toFloat(),
                shadows = o.optDouble("shadows", 0.0).toFloat(),
                highlights = o.optDouble("highlights", 0.0).toFloat(),
                temperature = o.optDouble("temperature", 0.0).toFloat(),
                hueShiftDeg = o.optDouble("hueShiftDeg", 0.0).toFloat(),
                enhancePreset = o.optString("enhancePreset", "").trim().uppercase(),
                enhanceStrength = o.optDouble("enhanceStrength", 1.0).toFloat(),
                glowRadius = o.optDouble("glowRadius", 0.0).toFloat(),
                glowColorHex = o.optString("glowColorHex", "").trim(),
                shadowOffsetX = o.optDouble("shadowOffsetX", 0.0).toFloat(),
                shadowOffsetY = o.optDouble("shadowOffsetY", 0.0).toFloat(),
                shadowBlur = o.optDouble("shadowBlur", 0.0).toFloat(),
                shadowColorHex = o.optString("shadowColorHex", "").trim(),
                perspectiveTiltX = o.optDouble("perspectiveTiltX", 0.0).toFloat(),
                perspectiveTiltY = o.optDouble("perspectiveTiltY", 0.0).toFloat(),
                skewXDeg = o.optDouble("skewXDeg", 0.0).toFloat(),
                skewYDeg = o.optDouble("skewYDeg", 0.0).toFloat(),
                dispersionAmount = o.optDouble("dispersionAmount", 0.0).toFloat(),
                dispersionSpread = o.optDouble("dispersionSpread", 0.55).toFloat(),
                dispersionAngleDeg = o.optDouble("dispersionAngleDeg", 0.0).toFloat(),
                dispersionSize = o.optDouble("dispersionSize", 1.0).toFloat(),
                dispersionStyle = o.optString("dispersionStyle", "").trim().uppercase(),
                reflectionMode = o.optString("reflectionMode", "").trim().uppercase(),
                reflectionOpacity = o.optDouble("reflectionOpacity", 0.45).toFloat(),
                reflectionFade = o.optDouble("reflectionFade", 0.72).toFloat(),
                reflectionGap = o.optDouble("reflectionGap", 0.02).toFloat(),
                reflectionBlur = o.optDouble("reflectionBlur", 3.0).toFloat(),
                reflectionRipple = o.optDouble("reflectionRipple", 0.0).toFloat(),
                vignette = o.optDouble("vignette", 0.0).toFloat(),
                chromaticShift = o.optDouble("chromaticShift", 0.0).toFloat(),
                pixelate = o.optDouble("pixelate", 0.0).toFloat(),
                asKeyframe = o.optBoolean("asKeyframe", false),
            )
        }

        private fun parseElements(arr: JSONArray?): List<ArtistElementSpec> {
            if (arr == null) return emptyList()
            val out = mutableListOf<ArtistElementSpec>()
            for (i in 0 until arr.length()) {
                val e = arr.optJSONObject(i) ?: continue
                val ptsArr = e.optJSONArray("points")
                val pts = mutableListOf<ArtistPoint>()
                if (ptsArr != null) {
                    for (j in 0 until ptsArr.length()) {
                        val pObj = ptsArr.optJSONObject(j)
                        val pArr = if (pObj == null) ptsArr.optJSONArray(j) else null
                        if (pObj != null) {
                            val rawX = pObj.optDouble("x", Double.NaN).toFloat()
                            val rawY = pObj.optDouble("y", Double.NaN).toFloat()
                            if (!rawX.isFinite() || !rawY.isFinite()) continue
                            pts.add(
                                ArtistPoint(
                                    // NOT clamped to [0..1] here. Clamping at parse time silently turned a
                                    // pixel-space or percentage-space answer into a dot in the bottom-right
                                    // corner and made the out-of-bounds validator warning unreachable.
                                    // The executor normalizes the coordinate space using project context.
                                    x = rawX.coerceIn(-4096f, 4096f),
                                    y = rawY.coerceIn(-4096f, 4096f),
                                    pressure = pObj.optDouble("pressure", 1.0).toFloat().coerceIn(0.05f, 1.5f),
                                    inHandleX = if (pObj.has("inHandleX") && !pObj.isNull("inHandleX")) pObj.optDouble("inHandleX").toFloat().takeIf { it.isFinite() } else null,
                                    inHandleY = if (pObj.has("inHandleY") && !pObj.isNull("inHandleY")) pObj.optDouble("inHandleY").toFloat().takeIf { it.isFinite() } else null,
                                    outHandleX = if (pObj.has("outHandleX") && !pObj.isNull("outHandleX")) pObj.optDouble("outHandleX").toFloat().takeIf { it.isFinite() } else null,
                                    outHandleY = if (pObj.has("outHandleY") && !pObj.isNull("outHandleY")) pObj.optDouble("outHandleY").toFloat().takeIf { it.isFinite() } else null,
                                )
                            )
                        } else if (pArr != null && pArr.length() >= 2) {
                            val rawX = pArr.optDouble(0, Double.NaN).toFloat()
                            val rawY = pArr.optDouble(1, Double.NaN).toFloat()
                            if (!rawX.isFinite() || !rawY.isFinite()) continue
                            val rawPressure = if (pArr.length() >= 3) pArr.optDouble(2, 1.0).toFloat() else 1f
                            pts.add(
                                ArtistPoint(
                                    x = rawX.coerceIn(-4096f, 4096f),
                                    y = rawY.coerceIn(-4096f, 4096f),
                                    pressure = rawPressure.takeIf { it.isFinite() }?.coerceIn(0.05f, 1.5f) ?: 1f,
                                )
                            )
                        }
                    }
                }
                val elRegionCells = parseIntList(e.optJSONArray("regionCells") ?: e.optJSONArray("region_cells"))
                val elCenterX = parseSpatialCenterCoord(e, isX = true)
                val elCenterY = parseSpatialCenterCoord(e, isX = false)
                val elRadius = if (e.has("radius") && !e.isNull("radius")) e.optDouble("radius").toFloat().takeIf { it.isFinite() } else null
                val elAttachTo = e.optString("attachTo", e.optString("attach_to", "")).trim()
                val elAnchor = e.optString("anchor", "").trim().uppercase()
                val elAnchorOffsetX = e.optDouble("anchorOffsetX", 0.0).toFloat().takeIf { it.isFinite() } ?: 0f
                val elAnchorOffsetY = e.optDouble("anchorOffsetY", 0.0).toFloat().takeIf { it.isFinite() } ?: 0f
                val elMirrorX = e.optBoolean("mirrorX", e.optBoolean("mirror_x", false))
                val elSnapToSurface = e.optBoolean("snapToSurface", e.optBoolean("snap_to_surface", false))
                if (pts.isEmpty() && elRegionCells.isEmpty() && (elCenterX == null || elCenterY == null) && elAttachTo.isBlank()) continue
                val shapeVal = e.optString("shape", "").ifBlank { e.optString("type", "PATH") }.trim().uppercase()
                val colorVal = e.optString("colorHex", "").ifBlank {
                    e.optString("strokeColor", "").ifBlank { e.optString("color", "#16161D") }
                }.trim()
                val closedVal = e.optBoolean("isClosedPath", e.optBoolean("closedPath", e.optBoolean("closed", false)))
                val labelVal = e.optString("label", "").ifBlank {
                    e.optString("id", "").ifBlank { e.optString("name", "") }
                }.trim()
                val fillHexVal = (if (e.isNull("fillHex")) "" else e.optString("fillHex", "").trim())
                    .ifBlank { if (e.isNull("fillColor")) "" else e.optString("fillColor", "").trim() }
                    .ifBlank {
                        val rawFill = e.opt("fill")
                        if (rawFill is String) rawFill.trim() else ""
                    }
                val filledVal = e.optBoolean("filled", false) || (e.opt("fill") is Boolean && e.optBoolean("fill", false))
                out.add(
                    ArtistElementSpec(
                        shape = shapeVal,
                        colorHex = colorVal,
                        fillHex = fillHexVal,
                        gradientEndHex = if (e.isNull("gradientEndHex")) "" else e.optString("gradientEndHex", "").trim(),
                        gradientStyle = e.optString("gradientStyle", "NONE").trim().uppercase(),
                        brushStyle = e.optString("brushStyle", "PEN").trim().uppercase(),
                        filled = filledVal,
                        smoothCurve = e.optBoolean("smoothCurve", true),
                        isClosedPath = closedVal,
                        tapered = e.optBoolean("tapered", false),
                        alphaClipped = e.optBoolean("alphaClipped", false),
                        blurStrength = e.optDouble("blurStrength", 0.0).toFloat().coerceIn(0f, 1f),
                        strokeWidth = e.optDouble("strokeWidth", 0.005).toFloat().coerceIn(0.0012f, 0.09f),
                        opacity = e.optDouble("opacity", 1.0).toFloat().coerceIn(0.05f, 1f),
                        brushSpacing = if (e.has("brushSpacing") && !e.isNull("brushSpacing")) e.optDouble("brushSpacing").toFloat().takeIf { it.isFinite() } else null,
                        brushJitter = if (e.has("brushJitter") && !e.isNull("brushJitter")) e.optDouble("brushJitter").toFloat().takeIf { it.isFinite() } else null,
                        brushTaper = if (e.has("brushTaper") && !e.isNull("brushTaper")) e.optDouble("brushTaper").toFloat().takeIf { it.isFinite() } else null,
                        pressureResponse = if (e.has("pressureResponse") && !e.isNull("pressureResponse")) e.optDouble("pressureResponse").toFloat().takeIf { it.isFinite() } else null,
                        brushFlow = if (e.has("brushFlow") && !e.isNull("brushFlow")) e.optDouble("brushFlow").toFloat().takeIf { it.isFinite() } else null,
                        points = pts,
                        text = e.optString("text", "").trim(),
                        textSize = e.optDouble("textSize", 0.08).toFloat().coerceIn(0.03f, 0.28f),
                        textFont = e.optString("textFont", "SANS").trim().uppercase(),
                        textStyle = e.optString("textStyle", "BOLD").trim().uppercase(),
                        textEffect = e.optString("textEffect", "NONE").trim().uppercase(),
                        textEffectColorHex = if (e.isNull("textEffectColorHex")) "" else e.optString("textEffectColorHex", "").trim(),
                        textAnimation = e.optString("textAnimation", "NONE").trim().uppercase(),
                        textLetterSpacing = e.optDouble("textLetterSpacing", 0.0).toFloat().coerceIn(-0.05f, 0.3f),
                        textRotationDeg = e.optDouble("textRotationDeg", 0.0).toFloat().coerceIn(-180f, 180f),
                        label = labelVal,
                        groupTag = e.optString("groupTag", "").trim(),
                        trackerTagName = if (e.isNull("trackerTagName")) "" else e.optString("trackerTagName", "").trim(),
                        characterId = if (e.isNull("characterId")) "" else e.optString("characterId", "").trim(),
                        partId = if (e.isNull("partId")) "" else e.optString("partId", "").trim(),
                        correspondenceGroupId = if (e.isNull("correspondenceGroupId")) "" else e.optString("correspondenceGroupId", "").trim(),
                        poseRole = if (e.isNull("poseRole")) "" else e.optString("poseRole", "").trim(),
                        regionCells = elRegionCells,
                        gridResolution = e.optString("gridResolution", e.optString("grid_resolution", "")).trim().uppercase(),
                        centerX = elCenterX,
                        centerY = elCenterY,
                        radius = elRadius,
                        attachTo = elAttachTo,
                        anchor = elAnchor,
                        anchorOffsetX = elAnchorOffsetX,
                        anchorOffsetY = elAnchorOffsetY,
                        mirrorX = elMirrorX,
                        snapToSurface = elSnapToSurface,
                    )
                )
            }
            return out
        }

        private val JSON_NUMBER_REGEX = Regex("^-?(?:0|[1-9]\\d*)(?:\\.\\d+)?(?:[eE][+-]?\\d+)?$")

        private fun hasInvalidBareJsonToken(json: String): Boolean {
            var inString = false
            var escaped = false
            var i = 0
            val n = json.length
            while (i < n) {
                val ch = json[i]
                if (inString) {
                    if (escaped) {
                        escaped = false
                    } else if (ch == '\\') {
                        escaped = true
                    } else if (ch == '"') {
                        inString = false
                    }
                    i++
                    continue
                }
                when {
                    ch == '"' -> {
                        inString = true
                        i++
                    }
                    ch.isWhitespace() || ch == '{' || ch == '}' || ch == '[' || ch == ']' || ch == ',' || ch == ':' -> {
                        i++
                    }
                    else -> {
                        val start = i
                        while (i < n && !json[i].isWhitespace() && json[i] !in "{}[],:\"") {
                            i++
                        }
                        val token = json.substring(start, i)
                        val validLiteral = token == "true" || token == "false" || token == "null" || JSON_NUMBER_REGEX.matches(token)
                        if (!validLiteral) return true
                    }
                }
            }
            return inString
        }
    }
}

sealed interface ArtistRoutingDecision {
    data class UseDirectImage(val bitmap: Bitmap) : ArtistRoutingDecision
    data class UseNativeArtist(val fallbackNotice: String?) : ArtistRoutingDecision
}

/**
 * Capability-aware intelligent router: when direct image generation is unavailable,
 * disabled, or returns a quota/capability error on a vision-capable model, it NEVER dead-ends —
 * it automatically activates the Native Studio Drawing Engine.
 */
object CapabilityAwareArtistRouter {

    suspend fun resolveExecutionPath(
        provider: AiArtistProvider,
        runMode: AiArtistRunMode,
        userRequest: String,
        projectAspectRatio: Float,
    ): ArtistRoutingDecision {
        if (runMode == AiArtistRunMode.NATIVE_STUDIO) {
            return ArtistRoutingDecision.UseNativeArtist(fallbackNotice = null)
        }
        if (!provider.capabilities.supportsDirectImageGen) {
            return ArtistRoutingDecision.UseNativeArtist(
                fallbackNotice = "${provider.capabilities.modelLabel} lacks direct image generation — activated Native Studio Artist.",
            )
        }
        if (runMode == AiArtistRunMode.DIRECT_IMAGE) {
            val res = provider.tryDirectImageGen(userRequest, projectAspectRatio)
            return res.fold(
                onSuccess = { ArtistRoutingDecision.UseDirectImage(it) },
                onFailure = { err ->
                    val shortReason = err.localizedMessage?.take(72)?.ifBlank { "unavailable" } ?: "unavailable"
                    ArtistRoutingDecision.UseNativeArtist(
                        fallbackNotice = "Direct image gen ($shortReason) — transparently switched to Native Studio Artist.",
                    )
                },
            )
        }
        // In AUTO mode, use Native Studio Artist for multi-layer editable drawing requests,
        // otherwise try direct image gen with seamless Native fallback.
        val lower = userRequest.lowercase()
        val wantsNativeEditable = listOf(
            "layer", "editable", "draw ", "sketch", "character", "superhero",
            "knight", "sword", "portrait", "cartoon", "anime", "line art", "paint ",
        ).any { it in lower }
        if (wantsNativeEditable) {
            return ArtistRoutingDecision.UseNativeArtist(fallbackNotice = null)
        }
        val res = provider.tryDirectImageGen(userRequest, projectAspectRatio)
        return res.fold(
            onSuccess = { ArtistRoutingDecision.UseDirectImage(it) },
            onFailure = { err ->
                val shortReason = err.localizedMessage?.take(72)?.ifBlank { "unavailable" } ?: "unavailable"
                ArtistRoutingDecision.UseNativeArtist(
                    fallbackNotice = "Direct image gen ($shortReason) — transparently switched to Native Studio Artist.",
                )
            },
        )
    }
}
