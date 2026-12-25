package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.NormalizedPoint
import com.example.data.model.StrokeElement
import com.example.data.model.TextAnimationKind
import com.example.data.model.TextEffectKind
import com.example.data.model.TextFontFamily
import com.example.data.model.TextStylePreset
import com.example.engine.TextStudioEngine
import com.example.ui.theme.BrandPink
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Maps every [TextFontFamily] to its real locally-bundled Google Font resource
 * (or closest built-in family for base presets).
 */
fun TextFontFamily.toComposeFontFamily(): FontFamily = when (this) {
    TextFontFamily.SANS, TextFontFamily.ROUNDED, TextFontFamily.CONDENSED -> FontFamily.SansSerif
    TextFontFamily.SERIF -> FontFamily.Serif
    TextFontFamily.MONO -> FontFamily.Monospace
    TextFontFamily.CURSIVE -> FontFamily.Cursive
    TextFontFamily.BANGERS -> FontFamily(Font(R.font.bangers, FontWeight.Normal))
    TextFontFamily.LUCKIEST_GUY -> FontFamily(Font(R.font.luckiest_guy, FontWeight.Normal))
    TextFontFamily.FREDOKA -> FontFamily(Font(R.font.fredoka, FontWeight.Normal))
    TextFontFamily.BEBAS_NEUE -> FontFamily(Font(R.font.bebas_neue, FontWeight.Normal))
    TextFontFamily.ANTON -> FontFamily(Font(R.font.anton, FontWeight.Normal))
    TextFontFamily.PERMANENT_MARKER -> FontFamily(Font(R.font.permanent_marker, FontWeight.Normal))
    TextFontFamily.PACIFICO -> FontFamily(Font(R.font.pacifico, FontWeight.Normal))
    TextFontFamily.LOBSTER -> FontFamily(Font(R.font.lobster, FontWeight.Normal))
    TextFontFamily.RIGHTEOUS -> FontFamily(Font(R.font.righteous, FontWeight.Normal))
    TextFontFamily.ORBITRON -> FontFamily(Font(R.font.orbitron, FontWeight.Normal))
    TextFontFamily.PRESS_START_2P -> FontFamily(Font(R.font.press_start_2p, FontWeight.Normal))
    TextFontFamily.VT323 -> FontFamily(Font(R.font.vt323, FontWeight.Normal))
    TextFontFamily.CREEPSTER -> FontFamily(Font(R.font.creepster, FontWeight.Normal))
    TextFontFamily.CAVEAT -> FontFamily(Font(R.font.caveat, FontWeight.Normal))
    TextFontFamily.PLAYFAIR_DISPLAY -> FontFamily(Font(R.font.playfair_display, FontWeight.Normal))
    TextFontFamily.CINZEL -> FontFamily(Font(R.font.cinzel, FontWeight.Normal))
}

@Composable
fun StyledTextCanvasPreview(
    element: StrokeElement,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.clipToBounds()) {
        drawIntoCanvas { canvas ->
            val baseScale = min(size.width, size.height)
            TextStudioEngine.drawStyledText(
                canvas = canvas.nativeCanvas,
                el = element,
                width = size.width,
                height = size.height,
                baseScale = baseScale,
            )
        }
    }
}

