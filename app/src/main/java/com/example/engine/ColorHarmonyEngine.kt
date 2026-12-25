package com.example.engine

import com.example.data.model.FrameData
import com.example.data.model.HarmonyMode
import com.example.data.model.LayerData
import com.example.data.model.PaletteSet
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object ColorHarmonyEngine {

    val builtInPalettes: List<PaletteSet> = listOf(
        PaletteSet(
            id = "builtin_studio",
            name = "Studio Pop",
            colors = listOf(0xFF16161DL, 0xFFFF1F71L, 0xFF00D4FFL, 0xFFFFD166L, 0xFF06D6A0L, 0xFFA855F7L, 0xFFFFFFFFL),
            isBuiltIn = true,
        ),
        PaletteSet(
            id = "builtin_sunset",
            name = "Sunset Glow",
            colors = listOf(0xFF2B193DL, 0xFF8B1E3FL, 0xFFE63946L, 0xFFFF6B35L, 0xFFFFBE0BL, 0xFFFFE5B4L),
            isBuiltIn = true,
        ),
        PaletteSet(
            id = "builtin_cyber",
            name = "Cyber Neon",
            colors = listOf(0xFF0D0221L, 0xFF240046L, 0xFFFF006EL, 0xFF8338ECL, 0xFF3A86FFL, 0xFF00F5D4L),
            isBuiltIn = true,
        ),
        PaletteSet(
            id = "builtin_pastel",
            name = "Pastel Toy",
            colors = listOf(0xFF3D3442L, 0xFFFFB5C2L, 0xFFFFD6A5L, 0xFFFDFFB6L, 0xFFCAFFBFL, 0xFFA0C4FFL, 0xFFBDB2FFL),
            isBuiltIn = true,
        ),
        PaletteSet(
            id = "builtin_ink",
            name = "Manga Ink",
            colors = listOf(0xFF101014L, 0xFF34343EL, 0xFF6B6B7AL, 0xFFA8A8B6L, 0xFFD9D9E2L, 0xFFFFFFFFL, 0xFFFF1F71L),
            isBuiltIn = true,
        ),
    )

    fun generateHarmony(baseColorArgb: Long, mode: HarmonyMode): List<Long> {
        val (h, s, v) = argbToHsv(baseColorArgb)
        val alpha = (baseColorArgb ushr 24) and 0xFFL
        return when (mode) {
            HarmonyMode.COMPLEMENTARY -> listOf(
                hsvToArgb(h, s, v, alpha),
                hsvToArgb(h, (s * 0.55f).coerceIn(0f, 1f), (v * 1.1f).coerceIn(0f, 1f), alpha),
                hsvToArgb((h + 180f) % 360f, s, v, alpha),
                hsvToArgb((h + 180f) % 360f, (s * 0.65f).coerceIn(0f, 1f), (v * 1.05f).coerceIn(0f, 1f), alpha),
                hsvToArgb(h, s, (v * 0.45f).coerceIn(0.15f, 1f), alpha),
            )
            HarmonyMode.ANALOGOUS -> listOf(-40f, -20f, 0f, 20f, 40f).map { offset ->
                hsvToArgb(wrapHue(h + offset), s, v, alpha)
            }
            HarmonyMode.TRIADIC -> listOf(
                hsvToArgb(h, s, v, alpha),
                hsvToArgb(wrapHue(h + 120f), s, v, alpha),
                hsvToArgb(wrapHue(h + 240f), s, v, alpha),
                hsvToArgb(wrapHue(h + 120f), (s * 0.55f).coerceIn(0f, 1f), 0.96f, alpha),
                hsvToArgb(wrapHue(h + 240f), (s * 0.55f).coerceIn(0f, 1f), 0.96f, alpha),
            )
            HarmonyMode.MONOCHROME -> listOf(0.28f, 0.48f, 0.68f, 0.84f, 0.98f).map { lum ->
                hsvToArgb(h, (s * (1.15f - lum * 0.45f)).coerceIn(0f, 1f), lum, alpha)
            }
        }
    }

    fun colorsMatch(a: Long, b: Long, tolerance: Int = 34): Boolean {
        val ar = ((a shr 16) and 0xFF).toInt()
        val ag = ((a shr 8) and 0xFF).toInt()
        val ab = (a and 0xFF).toInt()
        val br = ((b shr 16) and 0xFF).toInt()
        val bg = ((b shr 8) and 0xFF).toInt()
        val bb = (b and 0xFF).toInt()
        return abs(ar - br) <= tolerance && abs(ag - bg) <= tolerance && abs(ab - bb) <= tolerance
    }

    fun recolorElements(
        elements: List<StrokeElement>,
        fromArgb: Long,
        toArgb: Long,
        tolerance: Int = 34,
    ): Pair<List<StrokeElement>, Int> {
        var count = 0
        val out = elements.map { el ->
            var next = el
            if (!el.isEraser && colorsMatch(el.colorArgb, fromArgb, tolerance)) {
                next = next.copy(colorArgb = toArgb)
                count++
            }
            if (el.fillColorArgb != null && colorsMatch(el.fillColorArgb, fromArgb, tolerance)) {
                next = next.copy(fillColorArgb = toArgb)
                count++
            }
            if (el.gradientEndColorArgb != null && colorsMatch(el.gradientEndColorArgb, fromArgb, tolerance)) {
                next = next.copy(gradientEndColorArgb = toArgb)
                count++
            }
            next
        }
        return out to count
    }

    fun recolorLayer(layer: LayerData, fromArgb: Long, toArgb: Long, tolerance: Int = 34): Pair<LayerData, Int> {
        var total = 0
        val updatedFrames = layer.frames.map { frame ->
            val (els, hits) = recolorElements(frame.elements, fromArgb, toArgb, tolerance)
            total += hits
            if (hits > 0) frame.copy(elements = els) else frame
        }
        return layer.copy(frames = updatedFrames) to total
    }

    fun recolorProject(project: ProjectData, fromArgb: Long, toArgb: Long, tolerance: Int = 34): Pair<ProjectData, Int> {
        var total = 0
        val updatedLayers = project.layers.map { layer ->
            val (l, hits) = recolorLayer(layer, fromArgb, toArgb, tolerance)
            total += hits
            l
        }
        return project.copy(layers = updatedLayers) to total
    }

    fun extractUsedColors(project: ProjectData, maxColors: Int = 12): List<Long> {
        val counts = linkedMapOf<Long, Int>()
        for (layer in project.layers) {
            for (frame in layer.frames) {
                for (el in frame.elements) {
                    if (el.isEraser) continue
                    counts[el.colorArgb] = (counts[el.colorArgb] ?: 0) + 1
                    el.fillColorArgb?.let { counts[it] = (counts[it] ?: 0) + 1 }
                }
            }
        }
        return counts.entries.sortedByDescending { it.value }.map { it.key }.take(maxColors)
    }

    private fun wrapHue(h: Float): Float {
        val m = h % 360f
        return if (m < 0f) m + 360f else m
    }

    private fun argbToHsv(argb: Long): Triple<Float, Float, Float> {
        val r = ((argb shr 16) and 0xFF).toFloat() / 255f
        val g = ((argb shr 8) and 0xFF).toFloat() / 255f
        val b = (argb and 0xFF).toFloat() / 255f
        val cMax = max(r, max(g, b))
        val cMin = min(r, min(g, b))
        val delta = cMax - cMin
        val h = when {
            delta < 1e-5f -> 0f
            cMax == r -> 60f * (((g - b) / delta) % 6f)
            cMax == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }
        val s = if (cMax < 1e-5f) 0f else delta / cMax
        return Triple(wrapHue(h), s, cMax)
    }

    private fun hsvToArgb(h: Float, s: Float, v: Float, alpha: Long = 0xFFL): Long {
        val c = v * s
        val x = c * (1f - abs(((h / 60f) % 2f) - 1f))
        val m = v - c
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255).toLong()
        val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255).toLong()
        val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255).toLong()
        return ((alpha and 0xFFL) shl 24) or (r shl 16) or (g shl 8) or b
    }
}
