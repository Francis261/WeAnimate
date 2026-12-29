package com.example.ai

import com.example.data.model.BrushStyle
import com.example.data.model.GradientStyle
import com.example.data.model.NormalizedPoint
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement

/**
 * Generated studio-grade editable vector prop with its exact contact surface metadata
 * so existing animations (e.g. a bouncing ball) can align onto `(centerX, surfaceY)` with zero guesswork.
 */
data class GeneratedStudioProp(
    val preset: String,
    val displayName: String,
    val centerX: Float,
    val surfaceY: Float,
    val widthNorm: Float,
    val elements: List<StrokeElement>,
)

/**
 * Generates rich, solid, 3D-perspective, 100% editable native vector props for both the AI agent
 * and human artists — eliminating crooked wireframe outlines when adding furniture/surfaces to scenes.
 */
object AiStudioPropEngine {

    val SUPPORTED_PRESETS = setOf(
        "WOODEN_TABLE",
        "DESK",
        "ROUND_TABLE",
        "PLATFORM",
        "CHAIR",
        "STOOL",
        "LAMP",
        "POTTED_PLANT",
        "CONTACT_SHADOW",
    )

    fun normalizePreset(raw: String): String {
        val up = raw.trim().uppercase()
        if (up in SUPPORTED_PRESETS) return up
        return when {
            "SHADOW" in up -> "CONTACT_SHADOW"
            "ROUND" in up || "CAFE" in up || "SIDE TABLE" in up || "PEDESTAL" in up -> "ROUND_TABLE"
            "DESK" in up || "WORKBENCH" in up || "COUNTER" in up -> "DESK"
            "TABLE" in up -> "WOODEN_TABLE"
            "STOOL" in up -> "STOOL"
            "CHAIR" in up || "SEAT" in up || "BENCH" in up -> "CHAIR"
            "STAGE" in up || "PLATFORM" in up || "PLINTH" in up || "BOX" in up || "FLOOR" in up -> "PLATFORM"
            "LAMP" in up || "LIGHT" in up -> "LAMP"
            "PLANT" in up || "POT" in up || "FLOWER" in up -> "POTTED_PLANT"
            else -> "WOODEN_TABLE"
        }
    }

    fun generateProp(
        preset: String,
        centerX: Float = 0.50f,
        surfaceY: Float = 0.66f,
        widthNorm: Float = 0.58f,
        primaryHex: String = "",
        secondaryHex: String = "",
    ): GeneratedStudioProp {
        val norm = normalizePreset(preset)
        val cx = centerX.coerceIn(0.18f, 0.82f)
        val sy = surfaceY.coerceIn(0.42f, 0.84f)
        val w = widthNorm.coerceIn(0.14f, 0.88f)
        val c1 = com.example.ai.artist.AiArtistNativeToolExecutor.parseNamedOrHexColor(primaryHex)
        val c2 = com.example.ai.artist.AiArtistNativeToolExecutor.parseNamedOrHexColor(secondaryHex)

        val (title, els) = when (norm) {
            "WOODEN_TABLE" -> "Wooden Table" to buildWoodenTable(
                cx = cx,
                surfaceY = sy,
                width = w,
                topWood = c1 ?: 0xFFC58B55L,
                darkWood = c2 ?: 0xFF6B3E1EL,
            )
            "DESK" -> "Studio Desk" to buildStudioDesk(
                cx = cx,
                surfaceY = sy,
                width = w.coerceAtLeast(0.42f),
                topWood = c1 ?: 0xFFBA8456L,
                bodyColor = c2 ?: 0xFF3E4A5CL,
            )
            "ROUND_TABLE" -> "Round Table" to buildRoundTable(
                cx = cx,
                surfaceY = sy,
                width = w.coerceAtMost(0.62f),
                topWood = c1 ?: 0xFFCA9460L,
                darkWood = c2 ?: 0xFF5D351CL,
            )
            "PLATFORM" -> "Stage Platform" to buildPlatform(
                cx = cx,
                surfaceY = sy,
                width = w.coerceAtLeast(0.30f),
                topColor = c1 ?: 0xFF5B6B82L,
                sideColor = c2 ?: 0xFF283244L,
            )
            "CHAIR" -> "Chair" to buildChair(
                cx = cx,
                surfaceY = sy,
                width = w.coerceIn(0.18f, 0.42f),
                wood = c1 ?: 0xFFB07846L,
                darkWood = c2 ?: 0xFF5A341BL,
            )
            "STOOL" -> "Stool" to buildStool(
                cx = cx,
                surfaceY = sy,
                width = w.coerceIn(0.16f, 0.36f),
                topColor = c1 ?: 0xFFC2854FL,
                legColor = c2 ?: 0xFF4A2B18L,
            )
            "LAMP" -> "Desk Lamp" to buildLamp(
                cx = cx,
                surfaceY = sy,
                width = w.coerceIn(0.12f, 0.30f),
                shadeColor = c1 ?: 0xFFE8B44CL,
                metalColor = c2 ?: 0xFF364152L,
            )
            "POTTED_PLANT" -> "Potted Plant" to buildPottedPlant(
                cx = cx,
                surfaceY = sy,
                width = w.coerceIn(0.14f, 0.34f),
                potColor = c1 ?: 0xFFC96A4BL,
                leafColor = c2 ?: 0xFF3B8F56L,
            )
            else -> "Contact Shadow" to buildContactShadow(
                cx = cx,
                surfaceY = sy,
                width = w.coerceIn(0.08f, 0.36f),
                color = c1 ?: 0xFF1A120FL,
            )
        }
        return GeneratedStudioProp(
            preset = norm,
            displayName = title,
            centerX = cx,
            surfaceY = sy,
            widthNorm = w,
            elements = els,
        )
    }