@Composable
fun FontPreviewCard(
    font: TextFontFamily,
    selected: Boolean,
    sampleGlyph: String = "Aa",
    onClick: () -> Unit,
) {
    val bg = if (selected) BrandPink.copy(alpha = 0.20f) else StudioSurfaceHigh
    val border = if (selected) BrandPink else StudioOutlineSubtle
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, border),
        modifier = Modifier
            .width(74.dp)
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("text_font_${font.name.lowercase()}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = sampleGlyph,
                fontFamily = font.toComposeFontFamily(),
                color = if (selected) Color.White else TextPrimary,
                fontSize = when (font) {
                    TextFontFamily.PRESS_START_2P -> 13.sp
                    TextFontFamily.VT323, TextFontFamily.CAVEAT -> 22.sp
                    else -> 18.sp
                },
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
            Text(
                text = font.label,
                color = if (selected) BrandPink else TextSecondary,
                fontSize = 9.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun StylePreviewCard(
    preset: TextStylePreset,
    selected: Boolean,
    font: TextFontFamily,
    colorArgb: Long,
    effectColorArgb: Long,
    onClick: () -> Unit,
) {
    val sampleColor = if (preset == TextStylePreset.SHADOW_BOX) 0xFF16161DL else colorArgb
    val el = StrokeElement(
        points = listOf(NormalizedPoint(0.5f, 0.54f)),
        colorArgb = sampleColor,
        opacity = 1f,
        textContent = if (preset == TextStylePreset.UPPER_CAPS) "ab" else "Ab",
        textSizeNorm = 0.54f,
        textFont = font,
        textStyle = preset,
        textEffect = TextEffectKind.NONE,
        textEffectColorArgb = effectColorArgb,
    )
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) BrandPink.copy(alpha = 0.18f) else StudioSurfaceHigh,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) BrandPink else StudioOutlineSubtle),
        modifier = Modifier
            .width(78.dp)
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("text_style_${preset.name.lowercase()}"),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0F1017)),
            ) {
                StyledTextCanvasPreview(element = el, modifier = Modifier.fillMaxSize())
            }
            Text(
                text = preset.label,
                color = if (selected) BrandPink else TextSecondary,
                fontSize = 9.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun EffectPreviewCard(
    effect: TextEffectKind,
    selected: Boolean,
    font: TextFontFamily,
    style: TextStylePreset,
    colorArgb: Long,
    effectColorArgb: Long,
    onClick: () -> Unit,
) {
    val el = StrokeElement(
        points = listOf(NormalizedPoint(0.5f, 0.55f)),
        colorArgb = colorArgb,
        opacity = 1f,
        textContent = "Fx",
        textSizeNorm = 0.58f,
        textFont = font,
        textStyle = if (style == TextStylePreset.OUTLINE) TextStylePreset.BOLD else style,
        textEffect = effect,
        textEffectColorArgb = effectColorArgb,
    )
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) BrandPink.copy(alpha = 0.18f) else StudioSurfaceHigh,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) BrandPink else StudioOutlineSubtle),
        modifier = Modifier
            .width(78.dp)
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("text_fx_${effect.name.lowercase()}"),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF141521), Color(0xFF0B0C12)),
                        ),
                    ),
            ) {
                StyledTextCanvasPreview(element = el, modifier = Modifier.fillMaxSize())
            }
            Text(
                text = effect.label,
                color = if (selected) BrandPink else TextSecondary,
                fontSize = 9.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun AnimationPreviewCard(
    animation: TextAnimationKind,
    selected: Boolean,
    progress: Float,
    sampleText: String,
    font: TextFontFamily,
    style: TextStylePreset,
    effect: TextEffectKind,
    colorArgb: Long,
    effectColorArgb: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val totalSteps = 12
    val stepIndex = (progress.coerceIn(0f, 1f) * (totalSteps - 1)).roundToInt().coerceIn(0, totalSteps - 1)
    val shortSample = sampleText.replace('\n', ' ').trim().ifEmpty { "POW!" }.take(6)
    val base = StrokeElement(
        points = listOf(NormalizedPoint(0.5f, 0.56f)),
        colorArgb = colorArgb,
        opacity = 1f,
        textContent = shortSample,
        textSizeNorm = 0.42f,
        textFont = font,
        textStyle = style,
        textEffect = effect,
        textEffectColorArgb = effectColorArgb,
    )
    val frameEl = TextStudioEngine.computeAnimatedTextFrameElement(
        base = base,
        animation = animation,
        stepIndex = stepIndex,
        totalSteps = totalSteps,
    )

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) BrandPink.copy(alpha = 0.20f) else StudioSurfaceHigh,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) BrandPink else StudioOutlineSubtle),
        modifier = modifier
            .heightIn(min = 84.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("text_anim_${animation.name.lowercase()}"),
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0B0C13)),
            ) {
                StyledTextCanvasPreview(element = frameEl, modifier = Modifier.fillMaxSize())
            }
            Text(
                text = animation.label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) BrandPink else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = animation.summary,
                fontSize = 9.sp,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun AnimationStagePreview(
    text: String,
    animation: TextAnimationKind,
    durationFrames: Int,
    progress: Float,
    font: TextFontFamily,
    style: TextStylePreset,
    effect: TextEffectKind,
    colorArgb: Long,
    effectColorArgb: Long,
) {
    val totalSteps = durationFrames.coerceIn(3, 24)
    val stepIndex = (progress.coerceIn(0f, 1f) * (totalSteps - 1)).roundToInt().coerceIn(0, totalSteps - 1)
    val base = StrokeElement(
        points = listOf(NormalizedPoint(0.5f, 0.56f)),
        colorArgb = colorArgb,
        opacity = 1f,
        textContent = text.ifBlank { "POW!" },
        textSizeNorm = 0.34f,
        textFont = font,
        textStyle = style,
        textEffect = effect,
        textEffectColorArgb = effectColorArgb,
    )
    val frameEl = TextStudioEngine.computeAnimatedTextFrameElement(
        base = base,
        animation = animation,
        stepIndex = stepIndex,
        totalSteps = totalSteps,
    )
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0B0C13),
        border = BorderStroke(1.dp, BrandPink.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            StyledTextCanvasPreview(element = frameEl, modifier = Modifier.fillMaxSize())
            Text(
                text = "${animation.label} · F${stepIndex + 1}/$totalSteps",
                color = TextSecondary,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
            )
        }
    }
}
