package com.example.data.model

import java.util.UUID

enum class DrawingTool(val label: String) {
    DRAW("Draw"),
    SELECT("Select"),
    SHAPES("Shapes"),
    TEXT("Text"),
    FILL("Fill"),
    EYEDROPPER("Pick"),
    ERASER("Eraser"),
    LAYERS("Layers"),
    ONION("Onion"),
    CAMERA("Camera"),
    GUIDES("Guides"),
    AUDIO("Audio"),
    MEDIA("Media"),
}

enum class BrushCategory(val label: String) {
    BASIC("Basic & Pens"),
    CALLIGRAPHY("Felt Tip & Callig"),
    PENCILS("Pencils & Sketch"),
    MARKERS("Markers & Crayons"),
    AIRBRUSH("Airbrush & Blend"),
    WATERCOLOR("Watercolor"),
    PAINT("Paint & Oil"),
    PIXEL("Pixel & Screentone"),
    TEXTURE("Texture & Grain"),
    LIGHT("Light & Glow"),
    FX("FX & Nature"),
    PATTERN("Pattern & Stamp"),
}

enum class BrushStyle(
    val label: String,
    val category: BrushCategory = BrushCategory.BASIC,
    val summary: String = "Versatile drawing brush",
) {
    // Basic & Pens
    PEN("Pen", BrushCategory.BASIC, "Smooth universal round pen"),
    INK("Ink", BrushCategory.BASIC, "Pressure-tapered line art pen"),
    DIP_PEN_HARD("Dip Pen (Hard)", BrushCategory.BASIC, "Crisp manga ink nib"),
    DIP_PEN_SOFT("Dip Pen (Soft)", BrushCategory.BASIC, "Soft-edge responsive nib"),
    DIGITAL_PEN("Digital Pen", BrushCategory.BASIC, "Solid pixel-sharp vector line"),
    G_PEN("G-Pen", BrushCategory.BASIC, "Classic comic thick-thin nib"),
    MAPPING_PEN("Mapping Pen", BrushCategory.BASIC, "Fine delicate detail pen"),
    TECHNICAL_PEN("Technical Pen", BrushCategory.BASIC, "Uniform drafting line"),
    GENIUS_PEN("Genius Pen", BrushCategory.BASIC, "Balanced expressive line art"),
    FADE_PEN("Fade Pen", BrushCategory.BASIC, "Softly tapering start & end"),
    FOUNTAIN_PEN("Fountain Pen", BrushCategory.BASIC, "Elegant angled ink nib"),
    BRUSH_PEN("Brush Pen", BrushCategory.BASIC, "Dynamic fluid ink brush"),
    GLASS_PEN("Glass Pen", BrushCategory.BASIC, "Delicate translucent nib"),

    // Felt Tip & Calligraphy
    FELT_TIP_HARD("Felt Tip (Hard)", BrushCategory.CALLIGRAPHY, "Opaque clean flat outline"),
    FELT_TIP_SOFT("Felt Tip (Soft)", BrushCategory.CALLIGRAPHY, "Gentle rounded felt stroke"),
    BALLPOINT_PEN("Ballpoint Pen", BrushCategory.CALLIGRAPHY, "Thin grainy everyday pen"),
    CALLIGRAPHY("Calligraphy", BrushCategory.CALLIGRAPHY, "Slanted ribbon nib lettering"),
    CHISEL_NIB("Chisel Nib", BrushCategory.CALLIGRAPHY, "Broad angular edge marker"),
    ITALIC_PEN("Italic Pen", BrushCategory.CALLIGRAPHY, "Classic italic stroke contrast"),
    SCRIPT_BRUSH("Script Brush", BrushCategory.CALLIGRAPHY, "Bouncy hand-lettering brush"),

    // Pencils & Sketch
    PENCIL("Pencil", BrushCategory.PENCILS, "Everyday graphite sketch"),
    MECHANICAL_PENCIL("Mechanical Pencil", BrushCategory.PENCILS, "Fine crisp draft lines"),
    GRAPHITE_SOFT("Graphite (Soft)", BrushCategory.PENCILS, "Dark velvety 6B shading"),
    COLOR_PENCIL("Color Pencil", BrushCategory.PENCILS, "Soft layered pigment grain"),
    ROUGH_SKETCH("Rough Sketch", BrushCategory.PENCILS, "Loose multi-strand gesture"),
    CHARCOAL("Charcoal", BrushCategory.PENCILS, "Rich gritty dry shading"),
    CHALK("Chalk", BrushCategory.PENCILS, "Dusty textured board stroke"),
    PASTEL_SOFT("Soft Pastel", BrushCategory.PENCILS, "Powdery matte blend tooth"),

    // Markers & Crayons
    MARKER("Marker", BrushCategory.MARKERS, "Broad translucent Copic marker"),
    ALCOHOL_MARKER("Alcohol Marker", BrushCategory.MARKERS, "Silky layered studio ink"),
    FLAT_MARKER("Flat Marker", BrushCategory.MARKERS, "Wide squared poster edge"),
    HIGHLIGHTER("Highlighter", BrushCategory.MARKERS, "Translucent chisel accent"),
    CRAYON("Crayon", BrushCategory.MARKERS, "Waxy toothy paper texture"),
    OIL_PASTEL("Oil Pastel", BrushCategory.MARKERS, "Creamy thick wax pigment"),
    WAX_CRAYON("Wax Crayon", BrushCategory.MARKERS, "Scratchy kid-art crayon"),

    // Airbrush & Blend
    AIRBRUSH("Airbrush", BrushCategory.AIRBRUSH, "Soft gradient spray tool"),
    AIRBRUSH_SOFT("Airbrush (Soft)", BrushCategory.AIRBRUSH, "Ultra-diffuse mist shading"),
    AIRBRUSH_PARTICLE("Airbrush (Particle)", BrushCategory.AIRBRUSH, "Speckled fine spray grain"),
    AIRBRUSH_GRAIN("Airbrush (Grain)", BrushCategory.AIRBRUSH, "Film-grain atmospheric spray"),
    SMUDGE("Smudge", BrushCategory.AIRBRUSH, "Soft fading blend trail"),
    BLUR_BRUSH("Blur Brush", BrushCategory.AIRBRUSH, "Gentle feathered edge softener"),
    SOFT_SHADE("Soft Shade", BrushCategory.AIRBRUSH, "Velvet low-alpha ambient shade"),

    // Watercolor
    WATERCOLOR_ROUND("Watercolor (Round)", BrushCategory.WATERCOLOR, "Fluid translucent wash"),
    WATERCOLOR_MIX("Watercolor (Mix)", BrushCategory.WATERCOLOR, "Blended multi-pass pigment"),
    WATERCOLOR_EDGE("Watercolor (Edge)", BrushCategory.WATERCOLOR, "Dark drying rim halo"),
    WATERCOLOR_BLEED("Watercolor (Bleed)", BrushCategory.WATERCOLOR, "Feathered wet paper bleed"),
    WATERCOLOR_WASH("Watercolor (Wash)", BrushCategory.WATERCOLOR, "Wide airy background glaze"),
    SUMI_INK("Sumi Ink", BrushCategory.WATERCOLOR, "Traditional wet bristle wash"),

    // Paint & Oil
    ROUND_PAINT("Round Brush", BrushCategory.PAINT, "Classic opaque studio brush"),
    FLAT_PAINT("Flat Brush", BrushCategory.PAINT, "Wide architectural paint edge"),
    OIL_ROUGH("Oil (Rough)", BrushCategory.PAINT, "Heavy textured bristle sweep"),
    OIL_HAIR("Oil (Hair)", BrushCategory.PAINT, "Fine multi-fiber portrait brush"),
    ACRYLIC_BRUSH("Acrylic", BrushCategory.PAINT, "Thick opaque layered paint"),
    PALETTE_KNIFE("Palette Knife", BrushCategory.PAINT, "Sharp scraped paint ridge"),
    GOUACHE("Gouache", BrushCategory.PAINT, "Smooth matte opaque fill"),
    DRY_BRUSH("Dry Brush", BrushCategory.PAINT, "Broken streaky bristle trail"),
    IMPASTO("Impasto", BrushCategory.PAINT, "Raised lit paint stroke"),

    // Pixel & Screentone
    PIXEL_1PX("Pixel (Sharp)", BrushCategory.PIXEL, "Crisp blocky retro squares"),
    PIXEL_DOT("Pixel (Dot)", BrushCategory.PIXEL, "Grid-snapped circular dots"),
    PIXEL_BLOCK("Pixel (Chunky)", BrushCategory.PIXEL, "Thick mosaic pixel tiles"),
    HALFTONE_DOT("Halftone Dot", BrushCategory.PIXEL, "Comic Ben-Day dot shade"),
    SCREENTONE_LINE("Screentone Line", BrushCategory.PIXEL, "Manga parallel line tone"),
    DITHER_BRUSH("Dither Checker", BrushCategory.PIXEL, "Retro checkerboard shade"),

    // Texture & Grain
    NOISE_BRUSH("Noise Grain", BrushCategory.TEXTURE, "Organic speckled surface grit"),
    SPLATTER("Splatter", BrushCategory.TEXTURE, "Expressive flung ink drops"),
    SPECKLE("Speckle", BrushCategory.TEXTURE, "Delicate dust & freckle spray"),
    SAND_BRUSH("Sand Texture", BrushCategory.TEXTURE, "Fine granular coastal grit"),
    SPONGE("Sponge Dab", BrushCategory.TEXTURE, "Soft organic dabbed patches"),
    SCRATCH_BRUSH("Scratch Hatch", BrushCategory.TEXTURE, "Rough dry etched streaks"),

    // Light & Glow
    GLOW("Glow", BrushCategory.LIGHT, "Neon tube with bright core"),
    NEON_TUBE("Neon Tube", BrushCategory.LIGHT, "Vivid double-halo sign light"),
    SOFT_GLOW("Soft Glow", BrushCategory.LIGHT, "Dreamy ambient bloom light"),
    SPARKLE_GLOW("Sparkle Glow", BrushCategory.LIGHT, "Glowing path with twinkles"),
    LIGHT_RAY("Light Ray", BrushCategory.LIGHT, "Soft directional beam streak"),
    STAR_FLARE("Star Flare", BrushCategory.LIGHT, "Glowing star burst accents"),

    // FX & Nature
    GRASS_BLADE("Grass Blades", BrushCategory.FX, "Swept organic meadow tufts"),
    LEAF_SCATTER("Leaves", BrushCategory.FX, "Scattered angled foliage"),
    CLOUD_PUFF("Cloud Puff", BrushCategory.FX, "Soft fluffy sky clusters"),
    SMOKE_WISP("Smoke Wisp", BrushCategory.FX, "Drifting airy vapor trail"),
    BUBBLES("Bubbles", BrushCategory.FX, "Translucent glossy spheres"),
    RAIN_STREAK("Rain Streaks", BrushCategory.FX, "Slanted crisp rainfall drops"),
    FLAME_LICK("Flame Trail", BrushCategory.FX, "Layered glowing ember licks"),
    GLITTER("Glitter", BrushCategory.FX, "Shimmering gem confetti dots"),
    CONFETTI("Confetti", BrushCategory.FX, "Festive tumbling ribbons"),

    // Pattern & Stamp
    DASHED_LINE("Dashed Line", BrushCategory.PATTERN, "Clean technical dash stroke"),
    DOTTED_LINE("Dotted Line", BrushCategory.PATTERN, "Evenly spaced bead trail"),
    DOUBLE_LINE("Double Line", BrushCategory.PATTERN, "Parallel outline rail stroke"),
    CHAIN_LINK("Chain Link", BrushCategory.PATTERN, "Connected oval metal links"),
    STITCH_SEAM("Stitch Seam", BrushCategory.PATTERN, "Tailor cross-stitch thread"),
    HEART_STAMP("Hearts", BrushCategory.PATTERN, "Repeating cute heart trail"),
    STAR_STAMP("Stars", BrushCategory.PATTERN, "Twinkling five-point stars"),
    DIAMOND_STAMP("Diamonds", BrushCategory.PATTERN, "Sharp sparkling gem shapes"),
    MUSIC_STAMP("Music Notes", BrushCategory.PATTERN, "Playful eighth-note melody"),
    FLOWER_STAMP("Flowers", BrushCategory.PATTERN, "Blooming five-petal trail"),
    SNOWFLAKE_STAMP("Snowflakes", BrushCategory.PATTERN, "Crisp winter crystal stamps"),
    CROSSHATCH("Crosshatch", BrushCategory.PATTERN, "Classic comic shading weave"),
}