    private fun buildWoodenTable(
        cx: Float,
        surfaceY: Float,
        width: Float,
        topWood: Long,
        darkWood: Long,
    ): List<StrokeElement> {
        val out = mutableListOf<StrokeElement>()
        val halfFront = width * 0.50f
        val halfBack = width * 0.42f
        val depthHalf = (width * 0.085f).coerceIn(0.032f, 0.068f)
        val backY = (surfaceY - depthHalf).coerceAtLeast(0.32f)
        val frontY = (surfaceY + depthHalf).coerceAtMost(0.84f)
        val slabThick = (width * 0.052f).coerceIn(0.024f, 0.044f)
        val apronBottom = frontY + slabThick + (width * 0.055f).coerceIn(0.024f, 0.046f)
        val floorY = (frontY + width * 0.40f).coerceIn(apronBottom + 0.10f, 0.94f)
        val backFloorY = (floorY - (floorY - frontY) * 0.16f).coerceIn(apronBottom + 0.05f, floorY - 0.02f)

        val ink = blendColor(darkWood, 0xFF170D08L, 0.62f)
        val legFrontTop = blendColor(darkWood, topWood, 0.34f)
        val legFrontBot = blendColor(darkWood, ink, 0.25f)
        val legBackTop = blendColor(darkWood, ink, 0.42f)
        val legBackBot = blendColor(darkWood, ink, 0.62f)
        val slabTopLight = blendColor(topWood, 0xFFFFE6C4L, 0.26f)
        val slabFront = blendColor(topWood, darkWood, 0.52f)
        val apronColor = blendColor(darkWood, ink, 0.18f)
        val legW = (width * 0.058f).coerceIn(0.022f, 0.040f)
        val backLegW = legW * 0.80f

        // 1. Soft grounded ambient floor shadow underneath the whole table
        out.add(ovalFill(cx - halfFront * 1.02f, backFloorY - 0.015f, cx + halfFront * 1.02f, floorY + 0.042f, 0xFF160D09L, opacity = 0.24f, brush = BrushStyle.AIRBRUSH_SOFT))
        // Tighter contact ovals under front legs
        val flX = cx - halfFront + legW * 0.85f
        val frX = cx + halfFront - legW * 0.85f
        val blX = cx - halfBack + backLegW * 1.4f
        val brX = cx + halfBack - backLegW * 1.4f
        out.add(ovalFill(flX - legW * 0.9f, floorY - 0.010f, flX + legW * 0.9f, floorY + 0.020f, 0xFF120906L, opacity = 0.36f, brush = BrushStyle.AIRBRUSH_SOFT))
        out.add(ovalFill(frX - legW * 0.9f, floorY - 0.010f, frX + legW * 0.9f, floorY + 0.020f, 0xFF120906L, opacity = 0.36f, brush = BrushStyle.AIRBRUSH_SOFT))

        // 2. Darker recessed back legs + rear stretcher rail (gives unmistakable 3D depth)
        out.add(polyFill(listOf(blX - backLegW * 0.55f to frontY + slabThick * 0.4f, blX + backLegW * 0.55f to frontY + slabThick * 0.4f, blX + backLegW * 0.36f to backFloorY, blX - backLegW * 0.36f to backFloorY), legBackTop, legBackBot, "table_back_leg_l"))
        out.add(polyFill(listOf(brX - backLegW * 0.55f to frontY + slabThick * 0.4f, brX + backLegW * 0.55f to frontY + slabThick * 0.4f, brX + backLegW * 0.36f to backFloorY, brX - backLegW * 0.36f to backFloorY), legBackTop, legBackBot, "table_back_leg_r"))
        val railY = backFloorY - (backFloorY - apronBottom) * 0.34f
        out.add(rectGrad(blX, railY, brX, railY + legW * 0.42f, legBackTop, legBackBot, label = "table_stretcher"))

        // 3. Shaded side/front under-apron rails beneath tabletop
        out.add(rectGrad(flX - legW * 0.1f, frontY + slabThick * 0.7f, frX + legW * 0.1f, apronBottom, apronColor, ink, label = "table_apron"))
        out.add(polyOutline(listOf(flX - legW * 0.1f to frontY + slabThick * 0.7f, frX + legW * 0.1f to frontY + slabThick * 0.7f, frX + legW * 0.1f to apronBottom, flX - legW * 0.1f to apronBottom), ink, 0.0045f))

        // 4. Tapered front legs with crisp bevel highlight strip & outline
        listOf(flX to "table_front_leg_l", frX to "table_front_leg_r").forEach { (lx, tag) ->
            val pts = listOf(
                lx - legW * 0.55f to frontY + slabThick * 0.55f,
                lx + legW * 0.55f to frontY + slabThick * 0.55f,
                lx + legW * 0.38f to floorY,
                lx - legW * 0.38f to floorY,
            )
            out.add(polyFill(pts, legFrontTop, legFrontBot, tag))
            // Lit left face highlight
            out.add(lineStroke(lx - legW * 0.34f, frontY + slabThick * 0.85f, lx - legW * 0.24f, floorY - 0.01f, slabTopLight, width = 0.005f, opacity = 0.52f))
            // Subtle shadow under tabletop overhang
            out.add(rectGrad(lx - legW * 0.55f, frontY + slabThick * 0.55f, lx + legW * 0.55f, frontY + slabThick * 1.45f, ink, apronColor, opacity = 0.55f))
            out.add(polyOutline(pts, ink, 0.005f))
        }

        // 5. Tabletop front thickness slab (gives real chunky solid wood volume)
        val slabPts = listOf(
            cx - halfFront to frontY,
            cx + halfFront to frontY,
            cx + halfFront to frontY + slabThick,
            cx - halfFront to frontY + slabThick,
        )
        out.add(polyFill(slabPts, slabFront, ink, "table_front_edge"))
        out.add(polyOutline(slabPts, ink, 0.0055f))

        // 6. Perspective tabletop surface quad with warm wood gradient & wood grain lines
        val topPts = listOf(
            cx - halfBack to backY,
            cx + halfBack to backY,
            cx + halfFront to frontY,
            cx - halfFront to frontY,
        )
        out.add(polyFill(topPts, slabTopLight, topWood, "table_top"))
        // Subtle horizontal wood grain streaks across tabletop plane
        listOf(0.28f, 0.52f, 0.76f).forEach { frac ->
            val gy = backY + (frontY - backY) * frac
            val hw = halfBack + (halfFront - halfBack) * frac
            out.add(lineStroke(cx - hw * 0.88f, gy, cx + hw * 0.88f, gy + 0.002f, darkWood, width = 0.003f, opacity = 0.26f))
        }
        // Crisp sunlit bevel highlight right along the front edge
        out.add(lineStroke(cx - halfFront + 0.012f, frontY - 0.002f, cx + halfFront - 0.012f, frontY - 0.002f, 0xFFFFF0D4L, width = 0.006f, opacity = 0.72f))
        out.add(polyOutline(topPts, ink, 0.006f))

        // 7. Subtle grounded contact shadow ellipse right at (cx, surfaceY) for resting/bouncing objects
        val shHalf = (width * 0.14f).coerceIn(0.05f, 0.11f)
        out.add(ovalFill(cx - shHalf, surfaceY - 0.012f, cx + shHalf, surfaceY + 0.016f, ink, opacity = 0.28f, brush = BrushStyle.AIRBRUSH_SOFT, label = "table_contact_shadow"))
        return out
    }

