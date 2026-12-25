package com.example.engine

import com.example.data.model.StrokeElement
import com.example.data.model.SymbolItem
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.roundToInt

enum class MyAssetFilter(val label: String) {
    ALL("All"),
    PINNED("Pinned"),
    SINGLE("Single"),
    STACKED("Stacked"),
}

/**
 * Pure-Kotlin utilities for fingerprinting selected elements/assets (position-independent
 * relative to their bounding-box origin so moving an already-saved asset doesn't mark
 * it modified), filtering My Assets, and describing items inside a stacked asset.
 */
object AssetSignature {

    /**
     * Produces a deterministic SHA-256 hex digest describing the visual content, relative
     * geometry, and draw order of [elements], ignoring ephemeral identity/state fields
     * (`id`, `groupId`, `isLocked`) and uniform canvas translation `(dx, dy)`.
     */
    fun compute(elements: List<StrokeElement>): String {
        if (elements.isEmpty()) return ""
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var hasPoint = false
        for (el in elements) {
            for (pt in el.points) {
                hasPoint = true
                if (pt.x < minX) minX = pt.x
                if (pt.y < minY) minY = pt.y
            }
        }
        val originX = if (hasPoint) minX else 0f
        val originY = if (hasPoint) minY else 0f

        val sb = StringBuilder(elements.size * 128)
        sb.append("n=").append(elements.size).append('|')
        elements.forEachIndexed { idx, el ->
            sb.append('#').append(idx).append(':')
            sb.append("c=").append(el.colorArgb).append(',')
            sb.append("w=").append(q(el.strokeWidthNorm)).append(',')
            sb.append("o=").append(q(el.opacity)).append(',')
            sb.append("b=").append(el.brushStyle.name).append(',')
            sb.append("e=").append(el.isEraser).append(',')
            sb.append("sk=").append(el.shapeKind?.name ?: "-").append(',')
            sb.append("sf=").append(el.shapeFilled).append(',')
            sb.append("tx=").append(el.textContent?.replace('|', '/') ?: "-").append(',')
            sb.append("ts=").append(q(el.textSizeNorm)).append(',')
            sb.append("tf=").append(el.textFont.name).append(',')
            sb.append("tst=").append(el.textStyle.name).append(',')
            sb.append("te=").append(el.textEffect.name).append(',')
            sb.append("tec=").append(el.textEffectColorArgb ?: -1L).append(',')
            sb.append("ta=").append(el.textAnimation.name).append(',')
            sb.append("tl=").append(q(el.textLetterSpacing)).append(',')
            sb.append("tr=").append(q(el.textRotationDeg)).append(',')
            sb.append("fc=").append(el.fillColorArgb ?: -1L).append(',')
            sb.append("fp=").append(el.fillBitmapPath ?: "-").append(',')
            sb.append("gs=").append(el.gradientStyle.name).append(',')
            sb.append("ge=").append(el.gradientEndColorArgb ?: -1L).append(',')
            sb.append("tp=").append(el.tapered).append(',')
            sb.append("ac=").append(el.alphaClipped).append(',')
            sb.append("bs=").append(q(el.blurStrength)).append(',')
            val bt = el.brushTuning
            if (bt != null && !bt.isDefault) {
                sb.append("bt=")
                    .append(q(bt.spacing)).append('/')
                    .append(q(bt.jitter)).append('/')
                    .append(q(bt.taper)).append('/')
                    .append(q(bt.pressureResponse)).append('/')
                    .append(q(bt.flow)).append(',')
            }
            sb.append("p=").append(el.points.size).append('[')
            el.points.forEach { pt ->
                sb.append(q(pt.x - originX)).append(',')
                    .append(q(pt.y - originY)).append(',')
                    .append(q(pt.pressure)).append(';')
            }
            sb.append("]|")
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(sb.toString().toByteArray(Charsets.UTF_8))
        val hex = StringBuilder(digest.size * 2)
        for (byte in digest) {
            val v = byte.toInt() and 0xFF
            hex.append(HEX_CHARS[v ushr 4])
            hex.append(HEX_CHARS[v and 0x0F])
        }
        return hex.toString()
    }

    /**
     * Returns true when [elements] matches the visual content of any asset in [savedElementsList].
     */
    fun isAlreadySaved(
        elements: List<StrokeElement>,
        savedElementsList: List<List<StrokeElement>>,
    ): Boolean {
        if (elements.isEmpty() || savedElementsList.isEmpty()) return false
        val target = compute(elements)
        return savedElementsList.any { saved ->
            saved.size == elements.size && compute(saved) == target
        }
    }

    /**
     * Pure-Kotlin search & filter helper for My Assets.
     */
    fun filterMyAssets(
        items: List<SymbolItem>,
        query: String,
        folder: String?,
        filter: MyAssetFilter,
    ): List<SymbolItem> {
        val clean = query.trim().lowercase(Locale.US)
        val tokens = if (clean.isEmpty()) emptyList() else clean.split(Regex("\\s+")).filter { it.isNotEmpty() }
        return items.filter { sym ->
            val folderOk = folder == null || sym.folder.trim() == folder
            if (!folderOk) return@filter false
            val stackOk = when (filter) {
                MyAssetFilter.ALL -> true
                MyAssetFilter.PINNED -> sym.isPinned
                MyAssetFilter.SINGLE -> sym.elements.size <= 1
                MyAssetFilter.STACKED -> sym.elements.size > 1
            }
            if (!stackOk) return@filter false
            if (tokens.isEmpty()) return@filter true
            val innerLabels = sym.elements.joinToString(" ") { describeElement(it) }
            val haystack = "${sym.name} ${sym.folder} ${sym.tags} $innerLabels".lowercase(Locale.US)
            tokens.all { haystack.contains(it) }
        }.sortedWith(compareByDescending<SymbolItem> { it.isPinned })
    }

    /**
     * Combines 2+ existing saved assets into a single grouped stacked [SymbolItem].
     */
    fun mergeSymbols(
        selected: List<SymbolItem>,
        name: String,
        folder: String = "",
    ): SymbolItem? {
        if (selected.size < 2) return null
        val combinedElements = selected.flatMap { it.elements }
        if (combinedElements.isEmpty()) return null
        val mergedGroupId = "grp_${java.util.UUID.randomUUID().toString().take(8)}"
        val cleanName = name.trim().ifBlank { "Stack (${combinedElements.size})" }.take(24)
        return SymbolItem(
            name = cleanName,
            elements = combinedElements.map {
                it.copy(
                    id = java.util.UUID.randomUUID().toString(),
                    groupId = mergedGroupId,
                    isLocked = false,
                )
            },
            folder = folder.trim().take(24),
        )
    }

    /**
     * Friendly single-line display name for an element inside a stacked asset viewer.
     */
    fun describeElement(el: StrokeElement): String = when {
        el.textContent != null -> {
            val clean = el.textContent.trim().ifBlank { "Text" }
            val preview = if (clean.length > 18) clean.take(18) + "…" else clean
            "Text \"$preview\""
        }
        el.fillBitmapPath != null -> "Photo / Fill Layer"
        el.fillColorArgb != null -> "Color Fill"
        el.shapeKind != null -> {
            val kindLabel = el.shapeKind.label
            val mode = if (el.shapeFilled) "Filled" else "Outline"
            "$kindLabel ($mode)"
        }
        el.isEraser -> "Eraser Stroke"
        else -> "${el.brushStyle.label} Stroke"
    }

    /**
     * Compact subtitle summarizing key visual traits (hex color, opacity, point count).
     */
    fun describeElementMeta(el: StrokeElement): String {
        val colorVal = el.fillColorArgb ?: el.colorArgb
        val hex = String.format(Locale.US, "#%06X", (colorVal.toInt() and 0xFFFFFF))
        val alphaPct = (el.opacity.coerceIn(0f, 1f) * 100f).roundToInt()
        return when {
            el.textContent != null -> "$hex · ${alphaPct}% · ${el.textFont.label}"
            el.fillBitmapPath != null -> "Bitmap · ${alphaPct}%"
            else -> "$hex · ${alphaPct}% · ${el.points.size} pts"
        }
    }

    private fun q(value: Float): Int = (value * 10_000f).roundToInt()

    private val HEX_CHARS = "0123456789abcdef".toCharArray()
}
