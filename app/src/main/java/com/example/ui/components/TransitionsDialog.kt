package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.TransitionPreset
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun TransitionsDialog(
    frameCount: Int,
    currentFrameIndex: Int,
    onApply: (
        preset: TransitionPreset,
        startFrame: Int,
        durationFrames: Int,
        colorArgb: Long,
        intensity: Float,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val maxIdx = (frameCount - 1).coerceAtLeast(0)
    var preset by remember { mutableStateOf(TransitionPreset.FADE_IN) }
    var startFrame by remember { mutableIntStateOf(currentFrameIndex.coerceIn(0, maxIdx)) }
    var durationFrames by remember { mutableIntStateOf(6.coerceAtMost(frameCount.coerceAtLeast(2))) }
    var colorArgb by remember { mutableLongStateOf(0xFF0A0A10L) }
    var intensity by remember { mutableFloatStateOf(0.7f) }

    val colorOptions = listOf(0xFF0A0A10L, 0xFFFFFFFFL, 0xFFFF1F71L, 0xFF1D1030L)
    var showColorPicker by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .studioDialogWidth(maxWidth = 540.dp, horizontalPadding = 16.dp)
                .testTag("transitions_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.MovieFilter, contentDescription = null, tint = BrandPink, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Transitions & Camera Shake", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text("One-tap fades, iris, wipe, glitch & hit shake", color = TextSecondary, fontSize = 12.sp)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                // Preset strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TransitionPreset.entries.forEach { item ->
                        val selected = item == preset
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) BrandPink.copy(alpha = 0.22f) else StudioSurfaceHigh)
                                .clickable { preset = item }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("transition_preset_${item.name}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = item.label,
                                color = if (selected) BrandPink else TextPrimary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 12.5.sp,
                            )
                        }
                    }
                }

                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Start Frame", color = TextSecondary, fontSize = 12.sp)
                        Text("F${startFrame + 1}", color = TextPrimary, fontFamily = MonoFontFamily, fontSize = 12.sp)
                    }
                    Slider(
                        value = startFrame.toFloat(),
                        onValueChange = { startFrame = it.toInt().coerceIn(0, maxIdx) },
                        valueRange = 0f..maxIdx.toFloat().coerceAtLeast(1f),
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                    )
                }

                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Duration", color = TextSecondary, fontSize = 12.sp)
                        Text("$durationFrames frames", color = TextPrimary, fontFamily = MonoFontFamily, fontSize = 12.sp)
                    }
                    Slider(
                        value = durationFrames.toFloat(),
                        onValueChange = { durationFrames = it.toInt().coerceIn(2, 24) },
                        valueRange = 2f..20f,
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                    )
                }

                if (preset == TransitionPreset.IMPACT_SHAKE) {
                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Shake Strength", color = TextSecondary, fontSize = 12.sp)
                            Text("${(intensity * 100).toInt()}%", color = TextPrimary, fontFamily = MonoFontFamily, fontSize = 12.sp)
                        }
                        Slider(
                            value = intensity,
                            onValueChange = { intensity = it },
                            valueRange = 0.25f..1.0f,
                            colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                        )
                    }
                } else if (preset != TransitionPreset.FLASH_WHITE && preset != TransitionPreset.GLITCH_BARS) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Matte Color", color = TextSecondary, fontSize = 12.sp)
                        CustomColorPickerSwatchButton(
                            currentColorArgb = colorArgb,
                            onClick = { showColorPicker = true },
                            testTag = "transition_custom_color_picker_btn",
                            contentDescription = "Pick custom transition color",
                        )
                        colorOptions.forEach { argb ->
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .clickable { colorArgb = argb },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (argb == colorArgb) {
                                    Box(Modifier.size(9.dp).clip(CircleShape).background(BrandPink))
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = { onApply(preset, startFrame, durationFrames, colorArgb, intensity) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("transition_apply_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    val label = if (preset == TransitionPreset.IMPACT_SHAKE) "Bake Camera Hit Shake" else "Insert ${preset.label} Layer"
                    Text(label, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    if (showColorPicker) {
        ColorPickerDialog(
            initialColorArgb = colorArgb,
            savedPalette = colorOptions,
            onDismiss = { showColorPicker = false },
            onColorSelected = { colorArgb = it },
            onSaveToPalette = {},
            onRemoveFromPalette = {},
        )
    }
}