    private fun buildStudioDesk(
        cx: Float,
        surfaceY: Float,
        width: Float,
        topWood: Long,
        bodyColor: Long,
    ): List<StrokeElement> {
        val out = mutableListOf<StrokeElement>()
        val halfF = width * 0.50f
        val halfB = width * 0.44f
        val depthH = (width * 0.075f).coerceIn(0.030f, 0.058f)
        val backY = (surfaceY - depthH).coerceAtLeast(0.32f)
        val frontY = (surfaceY + depthH).coerceAtMost(0.82f)
        val slabT = (width * 0.045f).coerceIn(0.022f, 0.038f)
        val floorY = (frontY + width * 0.36f).coerceIn(frontY + 0.18f, 0.94f)
        val ink = 0xFF141821L
        val bodyDark = blendColor(bodyColor, ink, 0.42f)
        val topLight = blendColor(topWood, 0xFFFFEAD0L, 0.28f)
        val pedW = width * 0.24f

        out.add(ovalFill(cx - halfF * 1.02f, floorY - 0.025f, cx + halfF * 1.02f, floorY + 0.035f, ink, opacity = 0.24f, brush = BrushStyle.AIRBRUSH_SOFT))
        // Left steel frame leg
        val lx = cx - halfF + 0.035f
        out.add(rectGrad(lx, frontY + slabT * 0.6f, lx + 0.034f, floorY, bodyColor, bodyDark, label = "desk_leg_l"))
        out.add(rectGrad(lx + 0.034f, frontY + slabT * 0.6f, lx + 0.042f, floorY, bodyDark, ink))
        // Right drawer pedestal cabinet
        val rx2 = cx + halfF - 0.022f
        val rx1 = rx2 - pedW
        out.add(rectGrad(rx1, frontY + slabT * 0.6f, rx2, floorY, bodyColor, bodyDark, label = "desk_cabinet"))
        // 3 drawers with crisp bevel seams & warm brass pulls
        val dTop = frontY + slabT + 0.014f
        val dH = (floorY - dTop - 0.028f) / 3f
        repeat(3) { i ->
            val y1 = dTop + i * dH + 0.004f
            val y2 = y1 + dH - 0.010f
            out.add(rectGrad(rx1 + 0.012f, y1, rx2 - 0.012f, y2, blendColor(bodyColor, 0xFFFFFFFFL, 0.06f), bodyDark))
            val hy = (y1 + y2) * 0.5f
            out.add(lineStroke((rx1 + rx2) * 0.5f - 0.024f, hy, (rx1 + rx2) * 0.5f + 0.024f, hy, 0xFFE6BE6EL, width = 0.006f))
        }
        // Center modesty apron
        out.add(rectGrad(lx + 0.034f, frontY + slabT * 0.7f, rx1, frontY + slabT + 0.055f, bodyDark, ink))
        // Thick wood desktop slab + perspective top
        val slabPts = listOf(cx - halfF to frontY, cx + halfF to frontY, cx + halfF to frontY + slabT, cx - halfF to frontY + slabT)
        out.add(polyFill(slabPts, blendColor(topWood, ink, 0.45f), ink, "desk_front_edge"))
        out.add(polyOutline(slabPts, ink, 0.0055f))
        val topPts = listOf(cx - halfB to backY, cx + halfB to backY, cx + halfF to frontY, cx - halfF to frontY)
        out.add(polyFill(topPts, topLight, topWood, "desk_top"))
        out.add(lineStroke(cx - halfF + 0.012f, frontY - 0.002f, cx + halfF - 0.012f, frontY - 0.002f, 0xFFFFF3DAL, width = 0.006f, opacity = 0.7f))
        out.add(polyOutline(topPts, ink, 0.006f))
        out.add(ovalFill(cx - width * 0.12f, surfaceY - 0.012f, cx + width * 0.12f, surfaceY + 0.016f, ink, opacity = 0.26f, brush = BrushStyle.AIRBRUSH_SOFT))
        return out
    }

