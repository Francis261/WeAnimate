package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.GradientStyle
import com.example.data.model.GuideConfig
import com.example.data.model.GuideMode
import com.example.data.model.OnionSkinConfig
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.StudioSurfaceHighest
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
private fun Wave4Pill(
    label: String,
    active: Boolean,
    accent: Color = BrandPink,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (active) accent.copy(alpha = 0.22f) else StudioSurfaceHigh,
        border = BorderStroke(1.dp, if (active) accent else StudioOutlineSubtle),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 9.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) Color.White else TextSecondary,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun GuidesInspectorContent(
    guide: GuideConfig,
    onUpdateGuide: ((GuideConfig) -> GuideConfig) -> Unit,
    onResetGuide: () -> Unit,
    liveMirrorActive: Boolean = false,
    onToggleLiveMirror: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GuideMode.entries.forEach { mode ->
            Wave4Pill(
                label = mode.label,
                active = guide.mode == mode,
                accent = OnionPrevBlue,
                onClick = { onUpdateGuide { it.copy(mode = mode) } },
            )
        }
        if (guide.mode != GuideMode.OFF) {
            Wave4Pill(
                label = if (guide.snapEnabled) "Snap ON" else "Snap OFF",
                active = guide.snapEnabled,
                accent = BrandPink,
                onClick = { onUpdateGuide { it.copy(snapEnabled = !it.snapEnabled) } },
            )
            Wave4Pill("Reset", false, TextSecondary, onResetGuide)
        }
        if (onToggleLiveMirror != null) {
            Wave4Pill(
                label = if (liveMirrorActive) "Mirror ON" else "Mirror",
                active = liveMirrorActive,
                accent = Color(0xFF00E5A3),
                onClick = onToggleLiveMirror,
            )
        }
    }

    when (guide.mode) {
        GuideMode.OFF -> {
            Text(
                "Pick a Ruler, Ellipse compass, or 1-/2-Point Perspective guide to snap strokes cleanly.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
        GuideMode.RULER -> {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CompactSlider(
                    label = "Angle ${guide.angleDeg.roundToInt()}°",
                    value = guide.angleDeg,
                    range = -90f..90f,
                    accent = OnionPrevBlue,
                    onValueChange = { v -> onUpdateGuide { it.copy(angleDeg = v) } },
                    modifier = Modifier.weight(1f),
                )
                CompactSlider(
                    label = "Move X ${(guide.centerX * 100).roundToInt()}%",
                    value = guide.centerX,
                    range = 0.05f..0.95f,
                    accent = BrandPink,
                    onValueChange = { v -> onUpdateGuide { it.copy(centerX = v) } },
                    modifier = Modifier.weight(1f),
                )
                CompactSlider(
                    label = "Move Y ${(guide.centerY * 100).roundToInt()}%",
                    value = guide.centerY,
                    range = 0.05f..0.95f,
                    accent = BrandPink,
                    onValueChange = { v -> onUpdateGuide { it.copy(centerY = v) } },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        GuideMode.ELLIPSE -> {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CompactSlider(
                    label = "W ${(guide.radiusX * 100).roundToInt()}%",
                    value = guide.radiusX,
                    range = 0.08f..0.6f,
                    accent = OnionPrevBlue,
                    onValueChange = { v -> onUpdateGuide { it.copy(radiusX = v) } },
                    modifier = Modifier.weight(1f),
                )
                CompactSlider(
                    label = "H ${(guide.radiusY * 100).roundToInt()}%",
                    value = guide.radiusY,
                    range = 0.08f..0.6f,
                    accent = OnionPrevBlue,
                    onValueChange = { v -> onUpdateGuide { it.copy(radiusY = v) } },
                    modifier = Modifier.weight(1f),
                )
                CompactSlider(
                    label = "Rot ${guide.angleDeg.roundToInt()}°",
                    value = guide.angleDeg,
                    range = -90f..90f,
                    accent = BrandPink,
                    onValueChange = { v -> onUpdateGuide { it.copy(angleDeg = v) } },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        GuideMode.PERSPECTIVE_1PT, GuideMode.PERSPECTIVE_2PT -> {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CompactSlider(
                    label = "Horizon ${(guide.horizonY * 100).roundToInt()}%",
                    value = guide.horizonY,
                    range = 0.1f..0.9f,
                    accent = BrandPink,
                    onValueChange = { v -> onUpdateGuide { it.copy(horizonY = v) } },
                    modifier = Modifier.weight(1f),
                )
                CompactSlider(
                    label = "VP1 ${(guide.vp1X * 100).roundToInt()}%",
                    value = guide.vp1X,
                    range = -0.2f..1.2f,
                    accent = OnionPrevBlue,
                    onValueChange = { v -> onUpdateGuide { it.copy(vp1X = v) } },
                    modifier = Modifier.weight(1f),
                )
                if (guide.mode == GuideMode.PERSPECTIVE_2PT) {
                    CompactSlider(
                        label = "VP2 ${(guide.vp2X * 100).roundToInt()}%",
                        value = guide.vp2X,
                        range = -0.2f..1.2f,
                        accent = OnionPrevBlue,
                        onValueChange = { v -> onUpdateGuide { it.copy(vp2X = v) } },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
fun OnionSkinProInspectorContent(
    onion: OnionSkinConfig,
    onUpdateOnion: ((OnionSkinConfig) -> OnionSkinConfig) -> Unit,
    savedPalette: List<Long> = emptyList(),
    onSaveToPalette: (Long) -> Unit = {},
    onRemoveFromPalette: (Long) -> Unit = {},
) {
    val prevPresets = listOf(0xFF00A6FFL, 0xFFFF3B6BL, 0xFFB07CFFL, 0xFFFF8C42L)
    val nextPresets = listOf(0xFF00C96EL, 0xFFFFD166L, 0xFF00E5FFL, 0xFFFF1F71L)
    var pickingPrev by remember { mutableStateOf<Boolean?>(null) }

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text("Past", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            CustomColorPickerSwatchButton(
                currentColorArgb = onion.prevColorArgb,
                onClick = { pickingPrev = true },
                testTag = "onion_prev_custom_picker_btn",
                contentDescription = "Pick custom previous onion skin color",
            )
            prevPresets.forEach { col ->
                val sel = onion.prevColorArgb == col
                Box(
                    Modifier
                        .minimumInteractiveComponentSize()
                        .size(18.dp)
                        .clip(CircleShape)
                        .border(if (sel) 2.dp else 0.5.dp, if (sel) Color.White else StudioOutline, CircleShape)
                        .background(Color(col))
                        .clickable { onUpdateOnion { it.copy(prevColorArgb = col) } },
                )
            }
            Spacer(Modifier.width(4.dp))
            Text("Next", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            CustomColorPickerSwatchButton(
                currentColorArgb = onion.nextColorArgb,
                onClick = { pickingPrev = false },
                testTag = "onion_next_custom_picker_btn",
                contentDescription = "Pick custom next onion skin color",
            )
            nextPresets.forEach { col ->
                val sel = onion.nextColorArgb == col
                Box(
                    Modifier
                        .minimumInteractiveComponentSize()
                        .size(18.dp)
                        .clip(CircleShape)
                        .border(if (sel) 2.dp else 0.5.dp, if (sel) Color.White else StudioOutline, CircleShape)
                        .background(Color(col))
                        .clickable { onUpdateOnion { it.copy(nextColorArgb = col) } },
                )
            }
        }
        Switch(
            checked = onion.enabled,
            onCheckedChange = { en -> onUpdateOnion { it.copy(enabled = en) } },
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = OnionPrevBlue),
        )
    }
    pickingPrev?.let { isPrev ->
        ColorPickerDialog(
            initialColorArgb = if (isPrev) onion.prevColorArgb else onion.nextColorArgb,
            savedPalette = savedPalette,
            onDismiss = { pickingPrev = null },
            onColorSelected = { col ->
                onUpdateOnion {
                    if (isPrev) it.copy(prevColorArgb = col) else it.copy(nextColorArgb = col)
                }
            },
            onSaveToPalette = onSaveToPalette,
            onRemoveFromPalette = onRemoveFromPalette,
        )
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CompactSlider(
            label = "Prev ${onion.prevFrames}",
            value = onion.prevFrames.toFloat(),
            range = 0f..5f,
            steps = 4,
            accent = Color(onion.prevColorArgb),
            onValueChange = { v -> onUpdateOnion { it.copy(prevFrames = v.roundToInt()) } },
            modifier = Modifier.weight(1f),
        )
        CompactSlider(
            label = "Next ${onion.nextFrames}",
            value = onion.nextFrames.toFloat(),
            range = 0f..5f,
            steps = 4,
            accent = Color(onion.nextColorArgb),
            onValueChange = { v -> onUpdateOnion { it.copy(nextFrames = v.roundToInt()) } },
            modifier = Modifier.weight(1f),
        )
        CompactSlider(
            label = "α ${(onion.opacity * 100).roundToInt()}%",
            value = onion.opacity,
            range = 0.08f..0.75f,
            accent = BrandPink,
            onValueChange = { v -> onUpdateOnion { it.copy(opacity = v) } },
            modifier = Modifier.weight(1f),
        )
        CompactSlider(
            label = "Fade ${(onion.opacityFalloff * 100).roundToInt()}%",
            value = onion.opacityFalloff,
            range = 0.1f..0.7f,
            accent = TextSecondary,
            onValueChange = { v -> onUpdateOnion { it.copy(opacityFalloff = v) } },
            modifier = Modifier.weight(1f),
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Wave4Pill(
            label = if (onion.drawOnTop) "Overlay: On Top" else "Overlay: Behind",
            active = onion.drawOnTop,
            accent = OnionPrevBlue,
            onClick = { onUpdateOnion { it.copy(drawOnTop = !it.drawOnTop) } },
        )
    }
}

@Composable
fun GradientStyleRow(
    style: GradientStyle,
    startColorArgb: Long,
    endColorArgb: Long,
    onSelectStyle: (GradientStyle) -> Unit,
    onPickEndColor: (Long) -> Unit,
    savedPalette: List<Long> = emptyList(),
    onSaveToPalette: (Long) -> Unit = {},
    onRemoveFromPalette: (Long) -> Unit = {},
) {
    val endSwatches = listOf(0xFF00A6FFL, 0xFFFF1F71L, 0xFFFFD166L, 0xFF06D6A0L, 0xFF6B4CF6L, 0xFF16161DL, 0xFFFFFFFFL)
    var showEndColorPicker by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        GradientStyle.entries.forEach { gs ->
            Wave4Pill(
                label = gs.label,
                active = style == gs,
                accent = BrandPink,
                onClick = { onSelectStyle(gs) },
            )
        }
        if (style != GradientStyle.NONE) {
            Box(
                modifier = Modifier
                    .width(26.dp)
                    .height(20.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Brush.horizontalGradient(listOf(Color(startColorArgb), Color(endColorArgb))))
                    .border(1.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(6.dp)),
            )
            CustomColorPickerSwatchButton(
                currentColorArgb = endColorArgb,
                onClick = { showEndColorPicker = true },
                testTag = "gradient_end_custom_picker_btn",
                contentDescription = "Pick custom gradient end color",
            )
            endSwatches.forEach { col ->
                val sel = col == endColorArgb
                Box(
                    Modifier
                        .minimumInteractiveComponentSize()
                        .size(20.dp)
                        .clip(CircleShape)
                        .border(if (sel) 2.dp else 0.8.dp, if (sel) Color.White else StudioOutline, CircleShape)
                        .background(Color(col))
                        .clickable { onPickEndColor(col) },
                )
            }
        }
    }
    if (showEndColorPicker) {
        ColorPickerDialog(
            initialColorArgb = endColorArgb,
            savedPalette = savedPalette,
            onDismiss = { showEndColorPicker = false },
            onColorSelected = onPickEndColor,
            onSaveToPalette = onSaveToPalette,
            onRemoveFromPalette = onRemoveFromPalette,
        )
    }
}

@Composable
private fun CompactSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    steps: Int = 0,
) {
    Column(modifier) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = MonoFontFamily,
            color = TextPrimary,
            maxLines = 1,
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
            modifier = Modifier.height(20.dp),
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = StudioSurfaceHighest,
            ),
        )
    }
}
