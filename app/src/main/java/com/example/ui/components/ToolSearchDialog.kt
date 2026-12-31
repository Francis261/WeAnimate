package com.example.ui.components

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ChangeHistory
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.ControlPointDuplicate
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PanoramaFishEye
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Duration (in ms) that a searched tool's border stays highlighted after navigation.
 */
const val TOOL_SEARCH_HIGHLIGHT_DURATION_MS: Long = 5_000L
private const val TOOL_SEARCH_PREFS = "weanimate_tool_search"
private const val KEY_RECENT_TOOL_IDS = "recent_tool_ids"
private const val KEY_PINNED_TOOL_IDS = "pinned_tool_ids"
const val MAX_RECENT_TOOLS: Int = 6
const val MAX_PINNED_TOOLS: Int = 12

/**
 * Pure-Kotlin helper that moves [newId] to the front of [existing], deduplicates,
 * and caps the history at [maxCount].
 */
fun updateRecentToolIds(
    existing: List<String>,
    newId: String,
    maxCount: Int = MAX_RECENT_TOOLS,
): List<String> {
    if (newId.isBlank()) return existing.take(maxCount)
    return (listOf(newId) + existing.filter { it != newId }).take(maxCount)
}

/**
 * Pure-Kotlin helper that toggles [id] in [existing] pinned tool IDs.
 */
fun togglePinnedToolId(
    existing: List<String>,
    id: String,
    maxCount: Int = MAX_PINNED_TOOLS,
): List<String> {
    if (id.isBlank()) return existing.take(maxCount)
    return if (id in existing) {
        existing.filter { it != id }
    } else {
        (listOf(id) + existing).take(maxCount)
    }
}

fun loadRecentToolIds(context: Context): List<String> {
    val raw = context.getSharedPreferences(TOOL_SEARCH_PREFS, Context.MODE_PRIVATE)
        .getString(KEY_RECENT_TOOL_IDS, null)
        .orEmpty()
    if (raw.isBlank()) return emptyList()
    return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(MAX_RECENT_TOOLS)
}

fun recordRecentToolId(context: Context, toolId: String) {
    val updated = updateRecentToolIds(loadRecentToolIds(context), toolId)
    context.getSharedPreferences(TOOL_SEARCH_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_RECENT_TOOL_IDS, updated.joinToString(","))
        .apply()
}

fun clearRecentToolIds(context: Context) {
    context.getSharedPreferences(TOOL_SEARCH_PREFS, Context.MODE_PRIVATE)
        .edit()
        .remove(KEY_RECENT_TOOL_IDS)
        .apply()
}

fun loadPinnedToolIds(context: Context): List<String> {
    val raw = context.getSharedPreferences(TOOL_SEARCH_PREFS, Context.MODE_PRIVATE)
        .getString(KEY_PINNED_TOOL_IDS, null)
        .orEmpty()
    if (raw.isBlank()) return emptyList()
    return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(MAX_PINNED_TOOLS)
}

fun savePinnedToolIds(context: Context, ids: List<String>) {
    context.getSharedPreferences(TOOL_SEARCH_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_PINNED_TOOL_IDS, ids.take(MAX_PINNED_TOOLS).joinToString(","))
        .apply()
}

data class ToolSearchEntry(
    val id: String,
    val title: String,
    val categoryLabel: String,
    val subtitle: String,
    val keywords: List<String> = emptyList(),
    val bottomCategory: BottomBarCategory? = null,
    val icon: ImageVector? = null,
    val iconRes: Int? = null,
    val accent: Color = OnionPrevBlue,
)

/**
 * Pure-Kotlin ranked search filter across all studio tools.
 */
fun filterToolSearchEntries(entries: List<ToolSearchEntry>, query: String): List<ToolSearchEntry> {
    val clean = query.trim().lowercase()
    if (clean.isEmpty()) return entries
    val tokens = clean.split(Regex("\\s+")).filter { it.isNotEmpty() }
    return entries.mapNotNull { entry ->
        val title = entry.title.lowercase()
        val cat = entry.categoryLabel.lowercase()
        val sub = entry.subtitle.lowercase()
        val kw = entry.keywords.joinToString(" ").lowercase()
        val haystack = "$title $cat $sub $kw"
        if (!tokens.all { haystack.contains(it) }) return@mapNotNull null

        val score = when {
            title == clean -> 0
            title.startsWith(clean) -> 1
            title.contains(clean) -> 2
            kw.contains(clean) -> 3
            cat.contains(clean) -> 4
            else -> 5
        }
        entry to score
    }.sortedWith(compareBy({ it.second }, { it.first.title.lowercase() })).map { it.first }
}

