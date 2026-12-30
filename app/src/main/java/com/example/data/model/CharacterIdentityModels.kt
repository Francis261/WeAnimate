package com.example.data.model

import kotlin.math.cos
import kotlin.math.sin

/**
 * Reusable anime/illustration style profiles that concretely drive stroke width,
 * ink tint, brush selection, shading treatment, highlights, and palette discipline.
 */
enum class AnimeStyleProfile(
    val displayName: String,
    val primaryInkBrush: BrushStyle,
    val sketchBrush: BrushStyle,
    val shadingBrush: BrushStyle,
    val lineWidthScale: Float,
    val inkColorArgb: Long,
    val taperAmount: Float,
    val pressureResponse: Float,
    val useHardCelShading: Boolean,
    val shadowOpacity: Float,
    val rimLightOpacity: Float,
    val headToBodyRatio: Float,
    val eyeScaleMultiplier: Float,
    val summary: String,
) {
    MODERN_ANIME(
        displayName = "Modern anime",
        primaryInkBrush = BrushStyle.G_PEN,
        sketchBrush = BrushStyle.MECHANICAL_PENCIL,
        shadingBrush = BrushStyle.GOUACHE,
        lineWidthScale = 0.85f,
        inkColorArgb = 0xFF1F1A24L,
        taperAmount = 0.65f,
        pressureResponse = 1.35f,
        useHardCelShading = true,
        shadowOpacity = 0.92f,
        rimLightOpacity = 0.72f,
        headToBodyRatio = 7.2f,
        eyeScaleMultiplier = 1.0f,
        summary = "Clean tapered G-pen lines, crisp 2-tone cel shadows, subtle colored ink tint, bright specular accents.",
    ),
    MANGA_BW(
        displayName = "Manga B&W",
        primaryInkBrush = BrushStyle.DIP_PEN_HARD,
        sketchBrush = BrushStyle.PENCIL,
        shadingBrush = BrushStyle.CHARCOAL,
        lineWidthScale = 1.0f,
        inkColorArgb = 0xFF0E0E11L,
        taperAmount = 0.78f,
        pressureResponse = 1.55f,
        useHardCelShading = true,
        shadowOpacity = 1.0f,
        rimLightOpacity = 0.85f,
        headToBodyRatio = 7.0f,
        eyeScaleMultiplier = 1.05f,
        summary = "High-contrast black dip-pen linework, solid ink shadows, crisp hatching, zero color saturation.",
    ),
    SHONEN_ACTION(
        displayName = "Shonen action",
        primaryInkBrush = BrushStyle.BRUSH_PEN,
        sketchBrush = BrushStyle.PENCIL,
        shadingBrush = BrushStyle.GOUACHE,
        lineWidthScale = 1.15f,
        inkColorArgb = 0xFF13131AL,
        taperAmount = 0.82f,
        pressureResponse = 1.6f,
        useHardCelShading = true,
        shadowOpacity = 0.96f,
        rimLightOpacity = 0.82f,
        headToBodyRatio = 7.4f,
        eyeScaleMultiplier = 0.92f,
        summary = "Dynamic thick-to-thin ink strokes, dramatic angular shadows, fierce brows, speed-line energy.",
    ),
    SHOJO(
        displayName = "Shojo",
        primaryInkBrush = BrushStyle.DIP_PEN_HARD,
        sketchBrush = BrushStyle.MECHANICAL_PENCIL,
        shadingBrush = BrushStyle.WATERCOLOR_ROUND,
        lineWidthScale = 0.72f,
        inkColorArgb = 0xFF3E2B38L,
        taperAmount = 0.72f,
        pressureResponse = 1.25f,
        useHardCelShading = false,
        shadowOpacity = 0.62f,
        rimLightOpacity = 0.88f,
        headToBodyRatio = 7.5f,
        eyeScaleMultiplier = 1.28f,
        summary = "Delicate warm-brown/plum lines, large luminous multi-highlight eyes, soft watercolor blush & gradients.",
    ),
    CHIBI(
        displayName = "Chibi",
        primaryInkBrush = BrushStyle.G_PEN,
        sketchBrush = BrushStyle.MECHANICAL_PENCIL,
        shadingBrush = BrushStyle.SOFT_SHADE,
        lineWidthScale = 1.32f,
        inkColorArgb = 0xFF281D26L,
        taperAmount = 0.32f,
        pressureResponse = 1.05f,
        useHardCelShading = true,
        shadowOpacity = 0.88f,
        rimLightOpacity = 0.65f,
        headToBodyRatio = 2.6f,
        eyeScaleMultiplier = 1.65f,
        summary = "2.5-3 head-tall cute proportions, bold rounded outlines, oversized expressive eyes, simplified hands/feet.",
    ),
    ANIME_CONCEPT_ART(
        displayName = "Anime concept art",
        primaryInkBrush = BrushStyle.MECHANICAL_PENCIL,
        sketchBrush = BrushStyle.CHARCOAL,
        shadingBrush = BrushStyle.WATERCOLOR_ROUND,
        lineWidthScale = 0.8f,
        inkColorArgb = 0xFF2C2730L,
        taperAmount = 0.5f,
        pressureResponse = 1.2f,
        useHardCelShading = false,
        shadowOpacity = 0.74f,
        rimLightOpacity = 0.68f,
        headToBodyRatio = 7.6f,
        eyeScaleMultiplier = 0.94f,
        summary = "Construction-visible clean pencil linework, muted color swatches, painterly wash shading.",
    ),
    CINEMATIC_ANIME_ILLUSTRATION(
        displayName = "Cinematic anime illustration",
        primaryInkBrush = BrushStyle.G_PEN,
        sketchBrush = BrushStyle.MECHANICAL_PENCIL,
        shadingBrush = BrushStyle.SOFT_SHADE,
        lineWidthScale = 0.78f,
        inkColorArgb = 0xFF1A1622L,
        taperAmount = 0.68f,
        pressureResponse = 1.4f,
        useHardCelShading = false,
        shadowOpacity = 0.85f,
        rimLightOpacity = 0.95f,
        headToBodyRatio = 7.5f,
        eyeScaleMultiplier = 0.98f,
        summary = "Feature-film key art: fine colored lines, dramatic directional key + rim light, atmospheric bloom.",
    );

    companion object {
        fun resolve(raw: String?): AnimeStyleProfile {
            if (raw.isNullOrBlank()) return MODERN_ANIME
            val norm = raw.trim().uppercase().replace('-', '_').replace(' ', '_')
            return entries.firstOrNull {
                it.name == norm || it.displayName.uppercase().replace(' ', '_') == norm
            } ?: when {
                "MANGA" in norm || "B&W" in norm || "MONOCHROME" in norm -> MANGA_BW
                "SHONEN" in norm || "SHOUNEN" in norm || "ACTION" in norm -> SHONEN_ACTION
                "SHOJO" in norm || "SHOUJO" in norm -> SHOJO
                "CHIBI" in norm || "SD" == norm -> CHIBI
                "CONCEPT" in norm || "SHEET" in norm -> ANIME_CONCEPT_ART
                "CINEMATIC" in norm || "MOVIE" in norm || "FILM" in norm -> CINEMATIC_ANIME_ILLUSTRATION
                else -> MODERN_ANIME
            }
        }
    }
}

