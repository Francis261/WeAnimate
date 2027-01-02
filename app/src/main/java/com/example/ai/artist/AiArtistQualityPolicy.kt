package com.example.ai.artist

import com.example.ai.AiChatMode
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.ProjectData
import kotlin.math.cos
import kotlin.math.sin

/**
 * Axis-aligned normalized bounding box [0..1] for rendered layer geometry on a frame.
 */
data class NormalizedBounds(
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
) {
    val height: Float get() = (maxY - minY).coerceAtLeast(0f)
    val width: Float get() = (maxX - minX).coerceAtLeast(0f)
    val centerX: Float get() = (minX + maxX) * 0.5f
    val centerY: Float get() = (minY + maxY) * 0.5f
}

/**
 * Pure Kotlin quality & scene-integration policy for the unified Native AI Artist pipeline:
 * - Detects static prop/backdrop layers so they span all frames and sit behind foreground animation.
 * - Flags sparse 1-2 stroke placeholder draws and forces bounded self-inspection retries.
 * - Computes exact world-space bounding boxes matching `CanvasRenderer`'s transform order.
 */
object AiArtistQualityPolicy {

    const val MAX_QUALITY_RETRIES = 2

    private val BACKDROP_TOKENS = listOf(
        "background", "backdrop", "sky", "horizon", "sunset", "night sky", "starfield",
        "meadow", "landscape", "scenery", "forest", "ocean", "beach", "desert", "cityscape",
    )

    private val STATIC_PROP_TOKENS = listOf(
        "table", "desk", "floor", "ground", "stage", "platform", "surface", "wall", "room",
        "window", "door", "shelf", "counter", "bench", "chair", "couch", "sofa", "bed",
        "bridge", "road", "street", "sidewalk", "mountain", "hill", "building", "house",
    )

    private val ANIMATED_OR_FX_EXCLUSIONS = listOf(
        "ball", "bounce", "bouncing", "jump", "run", "walk", "hero", "character",
        "spark", "fx", "burst", "particle", "dust", "smoke", "splash", "smear",
        "flash", "explosion", "motion", "anim", "bird", "rain", "snow", "confetti",
    )

    private val SPARSE_EXEMPT_TOKENS = listOf(
        "shadow", "contact", "glow", "rim", "highlight", "tint", "grain", "vignette",
        "label", "title", "text", "caption", "subtitle", "guide", "particle", "flash",
        "spark", "speedline", "speed line", "dust", "smoke", "lineart guide", "horizon guide",
    )

    fun isBackdropLayerName(layerName: String): Boolean {
        val clean = layerName.trim().lowercase()
        if (clean.isEmpty()) return false
        if (clean == "bg" || clean.startsWith("bg ") || clean.endsWith(" bg") || clean.contains(" bg ")) {
            return true
        }
        return BACKDROP_TOKENS.any { it in clean }
    }

    fun isStaticPropOrBackdropLayer(layerName: String): Boolean {
        if (isBackdropLayerName(layerName)) return true
        val clean = layerName.trim().lowercase()
        if (clean.isEmpty()) return false
        if (ANIMATED_OR_FX_EXCLUSIONS.any { it in clean }) return false
        return STATIC_PROP_TOKENS.any { it in clean }
    }

    /**
     * Picks the right z-order index for inserting a newly drawn static prop or backdrop:
     * - Pure backdrops go at index 0 (very bottom).
     * - Static props (e.g. table, desk, platform) go ABOVE existing backdrop layers so they stay
     *   visible, and BELOW foreground animated layers so moving subjects bounce/walk in front.
     */
    fun findInsertIndexForStaticLayer(existingLayers: List<LayerData>, layerName: String): Int {
        if (existingLayers.isEmpty()) return 0
        if (isBackdropLayerName(layerName)) return 0
        var insertAt = 0
        while (insertAt < existingLayers.size) {
            val l = existingLayers[insertAt]
            val isBg = isBackdropLayerName(l.name) ||
                (!l.staticImagePath.isNullOrBlank() && l.name.lowercase().contains("bg"))
            if (isBg) insertAt++ else break
        }
        return insertAt.coerceIn(0, existingLayers.size)
    }