fun buildStudioToolCatalog(): List<ToolSearchEntry> = listOf(
    // Draw & Brushes
    ToolSearchEntry("draw_brush", "Draw / Brush", "Draw", "Freehand pen, ink, marker & pencil", listOf("pen", "pencil", "paint", "sketch", "ink"), BottomBarCategory.DRAW, Icons.Rounded.Edit, accent = BrandPink),
    ToolSearchEntry("draw_brushes", "Brushes Library", "Draw", "Browse all brush tips & custom presets", listOf("preset", "tip", "texture", "charcoal", "watercolor"), BottomBarCategory.DRAW, Icons.Rounded.Brush, accent = BrandPink),
    ToolSearchEntry("draw_eraser", "Eraser", "Draw", "Erase strokes on the active layer", listOf("remove", "rub", "clear"), BottomBarCategory.DRAW, Icons.Rounded.AutoFixNormal, accent = BrandPink),
    ToolSearchEntry("draw_ruler", "Ruler", "Draw", "Draggable straight-edge guide with rotation handles", listOf("straight", "edge", "line guide", "snap", "angle"), BottomBarCategory.DRAW, Icons.Rounded.Straighten, accent = OnionPrevBlue),
    ToolSearchEntry("draw_blur", "Blur Brush", "Draw", "Soften underlying layer pixels & edges", listOf("soften", "gaussian", "smooth", "fade", "defocus"), BottomBarCategory.DRAW, Icons.Rounded.BlurOn, accent = OnionPrevBlue),
    ToolSearchEntry("draw_smudge", "Smudge", "Draw", "Drag & blend pixels along your stroke", listOf("blend", "smear", "finger"), BottomBarCategory.DRAW, Icons.Rounded.Gesture, accent = OnionPrevBlue),
    ToolSearchEntry("draw_cleanup", "Stroke Cleanup", "Draw", "Smooth jitter & simplify drawn strokes", listOf("tidy", "polish", "vector", "smooth"), BottomBarCategory.DRAW, Icons.Rounded.CleaningServices),
    ToolSearchEntry("draw_radial", "Quick Wheel", "Draw", "Open radial shortcut wheel", listOf("radial", "menu", "shortcut"), BottomBarCategory.DRAW, Icons.Rounded.TouchApp),

    // Shapes
    ToolSearchEntry("cat_shapes", "Shapes", "Shapes", "Draw clean geometric shapes", listOf("geometry", "vector"), null, Icons.Rounded.Category),
    ToolSearchEntry("shape_oval", "Circle / Oval", "Shapes", "Draw circles and ellipses", listOf("ellipse", "round", "ball"), BottomBarCategory.SHAPES, Icons.Rounded.PanoramaFishEye),
    ToolSearchEntry("shape_rect", "Square / Rectangle", "Shapes", "Draw boxes and rectangles", listOf("box", "rect"), BottomBarCategory.SHAPES, Icons.Rounded.CropSquare),
    ToolSearchEntry("shape_line", "Line", "Shapes", "Draw crisp straight segments", listOf("segment", "straight"), BottomBarCategory.SHAPES, Icons.Rounded.HorizontalRule),
    ToolSearchEntry("shape_tri", "Triangle", "Shapes", "Draw 3-sided polygon shapes", listOf("polygon"), BottomBarCategory.SHAPES, Icons.Rounded.ChangeHistory),
    ToolSearchEntry("shape_star", "Star", "Shapes", "Draw star shapes", listOf("spark"), BottomBarCategory.SHAPES, Icons.Rounded.Star),
    ToolSearchEntry("shape_arrow", "Arrow", "Shapes", "Draw directional arrows", listOf("pointer"), BottomBarCategory.SHAPES, Icons.AutoMirrored.Rounded.ArrowForward),
    ToolSearchEntry("shape_fill", "Filled / Outline Toggle", "Shapes", "Switch shapes between solid fill and outline", listOf("solid", "stroke"), BottomBarCategory.SHAPES, Icons.Rounded.FormatColorFill),
    ToolSearchEntry("shape_grad", "Shape Gradient", "Shapes", "Cycle linear or radial shape gradient", listOf("gradient", "fade"), BottomBarCategory.SHAPES, Icons.Rounded.Gradient),

    // Select & Transform
    ToolSearchEntry("sel_stroke", "Select / Move Stroke", "Select", "Tap, move, resize or rotate strokes", listOf("move", "transform", "drag", "resize", "rotate", "pick"), BottomBarCategory.SELECT, Icons.Rounded.NearMe),
    ToolSearchEntry("sel_lasso", "Lasso Select", "Select", "Circle multiple strokes to select together", listOf("freehand select", "multi", "group"), BottomBarCategory.SELECT, Icons.Rounded.Gesture),
    ToolSearchEntry("sel_layer", "Select Layer Content", "Select", "Transform the whole active layer", listOf("layer move", "whole"), BottomBarCategory.SELECT, Icons.Rounded.SelectAll),
    ToolSearchEntry("sel_symbols", "Symbols Library", "Select", "Save & reuse props, rigs and poses", listOf("stamp", "reuse", "pose"), BottomBarCategory.SELECT, Icons.Rounded.LibraryAdd),

    // Text Studio
    ToolSearchEntry("txt_add", "Add Text", "Text", "Insert styled text onto the canvas", listOf("caption", "title", "type", "label"), BottomBarCategory.TEXT, Icons.Rounded.Add, accent = BrandPink),
    ToolSearchEntry("txt_fonts", "Text Fonts", "Text", "Choose display, comic & handwriting fonts", listOf("font", "typography", "letter"), BottomBarCategory.TEXT, Icons.Rounded.FontDownload),
    ToolSearchEntry("txt_styles", "Text Styles", "Text", "Bold, outline, shadow & alignment presets", listOf("bold", "style", "outline"), BottomBarCategory.TEXT, Icons.Rounded.FormatBold),
    ToolSearchEntry("txt_effects", "Text Effects", "Text", "Neon glow, comic burst & 3D effects", listOf("glow", "fx", "neon"), BottomBarCategory.TEXT, Icons.Rounded.AutoFixHigh),
    ToolSearchEntry("txt_motion", "Text FX & Motion", "Text", "Spacing, tilt & motion curve controls", listOf("spacing", "rotate", "curve"), BottomBarCategory.TEXT, Icons.Rounded.Tune),
    ToolSearchEntry("txt_anim", "Animate Text", "Text", "Wave, bounce, pop & typewriter animations", listOf("kinetic", "bounce", "typewriter"), BottomBarCategory.TEXT, Icons.Rounded.Animation, accent = OnionPrevBlue),
    ToolSearchEntry("txt_tts", "Text to Audio", "Text", "Speak captions into a voice track", listOf("voice", "tts", "speech"), BottomBarCategory.TEXT, Icons.Rounded.RecordVoiceOver),
    ToolSearchEntry("txt_ai_fx", "AI Text FX", "Text", "Generate styled text treatments with AI", listOf("gemini", "smart text"), BottomBarCategory.TEXT, Icons.Rounded.AutoAwesome, accent = BrandPink),
    ToolSearchEntry("txt_dup", "Duplicate Text", "Text", "Clone the selected text element", listOf("clone", "copy text"), BottomBarCategory.TEXT, Icons.Rounded.ControlPointDuplicate),

    // Color & Fill
    ToolSearchEntry("col_fill", "Fill Bucket", "Color", "Flood-fill enclosed areas with color", listOf("paint bucket", "pour", "flood"), BottomBarCategory.COLOR, Icons.Rounded.FormatColorFill),
    ToolSearchEntry("col_pick", "Eyedropper / Picker", "Color", "Sample any color straight from canvas", listOf("dropper", "sample", "color pick"), BottomBarCategory.COLOR, Icons.Rounded.Colorize),
    ToolSearchEntry("col_wheel", "Color Wheel", "Color", "Open HSV color picker & swatches", listOf("rgb", "hsv", "hex", "swatch"), BottomBarCategory.COLOR, Icons.Rounded.Palette, accent = BrandPink),
    ToolSearchEntry("col_palettes", "Palette Sets", "Color", "Manage saved color themes & harmonies", listOf("theme", "harmony", "swatches"), BottomBarCategory.COLOR, Icons.Rounded.LibraryAdd),

    // Assets
    ToolSearchEntry("asset_mine", "My Assets", "Asset", "Saved reusable drawings & sprites", listOf("saved", "library"), BottomBarCategory.ASSET, Icons.Rounded.LibraryAdd),
    ToolSearchEntry("asset_library", "Asset Library", "Asset", "Built-in characters, props & backgrounds", listOf("props", "pack", "template"), BottomBarCategory.ASSET, Icons.Rounded.Widgets, accent = BrandPink),
    ToolSearchEntry("asset_ai", "AI Asset Generator", "Asset", "Create props & backgrounds with AI", listOf("generate", "image", "sprite"), BottomBarCategory.ASSET, Icons.Rounded.AutoAwesome, accent = OnionPrevBlue),

    // Stage & Guides
    ToolSearchEntry("stg_onion", "Onion Skin", "Stage", "Show ghosted previous & next frames", listOf("ghost", "trace", "previous", "next", "onion"), BottomBarCategory.STAGE, iconRes = R.drawable.ic_onion_skin, accent = OnionPrevBlue),
    ToolSearchEntry("stg_layers", "Layers", "Stage", "Add, reorder, blend & lock layers", listOf("stack", "blend", "mask", "alpha"), BottomBarCategory.STAGE, Icons.Rounded.Layers),
    ToolSearchEntry("stg_guides", "Guides", "Stage", "Ruler, Ellipse & 1-pt / 2-pt Perspective guides", listOf("perspective", "ellipse", "horizon", "vp", "snap"), BottomBarCategory.STAGE, Icons.Rounded.Straighten, accent = OnionPrevBlue),
    ToolSearchEntry("stg_cam", "Camera", "Stage", "Animate camera zoom, pan & rotation keyframes", listOf("zoom", "pan", "viewfinder", "shot"), BottomBarCategory.STAGE, Icons.Rounded.Videocam),
    ToolSearchEntry("stg_rig", "Puppet Rig", "Stage", "Connect parent-child bones for limb animation", listOf("bone", "skeleton", "pivot", "joint"), BottomBarCategory.STAGE, Icons.Rounded.Timeline),
    ToolSearchEntry("stg_anim_lab", "Animation Lab", "Stage", "Rigging, IK, Weight Brush, Path points, Notes, Inspect & SVG/Godot export", listOf("lab", "anim lab", "skeleton", "ik", "weight", "brush", "path", "notes", "annotations", "inspect", "silhouette", "contact sheet", "loop seam", "clips", "qc", "svg", "godot", "semantic tween"), BottomBarCategory.STAGE, Icons.Rounded.AccessibilityNew, accent = Color(0xFF00E5A3)),
    ToolSearchEntry("stg_heatmap", "Motion Heatmap", "Stage", "Visualize movement intensity across frames", listOf("speed", "arc", "motion"), BottomBarCategory.STAGE, Icons.Rounded.Whatshot),
    ToolSearchEntry("stg_mini", "Mini Preview", "Stage", "Floating live loop playback window", listOf("pip", "loop preview"), BottomBarCategory.STAGE, Icons.Rounded.PictureInPictureAlt),
    ToolSearchEntry("stg_cycle", "Cycle Guide", "Stage", "Walk, run & bounce pose templates", listOf("walk", "run", "reference"), BottomBarCategory.STAGE, Icons.Rounded.DirectionsRun),
    ToolSearchEntry("stg_cleanup", "Layer Cleanup", "Stage", "Merge, flatten & trim empty frames", listOf("merge", "flatten", "trim"), BottomBarCategory.STAGE, Icons.Rounded.CleaningServices),

    // Effects/FX
    ToolSearchEntry("cat_fx", "Effects/FX", "Effects/FX", "Open all Adjust, Enhance, Perspective, Disperse, Reflect & FX tools", listOf("fx", "effects", "studio", "filter", "grade"), BottomBarCategory.FX, Icons.Rounded.AutoFixHigh, accent = Color(0xFFFFB800)),
    ToolSearchEntry("fx_adjust", "Adjust Colors & Tone", "Effects/FX", "Brightness, contrast, clarity, saturation, shadows, highlights, temp & hue", listOf("adjust", "brightness", "contrast", "clarity", "saturation", "shadow", "highlights", "temp", "temperature", "warmth", "hue", "color"), BottomBarCategory.FX, Icons.Rounded.Tune, accent = Color(0xFFFFB800)),
    ToolSearchEntry("fx_enhance", "Enhance & Presets", "Effects/FX", "One-tap Auto, Vivid, Crisp Ink, Warm, Cool, Dreamy & Noir looks", listOf("enhance", "auto", "preset", "filter", "vivid", "noir", "cinematic", "polish"), BottomBarCategory.FX, Icons.Rounded.AutoAwesome, accent = Color(0xFFFFB800)),
    ToolSearchEntry("fx_perspective", "Perspective Warp", "Effects/FX", "3D keystone tilt, skew & permanent vector selection warp", listOf("perspective", "tilt", "skew", "warp", "distort", "keystone", "3d"), BottomBarCategory.FX, Icons.Rounded.Transform, accent = OnionPrevBlue),
    ToolSearchEntry("fx_dispersion", "Dispersion / Shatter", "Effects/FX", "Break drawings into drifting shards, dust, pixels or sparks", listOf("dispersion", "dispension", "shatter", "scatter", "disintegrate", "particles", "dust", "shards"), BottomBarCategory.FX, Icons.Rounded.Grain, accent = BrandPink),
    ToolSearchEntry("fx_reflection", "Mirror Reflection", "Effects/FX", "Glossy mirror reflection with fade, blur & water ripples", listOf("reflection", "mirror", "water", "ripple", "gloss", "shadow reflection"), BottomBarCategory.FX, Icons.Rounded.Flip, accent = OnionPrevBlue),
    ToolSearchEntry("fx_optics", "Optics, Glow & Shadow", "Effects/FX", "Neon glow, drop shadow, vignette, chromatic shift & pixelate", listOf("optics", "glow", "shadow", "vignette", "chromatic", "pixelate", "blur"), BottomBarCategory.FX, Icons.Rounded.BlurOn),
    ToolSearchEntry("stg_fx", "Layer FX Inspector", "Effects/FX", "Quick side-dock controls for layer shadow, glow & grade", listOf("shadow", "grade", "filter", "layer fx"), BottomBarCategory.FX, Icons.Rounded.Layers),
    ToolSearchEntry("stg_look", "Finishing Look", "Effects/FX", "Cinematic tint, vignette & film grain", listOf("vignette", "grain", "grade"), BottomBarCategory.FX, Icons.Rounded.MovieFilter),
    ToolSearchEntry("stg_burst", "Action Burst", "Effects/FX", "Generate speed lines & impact flashes", listOf("impact", "anime", "speed lines"), BottomBarCategory.FX, Icons.Rounded.Bolt),
    ToolSearchEntry("stg_cel", "Cel Shade", "Effects/FX", "Add crisp toon lighting & rim shadows", listOf("shading", "toon", "light"), BottomBarCategory.FX, Icons.Rounded.WbSunny),
    ToolSearchEntry("stg_particles", "Particles & Weather", "Effects/FX", "Add rain, snow, sparks & dust bursts", listOf("rain", "snow", "spark", "fx"), BottomBarCategory.FX, Icons.Rounded.AutoFixHigh),

    // Timeline & Frames
    ToolSearchEntry("tl_clone_frame", "Clone / Duplicate Frame", "Timeline", "Create an editable duplicate of this frame", listOf("clone", "duplicate", "copy frame", "repeat frame"), null, Icons.Rounded.ControlPointDuplicate, accent = OnionPrevBlue),
    ToolSearchEntry("tl_scenes", "Scenes Manager", "Timeline", "Organize multiple scenes & transitions", listOf("shot", "cut", "sequence"), BottomBarCategory.TIMELINE, Icons.Rounded.MovieFilter, accent = OnionPrevBlue),
    ToolSearchEntry("tl_xsheet", "Exposure Sheet (X-Sheet)", "Timeline", "Spreadsheet view of frame timing & holds", listOf("timing", "holds", "chart"), BottomBarCategory.TIMELINE, Icons.Rounded.TableChart),
    ToolSearchEntry("tl_story", "Storyboard", "Timeline", "Review, reorder & duplicate shots", listOf("board", "shots", "thumbnails"), BottomBarCategory.TIMELINE, Icons.Rounded.GridOn),
    ToolSearchEntry("tl_marker", "Scene Marker", "Timeline", "Pin notes & beats on timeline frames", listOf("pin", "note", "cue"), BottomBarCategory.TIMELINE, Icons.Rounded.Bookmark),
    ToolSearchEntry("tl_beats", "Beat Sync", "Timeline", "Sync animation hits to audio beats", listOf("bpm", "music", "rhythm"), BottomBarCategory.TIMELINE, Icons.Rounded.GraphicEq),
    ToolSearchEntry("tl_tween", "Auto Tween", "Timeline", "Generate in-between motion frames", listOf("inbetween", "interpolate", "smooth"), BottomBarCategory.TIMELINE, Icons.Rounded.AutoGraph, accent = BrandPink),
    ToolSearchEntry("tl_squash", "Squash & Stretch", "Timeline", "Apply classic elastic bounce deformation", listOf("bounce", "elastic"), BottomBarCategory.TIMELINE, Icons.Rounded.Speed),
    ToolSearchEntry("tl_transitions", "Transitions FX", "Timeline", "Fade, wipe & slide between scenes", listOf("fade", "wipe", "cut"), BottomBarCategory.TIMELINE, Icons.Rounded.MovieFilter),
    ToolSearchEntry("tl_motion", "Motion Path", "Timeline", "Edit curved trajectories between keyframes", listOf("path", "arc", "curve"), BottomBarCategory.TIMELINE, Icons.Rounded.AutoAwesome),
    ToolSearchEntry("tl_loop", "Loop Checker", "Timeline", "Check seamless first-to-last frame looping", listOf("seam", "cycle"), BottomBarCategory.TIMELINE, Icons.Rounded.Repeat),
    ToolSearchEntry("tl_stats", "Project Stats", "Timeline", "Frame counts, strokes & runtime summary", listOf("info", "duration", "count"), BottomBarCategory.TIMELINE, Icons.Rounded.Analytics),
    ToolSearchEntry("tl_history", "Action History", "Timeline", "Jump back through recent edits", listOf("undo", "redo", "log"), BottomBarCategory.TIMELINE, Icons.Rounded.History),
    ToolSearchEntry("tl_ref", "Reference Window", "Timeline", "Floating image reference overlay", listOf("ref", "trace", "image"), BottomBarCategory.TIMELINE, Icons.Rounded.PictureInPictureAlt),

    // Media & Audio
    ToolSearchEntry("med_audio", "Audio Track", "Media", "Import music or record voiceover", listOf("sound", "voice", "mic", "music"), BottomBarCategory.MEDIA, Icons.Rounded.MusicNote),
    ToolSearchEntry("med_sfx", "Sound Effects (SFX)", "Media", "Add synthesized foley & punch sounds", listOf("foley", "bang", "whoosh"), BottomBarCategory.MEDIA, Icons.Rounded.VolumeUp),
    ToolSearchEntry("med_lipsync", "Lip-Sync", "Media", "Auto mouth shapes driven by voice audio", listOf("mouth", "talk", "dialog"), BottomBarCategory.MEDIA, Icons.Rounded.RecordVoiceOver),
    ToolSearchEntry("med_photo", "Photo Background", "Media", "Place a photo from your device behind layers", listOf("image", "import", "background", "bg"), BottomBarCategory.MEDIA, Icons.Rounded.Image),
    ToolSearchEntry("med_trace", "Video Trace (Rotoscope)", "Media", "Import a clip to trace frame-by-frame", listOf("rotoscope", "video", "clip"), BottomBarCategory.MEDIA, Icons.Rounded.MovieFilter),

    // Studio & Workspace
    ToolSearchEntry("rail_drawing_controller", "Drawing Controller", "Studio", "On-screen mouse, joystick, touchpad or D-pad", listOf("gamepad", "joystick", "mouse", "touchpad", "dpad", "cursor"), null, Icons.Rounded.Gamepad, accent = BrandPink),
    ToolSearchEntry("cat_ai", "AI Studio", "Studio", "Chat coach, tween ideas & smart edits", listOf("assistant", "gemini", "coach", "chat"), null, Icons.Rounded.AutoAwesome, accent = BrandPink),
    ToolSearchEntry("smart_studio", "Smart Studio", "Studio", "Editable blueprints, part animation & unified scene lighting", listOf("blueprint", "object", "car", "house", "tree", "animate", "blink", "drive", "lighting", "sunset", "shadow"), null, Icons.Rounded.AutoAwesome, accent = BrandPink),
    ToolSearchEntry("top_grid", "Grid Toggle", "Studio", "Show or hide canvas alignment grid", listOf("grid", "align", "graph"), null, Icons.Rounded.GridOn),
    ToolSearchEntry("spatial_grid", "AI Spatial Grid", "Studio", "Configure numbered adaptive grid overlay (editor-only)", listOf("spatial", "grid", "cells", "ai", "numbers", "occupancy", "bounds"), null, Icons.Rounded.GridOn, accent = BrandPink),
    ToolSearchEntry("top_flip", "Flip Canvas", "Studio", "Mirror canvas horizontally to check proportions", listOf("mirror", "horizontal"), null, Icons.Rounded.Flip),
    ToolSearchEntry("rail_fullscreen", "Full Screen Canvas", "Studio", "Hide panels for distraction-free drawing", listOf("maximize", "zen", "expand"), null, Icons.Rounded.OpenInFull),
    ToolSearchEntry("editor_export_button", "Export Animation", "Studio", "Render MP4, GIF, sprite sheet or contact sheet", listOf("save", "share", "mp4", "gif", "render", "video"), null, Icons.Rounded.Upload, accent = BrandPink),
)