enum class CharacterTurnaroundView(val label: String, val yawDeg: Float) {
    FRONT("Front", 0f),
    THREE_QUARTER("3/4", 35f),
    SIDE("Side", 90f),
    BACK("Back", 180f),
}

data class CharacterExpressionSpec(
    val id: String,
    val name: String,
    val kind: String = "EXPRESSION", // EXPRESSION or POSE
    val description: String = "",
)

data class CharacterProportions(
    val headToBodyRatio: Float = 7.2f,
    val headHeightNorm: Float = 0.11f,
    val shoulderWidthRatio: Float = 2.0f, // multiplier of headHeight
    val hipWidthRatio: Float = 1.45f,
    val waistWidthRatio: Float = 1.15f,
    val torsoLengthRatio: Float = 2.25f,
    val armLengthRatio: Float = 2.65f,
    val legLengthRatio: Float = 3.85f,
) {
    fun totalHeightNorm(): Float = headHeightNorm * headToBodyRatio
}

data class CharacterColorPalette(
    val baseHex: String,
    val shadowHex: String,
    val highlightHex: String = "#FFFFFF",
)

/**
 * Structured semantic part specification with optional parent hierarchy, required flag,
 * and scene scoping so characters can have different outfits/props per scene.
 */
data class CharacterPartSpec(
    val partId: String,
    val displayName: String = partId,
    val category: String = "BODY",
    val parentPartId: String? = null,
    val required: Boolean = true,
    val sceneIds: List<String> = emptyList(),
) {
    fun appliesToScene(sceneId: String?): Boolean =
        sceneIds.isEmpty() || sceneId.isNullOrBlank() || sceneIds.any { it.equals(sceneId, ignoreCase = true) }
}