    /**
     * Classifies how a layer is allowed to change between frames.
     *
     * Static environment layers (backdrop, ground, table, room, sky) must keep identical
     * artwork on every frame. Animated subjects move. Everything else is treated as static
     * so that a drifting background is caught instead of silently accepted.
     */
    fun classifyLayerMotion(layerName: String, layerPurpose: String = "", layerRole: String = ""): SceneObjectMotion {
        val purpose = layerPurpose.trim().uppercase()
        val role = layerRole.trim().uppercase()
        if (purpose == "FX" || role == "FX" || purpose == "EFFECT" || role == "EFFECT") {
            return SceneObjectMotion.ANIMATED
        }
        if (purpose == "BACKGROUND" || role == "BACKGROUND" || purpose == "ENVIRONMENT" || role == "ENVIRONMENT") {
            return SceneObjectMotion.STATIC
        }
        val lower = layerName.trim().lowercase()
        if (lower.isEmpty()) return SceneObjectMotion.ANIMATED
        if (isBackdropLayerName(lower)) return SceneObjectMotion.STATIC
        if (ANIMATED_OR_FX_EXCLUSIONS.any { it in lower }) return SceneObjectMotion.ANIMATED
        if (STATIC_PROP_TOKENS.any { it in lower }) return SceneObjectMotion.STATIC
        return SceneObjectMotion.ANIMATED
    }

    /**
     * True when a layer holds environment artwork that should stay identical across frames.
     */
    fun isStaticEnvironmentLayer(layerName: String, layerPurpose: String = "", layerRole: String = ""): Boolean =
        classifyLayerMotion(layerName, layerPurpose, layerRole) == SceneObjectMotion.STATIC

    fun isExemptFromSparseWarning(call: ArtistNativeToolCall): Boolean {
        val lower = call.layerName.trim().lowercase()
        if (SPARSE_EXEMPT_TOKENS.any { it in lower }) return true
        if (call.elements.isNotEmpty() && call.elements.all { it.shape.equals("TEXT", ignoreCase = true) }) {
            return true
        }
        return false
    }

    fun isWireframePropDraw(call: ArtistNativeToolCall): Boolean {
        if (call.tool != ArtistNativeToolKind.DRAW_ELEMENTS || call.elements.isEmpty()) return false
        val name = call.layerName.trim()
        if (isExemptFromSparseWarning(call)) return false
        val hasFilled = call.elements.any { it.filled || it.fillHex.isNotBlank() }
        val elementText = call.elements.joinToString(" ") { "${it.label} ${it.partId} ${it.groupTag}".lowercase() }
        val mentionsProp = STATIC_PROP_TOKENS.any { it in name.lowercase() || it in elementText }
        val isBackdrop = isBackdropLayerName(name)
        if (!mentionsProp && (!isStaticPropOrBackdropLayer(name) || isBackdrop)) return false
        if (!hasFilled && (mentionsProp || !isBackdrop)) return true
        val lower = "$name $elementText".lowercase()
        if ("table" in lower || "desk" in lower || "chair" in lower) {
            var minY = Float.POSITIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            call.elements.forEach { el ->
                el.points.forEach { p ->
                    if (p.y < minY) minY = p.y
                    if (p.y > maxY) maxY = p.y
                }
            }
            if (minY.isFinite() && maxY.isFinite() && (maxY - minY) < 0.12f) return true
        }
        return false
    }

    fun detectSparseDrawCalls(calls: List<ArtistNativeToolCall>): List<ArtistNativeToolCall> =
        calls.filter { call ->
            call.tool == ArtistNativeToolKind.DRAW_ELEMENTS &&
                !isExemptFromSparseWarning(call) &&
                (call.elements.size in 1..2 || isWireframePropDraw(call))
        }

