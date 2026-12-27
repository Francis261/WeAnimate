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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.ActionBurstPreset
import com.example.data.model.ShapeKind
import com.example.engine.ActionBurstEngine
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextSecondary
import kotlin.math.abs
import kotlin.math.roundToInt

private val BurstColors = listOf(0xFF16161DL, 0xFFFF1F71L, 0xFF00D4FFL, 0xFFFFD166L, 0xFFFFFFFFL)

@Composable
fun ActionBurstDialog(
    currentFrameIndex: Int,
    onBakeBurst: (preset: ActionBurstPreset, frames: Int, intensity: Float, colorArgb: Long, accentArgb: Long) -> Unit,
    savedPalette: List<Long> = emptyList(),
    onSaveToPalette: (Long) -> Unit = {},
    onRemoveFromPalette: (Long) -> Unit = {},
    onDismiss: () -> Unit,
) {
    var preset by remember { mutableStateOf(ActionBurstPreset.RADIAL_SPEED) }
    var burstFrames by remember { mutableIntStateOf(3) }
    var intensity by remember { mutableFloatStateOf(0.75f) }
    var mainColor by remember { mutableLongStateOf(0xFF16161DL) }
    var showColorPicker by remember { mutableStateOf(false) }
    val accentColor = if (mainColor == 0xFFFFFFFFL) 0xFFFF1F71L else 0xFFFFFFFFL

    val previewFrame = remember(preset, intensity, mainColor) {
        ActionBurstEngine.generateBurstFrames(
            preset = preset,
            frameCount = 1,
            intensity = intensity,
            colorArgb = mainColor,
            accentColorArgb = accentColor,
            seed = 42,
        ).first()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .studioDialogWidth(maxWidth = 540.dp, horizontalPadding = 16.dp)
                .testTag("action_burst_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Bolt, contentDescription = null, tint = Color(0xFFFFD166))
                        Column {
                            Text("Action Burst & Impact FX", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("Starts at Frame F${currentFrameIndex + 1} on a new FX layer", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ActionBurstPreset.entries.forEach { p ->
                        FilterChip(
                            selected = preset == p,
                            onClick = { preset = p },
                            label = { Text(p.label, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BrandPink.copy(alpha = 0.22f),
                                selectedLabelColor = BrandPink,
                            ),
                            modifier = Modifier.testTag("burst_preset_${p.name.lowercase()}"),
                        )
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth().height(136.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFECE9EE),
                    border = BorderStroke(1.dp, StudioOutline),
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        previewFrame.elements.forEach { el ->
                            val col = Color(el.colorArgb).copy(alpha = el.opacity.coerceIn(0.2f, 1f))
                            when {
                                el.shapeKind == ShapeKind.RECT && el.points.size >= 2 -> {
                                    val p0 = el.points[0]; val p1 = el.points[1]
                                    drawRect(col, Offset(p0.x * w, p0.y * h), Size(abs(p1.x - p0.x) * w, abs(p1.y - p0.y) * h))
                                }
                                el.shapeKind == ShapeKind.OVAL && el.points.size >= 2 -> {
                                    val p0 = el.points[0]; val p1 = el.points[1]
                                    drawOval(col, Offset(minOf(p0.x, p1.x) * w, minOf(p0.y, p1.y) * h), Size(abs(p1.x - p0.x) * w, abs(p1.y - p0.y) * h))
                                }
                                el.points.size >= 2 -> {
                                    val path = Path()
                                    el.points.forEachIndexed { idx, pt ->
                                        if (idx == 0) path.moveTo(pt.x * w, pt.y * h) else path.lineTo(pt.x * w, pt.y * h)
                                    }
                                    drawPath(path, col, style = Stroke((el.strokeWidthNorm * minOf(w, h) * 0.9f).coerceAtLeast(2f), cap = StrokeCap.Round))
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Ink", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    CustomColorPickerSwatchButton(
                        currentColorArgb = mainColor,
                        onClick = { showColorPicker = true },
                        testTag = "burst_custom_color_picker_btn",
                        contentDescription = "Pick custom action burst color",
                    )
                    BurstColors.forEach { argb ->
                        val selected = mainColor == argb
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(if (selected) 28.dp else 22.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(if (selected) 2.5.dp else 1.dp, if (selected) BrandPink else StudioOutline, CircleShape)
                                .clickable { mainColor = argb },
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Intensity ${(intensity * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Slider(value = intensity, onValueChange = { intensity = it }, valueRange = 0.25f..1f, colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Length $burstFrames frame(s)", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = OnionPrevBlue)
                        Slider(value = burstFrames.toFloat(), onValueChange = { burstFrames = it.roundToInt().coerceIn(1, 6) }, valueRange = 1f..6f, colors = SliderDefaults.colors(thumbColor = OnionPrevBlue, activeTrackColor = OnionPrevBlue))
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = StudioSurfaceHigh, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) { Text("Cancel") }
                    Button(
                        onClick = { onBakeBurst(preset, burstFrames, intensity, mainColor, accentColor) },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1.4f).testTag("bake_burst_button"),
                    ) { Text("Bake Burst", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
    if (showColorPicker) {
        ColorPickerDialog(
            initialColorArgb = mainColor,
            savedPalette = savedPalette,
            onDismiss = { showColorPicker = false },
            onColorSelected = { mainColor = it },
            onSaveToPalette = onSaveToPalette,
            onRemoveFromPalette = onRemoveFromPalette,
        )
    }
}
