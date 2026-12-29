package com.example.ai

import com.example.data.model.BrushStyle
import com.example.data.model.GradientStyle
import com.example.data.model.NormalizedPoint
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Generates layered, TV/anime-style editable vector backdrop plates (gradients, silhouettes,
 * atmospheric mist, ocean reflections, clouds, stars, neon skylines) as native [StrokeElement]s.
 * Allows any agent model to establish a rich multi-plane background cleanly in a single call.
 */
object AiAnimeBackdropEngine {

    val SUPPORTED_PRESETS = setOf(
        "OCEAN_FJORD",
        "SUNSET_SKY",
        "STORM_SEA",
        "CYBER_CITY",
        "ANIME_MEADOW",
        "NIGHT_STARS",
        "DOJO_INTERIOR",
        "FOREST_SUNBEAM",
    )

    fun generateBackdrop(
        preset: String,
        primaryHex: String = "",
        secondaryHex: String = "",
        accentHex: String = "",
        seed: Int = 42,
    ): Pair<String, List<StrokeElement>> {
        val norm = normalizePreset(preset)
        val c1 = com.example.ai.artist.AiArtistNativeToolExecutor.parseNamedOrHexColor(primaryHex)
        val c2 = com.example.ai.artist.AiArtistNativeToolExecutor.parseNamedOrHexColor(secondaryHex)
        val c3 = com.example.ai.artist.AiArtistNativeToolExecutor.parseNamedOrHexColor(accentHex)
        val rng = Random(seed)

        val elements = when (norm) {
            "OCEAN_FJORD" -> buildOceanFjord(
                skyTop = c1 ?: 0xFF0F2A4BL,
                skyBottom = c2 ?: 0xFF60B2D8L,
                sunColor = c3 ?: 0xFFFFE6A7L,
                rng = rng,
            )
            "STORM_SEA" -> buildStormSea(
                skyTop = c1 ?: 0xFF0A1020L,
                skyBottom = c2 ?: 0xFF283D58L,
                accent = c3 ?: 0xFFB8E1FFL,
                rng = rng,
            )
            "SUNSET_SKY" -> buildSunsetSky(
                skyTop = c1 ?: 0xFF1F1638L,
                skyMid = c2 ?: 0xFFE85A71L,
                sunColor = c3 ?: 0xFFFFD166L,
                rng = rng,
            )
            "CYBER_CITY" -> buildCyberCity(
                skyTop = c1 ?: 0xFF080A1BL,
                horizon = c2 ?: 0xFF3E1854L,
                neon = c3 ?: 0xFF38BDF8L,
                rng = rng,
            )
            "ANIME_MEADOW" -> buildAnimeMeadow(
                skyTop = c1 ?: 0xFF1E88E5L,
                skyBottom = c2 ?: 0xFFB3E5FCL,
                grass = c3 ?: 0xFF4CAF50L,
                rng = rng,
            )
            "NIGHT_STARS" -> buildNightStars(
                skyTop = c1 ?: 0xFF050816L,
                skyBottom = c2 ?: 0xFF1B2B52L,
                moonColor = c3 ?: 0xFFFFF4D2L,
                rng = rng,
            )
            "DOJO_INTERIOR" -> buildDojoInterior(
                wallTop = c1 ?: 0xFF2A1D19L,
                woodColor = c2 ?: 0xFF5A3928L,
                glow = c3 ?: 0xFFF4D392L,
            )
            else -> buildForestSunbeam(
                canopyTop = c1 ?: 0xFF0D2E25L,
                midGreen = c2 ?: 0xFF2A6F4EL,
                sunbeam = c3 ?: 0xFFFFF3B0L,
                rng = rng,
            )
        }
        return norm to elements
    }

    private fun normalizePreset(raw: String): String {
        val up = raw.trim().uppercase()
        if (up in SUPPORTED_PRESETS) return up
        return when {
            "VIKING" in up || "FJORD" in up || "OCEAN" in up || "SEA" in up -> {
                if ("STORM" in up || "LIGHTNING" in up || "DARK" in up) "STORM_SEA" else "OCEAN_FJORD"
            }
            "STORM" in up || "RAIN" in up -> "STORM_SEA"
            "CITY" in up || "CYBER" in up || "NEON" in up || "TOKYO" in up -> "CYBER_CITY"
            "FOREST" in up || "WOOD" in up || "JUNGLE" in up -> "FOREST_SUNBEAM"
            "DOJO" in up || "ROOM" in up || "TEMPLE" in up || "INTERIOR" in up -> "DOJO_INTERIOR"
            "MEADOW" in up || "FIELD" in up || "HILL" in up || "GRASS" in up || "PARK" in up -> "ANIME_MEADOW"
            "NIGHT" in up || "STAR" in up || "MOON" in up || "SPACE" in up -> "NIGHT_STARS"
            "SUNSET" in up || "DUSK" in up || "DAWN" in up || "GOLDEN" in up -> "SUNSET_SKY"
            else -> "OCEAN_FJORD"
        }
    }