enum class GuideMode(val label: String) {
    OFF("Off"),
    RULER("Ruler"),
    ELLIPSE("Ellipse"),
    PERSPECTIVE_1PT("1-Pt Persp"),
    PERSPECTIVE_2PT("2-Pt Persp"),
}

enum class GradientStyle(val label: String) {
    NONE("Solid"),
    LINEAR("Linear"),
    RADIAL("Radial"),
}

/** Single color stop for multi-stop gradients ([offset] in 0f..1f). */
data class GradientStop(
    val offset: Float,
    val colorArgb: Long,
)

enum class FrameTag(val label: String, val shortLabel: String, val colorArgb: Long) {
    NONE("None", "", 0x00000000),
    KEY("Key", "K", 0xFFFF1F71),
    BREAKDOWN("Breakdown", "B", 0xFF00A6FF),
    INBETWEEN("In-Between", "I", 0xFF06D6A0),
}

enum class KeyframeEasing(val label: String) {
    LINEAR("Linear"),
    SMOOTH("Smooth"),
    BOUNCE("Bounce"),
    HOLD("Hold"),
}

enum class SceneTransition(val label: String) {
    CUT("Cut"),
    CROSSFADE("Fade"),
    DIP_BLACK("Dip Black"),
    WIPE_LEFT("Wipe"),
    SLIDE_LEFT("Slide"),
    FLASH_WHITE("Flash"),
}

enum class ShapeKind(val label: String) {
    OVAL("Circle"),
    RECT("Square"),
    LINE("Line"),
    TRIANGLE("Triangle"),
    STAR("Star"),
    ARROW("Arrow"),
}

enum class SymmetryMode(val label: String) {
    OFF("Off"),
    HORIZONTAL("Mirror |"),
    VERTICAL("Mirror —"),
    QUAD("Quad +"),
}

enum class LayerBlendMode(val label: String) {
    NORMAL("Normal"),
    MULTIPLY("Multiply"),
    SCREEN("Screen"),
    OVERLAY("Overlay"),
    DARKEN("Darken"),
    ADD("Add"),
}

enum class TweenEasing(val label: String) {
    LINEAR("Linear"),
    EASE_IN_OUT("Smooth"),
    BOUNCE("Bounce"),
}

enum class FillMode(val label: String) {
    BUCKET("Bucket"),
    LAYER("Whole Layer"),
}

enum class TextFontFamily(val label: String) {
    SANS("Sans"),
    SERIF("Serif"),
    MONO("Mono"),
    ROUNDED("Rounded"),
    CONDENSED("Condensed"),
    CURSIVE("Script"),
    BANGERS("Comic"),
    LUCKIEST_GUY("Bubble"),
    FREDOKA("Cartoon"),
    BEBAS_NEUE("Poster"),
    ANTON("Impact"),
    PERMANENT_MARKER("Marker"),
    PACIFICO("Brush"),
    LOBSTER("Retro"),
    RIGHTEOUS("Groovy"),
    ORBITRON("Sci-Fi"),
    PRESS_START_2P("Pixel"),
    VT323("Terminal"),
    CREEPSTER("Horror"),
    CAVEAT("Handwrite"),
    PLAYFAIR_DISPLAY("Editorial"),
    CINZEL("Epic"),
}

