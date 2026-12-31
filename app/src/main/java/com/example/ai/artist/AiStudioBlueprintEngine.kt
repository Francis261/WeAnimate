package com.example.ai.artist

import com.example.data.model.BrushStyle
import com.example.data.model.GradientStyle
import com.example.data.model.NormalizedPoint
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import java.util.Locale
import java.util.UUID

/**
 * Parametric vector blueprint builder producing studio-grade, 100% editable [StrokeElement]s
 * for **both** anime characters AND everyday/scenic non-character objects so the AI never has
 * to guess raw proportions, eye symmetry, roofs, wheels, wings, or contact shadows.
 */
object AiStudioBlueprintEngine {

    data class BlueprintResult(
        val preset: String,
        val displayName: String,
        val elements: List<StrokeElement>,
        val isStatic: Boolean,
        val centerX: Float,
        val centerY: Float,
        val bottomY: Float,
    )

    private fun col(hex: String?, fallback: Long): Long =
        AiArtistNativeToolExecutor.parseNamedOrHexColor(hex) ?: fallback

    private fun smoothClosed(
        pts: List<Pair<Float, Float>>,
        color: Long,
        fill: Long,
        gradEnd: Long? = null,
        gradStyle: GradientStyle = if (gradEnd != null) GradientStyle.LINEAR else GradientStyle.NONE,
        strokeWidth: Float = 0.0045f,
        brush: BrushStyle = BrushStyle.G_PEN,
        label: String,
        partId: String = label,
        opacity: Float = 1f,
        smooth: Boolean = true,
        tapered: Boolean = true,
    ): StrokeElement {
        val raw = pts.mapIndexed { idx, (x, y) ->
            val p = 0.55f + 0.45f * kotlin.math.sin(idx.toDouble() / pts.size * Math.PI).toFloat()
            NormalizedPoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f), p.coerceIn(0.35f, 1.05f))
        }
        val finalPts = if (smooth && raw.size >= 3) {
            AiArtistNativeToolExecutor.catmullRomSmooth(raw, subdivisions = 4, closed = true)
        } else raw
        return StrokeElement(
            id = UUID.randomUUID().toString(),
            points = finalPts,
            colorArgb = color,
            fillColorArgb = fill,
            gradientStyle = gradStyle,
            gradientEndColorArgb = gradEnd,
            strokeWidthNorm = strokeWidth,
            opacity = opacity,
            brushStyle = brush,
            shapeFilled = true,
            isClosedPath = true,
            tapered = tapered,
            label = label,
            partId = partId,
            creationSource = "ai_artist_blueprint",
        )
    }

    private fun openStroke(
        pts: List<Pair<Float, Float>>,
        color: Long,
        strokeWidth: Float = 0.003f,
        label: String,
        partId: String = label,
        opacity: Float = 1f,
        smooth: Boolean = true,
    ): StrokeElement {
        val raw = pts.mapIndexed { idx, (x, y) ->
            val t = if (pts.size > 1) idx.toFloat() / (pts.size - 1) else 0.5f
            val p = 0.35f + 0.65f * kotlin.math.sin(t * Math.PI).toFloat()
            NormalizedPoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f), p.coerceIn(0.25f, 1.0f))
        }
        val finalPts = if (smooth && raw.size >= 3) {
            AiArtistNativeToolExecutor.catmullRomSmooth(raw, subdivisions = 4, closed = false)
        } else raw
        return StrokeElement(
            id = UUID.randomUUID().toString(),
            points = finalPts,
            colorArgb = color,
            strokeWidthNorm = strokeWidth,
            opacity = opacity,
            brushStyle = BrushStyle.G_PEN,
            tapered = true,
            label = label,
            partId = partId,
            creationSource = "ai_artist_blueprint",
        )
    }

    private fun shapeOval(
        x1: Float, y1: Float, x2: Float, y2: Float,
        color: Long,
        fill: Long,
        gradEnd: Long? = null,
        gradStyle: GradientStyle = if (gradEnd != null) GradientStyle.RADIAL else GradientStyle.NONE,
        strokeWidth: Float = 0.0025f,
        opacity: Float = 1f,
        label: String,
        partId: String = label,
    ): StrokeElement = StrokeElement(
        id = UUID.randomUUID().toString(),
        points = listOf(
            NormalizedPoint(x1.coerceIn(0f, 1f), y1.coerceIn(0f, 1f), 0.9f),
            NormalizedPoint(x2.coerceIn(0f, 1f), y2.coerceIn(0f, 1f), 0.9f),
        ),
        colorArgb = color,
        fillColorArgb = fill,
        gradientStyle = gradStyle,
        gradientEndColorArgb = gradEnd,
        strokeWidthNorm = strokeWidth,
        opacity = opacity,
        brushStyle = BrushStyle.GOUACHE,
        shapeKind = ShapeKind.OVAL,
        shapeFilled = true,
        label = label,
        partId = partId,
        creationSource = "ai_artist_blueprint",
    )

    private fun shapeRect(
        x1: Float, y1: Float, x2: Float, y2: Float,
        color: Long,
        fill: Long,
        gradEnd: Long? = null,
        strokeWidth: Float = 0.003f,
        opacity: Float = 1f,
        label: String,
        partId: String = label,
    ): StrokeElement = StrokeElement(
        id = UUID.randomUUID().toString(),
        points = listOf(
            NormalizedPoint(x1.coerceIn(0f, 1f), y1.coerceIn(0f, 1f), 0.9f),
            NormalizedPoint(x2.coerceIn(0f, 1f), y2.coerceIn(0f, 1f), 0.9f),
        ),
        colorArgb = color,
        fillColorArgb = fill,
        gradientStyle = if (gradEnd != null) GradientStyle.LINEAR else GradientStyle.NONE,
        gradientEndColorArgb = gradEnd,
        strokeWidthNorm = strokeWidth,
        opacity = opacity,
        brushStyle = BrushStyle.GOUACHE,
        shapeKind = ShapeKind.RECT,
        shapeFilled = true,
        label = label,
        partId = partId,
        creationSource = "ai_artist_blueprint",
    )

    fun generateBlueprint(
        presetRaw: String,
        centerX: Float = 0.50f,
        centerY: Float = 0.54f,
        scale: Float = 1.0f,
        aspectRatio: Float = 16f / 9f,
        primaryHex: String = "",
        secondaryHex: String = "",
        accentHex: String = "",
        skinHex: String = "",
        hairHex: String = "",
        eyeHex: String = "",
        outfitHex: String = "",
        features: String = "",
    ): BlueprintResult {
        val key = presetRaw.trim().uppercase(Locale.US)
        val cx = centerX.coerceIn(0.14f, 0.86f)
        val cy = centerY.coerceIn(0.18f, 0.84f)
        val s = scale.coerceIn(0.45f, 1.65f)
        // Compensate horizontal widths on wide 16:9 canvases so circles & faces stay undistorted!
        val safeAr = aspectRatio.coerceIn(0.55f, 2.2f)
        val ax = (1f / safeAr) * 1.15f
        val hw = 0.145f * s * ax // base half-width unit
        val hh = 0.18f * s       // base half-height unit

        val norm = when {
            "ANIME" in key || "BUST" in key || "HEAD" in key || "PORTRAIT" in key || "KNIGHT" in key || "HERO" in key -> "ANIME_BUST"
            "CAR" in key || "VEHICLE" in key || "AUTO" in key || "SEDAN" in key || "COUPE" in key -> "CAR"
            "HOUSE" in key || "HOME" in key || "COTTAGE" in key || "BUILDING" in key -> "HOUSE"
            "PINE" in key -> "PINE_TREE"
            "TREE" in key || "OAK" in key -> "TREE"
            "ROCKET" in key || "SHIP" in key || "SPACESHIP" in key -> "ROCKET"
            "SWORD" in key || "BLADE" in key || "KATANA" in key -> "SWORD"
            "LANTERN" in key || "LAMP" in key -> "LANTERN"
            "CLOUD" in key -> "CLOUD"
            "BIRD" in key || "DRAGON" in key || "WING" in key || "CREATURE" in key -> "BIRD"
            "FLOWER" in key || "BLOSSOM" in key -> "FLOWER"
            "CRYSTAL" in key || "GEM" in key -> "CRYSTAL"
            else -> "ANIME_BUST"
        }
        return when (norm) {
            "ANIME_BUST" -> buildAnimeBust(cx, cy, hw, hh, skinHex, hairHex.ifBlank { primaryHex }, eyeHex.ifBlank { accentHex }, outfitHex.ifBlank { secondaryHex }, features)
            "CAR" -> buildCar(cx, cy, hw * 1.85f, hh * 0.92f, safeAr, primaryHex, secondaryHex, accentHex)
            "HOUSE" -> buildHouse(cx, cy, hw * 1.45f, hh * 1.25f, safeAr, primaryHex, secondaryHex, accentHex)
            "TREE", "PINE_TREE" -> buildTree(cx, cy, hw * 1.15f, hh * 1.45f, norm == "PINE_TREE", primaryHex, secondaryHex)
            "ROCKET" -> buildRocket(cx, cy, hw * 0.85f, hh * 1.45f, safeAr, primaryHex, secondaryHex, accentHex)
            "SWORD" -> buildSword(cx, cy, hw * 0.80f, hh * 1.45f, safeAr, primaryHex, secondaryHex, accentHex)
            "LANTERN" -> buildLantern(cx, cy, hw * 0.78f, hh * 1.25f, safeAr, primaryHex, secondaryHex)
            "CLOUD" -> buildCloud(cx, cy, hw * 1.65f, hh * 0.78f, primaryHex, secondaryHex)
            "BIRD" -> buildBird(cx, cy, hw * 1.55f, hh * 0.95f, safeAr, primaryHex, secondaryHex, accentHex)
            "FLOWER" -> buildFlower(cx, cy, hw * 0.95f, hh * 1.15f, safeAr, primaryHex, secondaryHex, accentHex)
            "CRYSTAL" -> buildCrystal(cx, cy, hw * 0.95f, hh * 1.30f, primaryHex, secondaryHex)
            else -> buildAnimeBust(cx, cy, hw, hh, skinHex, hairHex, eyeHex, outfitHex, features)
        }
    }

    private fun rxForRy(ry: Float, aspectRatio: Float): Float = ry / aspectRatio.coerceIn(0.55f, 2.2f)

    private fun buildAnimeBust(
        cx: Float, cy: Float, hw: Float, hh: Float,
        skinHex: String, hairHex: String, eyeHex: String, outfitHex: String, features: String,
    ): BlueprintResult {
        val ink = 0xFF282034L
        val skinBase = col(skinHex, 0xFFFFE5D0L)
        val skinShade = col(null, 0xFFF2BE9EL)
        val hairTop = col(hairHex, 0xFF3E4C8AL)
        val hairDeep = col(null, 0xFF1F264BL)
        val eyeBase = col(eyeHex, 0xFF2B6CB0L)
        val eyeLight = 0xFF90E0EFL
        val outfitBase = col(outfitHex, 0xFF7B8FA6L)
        val outfitDark = 0xFF3D4B63L
        val fLow = features.lowercase(Locale.US)
        val isHappy = "happy" in fLow || "smile" in fLow || "cheer" in fLow
        val isSerious = "serious" in fLow || "angry" in fLow || "determined" in fLow

        val headCy = cy - hh * 0.22f
        val headRx = hw * 0.72f
        val headRy = hh * 0.76f
        val eyeY = headCy + headRy * 0.14f
        val eyeOffsetX = headRx * 0.42f
        val eyeRx = headRx * 0.21f
        val eyeRy = headRy * 0.21f

        val els = mutableListOf<StrokeElement>()
        // 1. Back hair mass
        els += smoothClosed(
            pts = listOf(
                cx - headRx * 1.24f to headCy + headRy * 0.12f,
                cx - headRx * 1.15f to headCy - headRy * 0.78f,
                cx - headRx * 0.48f to headCy - headRy * 1.24f,
                cx to headCy - headRy * 1.32f,
                cx + headRx * 0.48f to headCy - headRy * 1.24f,
                cx + headRx * 1.15f to headCy - headRy * 0.78f,
                cx + headRx * 1.24f to headCy + headRy * 0.12f,
                cx + headRx * 1.05f to headCy + headRy * 0.92f,
                cx to headCy + headRy * 0.78f,
                cx - headRx * 1.05f to headCy + headRy * 0.92f,
            ),
            color = ink, fill = hairTop, gradEnd = hairDeep, strokeWidth = 0.0052f, label = "hair_back",
        )
        // 2. Neck + shaded under-chin shadow
        val neckTop = headCy + headRy * 0.78f
        val neckBot = headCy + headRy * 1.38f
        els += smoothClosed(
            pts = listOf(
                cx - headRx * 0.30f to neckTop,
                cx + headRx * 0.30f to neckTop,
                cx + headRx * 0.36f to neckBot,
                cx - headRx * 0.36f to neckBot,
            ),
            color = ink, fill = skinBase, gradEnd = skinShade, strokeWidth = 0.0042f, smooth = false, label = "neck",
        )
        // 3. Shoulders / armored collar bust
        val shTop = neckBot - headRy * 0.16f
        val shBot = (cy + hh * 1.28f).coerceAtMost(0.98f)
        els += smoothClosed(
            pts = listOf(
                cx - headRx * 1.68f to shBot,
                cx - headRx * 1.56f to shTop + headRy * 0.25f,
                cx - headRx * 0.92f to shTop - headRy * 0.08f,
                cx to shTop + headRy * 0.24f,
                cx + headRx * 0.92f to shTop - headRy * 0.08f,
                cx + headRx * 1.56f to shTop + headRy * 0.25f,
                cx + headRx * 1.68f to shBot,
            ),
            color = ink, fill = outfitBase, gradEnd = outfitDark, strokeWidth = 0.0052f, label = "shoulders", partId = "torso",
        )
        // Inner collar scarf accent
        els += smoothClosed(
            pts = listOf(
                cx - headRx * 0.56f to shTop - headRy * 0.02f,
                cx to shTop + headRy * 0.48f,
                cx + headRx * 0.56f to shTop - headRy * 0.02f,
                cx to shTop + headRy * 0.18f,
            ),
            color = ink, fill = 0xFFE6EEF8L, gradEnd = 0xFFB8C7DAL, strokeWidth = 0.0032f, label = "collar",
        )
        // 4. Ears (exact mirrored pair)
        val leftEar = shapeOval(
            cx - headRx * 1.07f, headCy + headRy * 0.02f,
            cx - headRx * 0.80f, headCy + headRy * 0.44f,
            color = ink, fill = skinBase, gradEnd = skinShade, strokeWidth = 0.0035f, label = "left_ear",
        )
        els += leftEar
        AiArtistAnchorEngine.buildMirroredTwin(leftEar, cx)?.let { els += it }

        // 5. Anime face contour (rounded crown + tapered chin)
        els += smoothClosed(
            pts = listOf(
                cx - headRx * 0.92f to headCy - headRy * 0.18f,
                cx - headRx * 0.62f to headCy - headRy * 0.84f,
                cx to headCy - headRy * 0.98f,
                cx + headRx * 0.62f to headCy - headRy * 0.84f,
                cx + headRx * 0.92f to headCy - headRy * 0.18f,
                cx + headRx * 0.86f to headCy + headRy * 0.42f,
                cx + headRx * 0.44f to headCy + headRy * 0.84f,
                cx to headCy + headRy * 0.98f,
                cx - headRx * 0.44f to headCy + headRy * 0.84f,
                cx - headRx * 0.86f to headCy + headRy * 0.42f,
            ),
            color = ink, fill = skinBase, gradEnd = skinShade, strokeWidth = 0.0046f, label = "head", partId = "head",
        )
        // 6. Soft blush cheeks (mirrored)
        val leftBlush = shapeOval(
            cx - eyeOffsetX - eyeRx * 1.1f, eyeY + eyeRy * 1.15f,
            cx - eyeOffsetX + eyeRx * 0.65f, eyeY + eyeRy * 1.72f,
            color = 0x00000000L, fill = 0xFFFF9AA2L, opacity = 0.35f, strokeWidth = 0.0012f, label = "left_blush",
        )
        els += leftBlush
        AiArtistAnchorEngine.buildMirroredTwin(leftBlush, cx)?.let { els += it }

        // 7. Expressive mirrored anime eyes (sclera + iris + pupil + dual catchlight + upper lash + brow)
        val eyePartsLeft = listOf(
            shapeOval(
                cx - eyeOffsetX - eyeRx, eyeY - eyeRy * 0.95f,
                cx - eyeOffsetX + eyeRx, eyeY + eyeRy * 0.95f,
                color = ink, fill = 0xFFFFFFFFL, strokeWidth = 0.0022f, label = "left_eye_sclera",
            ),
            shapeOval(
                cx - eyeOffsetX - eyeRx * 0.72f, eyeY - eyeRy * 0.82f,
                cx - eyeOffsetX + eyeRx * 0.72f, eyeY + eyeRy * 0.88f,
                color = ink, fill = eyeBase, gradEnd = eyeLight, gradStyle = GradientStyle.LINEAR,
                strokeWidth = 0.0016f, label = "left_iris",
            ),
            shapeOval(
                cx - eyeOffsetX - eyeRx * 0.34f, eyeY - eyeRy * 0.28f,
                cx - eyeOffsetX + eyeRx * 0.34f, eyeY + eyeRy * 0.38f,
                color = ink, fill = 0xFF141828L, strokeWidth = 0.0012f, label = "left_pupil",
            ),
            shapeOval(
                cx - eyeOffsetX - eyeRx * 0.45f, eyeY - eyeRy * 0.66f,
                cx - eyeOffsetX - eyeRx * 0.02f, eyeY - eyeRy * 0.22f,
                color = 0xFFFFFFFFL, fill = 0xFFFFFFFFL, strokeWidth = 0.0012f, label = "left_catchlight",
            ),
            openStroke(
                pts = listOf(
                    cx - eyeOffsetX - eyeRx * 1.18f to eyeY - eyeRy * 0.35f,
                    cx - eyeOffsetX - eyeRx * 0.25f to eyeY - eyeRy * 1.05f,
                    cx - eyeOffsetX + eyeRx * 1.02f to eyeY - eyeRy * 0.62f,
                ),
                color = ink, strokeWidth = 0.0046f, label = "left_lash",
            ),
            openStroke(
                pts = if (isSerious) listOf(
                    cx - eyeOffsetX - eyeRx * 1.05f to eyeY - eyeRy * 1.62f,
                    cx - eyeOffsetX + eyeRx * 0.90f to eyeY - eyeRy * 1.25f,
                ) else listOf(
                    cx - eyeOffsetX - eyeRx * 1.05f to eyeY - eyeRy * 1.48f,
                    cx - eyeOffsetX to eyeY - eyeRy * 1.68f,
                    cx - eyeOffsetX + eyeRx * 0.90f to eyeY - eyeRy * 1.50f,
                ),
                color = hairDeep, strokeWidth = 0.0032f, label = "left_brow",
            ),
        )
        eyePartsLeft.forEach { el ->
            els += el
            AiArtistAnchorEngine.buildMirroredTwin(el, cx)?.let { els += it }
        }

        // 8. Minimalist anime nose + expressive mouth
        els += openStroke(
            pts = listOf(
                cx - headRx * 0.02f to eyeY + eyeRy * 1.32f,
                cx + headRx * 0.05f to eyeY + eyeRy * 1.62f,
                cx - headRx * 0.03f to eyeY + eyeRy * 1.72f,
            ),
            color = 0xFFB88068L, strokeWidth = 0.0020f, label = "nose",
        )
        els += openStroke(
            pts = when {
                isHappy -> listOf(
                    cx - headRx * 0.24f to headCy + headRy * 0.56f,
                    cx to headCy + headRy * 0.72f,
                    cx + headRx * 0.24f to headCy + headRy * 0.56f,
                )
                isSerious -> listOf(
                    cx - headRx * 0.18f to headCy + headRy * 0.62f,
                    cx to headCy + headRy * 0.59f,
                    cx + headRx * 0.18f to headCy + headRy * 0.62f,
                )
                else -> listOf(
                    cx - headRx * 0.19f to headCy + headRy * 0.58f,
                    cx to headCy + headRy * 0.65f,
                    cx + headRx * 0.19f to headCy + headRy * 0.58f,
                )
            },
            color = ink, strokeWidth = 0.0026f, label = "mouth",
        )

        // 9. Layered front anime hair bangs framing the eyes cleanly
        els += smoothClosed(
            pts = listOf(
                cx - headRx * 1.08f to headCy - headRy * 0.08f,
                cx - headRx * 1.04f to headCy - headRy * 0.88f,
                cx - headRx * 0.35f to headCy - headRy * 1.28f,
                cx + headRx * 0.38f to headCy - headRy * 1.26f,
                cx + headRx * 1.05f to headCy - headRy * 0.82f,
                cx + headRx * 1.08f to headCy - headRy * 0.04f,
                cx + headRx * 0.78f to headCy - headRy * 0.36f,
                cx + headRx * 0.50f to headCy - headRy * 0.06f,
                cx + headRx * 0.20f to headCy - headRy * 0.44f,
                cx - headRx * 0.06f to headCy - headRy * 0.02f,
                cx - headRx * 0.34f to headCy - headRy * 0.46f,
                cx - headRx * 0.66f to headCy - headRy * 0.06f,
                cx - headRx * 0.86f to headCy - headRy * 0.40f,
            ),
            color = ink, fill = hairTop, gradEnd = hairDeep, strokeWidth = 0.0044f, label = "hair_front",
        )
        // 10. Signature anime glossy hair halo highlight
        els += openStroke(
            pts = listOf(
                cx - headRx * 0.55f to headCy - headRy * 0.72f,
                cx to headCy - headRy * 0.84f,
                cx + headRx * 0.55f to headCy - headRy * 0.72f,
            ),
            color = 0xFFBFD7FFL, strokeWidth = 0.0045f, opacity = 0.65f, label = "hair_highlight",
        )
        return BlueprintResult("ANIME_BUST", "Anime Character", els, false, cx, cy, shBot)
    }

    private fun buildCar(
        cx: Float, cy: Float, hw: Float, hh: Float, aspectRatio: Float,
        primaryHex: String, secondaryHex: String, accentHex: String,
    ): BlueprintResult {
        val ink = 0xFF1E2233L
        val body = col(primaryHex, 0xFFE63946L)
        val bodyShade = col(secondaryHex, 0xFF9B2226L)
        val glass = 0xFF90E0EFL
        val glassDeep = 0xFF2B5876L
        val glow = col(accentHex, 0xFFFFE599L)
        val groundY = cy + hh * 0.85f
        val els = mutableListOf<StrokeElement>()

        // Ground shadow
        els += shapeOval(cx - hw * 1.04f, groundY - hh * 0.14f, cx + hw * 1.04f, groundY + hh * 0.18f, 0x00000000L, 0xFF0F172AL, opacity = 0.30f, label = "car_shadow")
        // Lower chassis body
        els += smoothClosed(
            pts = listOf(
                cx - hw to groundY - hh * 0.24f,
                cx - hw * 0.96f to cy - hh * 0.08f,
                cx - hw * 0.52f to cy - hh * 0.16f,
                cx - hw * 0.24f to cy - hh * 0.86f,
                cx + hw * 0.34f to cy - hh * 0.84f,
                cx + hw * 0.62f to cy - hh * 0.18f,
                cx + hw * 0.96f to cy - hh * 0.02f,
                cx + hw to groundY - hh * 0.24f,
            ),
            color = ink, fill = body, gradEnd = bodyShade, strokeWidth = 0.005f, label = "car_body",
        )
        // Side cabin window
        els += smoothClosed(
            pts = listOf(
                cx - hw * 0.42f to cy - hh * 0.18f,
                cx - hw * 0.19f to cy - hh * 0.72f,
                cx + hw * 0.28f to cy - hh * 0.70f,
                cx + hw * 0.50f to cy - hh * 0.18f,
            ),
            color = ink, fill = glass, gradEnd = glassDeep, strokeWidth = 0.0032f, smooth = false, label = "car_window",
        )
        // Glossy door highlight line & pillar
        els += openStroke(listOf(cx + hw * 0.05f to cy - hh * 0.72f, cx + hw * 0.05f to cy - hh * 0.18f), ink, 0.003f, "door_pillar")
        els += openStroke(listOf(cx - hw * 0.82f to cy + hh * 0.12f, cx + hw * 0.84f to cy + hh * 0.12f), 0xFFFFFFFFL, 0.0032f, "body_highlight", opacity = 0.55f)
        // Headlight & taillight (aspect-corrected ovals)
        val lightRy = hh * 0.11f
        val lightRx = rxForRy(lightRy, aspectRatio) * 1.15f
        els += shapeOval(cx + hw * 0.85f - lightRx, cy + hh * 0.12f - lightRy, cx + hw * 0.85f + lightRx, cy + hh * 0.12f + lightRy, ink, glow, strokeWidth = 0.002f, label = "headlight")
        els += shapeOval(cx - hw * 0.87f - lightRx * 0.85f, cy + hh * 0.12f - lightRy, cx - hw * 0.87f + lightRx * 0.85f, cy + hh * 0.12f + lightRy, ink, 0xFFFF595EL, strokeWidth = 0.002f, label = "taillight")
        // Mirrored circular wheels (true circles in screen pixels on any aspect ratio!)
        val wRy = hh * 0.34f
        val wRx = rxForRy(wRy, aspectRatio)
        val wCx = cx - hw * 0.56f
        val wCy = groundY - wRy
        val leftTire = shapeOval(wCx - wRx, wCy - wRy, wCx + wRx, wCy + wRy, ink, 0xFF1F2430L, strokeWidth = 0.004f, label = "wheel_left")
        val leftRim = shapeOval(wCx - wRx * 0.54f, wCy - wRy * 0.54f, wCx + wRx * 0.54f, wCy + wRy * 0.54f, ink, 0xFFE2E8F0L, gradEnd = 0xFF64748BL, strokeWidth = 0.0022f, label = "rim_left")
        listOf(leftTire, leftRim).forEach { el ->
            els += el
            AiArtistAnchorEngine.buildMirroredTwin(el, cx)?.let { els += it }
        }
        return BlueprintResult("CAR", "Car", els, false, cx, cy, groundY)
    }

    private fun buildHouse(
        cx: Float, cy: Float, hw: Float, hh: Float, aspectRatio: Float,
        primaryHex: String, secondaryHex: String, accentHex: String,
    ): BlueprintResult {
        val ink = 0xFF282034L
        val wall = col(primaryHex, 0xFFFFF1DCL)
        val wallShade = 0xFFE4C9A8L
        val roof = col(secondaryHex, 0xFFB84A39L)
        val roofDark = 0xFF7A2A1EL
        val winGlow = col(accentHex, 0xFFFFE599L)
        val baseY = cy + hh * 0.85f
        val wallTop = cy - hh * 0.12f
        val els = mutableListOf<StrokeElement>()

        els += shapeOval(cx - hw * 1.05f, baseY - hh * 0.08f, cx + hw * 1.05f, baseY + hh * 0.12f, 0x00000000L, 0xFF0F172AL, opacity = 0.28f, label = "house_shadow")
        // Chimney
        els += shapeRect(cx + hw * 0.34f, cy - hh * 0.94f, cx + hw * 0.58f, cy - hh * 0.35f, ink, 0xFF8D5B4CL, strokeWidth = 0.0032f, label = "chimney")
        // Main wall body
        els += shapeRect(cx - hw * 0.78f, wallTop, cx + hw * 0.78f, baseY, ink, wall, gradEnd = wallShade, strokeWidth = 0.0045f, label = "house_walls")
        // Overhanging pitched roof
        els += smoothClosed(
            pts = listOf(
                cx - hw * 0.98f to wallTop + hh * 0.08f,
                cx to cy - hh * 0.98f,
                cx + hw * 0.98f to wallTop + hh * 0.08f,
            ),
            color = ink, fill = roof, gradEnd = roofDark, strokeWidth = 0.005f, smooth = false, label = "house_roof",
        )
        // Front door
        els += shapeRect(cx - hw * 0.17f, cy + hh * 0.24f, cx + hw * 0.17f, baseY, ink, 0xFF7F4F24L, gradEnd = 0xFF582F0EL, strokeWidth = 0.0035f, label = "door")
        val knobRy = hh * 0.032f
        val knobRx = rxForRy(knobRy, aspectRatio)
        els += shapeOval(cx + hw * 0.10f - knobRx, cy + hh * 0.55f - knobRy, cx + hw * 0.10f + knobRx, cy + hh * 0.55f + knobRy, ink, 0xFFFFD166L, strokeWidth = 0.0015f, label = "doorknob")
        // Mirrored glowing windows with cross mullions
        val win = shapeRect(cx - hw * 0.60f, cy + hh * 0.08f, cx - hw * 0.28f, cy + hh * 0.44f, ink, winGlow, gradEnd = 0xFFF4A261L, strokeWidth = 0.003f, label = "left_window")
        val mullV = openStroke(listOf(cx - hw * 0.44f to cy + hh * 0.08f, cx - hw * 0.44f to cy + hh * 0.44f), ink, 0.002f, "left_mullion_v")
        val mullH = openStroke(listOf(cx - hw * 0.60f to cy + hh * 0.26f, cx - hw * 0.28f to cy + hh * 0.26f), ink, 0.002f, "left_mullion_h")
        listOf(win, mullV, mullH).forEach { el ->
            els += el
            AiArtistAnchorEngine.buildMirroredTwin(el, cx)?.let { els += it }
        }
        return BlueprintResult("HOUSE", "House", els, true, cx, cy, baseY)
    }

    private fun buildTree(
        cx: Float, cy: Float, hw: Float, hh: Float,
        isPine: Boolean, primaryHex: String, secondaryHex: String,
    ): BlueprintResult {
        val ink = 0xFF1F2D21L
        val leafTop = col(primaryHex, if (isPine) 0xFF2D6A4FL else 0xFF52B788L)
        val leafDeep = if (isPine) 0xFF1B4332L else 0xFF2D6A4FL
        val bark = col(secondaryHex, 0xFF6F4E37L)
        val baseY = cy + hh * 0.88f
        val els = mutableListOf<StrokeElement>()

        els += shapeOval(cx - hw * 0.72f, baseY - hh * 0.08f, cx + hw * 0.72f, baseY + hh * 0.12f, 0x00000000L, 0xFF0F172AL, opacity = 0.28f, label = "tree_shadow")
        els += smoothClosed(
            pts = listOf(
                cx - hw * 0.22f to baseY,
                cx - hw * 0.12f to cy - hh * 0.05f,
                cx + hw * 0.12f to cy - hh * 0.05f,
                cx + hw * 0.22f to baseY,
            ),
            color = ink, fill = bark, gradEnd = 0xFF432818L, strokeWidth = 0.0042f, smooth = false, label = "trunk",
        )
        if (isPine) {
            listOf(0.18f to 0.92f, -0.18f to 0.72f, -0.52f to 0.50f).forEachIndexed { idx, (dy, wMul) ->
                els += smoothClosed(
                    pts = listOf(
                        cx - hw * wMul to cy + hh * (dy + 0.34f),
                        cx to cy + hh * (dy - 0.38f),
                        cx + hw * wMul to cy + hh * (dy + 0.34f),
                    ),
                    color = ink, fill = leafTop, gradEnd = leafDeep, strokeWidth = 0.0042f, smooth = false, label = "pine_tier_$idx",
                )
            }
        } else {
            els += smoothClosed(
                pts = listOf(
                    cx - hw * 0.92f to cy - hh * 0.06f,
                    cx - hw * 0.76f to cy - hh * 0.62f,
                    cx - hw * 0.16f to cy - hh * 0.92f,
                    cx + hw * 0.42f to cy - hh * 0.80f,
                    cx + hw * 0.94f to cy - hh * 0.38f,
                    cx + hw * 0.86f to cy + hh * 0.12f,
                    cx + hw * 0.22f to cy + hh * 0.22f,
                    cx - hw * 0.44f to cy + hh * 0.22f,
                ),
                color = ink, fill = leafTop, gradEnd = leafDeep, strokeWidth = 0.0048f, label = "canopy",
            )
            els += shapeOval(cx - hw * 0.52f, cy - hh * 0.78f, cx + hw * 0.18f, cy - hh * 0.26f, 0x00000000L, 0xFF95D5B2L, opacity = 0.42f, label = "canopy_highlight")
        }
        return BlueprintResult(if (isPine) "PINE_TREE" else "TREE", if (isPine) "Pine Tree" else "Tree", els, true, cx, cy, baseY)
    }

    private fun buildRocket(
        cx: Float, cy: Float, hw: Float, hh: Float, aspectRatio: Float,
        primaryHex: String, secondaryHex: String, accentHex: String,
    ): BlueprintResult {
        val ink = 0xFF1E2233L
        val hull = col(primaryHex, 0xFFF1F5F9L)
        val trim = col(secondaryHex, 0xFFE63946L)
        val flame = col(accentHex, 0xFFFFB703L)
        val botY = cy + hh * 0.85f
        val els = mutableListOf<StrokeElement>()

        // Exhaust flame plume
        els += smoothClosed(
            pts = listOf(cx - hw * 0.26f to botY - hh * 0.25f, cx to botY + hh * 0.22f, cx + hw * 0.26f to botY - hh * 0.25f),
            color = 0xFFF97316L, fill = flame, gradEnd = 0xFFEF4444L, strokeWidth = 0.0028f, label = "exhaust_flame",
        )
        // Mirrored delta fins
        val leftFin = smoothClosed(
            pts = listOf(
                cx - hw * 0.46f to cy + hh * 0.12f,
                cx - hw * 0.98f to botY - hh * 0.12f,
                cx - hw * 0.42f to botY - hh * 0.28f,
            ),
            color = ink, fill = trim, gradEnd = 0xFF9B2226L, strokeWidth = 0.004f, smooth = false, label = "left_fin",
        )
        els += leftFin
        AiArtistAnchorEngine.buildMirroredTwin(leftFin, cx)?.let { els += it }
        // Fuselage
        els += smoothClosed(
            pts = listOf(
                cx to cy - hh * 0.98f,
                cx + hw * 0.50f to cy - hh * 0.26f,
                cx + hw * 0.46f to botY - hh * 0.28f,
                cx - hw * 0.46f to botY - hh * 0.28f,
                cx - hw * 0.50f to cy - hh * 0.26f,
            ),
            color = ink, fill = hull, gradEnd = 0xFFCBD5E1L, strokeWidth = 0.0048f, label = "rocket_body",
        )
        // Nose cone tip & porthole window
        els += smoothClosed(
            pts = listOf(cx to cy - hh * 0.98f, cx + hw * 0.34f to cy - hh * 0.46f, cx - hw * 0.34f to cy - hh * 0.46f),
            color = ink, fill = trim, strokeWidth = 0.0036f, smooth = false, label = "nose_cone",
        )
        val portRy = hh * 0.16f
        val portRx = rxForRy(portRy, aspectRatio)
        els += shapeOval(cx - portRx, cy - portRy, cx + portRx, cy + portRy, ink, 0xFF38BDF8L, gradEnd = 0xFF0369A1L, strokeWidth = 0.0035f, label = "porthole")
        return BlueprintResult("ROCKET", "Rocket", els, false, cx, cy, botY)
    }

    private fun buildSword(
        cx: Float, cy: Float, hw: Float, hh: Float, aspectRatio: Float,
        primaryHex: String, secondaryHex: String, accentHex: String,
    ): BlueprintResult {
        val ink = 0xFF1E2233L
        val steel = col(primaryHex, 0xFFE2E8F0L)
        val guard = col(secondaryHex, 0xFFF59E0BL)
        val gem = col(accentHex, 0xFF38BDF8L)
        val els = mutableListOf<StrokeElement>()

        els += smoothClosed(
            pts = listOf(
                cx to cy - hh * 0.98f,
                cx + hw * 0.24f to cy - hh * 0.62f,
                cx + hw * 0.22f to cy + hh * 0.36f,
                cx - hw * 0.22f to cy + hh * 0.36f,
                cx - hw * 0.24f to cy - hh * 0.62f,
            ),
            color = ink, fill = steel, gradEnd = 0xFF94A3B8L, strokeWidth = 0.0042f, smooth = false, label = "blade",
        )
        els += openStroke(listOf(cx to cy - hh * 0.88f, cx to cy + hh * 0.32f), 0xFFFFFFFFL, 0.0028f, "blade_fuller", opacity = 0.75f)
        els += smoothClosed(
            pts = listOf(
                cx - hw * 0.72f to cy + hh * 0.34f,
                cx + hw * 0.72f to cy + hh * 0.34f,
                cx + hw * 0.60f to cy + hh * 0.50f,
                cx - hw * 0.60f to cy + hh * 0.50f,
            ),
            color = ink, fill = guard, gradEnd = 0xFFB45309L, strokeWidth = 0.004f, smooth = false, label = "crossguard",
        )
        els += shapeRect(cx - hw * 0.14f, cy + hh * 0.50f, cx + hw * 0.14f, cy + hh * 0.88f, ink, 0xFF582F0EL, strokeWidth = 0.0032f, label = "hilt")
        val pomRy = hh * 0.10f
        val pomRx = rxForRy(pomRy, aspectRatio)
        els += shapeOval(cx - pomRx, cy + hh * 0.92f - pomRy, cx + pomRx, cy + hh * 0.92f + pomRy, ink, gem, strokeWidth = 0.003f, label = "pommel")
        return BlueprintResult("SWORD", "Sword", els, false, cx, cy, cy + hh)
    }

    private fun buildLantern(
        cx: Float, cy: Float, hw: Float, hh: Float, aspectRatio: Float,
        primaryHex: String, secondaryHex: String,
    ): BlueprintResult {
        val ink = 0xFF282034L
        val paper = col(primaryHex, 0xFFFFB703L)
        val cap = col(secondaryHex, 0xFF3B2828L)
        val els = mutableListOf<StrokeElement>()
        val glowRy = hh * 0.85f
        val glowRx = rxForRy(glowRy, aspectRatio)
        val bodyRy = hh * 0.50f
        val bodyRx = rxForRy(bodyRy * 0.92f, aspectRatio)
        els += shapeOval(cx - glowRx, cy - glowRy * 0.95f, cx + glowRx, cy + glowRy * 0.85f, 0x00000000L, 0xFFFFE599L, opacity = 0.28f, label = "lantern_glow")
        els += shapeOval(cx - bodyRx, cy - bodyRy, cx + bodyRx, cy + bodyRy, ink, paper, gradEnd = 0xFFFB8500L, gradStyle = GradientStyle.RADIAL, strokeWidth = 0.0040f, label = "lantern_body")
        els += openStroke(listOf(cx - bodyRx * 0.92f to cy - bodyRy * 0.34f, cx + bodyRx * 0.92f to cy - bodyRy * 0.34f), ink, 0.0018f, "rib_top", opacity = 0.45f)
        els += openStroke(listOf(cx - bodyRx * 0.92f to cy + bodyRy * 0.34f, cx + bodyRx * 0.92f to cy + bodyRy * 0.34f), ink, 0.0018f, "rib_bot", opacity = 0.45f)
        els += shapeRect(cx - bodyRx * 0.52f, cy - bodyRy - hh * 0.14f, cx + bodyRx * 0.52f, cy - bodyRy + hh * 0.05f, ink, cap, strokeWidth = 0.003f, label = "lantern_cap")
        els += shapeRect(cx - bodyRx * 0.46f, cy + bodyRy - hh * 0.05f, cx + bodyRx * 0.46f, cy + bodyRy + hh * 0.13f, ink, cap, strokeWidth = 0.003f, label = "lantern_base")
        els += openStroke(listOf(cx to cy + bodyRy + hh * 0.13f, cx to cy + bodyRy + hh * 0.44f), 0xFFE63946L, 0.004f, "tassel")
        return BlueprintResult("LANTERN", "Lantern", els, true, cx, cy, cy + bodyRy + hh * 0.44f)
    }

    private fun buildCloud(
        cx: Float, cy: Float, hw: Float, hh: Float,
        primaryHex: String, secondaryHex: String,
    ): BlueprintResult {
        val top = col(primaryHex, 0xFFFFFFFFL)
        val bot = col(secondaryHex, 0xFFC7D7F5L)
        val els = listOf(
            smoothClosed(
                pts = listOf(
                    cx - hw * 0.94f to cy + hh * 0.42f,
                    cx - hw * 0.86f to cy - hh * 0.04f,
                    cx - hw * 0.42f to cy - hh * 0.32f,
                    cx - hw * 0.10f to cy - hh * 0.78f,
                    cx + hw * 0.40f to cy - hh * 0.54f,
                    cx + hw * 0.78f to cy - hh * 0.12f,
                    cx + hw * 0.94f to cy + hh * 0.42f,
                ),
                color = 0xFF94A3B8L, fill = top, gradEnd = bot, strokeWidth = 0.0024f, label = "cloud_body",
            )
        )
        return BlueprintResult("CLOUD", "Cloud", els, true, cx, cy, cy + hh * 0.42f)
    }

    private fun buildBird(
        cx: Float, cy: Float, hw: Float, hh: Float, aspectRatio: Float,
        primaryHex: String, secondaryHex: String, accentHex: String,
    ): BlueprintResult {
        val ink = 0xFF1E2233L
        val bodyCol = col(primaryHex, 0xFF38BDF8L)
        val wingDark = col(secondaryHex, 0xFF1D4ED8L)
        val beak = col(accentHex, 0xFFFBBF24L)
        val els = mutableListOf<StrokeElement>()
        val leftWing = smoothClosed(
            pts = listOf(
                cx - hw * 0.14f to cy,
                cx - hw * 0.58f to cy - hh * 0.78f,
                cx - hw * 0.98f to cy - hh * 0.56f,
                cx - hw * 0.62f to cy + hh * 0.06f,
            ),
            color = ink, fill = bodyCol, gradEnd = wingDark, strokeWidth = 0.004f, label = "left_wing",
        )
        els += leftWing
        AiArtistAnchorEngine.buildMirroredTwin(leftWing, cx)?.let { els += it }
        val bRy = hh * 0.32f
        val bRx = rxForRy(bRy * 0.92f, aspectRatio)
        els += shapeOval(cx - bRx, cy - bRy, cx + bRx, cy + bRy, ink, bodyCol, gradEnd = wingDark, strokeWidth = 0.004f, label = "bird_body")
        els += smoothClosed(listOf(cx - bRx * 0.30f to cy - bRy * 0.25f, cx + bRx * 0.30f to cy - bRy * 0.25f, cx to cy + bRy * 0.22f), ink, beak, smooth = false, strokeWidth = 0.002f, label = "beak")
        val eyeRy = bRy * 0.19f
        val eyeRx = rxForRy(eyeRy, aspectRatio)
        val eyeCx = cx - bRx * 0.46f
        val eyeCy = cy - bRy * 0.34f
        val leftEye = shapeOval(eyeCx - eyeRx, eyeCy - eyeRy, eyeCx + eyeRx, eyeCy + eyeRy, 0x00000000L, 0xFF0F172AL, strokeWidth = 0.0012f, label = "left_eye")
        val leftCatch = shapeOval(eyeCx - eyeRx * 0.45f, eyeCy - eyeRy * 0.55f, eyeCx + eyeRx * 0.10f, eyeCy - eyeRy * 0.02f, 0x00000000L, 0xFFFFFFFFL, strokeWidth = 0.0012f, label = "left_eye_catchlight")
        listOf(leftEye, leftCatch).forEach { el ->
            els += el
            AiArtistAnchorEngine.buildMirroredTwin(el, cx)?.let { els += it }
        }
        return BlueprintResult("BIRD", "Bird", els, false, cx, cy, cy + bRy)
    }

    private fun buildFlower(
        cx: Float, cy: Float, hw: Float, hh: Float, aspectRatio: Float,
        primaryHex: String, secondaryHex: String, accentHex: String,
    ): BlueprintResult {
        val ink = 0xFF3B2828L
        val petal = col(primaryHex, 0xFFFF8FABL)
        val petalTip = col(secondaryHex, 0xFFFFE5ECL)
        val center = col(accentHex, 0xFFFFD166L)
        val headY = cy - hh * 0.22f
        val els = mutableListOf<StrokeElement>()
        els += openStroke(listOf(cx to cy + hh * 0.92f, cx + hw * 0.08f to cy + hh * 0.36f, cx to headY), 0xFF2D6A4FL, 0.0055f, "stem")
        val rY = hh * 0.46f
        val rX = rxForRy(rY, aspectRatio)
        for (i in 0 until 5) {
            val ang = (i / 5.0) * Math.PI * 2.0 - Math.PI / 2.0
            val px = cx + kotlin.math.cos(ang).toFloat() * rX * 0.72f
            val py = headY + kotlin.math.sin(ang).toFloat() * rY * 0.72f
            val pRy = rY * 0.42f
            val pRx = rxForRy(pRy, aspectRatio)
            els += shapeOval(px - pRx, py - pRy, px + pRx, py + pRy, ink, petal, gradEnd = petalTip, strokeWidth = 0.0024f, label = "petal_$i")
        }
        val cRy = rY * 0.34f
        val cRx = rxForRy(cRy, aspectRatio)
        els += shapeOval(cx - cRx, headY - cRy, cx + cRx, headY + cRy, ink, center, strokeWidth = 0.0022f, label = "flower_center")
        return BlueprintResult("FLOWER", "Flower", els, true, cx, cy, cy + hh * 0.92f)
    }

    private fun buildCrystal(
        cx: Float, cy: Float, hw: Float, hh: Float,
        primaryHex: String, secondaryHex: String,
    ): BlueprintResult {
        val ink = 0xFF1E1B4BL
        val main = col(primaryHex, 0xFF38BDF8L)
        val deep = col(secondaryHex, 0xFF6366F1L)
        val baseY = cy + hh * 0.85f
        val els = mutableListOf<StrokeElement>()
        val leftShard = smoothClosed(
            pts = listOf(cx - hw * 0.24f to baseY, cx - hw * 0.88f to cy + hh * 0.08f, cx - hw * 0.56f to cy - hh * 0.42f, cx - hw * 0.08f to baseY - hh * 0.12f),
            color = ink, fill = main, gradEnd = deep, strokeWidth = 0.0038f, smooth = false, label = "left_shard",
        )
        els += leftShard
        AiArtistAnchorEngine.buildMirroredTwin(leftShard, cx)?.let { els += it }
        els += smoothClosed(
            pts = listOf(cx - hw * 0.34f to baseY, cx - hw * 0.38f to cy - hh * 0.34f, cx to cy - hh * 0.98f, cx + hw * 0.38f to cy - hh * 0.34f, cx + hw * 0.34f to baseY),
            color = ink, fill = main, gradEnd = deep, strokeWidth = 0.0044f, smooth = false, label = "main_crystal",
        )
        els += openStroke(listOf(cx - hw * 0.12f to cy - hh * 0.72f, cx - hw * 0.14f to cy + hh * 0.42f), 0xFFFFFFFFL, 0.0035f, "crystal_glint", opacity = 0.72f)
        return BlueprintResult("CRYSTAL", "Crystal", els, true, cx, cy, baseY)
    }
}
