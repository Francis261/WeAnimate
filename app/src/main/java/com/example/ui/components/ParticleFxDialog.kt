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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.ParticlePreset
import com.example.data.model.ShapeKind
import com.example.engine.ParticleFxEngine
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

private val FxColorOptions = listOf(
    0xFF7FD8FFL,
    0xFFFFFFFFL,
    0xFFFFE066L,
    0xFFFF6B35L,
    0xFFFF1F71L,
    0xFF06D6A0L,
    0xFFA855F7L,
    0xFFD6CCC2L,
)

@Composable
fun ParticleFxDialog(
    frameCount: Int,
    fps: Int,
    onBake: (
        preset: ParticlePreset,
        density: Int,
        wind: Float,
        speed: Float,
        startFrame: Int,
        endFrame: Int,
        primaryColorArgb: Long,
        secondaryColorArgb: Long,
    ) -> Unit,
    savedPalette: List<Long> = emptyList(),
    onSaveToPalette: (Long) -> Unit = {},
    onRemoveFromPalette: (Long) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val maxIdx = (frameCount - 1).coerceAtLeast(1)
    var preset by remember { mutableStateOf(ParticlePreset.SPARKLES) }
    var density by remember { mutableIntStateOf(24) }
    var wind by remember { mutableFloatStateOf(0.25f) }
    var speed by remember { mutableFloatStateOf(1.0f) }
    var startFrame by remember { mutableIntStateOf(0) }
    var endFrame by remember { mutableIntStateOf(maxIdx) }
    var primaryColor by remember { mutableLongStateOf(preset.defaultColorArgb) }
    var showColorPicker by remember { mutableStateOf(false) }
    var previewIdx by remember { mutableIntStateOf(0) }

    val previewFrames = remember(preset, density, wind, speed, primaryColor) {
        ParticleFxEngine.generateParticleFrames(
            preset = preset,
            frameCount = 12,
            density = density,
            wind = wind,
            speed = speed,
            primaryColorArgb = primaryColor,
            secondaryColorArgb = preset.defaultSecondaryArgb,
            seed = 77,
        )
    }

    LaunchedEffect(fps) {
        val delayMs = (1000L / fps.coerceIn(6, 24)).coerceAtLeast(45L)
        while (true) {
            delay(delayMs)
            previewIdx = (previewIdx + 1) % 12
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .studioDialogWidth(maxWidth = 560.dp, horizontalPadding = 16.dp)
                .testTag("particle_fx_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = BrandPink)
                        Column {
                            Text("Particle & Weather FX", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("Bake animated atmosphere onto a new FX layer", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                // Preset chips
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ParticlePreset.entries.forEach { p ->
                        FilterChip(
                            selected = preset == p,
                            onClick = {
                                preset = p
                                primaryColor = p.defaultColorArgb
                            },
                            label = { Text(p.label, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BrandPink.copy(alpha = 0.22f),
                                selectedLabelColor = BrandPink,
                            ),
                            modifier = Modifier.testTag("fx_preset_${p.name.lowercase()}"),
                        )
                    }
                }

                // Live animated preview box
                Surface(
                    modifier = Modifier.fillMaxWidth().height(132.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF13131E),
                    border = BorderStroke(1.dp, StudioOutline),
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val frame = previewFrames.getOrNull(previewIdx) ?: return@Canvas
                        frame.elements.forEach { el ->
                            val col = Color(el.colorArgb).copy(alpha = el.opacity.coerceIn(0.15f, 1f))
                            if (el.shapeKind == ShapeKind.OVAL && el.points.size >= 2) {
                                val p0 = el.points[0]
                                val p1 = el.points[1]
                                drawOval(
                                    color = col,
                                    topLeft = Offset(minOf(p0.x, p1.x) * w, minOf(p0.y, p1.y) * h),
                                    size = Size((abs(p1.x - p0.x) * w).coerceAtLeast(3f), (abs(p1.y - p0.y) * h).coerceAtLeast(3f)),
                                )
                            } else if (el.points.size >= 2) {
                                drawLine(
                                    color = col,
                                    start = Offset(el.points[0].x * w, el.points[0].y * h),
                                    end = Offset(el.points[1].x * w, el.points[1].y * h),
                                    strokeWidth = (el.strokeWidthNorm * minOf(w, h) * 1.4f).coerceAtLeast(2f),
                                    cap = StrokeCap.Round,
                                )
                            }
                        }
                    }
                }

                // Color tint row
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Tint", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    CustomColorPickerSwatchButton(
                        currentColorArgb = primaryColor,
                        onClick = { showColorPicker = true },
                        testTag = "particle_custom_color_picker_btn",
                        contentDescription = "Pick custom particle tint color",
                    )
                    FxColorOptions.forEach { argb ->
                        val selected = primaryColor == argb
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(if (selected) 28.dp else 22.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(if (selected) 2.5.dp else 1.dp, if (selected) Color.White else StudioOutline, CircleShape)
                                .clickable { primaryColor = argb },
                        )
                    }
                }

                // Sliders
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Density $density", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Slider(
                            value = density.toFloat(),
                            onValueChange = { density = it.roundToInt() },
                            valueRange = 8f..56f,
                            colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Speed ${"%.1f".format(speed)}x", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Slider(
                            value = speed,
                            onValueChange = { speed = it },
                            valueRange = 0.4f..2.2f,
                            colors = SliderDefaults.colors(thumbColor = OnionPrevBlue, activeTrackColor = OnionPrevBlue),
                        )
                    }
                }

                Column {
                    Text("Wind Drift ${(wind * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Slider(
                        value = wind,
                        onValueChange = { wind = it },
                        valueRange = -0.8f..0.8f,
                        colors = SliderDefaults.colors(thumbColor = OnionPrevBlue, activeTrackColor = OnionPrevBlue),
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Frame Range", style = MaterialTheme.typography.labelSmall, color = Color.White)
                    Text(
                        text = "F${startFrame + 1} → F${endFrame + 1}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = BrandPink,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Slider(
                        value = startFrame.toFloat(),
                        onValueChange = {
                            startFrame = it.roundToInt().coerceIn(0, endFrame)
                        },
                        valueRange = 0f..maxIdx.toFloat(),
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                        modifier = Modifier.weight(1f),
                    )
                    Slider(
                        value = endFrame.toFloat(),
                        onValueChange = {
                            endFrame = it.roundToInt().coerceIn(startFrame, maxIdx)
                        },
                        valueRange = 0f..maxIdx.toFloat(),
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = StudioSurfaceHigh, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) { Text("Cancel") }
                    Button(
                        onClick = {
                            onBake(preset, density, wind, speed, startFrame, endFrame, primaryColor, preset.defaultSecondaryArgb)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1.4f).testTag("bake_particles_button"),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Bake FX Layer", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
    if (showColorPicker) {
        ColorPickerDialog(
            initialColorArgb = primaryColor,
            savedPalette = savedPalette,
            onDismiss = { showColorPicker = false },
            onColorSelected = { primaryColor = it },
            onSaveToPalette = onSaveToPalette,
            onRemoveFromPalette = onRemoveFromPalette,
        )
    }
}