enum class TextStylePreset(val label: String) {
    PLAIN("Regular"),
    BOLD("Bold"),
    ITALIC("Italic"),
    BOLD_ITALIC("Bold Italic"),
    OUTLINE("Outline"),
    BOXED("Boxed"),
    NEON("Neon"),
    UPPER_CAPS("CAPS"),
    UNDERLINE("Underline"),
    STRIKETHROUGH("Strike"),
    HIGHLIGHT("Marker"),
    PILL_TAG("Pill Tag"),
    SHADOW_BOX("Comic Box"),
}

enum class TextEffectKind(val label: String) {
    NONE("None"),
    SHADOW("Shadow"),
    LONG_SHADOW("3D Depth"),
    GLOW("Glow"),
    OUTLINE("Stroke"),
    DOUBLE_OUTLINE("Double Line"),
    GRADIENT("Gradient"),
    FIRE("Fire"),
    ICE("Ice"),
    GOLD("Gold"),
    CHROME("Chrome"),
    RAINBOW("Rainbow"),
    RETRO_WAVE("Synthwave"),
    COMIC_POP("Comic Pop"),
    GLITCH("Glitch"),
    ECHO("Echo"),
}

enum class TextAnimationKind(val label: String, val summary: String) {
    NONE("None", "Static text"),
    FADE_IN("Fade In", "Smooth opacity reveal"),
    TYPEWRITER("Typewriter", "Types letter by letter"),
    BOUNCE("Bounce", "Elastic vertical drop-in"),
    SLIDE_UP("Slide Up", "Glides upward smoothly"),
    SLIDE_DOWN("Slide Down", "Drops in from above"),
    SLIDE_LEFT("Slide Left", "Sweeps in from right"),
    SLIDE_RIGHT("Slide Right", "Sweeps in from left"),
    ZOOM_POP("Zoom Pop", "Scales in with overshoot"),
    DROP_SLAM("Drop Slam", "Heavy impact slam down"),
    SPIN_IN("Spin In", "Rotates & scales cleanly"),
    WAVE("Wave", "Playful sway & bob"),
    SWING("Swing", "Pendulum tilt to rest"),
    SHAKE("Shake", "Comic vibration tremor"),
    PULSE("Pulse", "Rhythmic heartbeat pop"),
    ELASTIC("Elastic", "Springy stretch & snap"),
    FLICKER("Flicker", "Neon sign power-on blink"),
}

enum class SelectMode(val label: String) {
    STROKE("Stroke"),
    LASSO("Lasso"),
    LAYER("Layer"),
}

/**
 * Boolean combination mode used when committing a freehand lasso loop.
 */
enum class LassoSelectionOp(val label: String) {
    REPLACE("New"),
    ADD("+ Add"),
    SUBTRACT("− Sub"),
}

enum class SpriteSheetLayout(val label: String) {
    GRID("Grid Sheet"),
    STRIP("Horizontal Strip"),
}

enum class CanvasPreset(
    val label: String,
    val aspectRatio: Float, // width / height
    val defaultWidth: Int,
    val defaultHeight: Int,
) {
    SQUARE("1:1 Square", 1f, 720, 720),
    LANDSCAPE("16:9 HD", 16f / 9f, 1280, 720),
    PORTRAIT("9:16 Reel", 9f / 16f, 720, 1280),
    CLASSIC("4:3 Cartoon", 4f / 3f, 960, 720),
}

enum class ExportFormat(val label: String, val extension: String, val mimeType: String) {
    GIF("Animated GIF", "gif", "image/gif"),
    MP4("MP4 Video", "mp4", "video/mp4"),
    SPRITE_SHEET("Sprite Sheet", "png", "image/png"),
    TIMELAPSE("Timelapse MP4", "mp4", "video/mp4"),
}

enum class ExportResolution(val label: String, val shortEdge: Int) {
    SD_480("480p", 480),
    HD_720("720p", 720),
    FHD_1080("1080p", 1080),
}

enum class ProjectTemplate(val label: String, val subtitle: String, val defaultFps: Int, val defaultFrames: Int) {
    BLANK("Blank", "Fresh canvas", 12, 8),
    WALK_CYCLE("Walk Cycle", "Stride & ground guides", 12, 12),
    LIP_SYNC("Lip-Sync", "Mouth & phoneme chart", 12, 12),
    BOUNCE_ARC("Bounce Arc", "Squash & stretch path", 12, 12),
    TITLE_CARD("Title Card", "Safe frame & intro", 24, 24),
}

enum class ExportSocialPreset(
    val label: String,
    val format: ExportFormat?,
    val resolution: ExportResolution?,
    val aspectOverride: Float?,
    val fpsOverride: Int?,
) {
    CUSTOM("Custom", null, null, null, null),
    TIKTOK_REEL("TikTok / Reels", ExportFormat.MP4, ExportResolution.FHD_1080, 9f / 16f, 24),
    YOUTUBE_HD("YouTube 16:9", ExportFormat.MP4, ExportResolution.FHD_1080, 16f / 9f, null),
    DISCORD_GIF("Discord GIF", ExportFormat.GIF, ExportResolution.SD_480, null, null),
}

data class NormalizedPoint(
    val x: Float,
    val y: Float,
    val pressure: Float = 1f,
    val pointId: String = "",
    val inHandleX: Float? = null,
    val inHandleY: Float? = null,
    val outHandleX: Float? = null,
    val outHandleY: Float? = null,
) {
    val hasInHandle: Boolean
        get() = inHandleX != null && inHandleY != null && inHandleX.isFinite() && inHandleY.isFinite()

    val hasOutHandle: Boolean
        get() = outHandleX != null && outHandleY != null && outHandleX.isFinite() && outHandleY.isFinite()

    val hasCubicHandles: Boolean
        get() = hasInHandle || hasOutHandle

    fun mapCoordinates(transform: (Float, Float) -> Pair<Float, Float>): NormalizedPoint {
        val (nx, ny) = transform(x, y)
        val inMapped = if (hasInHandle) transform(inHandleX!!, inHandleY!!) else null
        val outMapped = if (hasOutHandle) transform(outHandleX!!, outHandleY!!) else null
        return copy(
            x = nx,
            y = ny,
            inHandleX = inMapped?.first,
            inHandleY = inMapped?.second,
            outHandleX = outMapped?.first,
            outHandleY = outMapped?.second,
        )
    }

    fun translated(dx: Float, dy: Float): NormalizedPoint = mapCoordinates { px, py ->
        (px + dx) to (py + dy)
    }
}

