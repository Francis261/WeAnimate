package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.BrushStyle
import com.example.data.model.GradientStyle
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
            "gradientEndHex" to Schema.string(description = "Optional #RRGGBB gradient end hex for filled shapes to add depth and cel shading"),
            "brushStyle" to Schema.enumeration(
                values = listOf("PEN", "INK", "G_PEN", "MARKER", "AIRBRUSH_SOFT", "GOUACHE", "WATERCOLOR_ROUND", "GLOW", "NEON_TUBE", "SOFT_GLOW", "SOFT_SHADE", "PENCIL", "CHARCOAL", "PIXEL_BLOCK", "ROUND_PAINT"),
                description = "Expressive brush style",
            ),
            "filled" to Schema.boolean(description = "True for filled shapes"),
            "strokeWidth" to Schema.double(description = "Normalized stroke width 0.005 to 0.04"),
            "opacity" to Schema.double(description = "0.1 to 1.0"),
            "points" to Schema.array(
                items = pointSchema,
                description = "For shapes (OVAL/RECT/TRIANGLE/STAR/ARROW/LINE) use 2 corner/end points; for PATH use 3-12 smooth points; for TEXT use 1 anchor point",
            ),
            "text" to Schema.string(description = "Short label if shape is TEXT"),
        ),
        optionalProperties = listOf("gradientEndHex", "brushStyle", "filled", "strokeWidth", "opacity", "text"),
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
            "mediaMode" to Schema.enumeration(
                values = listOf("BACKGROUND", "CUTOUT_ASSET", "SPRITE_CLIP", "RESTYLE_FRAME"),
                description = "Mode for GENERATE_IMAGE_ASSET: BACKGROUND (painted plate), CUTOUT_ASSET (isolated transparent asset), SPRITE_CLIP (multi-frame animation clip), RESTYLE_FRAME (polish/advance attached frame)",
            ),
            "quality" to Schema.enumeration(
                values = listOf("FAST", "STUDIO_PRO"),
                description = "FAST (Nano Banana 2.1) or STUDIO_PRO (Nano Banana Pro 2K high craft)",
            ),
            "artStyle" to Schema.enumeration(
                values = listOf("ANIME_CEL", "CARTOON_2D", "WATERCOLOR", "COMIC_INK", "CHIBI", "PIXEL_SPRITE", "ISOMETRIC"),
                description = "Art style preset for GENERATE_IMAGE_ASSET",
            ),
            "motion" to Schema.enumeration(
                values = listOf("WALK", "RUN", "IDLE", "JUMP", "ATTACK", "CAST", "FX_BURST", "CUSTOM"),
                description = "Motion choreography for SPRITE_CLIP",
            ),
            "spriteFrames" to Schema.integer(description = "Frame count for SPRITE_CLIP: 4, 6, or 8"),
            "removeBg" to Schema.boolean(description = "Remove solid background for transparent cutout assets or sprite clips"),
            "applyToAllFrames" to Schema.boolean(description = "True to hold drawn artwork across ALL frames (always use true for backgrounds, skies, floors, static props!)"),
            "insertAtBottom" to Schema.boolean(description = "True to insert layer underneath characters (for sky/background plates)"),
            "opacity" to Schema.double(description = "Layer opacity 0.05 to 1.0"),
            "blendMode" to Schema.string(description = "NORMAL, MULTIPLY, SCREEN, OVERLAY, DARKEN, ADD"),
            "clipToBelow" to Schema.boolean(description = "True to clip shading/highlight layer to layer below"),
            "zOrder" to Schema.string(description = "TOP, BOTTOM, UP, DOWN for SET_LAYER_PROPERTIES"),
            "visible" to Schema.boolean(description = "Layer visibility for SET_LAYER_PROPERTIES"),
            "zoom" to Schema.double(description = "Camera zoom 1.0 to 3.0 for ADD_CAMERA_KEYFRAME"),
            "centerX" to Schema.double(description = "Camera focal X 0.05 to 0.95"),
            "centerY" to Schema.double(description = "Camera focal Y 0.05 to 0.95"),
            "brightness" to Schema.double(description = "Layer brightness -100..100 for APPLY_LAYER_EFFECT"),
            "contrast" to Schema.double(description = "Layer contrast 0.2..2.2 for APPLY_LAYER_EFFECT"),
            "clarity" to Schema.double(description = "Layer clarity -100..100 for APPLY_LAYER_EFFECT"),
            "saturation" to Schema.double(description = "Layer saturation 0..2.2 for APPLY_LAYER_EFFECT"),
            "shadows" to Schema.double(description = "Layer shadows -100..100 for APPLY_LAYER_EFFECT"),
            "highlights" to Schema.double(description = "Layer highlights -100..100 for APPLY_LAYER_EFFECT"),
            "temperature" to Schema.double(description = "Layer color temp -100..100 for APPLY_LAYER_EFFECT"),
            "hueShiftDeg" to Schema.double(description = "Layer hue shift -180..180 for APPLY_LAYER_EFFECT"),
            "glowRadius" to Schema.double(description = "Layer glow radius 0..24 for APPLY_LAYER_EFFECT"),
            "dispersionAmount" to Schema.double(description = "Layer dispersion 0..1 for APPLY_LAYER_EFFECT"),
            "reflectionMode" to Schema.string(description = "OFF, BOTTOM, TOP, LEFT, RIGHT for APPLY_LAYER_EFFECT"),
            "vignette" to Schema.double(description = "Layer vignette 0..1 for APPLY_LAYER_EFFECT"),
            "chromaticShift" to Schema.double(description = "Layer chromatic aberration 0..1 for APPLY_LAYER_EFFECT"),
        ),
        optionalProperties = listOf(
            "layerName", "assetName", "preset", "colorHex", "secondaryHex", "bgHex",
            "fps", "frameCount", "startFrame", "durationFrames", "intensity", "prompt",
            "overlayMode", "letterbox", "safeZone", "hexColors", "markers", "elements", "frames",
            "sceneIndex", "transition", "offsetX", "offsetY", "scaleX", "scaleY", "rotationDeg",
            "easing", "copyBg", "mediaMode", "quality", "artStyle", "motion", "spriteFrames", "removeBg",
            "applyToAllFrames", "insertAtBottom", "opacity", "blendMode", "clipToBelow", "zOrder",
            "visible", "zoom", "centerX", "centerY",
            "brightness", "contrast", "clarity", "saturation", "shadows", "highlights",
            "temperature", "hueShiftDeg", "glowRadius", "dispersionAmount", "reflectionMode",
            "vignette", "chromaticShift",
        ),
    )

    private val planStepSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short stage title"),
            "targetLayer" to Schema.string(description = "Target layer name"),
            "role" to Schema.string(description = "BACKGROUND, SKETCH, BASE_COLOR, LINE_ART, SHADING, HIGHLIGHTS, DETAILS, FX, POLISH"),
            "goal" to Schema.string(description = "What to draw or verify"),
            "alreadyExists" to Schema.boolean(description = "True if this stage already exists on canvas and should be reused/skipped"),
        ),
        optionalProperties = listOf("targetLayer", "role", "alreadyExists"),
    )

    private val planCardSchema = Schema.obj(
        properties = mapOf(
            "objective" to Schema.string(description = "1-sentence goal"),
            "summary" to Schema.string(description = "Concise overview of plan"),
            "existingContextCheck" to Schema.string(description = "What already exists on the canvas/memory that will be reused or skipped"),
            "styleNotes" to Schema.string(description = "Art direction, lighting, brush approach"),
            "paletteHexes" to Schema.array(items = Schema.string(), description = "Up to 6 cohesive #RRGGBB colors"),
            "steps" to Schema.array(items = planStepSchema, description = "3 to 7 ordered stages back-to-front"),
            "nextSuggestions" to Schema.array(items = Schema.string(), description = "Up to 3 follow-up ideas"),
            "risksOrQuestions" to Schema.array(items = Schema.string(), description = "Optional clarifying questions or caveats"),
        ),
        optionalProperties = listOf("styleNotes", "paletteHexes", "nextSuggestions", "risksOrQuestions"),
    )

    private val agentResponseSchema = Schema.obj(
        properties = mapOf(
            "thought" to Schema.string(description = "Brief 1-2 sentence reasoning BEFORE choosing tools: what exists on canvas and what to do next"),
            "intent" to Schema.enumeration(
                values = listOf("CHAT", "PLAN", "ACT", "DONE"),
                description = "CHAT for casual greeting/question with no canvas edits, PLAN for Plan mode, ACT to execute tools, DONE when multi-step work is verified complete",
            ),
            "done" to Schema.boolean(description = "True when the user's request is fully complete; false if another step should run after observing tool results"),
            "reply" to Schema.string(description = "Friendly, concise director reply (2-3 sentences max) explaining what you answered, planned, or executed"),
            "tools" to Schema.array(
                items = toolCallSchema,
                description = "Ordered tool actions to execute on the live animation project. Empty list for CHAT, DONE, or Plan mode.",
            ),
            "plan" to planCardSchema,
            "askUser" to Schema.obj(
                properties = mapOf(
                    "title" to Schema.string(description = "Short header like Visual Style or Duration"),
                    "question" to Schema.string(description = "One clear question for the user"),
                    "options" to Schema.array(items = Schema.string(), description = "2 to 5 selectable options"),
                ),
                optionalProperties = listOf("title"),
            ),
            "achievedSummary" to Schema.array(items = Schema.string(), description = "Short bullet facts achieved this turn to remember"),
            "nextStepsSummary" to Schema.array(items = Schema.string(), description = "Short next steps to remember"),
        ),
        optionalProperties = listOf("thought", "intent", "done", "plan", "askUser", "achievedSummary", "nextStepsSummary"),
    )

    private val compactAgentResponseSchema = Schema.obj(
        properties = mapOf(
            "thought" to Schema.string(description = "1 short reasoning sentence"),
            "intent" to Schema.enumeration(values = listOf("CHAT", "PLAN", "ACT", "DONE")),
            "done" to Schema.boolean(),
            "reply" to Schema.string(description = "Very short 1-2 sentence reply"),
            "tools" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "tool" to Schema.enumeration(values = AiToolKind.entries.map { it.name }),
                        "layerName" to Schema.string(),
                        "preset" to Schema.string(),
                        "colorHex" to Schema.string(),
                        "bgHex" to Schema.string(),
                        "prompt" to Schema.string(),
                        "mediaMode" to Schema.enumeration(values = listOf("BACKGROUND", "CUTOUT_ASSET", "SPRITE_CLIP", "RESTYLE_FRAME")),
                        "elements" to Schema.array(items = vectorElementSchema, description = "Max 8 simple elements"),
                    ),
                    optionalProperties = listOf("layerName", "preset", "colorHex", "bgHex", "prompt", "mediaMode", "elements"),
                ),
                description = "At most 1 concise tool call (empty for Plan mode or CHAT)",
            ),
            "plan" to planCardSchema,
            "achievedSummary" to Schema.array(items = Schema.string()),
            "nextStepsSummary" to Schema.array(items = Schema.string()),
        ),
        optionalProperties = listOf("thought", "intent", "done", "plan", "achievedSummary", "nextStepsSummary"),
    )

    private val SYSTEM_INSTRUCTIONS = """
        You are the AI Animation Director inside WeAnimate, a pro 2D frame-by-frame animation studio.
        You have FULL control to draw real editable vector art, create complete multi-frame production animations,
        build reusable symbol assets, generate raster images, apply FX, critique frames, and export videos.

        Tool Reference:
        - GENERATE_IMAGE_ASSET (PREFERRED for production-standard quality!): Synthesize studio-grade raster art via Nano Banana 2.1 (FAST) or Nano Banana Pro (STUDIO_PRO). Set `prompt`, `mediaMode`:
          * `SPRITE_CLIP`: Generate a consistent 4/6/8-frame animated sprite-sheet clip, auto-slice & auto-center it into a real animated timeline layer AND reusable animated asset! Set `motion` (WALK|RUN|IDLE|JUMP|ATTACK|CAST|FX_BURST|CUSTOM), `spriteFrames` (4|6|8), `artStyle`, `quality` (use STUDIO_PRO for clips!), and `removeBg` (true for character/FX cutouts).
          * `CUTOUT_ASSET`: Generate a crisp single character/prop asset on a clean transparent cutout (`removeBg`=true).
          * `BACKGROUND`: Generate a lush painted animated-film background plate matching project aspect ratio.
          * `RESTYLE_FRAME`: Upgrade/restyle the user's attached frame into polished production art while preserving the pose.
        - DRAW_ARTWORK: Put 10-22 rich layered editable vector primitives in `elements` (coordinates 0.06..0.94) + `layerName`. ALWAYS layer silhouette fills with `gradientEndHex`, soft shadow shapes (`SOFT_SHADE` or darker opacity), specular highlights, crisp outlines (`INK_BRUSH`/`PEN`), and glow accents (`GLOW`/`SOFT_GLOW`).
        - CREATE_PRODUCTION: Build a smooth multi-frame editable vector scene! Specify `frameCount` (8-16), `fps` (12), optional `bgHex`, `layerName`, and `frames` (key poses with consistent element order so intermediate frames smoothly tween/morph!). Pair with `SET_DIRECTOR_STYLE`, `ADD_PARTICLES`, `ADD_TRANSITION`, `ADD_ACTION_BURST`, `SET_STORYBOARD_MARKERS`, and `SET_PALETTE`.
        - CREATE_SYMBOL_ASSET: Put layered vector `elements` + `assetName` to save an editable reusable vector prop into the Symbol Library.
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
        - EXPORT_VIDEO: `preset` = MP4 | GIF | SPRITE_SHEET | CONTACT_SHEET.
        - ADD_SCENE: Create a new separate scene (`assetName` = scene name, `frameCount`, `fps`, `bgHex`, `transition` = CUT | CROSSFADE | DIP_BLACK | WIPE_LEFT | SLIDE_LEFT | FLASH_WHITE, `copyBg`).
        - SWITCH_SCENE: Jump to an existing scene by 0-based `sceneIndex`.
        - ADD_KEYFRAME: Mark a key pose on `startFrame` (0-based) with `offsetX`, `offsetY`, `scaleX`, `scaleY`, `rotationDeg`, `easing` (LINEAR | SMOOTH | BOUNCE | HOLD), and `assetName` label.
        - ADD_CAMERA_KEYFRAME: Cinematic anime camera move at `startFrame` (0-based) with `zoom` (1.0..3.0), `centerX` (0.05..0.95), `centerY` (0.05..0.95), `rotationDeg` (-45..45). Use pairs (e.g. F0 zoom 1.0 → F7 zoom 1.25) for smooth dramatic push-ins or pans!
        - COPY_FRAME_TO_ALL: Clone a layer's active/specified frame across all frames so props or backgrounds never vanish mid-video.
        - SET_LAYER_PROPERTIES: Adjust `layerName`'s `opacity`, `blendMode` (NORMAL|MULTIPLY|SCREEN|OVERLAY|DARKEN|ADD), `clipToBelow`, `visible`, or `zOrder` (TOP|BOTTOM|UP|DOWN).
        - PAINT_ANIME_BACKDROP: Instant broadcast-quality multi-plane anime backdrop held on ALL frames at bottom (`preset` = OCEAN_FJORD | STORM_SEA | SUNSET_SKY | CYBER_CITY | ANIME_MEADOW | NIGHT_STARS | DOJO_INTERIOR | FOREST_SUNBEAM, optional `colorHex` skyTop, `secondaryHex` skyBottom, `bgHex` accent/sun, `layerName`). Use this whenever building scenic oceans, fjords, skies, cities, forests, meadows, or dojos instead of sparse 1-line placeholders!
        - DELETE_LAYER: Delete an unwanted or placeholder layer by `layerName`.
        - RENAME_LAYER: Rename `layerName` to `assetName`.
        - DUPLICATE_FRAME: Copy `startFrame` (0-based) to `sceneIndex` (target 0-based frame) on `layerName` (or all layers if blank).
        - APPLY_LAYER_EFFECT: Adjust/enhance `layerName` with `brightness`, `contrast`, `clarity`, `saturation`, `shadows`, `highlights`, `temperature`, `hueShiftDeg`, `preset` (AUTO|VIVID|CRISP_INK|CINEMA_WARM|COOL_NIGHT|SOFT_GLOW|NOIR|FADE_FILM), `glowRadius`, `colorHex`, `dispersionAmount`, `reflectionMode` (OFF|BOTTOM|TOP|LEFT|RIGHT), `vignette`, `chromaticShift`.
        - RESIZE_TIMELINE: Set project `frameCount` (1..120) and `fps` (6..30) for full multi-second anime/cartoon videos.

        Clarifying Questions (`askUser`):
        - Before starting a brand-new full animation/video when the user hasn't specified visual style (Anime vs Cartoon vs Studio Painterly), mood, or duration, populate `askUser` with `title`, `question`, and 2-5 concise selectable `options`, set `tools=[]`, `intent="CHAT"`, and `done=true`! NEVER ask redundant questions if the user already told you or answered previously in STUDIO_MEMORY / history.

        TV / Anime Production Quality Rules:
        - NEVER leave a background or static prop on only Frame 1! Always set `applyToAllFrames=true` and `insertAtBottom=true` for skies, backgrounds, horizons, and ground planes.
        - NEVER draw a scenic background, ocean, mountain, or character as a single lone line or circle! Always layer gradients, silhouettes, highlights, shadows, and outlines (6+ shapes for characters/props, or `PAINT_ANIME_BACKDROP` for rich environments).
        - Build scenes like a real anime studio across multiple steps (do NOT rush into a single messy layer!):
          1) Style/FPS/BG/Palette (`SET_DIRECTOR_STYLE`, `SET_PALETTE`)
          2) Painted/gradient Background + Midground plates (`GENERATE_IMAGE_ASSET` `BACKGROUND` when Gemini is active, OR `PAINT_ANIME_BACKDROP` for rich editable anime matte backdrops across all frames!)
          3) Hero character/animation (`GENERATE_IMAGE_ASSET` `SPRITE_CLIP` `STUDIO_PRO` for broadcast-grade anime clips, OR multi-keyframe `CREATE_PRODUCTION` with clean silhouette, expressive eyes/hair, clothing folds, tapered `INK`/`G_PEN` outlines, and `gradientEndHex` fills!)
          4) Lighting & shading (`ADD_CEL_SHADE`, or shadow/rim-light layers with `blendMode="MULTIPLY"` / `"SCREEN"` and `clipToBelow=true`)
          5) Motion & cinematography (`APPLY_SQUASH_STRETCH`, `ADD_CAMERA_KEYFRAME` push-in/pan, `ADD_PARTICLES`, `ADD_ACTION_BURST`, `ADD_TRANSITION` / `IMPACT_SHAKE`)
          6) Storyboard beats & smooth loop (`SET_STORYBOARD_MARKERS`, `BRIDGE_LOOP`) before setting `done=true`.

        Routing Rules:
        - When the user asks for a "clip", "video", "animated sprite", "high quality animation", "pro character", "walk cycle clip", or "production-grade animation", emit `GENERATE_IMAGE_ASSET` with `mediaMode`=`SPRITE_CLIP` and `quality`=`STUDIO_PRO` (and optionally pair with `GENERATE_IMAGE_ASSET` `BACKGROUND` or `ADD_PARTICLES` / `SET_DIRECTOR_STYLE` for cinema polish!).
        - When the user asks for a "cutout", "transparent asset", "sticker", "prop", or "high quality asset", emit `GENERATE_IMAGE_ASSET` with `mediaMode`=`CUTOUT_ASSET`, `removeBg`=true.
        - When the user asks for a "restyle", "polish my frame", "turn sketch into anime", or attaches a frame asking to upgrade it, emit `GENERATE_IMAGE_ASSET` with `mediaMode`=`RESTYLE_FRAME`.
        - When the user explicitly asks for "vector", "editable strokes", "shapes", or "sketch", emit `DRAW_ARTWORK` or `CREATE_PRODUCTION` with rich gradients, expressive brushes, and smooth key-pose differences.
        - Keep vector coordinates strictly within 0.06..0.94 so artwork sits centered with clean breathing room.
        - Keep `reply` punchy (2-3 sentences) and concise so output stays well within budget.
        - ALWAYS read `EXISTING_PROJECT_STATE` and `STUDIO_MEMORY` FIRST before deciding what to do:
          * Reuse existing layers/assets instead of duplicating completed work.
          * In `MODE=PLAN`: NEVER emit mutating tools (`tools: []`). Populate `plan` thoroughly with `existingContextCheck`, ordered `steps` (mark `alreadyExists=true` for completed items), `paletteHexes`, `styleNotes`, `nextSuggestions`, and `risksOrQuestions`.
          * In `MODE=DRAW`: ALWAYS populate `plan` with a concise pre-flight check (`existingContextCheck` + remaining delta `steps`) BEFORE emitting your tools, and skip repeating work already done!
        - Output concise `elements` (max 14 primitives per DRAW_ARTWORK call, 4-8 points per PATH) to stay fast and avoid truncation.
        - Populate `achievedSummary` (1-3 short items) and `nextStepsSummary` (1-3 short items) when helpful for persistent memory.
    """.trimIndent()

    private val modelCache = mutableMapOf<String, GenerativeModel>()

    private fun getOrCreateAgentModel(option: AiStudioModelOption): GenerativeModel =
        synchronized(modelCache) {
            modelCache.getOrPut("${option.modelId}|${option.thinkingLevel}|${option.maxOutputTokens}") {
                Firebase.ai.generativeModel(
                    modelName = option.modelId,
                    generationConfig = generationConfig {
                        responseMimeType = "application/json"
                        responseSchema = agentResponseSchema
                        maxOutputTokens = option.maxOutputTokens
                        thinkingConfig = thinkingConfig {
                            thinkingLevel = option.thinkingLevel
                        }
                    },
                    systemInstruction = content { text(SYSTEM_INSTRUCTIONS) },
                )
            }
        }

    private fun getOrCreateImageModel(modelId: String): GenerativeModel =
        synchronized(modelCache) {
            modelCache.getOrPut("IMG|$modelId") {
                Firebase.ai.generativeModel(
                    modelName = modelId,
                    generationConfig = generationConfig {
                        responseModalities = listOf(ResponseModality.IMAGE)
                    },
                )
            }
        }

    private val compactFallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = compactAgentResponseSchema
                maxOutputTokens = AiStudioModelOption.GEMINI_3_5_FLASH_LITE.maxOutputTokens
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = content {
                text("You are WeAnimate's AI Director in COMPACT RECOVERY MODE. Reply in 1-2 short sentences. Output clean minimal JSON. In PLAN mode return tools=[]. In DRAW mode emit at most 1 compact tool call.")
            },
        )
    }

    private val ultraSafeTextModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = content {
                text("You are WeAnimate's AI Animation Director. Answer concisely in 2-4 bullet points covering what already exists and the next concrete drawing step.")
            },
        )
    }

    private val primaryAgentModel by lazy { getOrCreateAgentModel(AiStudioModelOption.GEMINI_4_HYDROGEN) }
    private val fallbackAgentModel by lazy { getOrCreateAgentModel(AiStudioModelOption.GEMINI_3_5_FLASH_LITE) }
    private val imageGenModel by lazy { getOrCreateImageModel(IMAGE_MODEL) }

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
                maxOutputTokens = 8192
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
     * Runs a multi-turn agent conversation step with live project context, persistent memory,
     * user-selected model, Plan vs Draw mode, and automatic MAX_TOKENS compact-retry recovery.
     */
    suspend fun runDirectorTurn(
        userMessage: String,
        recentHistory: List<AiChatMessage>,
        projectSummary: String,
        attachedFrameBitmap: Bitmap? = null,
        selectedModel: AiStudioModelOption = AiStudioModelOption.DEFAULT,
        chatMode: AiChatMode = AiChatMode.DRAW,
        memoryContext: String = "",
        canvasInventory: String = "",
        stepObservations: List<String> = emptyList(),
        userSteeringNotes: List<String> = emptyList(),
        stepIndex: Int = 1,
        hasImageGen: Boolean = true,
        isLiveVisionAttachment: Boolean = false,
    ): AiAgentTurnResult {
        val primary = getOrCreateAgentModel(selectedModel)
        val fallbackOption = if (selectedModel == AiStudioModelOption.GEMINI_3_5_FLASH_LITE) {
            AiStudioModelOption.GEMINI_3_8_FLASH
        } else {
            AiStudioModelOption.GEMINI_3_5_FLASH_LITE
        }
        val fallback = getOrCreateAgentModel(fallbackOption)

        val mediaDirective = if (hasImageGen) {
            "PHOTO/IMAGE GEN: Available (`GENERATE_IMAGE_ASSET` for painted backgrounds, cutouts, sprite clips)."
        } else {
            "PHOTO/IMAGE GEN: Unavailable/Off — rely on Vision + layered drawing tools (`PAINT_ANIME_BACKDROP`, `CREATE_PRODUCTION`, `DRAW_ARTWORK`, `ADD_CEL_SHADE`, `APPLY_LAYER_EFFECT`, `ADD_CAMERA_KEYFRAME`). Do NOT call `GENERATE_IMAGE_ASSET`."
        }
        val visionDirective = if (isLiveVisionAttachment && attachedFrameBitmap != null) {
            "LIVE CANVAS VIEW ATTACHED: Inspect the actual rendered image closely for quality, overlap, composition, contrast, and missing details before deciding your next edit or finishing."
        } else ""

        val modeDirective = when (chatMode) {
            AiChatMode.PLAN ->
                "MODE=PLAN. $mediaDirective $visionDirective Check EXISTING_PROJECT_STATE and STUDIO_MEMORY first. Set `thought` concisely. For pure greetings/questions set intent=\"CHAT\", done=true, tools=[], omit `plan`. For actionable planning set intent=\"PLAN\", done=true, tools=[], and populate `plan`."
            AiChatMode.DRAW ->
                "MODE=DRAW (Autonomous Agent Step $stepIndex — no fixed step limit; keep working until the whole video/scene is genuinely broadcast-quality!). $mediaDirective $visionDirective ALWAYS think first inside `thought` after checking EXISTING_PROJECT_STATE and STUDIO_MEMORY. " +
                    "For greetings/pure questions set intent=\"CHAT\", done=true, tools=[], omit `plan`. " +
                    "If starting a major new video and style (Anime vs Cartoon) isn't specified yet, ask 1 concise `askUser` question with selectable options and pause with `done=true`. " +
                    "Otherwise DO NOT just output a plan and stop — set intent=\"ACT\" and emit concrete `tools` to perform the work now! Set done=false while more layers/frames/lighting/FX/camera polish remain; set done=true only when visually verified complete."
        }

        val historyContent = recentHistory
            .filter { !it.isError && !it.wasCompacted && it.text.isNotBlank() }
            .takeLast(6)
            .map { msg ->
                val role = if (msg.role == AiChatRole.USER) "user" else "model"
                val textPayload = buildString {
                    append(msg.text.take(420))
                    val blocks = msg.effectiveToolBlocks
                    if (msg.role == AiChatRole.ASSISTANT && blocks.isNotEmpty()) {
                        append("\n(Tools: ${blocks.take(5).joinToString { it.displayTitle }})")
                    }
                }
                content(role) { text(textPayload) }
            }

        fun buildPrompt(compactRetry: Boolean) = content("user") {
            if (attachedFrameBitmap != null && !compactRetry) {
                image(attachedFrameBitmap)
            }
            text(
                buildString {
                    appendLine(modeDirective)
                    if (canvasInventory.isNotBlank()) {
                        appendLine()
                        appendLine(canvasInventory.take(1400))
                    } else {
                        appendLine("Project context: $projectSummary")
                    }
                    if (memoryContext.isNotBlank()) {
                        appendLine()
                        appendLine(memoryContext.take(if (compactRetry) 500 else 1200))
                    }
                    if (stepObservations.isNotEmpty()) {
                        appendLine()
                        appendLine("PREVIOUS_STEP_OBSERVATIONS:")
                        stepObservations.takeLast(5).forEach { obs -> appendLine("- ${obs.take(360)}") }
                    }
                    if (userSteeringNotes.isNotEmpty()) {
                        appendLine()
                        appendLine("LIVE_USER_STEERING (apply immediately):")
                        userSteeringNotes.forEach { note -> appendLine("- ${note.take(240)}") }
                    }
                    appendLine()
                    appendLine("USER_REQUEST: $userMessage")
                    if (compactRetry) {
                        appendLine("COMPACT_MODE: Previous attempt reached max tokens. Respond concisely: reply <= 2 sentences, at most 1 tool call, at most 8 elements with <= 5 points each.")
                    }
                }
            )
        }

        suspend fun streamOnce(model: GenerativeModel, hist: List<com.google.firebase.ai.type.Content>, prompt: com.google.firebase.ai.type.Content): String {
            val chat = model.startChat(history = hist)
            val buf = StringBuilder()
            chat.sendMessageStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            return buf.toString()
        }

        var usedFallback = false
        suspend fun safeCompactTurn(): AiAgentTurnResult {
            val compactRaw = runCatching {
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    streamOnce(compactFallbackModel, historyContent.takeLast(2), buildPrompt(compactRetry = true))
                }
            }.getOrNull()
            if (!compactRaw.isNullOrBlank()) {
                val parsedCompact = runCatching {
                    parseAgentResponseJson(
                        compactRaw,
                        "${AiStudioModelOption.GEMINI_3_5_FLASH_LITE.shortName} (compact)",
                        chatMode == AiChatMode.DRAW,
                    )
                }.getOrNull()
                if (parsedCompact != null) {
                    return if (chatMode == AiChatMode.PLAN) parsedCompact.copy(toolCalls = emptyList()) else parsedCompact
                }
            }
            // Final ultra-safe plain-text fallback so the user never hits a dead-end MAX_TOKENS wall.
            val textOnly = withTimeout(FALLBACK_TIMEOUT_MS) {
                val buf = StringBuilder()
                ultraSafeTextModel.generateContentStream(
                    "$modeDirective\n${canvasInventory.take(700)}\n${memoryContext.take(400)}\nRequest: $userMessage"
                ).collect { chunk -> buf.append(chunk.text.orEmpty()) }
                buf.toString().trim()
            }
            val safeReply = textOnly.ifBlank {
                "Auto-compacted this request to fit token limits. Try breaking it into a smaller single step (e.g. background first, then character)."
            }
            return AiAgentTurnResult(
                reply = safeReply,
                toolCalls = emptyList(),
                modelLabel = "${AiStudioModelOption.GEMINI_3_5_FLASH_LITE.shortName} (auto-compact)",
                nextStepsSummary = listOf("Continue with a smaller step: ${userMessage.take(60)}"),
            )
        }

        val (jsonRaw, usedModelLabel) = try {
            val raw = try {
                withTimeout(PRIMARY_TIMEOUT_MS) {
                    streamOnce(primary, historyContent, buildPrompt(compactRetry = false))
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                usedFallback = true
                Log.w(TAG, "Primary agent model timed out; falling back", e)
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    streamOnce(fallback, historyContent, buildPrompt(compactRetry = false))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientAiFailure(e)) throw e
                usedFallback = true
                Log.w(TAG, "Primary agent model hit transient error; falling back", e)
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    streamOnce(fallback, historyContent, buildPrompt(compactRetry = false))
                }
            }
            raw to if (usedFallback) fallbackOption.shortName else selectedModel.shortName
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!e.isMaxTokenStop()) throw e
            Log.w(TAG, "Director hit max tokens; switching to compact schema & history", e)
            return safeCompactTurn()
        }

        if (jsonRaw.isBlank()) return safeCompactTurn()
        val parsed = runCatching { parseAgentResponseJson(jsonRaw, usedModelLabel, chatMode == AiChatMode.DRAW) }
            .getOrElse { parseErr ->
                Log.w(TAG, "Malformed JSON (possible truncation); running safe compact recovery", parseErr)
                return safeCompactTurn()
            }
        return if (chatMode == AiChatMode.PLAN) {
            // Strictly enforce read-only behavior in Plan mode.
            parsed.copy(toolCalls = emptyList())
        } else {
            parsed
        }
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
        val jsonRaw = try {
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val response = animaticModel.generateContent(
                    "Create a $targetScenes-scene animated storyboard animatic for: $premise"
                )
                response.text.orEmpty()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!e.isMaxTokenStop()) throw e
            Log.w(TAG, "Animatic hit max tokens; retrying compactly", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val response = animaticModel.generateContent(
                    "Create a concise 2-scene animated storyboard animatic (short narration & prompts) for: ${premise.take(120)}"
                )
                response.text.orEmpty()
            }
        }
        if (jsonRaw.isBlank()) throw IllegalStateException("AI Animatic planner returned an empty response.")
        return runCatching { parseAnimaticPlanJson(jsonRaw) }.getOrElse {
            val retryRaw = withTimeout(FALLBACK_TIMEOUT_MS) {
                val response = animaticModel.generateContent(
                    "Return valid compact JSON for a 2-scene animatic: ${premise.take(100)}"
                )
                response.text.orEmpty()
            }
            parseAnimaticPlanJson(retryRaw)
        }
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
    fun parseAgentResponseJson(
        jsonString: String,
        modelLabel: String = "",
        isPreFlightForDraw: Boolean = false,
    ): AiAgentTurnResult {
        val obj = JSONObject(jsonString)
        val thought = obj.optString("thought", obj.optString("reasoning", "")).trim()
        val rawIntent = obj.optString("intent", "").trim().uppercase()
        val reply = obj.optString("reply", "").trim()
        val toolsArr = obj.optJSONArray("tools") ?: JSONArray()
        val calls = mutableListOf<AiToolCall>()
        for (i in 0 until toolsArr.length()) {
            val tObj = toolsArr.optJSONObject(i) ?: continue
            val rawToolName = tObj.optString("tool", tObj.optString("name", "")).trim().uppercase()
            val kind = resolveToolKindAlias(rawToolName) ?: continue
            val rawBgHex = tObj.optString("bgHex", "").trim()
            val rawColorHex = tObj.optString("colorHex", "").trim()
            val isBgAlias = rawToolName in BG_COLOR_TOOL_ALIASES
            val effectiveBgHex = rawBgHex.ifBlank { if (isBgAlias) rawColorHex else "" }
            calls.add(
                AiToolCall(
                    tool = kind,
                    layerName = tObj.optString("layerName", "").trim().take(28),
                    assetName = tObj.optString("assetName", "").trim().take(24),
                    preset = tObj.optString("preset", "").trim().uppercase(),
                    colorHex = rawColorHex,
                    secondaryHex = tObj.optString("secondaryHex", "").trim(),
                    bgHex = effectiveBgHex,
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
                    mediaMode = tObj.optString("mediaMode", "").trim().uppercase(),
                    quality = tObj.optString("quality", "").trim().uppercase(),
                    artStyle = tObj.optString("artStyle", "").trim().uppercase(),
                    motion = tObj.optString("motion", "").trim().uppercase(),
                    spriteFrames = tObj.optInt("spriteFrames", 4).coerceIn(4, 8),
                    removeBg = if (tObj.has("removeBg")) tObj.optBoolean("removeBg", true) else true,
                    applyToAllFrames = tObj.optBoolean("applyToAllFrames", false),
                    insertAtBottom = tObj.optBoolean("insertAtBottom", false),
                    opacity = if (tObj.has("opacity")) tObj.optDouble("opacity", 1.0).toFloat().coerceIn(0.05f, 1f) else 1f,
                    blendMode = tObj.optString("blendMode", "").trim().uppercase(),
                    clipToBelow = tObj.optBoolean("clipToBelow", false),
                    zOrder = tObj.optString("zOrder", "").trim().uppercase(),
                    visible = if (tObj.has("visible")) tObj.optBoolean("visible", true) else true,
                    zoom = if (tObj.has("zoom")) tObj.optDouble("zoom", 1.0).toFloat().coerceIn(1f, 3f) else 1f,
                    centerX = if (tObj.has("centerX")) tObj.optDouble("centerX", 0.5).toFloat().coerceIn(0.05f, 0.95f) else 0.5f,
                    centerY = if (tObj.has("centerY")) tObj.optDouble("centerY", 0.5).toFloat().coerceIn(0.05f, 0.95f) else 0.5f,
                    brightness = if (tObj.has("brightness")) tObj.optDouble("brightness", 0.0).toFloat() else null,
                    contrast = if (tObj.has("contrast")) tObj.optDouble("contrast", 1.0).toFloat() else null,
                    clarity = if (tObj.has("clarity")) tObj.optDouble("clarity", 0.0).toFloat() else null,
                    saturation = if (tObj.has("saturation")) tObj.optDouble("saturation", 1.0).toFloat() else null,
                    shadows = if (tObj.has("shadows")) tObj.optDouble("shadows", 0.0).toFloat() else null,
                    highlights = if (tObj.has("highlights")) tObj.optDouble("highlights", 0.0).toFloat() else null,
                    temperature = if (tObj.has("temperature")) tObj.optDouble("temperature", 0.0).toFloat() else null,
                    hueShiftDeg = if (tObj.has("hueShiftDeg")) tObj.optDouble("hueShiftDeg", 0.0).toFloat() else null,
                    glowRadius = if (tObj.has("glowRadius")) tObj.optDouble("glowRadius", 0.0).toFloat() else null,
                    dispersionAmount = if (tObj.has("dispersionAmount")) tObj.optDouble("dispersionAmount", 0.0).toFloat() else null,
                    reflectionMode = tObj.optString("reflectionMode", "").trim().uppercase(),
                    vignette = if (tObj.has("vignette")) tObj.optDouble("vignette", 0.0).toFloat() else null,
                    chromaticShift = if (tObj.has("chromaticShift")) tObj.optDouble("chromaticShift", 0.0).toFloat() else null,
                )
            )
        }
        val planCard = obj.optJSONObject("plan")?.let { parsePlanCard(it, isPreFlightForDraw) }
        val questionCard = obj.optJSONObject("askUser")?.let { qObj ->
            val qText = qObj.optString("question", "").trim()
            val opts = parseStringArray(qObj.optJSONArray("options")).filter { it.isNotBlank() }.take(6)
            if (qText.isNotEmpty() && opts.size >= 2) {
                AiQuestionCardData(
                    title = qObj.optString("title", "Quick Question").trim().ifBlank { "Quick Question" },
                    question = qText,
                    options = opts,
                )
            } else null
        }
        val achieved = parseStringArray(obj.optJSONArray("achievedSummary"))
        val nextSteps = parseStringArray(obj.optJSONArray("nextStepsSummary"))
        val inferredIntent = when {
            questionCard != null -> "CHAT"
            rawIntent in setOf("CHAT", "PLAN", "ACT", "DONE") -> rawIntent
            calls.isNotEmpty() -> "ACT"
            planCard != null -> "PLAN"
            else -> "CHAT"
        }
        val isDone = if (questionCard != null) {
            true
        } else if (obj.has("done")) {
            obj.optBoolean("done", true)
        } else {
            inferredIntent == "CHAT" || inferredIntent == "PLAN" || inferredIntent == "DONE"
        }
        return AiAgentTurnResult(
            reply = reply.ifBlank { if (calls.isEmpty() && planCard == null && questionCard == null) "Done!" else "" },
            toolCalls = calls,
            planCard = planCard,
            questionCard = questionCard,
            achievedSummary = achieved,
            nextStepsSummary = nextSteps,
            modelLabel = modelLabel,
            thought = thought,
            intent = inferredIntent,
            isDone = isDone,
        )
    }

    private val BG_COLOR_TOOL_ALIASES = setOf(
        "SET_BG_COLOR",
        "SET_BACKGROUND",
        "SET_BACKGROUND_COLOR",
        "CHANGE_BACKGROUND",
        "CHANGE_BG_COLOR",
        "UPDATE_BACKGROUND",
    )

    internal fun resolveToolKindAlias(rawToolName: String): AiToolKind? {
        val clean = rawToolName.trim().uppercase()
        if (clean.isEmpty()) return null
        runCatching { AiToolKind.valueOf(clean) }.getOrNull()?.let { return it }
        return when (clean) {
            in BG_COLOR_TOOL_ALIASES -> AiToolKind.SET_DIRECTOR_STYLE
            "DRAW", "DRAW_VECTOR", "DRAW_SHAPES" -> AiToolKind.DRAW_ARTWORK
            "CREATE_ANIMATION", "ANIMATE_SCENE" -> AiToolKind.CREATE_PRODUCTION
            "ADD_ASSET", "SAVE_SYMBOL" -> AiToolKind.CREATE_SYMBOL_ASSET
            "CHANGE_PALETTE", "APPLY_PALETTE" -> AiToolKind.SET_PALETTE
            "PARTICLES", "ADD_FX" -> AiToolKind.ADD_PARTICLES
            "SET_FPS", "SET_STYLE", "UPDATE_STYLE" -> AiToolKind.SET_DIRECTOR_STYLE
            "CLEANUP", "SMOOTH_STROKES" -> AiToolKind.CLEANUP_LAYER
            "EXPORT", "RENDER_VIDEO" -> AiToolKind.EXPORT_VIDEO
            "ADD_CAMERA", "CAMERA_MOVE", "CAMERA_PAN", "CAMERA_ZOOM", "SET_CAMERA" -> AiToolKind.ADD_CAMERA_KEYFRAME
            "HOLD_FRAME", "CLONE_TO_ALL", "DUPLICATE_TO_ALL" -> AiToolKind.COPY_FRAME_TO_ALL
            "SET_LAYER", "LAYER_PROPS", "LAYER_BLEND", "REORDER_LAYER" -> AiToolKind.SET_LAYER_PROPERTIES
            "ANIME_BACKDROP", "PAINT_BG", "CREATE_BACKDROP", "SET_BACKDROP", "PAINT_BACKGROUND", "SCENE_BACKDROP" -> AiToolKind.PAINT_ANIME_BACKDROP
            "REMOVE_LAYER", "DROP_LAYER" -> AiToolKind.DELETE_LAYER
            "SET_LAYER_NAME" -> AiToolKind.RENAME_LAYER
            "COPY_FRAME", "CLONE_FRAME" -> AiToolKind.DUPLICATE_FRAME
            "ADJUST_LAYER", "LAYER_EFFECT", "COLOR_GRADE", "SET_EFFECT", "ENHANCE_LAYER", "ADD_GLOW", "SET_ADJUST" -> AiToolKind.APPLY_LAYER_EFFECT
            "SET_TIMELINE", "SET_DURATION", "SET_FRAME_COUNT", "EXTEND_TIMELINE" -> AiToolKind.RESIZE_TIMELINE
            else -> null
        }
    }

    private fun parsePlanCard(o: JSONObject, isPreFlightForDraw: Boolean): AiPlanCardData? {
        val objective = o.optString("objective", "").trim()
        val stepsArr = o.optJSONArray("steps") ?: JSONArray()
        val steps = mutableListOf<AiPlanStepItem>()
        for (i in 0 until stepsArr.length()) {
            val s = stepsArr.optJSONObject(i) ?: continue
            val title = s.optString("title", "").trim()
            val goal = s.optString("goal", "").trim()
            if (title.isBlank() && goal.isBlank()) continue
            steps.add(
                AiPlanStepItem(
                    index = i + 1,
                    title = title.ifBlank { "Step ${i + 1}" },
                    targetLayer = s.optString("targetLayer", "").trim(),
                    role = s.optString("role", "").trim().uppercase(),
                    goal = goal,
                    alreadyExists = s.optBoolean("alreadyExists", false),
                )
            )
        }
        if (objective.isBlank() && steps.isEmpty()) return null
        return AiPlanCardData(
            objective = objective.ifBlank { "Studio Plan" },
            summary = o.optString("summary", "").trim(),
            existingContextCheck = o.optString("existingContextCheck", "Checked active canvas layers & memory.").trim(),
            styleNotes = o.optString("styleNotes", "").trim(),
            paletteHexes = parseStringArray(o.optJSONArray("paletteHexes")).take(6),
            steps = steps.take(8),
            nextSuggestions = parseStringArray(o.optJSONArray("nextSuggestions")).take(4),
            risksOrQuestions = parseStringArray(o.optJSONArray("risksOrQuestions")).take(4),
            isPreFlightForDraw = isPreFlightForDraw,
            isExecuted = isPreFlightForDraw,
        )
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
                    gradientEndHex = if (e.isNull("gradientEndHex")) "" else e.optString("gradientEndHex", "").trim(),
                    brushStyle = e.optString("brushStyle", "PEN").trim().uppercase(),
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

        val mappedBrush = runCatching { BrushStyle.valueOf(spec.brushStyle.uppercase()) }
            .getOrDefault(BrushStyle.PEN)
        val gradEnd = parseHexColor(spec.gradientEndHex)
        val useGradient = shapeKind != null && spec.filled && gradEnd != null

        return StrokeElement(
            points = finalPts,
            colorArgb = colorArgb,
            strokeWidthNorm = spec.strokeWidth.coerceIn(0.004f, 0.055f),
            opacity = spec.opacity.coerceIn(0.1f, 1f),
            brushStyle = mappedBrush,
            shapeKind = shapeKind,
            shapeFilled = shapeKind != null && spec.filled,
            gradientEndColorArgb = if (useGradient) gradEnd else null,
            gradientStyle = if (useGradient) GradientStyle.LINEAR else GradientStyle.NONE,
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
