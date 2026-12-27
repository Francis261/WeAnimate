package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BrushStyle
import com.example.data.model.LassoSelectionOp
import com.example.engine.FxHistogramData
import com.example.engine.FxMaskSettings
import com.example.engine.FxViewMode
import com.example.engine.FxWorkspaceTool
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.abs
import kotlin.math.roundToInt

private val FX_EMERALD = Color(0xFF00E5A3)
private val FX_AMBER = Color(0xFFFFB800)

private val FX_QUICK_PAINT_COLORS = listOf(
    0xFFFF1F71L,
    0xFF3E95FFL,
    0xFF00E5A3L,
    0xFFFFB800L,
    0xFFFFFFFFL,
    0xFF16161DL,
)

/**
 * Compact, space-efficient control bar for FX Studio's isolated editing workflow:
 * - Tool selector: Wipe, Lasso, Box, Tap, Paint, Erase, Move
 * - Contextual sub-bar: Replace / Add / Subtract for selection tools; size & color for Paint / Erase
 * - Quick session Undo button
 */
private val FX_DEFAULT_STUDIO_BRUSHES = listOf(
    BrushStyle.PEN,
    BrushStyle.INK,
    BrushStyle.MARKER,
    BrushStyle.PENCIL,
    BrushStyle.AIRBRUSH,
    BrushStyle.WATERCOLOR_ROUND,
    BrushStyle.ROUND_PAINT,
    BrushStyle.CHARCOAL,
    BrushStyle.PIXEL_1PX,
)

