package com.example.engine

import com.example.data.model.AnimationClip
import com.example.data.model.GradientStyle
import com.example.data.model.ProjectData
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Vector SVG and game-engine export generator (Klad-inspired workflow):
 * - Exports clean scalable `.svg` preserving editable layer groups, paths, shapes, text, and gradients.
 * - Exports Godot 4 `SpriteFrames` (`.tres`) resource definitions and JSON sprite-sheet atlas metadata
 *   including animation clips, loop flags, FPS, and frame event markers.
 * - Note: Pinned canvas annotations are intentionally excluded from exported artwork.
 */
object SvgAndGameExportEngine {

    /**
     * Generates a self-contained SVG document for a single [frameIndex] of [project].
     * Applies active skeleton deformations without mutating rest-pose source data.
     */
    fun exportFrameToSvg(
        project: ProjectData,
        frameIndex: Int,
        width: Int = resolveCanvasDims(project).first,
        height: Int = resolveCanvasDims(project).second,
        includeBackground: Boolean = true,
    ): String {
        val sb = StringBuilder(2048)
        val defs = StringBuilder()
        var gradCounter = 0
        val baseScale = min(width, height).toFloat()

        val body = StringBuilder()
        if (includeBackground) {
            body.append("  <rect width=\"$width\" height=\"$height\" fill=\"${argbToHex(project.backgroundColorArgb)}\"/>\n")
        }

        val fi = frameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
        project.layers.forEach { layer ->
            if (!layer.isVisible || !layer.isFrameInTrimRange(fi, project.frameCount)) return@forEach
            val frame = layer.frames.getOrNull(fi) ?: return@forEach
            val deformed = CanvasRenderer.resolveDeformedElements(frame.elements, project.skeletons, fi)
            val safeName = escapeXml(layer.name)
            val opAttr = if (layer.opacity < 0.999f) " opacity=\"${fmt(layer.opacity)}\"" else ""
            body.append("  <g id=\"layer_${escapeXml(layer.id)}\" data-name=\"$safeName\"$opAttr>\n")
            deformed.forEach { el ->
                if (el.isHidden || el.isEraser) return@forEach
                val fillRef = buildGradientDef(el, defs) { "grad_${++gradCounter}" }
                appendSvgElement(body, el, width.toFloat(), height.toFloat(), baseScale, fillRef)
            }
            body.append("  </g>\n")
        }

        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 $width $height\" width=\"$width\" height=\"$height\">\n")
        if (defs.isNotEmpty()) {
            sb.append("  <defs>\n").append(defs).append("  </defs>\n")
        }
        sb.append(body)
        sb.append("</svg>\n")
        return sb.toString()
    }

    /**
     * Generates a Godot 4 compatible `SpriteFrames` `.tres` resource referencing a horizontal
     * or grid sprite-sheet atlas image ([sheetFileName]).
     */
    fun exportGodotSpriteFramesTres(
        project: ProjectData,
        sheetFileName: String = "${sanitizeFileStem(project.title)}_sheet.png",
        frameWidth: Int = resolveCanvasDims(project).first,
        frameHeight: Int = resolveCanvasDims(project).second,
        columns: Int = project.frameCount.coerceIn(1, 16),
    ): String {
        val safeSheet = sheetFileName.replace("\"", "").replace("\\", "/")
        val totalFrames = project.frameCount.coerceAtLeast(1)
        val cols = columns.coerceIn(1, totalFrames)
        val clips = if (project.animationClips.isNotEmpty()) {
            project.animationClips
        } else {
            listOf(
                AnimationClip(
                    id = "default_clip",
                    name = "default",
                    startFrame = 0,
                    endFrame = totalFrames - 1,
                    fps = project.fps.coerceIn(1, 60),
                    loop = true,
                )
            )
        }

        val sb = StringBuilder(2048)
        sb.append("[gd_resource type=\"SpriteFrames\" load_steps=${totalFrames + 2} format=3]\n\n")
        sb.append("[ext_resource type=\"Texture2D\" path=\"res://$safeSheet\" id=\"1_sheet\"]\n\n")

        for (i in 0 until totalFrames) {
            val col = i % cols
            val row = i / cols
            val rx = col * frameWidth
            val ry = row * frameHeight
            sb.append("[sub_resource type=\"AtlasTexture\" id=\"AtlasTexture_$i\"]\n")
            sb.append("atlas = ExtResource(\"1_sheet\")\n")
            sb.append("region = Rect2($rx, $ry, $frameWidth, $frameHeight)\n\n")
        }

        sb.append("[resource]\n")
        sb.append("animations = [")
        clips.forEachIndexed { cIdx, clip ->
            if (cIdx > 0) sb.append(", ")
            val safeName = sanitizeAnimName(clip.name)
            val sF = clip.startFrame.coerceIn(0, totalFrames - 1)
            val eF = clip.endFrame.coerceIn(sF, totalFrames - 1)
            sb.append("{\n\"frames\": [")
            for (f in sF..eF) {
                if (f > sF) sb.append(", ")
                sb.append("{\n\"duration\": 1.0,\n\"texture\": SubResource(\"AtlasTexture_$f\")\n}")
            }
            sb.append("],\n\"loop\": ${clip.loop},\n\"name\": &\"$safeName\",\n\"speed\": ${fmt(clip.fps.toFloat())}\n}")
        }
        sb.append("]\n")
        return sb.toString()
    }

    /**
     * Exports machine-readable JSON sprite-sheet metadata for Unity/Godot/Phaser/custom engines,
     * including frame rectangles, animation clip ranges, loop flags, and event markers.
     */
    fun exportAtlasMetadataJson(
        project: ProjectData,
        sheetFileName: String = "${sanitizeFileStem(project.title)}_sheet.png",
        frameWidth: Int = resolveCanvasDims(project).first,
        frameHeight: Int = resolveCanvasDims(project).second,
        columns: Int = project.frameCount.coerceIn(1, 16),
    ): String {
        val totalFrames = project.frameCount.coerceAtLeast(1)
        val cols = columns.coerceIn(1, totalFrames)
        val rows = (totalFrames + cols - 1) / cols
        val framesArr = JSONArray()
        for (i in 0 until totalFrames) {
            val col = i % cols
            val row = i / cols
            framesArr.put(
                JSONObject()
                    .put("index", i)
                    .put("x", col * frameWidth)
                    .put("y", row * frameHeight)
                    .put("w", frameWidth)
                    .put("h", frameHeight)
            )
        }
        val clipsArr = JSONArray()
        project.animationClips.forEach { clip ->
            val evArr = JSONArray()
            clip.events.forEach { ev ->
                evArr.put(
                    JSONObject()
                        .put("frameOffset", ev.frameOffset)
                        .put("label", ev.label)
                        .put("kind", ev.kind)
                )
            }
            clipsArr.put(
                JSONObject()
                    .put("name", clip.name)
                    .put("actionType", clip.actionType.name)
                    .put("startFrame", clip.startFrame)
                    .put("endFrame", clip.endFrame)
                    .put("fps", clip.fps)
                    .put("loop", clip.loop)
                    .put("events", evArr)
            )
        }
        return JSONObject()
            .put("title", project.title)
            .put("image", sheetFileName)
            .put("sheetWidth", cols * frameWidth)
            .put("sheetHeight", rows * frameHeight)
            .put("frameWidth", frameWidth)
            .put("frameHeight", frameHeight)
            .put("frameCount", totalFrames)
            .put("fps", project.fps)
            .put("frames", framesArr)
            .put("clips", clipsArr)
            .toString(2)
    }

    private fun buildGradientDef(el: StrokeElement, defs: StringBuilder, nextId: () -> String): String? {
        if (el.gradientStyle == GradientStyle.NONE || el.gradientEndColorArgb == null) return null
        val id = nextId()
        val c1 = argbToHex(el.colorArgb)
        val c2 = argbToHex(el.gradientEndColorArgb)
        when (el.gradientStyle) {
            GradientStyle.LINEAR -> {
                defs.append("    <linearGradient id=\"$id\" x1=\"0%\" y1=\"0%\" x2=\"100%\" y2=\"100%\">\n")
                defs.append("      <stop offset=\"0%\" stop-color=\"$c1\"/>\n")
                defs.append("      <stop offset=\"100%\" stop-color=\"$c2\"/>\n")
                defs.append("    </linearGradient>\n")
            }

            GradientStyle.RADIAL -> {
                defs.append("    <radialGradient id=\"$id\" cx=\"50%\" cy=\"50%\" r=\"50%\">\n")
                defs.append("      <stop offset=\"0%\" stop-color=\"$c1\"/>\n")
                defs.append("      <stop offset=\"100%\" stop-color=\"$c2\"/>\n")
                defs.append("    </radialGradient>\n")
            }

            GradientStyle.NONE -> return null
        }
        return "url(#$id)"
    }

    private fun appendSvgElement(
        out: StringBuilder,
        el: StrokeElement,
        width: Float,
        height: Float,
        baseScale: Float,
        gradientRef: String?,
    ) {
        val strokeHex = gradientRef ?: argbToHex(el.colorArgb)
        val strokeW = (el.strokeWidthNorm * baseScale).coerceAtLeast(1f)
        val opacityAttr = if (el.opacity < 0.999f) " opacity=\"${fmt(el.opacity)}\"" else ""
        val metaAttrs = buildString {
            if (!el.partId.isNullOrBlank()) append(" data-part=\"${escapeXml(el.partId)}\"")
            if (!el.characterId.isNullOrBlank()) append(" data-character=\"${escapeXml(el.characterId)}\"")
        }

        if (el.textContent != null && el.points.isNotEmpty()) {
            val pt = el.points.first()
            val tx = pt.x * width
            val ty = pt.y * height
            val fSize = (el.textSizeNorm * baseScale).coerceAtLeast(8f)
            val rot = if (el.textRotationDeg != 0f) " transform=\"rotate(${fmt(el.textRotationDeg)} ${fmt(tx)} ${fmt(ty)})\"" else ""
            out.append(
                "    <text x=\"${fmt(tx)}\" y=\"${fmt(ty)}\" fill=\"$strokeHex\" font-size=\"${fmt(fSize)}\" text-anchor=\"middle\" dominant-baseline=\"central\"$rot$opacityAttr$metaAttrs>${escapeXml(el.textContent)}</text>\n"
            )
            return
        }

        if (el.shapeKind != null && el.points.size >= 2) {
            val a = el.points.first()
            val b = el.points.last()
            val x1 = a.x * width
            val y1 = a.y * height
            val x2 = b.x * width
            val y2 = b.y * height
            val left = minOf(x1, x2)
            val top = minOf(y1, y2)
            val w = kotlin.math.abs(x2 - x1)
            val h = kotlin.math.abs(y2 - y1)
            val fillAttr = if (el.shapeFilled) "fill=\"$strokeHex\"" else "fill=\"none\""
            val strokeAttr = if (el.shapeFilled) "stroke=\"none\"" else "stroke=\"$strokeHex\" stroke-width=\"${fmt(strokeW)}\" stroke-linejoin=\"round\""
            when (el.shapeKind) {
                ShapeKind.RECT -> out.append("    <rect x=\"${fmt(left)}\" y=\"${fmt(top)}\" width=\"${fmt(w)}\" height=\"${fmt(h)}\" $fillAttr $strokeAttr$opacityAttr$metaAttrs/>\n")
                ShapeKind.OVAL -> out.append("    <ellipse cx=\"${fmt(left + w / 2f)}\" cy=\"${fmt(top + h / 2f)}\" rx=\"${fmt(w / 2f)}\" ry=\"${fmt(h / 2f)}\" $fillAttr $strokeAttr$opacityAttr$metaAttrs/>\n")
                ShapeKind.LINE -> out.append("    <line x1=\"${fmt(x1)}\" y1=\"${fmt(y1)}\" x2=\"${fmt(x2)}\" y2=\"${fmt(y2)}\" stroke=\"$strokeHex\" stroke-width=\"${fmt(strokeW)}\" stroke-linecap=\"round\"$opacityAttr$metaAttrs/>\n")
                ShapeKind.TRIANGLE -> {
                    val pts = "${fmt(left + w / 2f)},${fmt(top)} ${fmt(left + w)},${fmt(top + h)} ${fmt(left)},${fmt(top + h)}"
                    out.append("    <polygon points=\"$pts\" $fillAttr $strokeAttr$opacityAttr$metaAttrs/>\n")
                }

                ShapeKind.STAR -> {
                    val cx = left + w / 2f
                    val cy = top + h / 2f
                    val rx = w / 2f
                    val ry = h / 2f
                    val pts = (0 until 10).joinToString(" ") { idx ->
                        val ang = Math.toRadians(-90.0 + idx * 36.0)
                        val rScale = if (idx % 2 == 0) 1f else 0.42f
                        "${fmt(cx + cos(ang).toFloat() * rx * rScale)},${fmt(cy + sin(ang).toFloat() * ry * rScale)}"
                    }
                    out.append("    <polygon points=\"$pts\" $fillAttr $strokeAttr$opacityAttr$metaAttrs/>\n")
                }

                ShapeKind.ARROW -> out.append("    <line x1=\"${fmt(x1)}\" y1=\"${fmt(y1)}\" x2=\"${fmt(x2)}\" y2=\"${fmt(y2)}\" stroke=\"$strokeHex\" stroke-width=\"${fmt(strokeW)}\" stroke-linecap=\"round\"$opacityAttr$metaAttrs/>\n")
            }
            return
        }

        if (el.points.isEmpty()) return
        if (el.points.size == 1) {
            val p = el.points.first()
            out.append("    <circle cx=\"${fmt(p.x * width)}\" cy=\"${fmt(p.y * height)}\" r=\"${fmt(strokeW / 2f)}\" fill=\"$strokeHex\"$opacityAttr$metaAttrs/>\n")
            return
        }
        val isClosed = el.isClosedPath || (el.shapeFilled && el.points.size >= 3)
        val hasHandles = BrushStampRenderer.hasCubicHandles(el.points)
        val d = buildString {
            val p0 = el.points.first()
            append("M ${fmt(p0.x * width)} ${fmt(p0.y * height)}")
            val segCount = if (isClosed) el.points.size else el.points.size - 1
            for (i in 0 until segCount) {
                val a = el.points[i]
                val b = el.points[(i + 1) % el.points.size]
                if (hasHandles && (a.hasOutHandle || b.hasInHandle)) {
                    val c1x = (if (a.hasOutHandle) a.outHandleX!! else a.x) * width
                    val c1y = (if (a.hasOutHandle) a.outHandleY!! else a.y) * height
                    val c2x = (if (b.hasInHandle) b.inHandleX!! else b.x) * width
                    val c2y = (if (b.hasInHandle) b.inHandleY!! else b.y) * height
                    append(" C ${fmt(c1x)} ${fmt(c1y)}, ${fmt(c2x)} ${fmt(c2y)}, ${fmt(b.x * width)} ${fmt(b.y * height)}")
                } else {
                    append(" L ${fmt(b.x * width)} ${fmt(b.y * height)}")
                }
            }
            if (isClosed) append(" Z")
        }
        val fillAttr = if (el.shapeFilled && !el.isEraser) {
            "fill=\"$strokeHex\" fill-rule=\"evenodd\" stroke=\"none\""
        } else {
            "fill=\"none\" stroke=\"$strokeHex\" stroke-width=\"${fmt(strokeW)}\" stroke-linecap=\"round\" stroke-linejoin=\"round\""
        }
        out.append("    <path d=\"$d\" $fillAttr$opacityAttr$metaAttrs/>\n")
    }

    private fun argbToHex(argb: Long): String {
        val rgb = argb and 0xFFFFFFL
        return String.format(Locale.US, "#%06X", rgb)
    }

    private fun fmt(v: Float): String = String.format(Locale.US, "%.2f", if (v.isFinite()) v else 0f)

    private fun escapeXml(raw: String): String = buildString(raw.length) {
        for (c in raw) {
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(c)
            }
        }
    }

    private fun sanitizeFileStem(title: String): String =
        title.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "weanimate" }

    private fun sanitizeAnimName(name: String): String =
        name.lowercase(Locale.US).replace(Regex("[^a-z0-9_]+"), "_").trim('_').ifBlank { "default" }

    fun resolveCanvasDims(project: ProjectData, maxSide: Int = 1280): Pair<Int, Int> {
        val ratio = project.aspectRatio.coerceIn(0.45f, 2.25f)
        val w = if (ratio >= 1f) maxSide else (maxSide * ratio).toInt().coerceAtLeast(320)
        val h = if (ratio >= 1f) (maxSide / ratio).toInt().coerceAtLeast(320) else maxSide
        return w to h
    }
}
