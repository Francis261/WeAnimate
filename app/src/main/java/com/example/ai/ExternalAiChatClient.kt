package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * Lightweight zero-dependency HTTPS client for OpenAI-compatible providers
 * (OpenAI, Ollama Cloud, NVIDIA NIM, Grok, OpenRouter, custom endpoints)
 * and Anthropic Claude Messages API.
 *
 * Security safeguards:
 * - Validates HTTPS base URLs and blocks loopback/private/metadata targets.
 * - Never logs API keys or authorization headers.
 */
object ExternalAiChatClient {

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 75_000
    private const val NVIDIA_VISION_READ_TIMEOUT_MS = 22_000
    private const val ANTHROPIC_VERSION = "2023-06-01"

    internal fun buildSystemPrompt(
        chatMode: AiChatMode,
        stepIndex: Int = 1,
        hasImageGen: Boolean = false,
        isLiveVisionAttachment: Boolean = false,
    ): String = buildString {
        appendLine("You are the autonomous AI Animation Agent inside WeAnimate, a 2D frame-by-frame animation studio.")
        appendLine("CRITICAL RULES:")
        appendLine("1. THINK FIRST: Always start your JSON with a concise \"thought\" explaining what already exists in EXISTING_PROJECT_STATE / STUDIO_MEMORY and your exact next action BEFORE selecting tools.")
        appendLine("2. GREETINGS / PURE Q&A: If the user says \"Hi\", asks a question, or makes casual chat, respond naturally with intent=\"CHAT\", done=true, tools=[], and omit \"plan\" (set it to null). Do NOT invent plans or call tools for greetings.")
        if (chatMode == AiChatMode.PLAN) {
            appendLine("3. MODE=PLAN (Read-only): NEVER mutate the canvas. Always set tools=[] and done=true. For planning requests set intent=\"PLAN\" and populate \"plan\" with objective, existingContextCheck, and concrete steps.")
        } else {
            appendLine("3. MODE=DRAW (Autonomous Agent Step $stepIndex — NO fixed step ceiling!): Keep working across as many steps as needed until the full Anime/Cartoon video is genuinely complete and high quality! When the user asks to create, draw, animate, color, add FX, or polish anything, set intent=\"ACT\" and return real executable tool objects in \"tools\".")
            appendLine("4. CLARIFYING QUESTIONS (askUser): When starting a brand-new major animation/video and the user has NOT yet specified style (Anime vs Cartoon vs Studio Painterly), mood, or length, return \"askUser\" with 2-5 concise selectable options, set tools=[], intent=\"CHAT\", and done=true so the user can tap their choice! NEVER ask again if already stated or answered.")
            appendLine("5. MULTI-STEP LOOP: After your tools run, you will receive PREVIOUS_STEP_OBSERVATIONS with exact results and updated canvas state. Verify your work. Set done=false while more layers/frames/lighting/FX/camera polish remain; set done=true ONLY once complete.")
            appendLine("6. RESPECT STEERING: If LIVE_USER_STEERING is present, adapt your plan and next tools immediately.")
        }
        appendLine(
            if (hasImageGen) "7. PHOTO/IMAGE GEN: Enabled via built-in engine."
            else "7. PHOTO/IMAGE GEN: Not available on this model — rely on your Vision inspection and vector/backdrop drawing tools (PAINT_ANIME_BACKDROP, CREATE_PRODUCTION, DRAW_ARTWORK, APPLY_LAYER_EFFECT, ADD_CAMERA_KEYFRAME)."
        )
        if (isLiveVisionAttachment) {
            appendLine("8. LIVE CANVAS VIEW ATTACHED: Carefully inspect the rendered frame image for overlapping shapes, sparse placeholders, contrast, anatomy, and framing before editing or finishing!")
        }
        appendLine()
        appendLine("Return ONLY a valid JSON object (no markdown fences, no text outside JSON):")
        appendLine("""{"thought":"1-2 concise sentences checking canvas & deciding next step","intent":"CHAT|PLAN|ACT|DONE","done":true,"reply":"1-3 concise sentences for the user","tools":[...],"plan":null,"askUser":null,"achievedSummary":[],"nextStepsSummary":[]}""")
        appendLine()
        appendLine("Optional \"askUser\" object (pause and let user pick an option):")
        appendLine("""{"title":"Visual Style","question":"Which style would you like for this video?","options":["Anime (cinematic cel-shaded)","Cartoon (bold bouncy 2D)","Painterly Storybook"]}""")
        appendLine()
        appendLine("Optional \"plan\" object (only for MODE=PLAN or multi-stage tasks):")
        appendLine("""{"objective":"...","summary":"...","existingContextCheck":"...","styleNotes":"...","paletteHexes":["#FF1F71"],"steps":[{"title":"...","targetLayer":"...","role":"BACKGROUND|SKETCH|BASE_COLOR|LINE_ART|SHADING|HIGHLIGHTS|FX","goal":"...","alreadyExists":false}],"nextSuggestions":[],"risksOrQuestions":[]}""")
        appendLine()
        appendLine("TOOL SCHEMAS for \"tools\" array (use normalized x,y coordinates in 0.05..0.95):")
        appendLine("""- SET_DIRECTOR_STYLE: {"tool":"SET_DIRECTOR_STYLE","bgHex":"#FFE047","fps":12,"overlayMode":"NONE|VIGNETTE|FILM_GRAIN|SCANLINES|HALFTONE|PAPER_TEXTURE","letterbox":"OFF|CINEMA_235|WIDESCREEN_185|CLASSIC_43","safeZone":"OFF|TIKTOK_REELS|YOUTUBE_SHORTS|BROADCAST_TV","intensity":0.5} (Changes background color, FPS, grain, framing)""")
        appendLine("""- DRAW_ARTWORK: {"tool":"DRAW_ARTWORK","layerName":"Hero Ink","applyToAllFrames":false,"insertAtBottom":false,"opacity":1.0,"blendMode":"NORMAL|MULTIPLY|SCREEN|OVERLAY|ADD","clipToBelow":false,"elements":[{"shape":"OVAL|RECT|TRIANGLE|STAR|ARROW|LINE|PATH|TEXT","colorHex":"#1E293B","gradientEndHex":"#0F172A","gradientStyle":"NONE|LINEAR|RADIAL","brushStyle":"G_PEN|DIP_PEN_HARD|BRUSH_PEN|ALCOHOL_MARKER|AIRBRUSH_SOFT|WATERCOLOR_ROUND|GOUACHE|IMPASTO|CHARCOAL|HALFTONE_DOT|NEON_TUBE|SPARKLE_GLOW|CLOUD_PUFF|FLAME_LICK|GRASS_BLADE|CROSSHATCH","filled":false,"strokeWidth":0.012,"opacity":1.0,"tapered":true,"brushSpacing":0.8,"brushJitter":0.0,"brushTaper":0.6,"pressureResponse":1.4,"brushFlow":1.0,"label":"outline","points":[{"x":0.2,"y":0.5,"pressure":0.25},{"x":0.5,"y":0.4,"pressure":0.95},{"x":0.8,"y":0.5,"pressure":0.2}],"text":""}]} (Supports ALL 95+ brushes + true per-point stylus `pressure` 0.05..1.0!)""")
        appendLine("""- CREATE_PRODUCTION: {"tool":"CREATE_PRODUCTION","layerName":"Hero Run","frameCount":8,"fps":12,"bgHex":"#101320","frames":[{"frameIndex":0,"offsetX":0,"offsetY":0,"scaleX":1,"scaleY":1,"rotationDeg":0,"elements":[...]}]} (Keyframes smoothly morph/tween between matching shapes in the same order!)""")
        appendLine("""- CREATE_SYMBOL_ASSET: {"tool":"CREATE_SYMBOL_ASSET","assetName":"Ball Asset","layerName":"Ball","elements":[]} (Pass `elements` OR leave empty with `layerName` / active lasso selection to capture the REAL existing artwork into the Asset Library!)""")
        appendLine("""- PLACE_ASSET_SYMBOL: {"tool":"PLACE_ASSET_SYMBOL","assetName":"Ball Asset","layerName":"Ball Copy","centerX":0.5,"centerY":0.5,"scaleX":1.0,"scaleY":1.0,"applyToAllFrames":false} (Reuses any saved asset from the library!)""")
        appendLine("""- PLACE_STUDIO_PROP: {"tool":"PLACE_STUDIO_PROP","preset":"WOODEN_TABLE|DESK|ROUND_TABLE|PLATFORM|CHAIR|STOOL|LAMP|POTTED_PLANT|CONTACT_SHADOW","layerName":"Wooden Table","centerX":0.50,"centerY":0.66,"scaleX":0.58,"colorHex":"#C58B55","secondaryHex":"#6B3E1E","alignLayerName":"Ball"} (Solid 3D-perspective multi-part editable prop held across ALL frames behind foreground animation; optional alignLayerName auto-seats an existing layer cleanly onto the tabletop!)""")
        appendLine("""- SET_PALETTE: {"tool":"SET_PALETTE","assetName":"Anime Sunset","hexColors":["#111625","#FF1F71","#38BDF8","#FFD166","#F8FAFC"]}""")
        appendLine("""- SET_BRUSH: {"tool":"SET_BRUSH","activeTool":"DRAW|ERASER|FILL|SELECT|SHAPES|TEXT|EYEDROPPER","brushStyle":"G_PEN","strokeWidth":0.014,"opacity":0.95,"colorHex":"#FF1F71","brushStabilizer":0.35,"symmetryMode":"OFF|HORIZONTAL|VERTICAL|QUAD","fillMode":"BUCKET|LAYER","brushSpacing":0.9,"brushJitter":0.05,"brushTaper":0.55,"pressureResponse":1.3,"brushFlow":0.95} (Switches tool, any of 95+ brushes, & tunes brush physics)""")
        appendLine("""- SET_COLOR: {"tool":"SET_COLOR","colorHex":"#FF1F71","secondaryHex":"#38BDF8","gradientStyle":"NONE|LINEAR|RADIAL","pickX":0.5,"pickY":0.5,"harmonyMode":"COMPLEMENTARY|ANALOGOUS|TRIADIC|MONOCHROME","recolorFromHex":"","scope":"LAYER|PROJECT","layerName":""} (Custom color, live canvas eyedropper, harmony generator, & recolor)""")
        appendLine("""- FLOOD_FILL: {"tool":"FLOOD_FILL","layerName":"Backdrop","fillMode":"LAYER|BUCKET","colorHex":"#0F172A","secondaryHex":"#38BDF8","gradientStyle":"LINEAR|RADIAL|NONE","opacity":1.0,"applyToAllFrames":true,"insertAtBottom":true}""")
        appendLine("""- SELECT_ELEMENTS: {"tool":"SELECT_ELEMENTS","selectMode":"ALL|POINT|BY_COLOR|BY_BRUSH|BY_TEXT|BY_LABEL|BY_TRACKER_TAG|INVERT|CLEAR","lassoOp":"REPLACE|ADD|SUBTRACT","scope":"LAYER|ALL_LAYERS","layerName":"","pickX":0.5,"pickY":0.5,"colorHex":"","brushStyle":"","assetName":""}""")
        appendLine("""- LASSO_CUTOUT: {"tool":"LASSO_CUTOUT","lassoOp":"REPLACE|ADD|SUBTRACT","layerName":"","points":[{"x":0.3,"y":0.3},{"x":0.7,"y":0.3},{"x":0.7,"y":0.7},{"x":0.3,"y":0.7}]} (Real freehand polygon lasso split & cutout!)""")
        appendLine("""- TRANSFORM_SELECTION: {"tool":"TRANSFORM_SELECTION","transformOp":"MOVE|SCALE|ROTATE|DELETE|LOCK|UNLOCK|GROUP|UNGROUP|RECOLOR","offsetX":0.05,"offsetY":-0.05,"scaleX":1.1,"scaleY":1.1,"rotationDeg":15,"flipX":false,"flipY":false,"colorHex":""}""")
        appendLine("""- COPY_PASTE_ELEMENTS: {"tool":"COPY_PASTE_ELEMENTS","clipboardOp":"COPY|CUT|PASTE|DUPLICATE","scope":"SELECTION|FRAME","layerName":"","startFrame":0,"offsetX":0.04,"offsetY":0.02,"scaleX":1.0,"scaleY":1.0,"rotationDeg":0,"applyToAllFrames":false}""")
        appendLine("""- ADD_TEXT: {"tool":"ADD_TEXT","text":"ACT 1","layerName":"Title","startFrame":0,"durationFrames":12,"pickX":0.5,"pickY":0.25,"textSize":0.11,"colorHex":"#FFFFFF","secondaryHex":"#FF1F71","textFont":"BANGERS|LUCKIEST_GUY|FREDOKA|BEBAS_NEUE|ANTON|PERMANENT_MARKER|PACIFICO|ORBITRON|PRESS_START_2P|CINZEL|CAVEAT|PLAYFAIR_DISPLAY","textStyle":"BOLD|ITALIC|OUTLINE|BOXED|NEON|UPPER_CAPS|PILL_TAG|SHADOW_BOX","textEffect":"SHADOW|LONG_SHADOW|GLOW|OUTLINE|DOUBLE_OUTLINE|GRADIENT|FIRE|ICE|GOLD|CHROME|RAINBOW|RETRO_WAVE|COMIC_POP|GLITCH|ECHO","textAnimation":"NONE|FADE_IN|TYPEWRITER|BOUNCE|SLIDE_UP|ZOOM_POP|DROP_SLAM|SPIN_IN|WAVE|SHAKE|PULSE|ELASTIC|FLICKER","textLetterSpacing":0.04,"rotationDeg":0}""")
        appendLine("""- PLAYBACK_CONTROL: {"tool":"PLAYBACK_CONTROL","playbackAction":"PLAY|PAUSE|STOP|JUMP_FRAME|TOGGLE_LOOP|SET_FPS|TOGGLE_ONION|TOGGLE_CAMERA_PREVIEW","startFrame":0,"fps":12,"visible":true} (Scrub, inspect, or RUN live playback!)""")
        appendLine("""- TRANSFORM_LAYER_FRAMES: {"tool":"TRANSFORM_LAYER_FRAMES","layerName":"Bouncing Ball","startFrame":0,"endFrame":-1,"offsetX":0,"offsetY":0,"scaleX":1,"scaleY":1,"rotationDeg":0,"targetSurfaceY":0.62} (Shifts/scales an animated layer across frames; pass targetSurfaceY to seat the lowest bounce/stand contact frame EXACTLY on a newly added table/floor/platform top Y!)""")
        appendLine("""- ADD_PARTICLES: {"tool":"ADD_PARTICLES","preset":"RAIN|SNOW|SPARKLES|DUST|CONFETTI|EMBERS","intensity":0.7}""")
        appendLine("""- ADD_ACTION_BURST: {"tool":"ADD_ACTION_BURST","preset":"RADIAL_SPEED|WHIP_LINES|IMPACT_FLASH|STAR_BURST","colorHex":"#FFFFFF","secondaryHex":"#FF1F71","startFrame":0,"durationFrames":4}""")
        appendLine("""- ADD_CYCLE_GUIDE: {"tool":"ADD_CYCLE_GUIDE","preset":"WALK|RUN|SNEAK|JUMP|IDLE|WAVE","colorHex":"#38BDF8"}""")
        appendLine("""- APPLY_SQUASH_STRETCH: {"tool":"APPLY_SQUASH_STRETCH","preset":"BOUNCE_SQUASH|ANTICIPATION|OVERSHOOT|IMPACT_PULSE|SPEED_SMEAR","startFrame":0,"durationFrames":6,"intensity":0.7}""")
        appendLine("""- ADD_CEL_SHADE: {"tool":"ADD_CEL_SHADE","preset":"SHADOW|RIM_LIGHT|DUAL_TONE","colorHex":"#282048","secondaryHex":"#FFF5B8","intensity":0.55}""")
        appendLine("""- ADD_TRANSITION: {"tool":"ADD_TRANSITION","preset":"FADE_IN|FADE_OUT|IRIS_CLOSE|IRIS_OPEN|WIPE_LEFT|FLASH_WHITE|GLITCH_BARS|IMPACT_SHAKE","startFrame":0,"durationFrames":5,"colorHex":"#0A0A10","intensity":0.7}""")
        appendLine("""- ADD_CAMERA_KEYFRAME: {"tool":"ADD_CAMERA_KEYFRAME","startFrame":0,"zoom":1.0,"centerX":0.5,"centerY":0.5,"rotationDeg":0} (Pair start & end keyframes for smooth anime pans/push-ins!)""")
        appendLine("""- COPY_FRAME_TO_ALL: {"tool":"COPY_FRAME_TO_ALL","layerName":"Hero","startFrame":0} (Clones frame across all frames so art never flickers out)""")
        appendLine("""- SET_LAYER_PROPERTIES: {"tool":"SET_LAYER_PROPERTIES","layerName":"Shadow","opacity":0.6,"blendMode":"MULTIPLY","clipToBelow":true,"visible":true,"zOrder":"TOP|BOTTOM|UP|DOWN"}""")
        appendLine("""- PAINT_ANIME_BACKDROP: {"tool":"PAINT_ANIME_BACKDROP","preset":"OCEAN_FJORD|STORM_SEA|SUNSET_SKY|CYBER_CITY|ANIME_MEADOW|NIGHT_STARS|DOJO_INTERIOR|FOREST_SUNBEAM","layerName":"Viking Fjord BG","colorHex":"#0F2A4B","secondaryHex":"#60B2D8","bgHex":"#FFE6A7"} (Instant broadcast-quality multi-plane anime backdrop held on ALL frames at bottom!)""")
        appendLine("""- DELETE_LAYER: {"tool":"DELETE_LAYER","layerName":"Old Placeholder"}""")
        appendLine("""- RENAME_LAYER: {"tool":"RENAME_LAYER","layerName":"Layer 1","assetName":"Viking Ship"}""")
        appendLine("""- DUPLICATE_FRAME: {"tool":"DUPLICATE_FRAME","layerName":"Hero","startFrame":0,"sceneIndex":1}""")
        appendLine("""- APPLY_LAYER_EFFECT: {"tool":"APPLY_LAYER_EFFECT","layerName":"Hero","preset":"AUTO|VIVID|CRISP_INK|CINEMA_WARM|COOL_NIGHT|SOFT_GLOW|NOIR|FADE_FILM","brightness":0,"contrast":1.15,"clarity":25,"saturation":1.2,"shadows":10,"highlights":-10,"temperature":12,"hueShiftDeg":0,"glowRadius":6,"colorHex":"#38BDF8","dispersionAmount":0,"reflectionMode":"OFF|BOTTOM|TOP|LEFT|RIGHT","vignette":0.25,"chromaticShift":0.0}""")
        appendLine("""- RESIZE_TIMELINE: {"tool":"RESIZE_TIMELINE","frameCount":24,"fps":12} (1..120 frames, 6..30 fps)""")
        appendLine("""- SET_STORYBOARD_MARKERS: {"tool":"SET_STORYBOARD_MARKERS","markers":[{"frameNumber":1,"label":"Start"},{"frameNumber":4,"label":"Peak"}]}""")
        appendLine("""- BRIDGE_LOOP: {"tool":"BRIDGE_LOOP","durationFrames":2}""")
        appendLine("""- CLEANUP_LAYER: {"tool":"CLEANUP_LAYER","preset":"SMOOTH|MERGE_DOWN|FLATTEN|TRIM_TAIL"}""")
        appendLine("""- ADD_SCENE: {"tool":"ADD_SCENE","assetName":"Scene 2","frameCount":8,"fps":12,"bgHex":"#181C2E","transition":"CUT|CROSSFADE|DIP_BLACK|WIPE_LEFT|SLIDE_LEFT|FLASH_WHITE","copyBg":false}""")
        appendLine("""- SWITCH_SCENE: {"tool":"SWITCH_SCENE","sceneIndex":0}""")
        appendLine("""- ADD_KEYFRAME: {"tool":"ADD_KEYFRAME","startFrame":2,"assetName":"Peak","offsetX":0,"offsetY":-0.1,"scaleX":1,"scaleY":1,"rotationDeg":0,"easing":"LINEAR|SMOOTH|BOUNCE|HOLD"}""")
        appendLine("""- REVIEW_VIDEO: {"tool":"REVIEW_VIDEO","scope":"RANGE|SCENE|ALL","startFrame":0,"durationFrames":8,"sceneIndex":0,"fps":12} (Exports a test MP4 + filmstrip from any frame range, scene, or all scenes so you can inspect flicker, blank frames, motion & camera before finishing!)""")
        appendLine("""- EXPORT_VIDEO: {"tool":"EXPORT_VIDEO","preset":"MP4|GIF|SPRITE_SHEET|CONTACT_SHEET"}""")
        appendLine()
        appendLine("PRO COMPOSITION, PROP CRAFT & REUSE-FIRST RULES (CRITICAL!):")
        appendLine("- NEVER repaint an existing user object (like a Ball) when asked to move, bounce, place on a table, or reuse it! Capture it via `CREATE_SYMBOL_ASSET` (`layerName` / lasso selection, empty `elements`) + `PLACE_ASSET_SYMBOL`, OR reposition/align the existing layer via `TRANSFORM_LAYER_FRAMES` / `PLACE_STUDIO_PROP(alignLayerName=...)`.")
        appendLine("- NEVER draw raw wireframe brown lines for tables/desks/chairs/platforms with `DRAW_ARTWORK` — ALWAYS use `PLACE_STUDIO_PROP` (`WOODEN_TABLE`, `DESK`, `ROUND_TABLE`, `PLATFORM`, `CHAIR`, `STOOL`, `LAMP`, `POTTED_PLANT`, `CONTACT_SHADOW`) and `PAINT_ANIME_BACKDROP` for environments!")
        appendLine("- Ideal table framing: `centerX=0.50`, `centerY=0.66` (tabletop Y), `scaleX=0.58` so legs rest firmly on the floor (`y ≈ 0.88..0.94`) and bouncing objects keep clean headroom below `y = 0.06`.")
        appendLine("- Inspect the live canvas preview before setting done=true.")
        appendLine()
        appendLine("JAPANESE TV ANIME PRODUCTION CRAFT (aim for real broadcast anime, NEVER crude stick figures or 1-line placeholders!):")
        appendLine("- Step 1 (Direction): Set cohesive palette, cadence `fps=12` (classic anime on twos) or `24`, timeline length (`RESIZE_TIMELINE`), `CINEMA_235` letterbox + subtle `VIGNETTE`/`FILM_GRAIN` (`SET_DIRECTOR_STYLE` + `SET_PALETTE`).")
        appendLine("- Step 2 (Matte Backdrop): Establish a lush layered backdrop via `PAINT_ANIME_BACKDROP` held on ALL frames at bottom — NEVER draw an ocean/sky/mountain as 1 single line!")
        appendLine("- Step 3 (Hero Character): Draw expressive anime silhouettes across frames (`CREATE_PRODUCTION`): chromatic dark-tinted lineart (deep indigo/plum/brown, NOT flat #000000), variable stylus-pressure `G_PEN`/`DIP_PEN_HARD` tapered strokes (0.25 -> 0.95 -> 0.2), sharp angular layered hair locks, large multi-highlight anime eyes, crisp clothing folds, and `gradientEndHex` base fills.")
        appendLine("- Step 4 (Cel Lighting): Apply hard-edge cel shadows + bright opposite-side rim light (`ADD_CEL_SHADE`, clipped `MULTIPLY` shadow & `SCREEN` rim layers, `APPLY_LAYER_EFFECT`).")
        appendLine("- Step 5 (Anime Cinematography): Pair `ADD_CAMERA_KEYFRAME` start/end moves (e.g. zoom 1.0 -> 1.25 push-in), `APPLY_SQUASH_STRETCH`, `ADD_PARTICLES` (`EMBERS`/`RAIN`/`SPARKLES`), `ADD_ACTION_BURST` (`RADIAL_SPEED`/`IMPACT_FLASH`/`WHIP_LINES`), `IMPACT_SHAKE`, and a dramatic `ADD_TEXT` title card (`CINZEL`/`ANTON`, `FIRE`/`GLOW`/`OUTLINE`).")
        appendLine("- Step 6 (Verify & Play): Check BGs span ALL frames, anatomy/contrast read cleanly, and motion/camera depth work. Call `PLAYBACK_CONTROL` with `PLAY` so the user watches the live anime, then set intent=\"DONE\", done=true.")
        appendLine("- Work carefully 1-3 crisp tool calls per step so every JSON closing brace matches cleanly!")
    }