    private fun buildRoundTable(
        cx: Float,
        surfaceY: Float,
        width: Float,
        topWood: Long,
        darkWood: Long,
    ): List<StrokeElement> {
        val out = mutableListOf<StrokeElement>()
        val rx = width * 0.50f
        val ry = (width * 0.14f).coerceIn(0.045f, 0.088f)
        val slabT = (width * 0.055f).coerceIn(0.022f, 0.036f)
        val floorY = (surfaceY + ry + width * 0.46f).coerceIn(surfaceY + 0.22f, 0.94f)
        val ink = blendColor(darkWood, 0xFF150C07L, 0.65f)
        val topLight = blendColor(topWood, 0xFFFFE9C8L, 0.28f)

        out.add(ovalFill(cx - rx * 0.78f, floorY - 0.020f, cx + rx * 0.78f, floorY + 0.038f, ink, opacity = 0.28f, brush = BrushStyle.AIRBRUSH_SOFT))
        // Splayed pedestal base
        out.add(ovalFill(cx - rx * 0.42f, floorY - 0.026f, cx + rx * 0.42f, floorY + 0.022f, darkWood, ink, label = "table_base"))
        out.add(rectGrad(cx - width * 0.055f, surfaceY + ry * 0.4f, cx + width * 0.055f, floorY - 0.005f, darkWood, ink, label = "table_column"))
        // Underside rim
        out.add(ovalFill(cx - rx, surfaceY - ry + slabT, cx + rx, surfaceY + ry + slabT, blendColor(topWood, ink, 0.52f), ink, label = "table_rim"))
        // Top elliptical surface
        out.add(ovalFill(cx - rx, surfaceY - ry, cx + rx, surfaceY + ry, topLight, topWood, label = "table_top"))
        out.add(ovalFill(cx - rx * 0.68f, surfaceY - ry * 0.72f, cx + rx * 0.68f, surfaceY - ry * 0.12f, 0xFFFFF2DBL, opacity = 0.22f, brush = BrushStyle.AIRBRUSH_SOFT))
        out.add(ovalOutline(cx - rx, surfaceY - ry, cx + rx, surfaceY + ry, ink, 0.006f))
        out.add(ovalFill(cx - width * 0.16f, surfaceY - 0.012f, cx + width * 0.16f, surfaceY + 0.016f, ink, opacity = 0.26f, brush = BrushStyle.AIRBRUSH_SOFT))
        return out
    }