data class StrokeElement(
    val id: String = UUID.randomUUID().toString(),
    val points: List<NormalizedPoint> = emptyList(),
    val colorArgb: Long = 0xFF16161D,
    val strokeWidthNorm: Float = 0.012f,
    val opacity: Float = 1f,
    val brushStyle: BrushStyle = BrushStyle.PEN,
    val isEraser: Boolean = false,
    val shapeKind: ShapeKind? = null,
    val shapeFilled: Boolean = false,
    val textContent: String? = null,
    val textSizeNorm: Float = 0.08f,
    val textFont: TextFontFamily = TextFontFamily.SANS,
    val textStyle: TextStylePreset = TextStylePreset.BOLD,
    val textEffect: TextEffectKind = TextEffectKind.NONE,
    val textEffectColorArgb: Long? = null,
    val textAnimation: TextAnimationKind = TextAnimationKind.NONE,
    val textLetterSpacing: Float = 0f,
    val textRotationDeg: Float = 0f,
    val fillColorArgb: Long? = null,
    val fillBitmapPath: String? = null,
    val gradientStyle: GradientStyle = GradientStyle.NONE,
    val gradientEndColorArgb: Long? = null,
    val gradientStops: List<GradientStop> = emptyList(),
    val tapered: Boolean = false,
    val alphaClipped: Boolean = false,
    val brushTuning: BrushTuning? = null,
    val blurStrength: Float = 0.65f,
    val groupId: String? = null,
    val isLocked: Boolean = false,
    val isHidden: Boolean = false,
    val label: String? = null,
    /** Invisible tracker tag ID stamped by a tagged brush/fill for cross-frame tracking in FX Studio. */
    val trackerTagId: String? = null,
    /** Stable semantic correspondence metadata for tweening, rigging, and AI editing. */
    val characterId: String? = null,
    val partId: String? = null,
    val correspondenceGroupId: String? = null,
    val parentAttachmentId: String? = null,
    val poseRole: String? = null,
    /** True when freehand / Bézier contour should close back to the first point. */
    val isClosedPath: Boolean = false,
    /** Origin metadata (e.g., "user", "ai_artist", "ai_agent", "construction_guide", "model_sheet"). */
    val creationSource: String? = null,
    val createdAtMs: Long = 0L,
)

data class BrushTuning(
    val spacing: Float = 1.0f,
    val jitter: Float = 0.0f,
    val taper: Float = 0.35f,
    val pressureResponse: Float = 1.0f,
    val flow: Float = 1.0f,
) {
    val isDefault: Boolean
        get() = kotlin.math.abs(spacing - 1f) < 0.01f &&
            jitter < 0.01f &&
            kotlin.math.abs(taper - 0.35f) < 0.01f &&
            kotlin.math.abs(pressureResponse - 1f) < 0.01f &&
            kotlin.math.abs(flow - 1f) < 0.01f

    fun clamped(): BrushTuning = BrushTuning(
        spacing = spacing.coerceIn(0.35f, 2.5f),
        jitter = jitter.coerceIn(0f, 1.0f),
        taper = taper.coerceIn(0f, 1.0f),
        pressureResponse = pressureResponse.coerceIn(0.3f, 2.2f),
        flow = flow.coerceIn(0.2f, 1.0f),
    )
}

data class CustomBrushPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val baseStyle: BrushStyle,
    val tuning: BrushTuning = BrushTuning(),
    val createdAt: Long = System.currentTimeMillis(),
)

data class LayerTransform(
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
)

data class CameraKeyframe(
    val frameIndex: Int,
    val centerX: Float = 0.5f, // 0..1 normalized focal point
    val centerY: Float = 0.5f,
    val zoom: Float = 1f,      // 1.0..3.0
    val rotationDeg: Float = 0f, // -45..45
)

data class GuideConfig(
    val mode: GuideMode = GuideMode.OFF,
    val snapEnabled: Boolean = true,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val angleDeg: Float = 0f,
    val radiusX: Float = 0.28f,
    val radiusY: Float = 0.16f,
    val horizonY: Float = 0.45f,
    val vp1X: Float = 0.5f,
    val vp2X: Float = 0.88f,
)

data class SceneMarker(
    val frameIndex: Int,
    val name: String,
    val colorArgb: Long = 0xFFFFD166,
)

data class FrameData(
    val id: String = UUID.randomUUID().toString(),
    val elements: List<StrokeElement> = emptyList(),
    val transform: LayerTransform = LayerTransform(),
    val backgroundImagePath: String? = null,
    val holdCount: Int = 1,
    val tag: FrameTag = FrameTag.NONE,
    val label: String = "",
    val keyframeEasing: KeyframeEasing = KeyframeEasing.SMOOTH,
)

enum class VisemeShape(val label: String, val code: String) {
    REST("Rest", "—"),
    M("M / B / P", "M"),
    A("A / Ah", "A"),
    E("E / Ee", "E"),
    O("O / Oo", "O"),
    F("F / V", "F"),
}

enum class MotionPathPreset(val label: String) {
    ARC_JUMP("Arc Jump"),
    S_WAVE("S-Wave"),
    LINEAR_SLIDE("Linear Slide"),
    ORBIT("Orbit Loop"),
}

enum class ParticlePreset(val label: String, val defaultColorArgb: Long, val defaultSecondaryArgb: Long) {
    RAIN("Rain", 0xFF7FD8FF, 0xFF3DA5D9),
    SNOW("Snow", 0xFFFFFFFF, 0xFFD9F0FF),
    SPARKLES("Sparkles", 0xFFFFE066, 0xFFFFFFFF),
    DUST("Dust Puffs", 0xFFD6CCC2, 0xFFEDE0D4),
    CONFETTI("Confetti", 0xFFFF1F71, 0xFF00D4FF),
    EMBERS("Embers", 0xFFFF6B35, 0xFFFFD166),
}

enum class HarmonyMode(val label: String) {
    COMPLEMENTARY("Complement"),
    ANALOGOUS("Analogous"),
    TRIADIC("Triadic"),
    MONOCHROME("Mono"),
}

data class PaletteSet(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val colors: List<Long>,
    val isBuiltIn: Boolean = false,
)

data class LayerRigConfig(
    val enabled: Boolean = false,
    val pivotX: Float = 0.5f,
    val pivotY: Float = 0.65f,
    val jointX: Float = 0.5f,
    val jointY: Float = 0.35f,
    val swingStartDeg: Float = -22f,
    val swingEndDeg: Float = 22f,
)

enum class DispersionStyle(val label: String) {
    SHARDS("Shards"),
    DUST("Dust"),
    PIXELS("Pixels"),
    SPARKS("Sparks"),
}

enum class ReflectionMode(val label: String) {
    OFF("Off"),
    BOTTOM("Bottom"),
    TOP("Top"),
    LEFT("Left"),
    RIGHT("Right"),
}

enum class EnhancePreset(val label: String) {
    NONE("Original"),
    AUTO("Auto"),
    VIVID("Vivid"),
    CRISP_INK("Crisp Ink"),
    CINEMA_WARM("Warm"),
    COOL_NIGHT("Cool"),
    SOFT_GLOW("Dreamy"),
    NOIR("Noir B&W"),
    FADE_FILM("Fade"),
}