    fun buildSparseDrawWarnings(sparseCalls: List<ArtistNativeToolCall>): List<String> =
        sparseCalls.map { call ->
            val name = call.layerName.ifBlank { "AI Art" }
            val lower = name.lowercase()
            val craftTip = when {
                "table" in lower || "desk" in lower ->
                    "Use PLACE_STUDIO_PROP with preset=\"${if ("desk" in lower) "DESK" else "WOODEN_TABLE"}\", centerX=0.50, centerY=0.66, scaleX=0.58, and alignLayerName set to the existing animated layer so it renders a solid 3D perspective wooden table with legs, bevels, wood grain, and shadows AND seats the existing subject right on top!"
                "chair" in lower || "stool" in lower ->
                    "Use PLACE_STUDIO_PROP with preset=\"${if ("stool" in lower) "STOOL" else "CHAIR"}\", centerX=0.50, centerY=0.66."
                "floor" in lower || "ground" in lower || "stage" in lower || "platform" in lower ->
                    "Use PLACE_STUDIO_PROP with preset=\"PLATFORM\", centerX=0.50, centerY=0.68, scaleX=0.70 (or PAINT_ANIME_BACKDROP for a full room/scene)."
                "car" in lower || "vehicle" in lower || "auto" in lower ->
                    "Use PLACE_OBJECT_BLUEPRINT with preset=\"CAR\" for accurate body, roof, windows, wheels, headlights, and shadow, then customize/refine it."
                "house" in lower || "home" in lower || "cottage" in lower || "building" in lower ->
                    "Use PLACE_OBJECT_BLUEPRINT with preset=\"HOUSE\" for accurate perspective walls, roof, door, windows, and shadow, then customize/refine it."
                "pine" in lower ->
                    "Use PLACE_OBJECT_BLUEPRINT with preset=\"PINE_TREE\" for layered shaded foliage and trunk, then customize/refine it."
                "tree" in lower || "oak" in lower ->
                    "Use PLACE_OBJECT_BLUEPRINT with preset=\"TREE\" for layered shaded foliage and trunk, then customize/refine it."
                "rocket" in lower || "spaceship" in lower ->
                    "Use PLACE_OBJECT_BLUEPRINT with preset=\"ROCKET\" for symmetrical hull, fins, window, and flame, then customize/refine it."
                "sword" in lower || "katana" in lower || "blade" in lower ->
                    "Use PLACE_OBJECT_BLUEPRINT with preset=\"SWORD\" for symmetrical bevelled blade, guard, grip, and pommel, then customize/refine it."
                "lantern" in lower || "lamp" in lower ->
                    "Use PLACE_OBJECT_BLUEPRINT with preset=\"LANTERN\" for symmetrical glowing lantern structure."
                "hero" in lower || "knight" in lower || "portrait" in lower || "bust" in lower || "anime" in lower ->
                    "Use PLACE_OBJECT_BLUEPRINT with preset=\"ANIME_BUST\" for accurate symmetrical face, hair, eyes, neck, and shoulders, then refine expression/outfit/weapon!"
                isBackdropLayerName(name) ->
                    "Upgrade sparse backdrop with PAINT_ANIME_BACKDROP across all frames."
                else ->
                    "Build a real multi-part illustrated object (6-14 layered filled shapes with gradients, dark shading, crisp outlines, highlights, and contact shadow) instead of a thin wireframe."
            }
            "QUALITY GATE FAILED: '$name' looks like a sparse or unfilled wireframe placeholder (${call.elements.size} stroke(s)). " +
                "Call DELETE_LAYER for '$name' first. $craftTip " +
                "NEVER repaint an existing user object — reuse it via TRANSFORM_LAYER_FRAMES or SAVE_TO_ASSET_LIBRARY + PLACE_ASSET_SYMBOL before finishing."
        }

    fun shouldForceContinueForQuality(
        sparseWarnings: List<String>,
        forcedRetriesSoFar: Int,
        hasUserQuestion: Boolean,
        chatMode: AiChatMode,
    ): Boolean {
        if (chatMode != AiChatMode.DRAW || hasUserQuestion) return false
        return sparseWarnings.isNotEmpty() && forcedRetriesSoFar < MAX_QUALITY_RETRIES
    }

    fun shouldAttachInitialCanvas(
        project: ProjectData,
        hasUserAttachment: Boolean,
        hasVisionCapable: Boolean,
    ): Boolean {
        if (hasUserAttachment || !hasVisionCapable) return false
        return project.layers.any { layer ->
            layer.isVisible && (
                !layer.staticImagePath.isNullOrBlank() ||
                    layer.frames.any { frame ->
                        !frame.backgroundImagePath.isNullOrBlank() ||
                            frame.elements.any { !it.isHidden && !it.isEraser && it.points.isNotEmpty() }
                    }
                )
        }
    }

