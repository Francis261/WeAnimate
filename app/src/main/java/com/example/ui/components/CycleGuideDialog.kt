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
import androidx.compose.material.icons.rounded.DirectionsRun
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.CyclePreset
import com.example.data.model.LayerData
import com.example.data.model.ProjectData
import com.example.engine.CycleGuideEngine
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

@Composable
fun CycleGuideDialog(
    frameCount: Int,
    onBakeGuide: (preset: CyclePreset, stride: Float, bounce: Float, colorArgb: Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var preset by remember { mutableStateOf(CyclePreset.WALK) }
    var stride by remember { mutableFloatStateOf(0.85f) }
    var bounce by remember { mutableFloatStateOf(0.75f) }
    var colorArgb by remember { mutableLongStateOf(0xFF00D4FFL) }
    var previewIdx by remember { mutableIntStateOf(0) }

    val previewFrames = remember(preset, stride, bounce, colorArgb, frameCount) {
        CycleGuideEngine.generateCycleFrames(
            preset = preset,
            frameCount = frameCount.coerceIn(6, 12),
            stride = stride,
            bounce = bounce,
            colorArgb = colorArgb,
        )
    }

    LaunchedEffect(previewFrames.size) {
        while (true) {
            delay(100L)
            previewIdx = (previewIdx + 1) % previewFrames.size.coerceAtLeast(1)
        }
    }

    val previewProject = remember(previewFrames) {
        ProjectData(
            title = "Preview",
            frameCount = previewFrames.size,
            backgroundColorArgb = 0xFF14141EL,
            showGrid = false,
            layers = listOf(LayerData(name = "Guide", frames = previewFrames)),
        )
    }

    val swatches = listOf(0xFF00D4FFL, 0xFFFF1F71L, 0xFFFFD166L, 0xFF4ADE80L)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .studioDialogWidth(maxWidth = 540.dp, horizontalPadding = 16.dp)
                .testTag("cycle_guide_dialog"),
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
                        Icon(Icons.Rounded.DirectionsRun, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Cycle Guide Generator", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text("Editable mannequin layer under your ink", color = TextSecondary, fontSize = 12.sp)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                // Live animated stick-figure preview
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, StudioOutline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp),
                ) {
                    FrameThumbnailCanvas(
                        project = previewProject,
                        layerIndex = 0,
                        frameIndex = previewIdx.coerceIn(0, (previewProject.frameCount - 1).coerceAtLeast(0)),
                        revision = previewIdx,
                    )
                }

                // Preset row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CyclePreset.entries.forEach { item ->
                        val selected = item == preset
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) BrandPink.copy(alpha = 0.22f) else StudioSurfaceHigh)
                                .clickable { preset = item }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("cycle_preset_${item.name}"),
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
                        Text("Stride", color = TextSecondary, fontSize = 12.sp)
                        Text("${(stride * 100).toInt()}%", color = TextPrimary, fontFamily = MonoFontFamily, fontSize = 12.sp)
                    }
                    Slider(
                        value = stride,
                        onValueChange = { stride = it },
                        valueRange = 0.4f..1.3f,
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                    )
                }

                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Bounce", color = TextSecondary, fontSize = 12.sp)
                        Text("${(bounce * 100).toInt()}%", color = TextPrimary, fontFamily = MonoFontFamily, fontSize = 12.sp)
                    }
                    Slider(
                        value = bounce,
                        onValueChange = { bounce = it },
                        valueRange = 0.2f..1.4f,
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Guide Color", color = TextSecondary, fontSize = 12.sp)
                    swatches.forEach { argb ->
                        val selected = argb == colorArgb
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .clickable { colorArgb = argb }
                                .padding(2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color.White),
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = { onBakeGuide(preset, stride, bounce, colorArgb) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("cycle_bake_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Insert ${preset.label} Guide Layer", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