data class LayerEffectConfig(
    // Adjust
    val brightness: Float = 0f,       // -100..100
    val contrast: Float = 1f,         // 0.2..2.2
    val clarity: Float = 0f,          // -100..100 (midtone punch / sharpness)
    val saturation: Float = 1f,       // 0.0..2.2
    val shadows: Float = 0f,          // -100..100
    val highlights: Float = 0f,       // -100..100
    val temperature: Float = 0f,      // -100..100 (cool blue <-> warm amber)
    val hueShiftDeg: Float = 0f,      // -180..180
    // Enhance
    val enhancePreset: EnhancePreset = EnhancePreset.NONE,
    val enhanceStrength: Float = 1f,  // 0..1
    // Glow & Drop Shadow
    val glowRadius: Float = 0f,       // 0..24 px normalized at 720p
    val glowColorArgb: Long = 0xFFFF1F71,
    val shadowOffsetX: Float = 0f,    // -0.08..0.08 normalized
    val shadowOffsetY: Float = 0f,    // -0.08..0.08 normalized
    val shadowBlur: Float = 0f,       // 0..24 px normalized at 720p
    val shadowColorArgb: Long = 0x99000000,
    // Perspective & Skew
    val perspectiveTiltX: Float = 0f, // -1..1 vertical keystone
    val perspectiveTiltY: Float = 0f, // -1..1 horizontal keystone
    val skewXDeg: Float = 0f,         // -45..45
    val skewYDeg: Float = 0f,         // -45..45
    // Dispersion
    val dispersionAmount: Float = 0f, // 0..1
    val dispersionSpread: Float = 0.55f, // 0..1
    val dispersionAngleDeg: Float = 0f,  // 0..360
    val dispersionSize: Float = 1f,      // 0.4..2.2
    val dispersionStyle: DispersionStyle = DispersionStyle.SHARDS,
    // Reflection
    val reflectionMode: ReflectionMode = ReflectionMode.OFF,
    val reflectionOpacity: Float = 0.45f, // 0..1
    val reflectionFade: Float = 0.72f,    // 0.2..1
    val reflectionGap: Float = 0.02f,     // -0.2..0.2
    val reflectionBlur: Float = 3f,       // 0..18
    val reflectionRipple: Float = 0f,     // 0..1
    // Extras
    val vignette: Float = 0f,             // 0..1
    val chromaticShift: Float = 0f,       // 0..1
    val pixelate: Float = 0f,             // 0..1
) {
    val hasShadow: Boolean
        get() = shadowBlur > 0.2f || shadowOffsetX != 0f || shadowOffsetY != 0f

    val hasAdjust: Boolean
        get() = brightness != 0f || contrast != 1f || clarity != 0f ||
            saturation != 1f || shadows != 0f || highlights != 0f ||
            temperature != 0f || hueShiftDeg != 0f

    val hasEnhance: Boolean
        get() = enhancePreset != EnhancePreset.NONE && enhanceStrength > 0.01f

    val hasPerspective: Boolean
        get() = perspectiveTiltX != 0f || perspectiveTiltY != 0f ||
            skewXDeg != 0f || skewYDeg != 0f

    val hasDispersion: Boolean
        get() = dispersionAmount > 0.01f

    val hasReflection: Boolean
        get() = reflectionMode != ReflectionMode.OFF && reflectionOpacity > 0.01f

    val hasExtras: Boolean
        get() = vignette > 0.01f || chromaticShift > 0.01f || pixelate > 0.01f

    val isDefault: Boolean
        get() = !hasAdjust && !hasEnhance && !hasPerspective &&
            !hasDispersion && !hasReflection && !hasExtras &&
            glowRadius == 0f && !hasShadow
}

data class LayerEffectKeyframe(
    val frameIndex: Int,
    val effects: LayerEffectConfig,
    val easing: KeyframeEasing = KeyframeEasing.SMOOTH,
)

/**
 * Named invisible tracker tag that can be attached to brushes/fills so FX Studio can
 * target and edit the exact same character part across frames regardless of pose/position.
 */
data class BrushTrackerTag(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val badgeColorArgb: Long = 0xFF00E5A3L,
    val skipOnExport: Boolean = false,
)

/**
 * Non-destructive live effect rule applied strictly to elements carrying [tagId] on [frameIndex].
 */
data class TagEffectRule(
    val tagId: String,
    val frameIndex: Int,
    val effects: LayerEffectConfig,
)

data class SavedFxPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val effects: LayerEffectConfig,
    val createdAt: Long = System.currentTimeMillis(),
    val defaultTagName: String? = null,
    val savedToAssets: Boolean = false,
)

data class LayerData(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val isVisible: Boolean = true,
    val isLocked: Boolean = false,
    val opacity: Float = 1f,
    val blendMode: LayerBlendMode = LayerBlendMode.NORMAL,
    val alphaLock: Boolean = false,
    val clipToLayerBelow: Boolean = false,
    val frames: List<FrameData> = emptyList(),
    val staticImagePath: String? = null,
    val isBackgroundFill: Boolean = false,
    val backgroundGradientTopArgb: Long? = null,
    val backgroundGradientBottomArgb: Long? = null,
    val effects: LayerEffectConfig = LayerEffectConfig(),
    val effectKeyframes: List<LayerEffectKeyframe> = emptyList(),
    val tagEffectRules: List<TagEffectRule> = emptyList(),
    val parallaxDepth: Float = 1.0f,
    val rigConfig: LayerRigConfig = LayerRigConfig(),
    val parentLayerId: String? = null,
    val trimStartFrame: Int? = null,
    val trimEndFrame: Int? = null,
    val trackerTagId: String? = null,
) {
    fun effectiveTrimStart(frameCount: Int): Int =
        (trimStartFrame ?: 0).coerceIn(0, (frameCount - 1).coerceAtLeast(0))

    fun effectiveTrimEnd(frameCount: Int): Int {
        val last = (frameCount - 1).coerceAtLeast(0)
        val end = (trimEndFrame ?: last).coerceIn(0, last)
        return end.coerceAtLeast(effectiveTrimStart(frameCount))
    }

    fun isFrameInTrimRange(frameIndex: Int, frameCount: Int): Boolean =
        frameIndex in effectiveTrimStart(frameCount)..effectiveTrimEnd(frameCount)

    val hasTrimRange: Boolean
        get() = trimStartFrame != null || trimEndFrame != null

    val hasFxKeyframes: Boolean
        get() = effectKeyframes.isNotEmpty()
}

data class OnionSkinConfig(
    val enabled: Boolean = true,
    val prevFrames: Int = 2,
    val nextFrames: Int = 1,
    val opacity: Float = 0.32f,
    val opacityFalloff: Float = 0.35f,
    val prevColorArgb: Long = 0xFF00A6FF,
    val nextColorArgb: Long = 0xFF00C96E,
    val drawOnTop: Boolean = false,
)

data class AudioTrackData(
    val filePath: String,
    val displayName: String,
    val durationMs: Long,
    val volume: Float = 1f,
    val isMuted: Boolean = false,
    val waveformPeaks: List<Float> = emptyList(),
    val trimStartMs: Long = 0L,
    val trimEndMs: Long? = null,
    val startFrameOffset: Int = 0,
    val trackerTagId: String? = null,
) {
    val effectiveTrimStartMs: Long
        get() = trimStartMs.coerceIn(0L, durationMs.coerceAtLeast(0L))

    val effectiveTrimEndMs: Long
        get() = (trimEndMs ?: durationMs).coerceIn(effectiveTrimStartMs, durationMs.coerceAtLeast(effectiveTrimStartMs))

    val trimmedDurationMs: Long
        get() = (effectiveTrimEndMs - effectiveTrimStartMs).coerceAtLeast(0L)

    val hasTrim: Boolean
        get() = trimStartMs > 0L || (trimEndMs != null && trimEndMs < durationMs)

    val effectiveStartFrameOffset: Int
        get() = startFrameOffset.coerceAtLeast(0)
}

data class SfxClip(
    val id: String = UUID.randomUUID().toString(),
    val filePath: String,
    val displayName: String,
    val frameIndex: Int,
    val volume: Float = 1f,
    val isMuted: Boolean = false,
    val trackerTagId: String? = null,
)

data class SymbolItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val elements: List<StrokeElement>,
    val createdAt: Long = System.currentTimeMillis(),
    val folder: String = "",
    val tags: String = "",
    val isPinned: Boolean = false,
    val imagePath: String? = null,
    val frames: List<FrameData> = emptyList(),
    val fps: Int = 12,
    val isTransparentBg: Boolean = true,
    val backgroundColorArgb: Long? = null,
    val defaultTrackerTagId: String? = null,
) {
    val isAnimated: Boolean get() = frames.size > 1
}

enum class ScreenOverlayMode(val label: String) {
    NONE("Clean"),
    VIGNETTE("Vignette"),
    FILM_GRAIN("Film Grain"),
    SCANLINES("Scanlines"),
    HALFTONE("Halftone"),
    PAPER_TEXTURE("Paper"),
}

data class ScreenOverlayConfig(
    val mode: ScreenOverlayMode = ScreenOverlayMode.NONE,
    val intensity: Float = 0.45f,
)