    private fun rectGrad(
        x1: Float, y1: Float, x2: Float, y2: Float,
        top: Long, bottom: Long, opacity: Float = 1f,
        brush: BrushStyle = BrushStyle.DIGITAL_PEN,
    ) = StrokeElement(
        points = listOf(NormalizedPoint(x1, y1), NormalizedPoint(x2, y2)),
        colorArgb = top,
        gradientEndColorArgb = bottom,
        gradientStyle = GradientStyle.LINEAR,
        shapeKind = ShapeKind.RECT,
        shapeFilled = true,
        opacity = opacity.coerceIn(0.05f, 1f),
        strokeWidthNorm = 0.006f,
        brushStyle = brush,
    )

    private fun ovalFill(
        x1: Float, y1: Float, x2: Float, y2: Float,
        color: Long, endColor: Long? = null, opacity: Float = 1f,
        brush: BrushStyle = BrushStyle.DIGITAL_PEN,
    ) = StrokeElement(
        points = listOf(NormalizedPoint(x1, y1), NormalizedPoint(x2, y2)),
        colorArgb = color,
        gradientEndColorArgb = endColor,
        gradientStyle = if (endColor != null) GradientStyle.LINEAR else GradientStyle.NONE,
        shapeKind = ShapeKind.OVAL,
        shapeFilled = true,
        opacity = opacity.coerceIn(0.05f, 1f),
        strokeWidthNorm = 0.006f,
        brushStyle = brush,
    )

    private fun mountainRidge(
        yBase: Float,
        peaks: List<Pair<Float, Float>>,
        color: Long,
        opacity: Float = 1f,
        strokeWidth: Float = 0.042f,
    ): List<StrokeElement> {
        // Stack filled triangles plus base skirt so the silhouette reads as solid anime matte art
        val out = mutableListOf<StrokeElement>()
        for (i in peaks.indices) {
            val (px, py) = peaks[i]
            val leftX = if (i == 0) 0.0f else ((peaks[i - 1].first + px) * 0.5f - 0.06f).coerceIn(0f, 1f)
            val rightX = if (i == peaks.lastIndex) 1.0f else ((px + peaks[i + 1].first) * 0.5f + 0.06f).coerceIn(0f, 1f)
            out.add(
                StrokeElement(
                    points = listOf(NormalizedPoint(leftX, py), NormalizedPoint(rightX, yBase)),
                    colorArgb = color,
                    shapeKind = ShapeKind.TRIANGLE,
                    shapeFilled = true,
                    opacity = opacity.coerceIn(0.05f, 1f),
                    strokeWidthNorm = 0.006f,
                    brushStyle = BrushStyle.GOUACHE,
                )
            )
            // Subtle sunlit edge along peak flank
            out.add(
                StrokeElement(
                    points = listOf(
                        NormalizedPoint((leftX + rightX) * 0.5f, py.coerceIn(0.02f, 0.96f)),
                        NormalizedPoint(rightX.coerceIn(0.02f, 0.98f), (yBase - 0.02f).coerceIn(0.02f, 0.96f)),
                    ),
                    colorArgb = blendColor(color, 0xFFEAF6FFL, 0.24f),
                    opacity = (opacity * 0.55f).coerceIn(0.05f, 0.9f),
                    strokeWidthNorm = (strokeWidth * 0.22f).coerceIn(0.005f, 0.015f),
                    brushStyle = BrushStyle.AIRBRUSH_SOFT,
                )
            )
        }
        return out
    }