    private fun buildPlatform(
        cx: Float,
        surfaceY: Float,
        width: Float,
        topColor: Long,
        sideColor: Long,
    ): List<StrokeElement> {
        val out = mutableListOf<StrokeElement>()
        val halfF = width * 0.50f
        val halfB = width * 0.42f
        val depthH = (width * 0.09f).coerceIn(0.032f, 0.068f)
        val backY = (surfaceY - depthH).coerceAtLeast(0.32f)
        val frontY = (surfaceY + depthH).coerceAtMost(0.84f)
        val botY = (frontY + width * 0.24f).coerceIn(frontY + 0.08f, 0.94f)
        val ink = 0xFF101520L
        val topLit = blendColor(topColor, 0xFFFFFFFFL, 0.22f)

        out.add(ovalFill(cx - halfF * 1.04f, botY - 0.015f, cx + halfF * 1.04f, botY + 0.04f, ink, opacity = 0.30f, brush = BrushStyle.AIRBRUSH_SOFT))
        val frontPts = listOf(cx - halfF to frontY, cx + halfF to frontY, cx + halfF to botY, cx - halfF to botY)
        out.add(polyFill(frontPts, sideColor, ink, "platform_front"))
        out.add(polyOutline(frontPts, ink, 0.0055f))
        val topPts = listOf(cx - halfB to backY, cx + halfB to backY, cx + halfF to frontY, cx - halfF to frontY)
        out.add(polyFill(topPts, topLit, topColor, "platform_top"))
        out.add(lineStroke(cx - halfF + 0.01f, frontY - 0.002f, cx + halfF - 0.01f, frontY - 0.002f, 0xFFEAF2FFL, width = 0.006f, opacity = 0.65f))
        out.add(polyOutline(topPts, ink, 0.006f))
        return out
    }

