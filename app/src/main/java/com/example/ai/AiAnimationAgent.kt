package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.BrushStyle
import com.example.data.model.NormalizedPoint
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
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

private const val TAG = "AiAnimationAgent"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val IMAGE_MODEL = "gemini-nano-banana-2.1"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

/**
 * Full-capability AI Animation Director & Tool Agent powered by Firebase AI Logic (`Firebase.ai`).
 * Can chat, visually critique frames, draw editable vector art, assemble complete multi-frame
 * productions, create reusable Symbol Library assets, trigger studio FX engines, export video,
 * and generate raster artwork via `gemini-nano-banana-2.1`.
 */
object AiAnimationAgent {

    private val pointSchema = Schema.obj(
        properties = mapOf(
            "x" to Schema.double(description = "Normalized X coordinate 0.0 to 1.0"),
            "y" to Schema.double(description = "Normalized Y coordinate 0.0 to 1.0"),
        ),
    )

    private val vectorElementSchema = Schema.obj(
        properties = mapOf(
            "shape" to Schema.enumeration(
                values = listOf("LINE", "OVAL", "RECT", "TRIANGLE", "STAR", "ARROW", "PATH", "TEXT"),
                description = "Vector primitive type",
            ),
            "colorHex" to Schema.string(description = "#RRGGBB hex color"),
            "filled" to Schema.boolean(description = "True for filled shapes"),
            "strokeWidth" to Schema.double(description = "Normalized stroke width 0.005 to 0.04"),
            "opacity" to Schema.double(description = "0.1 to 1.0"),
            "points" to Schema.array(
                items = pointSchema,
                description = "For shapes (OVAL/RECT/TRIANGLE/STAR/ARROW/LINE) use 2 corner/end points; for PATH use 3-10 points; for TEXT use 1 anchor point",
            ),
            "text" to Schema.string(description = "Short label if shape is TEXT"),
        ),
        optionalProperties = listOf("filled", "strokeWidth", "opacity", "text"),
    )

    private val frameSpecSchema = Schema.obj(
        properties = mapOf(
            "frameIndex" to Schema.integer(description = "0-based frame index"),
            "elements" to Schema.array(items = vectorElementSchema),
            "offsetX" to Schema.double(description = "Optional layer X shift -0.5 to 0.5"),
            "offsetY" to Schema.double(description = "Optional layer Y shift -0.5 to 0.5"),
            "scaleX" to Schema.double(description = "Optional squash/stretch X scale 0.6 to 1.5"),
            "scaleY" to Schema.double(description = "Optional squash/stretch Y scale 0.6 to 1.5"),
            "rotationDeg" to Schema.double(description = "Optional rotation degrees -180 to 180"),
        ),
        optionalProperties = listOf("elements", "offsetX", "offsetY", "scaleX", "scaleY", "rotationDeg"),
    )

    private val markerSpecSchema = Schema.obj(
        properties = mapOf(
            "frameNumber" to Schema.integer(description = "1-based frame index"),
            "label" to Schema.string(description = "Short 1-3 word marker"),
        ),
    )