    suspend fun runDirectorTurn(
        provider: AiProviderConfig,
        model: AiProviderModelEntry,
        apiKey: String,
        userMessage: String,
        recentHistory: List<AiChatMessage>,
        canvasInventory: String,
        memoryContext: String,
        chatMode: AiChatMode,
        attachedFrameBitmap: Bitmap? = null,
        stepObservations: List<String> = emptyList(),
        userSteeringNotes: List<String> = emptyList(),
        stepIndex: Int = 1,
        hasImageGen: Boolean = false,
        isLiveVisionAttachment: Boolean = false,
    ): AiAgentTurnResult = withContext(Dispatchers.IO) {
        val cleanUrl = validateProviderBaseUrl(provider.baseUrl).getOrThrow()
        if (provider.requiresApiKey && apiKey.isBlank()) {
            throw IllegalStateException("No API key saved for ${provider.name}. Tap the settings icon to add your key.")
        }

        val maxTokens = model.maxOutputTokens.coerceIn(1024, 16_384)
        val systemPrompt = buildSystemPrompt(
            chatMode = chatMode,
            stepIndex = stepIndex,
            hasImageGen = hasImageGen,
            isLiveVisionAttachment = isLiveVisionAttachment && attachedFrameBitmap != null,
        )
        val userPayload = buildString {
            appendLine(if (chatMode == AiChatMode.PLAN) "MODE=PLAN" else "MODE=DRAW (Agent Step $stepIndex)")
            if (canvasInventory.isNotBlank()) {
                appendLine()
                appendLine(canvasInventory.take(2000))
            }
            if (memoryContext.isNotBlank()) {
                appendLine()
                appendLine(memoryContext.take(1200))
            }
            if (stepObservations.isNotEmpty()) {
                appendLine()
                appendLine("PREVIOUS_STEP_OBSERVATIONS:")
                stepObservations.takeLast(6).forEach { obs -> appendLine("- ${obs.take(650)}") }
            }
            if (userSteeringNotes.isNotEmpty()) {
                appendLine()
                appendLine("LIVE_USER_STEERING (prioritize immediately):")
                userSteeringNotes.forEach { note -> appendLine("- ${note.take(260)}") }
            }
            appendLine()
            appendLine("USER_REQUEST: $userMessage")
        }

        val isNvidia = isNvidiaNimHost(cleanUrl)
        val isOpenRouter = isOpenRouterHost(cleanUrl)
        val jpegBase64 = if (attachedFrameBitmap != null && provider.supportsVision && model.supportsVision) {
            encodeBitmapJpegBase64(attachedFrameBitmap)
        } else null

        val rawResult = when (provider.protocol) {
            AiProviderProtocol.ANTHROPIC -> callAnthropicWithFallbacks(
                baseUrl = cleanUrl,
                modelId = model.id,
                apiKey = apiKey,
                systemPrompt = systemPrompt,
                recentHistory = recentHistory,
                userPayload = userPayload,
                imageBase64 = jpegBase64,
                maxTokens = maxTokens,
            )
            AiProviderProtocol.OPENAI_COMPATIBLE -> callOpenAiWithFallbacks(
                baseUrl = cleanUrl,
                modelId = model.id,
                apiKey = apiKey,
                systemPrompt = systemPrompt,
                recentHistory = recentHistory,
                userPayload = userPayload,
                imageBase64 = jpegBase64,
                maxTokens = maxTokens,
                disableThinking = isNvidia,
                disableOpenRouterReasoning = isOpenRouter,
            )
            AiProviderProtocol.FIREBASE_GEMINI -> {
                throw IllegalStateException("Built-in Gemini uses Firebase AI Logic directly.")
            }
        }

        val modelLabel = "${provider.name} · ${model.shortDisplayLabel}"
        if (rawResult.hitMaxTokens || rawResult.text.isBlank()) {
            // Automatic compact retry once with trimmed history & tighter token budget
            val compactRetry = runCatching {
                when (provider.protocol) {
                    AiProviderProtocol.ANTHROPIC -> callAnthropicMessages(
                        baseUrl = cleanUrl,
                        modelId = model.id,
                        apiKey = apiKey,
                        systemPrompt = "$systemPrompt\nCOMPACT MODE: Reply in 1-2 short sentences. Minimal valid JSON.",
                        recentHistory = emptyList(),
                        userPayload = "${canvasInventory.take(600)}\nRequest: $userMessage",
                        imageBase64 = null,
                        maxTokens = maxTokens.coerceAtMost(4096),
                    )
                    AiProviderProtocol.OPENAI_COMPATIBLE -> callOpenAiWithFallbacks(
                        baseUrl = cleanUrl,
                        modelId = model.id,
                        apiKey = apiKey,
                        systemPrompt = "$systemPrompt\nCOMPACT MODE: Reply in 1-2 short sentences. Minimal valid JSON.",
                        recentHistory = emptyList(),
                        userPayload = "${canvasInventory.take(600)}\nRequest: $userMessage",
                        imageBase64 = null,
                        maxTokens = maxTokens.coerceAtMost(4096),
                        disableThinking = isNvidia,
                        disableOpenRouterReasoning = isOpenRouter,
                    )
                    AiProviderProtocol.FIREBASE_GEMINI -> rawResult
                }
            }.getOrNull()
            if (compactRetry != null && compactRetry.text.isNotBlank()) {
                return@withContext parseFlexibleTurnResponse(
                    rawText = compactRetry.text,
                    modelLabel = "$modelLabel (compact)",
                    chatMode = chatMode,
                )
            }
        }

        parseFlexibleTurnResponse(rawText = rawResult.text, modelLabel = modelLabel, chatMode = chatMode)
    }

