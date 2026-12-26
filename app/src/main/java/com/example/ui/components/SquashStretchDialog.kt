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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.model.SquashStretchPreset
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SquashStretchDialog(
    frameCount: Int,
    currentFrameIndex: Int,
    activeLayerName: String,
    onApply: (preset: SquashStretchPreset, startFrame: Int, endFrame: Int, intensity: Float, directionDeg: Float) -> Unit,
    onResetRange: (startFrame: Int, endFrame: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val maxIdx = (frameCount - 1).coerceAtLeast(0)
    var preset by remember { mutableStateOf(SquashStretchPreset.BOUNCE_SQUASH) }
    var startFrame by remember { mutableIntStateOf(currentFrameIndex.coerceIn(0, maxIdx)) }
    var endFrame by remember { mutableIntStateOf((currentFrameIndex + 4).coerceIn(startFrame, maxIdx)) }
    var intensity by remember { mutableFloatStateOf(0.7f) }
    var directionDeg by remember { mutableFloatStateOf(180f) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .studioDialogWidth(maxWidth = 540.dp, horizontalPadding = 16.dp)
                .testTag("squash_stretch_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = BrandPink, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("Squash, Stretch & Smear", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text("Layer: $activeLayerName", color = TextSecondary, fontSize = 12.sp)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                // Preset selector chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SquashStretchPreset.entries.forEach { item ->
                        val selected = item == preset
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) BrandPink.copy(alpha = 0.22f) else StudioSurfaceHigh)
                                .clickable { preset = item }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("squash_preset_${item.name}"),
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

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioSurfaceHigh,
                ) {
                    Text(
                        text = preset.description,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        color = TextSecondary,
                        fontSize = 12.sp,
                    )
                }

                // Range selectors
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Start Frame", color = TextSecondary, fontSize = 12.sp)
                        Text("F${startFrame + 1}", color = TextPrimary, fontFamily = MonoFontFamily, fontSize = 12.sp)
                    }
                    Slider(
                        value = startFrame.toFloat(),
                        onValueChange = {
                            val next = it.toInt().coerceIn(0, maxIdx)
                            startFrame = next
                            if (endFrame < next) endFrame = next
                        },
                        valueRange = 0f..maxIdx.toFloat().coerceAtLeast(1f),
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                    )
                }

                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("End Frame", color = TextSecondary, fontSize = 12.sp)
                        Text("F${endFrame + 1}", color = TextPrimary, fontFamily = MonoFontFamily, fontSize = 12.sp)
                    }
                    Slider(
                        value = endFrame.toFloat(),
                        onValueChange = { endFrame = it.toInt().coerceIn(startFrame, maxIdx) },
                        valueRange = 0f..maxIdx.toFloat().coerceAtLeast(1f),
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                    )
                }

                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Intensity", color = TextSecondary, fontSize = 12.sp)
                        Text("${(intensity * 100).toInt()}%", color = TextPrimary, fontFamily = MonoFontFamily, fontSize = 12.sp)
                    }
                    Slider(
                        value = intensity,
                        onValueChange = { intensity = it },
                        valueRange = 0.15f..1.0f,
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                    )
                }

                if (preset == SquashStretchPreset.SPEED_SMEAR) {
                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Trail Direction", color = TextSecondary, fontSize = 12.sp)
                            Text("${directionDeg.toInt()}°", color = TextPrimary, fontFamily = MonoFontFamily, fontSize = 12.sp)
                        }
                        Slider(
                            value = directionDeg,
                            onValueChange = { directionDeg = it },
                            valueRange = 0f..360f,
                            colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { onResetRange(startFrame, endFrame) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("squash_reset_btn"),
                        border = BorderStroke(1.dp, StudioOutline),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp), tint = TextSecondary)
                        Spacer(Modifier.width(6.dp))
                        Text("Reset", color = TextPrimary, style = MaterialTheme.typography.labelLarge)
                    }
                    Button(
                        onClick = { onApply(preset, startFrame, endFrame, intensity, directionDeg) },
                        modifier = Modifier
                            .weight(1.4f)
                            .height(48.dp)
                            .testTag("squash_apply_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("Apply FX", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