enum class ActionBurstPreset(val label: String) {
    RADIAL_SPEED("Speed Lines"),
    WHIP_LINES("Whip Pan"),
    IMPACT_FLASH("Impact Flash"),
    STAR_BURST("Comic Burst"),
}

enum class ModelSheetPreset(val label: String, val headUnits: Float) {
    OFF("Off", 0f),
    CHIBI_3("3-Head Chibi", 3f),
    CARTOON_5("5-Head Toon", 5f),
    HEROIC_75("7.5-Head Hero", 7.5f),
}

enum class SquashStretchPreset(val label: String, val description: String) {
    BOUNCE_SQUASH("Bounce", "Tall launch → flat impact squash → recovery"),
    ANTICIPATION("Anticipation", "Crouch squash before snapping tall"),
    OVERSHOOT("Overshoot", "Elastic pop past target then settle"),
    IMPACT_PULSE("Impact Pop", "Sharp hit-frame expand & settle"),
    SPEED_SMEAR("Smear Trail", "Directional motion ghosts behind strokes"),
}

enum class CyclePreset(val label: String) {
    WALK("Walk"),
    RUN("Run"),
    SNEAK("Sneak"),
    JUMP("Jump"),
    IDLE("Idle"),
    WAVE("Wave"),
}

enum class CelShadeMode(val label: String) {
    SHADOW("Cel Shadow"),
    RIM_LIGHT("Rim Light"),
    DUAL_TONE("Shadow + Rim"),
}

enum class SafeZoneMode(val label: String) {
    OFF("Off"),
    TIKTOK_REELS("Reels / TikTok"),
    YOUTUBE_SHORTS("YT Shorts"),
    BROADCAST_TV("TV Safe"),
}

enum class LetterboxPreset(val label: String, val targetRatio: Float) {
    OFF("Off", 0f),
    CINEMA_235("2.35:1 Cinema", 2.35f),
    WIDESCREEN_185("1.85:1 Film", 1.85f),
    CLASSIC_43("4:3 Pillar", 4f / 3f),
}

enum class TransitionPreset(val label: String) {
    FADE_IN("Fade In"),
    FADE_OUT("Fade Out"),
    IRIS_CLOSE("Iris Close"),
    IRIS_OPEN("Iris Open"),
    WIPE_LEFT("Wipe"),
    FLASH_WHITE("Flash"),
    GLITCH_BARS("Glitch"),
    IMPACT_SHAKE("Hit Shake"),
}

data class SceneData(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val fps: Int = 12,
    val frameCount: Int = 8,
    val backgroundColorArgb: Long = 0xFFFFFFFF,
    val layers: List<LayerData> = emptyList(),
    val cameraKeyframes: List<CameraKeyframe> = emptyList(),
    val sceneMarkers: List<SceneMarker> = emptyList(),
    val audioTrack: AudioTrackData? = null,
    val voiceoverTrack: AudioTrackData? = null,
    val sfxClips: List<SfxClip> = emptyList(),
    val loopInFrame: Int? = null,
    val loopOutFrame: Int? = null,
    val screenOverlay: ScreenOverlayConfig = ScreenOverlayConfig(),
    val letterboxPreset: LetterboxPreset = LetterboxPreset.OFF,
    val safeZoneMode: SafeZoneMode = SafeZoneMode.OFF,
    val transitionOut: SceneTransition = SceneTransition.CUT,
    val transitionFrames: Int = 4,
    val audioFadeInMs: Long = 0L,
    val audioFadeOutMs: Long = 0L,
    val sfxMasterVolume: Float = 1f,
) {
    val durationSeconds: Float
        get() = if (fps > 0) {
            var total = 0
            for (i in 0 until frameCount) {
                var maxHold = 1
                for (l in layers) {
                    val h = l.frames.getOrNull(i)?.holdCount ?: 1
                    if (h > maxHold) maxHold = h
                }
                total += maxHold.coerceIn(1, 8)
            }
            total.coerceAtLeast(1).toFloat() / fps.toFloat()
        } else 0f

    fun formattedShortDuration(): String {
        val secs = durationSeconds
        val mins = (secs / 60).toInt()
        val s = kotlin.math.ceil(secs.toDouble()).toInt().coerceAtLeast(1)
        return "%02d:%02d".format(mins, s % 60)
    }
}

data class ResolvedSceneFrame(
    val sceneProject: ProjectData,
    val localFrameIndex: Int,
    val holdCount: Int,
)