    /**
     * Computes exact rendered world-space bounds for visible vector elements on [frame],
     * matching `CanvasRenderer`'s translate -> rotate -> scale(scale*scaleX, scale*scaleY) -> translate(-0.5,-0.5) order.
     */
    fun computeFrameWorldBounds(frame: FrameData): NormalizedBounds? {
        val t = frame.transform
        val sx = t.scale * t.scaleX
        val sy = t.scale * t.scaleY
        val rad = Math.toRadians(t.rotationDeg.toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()

        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var found = false

        for (el in frame.elements) {
            if (el.isHidden || el.isEraser || el.fillBitmapPath != null || el.points.isEmpty()) continue
            if (el.label.equals("Fill", ignoreCase = true) && el.points.size >= 2) {
                val p0 = el.points.first()
                val p1 = el.points.last()
                if (kotlin.math.abs(p1.x - p0.x) > 0.92f && kotlin.math.abs(p1.y - p0.y) > 0.92f) {
                    continue
                }
            }
            for (p in el.points) {
                val lx = (p.x - 0.5f) * sx
                val ly = (p.y - 0.5f) * sy
                val rx = lx * cosR - ly * sinR
                val ry = lx * sinR + ly * cosR
                val wx = 0.5f + t.offsetX + rx
                val wy = 0.5f + t.offsetY + ry
                if (wx < minX) minX = wx
                if (wy < minY) minY = wy
                if (wx > maxX) maxX = wx
                if (wy > maxY) maxY = wy
                found = true
            }
        }
        return if (found) NormalizedBounds(minX, minY, maxX, maxY) else null
    }

    private val CHARACTER_STAGE_TOKENS = listOf(
        "character", "hero", "portrait", "face", "head", "pose", "anatomy", "figure",
        "silhouette", "proportion", "construction", "turnaround", "sheet", "knight",
        "samurai", "girl", "boy", "person", "warrior", "wizard", "line art", "lineart",
    )

    /**
     * Returns the target head-to-body ratio (e.g. 5.5f cartoon, 7.5f heroic) when [stageTitle]
     * or [objective] involves character construction/pose/line-art, or `null` for pure scenery/props.
     */
    fun inferCharacterProportionRatio(
        project: ProjectData,
        stageTitle: String,
        objective: String = "",
    ): Float? {
        val text = "$stageTitle $objective".lowercase()
        val isCharStage = CHARACTER_STAGE_TOKENS.any { it in text } || project.characters.isNotEmpty()
        if (!isCharStage) return null
        project.characters.firstOrNull()?.proportions?.headToBodyRatio?.let { r ->
            if (r.isFinite() && r in 2.5f..9.0f) return r
        }
        return when {
            "chibi" in text -> 3.0f
            "heroic" in text || "shonen" in text || "seinen" in text || "knight" in text || "samurai" in text -> 7.5f
            "anime" in text || "manga" in text -> 6.5f
            else -> 5.5f
        }
    }

    /**
     * Non-blocking polish nudges when a character/hero draw batch looks flat (missing gradients,
     * highlights, or using harsh pure-black ink). Guides the next turn toward studio-grade
     * cel shading without wasting retry budget.
     */
    fun buildCelPolishHints(calls: List<ArtistNativeToolCall>): List<String> {
        val hints = mutableListOf<String>()
        calls.filter { it.tool == ArtistNativeToolKind.DRAW_ELEMENTS && it.elements.size >= 4 }.forEach { call ->
            val lower = call.layerName.trim().lowercase()
            val isCharLayer = !isBackdropLayerName(lower) &&
                !SPARSE_EXEMPT_TOKENS.any { it in lower } &&
                (CHARACTER_STAGE_TOKENS.any { it in lower } ||
                    call.elements.any { !it.characterId.isNullOrBlank() || !it.partId.isNullOrBlank() })
            if (!isCharLayer) return@forEach

            val hasGradient = call.elements.any { it.gradientEndHex.isNotBlank() && !it.gradientStyle.equals("NONE", true) }
            val hasPureBlackOnly = call.elements.all {
                it.colorHex.equals("#000000", true) || it.colorHex.equals("#000", true) || it.colorHex.equals("black", true)
            }
            val filledCount = call.elements.count { it.filled || it.fillHex.isNotBlank() }

            if (filledCount >= 3 && !hasGradient) {
                hints += "POLISH HINT ('${call.layerName}'): Solid flats detected with no gradients — add ADD_CEL_SHADE (clipped MULTIPLY shadow + warm SCREEN rim light) or LINEAR/RADIAL gradientEndHex on hair/eyes/cloth."
            }
            if (hasPureBlackOnly) {
                hints += "POLISH HINT ('${call.layerName}'): Avoid flat #000000 ink — tint line art slightly toward the scene shadow hue (e.g. #1E1B2E indigo or #3B2828 warm brown) for authentic anime integration."
            }
        }
        return hints.distinct().take(2)
    }
}