/**
 * Persistent character identity & model-sheet registry stored inside [ProjectData].
 * Keeps proportions, palettes, distinguishing traits, turnaround views, expressions,
 * and semantic part IDs consistent across shots and frames.
 */
data class CharacterIdentity(
    val characterId: String,
    val name: String,
    val description: String = "",
    val styleProfile: AnimeStyleProfile = AnimeStyleProfile.MODERN_ANIME,
    val proportions: CharacterProportions = CharacterProportions(),
    val skinPalette: CharacterColorPalette = CharacterColorPalette("#F9E1D2", "#DFB39E", "#FFF5EE"),
    val hairPalette: CharacterColorPalette = CharacterColorPalette("#D6DCE8", "#8B98B4", "#F4F8FF"),
    val eyePalette: CharacterColorPalette = CharacterColorPalette("#3D8BFF", "#193A8A", "#C4F0FF"),
    val outfitPalette: CharacterColorPalette = CharacterColorPalette("#1F2028", "#0F1016", "#4B4E62"),
    val accentPalette: CharacterColorPalette = CharacterColorPalette("#D92638", "#821120", "#FF6B7B"),
    val eyeShape: String = "",
    val hairstyle: String = "",
    val clothingDescription: String = "",
    val accessories: List<String> = emptyList(),
    val distinguishingFeatures: List<String> = emptyList(),
    val supportedViews: List<CharacterTurnaroundView> = CharacterTurnaroundView.entries,
    val expressionsAndPoses: List<CharacterExpressionSpec> = defaultExpressionsAndPoses(),
    val partRegistry: List<String> = defaultPartRegistry(),
    val constructionGuidesVisible: Boolean = false,
    /** Optional scene id scope (null/blank means shared across the whole project). */
    val sceneId: String? = null,
    /** Structured part specs with parent links and per-scene visibility. */
    val partSpecs: List<CharacterPartSpec> = emptyList(),
) {
    /**
     * Resolves structured parts applicable to [activeSceneId].
     * Uses explicit [partSpecs] when provided, otherwise derives structured specs
     * from the legacy flat [partRegistry] list.
     */
    fun resolvedPartsForScene(activeSceneId: String? = null): List<CharacterPartSpec> {
        if (partSpecs.isNotEmpty()) {
            return partSpecs.filter { it.appliesToScene(activeSceneId) }
        }
        return partRegistry.map { raw -> defaultPartSpecFor(raw) }
    }

    fun appliesToScene(activeSceneId: String?): Boolean =
        sceneId.isNullOrBlank() || activeSceneId.isNullOrBlank() || sceneId.equals(activeSceneId, ignoreCase = true)

    companion object {
        fun defaultExpressionsAndPoses(): List<CharacterExpressionSpec> = listOf(
            CharacterExpressionSpec("expr_neutral", "Neutral", "EXPRESSION", "Calm focused gaze"),
            CharacterExpressionSpec("expr_determined", "Determined", "EXPRESSION", "Narrowed eyes, lowered brows"),
            CharacterExpressionSpec("expr_battle_cry", "Battle Cry", "EXPRESSION", "Open mouth shout, intense iris highlight"),
            CharacterExpressionSpec("expr_smile", "Gentle Smile", "EXPRESSION", "Softened eyes, curved lips"),
            CharacterExpressionSpec("pose_ready", "Ready Stance", "POSE", "Balanced combat weight distribution"),
            CharacterExpressionSpec("pose_action", "Action Dash", "POSE", "Forward lean with weapon sweep"),
        )

        fun defaultPartRegistry(): List<String> = listOf(
            "head", "face", "eye_left", "eye_right", "brows", "nose", "mouth",
            "hair_back", "hair_bangs", "hair_side", "neck", "torso", "collar",
            "arm_left", "arm_right", "hand_left", "hand_right", "waist",
            "coat_tail", "leg_left", "leg_right", "boot_left", "boot_right", "weapon",
        )

        fun defaultPartSpecFor(partId: String): CharacterPartSpec {
            val lower = partId.lowercase()
            val parent = when {
                lower in setOf("face", "brows", "nose", "mouth", "hair_back", "hair_bangs", "hair_side") -> "head"
                lower.startsWith("eye_") -> "face"
                lower == "head" -> "neck"
                lower == "neck" || lower == "collar" || lower == "waist" || lower == "arm_left" || lower == "arm_right" -> "torso"
                lower == "hand_left" -> "arm_left"
                lower == "hand_right" -> "arm_right"
                lower == "coat_tail" || lower == "leg_left" || lower == "leg_right" -> "waist"
                lower == "boot_left" -> "leg_left"
                lower == "boot_right" -> "leg_right"
                lower == "weapon" -> "hand_right"
                else -> null
            }
            val category = when {
                lower == "weapon" -> "PROP"
                lower.startsWith("hair") -> "HAIR"
                lower in setOf("face", "brows", "nose", "mouth") || lower.startsWith("eye_") -> "FACE"
                lower in setOf("collar", "coat_tail") || lower.startsWith("boot_") -> "OUTFIT"
                else -> "BODY"
            }
            val required = lower != "weapon" && lower != "coat_tail"
            return CharacterPartSpec(
                partId = partId,
                displayName = partId.replace('_', ' ').replaceFirstChar { it.uppercaseChar() },
                category = category,
                parentPartId = parent,
                required = required,
            )
        }
    }
}