    private fun lineStroke(
        x1: Float, y1: Float, x2: Float, y2: Float,
        color: Long, width: Float = 0.008f, opacity: Float = 0.8f,
        brush: BrushStyle = BrushStyle.PEN,
    ) = StrokeElement(
        points = listOf(
            NormalizedPoint(x1.coerceIn(0.01f, 0.99f), y1.coerceIn(0.01f, 0.99f)),
            NormalizedPoint(x2.coerceIn(0.01f, 0.99f), y2.coerceIn(0.01f, 0.99f)),
        ),
        colorArgb = color,
        opacity = opacity.coerceIn(0.05f, 1f),
        strokeWidthNorm = width.coerceIn(0.004f, 0.055f),
        brushStyle = brush,
    )

    private fun buildCloudPuff(cx: Float, cy: Float, w: Float, h: Float, topColor: Long, shadeColor: Long): List<StrokeElement> =
        listOf(
            ovalFill(cx - w * 0.5f, cy - h * 0.1f, cx + w * 0.5f, cy + h * 0.45f, shadeColor, opacity = 0.85f, brush = BrushStyle.DIGITAL_PEN),
            ovalFill(cx - w * 0.42f, cy - h * 0.35f, cx - w * 0.02f, cy + h * 0.28f, topColor, opacity = 0.94f, brush = BrushStyle.DIGITAL_PEN),
            ovalFill(cx - w * 0.16f, cy - h * 0.58f, cx + w * 0.24f, cy + h * 0.24f, topColor, opacity = 0.96f, brush = BrushStyle.DIGITAL_PEN),
            ovalFill(cx + w * 0.08f, cy - h * 0.32f, cx + w * 0.46f, cy + h * 0.26f, topColor, opacity = 0.92f, brush = BrushStyle.DIGITAL_PEN),
        )

    private fun buildOceanFjord(skyTop: Long, skyBottom: Long, sunColor: Long, rng: Random): List<StrokeElement> {
        val out = mutableListOf<StrokeElement>()
        // Sky gradient & golden atmospheric band
        out.add(rectGrad(0.0f, 0.0f, 1.0f, 0.56f, skyTop, skyBottom))
        out.add(rectGrad(0.0f, 0.38f, 1.0f, 0.56f, blendColor(skyBottom, sunColor, 0.35f), blendColor(sunColor, 0xFFFFFFFFL, 0.2f), opacity = 0.38f))
        // Sun halo + disk
        out.add(ovalFill(0.54f, 0.15f, 0.88f, 0.49f, sunColor, opacity = 0.20f, brush = BrushStyle.GLOW))
        out.add(ovalFill(0.62f, 0.23f, 0.80f, 0.41f, sunColor, opacity = 0.92f, brush = BrushStyle.GLOW))
        // Anime cumulus banks
        out.addAll(buildCloudPuff(0.22f, 0.22f, 0.28f, 0.12f, 0xFFF4F9FFL, 0xFFAECAE2L))
        out.addAll(buildCloudPuff(0.46f, 0.16f, 0.22f, 0.09f, 0xFFF8FBFFL, 0xFFB8D3E8L))
        out.addAll(buildCloudPuff(0.84f, 0.27f, 0.22f, 0.10f, 0xFFFFF3DAL, 0xFF9FBCD6L))
        // Far & mid Nordic fjord ridges
        out.addAll(mountainRidge(0.56f, listOf(0.14f to 0.36f, 0.40f to 0.31f, 0.68f to 0.38f, 0.92f to 0.34f), blendColor(skyTop, skyBottom, 0.45f), opacity = 0.72f))
        out.addAll(mountainRidge(0.58f, listOf(0.10f to 0.39f, 0.32f to 0.43f, 0.88f to 0.40f), blendColor(skyTop, 0xFF1D3548L, 0.7f), opacity = 0.95f))
        // Sea-level atmospheric mist
        out.add(rectGrad(0.0f, 0.50f, 1.0f, 0.60f, 0xFFD9EEF8L, 0xFF83BBD9L, opacity = 0.42f))
        // Deep fjord ocean plane with multi-band gradient
        out.add(rectGrad(0.0f, 0.56f, 1.0f, 1.0f, 0xFF1A5A83L, 0xFF072238L))
        // Specular sun reflection shimmer path across waves
        for (i in 0 until 8) {
            val y = 0.58f + i * 0.046f
            val halfW = 0.03f + i * 0.022f
            val jitter = (rng.nextFloat() - 0.5f) * 0.025f
            out.add(lineStroke(0.71f - halfW + jitter, y, 0.71f + halfW + jitter, y, sunColor, width = 0.006f + i * 0.0012f, opacity = (0.72f - i * 0.05f).coerceAtLeast(0.25f), brush = BrushStyle.GLOW))
        }
        // Layered wave crests & sea-foam highlights
        for (i in 0 until 9) {
            val y = 0.60f + i * 0.042f
            val sx = rng.nextFloat() * 0.45f
            val len = 0.14f + rng.nextFloat() * 0.22f
            out.add(lineStroke(sx, y, (sx + len).coerceAtMost(0.96f), y + 0.005f, 0xFF9ED8F5L, width = 0.006f, opacity = 0.42f, brush = BrushStyle.AIRBRUSH_SOFT))
        }
        return out
    }