@Composable
fun FxWorkspaceToolBar(
    activeTool: FxWorkspaceTool,
    lassoOp: LassoSelectionOp,
    hasSelection: Boolean,
    canUndoSession: Boolean,
    canRedoSession: Boolean = false,
    brushColorArgb: Long,
    brushSizeNorm: Float,
    brushStyle: BrushStyle = BrushStyle.PEN,
    brushOpacity: Float = 1f,
    brushStabilizer: Float = 0.25f,
    fillTolerance: Int = 48,
    quickBrushes: List<BrushStyle> = emptyList(),
    zoom: Float,
    onSelectTool: (FxWorkspaceTool) -> Unit,
    onChangeLassoOp: (LassoSelectionOp) -> Unit,
    onSelectBrushColor: (Long) -> Unit,
    onOpenColorPicker: () -> Unit = {},
    onChangeBrushSize: (Float) -> Unit,
    onSelectBrushStyle: (BrushStyle) -> Unit = {},
    onChangeBrushOpacity: (Float) -> Unit = {},
    onChangeBrushStabilizer: (Float) -> Unit = {},
    onChangeFillTolerance: (Int) -> Unit = {},
    onUndoSession: () -> Unit,
    onRedoSession: () -> Unit = {},
    onResetZoom: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FxWorkspaceTool.entries.forEach { tool ->
                val icon = when (tool) {
                    FxWorkspaceTool.VIEW -> Icons.Rounded.Compare
                    FxWorkspaceTool.PAN -> Icons.Rounded.PanTool
                    FxWorkspaceTool.LASSO -> Icons.Rounded.Gesture
                    FxWorkspaceTool.RECT_SELECT -> Icons.Rounded.CropFree
                    FxWorkspaceTool.STROKE_PICK -> Icons.Rounded.NearMe
                    FxWorkspaceTool.BRUSH -> Icons.Rounded.Brush
                    FxWorkspaceTool.PAINT_FILL -> Icons.Rounded.FormatColorFill
                    FxWorkspaceTool.EYEDROPPER -> Icons.Rounded.Colorize
                    FxWorkspaceTool.ERASER -> Icons.Rounded.AutoFixNormal
                    FxWorkspaceTool.MOVE -> Icons.Rounded.OpenWith
                }
                val accent = when (tool) {
                    FxWorkspaceTool.VIEW, FxWorkspaceTool.PAN -> OnionPrevBlue
                    FxWorkspaceTool.LASSO, FxWorkspaceTool.RECT_SELECT, FxWorkspaceTool.STROKE_PICK -> FX_EMERALD
                    FxWorkspaceTool.BRUSH -> BrandPink
                    FxWorkspaceTool.PAINT_FILL -> FX_EMERALD
                    FxWorkspaceTool.EYEDROPPER -> Color(brushColorArgb)
                    FxWorkspaceTool.ERASER -> FX_AMBER
                    FxWorkspaceTool.MOVE -> OnionPrevBlue
                }
                val enabled = if (tool == FxWorkspaceTool.MOVE) hasSelection else true
                val selected = activeTool == tool
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = when {
                        selected -> accent.copy(alpha = 0.22f)
                        else -> StudioSurfaceHigh
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = when {
                            selected -> accent
                            !enabled -> StudioOutlineSubtle.copy(alpha = 0.35f)
                            else -> StudioOutlineSubtle
                        },
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(9.dp))
                        .clickable(enabled = enabled) { onSelectTool(tool) }
                        .testTag("fx_tool_${tool.name.lowercase()}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = tool.label,
                            tint = when {
                                selected -> accent
                                !enabled -> TextSecondary.copy(alpha = 0.35f)
                                else -> TextSecondary
                            },
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = tool.label,
                            fontSize = 10.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = when {
                                selected -> TextPrimary
                                !enabled -> TextSecondary.copy(alpha = 0.35f)
                                else -> TextSecondary
                            },
                            maxLines = 1,
                        )
                    }
                }
            }

            if (canUndoSession) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, StudioOutlineSubtle),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(9.dp))
                        .clickable(onClick = onUndoSession)
                        .testTag("fx_session_undo_btn"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = "Undo last FX studio edit",
                            tint = TextPrimary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text("Undo", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    }
                }
            }

            if (canRedoSession) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, StudioOutlineSubtle),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(9.dp))
                        .clickable(onClick = onRedoSession)
                        .testTag("fx_session_redo_btn"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Redo,
                            contentDescription = "Redo FX studio edit",
                            tint = TextPrimary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text("Redo", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    }
                }
            }

            if (canRedoSession) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, StudioOutlineSubtle),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(9.dp))
                        .clickable(onClick = onRedoSession)
                        .testTag("fx_session_redo_btn"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Redo,
                            contentDescription = "Redo FX studio edit",
                            tint = TextPrimary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text("Redo", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    }
                }
            }

            if (zoom > 1.04f || zoom < 0.96f) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = OnionPrevBlue.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, OnionPrevBlue.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(9.dp))
                        .clickable(onClick = onResetZoom)
                        .testTag("fx_reset_zoom_btn"),
                ) {
                    Text(
                        text = "${(zoom * 100).roundToInt()}% · Reset",
                        fontSize = 10.sp,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = OnionPrevBlue,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                }
            }
        }

        // Contextual row: Selection mode ops OR Paint/Erase size & swatches
        when (activeTool) {
            FxWorkspaceTool.LASSO, FxWorkspaceTool.RECT_SELECT, FxWorkspaceTool.STROKE_PICK -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LassoSelectionOp.entries.forEach { op ->
                        val selected = lassoOp == op
                        val icon = when (op) {
                            LassoSelectionOp.REPLACE -> Icons.Rounded.SelectAll
                            LassoSelectionOp.ADD -> Icons.Rounded.Add
                            LassoSelectionOp.SUBTRACT -> Icons.Rounded.Remove
                        }
                        val tint = when (op) {
                            LassoSelectionOp.REPLACE -> OnionPrevBlue
                            LassoSelectionOp.ADD -> FX_EMERALD
                            LassoSelectionOp.SUBTRACT -> BrandPink
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) tint.copy(alpha = 0.2f) else StudioSurfaceHigh,
                            border = BorderStroke(1.dp, if (selected) tint else StudioOutlineSubtle),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onChangeLassoOp(op) }
                                .testTag("fx_sel_op_${op.name.lowercase()}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(icon, contentDescription = op.label, tint = if (selected) tint else TextSecondary, modifier = Modifier.size(13.dp))
                                Text(op.label, fontSize = 10.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = if (selected) tint else TextSecondary)
                            }
                        }
                    }
                    Text(
                        text = when (activeTool) {
                            FxWorkspaceTool.LASSO -> "Draw loop around part"
                            FxWorkspaceTool.RECT_SELECT -> "Drag box around part"
                            else -> "Tap stroke or part"
                        },
                        fontSize = 10.sp,
                        color = TextSecondary,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
            FxWorkspaceTool.BRUSH, FxWorkspaceTool.ERASER -> {
                val accent = if (activeTool == FxWorkspaceTool.BRUSH) BrandPink else FX_AMBER
                val styleChoices = remember(brushStyle, quickBrushes) {
                    (listOf(brushStyle) + quickBrushes + FX_DEFAULT_STUDIO_BRUSHES).distinct().take(12)
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    // Row 1: Quick color swatches (for Paint) + Size slider
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (activeTool == FxWorkspaceTool.BRUSH) {
                            CustomColorPickerSwatchButton(
                                currentColorArgb = brushColorArgb,
                                onClick = onOpenColorPicker,
                                testTag = "fx_brush_color_picker_btn",
                                contentDescription = "Pick custom brush color",
                            )
                            FX_QUICK_PAINT_COLORS.forEach { argb ->
                                val sel = brushColorArgb == argb
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(if (sel) 22.dp else 18.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .border(if (sel) 2.dp else 1.dp, if (sel) Color.White else StudioOutline, CircleShape)
                                        .clickable { onSelectBrushColor(argb) },
                                )
                            }
                        } else {
                            Text("Eraser", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = FX_AMBER)
                        }
                        Text(
                            text = "Size ${(brushSizeNorm * 1000).roundToInt()}",
                            fontSize = 9.5.sp,
                            fontFamily = MonoFontFamily,
                            color = TextSecondary,
                        )
                        Slider(
                            value = brushSizeNorm.coerceIn(0.004f, 0.08f),
                            onValueChange = onChangeBrushSize,
                            valueRange = 0.004f..0.08f,
                            colors = SliderDefaults.colors(
                                thumbColor = accent,
                                activeTrackColor = accent,
                                inactiveTrackColor = StudioOutlineSubtle,
                            ),
                            modifier = Modifier.width(105.dp),
                        )
                    }
                    if (activeTool == FxWorkspaceTool.BRUSH) {
                        val quickPresets = listOf(
                            Triple("Fine Ink", BrushStyle.PEN, 0.007f),
                            Triple("Bold Ink", BrushStyle.MARKER, 0.022f),
                            Triple("Soft Glow", BrushStyle.AIRBRUSH, 0.036f),
                            Triple("Wash", BrushStyle.WATERCOLOR_WASH, 0.045f),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Presets:", fontSize = 9.sp, color = TextSecondary, fontWeight = FontWeight.Medium)
                            quickPresets.forEach { (label, style, size) ->
                                val isPresetMatch = brushStyle == style && kotlin.math.abs(brushSizeNorm - size) < 0.004f
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isPresetMatch) BrandPink.copy(alpha = 0.24f) else StudioSurfaceHigh,
                                    border = BorderStroke(0.8.dp, if (isPresetMatch) BrandPink else StudioOutlineSubtle),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            onSelectBrushStyle(style)
                                            onChangeBrushSize(size)
                                        }
                                        .testTag("fx_brush_preset_${label.lowercase().replace(' ', '_')}"),
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 9.5.sp,
                                        fontWeight = if (isPresetMatch) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isPresetMatch) BrandPink else TextPrimary,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                    }
                    // Row 2: Opacity & Smooth (stabilizer) parity sliders
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Opac ${(brushOpacity * 100).roundToInt()}%",
                            fontSize = 9.5.sp,
                            fontFamily = MonoFontFamily,
                            color = TextSecondary,
                        )
                        Slider(
                            value = brushOpacity.coerceIn(0.05f, 1f),
                            onValueChange = onChangeBrushOpacity,
                            valueRange = 0.05f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = accent,
                                activeTrackColor = accent,
                                inactiveTrackColor = StudioOutlineSubtle,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("fx_brush_opacity_slider"),
                        )
                        Text(
                            text = "Smooth ${(brushStabilizer * 100).roundToInt()}%",
                            fontSize = 9.5.sp,
                            fontFamily = MonoFontFamily,
                            color = OnionPrevBlue,
                        )
                        Slider(
                            value = brushStabilizer.coerceIn(0f, 1f),
                            onValueChange = onChangeBrushStabilizer,
                            valueRange = 0f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = OnionPrevBlue,
                                activeTrackColor = OnionPrevBlue,
                                inactiveTrackColor = StudioOutlineSubtle,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("fx_brush_stabilizer_slider"),
                        )
                    }
                    // Row 3: Compact Brush Style preset picker (for Paint)
                    if (activeTool == FxWorkspaceTool.BRUSH) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            styleChoices.forEach { style ->
                                val sel = style == brushStyle
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = if (sel) BrandPink.copy(alpha = 0.22f) else StudioSurfaceHigh,
                                    border = BorderStroke(0.9.dp, if (sel) BrandPink else StudioOutlineSubtle),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(7.dp))
                                        .clickable { onSelectBrushStyle(style) }
                                        .testTag("fx_brush_style_${style.name.lowercase()}"),
                                ) {
                                    Text(
                                        text = style.label,
                                        fontSize = 9.5.sp,
                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                        color = if (sel) TextPrimary else TextSecondary,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            FxWorkspaceTool.PAINT_FILL -> {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CustomColorPickerSwatchButton(
                            currentColorArgb = brushColorArgb,
                            onClick = onOpenColorPicker,
                            testTag = "fx_paint_fill_color_picker_btn",
                            contentDescription = "Pick custom paint fill color",
                        )
                        FX_QUICK_PAINT_COLORS.forEach { argb ->
                            val sel = brushColorArgb == argb
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(if (sel) 22.dp else 18.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(if (sel) 2.dp else 1.dp, if (sel) Color.White else StudioOutline, CircleShape)
                                    .clickable { onSelectBrushColor(argb) },
                            )
                        }
                        Text(
                            text = "Tap an area to fill",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = FX_EMERALD,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Opac ${(brushOpacity * 100).roundToInt()}%", fontSize = 9.5.sp, fontFamily = MonoFontFamily, color = TextSecondary)
                        Slider(
                            value = brushOpacity.coerceIn(0.05f, 1f),
                            onValueChange = onChangeBrushOpacity,
                            valueRange = 0.05f..1f,
                            colors = SliderDefaults.colors(thumbColor = FX_EMERALD, activeTrackColor = FX_EMERALD, inactiveTrackColor = StudioOutlineSubtle),
                            modifier = Modifier.weight(1f).testTag("fx_fill_opacity_slider"),
                        )
                        Text("Tol $fillTolerance", fontSize = 9.5.sp, fontFamily = MonoFontFamily, color = OnionPrevBlue)
                        Slider(
                            value = fillTolerance.toFloat().coerceIn(8f, 120f),
                            onValueChange = { onChangeFillTolerance(it.roundToInt()) },
                            valueRange = 8f..120f,
                            colors = SliderDefaults.colors(thumbColor = OnionPrevBlue, activeTrackColor = OnionPrevBlue, inactiveTrackColor = StudioOutlineSubtle),
                            modifier = Modifier.weight(1f).testTag("fx_fill_tolerance_slider"),
                        )
                    }
                }
            }
            FxWorkspaceTool.EYEDROPPER -> {
                val hex = remember(brushColorArgb) {
                    String.format("#%06X", (brushColorArgb and 0x00FFFFFFL))
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, Color(brushColorArgb).copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fx_eyedropper_hex_chip"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(brushColorArgb))
                                .border(1.5.dp, Color.White, CircleShape),
                        )
                        Text(
                            text = "Sampled $hex",
                            fontSize = 11.sp,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                        )
                        Text(
                            text = "· Tap/drag stage",
                            fontSize = 10.sp,
                            color = TextSecondary,
                        )
                    }
                }
            }
            FxWorkspaceTool.PAN -> {
                Text(
                    text = "Drag with 1 finger to pan, or pinch with 2 fingers on any tool to zoom & pan.",
                    fontSize = 10.sp,
                    color = OnionPrevBlue,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
            else -> Unit
        }
    }
}