data class ProjectData(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val fps: Int = 12,
    val frameCount: Int = 8,
    val aspectRatio: Float = 1f,
    val backgroundColorArgb: Long = 0xFFFFFFFF,
    val showGrid: Boolean = true,
    val layers: List<LayerData> = emptyList(),
    val onionSkin: OnionSkinConfig = OnionSkinConfig(),
    val symmetryMode: SymmetryMode = SymmetryMode.OFF,
    val audioTrack: AudioTrackData? = null,
    val voiceoverTrack: AudioTrackData? = null,
    val sfxClips: List<SfxClip> = emptyList(),
    val cameraKeyframes: List<CameraKeyframe> = emptyList(),
    val loopInFrame: Int? = null,
    val loopOutFrame: Int? = null,
    val sceneMarkers: List<SceneMarker> = emptyList(),
    val referenceImagePath: String? = null,
    val referenceImageTagId: String? = null,
    val guideConfig: GuideConfig = GuideConfig(),
    val screenOverlay: ScreenOverlayConfig = ScreenOverlayConfig(),
    val modelSheetPreset: ModelSheetPreset = ModelSheetPreset.OFF,
    val safeZoneMode: SafeZoneMode = SafeZoneMode.OFF,
    val letterboxPreset: LetterboxPreset = LetterboxPreset.OFF,
    val scenes: List<SceneData> = emptyList(),
    val activeSceneIndex: Int = 0,
    val transitionOut: SceneTransition = SceneTransition.CUT,
    val transitionFrames: Int = 4,
    val audioFadeInMs: Long = 0L,
    val audioFadeOutMs: Long = 0L,
    val sfxMasterVolume: Float = 1f,
    val trackerTags: List<BrushTrackerTag> = emptyList(),
    val annotations: List<CanvasAnnotation> = emptyList(),
    val skeletons: List<SkeletonData> = emptyList(),
    val animationClips: List<AnimationClip> = emptyList(),
    val characters: List<CharacterIdentity> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
) {
    /**
     * Captures the live active timeline fields into a [SceneData] snapshot.
     */
    fun snapshotActiveScene(): SceneData {
        val existing = scenes.getOrNull(activeSceneIndex.coerceIn(0, (scenes.size - 1).coerceAtLeast(0)))
        return SceneData(
            id = existing?.id?.ifBlank { UUID.randomUUID().toString() } ?: UUID.randomUUID().toString(),
            name = existing?.name?.ifBlank { "Scene 1" } ?: "Scene 1",
            fps = fps,
            frameCount = frameCount,
            backgroundColorArgb = backgroundColorArgb,
            layers = layers,
            cameraKeyframes = cameraKeyframes,
            sceneMarkers = sceneMarkers,
            audioTrack = audioTrack,
            voiceoverTrack = voiceoverTrack,
            sfxClips = sfxClips,
            loopInFrame = loopInFrame,
            loopOutFrame = loopOutFrame,
            screenOverlay = screenOverlay,
            letterboxPreset = letterboxPreset,
            safeZoneMode = safeZoneMode,
            transitionOut = transitionOut,
            transitionFrames = transitionFrames,
            audioFadeInMs = audioFadeInMs,
            audioFadeOutMs = audioFadeOutMs,
            sfxMasterVolume = sfxMasterVolume,
        )
    }

    /**
     * Always returns >= 1 scene with the active slot synchronized to top-level project fields.
     */
    fun normalizedScenes(): List<SceneData> {
        val currentSnap = snapshotActiveScene()
        if (scenes.isEmpty()) return listOf(currentSnap)
        val safeIdx = activeSceneIndex.coerceIn(0, scenes.lastIndex)
        return scenes.toMutableList().apply { set(safeIdx, currentSnap) }
    }

    val totalSceneCount: Int
        get() = scenes.size.coerceAtLeast(1)

    val activeSceneName: String
        get() = normalizedScenes().getOrNull(activeSceneIndex.coerceIn(0, totalSceneCount - 1))?.name ?: "Scene 1"

    val totalFramesAcrossAllScenes: Int
        get() = normalizedScenes().sumOf { it.frameCount }

    /**
     * Applies a target [SceneData] onto the top-level active timeline fields.
     */
    fun projectWithActiveScene(list: List<SceneData>, targetIdx: Int): ProjectData {
        val safeIdx = targetIdx.coerceIn(0, list.lastIndex)
        val scene = list[safeIdx]
        return copy(
            scenes = list,
            activeSceneIndex = safeIdx,
            fps = scene.fps,
            frameCount = scene.frameCount.coerceAtLeast(1),
            backgroundColorArgb = scene.backgroundColorArgb,
            layers = scene.layers.ifEmpty {
                listOf(LayerData(name = "Layer 1", frames = List(scene.frameCount.coerceAtLeast(1)) { FrameData() }))
            },
            cameraKeyframes = scene.cameraKeyframes,
            sceneMarkers = scene.sceneMarkers,
            audioTrack = scene.audioTrack,
            voiceoverTrack = scene.voiceoverTrack,
            sfxClips = scene.sfxClips,
            loopInFrame = scene.loopInFrame,
            loopOutFrame = scene.loopOutFrame,
            screenOverlay = scene.screenOverlay,
            letterboxPreset = scene.letterboxPreset,
            safeZoneMode = scene.safeZoneMode,
            transitionOut = scene.transitionOut,
            transitionFrames = scene.transitionFrames,
            audioFadeInMs = scene.audioFadeInMs,
            audioFadeOutMs = scene.audioFadeOutMs,
            sfxMasterVolume = scene.sfxMasterVolume,
        )
    }

    fun switchToScene(index: Int): ProjectData {
        val list = normalizedScenes()
        val safeIdx = index.coerceIn(0, list.lastIndex)
        if (safeIdx == activeSceneIndex.coerceIn(0, list.lastIndex) && scenes.isNotEmpty()) {
            return copy(scenes = list, activeSceneIndex = safeIdx)
        }
        return projectWithActiveScene(list, safeIdx)
    }

    fun addScene(
        name: String,
        newFrameCount: Int = 8,
        newFps: Int = fps,
        newBackgroundColorArgb: Long = backgroundColorArgb,
        copyBackgroundLayers: Boolean = false,
    ): ProjectData {
        val list = normalizedScenes().toMutableList()
        val count = newFrameCount.coerceIn(2, 60)
        val cleanName = name.trim().ifBlank { "Scene ${list.size + 1}" }.take(28)
        val baseLayers = mutableListOf<LayerData>()
        if (copyBackgroundLayers) {
            val active = list[activeSceneIndex.coerceIn(0, list.lastIndex)]
            active.layers.filter { it.isBackgroundFill || !it.staticImagePath.isNullOrBlank() }.forEach { bg ->
                baseLayers.add(
                    bg.copy(
                        id = UUID.randomUUID().toString(),
                        frames = List(count) { FrameData() },
                    )
                )
            }
        }
        baseLayers.add(
            LayerData(
                name = "Layer 1",
                frames = List(count) { FrameData() },
            )
        )
        val newScene = SceneData(
            name = cleanName,
            fps = newFps.coerceIn(4, 60),
            frameCount = count,
            backgroundColorArgb = newBackgroundColorArgb,
            layers = baseLayers,
        )
        list.add(newScene)
        return projectWithActiveScene(list, list.lastIndex)
    }

    fun duplicateScene(index: Int): ProjectData {
        val list = normalizedScenes().toMutableList()
        val safeIdx = index.coerceIn(0, list.lastIndex)
        val src = list[safeIdx]
        val clonedLayers = src.layers.map { layer ->
            layer.copy(
                id = UUID.randomUUID().toString(),
                frames = layer.frames.map { f ->
                    f.copy(
                        id = UUID.randomUUID().toString(),
                        elements = f.elements.map { el -> el.copy(id = UUID.randomUUID().toString()) },
                    )
                },
            )
        }
        val clone = src.copy(
            id = UUID.randomUUID().toString(),
            name = "${src.name.take(20)} Copy",
            layers = clonedLayers,
            sfxClips = src.sfxClips.map { it.copy(id = UUID.randomUUID().toString()) },
        )
        val insertIdx = (safeIdx + 1).coerceAtMost(list.size)
        list.add(insertIdx, clone)
        return projectWithActiveScene(list, insertIdx)
    }

    fun renameScene(index: Int, newName: String): ProjectData {
        val list = normalizedScenes().toMutableList()
        val safeIdx = index.coerceIn(0, list.lastIndex)
        val trimmed = newName.trim().take(28)
        if (trimmed.isEmpty()) return copy(scenes = list)
        list[safeIdx] = list[safeIdx].copy(name = trimmed)
        return copy(scenes = list)
    }

    fun updateSceneBackground(index: Int, bgArgb: Long): ProjectData {
        val list = normalizedScenes().toMutableList()
        val safeIdx = index.coerceIn(0, list.lastIndex)
        list[safeIdx] = list[safeIdx].copy(backgroundColorArgb = bgArgb)
        return if (safeIdx == activeSceneIndex.coerceIn(0, list.lastIndex)) {
            copy(scenes = list, backgroundColorArgb = bgArgb)
        } else {
            copy(scenes = list)
        }
    }

    fun updateSceneTransition(index: Int, transition: SceneTransition, durationFrames: Int = 4): ProjectData {
        val list = normalizedScenes().toMutableList()
        val safeIdx = index.coerceIn(0, list.lastIndex)
        val clamped = durationFrames.coerceIn(2, 12)
        list[safeIdx] = list[safeIdx].copy(transitionOut = transition, transitionFrames = clamped)
        return if (safeIdx == activeSceneIndex.coerceIn(0, list.lastIndex)) {
            copy(scenes = list, transitionOut = transition, transitionFrames = clamped)
        } else {
            copy(scenes = list)
        }
    }

    fun updateSceneAudioMix(index: Int, fadeInMs: Long, fadeOutMs: Long, sfxMasterVolume: Float): ProjectData {
        val list = normalizedScenes().toMutableList()
        val safeIdx = index.coerceIn(0, list.lastIndex)
        val fi = fadeInMs.coerceIn(0L, 4000L)
        val fo = fadeOutMs.coerceIn(0L, 4000L)
        val sfxVol = sfxMasterVolume.coerceIn(0f, 1.5f)
        list[safeIdx] = list[safeIdx].copy(audioFadeInMs = fi, audioFadeOutMs = fo, sfxMasterVolume = sfxVol)
        return if (safeIdx == activeSceneIndex.coerceIn(0, list.lastIndex)) {
            copy(scenes = list, audioFadeInMs = fi, audioFadeOutMs = fo, sfxMasterVolume = sfxVol)
        } else {
            copy(scenes = list)
        }
    }

    fun moveScene(fromIndex: Int, toIndex: Int): ProjectData {
        val list = normalizedScenes().toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return this
        val currentId = list[activeSceneIndex.coerceIn(0, list.lastIndex)].id
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        val nextActiveIdx = list.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
        return projectWithActiveScene(list, nextActiveIdx)
    }

    fun deleteScene(index: Int): ProjectData {
        val list = normalizedScenes().toMutableList()
        if (list.size <= 1 || index !in list.indices) return this
        list.removeAt(index)
        val nextActiveIdx = activeSceneIndex.coerceAtMost(list.lastIndex)
        return projectWithActiveScene(list, nextActiveIdx)
    }

    /**
     * Expands every scene sequentially into a flat list of renderable frames (honoring holds).
     */
    fun expandAllSceneFrames(): List<ResolvedSceneFrame> {
        val list = normalizedScenes()
        return buildList {
            list.forEachIndexed { sIdx, _ ->
                val sp = projectWithActiveScene(list, sIdx)
                for (fIdx in 0 until sp.frameCount) {
                    val hold = sp.effectiveHoldForFrame(fIdx)
                    add(ResolvedSceneFrame(sceneProject = sp, localFrameIndex = fIdx, holdCount = hold))
                }
            }
        }
    }
    val effectiveLoopStart: Int
        get() = (loopInFrame ?: 0).coerceIn(0, (frameCount - 1).coerceAtLeast(0))

    val effectiveLoopEnd: Int
        get() {
            val end = (loopOutFrame ?: (frameCount - 1)).coerceIn(0, (frameCount - 1).coerceAtLeast(0))
            return end.coerceAtLeast(effectiveLoopStart)
        }

    val hasLoopRange: Boolean
        get() = loopInFrame != null || loopOutFrame != null

    /**
     * Returns the effective trimmed range (inclusive frame indices) when either the active layer
     * has an isolated per-layer trim (and [linkTrimAllLayers] is off) or the project loop range is set.
     * Returns null when no trim/loop range is active.
     */
    fun trimmedRangeForExport(activeLayerIndex: Int, linkTrimAllLayers: Boolean): Pair<Int, Int>? {
        val lastIdx = (frameCount - 1).coerceAtLeast(0)
        if (!linkTrimAllLayers) {
            val activeLayer = layers.getOrNull(activeLayerIndex)
            if (activeLayer != null && activeLayer.hasTrimRange) {
                val s = activeLayer.effectiveTrimStart(frameCount).coerceIn(0, lastIdx)
                val e = activeLayer.effectiveTrimEnd(frameCount).coerceIn(s, lastIdx)
                return s to e
            }
        }
        return if (hasLoopRange) {
            effectiveLoopStart.coerceIn(0, lastIdx) to effectiveLoopEnd.coerceIn(effectiveLoopStart, lastIdx)
        } else {
            null
        }
    }

    fun resolveExportFrameRange(
        activeLayerIndex: Int,
        linkTrimAllLayers: Boolean,
        exportTrimmedOnly: Boolean,
    ): Pair<Int, Int> {
        val lastIdx = (frameCount - 1).coerceAtLeast(0)
        if (!exportTrimmedOnly) return 0 to lastIdx
        return trimmedRangeForExport(activeLayerIndex, linkTrimAllLayers) ?: (0 to lastIdx)
    }

    /**
     * Smoothly evaluates virtual CineCam state at any frame index using surrounding keyframes.
     */
    fun evaluateCamera(frameIndex: Int): CameraKeyframe {
        if (cameraKeyframes.isEmpty()) return CameraKeyframe(frameIndex = frameIndex)
        val sorted = cameraKeyframes.sortedBy { it.frameIndex }
        if (frameIndex <= sorted.first().frameIndex) return sorted.first().copy(frameIndex = frameIndex)
        if (frameIndex >= sorted.last().frameIndex) return sorted.last().copy(frameIndex = frameIndex)

        var prev = sorted.first()
        var next = sorted.last()
        for (i in 0 until sorted.size - 1) {
            if (frameIndex in sorted[i].frameIndex..sorted[i + 1].frameIndex) {
                prev = sorted[i]
                next = sorted[i + 1]
                break
            }
        }
        val span = (next.frameIndex - prev.frameIndex).coerceAtLeast(1)
        val rawT = (frameIndex - prev.frameIndex).toFloat() / span.toFloat()
        // Smoothstep easing for cinematic camera drift
        val t = rawT * rawT * (3f - 2f * rawT)
        return CameraKeyframe(
            frameIndex = frameIndex,
            centerX = prev.centerX + (next.centerX - prev.centerX) * t,
            centerY = prev.centerY + (next.centerY - prev.centerY) * t,
            zoom = prev.zoom + (next.zoom - prev.zoom) * t,
            rotationDeg = prev.rotationDeg + (next.rotationDeg - prev.rotationDeg) * t,
        )
    }

    val hasAnimatedCamera: Boolean
        get() = cameraKeyframes.any { it.zoom != 1f || it.centerX != 0.5f || it.centerY != 0.5f || it.rotationDeg != 0f }

    fun effectiveHoldForFrame(frameIndex: Int): Int {
        if (layers.isEmpty()) return 1
        var maxHold = 1
        for (l in layers) {
            val h = l.frames.getOrNull(frameIndex)?.holdCount ?: 1
            if (h > maxHold) maxHold = h
        }
        return maxHold.coerceIn(1, 8)
    }

    val totalExpandedFrames: Int
        get() {
            var total = 0
            for (i in 0 until frameCount) total += effectiveHoldForFrame(i)
            return total.coerceAtLeast(1)
        }

    fun startExpandedIndexOf(frameIndex: Int): Int {
        var total = 0
        for (i in 0 until frameIndex.coerceIn(0, frameCount)) total += effectiveHoldForFrame(i)
        return total
    }

    val durationSeconds: Float
        get() = if (fps > 0) totalExpandedFrames.toFloat() / fps.toFloat() else 0f

    fun formattedDuration(): String {
        val totalSecs = durationSeconds
        val mins = (totalSecs / 60).toInt()
        val secs = (totalSecs % 60).toInt()
        val tenths = ((totalSecs - totalSecs.toInt()) * 10).toInt()
        return if (mins > 0) "%02d:%02d".format(mins, secs) else "00:%02d.%d".format(secs, tenths)
    }

    fun formattedShortDuration(): String {
        val totalSecs = durationSeconds
        val mins = (totalSecs / 60).toInt()
        val secs = kotlin.math.ceil(totalSecs.toDouble()).toInt().coerceAtLeast(1)
        return "%02d:%02d".format(mins, secs % 60)
    }
}