    private fun buildStormSea(skyTop: Long, skyBottom: Long, accent: Long, rng: Random): List<StrokeElement> {
        val out = mutableListOf<StrokeElement>()
        out.add(rectGrad(0.0f, 0.0f, 1.0f, 0.58f, skyTop, skyBottom))
        out.add(ovalFill(0.18f, 0.02f, 0.76f, 0.34f, 0xFF151F30L, opacity = 0.85f))
        out.add(ovalFill(0.45f, 0.06f, 0.98f, 0.38f, 0xFF111828L, opacity = 0.88f))
        // Dramatic lightning bolt shaft & glow
        val bolt = listOf(0.62f to 0.04f, 0.55f to 0.22f, 0.60f to 0.26f, 0.51f to 0.50f)
        out.add(
            StrokeElement(
                points = bolt.map { NormalizedPoint(it.first, it.second) },
                colorArgb = accent,
                opacity = 0.55f,
                strokeWidthNorm = 0.026f,
                brushStyle = BrushStyle.GLOW,
            )
        )
        out.add(
            StrokeElement(
                points = bolt.map { NormalizedPoint(it.first, it.second) },
                colorArgb = 0xFFFFFFFFL,
                opacity = 0.95f,
                strokeWidthNorm = 0.008f,
                brushStyle = BrushStyle.G_PEN,
            )
        )
        // Rough dark ocean swells
        out.add(rectGrad(0.0f, 0.56f, 1.0f, 1.0f, 0xFF162C42L, 0xFF040B14L))
        for (i in 0 until 10) {
            val y = 0.59f + i * 0.039f
            val x1 = (rng.nextFloat() * 0.35f)
            val x2 = (x1 + 0.22f + rng.nextFloat() * 0.28f).coerceAtMost(0.98f)
            out.add(lineStroke(x1, y, x2, y - 0.01f, 0xFF7CB2D9L, width = 0.007f + i * 0.0008f, opacity = 0.50f, brush = BrushStyle.AIRBRUSH_SOFT))
        }
        return out
    }

    private fun buildSunsetSky(skyTop: Long, skyMid: Long, sunColor: Long, rng: Random): List<StrokeElement> {
        val out = mutableListOf<StrokeElement>()
        out.add(rectGrad(0.0f, 0.0f, 1.0f, 0.72f, skyTop, skyMid))
        out.add(rectGrad(0.0f, 0.44f, 1.0f, 0.72f, blendColor(skyMid, sunColor, 0.5f), sunColor, opacity = 0.65f))
        out.add(ovalFill(0.32f, 0.38f, 0.68f, 0.74f, sunColor, opacity = 0.26f, brush = BrushStyle.GLOW))
        out.add(ovalFill(0.41f, 0.47f, 0.59f, 0.65f, 0xFFFFF4D1L, opacity = 0.96f, brush = BrushStyle.GLOW))
        out.addAll(buildCloudPuff(0.20f, 0.24f, 0.30f, 0.11f, 0xFFFFB085L, 0xFF6B2D5CL))
        out.addAll(buildCloudPuff(0.78f, 0.20f, 0.28f, 0.10f, 0xFFFFC194L, 0xFF5D2A54L))
        out.addAll(mountainRidge(0.74f, listOf(0.14f to 0.52f, 0.38f to 0.56f, 0.76f to 0.50f, 0.94f to 0.54f), 0xFF281938L, opacity = 0.95f))
        out.add(rectGrad(0.0f, 0.70f, 1.0f, 1.0f, 0xFF241432L, 0xFF100818L))
        repeat(6) { idx ->
            val y = 0.74f + idx * 0.036f
            out.add(lineStroke(0.34f + rng.nextFloat() * 0.06f, y, 0.66f - rng.nextFloat() * 0.06f, y, sunColor, width = 0.006f, opacity = 0.45f, brush = BrushStyle.GLOW))
        }
        return out
    }