/**
 * Generates hideable native editable anime construction guides (head sphere, jawline,
 * centerline, brow/eye/nose/mouth horizontals, spine, shoulders, hips, limb axes).
 */
object AnimeConstructionGuideEngine {
    const val CONSTRUCTION_SOURCE = "construction_guide"
    const val GUIDE_ROLE = "construction_guide"

    fun buildCharacterGuides(
        characterId: String,
        centerX: Float,
        headCenterY: Float,
        headHeight: Float,
        proportions: CharacterProportions = CharacterProportions(),
        view: CharacterTurnaroundView = CharacterTurnaroundView.FRONT,
        guideColorArgb: Long = 0xFF38BDF8L,
        opacity: Float = 0.45f,
    ): List<StrokeElement> {
        val els = mutableListOf<StrokeElement>()
        val hr = headHeight * 0.5f
        val yawOffset = when (view) {
            CharacterTurnaroundView.FRONT -> 0f
            CharacterTurnaroundView.THREE_QUARTER -> hr * 0.28f
            CharacterTurnaroundView.SIDE -> hr * 0.72f
            CharacterTurnaroundView.BACK -> 0f
        }
        val shoulderWidth = headHeight * proportions.shoulderWidthRatio * when (view) {
            CharacterTurnaroundView.FRONT, CharacterTurnaroundView.BACK -> 0.5f
            CharacterTurnaroundView.THREE_QUARTER -> 0.42f
            CharacterTurnaroundView.SIDE -> 0.16f
        }
        val hipWidth = headHeight * proportions.hipWidthRatio * when (view) {
            CharacterTurnaroundView.FRONT, CharacterTurnaroundView.BACK -> 0.5f
            CharacterTurnaroundView.THREE_QUARTER -> 0.4f
            CharacterTurnaroundView.SIDE -> 0.15f
        }

        fun guideLine(
            suffix: String,
            pts: List<NormalizedPoint>,
            width: Float = 0.0022f,
            closed: Boolean = false,
            shape: ShapeKind? = null,
        ) {
            els.add(
                StrokeElement(
                    id = "${characterId}_guide_${view.name.lowercase()}_$suffix",
                    points = pts,
                    colorArgb = guideColorArgb,
                    strokeWidthNorm = width,
                    opacity = opacity,
                    brushStyle = BrushStyle.MECHANICAL_PENCIL,
                    shapeKind = shape,
                    isClosedPath = closed,
                    label = "Guide ${view.label} $suffix",
                    characterId = characterId,
                    partId = "guide_$suffix",
                    poseRole = GUIDE_ROLE,
                    creationSource = CONSTRUCTION_SOURCE,
                )
            )
        }

        // Cranial sphere (smooth cubic Bézier circle approximation)
        val k = 0.5523f * hr
        val r = hr * 0.88f
        val cy = headCenterY - hr * 0.06f
        guideLine(
            "cranium",
            listOf(
                NormalizedPoint(centerX, cy - r, 0.5f, inHandleX = centerX - k, inHandleY = cy - r, outHandleX = centerX + k, outHandleY = cy - r),
                NormalizedPoint(centerX + r, cy, 0.5f, inHandleX = centerX + r, inHandleY = cy - k, outHandleX = centerX + r, outHandleY = cy + k),
                NormalizedPoint(centerX, cy + r, 0.5f, inHandleX = centerX + k, inHandleY = cy + r, outHandleX = centerX - k, outHandleY = cy + r),
                NormalizedPoint(centerX - r, cy, 0.5f, inHandleX = centerX - r, inHandleY = cy + k, outHandleX = centerX - r, outHandleY = cy - k),
            ),
            width = 0.0024f,
            closed = true,
        )

        // Facial centerline + horizontal eye/brow/nose/mouth guide lines
        val chinY = headCenterY + hr * 1.15f
        val eyeLineY = headCenterY + hr * 0.14f
        val browLineY = headCenterY - hr * 0.08f
        val noseLineY = headCenterY + hr * 0.52f
        val mouthLineY = headCenterY + hr * 0.78f
        guideLine(
            "face_center",
            listOf(
                NormalizedPoint(centerX + yawOffset * 0.4f, cy - r, 0.45f),
                NormalizedPoint(centerX + yawOffset, eyeLineY, 0.5f),
                NormalizedPoint(centerX + yawOffset * 0.9f, chinY, 0.45f),
            ),
        )
        guideLine("brow_line", listOf(NormalizedPoint(centerX - r, browLineY, 0.4f), NormalizedPoint(centerX + r, browLineY, 0.4f)))
        guideLine("eye_line", listOf(NormalizedPoint(centerX - r, eyeLineY, 0.45f), NormalizedPoint(centerX + r, eyeLineY, 0.45f)))
        guideLine("nose_line", listOf(NormalizedPoint(centerX - r * 0.7f, noseLineY, 0.35f), NormalizedPoint(centerX + r * 0.7f, noseLineY, 0.35f)))
        guideLine("mouth_line", listOf(NormalizedPoint(centerX - r * 0.6f, mouthLineY, 0.35f), NormalizedPoint(centerX + r * 0.6f, mouthLineY, 0.35f)))

        // Spine, shoulders, hips, torso rhythm
        val shoulderY = chinY + headHeight * 0.42f
        val hipY = shoulderY + headHeight * proportions.torsoLengthRatio * 0.85f
        val kneeY = hipY + headHeight * proportions.legLengthRatio * 0.48f
        val ankleY = hipY + headHeight * proportions.legLengthRatio * 0.94f
        guideLine("spine", listOf(NormalizedPoint(centerX, chinY, 0.5f), NormalizedPoint(centerX, hipY, 0.5f)), width = 0.0026f)
        guideLine("shoulders", listOf(NormalizedPoint(centerX - shoulderWidth, shoulderY, 0.5f), NormalizedPoint(centerX + shoulderWidth, shoulderY, 0.5f)))
        guideLine("hips", listOf(NormalizedPoint(centerX - hipWidth, hipY, 0.5f), NormalizedPoint(centerX + hipWidth, hipY, 0.5f)))

        // Arm & leg guide axes
        val elbowY = shoulderY + headHeight * proportions.armLengthRatio * 0.45f
        val wristY = shoulderY + headHeight * proportions.armLengthRatio * 0.88f
        guideLine("arm_l", listOf(NormalizedPoint(centerX - shoulderWidth, shoulderY, 0.4f), NormalizedPoint(centerX - shoulderWidth - hr * 0.35f, elbowY, 0.4f), NormalizedPoint(centerX - shoulderWidth - hr * 0.42f, wristY, 0.4f)))
        guideLine("arm_r", listOf(NormalizedPoint(centerX + shoulderWidth, shoulderY, 0.4f), NormalizedPoint(centerX + shoulderWidth + hr * 0.35f, elbowY, 0.4f), NormalizedPoint(centerX + shoulderWidth + hr * 0.42f, wristY, 0.4f)))
        val legX = hipWidth * 0.62f
        guideLine("leg_l", listOf(NormalizedPoint(centerX - legX, hipY, 0.45f), NormalizedPoint(centerX - legX * 0.95f, kneeY, 0.45f), NormalizedPoint(centerX - legX * 1.05f, ankleY, 0.45f)))
        guideLine("leg_r", listOf(NormalizedPoint(centerX + legX, hipY, 0.45f), NormalizedPoint(centerX + legX * 0.95f, kneeY, 0.45f), NormalizedPoint(centerX + legX * 1.05f, ankleY, 0.45f)))

        return els
    }

