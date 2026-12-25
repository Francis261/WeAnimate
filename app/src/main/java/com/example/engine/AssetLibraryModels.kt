package com.example.engine

import com.example.data.model.BrushStyle
import com.example.data.model.GradientStyle
import com.example.data.model.NormalizedPoint
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import com.example.data.model.TextEffectKind
import com.example.data.model.TextFontFamily
import com.example.data.model.TextStylePreset
import java.util.UUID

enum class AssetCategory(val label: String) {
    OBJECTS("Objects & Props"),
    NATURE("Nature"),
    FURNITURE("Furniture"),
    TEXTURES("Textures"),
    BACKGROUNDS("Backgrounds"),
    CHARACTERS("Characters"),
    ANIMALS("Animals"),
    FX("FX & Effects"),
    VEHICLES("Vehicles"),
    BUILDINGS("Buildings"),
    FOOD("Food & Drinks"),
    UI_COMIC("Speech & Comic"),
    WEATHER("Weather & Sky"),
    SHAPES_DECOR("Decor & Badges"),
}

data class LibraryAssetItem(
    val id: String,
    val name: String,
    val category: AssetCategory,
    val elements: List<StrokeElement>,
    val tags: String = "",
    val prefersDarkPreview: Boolean = false,
)

/**
 * Lightweight DSL helpers to construct crisp, editable vector [StrokeElement] assets.
 */
internal object AssetDsl {

    fun pt(x: Float, y: Float, p: Float = 1f) = NormalizedPoint(x, y, p)

    fun shape(
        kind: ShapeKind,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        color: Long,
        filled: Boolean = true,
        width: Float = 0.018f,
        opacity: Float = 1f,
        gradEnd: Long? = null,
        gradStyle: GradientStyle = GradientStyle.NONE,
        brush: BrushStyle = BrushStyle.PEN,
    ) = StrokeElement(
        id = UUID.randomUUID().toString(),
        points = listOf(pt(x1, y1), pt(x2, y2)),
        colorArgb = color,
        strokeWidthNorm = width,
        opacity = opacity,
        brushStyle = brush,
        shapeKind = kind,
        shapeFilled = filled,
        gradientEndColorArgb = gradEnd,
        gradientStyle = if (gradEnd != null && gradStyle == GradientStyle.NONE) GradientStyle.LINEAR else gradStyle,
    )

    fun oval(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        color: Long,
        filled: Boolean = true,
        width: Float = 0.018f,
        opacity: Float = 1f,
        gradEnd: Long? = null,
        gradStyle: GradientStyle = GradientStyle.NONE,
    ) = shape(ShapeKind.OVAL, x1, y1, x2, y2, color, filled, width, opacity, gradEnd, gradStyle)

    fun rect(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        color: Long,
        filled: Boolean = true,
        width: Float = 0.018f,
        opacity: Float = 1f,
        gradEnd: Long? = null,
    ) = shape(ShapeKind.RECT, x1, y1, x2, y2, color, filled, width, opacity, gradEnd)

    fun tri(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        color: Long,
        filled: Boolean = true,
        width: Float = 0.018f,
        opacity: Float = 1f,
        gradEnd: Long? = null,
    ) = shape(ShapeKind.TRIANGLE, x1, y1, x2, y2, color, filled, width, opacity, gradEnd)

    fun star(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        color: Long,
        filled: Boolean = true,
        width: Float = 0.018f,
        opacity: Float = 1f,
    ) = shape(ShapeKind.STAR, x1, y1, x2, y2, color, filled, width, opacity)

    fun line(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        color: Long,
        width: Float = 0.02f,
        opacity: Float = 1f,
        brush: BrushStyle = BrushStyle.PEN,
    ) = shape(ShapeKind.LINE, x1, y1, x2, y2, color, filled = false, width = width, opacity = opacity, brush = brush)

    fun arrow(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        color: Long,
        width: Float = 0.026f,
        opacity: Float = 1f,
    ) = shape(ShapeKind.ARROW, x1, y1, x2, y2, color, filled = false, width = width, opacity = opacity)

    fun path(
        coords: List<Pair<Float, Float>>,
        color: Long,
        width: Float = 0.022f,
        opacity: Float = 1f,
        brush: BrushStyle = BrushStyle.PEN,
        tapered: Boolean = false,
    ) = StrokeElement(
        id = UUID.randomUUID().toString(),
        points = coords.map { (x, y) -> pt(x, y) },
        colorArgb = color,
        strokeWidthNorm = width,
        opacity = opacity,
        brushStyle = brush,
        tapered = tapered,
    )

    fun bg(topColor: Long, bottomColor: Long, radial: Boolean = false) = StrokeElement(
        id = UUID.randomUUID().toString(),
        points = listOf(pt(0f, 0f), pt(1f, 1f)),
        colorArgb = topColor,
        fillColorArgb = topColor,
        gradientEndColorArgb = bottomColor,
        gradientStyle = if (radial) GradientStyle.RADIAL else GradientStyle.LINEAR,
        opacity = 1f,
    )

    fun text(
        content: String,
        x: Float,
        y: Float,
        color: Long,
        sizeNorm: Float = 0.14f,
        font: TextFontFamily = TextFontFamily.BANGERS,
        style: TextStylePreset = TextStylePreset.BOLD,
        effect: TextEffectKind = TextEffectKind.OUTLINE,
        effectColor: Long? = 0xFF181822L,
        rotationDeg: Float = 0f,
    ) = StrokeElement(
        id = UUID.randomUUID().toString(),
        points = listOf(pt(x, y)),
        colorArgb = color,
        textContent = content,
        textSizeNorm = sizeNorm,
        textFont = font,
        textStyle = style,
        textEffect = effect,
        textEffectColorArgb = effectColor,
        textRotationDeg = rotationDeg,
        opacity = 1f,
    )

    fun asset(
        id: String,
        name: String,
        category: AssetCategory,
        tags: String = "",
        darkPreview: Boolean = false,
        builder: () -> List<StrokeElement>,
    ) = LibraryAssetItem(
        id = id,
        name = name,
        category = category,
        elements = builder(),
        tags = tags,
        prefersDarkPreview = darkPreview,
    )
}