    private fun buildCyberCity(skyTop: Long, horizon: Long, neon: Long, rng: Random): List<StrokeElement> {
        val out = mutableListOf<StrokeElement>()
        out.add(rectGrad(0.0f, 0.0f, 1.0f, 0.80f, skyTop, horizon))
        out.add(rectGrad(0.0f, 0.58f, 1.0f, 0.82f, blendColor(horizon, 0xFFFF1F71L, 0.45f), 0xFF0E0B22L, opacity = 0.55f))
        // Glowing moon / neon halo
        out.add(ovalFill(0.68f, 0.10f, 0.84f, 0.26f, 0xFFDCEEFFL, opacity = 0.24f, brush = BrushStyle.GLOW))
        // Layered skyscrapers
        var x = 0.01f
        while (x < 0.96f) {
            val w = 0.07f + rng.nextFloat() * 0.07f
            val topY = 0.24f + rng.nextFloat() * 0.34f
            out.add(rectGrad(x, topY, (x + w).coerceAtMost(0.99f), 0.84f, 0xFF13152EL, 0xFF090A18L))
            // Lit window rows & neon edge accents
            val edgeColor = if (rng.nextBoolean()) neon else 0xFFFF2E88L
            out.add(lineStroke(x + 0.004f, topY + 0.01f, x + 0.004f, 0.82f, edgeColor, width = 0.0045f, opacity = 0.55f, brush = BrushStyle.GLOW))
            var wy = topY + 0.03f
            while (wy < 0.78f) {
                if (rng.nextFloat() > 0.35f) {
                    out.add(lineStroke(x + 0.014f, wy, (x + w - 0.014f).coerceAtLeast(x + 0.02f), wy, if (rng.nextFloat() > 0.3f) 0xFFFFE59CL else neon, width = 0.006f, opacity = 0.65f))
                }
                wy += 0.042f
            }
            x += w + 0.012f
        }
        // Wet asphalt reflection street
        out.add(rectGrad(0.0f, 0.80f, 1.0f, 1.0f, 0xFF141129L, 0xFF070712L))
        repeat(6) { idx ->
            val sx = 0.08f + idx * 0.16f
            out.add(lineStroke(sx, 0.83f, sx, 0.96f, if (idx % 2 == 0) neon else 0xFFFF2E88L, width = 0.012f, opacity = 0.35f, brush = BrushStyle.GLOW))
        }
        return out
    }

    private fun buildAnimeMeadow(skyTop: Long, skyBottom: Long, grass: Long, rng: Random): List<StrokeElement> {
        val out = mutableListOf<StrokeElement>()
        out.add(rectGrad(0.0f, 0.0f, 1.0f, 0.64f, skyTop, skyBottom))
        out.addAll(buildCloudPuff(0.24f, 0.25f, 0.32f, 0.14f, 0xFFFFFFFFL, 0xFFBDDDF7L))
        out.addAll(buildCloudPuff(0.76f, 0.20f, 0.28f, 0.12f, 0xFFFFFFFFL, 0xFFC5E3FAL))
        out.addAll(mountainRidge(0.64f, listOf(0.20f to 0.44f, 0.56f to 0.40f, 0.88f to 0.46f), blendColor(skyBottom, 0xFF608DB8L, 0.55f), opacity = 0.62f))
        // Rolling hills
        out.add(ovalFill(-0.18f, 0.54f, 0.72f, 1.15f, blendColor(grass, 0xFF1B5E20L, 0.25f), blendColor(grass, 0xFF0E3F1BL, 0.45f), opacity = 1f, brush = BrushStyle.GOUACHE))
        out.add(ovalFill(0.26f, 0.58f, 1.20f, 1.18f, grass, blendColor(grass, 0xFF1B5E20L, 0.45f), opacity = 1f, brush = BrushStyle.GOUACHE))
        // Foreground grass blade accents & wildflowers
        repeat(10) {
            val gx = 0.05f + rng.nextFloat() * 0.90f
            val gy = 0.70f + rng.nextFloat() * 0.24f
            out.add(lineStroke(gx, gy, gx + (rng.nextFloat() - 0.5f) * 0.03f, gy - 0.045f, 0xFFB8EE8FL, width = 0.005f, opacity = 0.65f))
        }
        return out
    }