    private fun buildChair(cx: Float, surfaceY: Float, width: Float, wood: Long, darkWood: Long): List<StrokeElement> {
        val out = mutableListOf<StrokeElement>()
        val hw = width * 0.50f
        val ink = blendColor(darkWood, 0xFF140C07L, 0.6f)
        val backTopY = (surfaceY - width * 1.15f).coerceAtLeast(0.18f)
        val floorY = (surfaceY + width * 0.85f).coerceIn(surfaceY + 0.14f, 0.94f)
        val legW = (width * 0.12f).coerceIn(0.016f, 0.032f)

        out.add(ovalFill(cx - hw * 1.05f, floorY - 0.014f, cx + hw * 1.05f, floorY + 0.028f, ink, opacity = 0.25f, brush = BrushStyle.AIRBRUSH_SOFT))
        // Backrest posts & slats
        out.add(rectGrad(cx - hw * 0.86f, backTopY, cx - hw * 0.86f + legW, surfaceY + 0.02f, wood, darkWood))
        out.add(rectGrad(cx + hw * 0.86f - legW, backTopY, cx + hw * 0.86f, surfaceY + 0.02f, wood, darkWood))
        out.add(rectGrad(cx - hw * 0.86f, backTopY + 0.012f, cx + hw * 0.86f, backTopY + 0.068f, blendColor(wood, 0xFFFFE6C4L, 0.20f), darkWood))
        out.add(rectGrad(cx - hw * 0.82f, (backTopY + surfaceY) * 0.52f, cx + hw * 0.82f, (backTopY + surfaceY) * 0.52f + 0.028f, wood, darkWood))
        // Legs
        out.add(rectGrad(cx - hw * 0.82f, surfaceY + 0.02f, cx - hw * 0.82f + legW, floorY, wood, ink))
        out.add(rectGrad(cx + hw * 0.82f - legW, surfaceY + 0.02f, cx + hw * 0.82f, floorY, wood, ink))
        // Seat cushion/plank
        val seatPts = listOf(cx - hw * 0.86f to surfaceY - 0.024f, cx + hw * 0.86f to surfaceY - 0.024f, cx + hw to surfaceY + 0.024f, cx - hw to surfaceY + 0.024f)
        out.add(polyFill(seatPts, blendColor(wood, 0xFFFFE8CCL, 0.22f), wood, "chair_seat"))
        out.add(rectGrad(cx - hw, surfaceY + 0.024f, cx + hw, surfaceY + 0.050f, darkWood, ink))
        out.add(polyOutline(seatPts, ink, 0.0055f))
        return out
    }

    private fun buildStool(cx: Float, surfaceY: Float, width: Float, topColor: Long, legColor: Long): List<StrokeElement> {
        val out = mutableListOf<StrokeElement>()
        val hw = width * 0.50f
        val floorY = (surfaceY + width * 1.1f).coerceIn(surfaceY + 0.14f, 0.94f)
        val ink = 0xFF140D09L
        out.add(ovalFill(cx - hw * 1.05f, floorY - 0.014f, cx + hw * 1.05f, floorY + 0.028f, ink, opacity = 0.26f, brush = BrushStyle.AIRBRUSH_SOFT))
        out.add(lineStroke(cx - hw * 0.62f, surfaceY + 0.02f, cx - hw * 0.84f, floorY, legColor, width = 0.018f))
        out.add(lineStroke(cx + hw * 0.62f, surfaceY + 0.02f, cx + hw * 0.84f, floorY, legColor, width = 0.018f))
        out.add(lineStroke(cx - hw * 0.72f, (surfaceY + floorY) * 0.56f, cx + hw * 0.72f, (surfaceY + floorY) * 0.56f, legColor, width = 0.010f))
        out.add(ovalFill(cx - hw, surfaceY - 0.014f, cx + hw, surfaceY + 0.044f, legColor, ink))
        out.add(ovalFill(cx - hw, surfaceY - 0.032f, cx + hw, surfaceY + 0.020f, blendColor(topColor, 0xFFFFE9C8L, 0.25f), topColor))
        out.add(ovalOutline(cx - hw, surfaceY - 0.032f, cx + hw, surfaceY + 0.020f, ink, 0.005f))
        return out
    }