data class ExportedMovie(
    val id: String = UUID.randomUUID().toString(),
    val projectId: String,
    val title: String,
    val format: ExportFormat,
    val filePath: String,
    val thumbnailPath: String?,
    val width: Int,
    val height: Int,
    val fps: Int,
    val frameCount: Int,
    val fileSizeBytes: Long,
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun formattedSize(): String {
        return when {
            fileSizeBytes < 1024 -> "$fileSizeBytes B"
            fileSizeBytes < 1024 * 1024 -> "${"%.1f".format(fileSizeBytes / 1024f)} KB"
            else -> "${"%.2f".format(fileSizeBytes / (1024f * 1024f))} MB"
        }
    }

    fun formattedDuration(): String {
        val secs = if (fps > 0) frameCount.toFloat() / fps else 0f
        return "00:%02d".format(kotlin.math.ceil(secs.toDouble()).toInt().coerceAtLeast(1))
    }
}

data class ProjectSummary(
    val id: String,
    val title: String,
    val fps: Int,
    val frameCount: Int,
    val aspectRatio: Float,
    val backgroundColorArgb: Long,
    val thumbnailPath: String?,
    val updatedAt: Long,
    val createdAt: Long,
) {
    val durationSeconds: Float
        get() = if (fps > 0) frameCount.toFloat() / fps.toFloat() else 0f

    fun formattedDurationBadge(): String {
        val secs = durationSeconds
        val mins = (secs / 60).toInt()
        val s = kotlin.math.round(secs.toDouble()).toInt().coerceAtLeast(1)
        return "%02d:%02d · %d fps".format(mins, s % 60, fps)
    }
}