    private fun buildNightStars(skyTop: Long, skyBottom: Long, moonColor: Long, rng: Random): List<StrokeElement> {
        val out = mutableListOf<StrokeElement>()
        out.add(rectGrad(0.0f, 0.0f, 1.0f, 0.82f, skyTop, skyBottom))
        // Crescent/full moon halo
        out.add(ovalFill(0.62f, 0.10f, 0.90f, 0.38f, moonColor, opacity = 0.20f, brush = BrushStyle.GLOW))
        out.add(ovalFill(0.69f, 0.17f, 0.83f, 0.31f, moonColor, opacity = 0.96f, brush = BrushStyle.GLOW))
        // Twinkling anime starfield
        repeat(16) {
            val sx = 0.05f + rng.nextFloat() * 0.90f
            val sy = 0.04f + rng.nextFloat() * 0.54f
            val size = if (rng.nextFloat() > 0.7f) 0.018f else 0.009f
            out.add(
                StrokeElement(
                    points = listOf(NormalizedPoint(sx - size, sy - size), NormalizedPoint(sx + size, sy + size)),
                    colorArgb = if (rng.nextFloat() > 0.25f) 0xFFFFFFFFL else 0xFFA5D8FFL,
                    shapeKind = ShapeKind.STAR,
                    shapeFilled = true,
                    opacity = 0.65f + rng.nextFloat() * 0.35f,
                    strokeWidthNorm = 0.004f,
                    brushStyle = BrushStyle.GLOW,
                )
            )
        }
        out.addAll(mountainRidge(0.84f, listOf(0.15f to 0.64f, 0.48f to 0.60f, 0.82f to 0.66f), 0xFF0A1024L, opacity = 0.96f))
        out.add(rectGrad(0.0f, 0.80f, 1.0f, 1.0f, 0xFF090D1EL, 0xFF04060EL))
        return out
    }