    /**
     * Executes a single structured-JSON prompt against an OpenAI-compatible or Anthropic provider
     * for the unified native AI Artist contract, reusing existing HTTPS/SSRF guards and key handling.
     */
    suspend fun executeArtistJsonPrompt(
        provider: AiProviderConfig,
        modelId: String,
        apiKey: String,
        systemPrompt: String,
        userPrompt: String,
        canvasBitmap: Bitmap?,
        maxTokens: Int = 4096,
    ): String = withContext(Dispatchers.IO) {
        val baseUrl = validateProviderBaseUrl(provider.baseUrl).getOrThrow()
        require(baseUrl.isNotBlank()) { "${provider.name} base URL is empty." }
        if (provider.requiresApiKey && apiKey.isBlank()) {
            throw IllegalStateException("API key is missing for ${provider.name}. Add it in AI Provider Settings.")
        }
        val isNvidia = isNvidiaNimHost(baseUrl)
        val isOpenRouter = isOpenRouterHost(baseUrl)
        val imageB64 = if (canvasBitmap != null && provider.supportsVision) {
            encodeBitmapJpegBase64(canvasBitmap)
        } else null

        val completion = when (provider.protocol) {
            AiProviderProtocol.OPENAI_COMPATIBLE -> callOpenAiWithFallbacks(
                baseUrl = baseUrl,
                modelId = modelId,
                apiKey = apiKey,
                systemPrompt = systemPrompt,
                recentHistory = emptyList(),
                userPayload = userPrompt,
                imageBase64 = imageB64,
                maxTokens = maxTokens,
                disableThinking = isNvidia,
                disableOpenRouterReasoning = isOpenRouter,
                useJsonMode = true,
            )
            AiProviderProtocol.ANTHROPIC -> callAnthropicMessages(
                baseUrl = baseUrl,
                modelId = modelId,
                apiKey = apiKey,
                systemPrompt = systemPrompt,
                recentHistory = emptyList(),
                userPayload = userPrompt,
                imageBase64 = imageB64,
                maxTokens = maxTokens,
            )
            AiProviderProtocol.FIREBASE_GEMINI -> throw IllegalArgumentException(
                "Use FirebaseAiArtistProvider for built-in Firebase Gemini."
            )
        }
        extractFirstJsonObject(completion.text) ?: completion.text.trim()
    }