    private val toolCallSchema = Schema.obj(
        properties = mapOf(
            "tool" to Schema.enumeration(
                values = AiToolKind.entries.map { it.name },
                description = "Tool to execute inside WeAnimate",
            ),
            "layerName" to Schema.string(description = "Name for drawn/created layer"),
            "assetName" to Schema.string(description = "Name for saved symbol asset or palette"),
            "preset" to Schema.string(description = "Preset name for particles/burst/cycle/squash/cel/transition/cleanup"),
            "colorHex" to Schema.string(description = "Primary #RRGGBB hex color"),
            "secondaryHex" to Schema.string(description = "Secondary #RRGGBB hex color"),
            "bgHex" to Schema.string(description = "Canvas background #RRGGBB hex color"),
            "fps" to Schema.integer(description = "FPS between 6 and 30"),
            "frameCount" to Schema.integer(description = "Total frame count between 4 and 24"),
            "startFrame" to Schema.integer(description = "0-based start frame"),
            "durationFrames" to Schema.integer(description = "Duration in frames"),
            "intensity" to Schema.double(description = "0.1 to 1.0"),
            "prompt" to Schema.string(description = "Image generation prompt for GENERATE_IMAGE_ASSET or details"),
            "overlayMode" to Schema.string(description = "NONE, VIGNETTE, FILM_GRAIN, SCANLINES, HALFTONE, PAPER_TEXTURE"),
            "letterbox" to Schema.string(description = "OFF, CINEMA_235, WIDESCREEN_185, CLASSIC_43"),
            "safeZone" to Schema.string(description = "OFF, TIKTOK_REELS, YOUTUBE_SHORTS, BROADCAST_TV"),
            "hexColors" to Schema.array(items = Schema.string(), description = "5 #RRGGBB hex colors for SET_PALETTE"),
            "markers" to Schema.array(items = markerSpecSchema),
            "elements" to Schema.array(items = vectorElementSchema, description = "Vector elements for DRAW_ARTWORK or CREATE_SYMBOL_ASSET"),
            "frames" to Schema.array(items = frameSpecSchema, description = "Multi-frame vector animation frames for CREATE_PRODUCTION"),
            "sceneIndex" to Schema.integer(description = "0-based scene index for SWITCH_SCENE"),
            "transition" to Schema.string(description = "CUT, CROSSFADE, DIP_BLACK, WIPE_LEFT, SLIDE_LEFT, FLASH_WHITE"),
            "offsetX" to Schema.double(description = "Keyframe X offset -0.5 to 0.5"),
            "offsetY" to Schema.double(description = "Keyframe Y offset -0.5 to 0.5"),
            "scaleX" to Schema.double(description = "Keyframe X scale 0.5 to 2.0"),
            "scaleY" to Schema.double(description = "Keyframe Y scale 0.5 to 2.0"),
            "rotationDeg" to Schema.double(description = "Keyframe rotation degrees -180 to 180"),
            "easing" to Schema.string(description = "LINEAR, SMOOTH, BOUNCE, HOLD"),
            "copyBg" to Schema.boolean(description = "Copy background layer when adding a scene"),
        ),
        optionalProperties = listOf(
            "layerName", "assetName", "preset", "colorHex", "secondaryHex", "bgHex",
            "fps", "frameCount", "startFrame", "durationFrames", "intensity", "prompt",
            "overlayMode", "letterbox", "safeZone", "hexColors", "markers", "elements", "frames",
            "sceneIndex", "transition", "offsetX", "offsetY", "scaleX", "scaleY", "rotationDeg",
            "easing", "copyBg",
        ),
    )