    private fun buildLamp(cx: Float, surfaceY: Float, width: Float, shadeColor: Long, metalColor: Long): List<StrokeElement> {
        val out = mutableListOf<StrokeElement>()
        val h = width * 1.45f
        val topY = (surfaceY - h).coerceAtLeast(0.08f)
        val ink = 0xFF141821L
        out.add(ovalFill(cx - width * 0.45f, surfaceY - 0.012f, cx + width * 0.45f, surfaceY + 0.020f, ink, opacity = 0.28f, brush = BrushStyle.AIRBRUSH_SOFT))
        // Soft light cone cast downward
        out.add(polyFill(listOf(cx - width * 0.22f to topY + h * 0.30f, cx + width * 0.22f to topY + h * 0.30f, cx + width * 0.72f to surfaceY, cx - width * 0.72f to surfaceY), 0xFFFFF2B2L, 0xFFFFF2B2L, opacity = 0.20f, brush = BrushStyle.AIRBRUSH_SOFT))
        // Articulated neck & heavy base
        out.add(lineStroke(cx, surfaceY - 0.01f, cx - width * 0.14f, (surfaceY + topY) * 0.5f, metalColor, width = 0.014f))
        out.add(lineStroke(cx - width * 0.14f, (surfaceY + topY) * 0.5f, cx + width * 0.04f, topY + h * 0.20f, metalColor, width = 0.014f))
        out.add(ovalFill(cx - width * 0.36f, surfaceY - 0.026f, cx + width * 0.36f, surfaceY + 0.012f, metalColor, ink))
        // Shade
        val shadePts = listOf(cx - width * 0.22f to topY, cx + width * 0.22f to topY, cx + width * 0.46f to topY + h * 0.32f, cx - width * 0.46f to topY + h * 0.32f)
        out.add(polyFill(shadePts, blendColor(shadeColor, 0xFFFFFFFFL, 0.22f), shadeColor, "lamp_shade"))
        out.add(polyOutline(shadePts, ink, 0.005f))
        return out
    }

    private fun buildPottedPlant(cx: Float, surfaceY: Float, width: Float, potColor: Long, leafColor: Long): List<StrokeElement> {
        val out = mutableListOf<StrokeElement>()
        val ink = 0xFF1A1410L
        val potH = width * 0.65f
        val potTop = (surfaceY - potH).coerceAtLeast(0.30f)
        out.add(ovalFill(cx - width * 0.38f, surfaceY - 0.010f, cx + width * 0.38f, surfaceY + 0.020f, ink, opacity = 0.28f, brush = BrushStyle.AIRBRUSH_SOFT))
        // Layered green leaves behind rim
        val leafDark = blendColor(leafColor, 0xFF0E2C18L, 0.42f)
        val leafLight = blendColor(leafColor, 0xFFC8F7A8L, 0.28f)
        out.add(ovalFill(cx - width * 0.52f, potTop - width * 0.68f, cx - width * 0.02f, potTop + 0.02f, leafDark, leafColor))
        out.add(ovalFill(cx + width * 0.02f, potTop - width * 0.72f, cx + width * 0.54f, potTop + 0.02f, leafColor, leafDark))
        out.add(ovalFill(cx - width * 0.24f, potTop - width * 0.92f, cx + width * 0.24f, potTop + 0.02f, leafLight, leafColor))
        // Terracotta pot & rim lip
        val potPts = listOf(cx - width * 0.36f to potTop, cx + width * 0.36f to potTop, cx + width * 0.24f to surfaceY, cx - width * 0.24f to surfaceY)
        out.add(polyFill(potPts, blendColor(potColor, 0xFFFFD6B8L, 0.18f), blendColor(potColor, ink, 0.38f), "plant_pot"))
        out.add(polyOutline(potPts, ink, 0.005f))
        out.add(rectGrad(cx - width * 0.40f, potTop - 0.018f, cx + width * 0.40f, potTop + 0.018f, blendColor(potColor, 0xFFFFDFC8L, 0.25f), potColor))
        return out
    }

    private fun buildContactShadow(cx: Float, surfaceY: Float, width: Float, color: Long): List<StrokeElement> =
        listOf(
            ovalFill(cx - width * 0.50f, surfaceY - 0.016f, cx + width * 0.50f, surfaceY + 0.020f, color, opacity = 0.26f, brush = BrushStyle.AIRBRUSH_SOFT, label = "contact_shadow_outer"),
            ovalFill(cx - width * 0.28f, surfaceY - 0.009f, cx + width * 0.28f, surfaceY + 0.012f, color, opacity = 0.44f, brush = BrushStyle.AIRBRUSH_SOFT, label = "contact_shadow_core"),
        )

    private fun rectGrad(
        x1: Float, y1: Float, x2: Float, y2: Float,
        top: Long, bottom: Long, opacity: Float = 1f,
        label: String = "",
    ) = StrokeElement(
        points = listOf(
            NormalizedPoint(x1.coerceIn(0f, 1f), y1.coerceIn(0f, 1f)),
            NormalizedPoint(x2.coerceIn(0f, 1f), y2.coerceIn(0f, 1f)),
        ),
        colorArgb = top,
        gradientEndColorArgb = bottom,
        gradientStyle = GradientStyle.LINEAR,
        shapeKind = ShapeKind.RECT,
        shapeFilled = true,
        opacity = opacity.coerceIn(0.05f, 1f),
        strokeWidthNorm = 0.005f,
        brushStyle = BrushStyle.DIGITAL_PEN,
        label = label.ifBlank { null },
    )