@Composable
fun ToolSearchDialog(
    onDismiss: () -> Unit,
    onSelectTool: (ToolSearchEntry) -> Unit,
) {
    val context = LocalContext.current
    val catalog = remember { buildStudioToolCatalog() }
    var recentIds by remember(context) { mutableStateOf(loadRecentToolIds(context)) }
    var pinnedIds by remember(context) { mutableStateOf(loadPinnedToolIds(context)) }
    val pinnedSet = remember(pinnedIds) { pinnedIds.toSet() }
    val pinnedEntries = remember(pinnedIds, catalog) {
        val byId = catalog.associateBy { it.id }
        pinnedIds.mapNotNull { byId[it] }
    }
    val recentEntries = remember(recentIds, catalog) {
        val byId = catalog.associateBy { it.id }
        recentIds.mapNotNull { byId[it] }
    }
    var query by remember { mutableStateOf("") }
    val results = remember(query, catalog) { filterToolSearchEntries(catalog, query) }
    val focusRequester = remember { FocusRequester() }

    val launchEntry: (ToolSearchEntry) -> Unit = { entry ->
        recordRecentToolId(context, entry.id)
        recentIds = updateRecentToolIds(recentIds, entry.id)
        onSelectTool(entry)
    }
    val togglePin: (String) -> Unit = { id ->
        val updated = togglePinnedToolId(pinnedIds, id)
        pinnedIds = updated
        savePinnedToolIds(context, updated)
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
            shadowElevation = 16.dp,
            modifier = Modifier
                .widthIn(max = 620.dp)
                .fillMaxWidth(0.92f)
                .heightIn(max = 580.dp)
                .testTag("tool_search_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = OnionPrevBlue,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Search Tools",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                        )
                        Text(
                            text = "Jump straight to any tool — it glows for 5 seconds",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("tool_search_close"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close Search",
                            tint = TextSecondary,
                        )
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search ruler, onion, blur, clone, export…", color = TextSecondary, fontSize = 13.sp) },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = TextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = { results.firstOrNull()?.let(launchEntry) },
                    ),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OnionPrevBlue,
                        unfocusedBorderColor = StudioOutline,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = StudioSurfaceHigh,
                        unfocusedContainerColor = StudioSurfaceHigh,
                        cursorColor = OnionPrevBlue,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onPreviewKeyEvent { ev ->
                            if (ev.type == KeyEventType.KeyDown &&
                                (ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                            ) {
                                val top = results.firstOrNull()
                                if (top != null) {
                                    launchEntry(top)
                                    true
                                } else {
                                    false
                                }
                            } else {
                                false
                            }
                        }
                        .testTag("tool_search_input"),
                )

                Text(
                    text = if (query.isBlank()) "${results.size} TOOLS · Press Enter to jump" else "${results.size} MATCH${if (results.size == 1) "" else "ES"} · Enter opens top match",
                    fontSize = 10.sp,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary,
                )

                if (results.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "No tools match \"$query\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (query.isBlank() && pinnedEntries.isNotEmpty()) {
                            item(key = "pinned_header") {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Star,
                                        contentDescription = null,
                                        tint = Color(0xFFFFD166),
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = "PINNED TOOLS",
                                        fontSize = 10.sp,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFFFD166),
                                    )
                                }
                            }
                            items(pinnedEntries, key = { "pinned_${it.id}" }) { entry ->
                                ToolSearchResultRow(
                                    entry = entry,
                                    isRecent = false,
                                    isPinned = true,
                                    onTogglePin = { togglePin(entry.id) },
                                    onClick = { launchEntry(entry) },
                                    tagOverride = "tool_search_pinned_${entry.id}",
                                )
                            }
                        }
                        if (query.isBlank() && recentEntries.isNotEmpty()) {
                            item(key = "recent_header") {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 0.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.History,
                                            contentDescription = null,
                                            tint = BrandPink,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = "RECENT TOOLS",
                                            fontSize = 10.sp,
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            color = BrandPink,
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            clearRecentToolIds(context)
                                            recentIds = emptyList()
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("tool_search_clear_recent"),
                                    ) {
                                        Text(
                                            text = "Clear",
                                            fontSize = 11.sp,
                                            color = TextSecondary,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                            items(recentEntries, key = { "recent_${it.id}" }) { entry ->
                                ToolSearchResultRow(
                                    entry = entry,
                                    isRecent = true,
                                    isPinned = entry.id in pinnedSet,
                                    onTogglePin = { togglePin(entry.id) },
                                    onClick = { launchEntry(entry) },
                                )
                            }
                        }
                        if (query.isBlank() && (pinnedEntries.isNotEmpty() || recentEntries.isNotEmpty())) {
                            item(key = "all_tools_header") {
                                Text(
                                    text = "ALL TOOLS",
                                    fontSize = 10.sp,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                                )
                            }
                        }
                        items(results, key = { it.id }) { entry ->
                            ToolSearchResultRow(
                                entry = entry,
                                isRecent = false,
                                isPinned = entry.id in pinnedSet,
                                onTogglePin = { togglePin(entry.id) },
                                onClick = { launchEntry(entry) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolSearchResultRow(
    entry: ToolSearchEntry,
    isRecent: Boolean,
    isPinned: Boolean,
    onTogglePin: () -> Unit,
    onClick: () -> Unit,
    tagOverride: String? = null,
) {
    val resolvedIcon = entry.iconRes?.let { ImageVector.vectorResource(it) } ?: entry.icon
    val resolvedTag = tagOverride ?: if (isRecent) "tool_search_recent_${entry.id}" else "tool_search_result_${entry.id}"
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = StudioSurfaceHigh,
        border = BorderStroke(
            width = 1.dp,
            color = when {
                isPinned -> Color(0xFFFFD166).copy(alpha = 0.55f)
                isRecent -> BrandPink.copy(alpha = 0.42f)
                else -> StudioOutline.copy(alpha = 0.65f)
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(resolvedTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(entry.accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                if (resolvedIcon != null) {
                    Icon(
                        imageVector = resolvedIcon,
                        contentDescription = null,
                        tint = entry.accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = entry.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(6.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = StudioSurface,
            ) {
                Text(
                    text = if (isRecent) "Recent" else entry.categoryLabel,
                    fontSize = 10.sp,
                    fontFamily = MonoFontFamily,
                    color = if (isRecent) BrandPink else entry.accent,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }
            IconButton(
                onClick = onTogglePin,
                modifier = Modifier.testTag("tool_search_pin_${entry.id}"),
            ) {
                Icon(
                    imageVector = if (isPinned) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = if (isPinned) "Unpin ${entry.title}" else "Pin ${entry.title}",
                    tint = if (isPinned) Color(0xFFFFD166) else TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
