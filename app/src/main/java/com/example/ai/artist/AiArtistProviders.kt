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
import com.google.firebase.ai.type.Schema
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
    ),
) : AiArtistProvider {

    private val pointSchema = Schema.obj(
        properties = mapOf(
            "x" to Schema.double(description = "Normalized X 0.0..1.0"),
            "y" to Schema.double(description = "Normalized Y 0.0..1.0"),
        ),
    )

    private val fxSchema = Schema.obj(
        properties = mapOf(
            "brightness" to Schema.double(description = "-100..100"),
            "contrast" to Schema.double(description = "0.2..2.2"),
            "clarity" to Schema.double(description = "-100..100"),
            "saturation" to Schema.double(description = "0.0..2.2"),
            "shadows" to Schema.double(description = "-100..100"),
            "highlights" to Schema.double(description = "-100..100"),
            "temperature" to Schema.double(description = "-100..100"),
            "hueShiftDeg" to Schema.double(description = "-180..180"),
            "enhancePreset" to Schema.enumeration(values = EnhancePreset.entries.map { it.name }),
            "enhanceStrength" to Schema.double(description = "0..1"),
            "glowRadius" to Schema.double(description = "0..24"),
            "glowColorHex" to Schema.string(),
            "shadowOffsetX" to Schema.double(description = "-0.08..0.08"),
            "shadowOffsetY" to Schema.double(description = "-0.08..0.08"),
            "shadowBlur" to Schema.double(description = "0..24"),
            "shadowColorHex" to Schema.string(),
            "perspectiveTiltX" to Schema.double(description = "-1..1"),
            "perspectiveTiltY" to Schema.double(description = "-1..1"),
            "skewXDeg" to Schema.double(description = "-45..45"),
            "skewYDeg" to Schema.double(description = "-45..45"),
            "dispersionAmount" to Schema.double(description = "0..1"),
            "dispersionSpread" to Schema.double(description = "0..1"),
            "dispersionAngleDeg" to Schema.double(description = "0..360"),
            "dispersionSize" to Schema.double(description = "0.4..2.2"),
            "dispersionStyle" to Schema.enumeration(values = DispersionStyle.entries.map { it.name }),
            "reflectionMode" to Schema.enumeration(values = ReflectionMode.entries.map { it.name }),
            "reflectionOpacity" to Schema.double(description = "0..1"),
            "reflectionFade" to Schema.double(description = "0.2..1"),
            "reflectionGap" to Schema.double(description = "-0.2..0.2"),
            "reflectionBlur" to Schema.double(description = "0..18"),
            "reflectionRipple" to Schema.double(description = "0..1"),
            "vignette" to Schema.double(description = "0..1"),
            "chromaticShift" to Schema.double(description = "0..1"),
            "pixelate" to Schema.double(description = "0..1"),
            "asKeyframe" to Schema.boolean(description = "True to record as animated FX keyframe at frameIndex"),
        ),
        optionalProperties = listOf(
            "brightness", "contrast", "clarity", "saturation", "shadows", "highlights", "temperature", "hueShiftDeg",
            "enhancePreset", "enhanceStrength", "glowRadius", "glowColorHex",
            "shadowOffsetX", "shadowOffsetY", "shadowBlur", "shadowColorHex",
            "perspectiveTiltX", "perspectiveTiltY", "skewXDeg", "skewYDeg",
            "dispersionAmount", "dispersionSpread", "dispersionAngleDeg", "dispersionSize", "dispersionStyle",
            "reflectionMode", "reflectionOpacity", "reflectionFade", "reflectionGap", "reflectionBlur", "reflectionRipple",
            "vignette", "chromaticShift", "pixelate", "asKeyframe",
        ),
    )

    private val elementSchema = Schema.obj(
        properties = mapOf(
            "shape" to Schema.enumeration(
                values = listOf("PATH", "OVAL", "RECT", "TRIANGLE", "STAR", "ARROW", "LINE", "TEXT", "ERASER_PATH"),
                description = "PATH for organic curves (hands, hair, armor, capes, expressions, city skylines), OVAL/RECT/TRIANGLE/STAR/ARROW/LINE for geometric forms, TEXT for styled typography",
            ),
            "colorHex" to Schema.string(description = "#RRGGBB stroke or primary color"),
            "fillHex" to Schema.string(description = "Optional #RRGGBB solid fill color for closed PATHs"),
            "gradientEndHex" to Schema.string(description = "Optional #RRGGBB gradient end color for depth & lighting"),
            "gradientStyle" to Schema.enumeration(values = listOf("NONE", "LINEAR", "RADIAL")),
            "brushStyle" to Schema.enumeration(values = BrushStyle.entries.map { it.name }),
            "filled" to Schema.boolean(),
            "smoothCurve" to Schema.boolean(description = "True to apply smooth Catmull-Rom curve interpolation"),
            "tapered" to Schema.boolean(description = "True for dynamic thick-to-thin ink line weight"),
            "alphaClipped" to Schema.boolean(description = "True when painting shading clipped over the base below"),
            "blurStrength" to Schema.double(description = "0.0..1.0 soft blur for glow/atmospheric depth"),
            "strokeWidth" to Schema.double(description = "Normalized width 0.002..0.09"),
            "opacity" to Schema.double(description = "0.05..1.0"),
            "points" to Schema.array(items = pointSchema, description = "1 point for TEXT, 2 points for shapes, 3..14 control points for organic PATH"),
            "text" to Schema.string(),
            "textSize" to Schema.double(description = "0.03..0.28 normalized text height"),
            "textFont" to Schema.enumeration(values = TextFontFamily.entries.map { it.name }),
            "textStyle" to Schema.enumeration(values = TextStylePreset.entries.map { it.name }),
            "textEffect" to Schema.enumeration(values = TextEffectKind.entries.map { it.name }),
            "textEffectColorHex" to Schema.string(),
            "textAnimation" to Schema.enumeration(values = TextAnimationKind.entries.map { it.name }),
            "textLetterSpacing" to Schema.double(description = "-0.05..0.3"),
            "textRotationDeg" to Schema.double(description = "-180..180"),
            "label" to Schema.string(description = "Short semantic label e.g. head, cape, sword_blade, left_eye for later refinement"),
            "groupTag" to Schema.string(description = "Optional group tag e.g. hero, sword, background_tower"),
            "trackerTagName" to Schema.string(description = "Optional FX tracker tag name stamped onto these elements"),
        ),
        optionalProperties = listOf(
            "fillHex", "gradientEndHex", "gradientStyle", "brushStyle", "filled",
            "smoothCurve", "tapered", "alphaClipped", "blurStrength", "strokeWidth",
            "opacity", "text", "textSize", "textFont", "textStyle", "textEffect",
            "textEffectColorHex", "textAnimation", "textLetterSpacing", "textRotationDeg",
            "label", "groupTag", "trackerTagName",
        ),
    )

    private val toolCallSchema = Schema.obj(
        properties = mapOf(
            "tool" to Schema.enumeration(values = ArtistNativeToolKind.entries.map { it.name }),
            "layerName" to Schema.string(),
            "targetLayerName" to Schema.string(description = "Destination layer for MOVE/DUPLICATE elements or parent layer name for CREATE/SET_LAYER_PROPS"),
            "layerRole" to Schema.enumeration(values = ArtistLayerRole.entries.map { it.name }),
            "layerIndex" to Schema.integer(description = "Target stack index for REORDER_LAYER (0=bottom)"),
            "opacity" to Schema.double(description = "0.05..1.0"),
            "blendMode" to Schema.enumeration(values = LayerBlendMode.entries.map { it.name }),
            "visible" to Schema.boolean(),
            "locked" to Schema.boolean(),
            "alphaLock" to Schema.boolean(),
            "clipToBelow" to Schema.boolean(),
            "parallaxDepth" to Schema.double(description = "0.0..3.0 camera parallax multiplier"),
            "trimStartFrame" to Schema.integer(),
            "trimEndFrame" to Schema.integer(),
            "colorHex" to Schema.string(),
            "secondaryHex" to Schema.string(),
            "gradientBottomHex" to Schema.string(),
            "hexColors" to Schema.array(items = Schema.string()),
            "elements" to Schema.array(items = elementSchema),
            "targetLabel" to Schema.string(),
            "groupTag" to Schema.string(),
            "trackerTagName" to Schema.string(),
            "regionLeft" to Schema.double(),
            "regionTop" to Schema.double(),
            "regionRight" to Schema.double(),
            "regionBottom" to Schema.double(),
            "offsetX" to Schema.double(),
            "offsetY" to Schema.double(),
            "scaleX" to Schema.double(),
            "scaleY" to Schema.double(),
            "rotationDeg" to Schema.double(),
            "flipX" to Schema.boolean(),
            "flipY" to Schema.boolean(),
            "hueShiftDeg" to Schema.double(),
            "saturationMult" to Schema.double(),
            "brightnessDelta" to Schema.double(),
            "fx" to fxSchema,
            "preset" to Schema.string(),
            "intensity" to Schema.double(),
            "overlayMode" to Schema.string(),
            "letterbox" to Schema.string(),
            "safeZone" to Schema.string(),
            "frameIndex" to Schema.integer(description = "0-based target frame index"),
            "endFrameIndex" to Schema.integer(description = "0-based end frame index for ranges/tweening/copy"),
            "frameCount" to Schema.integer(),
            "fps" to Schema.integer(),
            "holdCount" to Schema.integer(),
            "frameTag" to Schema.string(),
            "frameLabel" to Schema.string(),
            "loopInFrame" to Schema.integer(),
            "loopOutFrame" to Schema.integer(),
            "easing" to Schema.string(),
            "transition" to Schema.string(),
            "sceneIndex" to Schema.integer(),
            "sceneName" to Schema.string(),
            "copyBg" to Schema.boolean(),
            "cameraCenterX" to Schema.double(),
            "cameraCenterY" to Schema.double(),
            "cameraZoom" to Schema.double(),
            "rigPivotX" to Schema.double(),
            "rigPivotY" to Schema.double(),
            "rigJointX" to Schema.double(),
            "rigJointY" to Schema.double(),
            "rigSwingStartDeg" to Schema.double(),
            "rigSwingEndDeg" to Schema.double(),
            "bakeRigSwing" to Schema.boolean(),
            "guideMode" to Schema.enumeration(values = GuideMode.entries.map { it.name }),
            "modelSheetPreset" to Schema.enumeration(values = ModelSheetPreset.entries.map { it.name }),
            "symmetryMode" to Schema.enumeration(values = SymmetryMode.entries.map { it.name }),
            "onionSkinEnabled" to Schema.boolean(),
            "markerLabels" to Schema.array(items = Schema.string()),
            "markerFrames" to Schema.array(items = Schema.integer()),
            "assetName" to Schema.string(),
            "assetFolder" to Schema.string(),
            "assetTags" to Schema.string(),
            "stageStatus" to Schema.enumeration(values = listOf("IN_PROGRESS", "NEEDS_REVISION", "COMPLETED", "SKIPPED")),
            "stageNotes" to Schema.string(),
            "inspectionMode" to Schema.enumeration(values = listOf("FULL_CANVAS", "ZOOM_REGION", "SINGLE_LAYER")),
            "reason" to Schema.string(),
        ),
        optionalProperties = listOf(
            "layerName", "targetLayerName", "layerRole", "layerIndex", "opacity", "blendMode",
            "visible", "locked", "alphaLock", "clipToBelow", "parallaxDepth", "trimStartFrame", "trimEndFrame",
            "colorHex", "secondaryHex", "gradientBottomHex", "hexColors", "elements",
            "targetLabel", "groupTag", "trackerTagName", "regionLeft", "regionTop", "regionRight", "regionBottom",
            "offsetX", "offsetY", "scaleX", "scaleY", "rotationDeg", "flipX", "flipY",
            "hueShiftDeg", "saturationMult", "brightnessDelta", "fx",
            "preset", "intensity", "overlayMode", "letterbox", "safeZone",
            "frameIndex", "endFrameIndex", "frameCount", "fps", "holdCount", "frameTag", "frameLabel",
            "loopInFrame", "loopOutFrame", "easing", "transition", "sceneIndex", "sceneName", "copyBg",
            "cameraCenterX", "cameraCenterY", "cameraZoom",
            "rigPivotX", "rigPivotY", "rigJointX", "rigJointY", "rigSwingStartDeg", "rigSwingEndDeg", "bakeRigSwing",
            "guideMode", "modelSheetPreset", "symmetryMode", "onionSkinEnabled",
            "markerLabels", "markerFrames", "assetName", "assetFolder", "assetTags",
            "stageStatus", "stageNotes", "inspectionMode", "reason",
        ),
    )

    private val planSchema = Schema.obj(
        properties = mapOf(
            "mainObjective" to Schema.string(description = "Clear visual objective in 1 sentence"),
            "styleNotes" to Schema.string(description = "Art style, lighting direction, line weight, and composition rules"),
            "paletteHexes" to Schema.array(items = Schema.string(), description = "5-8 cohesive #RRGGBB hex colors"),
            "completionCriteria" to Schema.array(items = Schema.string(), description = "3-5 verifiable visual checks"),
            "summary" to Schema.string(description = "Short friendly summary for the user"),
            "stages" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Short stage title e.g. 'Background Sky & City'"),
                        "layerRole" to Schema.enumeration(values = ArtistLayerRole.entries.map { it.name }),
                        "targetLayerName" to Schema.string(description = "Exact layer name to create/paint on"),
                        "goal" to Schema.string(description = "What must be drawn and verified in this stage"),
                    ),
                ),
                description = "5 to 7 ordered professional drawing stages back-to-front",
            ),
        ),
    )

    private val stepSchema = Schema.obj(
        properties = mapOf(
            "observation" to Schema.string(description = "What you ACTUALLY see on the current canvas image (be honest!)"),
            "critique" to Schema.string(description = "Specific evaluation of proportions, anatomy, color harmony, overlap, and lighting"),
            "detectedIssues" to Schema.array(items = Schema.string(), description = "Concrete imperfections to fix (empty if stage looks great)"),
            "correctionsNote" to Schema.string(description = "Short note describing fixes applied this step, or empty"),
            "decisionNote" to Schema.string(description = "Important artistic decision to remember in working memory"),
            "tools" to Schema.array(items = toolCallSchema, description = "Ordered native studio tool calls to execute on the live canvas"),
            "stageComplete" to Schema.boolean(description = "True ONLY when the active stage goal is visibly achieved in the canvas"),
            "taskFinished" to Schema.boolean(description = "True ONLY on the final polish/inspection stage when all completion criteria pass"),
        ),
    )

    private fun buildModel(option: AiStudioModelOption, schema: Schema, sys: String): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = option.modelId,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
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

    private val primaryPlanModel by lazy { buildModel(selectedModelOption, planSchema, AiArtistSystemPrompts.PLAN_SYSTEM_PROMPT) }
    private val fallbackPlanModel by lazy { buildModel(fallbackOption, planSchema, AiArtistSystemPrompts.PLAN_SYSTEM_PROMPT) }
    private val primaryStepModel by lazy { buildModel(selectedModelOption, stepSchema, AiArtistSystemPrompts.STEP_SYSTEM_PROMPT) }
    private val fallbackStepModel by lazy { buildModel(fallbackOption, stepSchema, AiArtistSystemPrompts.STEP_SYSTEM_PROMPT) }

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
        fun buildStepPrompt(compact: Boolean) = content("user") {
            if (canvasBitmap != null) image(canvasBitmap)
            text(
                buildString {
                    appendLine(workingMemorySummary.take(if (compact) 800 else 2200))
                    appendLine()
                    appendLine(studioSnapshot.take(if (compact) 1100 else 2400))
                    appendLine()
                    appendLine("CURRENT_STEP_GOAL: $stageInstruction")
                    if (compact) {
                        appendLine("COMPACT_MODE: Previous response hit max tokens. Emit 1-2 concise tool calls, max 8 elements, max 6 points per path, brief observation/critique.")
                    } else {
                        appendLine("Inspect the attached live canvas image carefully, execute high-craft native drawing/refinement tools (max 14 elements this turn for crisp pacing), and verify progress honestly.")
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
        fun parsePlanJson(rawJson: String, fallbackRequest: String): ArtistPlanResponse {
            val o = JSONObject(rawJson)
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
            val o = JSONObject(rawJson)
            val toolsArr = o.optJSONArray("tools") ?: JSONArray()
            val calls = mutableListOf<ArtistNativeToolCall>()
            var inspectReq: ArtistInspectionRequest? = null

            for (i in 0 until toolsArr.length()) {
                val t = toolsArr.optJSONObject(i) ?: continue
                val kind = runCatching { ArtistNativeToolKind.valueOf(t.optString("tool").uppercase()) }
                    .getOrNull() ?: continue
                val call = ArtistNativeToolCall(
                    tool = kind,
                    layerName = t.optString("layerName", "").trim().take(28),
                    targetLayerName = t.optString("targetLayerName", "").trim().take(28),
                    layerRole = t.optString("layerRole", "").trim().uppercase(),
                    layerIndex = if (t.has("layerIndex")) t.optInt("layerIndex", -1) else -1,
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
                    gradientBottomHex = t.optString("gradientBottomHex", "").trim(),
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
                    fx = parseFxSpec(t.optJSONObject("fx")),
                    preset = t.optString("preset", "").trim().uppercase(),
                    intensity = t.optDouble("intensity", 0.6).toFloat().coerceIn(0.1f, 1f),
                    overlayMode = t.optString("overlayMode", "").trim().uppercase(),
                    letterbox = t.optString("letterbox", "").trim().uppercase(),
                    safeZone = t.optString("safeZone", "").trim().uppercase(),
                    frameIndex = if (t.has("frameIndex")) t.optInt("frameIndex", -1) else -1,
                    endFrameIndex = if (t.has("endFrameIndex")) t.optInt("endFrameIndex", -1) else -1,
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
                    cameraCenterX = t.optDouble("cameraCenterX", 0.5).toFloat().coerceIn(0.05f, 0.95f),
                    cameraCenterY = t.optDouble("cameraCenterY", 0.5).toFloat().coerceIn(0.05f, 0.95f),
                    cameraZoom = t.optDouble("cameraZoom", 1.0).toFloat().coerceIn(1f, 3f),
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
                    assetName = t.optString("assetName", "").trim(),
                    assetFolder = t.optString("assetFolder", "").trim(),
                    assetTags = t.optString("assetTags", "").trim(),
                    stageStatus = t.optString("stageStatus", "").trim().uppercase(),
                    stageNotes = t.optString("stageNotes", "").trim(),
                    inspectionMode = t.optString("inspectionMode", "FULL_CANVAS").trim().uppercase(),
                    reason = t.optString("reason", "").trim(),
                )
                if (kind == ArtistNativeToolKind.INSPECT_CANVAS) {
                    val mode = runCatching { ArtistViewportMode.valueOf(call.inspectionMode) }.getOrDefault(ArtistViewportMode.FULL_CANVAS)
                    inspectReq = ArtistInspectionRequest(mode, call.regionLeft, call.regionTop, call.regionRight, call.regionBottom, call.layerName, call.reason)
                }
                calls.add(call)
            }

            return ArtistStepResponse(
                observation = o.optString("observation", "").trim(),
                critique = o.optString("critique", "").trim(),
                detectedIssues = parseStringList(o.optJSONArray("detectedIssues")),
                correctionsNote = o.optString("correctionsNote", "").trim(),
                decisionNote = o.optString("decisionNote", "").trim(),
                toolCalls = calls,
                nextInspection = inspectReq,
                stageComplete = o.optBoolean("stageComplete", false),
                taskFinished = o.optBoolean("taskFinished", false),
                modelLabel = modelLabel,
            )
        }

        private fun parseStringList(arr: JSONArray?): List<String> {
            if (arr == null) return emptyList()
            return List(arr.length()) { arr.optString(it, "").trim() }.filter { it.isNotEmpty() }
        }

        private fun parseIntList(arr: JSONArray?): List<Int> {
            if (arr == null) return emptyList()
            return List(arr.length()) { arr.optInt(it, 0) }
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
                val ptsArr = e.optJSONArray("points") ?: continue
                val pts = mutableListOf<ArtistPoint>()
                for (j in 0 until ptsArr.length()) {
                    val p = ptsArr.optJSONObject(j) ?: continue
                    pts.add(
                        ArtistPoint(
                            x = p.optDouble("x", 0.5).toFloat().coerceIn(0f, 1f),
                            y = p.optDouble("y", 0.5).toFloat().coerceIn(0f, 1f),
                        )
                    )
                }
                if (pts.isEmpty()) continue
                out.add(
                    ArtistElementSpec(
                        shape = e.optString("shape", "PATH").trim().uppercase(),
                        colorHex = e.optString("colorHex", "#16161D").trim(),
                        fillHex = if (e.isNull("fillHex")) "" else e.optString("fillHex", "").trim(),
                        gradientEndHex = if (e.isNull("gradientEndHex")) "" else e.optString("gradientEndHex", "").trim(),
                        gradientStyle = e.optString("gradientStyle", "NONE").trim().uppercase(),
                        brushStyle = e.optString("brushStyle", "PEN").trim().uppercase(),
                        filled = e.optBoolean("filled", false),
                        smoothCurve = e.optBoolean("smoothCurve", true),
                        tapered = e.optBoolean("tapered", false),
                        alphaClipped = e.optBoolean("alphaClipped", false),
                        blurStrength = e.optDouble("blurStrength", 0.0).toFloat().coerceIn(0f, 1f),
                        strokeWidth = e.optDouble("strokeWidth", 0.012).toFloat().coerceIn(0.002f, 0.09f),
                        opacity = e.optDouble("opacity", 1.0).toFloat().coerceIn(0.05f, 1f),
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
                        label = e.optString("label", "").trim(),
                        groupTag = e.optString("groupTag", "").trim(),
                        trackerTagName = if (e.isNull("trackerTagName")) "" else e.optString("trackerTagName", "").trim(),
                    )
                )
            }
            return out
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