    private fun ovalFill(
        x1: Float, y1: Float, x2: Float, y2: Float,
        color: Long, endColor: Long? = null, opacity: Float = 1f,
        brush: BrushStyle = BrushStyle.DIGITAL_PEN,
        label: String = "",
    ) = StrokeElement(
        points = listOf(
            NormalizedPoint(x1.coerceIn(0f, 1f), y1.coerceIn(0f, 1f)),
            NormalizedPoint(x2.coerceIn(0f, 1f), y2.coerceIn(0f, 1f)),
        ),
        colorArgb = color,
        gradientEndColorArgb = endColor,
        gradientStyle = if (endColor != null) GradientStyle.LINEAR else GradientStyle.NONE,
        shapeKind = ShapeKind.OVAL,
        shapeFilled = true,
        opacity = opacity.coerceIn(0.05f, 1f),
        strokeWidthNorm = 0.005f,
        brushStyle = brush,
        label = label.ifBlank { null },
    )

    private fun ovalOutline(x1: Float, y1: Float, x2: Float, y2: Float, color: Long, width: Float) =
        StrokeElement(
            points = listOf(
                NormalizedPoint(x1.coerceIn(0f, 1f), y1.coerceIn(0f, 1f)),
                NormalizedPoint(x2.coerceIn(0f, 1f), y2.coerceIn(0f, 1f)),
            ),
            colorArgb = color,
            shapeKind = ShapeKind.OVAL,
            shapeFilled = false,
            strokeWidthNorm = width.coerceIn(0.003f, 0.02f),
            brushStyle = BrushStyle.G_PEN,
        )

    private fun polyFill(
        pts: List<Pair<Float, Float>>,
        top: Long,
        bottom: Long,
        label: String = "",
        opacity: Float = 1f,
        brush: BrushStyle = BrushStyle.DIGITAL_PEN,
    ) = StrokeElement(
        points = pts.map { (x, y) -> NormalizedPoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f)) },
        colorArgb = top,
        gradientEndColorArgb = bottom,
        gradientStyle = GradientStyle.LINEAR,
        shapeKind = null,
        shapeFilled = true,
        opacity = opacity.coerceIn(0.05f, 1f),
        strokeWidthNorm = 0.005f,
        brushStyle = brush,
        label = label.ifBlank { null },
    )

    private fun polyOutline(pts: List<Pair<Float, Float>>, color: Long, width: Float): StrokeElement {
        val closed = if (pts.size >= 2) pts + pts.first() else pts
        return StrokeElement(
            points = closed.map { (x, y) -> NormalizedPoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f)) },
            colorArgb = color,
            shapeKind = null,
            shapeFilled = false,
            strokeWidthNorm = width.coerceIn(0.003f, 0.02f),
            brushStyle = BrushStyle.G_PEN,
        )
    }

    private fun lineStroke(
        x1: Float, y1: Float, x2: Float, y2: Float,
        color: Long, width: Float = 0.006f, opacity: Float = 1f,
    ) = StrokeElement(
        points = listOf(
            NormalizedPoint(x1.coerceIn(0f, 1f), y1.coerceIn(0f, 1f)),
            NormalizedPoint(x2.coerceIn(0f, 1f), y2.coerceIn(0f, 1f)),
        ),
        colorArgb = color,
        opacity = opacity.coerceIn(0.05f, 1f),
        strokeWidthNorm = width.coerceIn(0.003f, 0.025f),
        brushStyle = BrushStyle.DIGITAL_PEN,
    )

    private fun blendColor(a: Long, b: Long, t: Float): Long {
        val f = t.coerceIn(0f, 1f)
        val ar = (a shr 16) and 0xFF
        val ag = (a shr 8) and 0xFF
        val ab = a and 0xFF
        val br = (b shr 16) and 0xFF
        val bg = (b shr 8) and 0xFF
        val bb = b and 0xFF
        val r = (ar + (br - ar) * f).toInt().coerceIn(0, 255)
        val g = (ag + (bg - ag) * f).toInt().coerceIn(0, 255)
        val bl = (ab + (bb - ab) * f).toInt().coerceIn(0, 255)
        return 0xFF000000L or (r.toLong() shl 16) or (g.toLong() shl 8) or bl.toLong()
    }
}