    private fun buildDojoInterior(wallTop: Long, woodColor: Long, glow: Long): List<StrokeElement> {
        val out = mutableListOf<StrokeElement>()
        val warmWall = blendColor(wallTop, glow, 0.22f)
        val darkBeam = blendColor(woodColor, 0xFF140B08L, 0.55f)
        val floorLight = blendColor(woodColor, 0xFFB07D52L, 0.32f)
        val floorDark = blendColor(woodColor, 0xFF2B180EL, 0.58f)
        // Rich plaster wall base
        out.add(rectGrad(0.0f, 0.0f, 1.0f, 0.72f, wallTop, warmWall))
        // Recessed timber framing behind shoji screens
        listOf(0.11f to 0.45f, 0.55f to 0.89f).forEach { (x1, x2) ->
            out.add(rectGrad(x1, 0.12f, x2, 0.69f, darkBeam, woodColor))
            // Soft outer glow wash from backlit shoji paper
            out.add(ovalFill(x1 - 0.04f, 0.10f, x2 + 0.04f, 0.72f, glow, opacity = 0.20f, brush = BrushStyle.AIRBRUSH_SOFT))
            // Crisp backlit rice-paper sliding screens with warm top-to-bottom tint
            val px1 = x1 + 0.02f
            val px2 = x2 - 0.02f
            out.add(rectGrad(px1, 0.14f, px2, 0.67f, blendColor(glow, 0xFFFFFFFFL, 0.26f), blendColor(glow, 0xFFD9A35FL, 0.38f)))
            // Shoji lattice mullions (horizontal + vertical)
            listOf(0.27f, 0.40f, 0.53f).forEach { my ->
                out.add(lineStroke(px1, my, px2, my, woodColor, width = 0.007f, opacity = 0.92f, brush = BrushStyle.DIGITAL_PEN))
            }
            val mid = (px1 + px2) * 0.5f
            val q1 = (px1 + mid) * 0.5f
            val q3 = (mid + px2) * 0.5f
            listOf(q1, mid, q3).forEach { mx ->
                out.add(lineStroke(mx, 0.14f, mx, 0.67f, woodColor, width = if (mx == mid) 0.010f else 0.006f, opacity = 0.92f, brush = BrushStyle.DIGITAL_PEN))
            }
            // Lower kick panel
            out.add(rectGrad(px1, 0.58f, px2, 0.67f, blendColor(woodColor, 0xFF281810L, 0.28f), darkBeam))
        }
        // Overhead timber ceiling lintel & highlight lip
        out.add(rectGrad(0.0f, 0.0f, 1.0f, 0.12f, darkBeam, woodColor))
        out.add(lineStroke(0.0f, 0.12f, 1.0f, 0.12f, blendColor(woodColor, glow, 0.32f), width = 0.005f, opacity = 0.72f, brush = BrushStyle.DIGITAL_PEN))
        // Vertical structural timber pillars with side shading
        listOf(0.0f to 0.11f, 0.45f to 0.55f, 0.89f to 1.0f).forEach { (x1, x2) ->
            out.add(rectGrad(x1, 0.08f, x2, 0.72f, darkBeam, woodColor))
            out.add(lineStroke(x1 + 0.015f, 0.11f, x1 + 0.015f, 0.70f, blendColor(woodColor, glow, 0.28f), width = 0.004f, opacity = 0.45f, brush = BrushStyle.DIGITAL_PEN))
        }
        // Warm wooden baseboard molding along wall-floor junction
        out.add(rectGrad(0.0f, 0.67f, 1.0f, 0.72f, woodColor, darkBeam))
        // Rich perspective wooden floor with vertical depth gradient
        out.add(rectGrad(0.0f, 0.72f, 1.0f, 1.0f, floorLight, floorDark))
        // Soft sunlit floor bounce pools beneath both shoji windows
        out.add(ovalFill(0.10f, 0.72f, 0.46f, 0.90f, glow, opacity = 0.18f, brush = BrushStyle.AIRBRUSH_SOFT))
        out.add(ovalFill(0.54f, 0.72f, 0.90f, 0.90f, glow, opacity = 0.18f, brush = BrushStyle.AIRBRUSH_SOFT))
        // Subtle ambient occlusion strip where wall meets floor
        out.add(rectGrad(0.0f, 0.72f, 1.0f, 0.77f, 0xFF1A0F09L, 0xFF1A0F09L, opacity = 0.45f, brush = BrushStyle.AIRBRUSH_SOFT))
        // Perspective floor plank seams
        listOf(0.12f, 0.26f, 0.40f, 0.50f, 0.60f, 0.74f, 0.88f).forEach { fx ->
            val targetX = 0.5f + (fx - 0.5f) * 1.55f
            out.add(lineStroke(fx, 0.725f, targetX.coerceIn(0.01f, 0.99f), 0.995f, darkBeam, width = 0.005f, opacity = 0.52f, brush = BrushStyle.DIGITAL_PEN))
        }
        // Cross plank joints for realism
        listOf(0.80f, 0.90f).forEach { jy ->
            out.add(lineStroke(0.01f, jy, 0.99f, jy, darkBeam, width = 0.003f, opacity = 0.26f, brush = BrushStyle.DIGITAL_PEN))
        }
        return out
    }

    private fun buildForestSunbeam(canopyTop: Long, midGreen: Long, sunbeam: Long, rng: Random): List<StrokeElement> {
        val out = mutableListOf<StrokeElement>()
        out.add(rectGrad(0.0f, 0.0f, 1.0f, 0.82f, canopyTop, midGreen))
        // Diagonal golden volumetric sunbeams
        listOf(0.18f, 0.42f, 0.68f).forEach { sx ->
            out.add(
                lineStroke(
                    sx, 0.02f, (sx + 0.24f).coerceAtMost(0.96f), 0.86f,
                    sunbeam, width = 0.055f, opacity = 0.16f, brush = BrushStyle.GLOW,
                )
            )
        }
        // Layered dark tree trunks
        listOf(0.08f to 0.14f, 0.28f to 0.33f, 0.62f to 0.66f, 0.84f to 0.92f).forEach { (x1, x2) ->
            out.add(rectGrad(x1, 0.0f, x2, 0.88f, 0xFF1A2218L, 0xFF2E2216L, opacity = 0.92f))
        }
        // Lush leafy canopy clusters
        repeat(8) { idx ->
            val cx = 0.06f + idx * 0.13f
            val cy = 0.08f + (rng.nextFloat() * 0.12f)
            out.add(ovalFill(cx - 0.12f, cy - 0.08f, cx + 0.12f, cy + 0.10f, blendColor(midGreen, 0xFF81C784L, 0.28f), opacity = 0.72f))
        }
        // Mossy forest floor
        out.add(rectGrad(0.0f, 0.78f, 1.0f, 1.0f, 0xFF244D2EL, 0xFF112618L))
        return out
    }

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