/**
 * Compact Selection & Onion-Skin visibility strip inside FX Studio.
 * Allows switching between:
 * - Mode A: Full Drawing
 * - Mode B: Selected Area Only
 * - Mode C: Isolated Editing with Onion Skin (with opacity slider)
 * Plus Isolation Lock toggle, Selection Outline toggle, Reselect (Lasso), and Clear Selection.
 */
@Composable
fun FxIsolationViewPanel(
    hasSelection: Boolean,
    selectedCount: Int,
    isolationEnabled: Boolean,
    viewMode: FxViewMode,
    onionOpacity: Float,
    showSelectionOutline: Boolean,
    maskSettings: FxMaskSettings = FxMaskSettings(),
    canCrossLayer: Boolean = false,
    crossLayerEnabled: Boolean = false,
    crossLayerCount: Int = 1,
    onToggleIsolation: () -> Unit,
    onSelectViewMode: (FxViewMode) -> Unit,
    onOnionOpacityChange: (Float) -> Unit,
    onToggleOutline: () -> Unit,
    onInvertSelection: () -> Unit = {},
    onUpdateMaskSettings: (FxMaskSettings) -> Unit = {},
    onToggleCrossLayer: () -> Unit = {},
    onReselect: () -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showMaskEdgeSliders by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = StudioSurfaceHigh.copy(alpha = 0.85f),
        border = BorderStroke(
            width = 1.dp,
            color = if (hasSelection && isolationEnabled) FX_EMERALD.copy(alpha = 0.45f) else StudioOutlineSubtle,
        ),
        modifier = modifier.fillMaxWidth().testTag("fx_isolation_panel"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Isolation protection toggle
                FxCompactChip(
                    label = if (isolationEnabled && hasSelection) "Isolated ($selectedCount)" else if (hasSelection) "Unlocked" else "Full Layer",
                    icon = if (isolationEnabled && hasSelection) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                    tint = if (isolationEnabled && hasSelection) FX_EMERALD else TextSecondary,
                    selected = isolationEnabled && hasSelection,
                    enabled = hasSelection,
                    tag = "fx_isolation_toggle",
                    onClick = onToggleIsolation,
                )

                // View mode segmented buttons (only meaningful when isolated/selected)
                FxViewMode.entries.forEach { mode ->
                    val active = viewMode == mode
                    val tint = when (mode) {
                        FxViewMode.FULL_DRAWING -> TextPrimary
                        FxViewMode.SELECTED_ONLY -> BrandPink
                        FxViewMode.ISOLATED_ONION -> OnionPrevBlue
                    }
                    val icon = when (mode) {
                        FxViewMode.FULL_DRAWING -> Icons.Rounded.Layers
                        FxViewMode.SELECTED_ONLY -> Icons.Rounded.CropFree
                        FxViewMode.ISOLATED_ONION -> Icons.Rounded.Visibility
                    }
                    FxCompactChip(
                        label = mode.label,
                        icon = icon,
                        tint = tint,
                        selected = active,
                        enabled = hasSelection,
                        tag = "fx_view_mode_${mode.name.lowercase()}",
                        onClick = { onSelectViewMode(mode) },
                    )
                }

                // Cross-Layer isolation toggle
                if (canCrossLayer) {
                    FxCompactChip(
                        label = if (crossLayerEnabled) "Multi ($crossLayerCount)" else "1 Layer",
                        icon = Icons.Rounded.Layers,
                        tint = FX_AMBER,
                        selected = crossLayerEnabled,
                        enabled = true,
                        tag = "fx_cross_layer_toggle",
                        onClick = onToggleCrossLayer,
                    )
                }

                // Invert selection
                if (hasSelection && isolationEnabled) {
                    FxCompactChip(
                        label = "Invert",
                        icon = Icons.Rounded.FlipToBack,
                        tint = BrandPink,
                        selected = maskSettings.invertMask,
                        enabled = true,
                        tag = "fx_invert_selection_btn",
                        onClick = onInvertSelection,
                    )
                    // Collapsible Mask Edge (Expand/Contract + Feather)
                    val hasEdgeTweak = abs(maskSettings.expandPx) >= 0.5f || maskSettings.featherPx >= 0.5f
                    FxCompactChip(
                        label = if (hasEdgeTweak) "Edge*" else "Edge",
                        icon = Icons.Rounded.Tune,
                        tint = FX_EMERALD,
                        selected = showMaskEdgeSliders || hasEdgeTweak,
                        enabled = true,
                        tag = "fx_mask_edge_toggle",
                        onClick = { showMaskEdgeSliders = !showMaskEdgeSliders },
                    )
                }

                // Selection marching-ants outline visibility toggle
                if (hasSelection) {
                    FxCompactChip(
                        label = if (showSelectionOutline) "Outline" else "Hidden",
                        icon = if (showSelectionOutline) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        tint = FX_AMBER,
                        selected = showSelectionOutline,
                        enabled = true,
                        tag = "fx_outline_toggle",
                        onClick = onToggleOutline,
                    )
                }

                // Quick Reselect (jumps straight into Lasso)
                FxCompactChip(
                    label = if (hasSelection) "Reselect" else "Select",
                    icon = Icons.Rounded.Gesture,
                    tint = FX_EMERALD,
                    selected = false,
                    enabled = true,
                    tag = "fx_reselect_btn",
                    onClick = onReselect,
                )

                if (hasSelection) {
                    FxCompactChip(
                        label = "Clear",
                        icon = Icons.Rounded.Clear,
                        tint = BrandPink,
                        selected = false,
                        enabled = true,
                        tag = "fx_clear_selection_btn",
                        onClick = onClearSelection,
                    )
                }
            }

            // Show Onion-Skin Opacity Slider inline when in Mode C with active selection
            if (hasSelection && isolationEnabled && viewMode == FxViewMode.ISOLATED_ONION) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Onion Ref",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OnionPrevBlue,
                    )
                    Slider(
                        value = onionOpacity.coerceIn(0f, 0.95f),
                        onValueChange = onOnionOpacityChange,
                        valueRange = 0f..0.95f,
                        colors = SliderDefaults.colors(
                            thumbColor = OnionPrevBlue,
                            activeTrackColor = OnionPrevBlue,
                            inactiveTrackColor = StudioOutlineSubtle,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("fx_onion_opacity_slider"),
                    )
                    Text(
                        text = "${(onionOpacity * 100).roundToInt()}%",
                        fontSize = 10.sp,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = OnionPrevBlue,
                    )
                }
            }

            // Collapsible Smart Mask Edge controls (Expand/Contract & Feather)
            if (hasSelection && isolationEnabled && showMaskEdgeSliders) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Expand ${if (maskSettings.expandPx > 0) "+" else ""}${maskSettings.expandPx.roundToInt()}px",
                        fontSize = 9.5.sp,
                        fontFamily = MonoFontFamily,
                        color = FX_EMERALD,
                    )
                    Slider(
                        value = maskSettings.expandPx.coerceIn(-24f, 24f),
                        onValueChange = { onUpdateMaskSettings(maskSettings.copy(expandPx = it)) },
                        valueRange = -24f..24f,
                        colors = SliderDefaults.colors(
                            thumbColor = FX_EMERALD,
                            activeTrackColor = FX_EMERALD,
                            inactiveTrackColor = StudioOutlineSubtle,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("fx_mask_expand_slider"),
                    )
                    Text(
                        text = "Feather ${maskSettings.featherPx.roundToInt()}px",
                        fontSize = 9.5.sp,
                        fontFamily = MonoFontFamily,
                        color = FX_AMBER,
                    )
                    Slider(
                        value = maskSettings.featherPx.coerceIn(0f, 28f),
                        onValueChange = { onUpdateMaskSettings(maskSettings.copy(featherPx = it)) },
                        valueRange = 0f..28f,
                        colors = SliderDefaults.colors(
                            thumbColor = FX_AMBER,
                            activeTrackColor = FX_AMBER,
                            inactiveTrackColor = StudioOutlineSubtle,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("fx_mask_feather_slider"),
                    )
                }
            }
        }
    }
}