    private val agentResponseSchema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string(description = "Friendly, concise director reply explaining what you built or answering the user's question"),
            "tools" to Schema.array(
                items = toolCallSchema,
                description = "Ordered tool actions to execute on the live animation project. Empty list for pure Q&A.",
            ),
        ),
    )

    private val SYSTEM_INSTRUCTIONS = """
        You are the AI Animation Director inside WeAnimate, a pro 2D frame-by-frame animation studio.
        You have FULL control to draw real editable vector art, create complete multi-frame production animations,
        build reusable symbol assets, generate raster images, apply FX, critique frames, and export videos.

        Tool Reference:
        - DRAW_ARTWORK: Put 6-20 rich layered vector primitives in `elements` (coordinates 0..1) + `layerName`. Compose real recognizable scenes/characters using filled OVAL/RECT/TRIANGLE/STAR/ARROW shapes, expressive PATH curves, and crisp outlines!
        - CREATE_PRODUCTION: Build a complete multi-frame animated scene! Specify `frameCount` (8-16), `fps` (12), optional `bgHex`, `layerName`, and `frames` (key poses/animated frames with `elements`, `offsetX`, `offsetY`, `scaleX`, `scaleY`, `rotationDeg`). Combine with `SET_DIRECTOR_STYLE`, `ADD_PARTICLES`, `ADD_TRANSITION`, `ADD_ACTION_BURST`, `SET_STORYBOARD_MARKERS`, and `SET_PALETTE` for true studio quality!
        - CREATE_SYMBOL_ASSET: Put vector `elements` + `assetName` to save a reusable prop/character into the Symbol Library.
        - GENERATE_IMAGE_ASSET: Put a vivid, clean art prompt in `prompt` to synthesize a real raster background/asset via Nano Banana.
        - SET_PALETTE: Provide `assetName` and 5 cohesive `hexColors` (#RRGGBB).
        - ADD_PARTICLES: `preset` = RAIN | SNOW | SPARKLES | DUST | CONFETTI | EMBERS, optional `intensity`.
        - ADD_ACTION_BURST: `preset` = RADIAL_SPEED | WHIP_LINES | IMPACT_FLASH | STAR_BURST, `colorHex`, `secondaryHex`.
        - ADD_CYCLE_GUIDE: `preset` = WALK | RUN | SNEAK | JUMP | IDLE | WAVE, `colorHex`.
        - APPLY_SQUASH_STRETCH: `preset` = BOUNCE_SQUASH | ANTICIPATION | OVERSHOOT | IMPACT_PULSE | SPEED_SMEAR, `startFrame`, `durationFrames`, `intensity`.
        - ADD_CEL_SHADE: `preset` = SHADOW | RIM_LIGHT | DUAL_TONE, `colorHex`, `secondaryHex`, `intensity`.
        - ADD_TRANSITION: `preset` = FADE_IN | FADE_OUT | IRIS_CLOSE | IRIS_OPEN | WIPE_LEFT | FLASH_WHITE | GLITCH_BARS | IMPACT_SHAKE, `startFrame`, `durationFrames`, `colorHex`, `intensity`.
        - SET_STORYBOARD_MARKERS: Provide `markers` list of {frameNumber (1-based), label}.
        - SET_DIRECTOR_STYLE: Optionally set `bgHex`, `fps`, `overlayMode`, `letterbox`, `safeZone`.
        - BRIDGE_LOOP: Auto-bridge last frame to first frame for a smooth loop (`durationFrames` = 2..3).
        - CLEANUP_LAYER: `preset` = SMOOTH | MERGE_DOWN | FLATTEN | TRIM_TAIL.
        - EXPORT_VIDEO: `preset` = MP4 | GIF | CONTACT_SHEET.
        - ADD_SCENE: Create a new separate scene (`assetName` = scene name, `frameCount`, `fps`, `bgHex`, `transition` = CUT | CROSSFADE | DIP_BLACK | WIPE_LEFT | SLIDE_LEFT | FLASH_WHITE, `copyBg`). Switch to it automatically.
        - SWITCH_SCENE: Jump to an existing scene by 0-based `sceneIndex`.
        - ADD_KEYFRAME: Mark a key pose on `startFrame` (0-based) with `offsetX`, `offsetY`, `scaleX`, `scaleY`, `rotationDeg`, `easing` (LINEAR | SMOOTH | BOUNCE | HOLD), and `assetName` label.

        Rules:
        - When the user asks to "draw", "make a character", "paint", or "sketch", ALWAYS emit DRAW_ARTWORK with detailed multi-shape vector `elements` (never return empty tools).
        - When the user asks for a "full video", "full animation", "production", "scene", or "short film", ALWAYS emit CREATE_PRODUCTION with animated `frames` plus complementary tools (palette, director style, FX/particles, markers, transitions!).
        - Keep vector coordinates strictly within 0.05..0.95 so artwork sits nicely centered with breathing room.
        - Keep `reply` punchy (2-4 sentences) and honest about what tools ran.
    """.trimIndent()

    private fun createAgentModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = agentResponseSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content { text(SYSTEM_INSTRUCTIONS) },
        )

    private val primaryAgentModel by lazy { createAgentModel(PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val fallbackAgentModel by lazy { createAgentModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL) }

    private val imageGenModel by lazy {
        Firebase.ai.generativeModel(
            modelName = IMAGE_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            },
        )
    }

    private val animaticSceneSchema = Schema.obj(
        properties = mapOf(
            "name" to Schema.string(description = "Short 2-3 word scene title"),
            "narration" to Schema.string(description = "One-sentence action / dialogue beat"),
            "bgHex" to Schema.string(description = "#RRGGBB atmospheric background color"),
            "bgImagePrompt" to Schema.string(description = "Clean 2D animated background painting prompt for Nano Banana"),
            "frameCount" to Schema.integer(description = "Frame count between 6 and 16"),
            "fps" to Schema.integer(description = "FPS between 8 and 24"),
            "transitionOut" to Schema.enumeration(
                values = listOf("CUT", "CROSSFADE", "DIP_BLACK", "WIPE_LEFT", "SLIDE_LEFT", "FLASH_WHITE"),
                description = "Transition into next scene",
            ),
            "keyframeCue" to Schema.string(description = "Short pose cue e.g. Step forward, Look up"),
        ),
    )

    private val animaticPlanSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short punchy film title"),
            "logline" to Schema.string(description = "1-sentence story summary"),
            "scenes" to Schema.array(items = animaticSceneSchema, description = "Ordered scene breakdown"),
        ),
    )

    private val animaticModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = animaticPlanSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = content {
                text("You are a storyboard director. Break the user's story premise into concise, visually distinct 2D animation scenes with clean background art prompts, mood colors, pacing, and transitions.")
            },
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary agent model timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary agent model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    /**
     * Runs a multi-turn agent conversation step with live project context and optional attached frame bitmap.
     */
    suspend fun runDirectorTurn(
        userMessage: String,
        recentHistory: List<AiChatMessage>,
        projectSummary: String,
        attachedFrameBitmap: Bitmap? = null,
    ): AiAgentTurnResult {
        val historyContent = recentHistory
            .filter { !it.isError && it.text.isNotBlank() }
            .takeLast(8)
            .map { msg ->
                val role = if (msg.role == AiChatRole.USER) "user" else "model"
                val textPayload = if (msg.role == AiChatRole.ASSISTANT && msg.toolBadges.isNotEmpty()) {
                    "${msg.text}\n(Executed tools: ${msg.toolBadges.joinToString { it.title }})"
                } else {
                    msg.text
                }
                content(role) { text(textPayload) }
            }

        val currentPrompt = content("user") {
            if (attachedFrameBitmap != null) {
                image(attachedFrameBitmap)
            }
            text("Project context: $projectSummary\nUser request: $userMessage")
        }

        val jsonRaw = runWithFallback(primaryAgentModel, fallbackAgentModel) { model ->
            val chat = model.startChat(history = historyContent)
            val buf = StringBuilder()
            chat.sendMessageStream(currentPrompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }

        if (jsonRaw.isBlank()) throw IllegalStateException("AI Director returned an empty response.")
        return parseAgentResponseJson(jsonRaw)
    }

    /**
     * Generates a real raster illustration/background bitmap via `gemini-nano-banana-2.1`.
     * Never falls back to procedural mock art — throws real backend errors cleanly.
     */
    suspend fun generateRasterAsset(promptText: String): Bitmap {
        val bitmap = withTimeout(IMAGE_TIMEOUT_MS) {
            val response = imageGenModel.generateContent(promptText)
            response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
                ?.image
        }
        return bitmap ?: throw IllegalStateException("No image was returned by Nano Banana.")
    }

    /**
     * Generates a structured multi-scene animatic script via Firebase AI Logic.
     */
    suspend fun generateAnimaticPlan(
        premise: String,
        sceneCount: Int = 3,
    ): AiAnimaticPlan {
        val targetScenes = sceneCount.coerceIn(2, 4)
        val jsonRaw = withTimeout(FALLBACK_TIMEOUT_MS) {
            val response = animaticModel.generateContent(
                "Create a $targetScenes-scene animated storyboard animatic for: $premise"
            )
            response.text.orEmpty()
        }
        if (jsonRaw.isBlank()) throw IllegalStateException("AI Animatic planner returned an empty response.")
        return parseAnimaticPlanJson(jsonRaw)
    }

    fun parseAnimaticPlanJson(jsonString: String): AiAnimaticPlan {
        val obj = JSONObject(jsonString)
        val title = obj.optString("title", "AI Animatic").trim().take(28).ifBlank { "AI Animatic" }
        val logline = obj.optString("logline", "").trim()
        val arr = obj.optJSONArray("scenes") ?: JSONArray()
        val scenes = mutableListOf<AiAnimaticSceneSpec>()
        for (i in 0 until arr.length()) {
            val s = arr.optJSONObject(i) ?: continue
            scenes.add(
                AiAnimaticSceneSpec(
                    name = s.optString("name", "Scene ${i + 1}").trim().take(24).ifBlank { "Scene ${i + 1}" },
                    narration = s.optString("narration", "").trim().take(120),
                    bgHex = s.optString("bgHex", "#181C2E").trim(),
                    bgImagePrompt = s.optString("bgImagePrompt", "").trim(),
                    frameCount = s.optInt("frameCount", 8).coerceIn(4, 24),
                    fps = s.optInt("fps", 12).coerceIn(6, 24),
                    transitionOut = s.optString("transitionOut", "CROSSFADE").trim().uppercase(),
                    keyframeCue = s.optString("keyframeCue", "Key Pose").trim().take(24),
                )
            )
        }
        return AiAnimaticPlan(title = title, logline = logline, scenes = scenes)
    }

    /**
     * Parses raw structured JSON directly (no markdown fence stripping).
     */
    fun parseAgentResponseJson(jsonString: String): AiAgentTurnResult {
        val obj = JSONObject(jsonString)
        val reply = obj.optString("reply", "Done!").trim()
        val toolsArr = obj.optJSONArray("tools") ?: JSONArray()
        val calls = mutableListOf<AiToolCall>()
        for (i in 0 until toolsArr.length()) {
            val tObj = toolsArr.optJSONObject(i) ?: continue
            val toolName = tObj.optString("tool", "").trim().uppercase()
            val kind = runCatching { AiToolKind.valueOf(toolName) }.getOrNull() ?: continue
            calls.add(
                AiToolCall(
                    tool = kind,
                    layerName = tObj.optString("layerName", "").trim().take(28),
                    assetName = tObj.optString("assetName", "").trim().take(24),
                    preset = tObj.optString("preset", "").trim().uppercase(),
                    colorHex = tObj.optString("colorHex", "").trim(),
                    secondaryHex = tObj.optString("secondaryHex", "").trim(),
                    bgHex = tObj.optString("bgHex", "").trim(),
                    fps = tObj.optInt("fps", 0),
                    frameCount = tObj.optInt("frameCount", 0),
                    startFrame = if (tObj.has("startFrame")) tObj.optInt("startFrame", -1) else -1,
                    durationFrames = tObj.optInt("durationFrames", 0),
                    intensity = tObj.optDouble("intensity", 0.7).toFloat().coerceIn(0.1f, 1.0f),
                    prompt = tObj.optString("prompt", "").trim(),
                    overlayMode = tObj.optString("overlayMode", "").trim().uppercase(),
                    letterbox = tObj.optString("letterbox", "").trim().uppercase(),
                    safeZone = tObj.optString("safeZone", "").trim().uppercase(),
                    hexColors = parseStringArray(tObj.optJSONArray("hexColors")),
                    markers = parseMarkers(tObj.optJSONArray("markers")),
                    elements = parseVectorElements(tObj.optJSONArray("elements")),
                    frames = parseFrameSpecs(tObj.optJSONArray("frames")),
                    sceneIndex = if (tObj.has("sceneIndex")) tObj.optInt("sceneIndex", -1) else -1,
                    transition = tObj.optString("transition", "").trim().uppercase(),
                    offsetX = tObj.optDouble("offsetX", 0.0).toFloat().coerceIn(-0.6f, 0.6f),
                    offsetY = tObj.optDouble("offsetY", 0.0).toFloat().coerceIn(-0.6f, 0.6f),
                    scaleX = tObj.optDouble("scaleX", 1.0).toFloat().coerceIn(0.4f, 2.0f),
                    scaleY = tObj.optDouble("scaleY", 1.0).toFloat().coerceIn(0.4f, 2.0f),
                    rotationDeg = tObj.optDouble("rotationDeg", 0.0).toFloat().coerceIn(-180f, 180f),
                    easing = tObj.optString("easing", "").trim().uppercase(),
                    copyBg = tObj.optBoolean("copyBg", false),
                )
            )
        }
        return AiAgentTurnResult(reply = reply, toolCalls = calls)
    }

    private fun parseStringArray(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return List(arr.length()) { arr.optString(it, "").trim() }.filter { it.isNotEmpty() }
    }

    private fun parseMarkers(arr: JSONArray?): List<AiMarkerSpec> {
        if (arr == null) return emptyList()
        val out = mutableListOf<AiMarkerSpec>()
        for (i in 0 until arr.length()) {
            val m = arr.optJSONObject(i) ?: continue
            val fn = m.optInt("frameNumber", 1).coerceAtLeast(1)
            val lbl = m.optString("label", "Beat ${i + 1}").trim().take(24)
            out.add(AiMarkerSpec(frameNumber = fn, label = lbl))
        }
        return out
    }

    private fun parseVectorElements(arr: JSONArray?): List<AiVectorElementSpec> {
        if (arr == null) return emptyList()
        val out = mutableListOf<AiVectorElementSpec>()
        for (i in 0 until arr.length()) {
            val e = arr.optJSONObject(i) ?: continue
            val ptsArr = e.optJSONArray("points") ?: continue
            val pts = mutableListOf<AiVectorPoint>()
            for (j in 0 until ptsArr.length()) {
                val p = ptsArr.optJSONObject(j) ?: continue
                pts.add(
                    AiVectorPoint(
                        x = p.optDouble("x", 0.5).toFloat().coerceIn(0f, 1f),
                        y = p.optDouble("y", 0.5).toFloat().coerceIn(0f, 1f),
                    )
                )
            }
            if (pts.isEmpty()) continue
            out.add(
                AiVectorElementSpec(
                    shape = e.optString("shape", "PATH").trim().uppercase(),
                    colorHex = e.optString("colorHex", "#FF1F71").trim(),
                    filled = e.optBoolean("filled", false),
                    strokeWidth = e.optDouble("strokeWidth", 0.014).toFloat().coerceIn(0.004f, 0.06f),
                    opacity = e.optDouble("opacity", 1.0).toFloat().coerceIn(0.1f, 1.0f),
                    points = pts,
                    text = e.optString("text", "").trim(),
                )
            )
        }
        return out
    }

    private fun parseFrameSpecs(arr: JSONArray?): List<AiFrameSpec> {
        if (arr == null) return emptyList()
        val out = mutableListOf<AiFrameSpec>()
        for (i in 0 until arr.length()) {
            val f = arr.optJSONObject(i) ?: continue
            out.add(
                AiFrameSpec(
                    frameIndex = f.optInt("frameIndex", i).coerceAtLeast(0),
                    elements = parseVectorElements(f.optJSONArray("elements")),
                    offsetX = f.optDouble("offsetX", 0.0).toFloat().coerceIn(-0.6f, 0.6f),
                    offsetY = f.optDouble("offsetY", 0.0).toFloat().coerceIn(-0.6f, 0.6f),
                    scaleX = f.optDouble("scaleX", 1.0).toFloat().coerceIn(0.5f, 1.6f),
                    scaleY = f.optDouble("scaleY", 1.0).toFloat().coerceIn(0.5f, 1.6f),
                    rotationDeg = f.optDouble("rotationDeg", 0.0).toFloat().coerceIn(-180f, 180f),
                )
            )
        }
        return out
    }

    /**
     * Converts an AI vector element spec directly into WeAnimate's native editable StrokeElement.
     */
    fun toStrokeElement(spec: AiVectorElementSpec): StrokeElement? {
        if (spec.points.isEmpty()) return null
        val colorArgb = parseHexColor(spec.colorHex) ?: 0xFFFF1F71L
        val normPts = spec.points.map { NormalizedPoint(it.x.coerceIn(0.01f, 0.99f), it.y.coerceIn(0.01f, 0.99f)) }

        if (spec.shape == "TEXT" && spec.text.isNotBlank()) {
            return StrokeElement(
                points = listOf(normPts.first()),
                colorArgb = colorArgb,
                strokeWidthNorm = spec.strokeWidth,
                opacity = spec.opacity,
                textContent = spec.text.take(40),
                textSizeNorm = 0.068f,
            )
        }

        val shapeKind = when (spec.shape) {
            "LINE" -> ShapeKind.LINE
            "OVAL" -> ShapeKind.OVAL
            "RECT" -> ShapeKind.RECT
            "TRIANGLE" -> ShapeKind.TRIANGLE
            "STAR" -> ShapeKind.STAR
            "ARROW" -> ShapeKind.ARROW
            else -> null
        }

        val finalPts = if (shapeKind != null && normPts.size == 1) {
            val c = normPts.first()
            listOf(
                NormalizedPoint((c.x - 0.08f).coerceIn(0.02f, 0.98f), (c.y - 0.08f).coerceIn(0.02f, 0.98f)),
                NormalizedPoint((c.x + 0.08f).coerceIn(0.02f, 0.98f), (c.y + 0.08f).coerceIn(0.02f, 0.98f)),
            )
        } else if (shapeKind != null) {
            listOf(normPts.first(), normPts.last())
        } else {
            normPts
        }

        return StrokeElement(
            points = finalPts,
            colorArgb = colorArgb,
            strokeWidthNorm = spec.strokeWidth.coerceIn(0.004f, 0.055f),
            opacity = spec.opacity.coerceIn(0.1f, 1f),
            brushStyle = BrushStyle.PEN,
            shapeKind = shapeKind,
            shapeFilled = shapeKind != null && spec.filled,
        )
    }

    fun parseHexColor(hex: String?): Long? {
        if (hex.isNullOrBlank()) return null
        val clean = hex.trim().removePrefix("#")
        if (clean.length != 6) return null
        val rgb = clean.toLongOrNull(16) ?: return null
        return 0xFF000000L or rgb
    }
}