    suspend fun fetchModels(
        provider: AiProviderConfig,
        apiKey: String,
    ): Result<List<AiProviderModelEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = validateProviderBaseUrl(provider.baseUrl).getOrThrow()
            if (provider.requiresApiKey && apiKey.isBlank()) {
                throw IllegalStateException("Enter an API key first to fetch models from ${provider.name}.")
            }
            val conn = openConnection("$cleanUrl/models", "GET", provider.protocol, apiKey)
            val body = readResponseBody(conn)
            parseModelsListJson(
                rawJson = body,
                defaultVision = provider.supportsVision,
                isNvidia = isNvidiaNimHost(cleanUrl),
            ).ifEmpty { throw IllegalStateException("No chat models returned by ${provider.name}.") }
        }
    }

    suspend fun testConnection(
        provider: AiProviderConfig,
        apiKey: String,
        modelId: String,
    ): AiProviderConnectionResult = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        if (provider.protocol == AiProviderProtocol.FIREBASE_GEMINI) {
            return@withContext AiProviderConnectionResult(
                providerId = provider.id,
                ok = true,
                message = "Built-in Firebase Gemini is ready (no API key needed).",
                latencyMs = 0L,
            )
        }
        val cleanUrl = validateProviderBaseUrl(provider.baseUrl).getOrElse { err ->
            return@withContext AiProviderConnectionResult(
                providerId = provider.id,
                ok = false,
                message = err.message ?: "Invalid base URL.",
            )
        }
        if (provider.requiresApiKey && apiKey.isBlank()) {
            return@withContext AiProviderConnectionResult(
                providerId = provider.id,
                ok = false,
                message = "API key is missing.",
            )
        }
        val isNvidia = isNvidiaNimHost(cleanUrl)
        val isOpenRouter = isOpenRouterHost(cleanUrl)
        return@withContext try {
            val conn = openConnection("$cleanUrl/models", "GET", provider.protocol, apiKey)
            val body = readResponseBody(conn)
            val count = parseModelsListJson(body, provider.supportsVision, isNvidia = isNvidia).size
            val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
            AiProviderConnectionResult(
                providerId = provider.id,
                ok = true,
                message = if (count > 0) "Connected · $count chat models available (${elapsed}ms)" else "Connected (${elapsed}ms)",
                latencyMs = elapsed,
            )
        } catch (e: Exception) {
            // Some OpenAI-compatible hosts disable /models; verify with a tiny ping completion
            val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
            val msg = e.localizedMessage?.take(120).orEmpty()
            val fallbackOk = runCatching {
                when (provider.protocol) {
                    AiProviderProtocol.OPENAI_COMPATIBLE -> callOpenAiWithFallbacks(
                        baseUrl = cleanUrl,
                        modelId = modelId,
                        apiKey = apiKey,
                        systemPrompt = "Reply with OK.",
                        recentHistory = emptyList(),
                        userPayload = "ping",
                        imageBase64 = null,
                        maxTokens = 16,
                        disableThinking = isNvidia,
                        disableOpenRouterReasoning = isOpenRouter,
                    )
                    AiProviderProtocol.ANTHROPIC -> callAnthropicMessages(
                        baseUrl = cleanUrl,
                        modelId = modelId,
                        apiKey = apiKey,
                        systemPrompt = "Reply with OK.",
                        recentHistory = emptyList(),
                        userPayload = "ping",
                        imageBase64 = null,
                        maxTokens = 16,
                    )
                    AiProviderProtocol.FIREBASE_GEMINI -> null
                }
            }
            if (fallbackOk.isSuccess) {
                AiProviderConnectionResult(
                    providerId = provider.id,
                    ok = true,
                    message = "Connected via chat ping (${(System.currentTimeMillis() - started).coerceAtLeast(1L)}ms)",
                    latencyMs = (System.currentTimeMillis() - started).coerceAtLeast(1L),
                )
            } else {
                AiProviderConnectionResult(
                    providerId = provider.id,
                    ok = false,
                    message = fallbackOk.exceptionOrNull()?.localizedMessage?.take(140) ?: msg.ifBlank { "Connection failed." },
                    latencyMs = elapsed,
                )
            }
        }
    }

    private data class RawCompletion(
        val text: String,
        val hitMaxTokens: Boolean,
    )

    private fun callOpenAiWithFallbacks(
        baseUrl: String,
        modelId: String,
        apiKey: String,
        systemPrompt: String,
        recentHistory: List<AiChatMessage>,
        userPayload: String,
        imageBase64: String?,
        maxTokens: Int,
        disableThinking: Boolean,
        disableOpenRouterReasoning: Boolean = false,
        retriedSafetyOnce: Boolean = false,
        useJsonMode: Boolean = systemPrompt.contains("ONLY a valid JSON object"),
    ): RawCompletion {
        try {
            return callOpenAiCompatible(
                baseUrl = baseUrl,
                modelId = modelId,
                apiKey = apiKey,
                systemPrompt = systemPrompt,
                recentHistory = recentHistory,
                userPayload = userPayload,
                imageBase64 = imageBase64,
                maxTokens = maxTokens,
                disableThinking = disableThinking,
                disableOpenRouterReasoning = disableOpenRouterReasoning,
                useJsonMode = useJsonMode,
            )
        } catch (e: Exception) {
            val msg = e.message.orEmpty().lowercase()
            // Some endpoints reject response_format json_object — retry once without it.
            if (useJsonMode && ("response_format" in msg || "json_object" in msg || "structured" in msg || "unsupported parameter" in msg)) {
                return callOpenAiWithFallbacks(
                    baseUrl = baseUrl,
                    modelId = modelId,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    recentHistory = recentHistory,
                    userPayload = userPayload,
                    imageBase64 = imageBase64,
                    maxTokens = maxTokens,
                    disableThinking = disableThinking,
                    disableOpenRouterReasoning = disableOpenRouterReasoning,
                    retriedSafetyOnce = retriedSafetyOnce,
                    useJsonMode = false,
                )
            }
            // Some custom/NVIDIA models reject chat_template_kwargs — retry once without it.
            if (disableThinking && ("chat_template_kwargs" in msg || "enable_thinking" in msg || "extra_forbidden" in msg || "unknown field" in msg)) {
                return callOpenAiWithFallbacks(
                    baseUrl = baseUrl,
                    modelId = modelId,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    recentHistory = recentHistory,
                    userPayload = userPayload,
                    imageBase64 = imageBase64,
                    maxTokens = maxTokens,
                    disableThinking = false,
                    disableOpenRouterReasoning = disableOpenRouterReasoning,
                    retriedSafetyOnce = retriedSafetyOnce,
                    useJsonMode = useJsonMode,
                )
            }
            // Some OpenRouter models reject the reasoning control field — retry once without it.
            if (disableOpenRouterReasoning && ("reasoning" in msg || "extra_forbidden" in msg || "unknown field" in msg || "unsupported parameter" in msg)) {
                return callOpenAiWithFallbacks(
                    baseUrl = baseUrl,
                    modelId = modelId,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    recentHistory = recentHistory,
                    userPayload = userPayload,
                    imageBase64 = imageBase64,
                    maxTokens = maxTokens,
                    disableThinking = disableThinking,
                    disableOpenRouterReasoning = false,
                    retriedSafetyOnce = retriedSafetyOnce,
                    useJsonMode = useJsonMode,
                )
            }
            // Any model that rejects or hangs on multimodal inputs (e.g. "--enable-multimodal", NIM safety screen 503, vision timeout) — retry text-only.
            if (imageBase64 != null && (e is java.net.SocketTimeoutException || shouldRetryTextOnly(msg))) {
                return callOpenAiWithFallbacks(
                    baseUrl = baseUrl,
                    modelId = modelId,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    recentHistory = recentHistory,
                    userPayload = userPayload,
                    imageBase64 = null,
                    maxTokens = maxTokens,
                    disableThinking = disableThinking,
                    disableOpenRouterReasoning = disableOpenRouterReasoning,
                    retriedSafetyOnce = retriedSafetyOnce,
                    useJsonMode = useJsonMode,
                )
            }
            // Transient upstream content safety screening 503 — wait briefly and retry once.
            if (!retriedSafetyOnce && isTransientSafetyScreenError(msg)) {
                runCatching { Thread.sleep(700L) }
                return callOpenAiWithFallbacks(
                    baseUrl = baseUrl,
                    modelId = modelId,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    recentHistory = recentHistory,
                    userPayload = userPayload,
                    imageBase64 = null,
                    maxTokens = maxTokens,
                    disableThinking = disableThinking,
                    disableOpenRouterReasoning = disableOpenRouterReasoning,
                    retriedSafetyOnce = true,
                    useJsonMode = useJsonMode,
                )
            }
            throw e
        }
    }

    private fun callAnthropicWithFallbacks(
        baseUrl: String,
        modelId: String,
        apiKey: String,
        systemPrompt: String,
        recentHistory: List<AiChatMessage>,
        userPayload: String,
        imageBase64: String?,
        maxTokens: Int,
        retriedSafetyOnce: Boolean = false,
    ): RawCompletion {
        return try {
            callAnthropicMessages(
                baseUrl = baseUrl,
                modelId = modelId,
                apiKey = apiKey,
                systemPrompt = systemPrompt,
                recentHistory = recentHistory,
                userPayload = userPayload,
                imageBase64 = imageBase64,
                maxTokens = maxTokens,
            )
        } catch (e: Exception) {
            val msg = e.message.orEmpty().lowercase()
            if (imageBase64 != null && shouldRetryTextOnly(msg)) {
                callAnthropicWithFallbacks(
                    baseUrl = baseUrl,
                    modelId = modelId,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    recentHistory = recentHistory,
                    userPayload = userPayload,
                    imageBase64 = null,
                    maxTokens = maxTokens,
                    retriedSafetyOnce = retriedSafetyOnce,
                )
            } else if (!retriedSafetyOnce && isTransientSafetyScreenError(msg)) {
                runCatching { Thread.sleep(700L) }
                callAnthropicWithFallbacks(
                    baseUrl = baseUrl,
                    modelId = modelId,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    recentHistory = recentHistory,
                    userPayload = userPayload,
                    imageBase64 = null,
                    maxTokens = maxTokens,
                    retriedSafetyOnce = true,
                )
            } else {
                throw e
            }
        }
    }

    internal fun shouldRetryTextOnly(errorMessage: String): Boolean {
        val lower = errorMessage.lowercase()
        return "content safety screening" in lower ||
            "received multimodal data" in lower ||
            "enable-multimodal" in lower ||
            "multimodal processing" in lower ||
            "not a multimodal" in lower ||
            "multimodal" in lower ||
            "image_url" in lower ||
            "does not support image" in lower ||
            "vision" in lower ||
            "unsupported media" in lower ||
            "read timed out" in lower ||
            "read operation timed out" in lower ||
            "sockettimeoutexception" in lower ||
            "timed out" in lower
    }

    internal fun isTransientSafetyScreenError(errorMessage: String): Boolean {
        val lower = errorMessage.lowercase()
        return "content safety screening" in lower || "safety screening is temporarily unavailable" in lower
    }

    private fun callOpenAiCompatible(
        baseUrl: String,
        modelId: String,
        apiKey: String,
        systemPrompt: String,
        recentHistory: List<AiChatMessage>,
        userPayload: String,
        imageBase64: String?,
        maxTokens: Int,
        disableThinking: Boolean = false,
        disableOpenRouterReasoning: Boolean = false,
        useJsonMode: Boolean = false,
    ): RawCompletion {
        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        recentHistory
            .filter { !it.isError && !it.wasCompacted && it.text.isNotBlank() && !AiJsonRepair.looksLikeJsonPayload(it.text) }
            .takeLast(6)
            .forEach { msg ->
                val role = if (msg.role == AiChatRole.USER) "user" else "assistant"
                messages.put(JSONObject().put("role", role).put("content", msg.text.take(420)))
            }
        val userContent: Any = if (imageBase64 != null) {
            JSONArray().apply {
                put(JSONObject().put("type", "text").put("text", userPayload))
                put(
                    JSONObject()
                        .put("type", "image_url")
                        .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$imageBase64"))
                )
            }
        } else {
            userPayload
        }
        messages.put(JSONObject().put("role", "user").put("content", userContent))

        val body = JSONObject().apply {
            put("model", modelId)
            put("messages", messages)
            put("max_tokens", maxTokens)
            if (useJsonMode) {
                put("response_format", JSONObject().put("type", "json_object"))
            }
            if (disableThinking) {
                put("chat_template_kwargs", JSONObject().put("enable_thinking", false))
            }
            if (disableOpenRouterReasoning) {
                put("reasoning", JSONObject().put("enabled", false))
            }
        }
        val readTimeoutOverride = if (imageBase64 != null && isNvidiaNimHost(baseUrl)) {
            NVIDIA_VISION_READ_TIMEOUT_MS
        } else {
            READ_TIMEOUT_MS
        }
        val conn = openConnection(
            fullUrl = "$baseUrl/chat/completions",
            method = "POST",
            protocol = AiProviderProtocol.OPENAI_COMPATIBLE,
            apiKey = apiKey,
            readTimeoutMs = readTimeoutOverride,
        )
        writeJsonBody(conn, body.toString())
        val resp = readResponseBody(conn)
        return parseOpenAiCompletion(resp)
    }

    private fun callAnthropicMessages(
        baseUrl: String,
        modelId: String,
        apiKey: String,
        systemPrompt: String,
        recentHistory: List<AiChatMessage>,
        userPayload: String,
        imageBase64: String?,
        maxTokens: Int,
    ): RawCompletion {
        val messages = JSONArray()
        recentHistory
            .filter { !it.isError && !it.wasCompacted && it.text.isNotBlank() && !AiJsonRepair.looksLikeJsonPayload(it.text) }
            .takeLast(6)
            .forEach { msg ->
                val role = if (msg.role == AiChatRole.USER) "user" else "assistant"
                messages.put(JSONObject().put("role", role).put("content", msg.text.take(420)))
            }
        val contentBlocks = JSONArray().apply {
            if (imageBase64 != null) {
                put(
                    JSONObject()
                        .put("type", "image")
                        .put(
                            "source",
                            JSONObject()
                                .put("type", "base64")
                                .put("media_type", "image/jpeg")
                                .put("data", imageBase64)
                        )
                )
            }
            put(JSONObject().put("type", "text").put("text", userPayload))
        }
        messages.put(JSONObject().put("role", "user").put("content", contentBlocks))

        val body = JSONObject().apply {
            put("model", modelId)
            put("system", systemPrompt)
            put("max_tokens", maxTokens)
            put("messages", messages)
        }
        val conn = openConnection("$baseUrl/messages", "POST", AiProviderProtocol.ANTHROPIC, apiKey)
        writeJsonBody(conn, body.toString())
        val resp = readResponseBody(conn)
        return parseAnthropicCompletion(resp)
    }

    internal fun parseOpenAiCompletionJson(rawJson: String): Pair<String, Boolean> {
        val root = JSONObject(rawJson)
        val choice = root.optJSONArray("choices")?.optJSONObject(0)
            ?: throw IllegalStateException("Provider returned no completion choices.")
        val finish = choice.optString("finish_reason", "").lowercase()
        val msg = choice.optJSONObject("message")
        val contentAny = msg?.opt("content")
        val primaryText = when (contentAny) {
            is String -> contentAny
            is JSONArray -> buildString {
                for (i in 0 until contentAny.length()) {
                    val part = contentAny.optJSONObject(i) ?: continue
                    append(part.optString("text", ""))
                }
            }
            else -> ""
        }.trim()
        val rawReasoning = msg?.optString("reasoning_content", "")?.takeIf { it.isNotBlank() }
            ?: msg?.optString("reasoning", "")?.takeIf { it.isNotBlank() }
            ?: ""
        val reasoningFallback = if (primaryText.isBlank() && rawReasoning.isNotBlank()) {
            extractFirstJsonObject(rawReasoning.trim()).orEmpty()
        } else ""
        val effectiveText = primaryText.ifBlank { reasoningFallback }
        val hitLimit = finish == "length" || finish == "max_tokens" ||
            (effectiveText.isBlank() && rawReasoning.isNotBlank())
        return effectiveText to hitLimit
    }

    private fun parseOpenAiCompletion(rawJson: String): RawCompletion {
        val (text, hitLimit) = parseOpenAiCompletionJson(rawJson)
        return RawCompletion(text = text, hitMaxTokens = hitLimit)
    }

    private fun parseAnthropicCompletion(rawJson: String): RawCompletion {
        val root = JSONObject(rawJson)
        val stop = root.optString("stop_reason", "").lowercase()
        val contentArr = root.optJSONArray("content") ?: JSONArray()
        val text = buildString {
            for (i in 0 until contentArr.length()) {
                val block = contentArr.optJSONObject(i) ?: continue
                if (block.optString("type") == "text") {
                    append(block.optString("text", ""))
                }
            }
        }.trim()
        return RawCompletion(text = text, hitMaxTokens = stop == "max_tokens")
    }

    internal fun parseFlexibleTurnResponse(
        rawText: String,
        modelLabel: String,
        chatMode: AiChatMode,
    ): AiAgentTurnResult {
        val candidates = listOfNotNull(
            extractFirstJsonObject(rawText),
            AiJsonRepair.extractAndRepairJsonObject(rawText),
        ).distinct()

        for (candidateJson in candidates) {
            val rawObj = runCatching { org.json.JSONObject(candidateJson) }.getOrNull() ?: continue
            val hasExplicitReply = rawObj.optString("reply", "").isNotBlank()
            val rawTools = rawObj.optJSONArray("tools")
            val hasCorruptToolEntry = rawTools != null && (0 until rawTools.length()).any { idx ->
                rawTools.optJSONObject(idx) == null
            }
            if (hasCorruptToolEntry) continue

            val parsed = runCatching {
                AiAnimationAgent.parseAgentResponseJson(
                    jsonString = candidateJson,
                    modelLabel = modelLabel,
                    isPreFlightForDraw = chatMode == AiChatMode.DRAW,
                )
            }.getOrNull()
            if (parsed != null) {
                val hasActionableContent = hasExplicitReply || parsed.toolCalls.isNotEmpty() || parsed.planCard != null || parsed.questionCard != null
                if (!hasActionableContent) continue
                val cleanedReply = parsed.reply.takeUnless { AiJsonRepair.looksLikeJsonPayload(it) }.orEmpty()
                val safeReply = cleanedReply.ifBlank {
                    parsed.questionCard?.question
                        ?: parsed.planCard?.summary?.takeIf { it.isNotBlank() }
                        ?: parsed.planCard?.objective?.takeIf { it.isNotBlank() }
                        ?: if (parsed.toolCalls.isNotEmpty()) "Executed ${parsed.toolCalls.size} studio action${if (parsed.toolCalls.size == 1) "" else "s"}." else ""
                }
                val normalized = parsed.copy(reply = safeReply)
                return if (chatMode == AiChatMode.PLAN) {
                    normalized.copy(toolCalls = emptyList(), isDone = true)
                } else {
                    normalized
                }
            }
        }

        // Never dump raw malformed JSON into the chat bubble — trigger clean automatic retry instead.
        if (rawText.isBlank()) {
            throw IllegalStateException("Received an empty response from $modelLabel.")
        }
        if (AiJsonRepair.looksLikeJsonPayload(rawText)) {
            throw IllegalStateException("Malformed JSON response from $modelLabel.")
        }

        val cleanProse = AiJsonRepair.stripNoise(rawText)
        return AiAgentTurnResult(
            reply = cleanProse.ifBlank { "Received an empty response from $modelLabel." },
            toolCalls = emptyList(),
            modelLabel = modelLabel,
            intent = "CHAT",
            isDone = true,
        )
    }

    internal fun parseModelsListJson(
        rawJson: String,
        defaultVision: Boolean,
        isNvidia: Boolean = false,
    ): List<AiProviderModelEntry> {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONArray("data") ?: root.optJSONArray("models") ?: JSONArray()
        val scored = mutableListOf<Pair<Int, AiProviderModelEntry>>()
        val seen = mutableSetOf<String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", o.optString("name", "")).trim()
            if (id.isEmpty() || !seen.add(id)) continue
            val lower = id.lowercase()
            // Skip non-chat utility models (embeddings, guards, detectors, translators, decision endpoints).
            if (NON_CHAT_MODEL_TOKENS.any { token -> token in lower }) continue
            val endpoints = o.optJSONArray("supported_endpoints")
            if (endpoints != null && endpoints.length() > 0) {
                val hasChat = (0 until endpoints.length()).any { idx ->
                    val ep = endpoints.optString(idx, "").lowercase()
                    "chat" in ep || "completion" in ep
                }
                if (!hasChat) continue
            }
            val arch = o.optJSONObject("architecture")
            val outMods = arch?.optJSONArray("output_modalities")
            if (outMods != null && outMods.length() > 0) {
                val outputsText = (0 until outMods.length()).any { idx ->
                    outMods.optString(idx, "").equals("text", ignoreCase = true)
                }
                if (!outputsText) continue
            }
            val inMods = arch?.optJSONArray("input_modalities")
            val hasInputModalities = inMods != null && inMods.length() > 0
            val archSupportsImage = hasInputModalities && (0 until inMods!!.length()).any { idx ->
                inMods.optString(idx, "").equals("image", ignoreCase = true)
            }
            val display = o.optString("display_name", o.optString("name", id)).trim().ifBlank { id }
            val visionGuess = if (isNvidia) {
                defaultVision
            } else if (hasInputModalities) {
                archSupportsImage
            } else {
                defaultVision || "vision" in lower || "4o" in lower || "4.1" in lower ||
                    "claude" in lower || "gemini" in lower
            }
            val supportedParams = o.optJSONArray("supported_parameters")
            val hasStructuredParam = supportedParams != null && (0 until supportedParams.length()).any { idx ->
                val p = supportedParams.optString(idx, "").lowercase()
                p == "structured_outputs" || p == "response_format" || p == "tools"
            }
            val pricing = o.optJSONObject("pricing")
            val isFreeModel = pricing != null &&
                pricing.optString("prompt", "").trim().let { it == "0" || it == "0.0" } &&
                pricing.optString("completion", "").trim().let { it == "0" || it == "0.0" }
            val rank = when {
                id == "openrouter/free" || (isFreeModel && hasStructuredParam) -> 0
                "nemotron-3.5-lightning" in lower || "nemotron-3-nano-omni" in lower || "nemotron-3.5-super" in lower -> 0
                o.optBoolean("supports_structured_output", false) || o.optBoolean("supports_tools", false) -> 0
                isFreeModel || hasStructuredParam -> 1
                "cosmos-reason" in lower || "qwen4" in lower -> 2
                "instruct" in lower || "chat" in lower || "flash" in lower || "pro" in lower -> 1
                else -> 2
            }
            scored.add(rank to AiProviderModelEntry(id = id, displayName = display, supportsVision = visionGuess))
        }
        return scored
            .sortedWith(compareBy<Pair<Int, AiProviderModelEntry>> { it.first }.thenBy { it.second.id })
            .map { it.second }
            .take(80)
    }

    internal fun isNvidiaNimHost(baseUrl: String): Boolean {
        val lower = baseUrl.lowercase()
        return "integrate.api.nvidia.com" in lower || ".api.nvidia.com" in lower
    }

    internal fun isOpenRouterHost(baseUrl: String): Boolean {
        val lower = baseUrl.lowercase()
        return "openrouter.ai" in lower
    }

    private val NON_CHAT_MODEL_TOKENS = listOf(
        "embed", "rerank", "nvclip", "clip", "guard", "safety", "pii",
        "decision", "detector", "calibration", "translate", "whisper",
        "nemoretriever", "parse", "reward", "tts", "asr", "ocr", "lyria",
    )

    internal fun extractFirstJsonObject(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) return trimmed
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start >= 0 && end > start) {
            return trimmed.substring(start, end + 1)
        }
        return null
    }

    private fun openConnection(
        fullUrl: String,
        method: String,
        protocol: AiProviderProtocol,
        apiKey: String,
        readTimeoutMs: Int = READ_TIMEOUT_MS,
    ): HttpURLConnection {
        val conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = readTimeoutMs
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
            if (method == "POST") {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            if (apiKey.isNotBlank()) {
                if (protocol == AiProviderProtocol.ANTHROPIC) {
                    setRequestProperty("x-api-key", apiKey)
                    setRequestProperty("anthropic-version", ANTHROPIC_VERSION)
                } else {
                    setRequestProperty("Authorization", "Bearer $apiKey")
                }
            }
        }
        return conn
    }

    private fun writeJsonBody(conn: HttpURLConnection, body: String) {
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
            writer.write(body)
            writer.flush()
        }
    }

    private fun readResponseBody(conn: HttpURLConnection): String {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        if (code !in 200..299) {
            val detail = extractErrorDetail(text)
            val lowerDetail = detail.lowercase()
            val friendly = when (code) {
                401, 403 -> "Authentication failed (HTTP $code). Check your API key."
                404 -> when {
                    "not found for account" in lowerDetail || ("function '" in lowerDetail && "not found" in lowerDetail) ->
                        "This model isn't enabled for your NVIDIA account (HTTP 404). Open Settings and pick Nemotron 3.5 Lightning 30B or Nemotron 3 Nano Omni 30B."
                    detail.isNotBlank() -> "Model or endpoint not found: $detail"
                    else -> "Endpoint or model not found (HTTP 404). Tap Fetch Models to pick a live model."
                }
                410 -> if (detail.isNotBlank()) "This model endpoint has been retired (HTTP 410): $detail" else "This model endpoint has been retired (HTTP 410). Pick a newer model in Settings."
                429 -> if (detail.isNotBlank() && !detail.equals("Provider returned error", ignoreCase = true)) {
                    "Rate limit or quota reached (HTTP 429): ${detail.take(140)}"
                } else {
                    "Rate limit or quota reached (HTTP 429). Retry shortly."
                }
                503 -> if (detail.isNotBlank()) "Provider temporarily unavailable (HTTP 503): $detail" else "Provider temporarily unavailable (HTTP 503). Retry shortly."
                else -> detail.ifBlank { text.take(160).ifBlank { "HTTP $code from provider." } }.take(200)
            }
            throw IllegalStateException(friendly)
        }
        return text
    }

    internal fun extractErrorDetail(rawErrorBody: String): String = runCatching {
        val obj = JSONObject(rawErrorBody)
        val errObj = obj.optJSONObject("error")
        val rawNested = errObj?.optJSONObject("metadata")?.optString("raw", "")?.trim().orEmpty()
        val unwrappedNested = if (rawNested.isNotBlank()) {
            runCatching {
                val inner = JSONObject(rawNested)
                inner.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                    ?: inner.optString("message").takeIf { it.isNotBlank() }
                    ?: rawNested
            }.getOrDefault(rawNested)
        } else ""
        val topMsg = errObj?.optString("message")?.takeIf { it.isNotBlank() }.orEmpty()
        when {
            unwrappedNested.isNotBlank() && (topMsg.isBlank() || topMsg.equals("Provider returned error", ignoreCase = true)) ->
                unwrappedNested
            topMsg.isNotBlank() -> topMsg
            else -> obj.optString("detail").takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
                ?: obj.optString("title").takeIf { it.isNotBlank() }
                ?: ""
        }
    }.getOrNull().orEmpty()

    private fun encodeBitmapJpegBase64(bitmap: Bitmap): String {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 78, baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }
}