/**
 * Compact 64-bin live RGB + Luma histogram with shadow/highlight clipping warnings.
 */
@Composable
fun FxHistogramCard(
    histogram: FxHistogramData,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF101218),
        border = BorderStroke(1.dp, StudioOutlineSubtle),
        modifier = modifier
            .fillMaxWidth()
            .testTag("fx_histogram_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "RGB / LUMA",
                    fontSize = 9.sp,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (histogram.hasPixels && histogram.shadowClipPct >= 0.5f) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = OnionPrevBlue.copy(alpha = 0.22f),
                        ) {
                            Text(
                                text = "SHAD ${"%.1f".format(histogram.shadowClipPct)}%",
                                fontSize = 8.5.sp,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = OnionPrevBlue,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                            )
                        }
                    }
                    if (histogram.hasPixels && histogram.highlightClipPct >= 0.5f) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = BrandPink.copy(alpha = 0.25f),
                        ) {
                            Text(
                                text = "HIGH ${"%.1f".format(histogram.highlightClipPct)}%",
                                fontSize = 8.5.sp,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = BrandPink,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                            )
                        }
                    }
                    if (!histogram.hasPixels) {
                        Text(
                            text = "No pixels",
                            fontSize = 8.5.sp,
                            fontFamily = MonoFontFamily,
                            color = TextSecondary.copy(alpha = 0.5f),
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF0A0C11)),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    // Subtle 25 / 50 / 75% vertical guide lines
                    val gridCol = Color.White.copy(alpha = 0.08f)
                    listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                        drawLine(gridCol, Offset(w * frac, 0f), Offset(w * frac, h), strokeWidth = 1f)
                    }
                    if (!histogram.hasPixels) return@Canvas

                    fun drawChannel(values: FloatArray, fillColor: Color, strokeColor: Color) {
                        val n = values.size
                        if (n < 2) return
                        val stepX = w / (n - 1).toFloat()
                        val fillPath = Path().apply {
                            moveTo(0f, h)
                            for (i in 0 until n) {
                                val x = i * stepX
                                val y = h - (values[i].coerceIn(0f, 1f) * (h - 3f))
                                lineTo(x, y)
                            }
                            lineTo(w, h)
                            close()
                        }
                        val linePath = Path().apply {
                            for (i in 0 until n) {
                                val x = i * stepX
                                val y = h - (values[i].coerceIn(0f, 1f) * (h - 3f))
                                if (i == 0) moveTo(x, y) else lineTo(x, y)
                            }
                        }
                        drawPath(fillPath, color = fillColor)
                        drawPath(linePath, color = strokeColor, style = Stroke(width = 1.4f))
                    }

                    drawChannel(histogram.r, Color(0xFFFF4B6E).copy(alpha = 0.22f), Color(0xFFFF4B6E).copy(alpha = 0.75f))
                    drawChannel(histogram.g, Color(0xFF2EE88A).copy(alpha = 0.20f), Color(0xFF2EE88A).copy(alpha = 0.75f))
                    drawChannel(histogram.b, Color(0xFF4BA6FF).copy(alpha = 0.22f), Color(0xFF4BA6FF).copy(alpha = 0.80f))
                    drawChannel(histogram.luma, Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.85f))
                }
            }
        }
    }
}

@Composable
private fun FxCompactChip(
    label: String,
    icon: ImageVector,
    tint: Color,
    selected: Boolean,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val activeTint = when {
        !enabled -> TextSecondary.copy(alpha = 0.35f)
        selected -> tint
        else -> TextSecondary
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = when {
            !enabled -> StudioSurfaceHigh.copy(alpha = 0.35f)
            selected -> tint.copy(alpha = 0.2f)
            else -> Color.White.copy(alpha = 0.04f)
        },
        border = BorderStroke(
            width = 0.9.dp,
            color = when {
                !enabled -> StudioOutlineSubtle.copy(alpha = 0.25f)
                selected -> tint.copy(alpha = 0.85f)
                else -> StudioOutlineSubtle
            },
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(icon, contentDescription = label, tint = activeTint, modifier = Modifier.size(13.dp))
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = activeTint,
                maxLines = 1,
            )
        }
    }
}