    /** Generates a smooth cubic Bézier ellipse point list centered at (cx, cy). */
    fun cubicEllipsePoints(
        cx: Float,
        cy: Float,
        rx: Float,
        ry: Float,
        pressure: Float = 0.7f,
        rotationDeg: Float = 0f,
    ): List<NormalizedPoint> {
        val k = 0.5522848f
        val rad = Math.toRadians(rotationDeg.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        fun rot(dx: Float, dy: Float): Pair<Float, Float> =
            (cx + dx * c - dy * s) to (cy + dx * s + dy * c)

        val p0 = rot(0f, -ry)
        val p0i = rot(-rx * k, -ry)
        val p0o = rot(rx * k, -ry)
        val p1 = rot(rx, 0f)
        val p1i = rot(rx, -ry * k)
        val p1o = rot(rx, ry * k)
        val p2 = rot(0f, ry)
        val p2i = rot(rx * k, ry)
        val p2o = rot(-rx * k, ry)
        val p3 = rot(-rx, 0f)
        val p3i = rot(-rx, ry * k)
        val p3o = rot(-rx, -ry * k)

        return listOf(
            NormalizedPoint(p0.first, p0.second, pressure, inHandleX = p0i.first, inHandleY = p0i.second, outHandleX = p0o.first, outHandleY = p0o.second),
            NormalizedPoint(p1.first, p1.second, pressure, inHandleX = p1i.first, inHandleY = p1i.second, outHandleX = p1o.first, outHandleY = p1o.second),
            NormalizedPoint(p2.first, p2.second, pressure, inHandleX = p2i.first, inHandleY = p2i.second, outHandleX = p2o.first, outHandleY = p2o.second),
            NormalizedPoint(p3.first, p3.second, pressure, inHandleX = p3i.first, inHandleY = p3i.second, outHandleX = p3o.first, outHandleY = p3o.second),
        )
    }
}
