package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Videocam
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.MotionPathPreset
import com.example.engine.MotionPathEngine
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun MotionPathDialog(
    frameCount: Int,
    currentFrameIndex: Int,
    onApply: (
        preset: MotionPathPreset,
        startFrame: Int,
        endFrame: Int,
        easeIn: Float,
        easeOut: Float,
        applyToCamera: Boolean,
        rotateAlongPath: Boolean,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val maxIdx = (frameCount - 1).coerceAtLeast(1)
    var selectedPreset by remember { mutableStateOf(MotionPathPreset.ARC_JUMP) }
    var startFrame by remember { mutableIntStateOf(currentFrameIndex.coerceIn(0, (maxIdx - 1).coerceAtLeast(0))) }
    var endFrame by remember { mutableIntStateOf((currentFrameIndex + 7).coerceIn(startFrame + 1, maxIdx)) }
    var easeIn by remember { mutableFloatStateOf(0.35f) }
    var easeOut by remember { mutableFloatStateOf(0.35f) }
    var applyToCamera by remember { mutableStateOf(false) }
    var rotateAlongPath by remember { mutableStateOf(true) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .studioDialogWidth(maxWidth = 580.dp, horizontalPadding = 16.dp)
                .testTag("motion_path_dialog"),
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.AutoGraph, contentDescription = null, tint = BrandPink)
                        Column {
                            Text(
                                text = "Motion Paths & Speed Graph",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                            Text(
                                text = "Bake smooth trajectories with custom easing",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                // Target toggle: Selected Strokes vs Camera Path
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(StudioSurfaceHigh)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TargetModeTab(
                        label = "Layer Strokes",
                        selected = !applyToCamera,
                        onClick = { applyToCamera = false },
                        modifier = Modifier.weight(1f).testTag("motion_target_strokes"),
                    )
                    TargetModeTab(
                        label = "Camera Path",
                        selected = applyToCamera,
                        icon = Icons.Rounded.Videocam,
                        onClick = { applyToCamera = true },
                        modifier = Modifier.weight(1f).testTag("motion_target_camera"),
                    )
                }

                // Preset selector chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MotionPathPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = selectedPreset == preset,
                            onClick = { selectedPreset = preset },
                            label = { Text(preset.label, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BrandPink.copy(alpha = 0.22f),
                                selectedLabelColor = BrandPink,
                            ),
                            modifier = Modifier.testTag("motion_preset_${preset.name.lowercase()}"),
                        )
                    }
                }

                // Side-by-side Trajectory & Speed Curve previews
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PreviewCard(
                        title = "Trajectory",
                        modifier = Modifier.weight(1f),
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                            val w = size.width
                            val h = size.height
                            // Crosshair guides
                            drawLine(
                                color = StudioOutline,
                                start = Offset(0f, h / 2f),
                                end = Offset(w, h / 2f),
                                strokeWidth = 1f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                            )
                            drawLine(
                                color = StudioOutline,
                                start = Offset(w / 2f, 0f),
                                end = Offset(w / 2f, h),
                                strokeWidth = 1f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                            )

                            val path = Path()
                            val steps = 28
                            for (i in 0..steps) {
                                val t = i.toFloat() / steps.toFloat()
                                val eased = MotionPathEngine.evaluateSpeedCurve(t, easeIn, easeOut)
                                val off = MotionPathEngine.evaluateOffsetForPreset(selectedPreset, eased)
                                val px = w * (0.5f + off.x * 1.45f)
                                val py = h * (0.62f + off.y * 1.45f)
                                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                            }
                            drawPath(path, color = BrandPink, style = Stroke(width = 4f, cap = StrokeCap.Round))

                            // Keyframe spacing dots to visualize ease timing
                            val dotCount = 8
                            for (i in 0..dotCount) {
                                val t = i.toFloat() / dotCount.toFloat()
                                val eased = MotionPathEngine.evaluateSpeedCurve(t, easeIn, easeOut)
                                val off = MotionPathEngine.evaluateOffsetForPreset(selectedPreset, eased)
                                val px = w * (0.5f + off.x * 1.45f)
                                val py = h * (0.62f + off.y * 1.45f)
                                val isEnd = i == 0 || i == dotCount
                                drawCircle(
                                    color = if (isEnd) Color.White else OnionPrevBlue,
                                    radius = if (isEnd) 6f else 3.5f,
                                    center = Offset(px, py),
                                )
                            }
                        }
                    }

                    PreviewCard(
                        title = "Speed Graph",
                        modifier = Modifier.weight(1f),
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                            val w = size.width
                            val h = size.height
                            // Linear reference diagonal
                            drawLine(
                                color = StudioOutline,
                                start = Offset(0f, h),
                                end = Offset(w, 0f),
                                strokeWidth = 1.5f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                            )
                            val samples = MotionPathEngine.sampleCurve(easeIn, easeOut, 28)
                            val curvePath = Path()
                            samples.forEachIndexed { idx, (tx, ty) ->
                                val px = tx * w
                                val py = h - ty * h
                                if (idx == 0) curvePath.moveTo(px, py) else curvePath.lineTo(px, py)
                            }
                            drawPath(curvePath, color = OnionPrevBlue, style = Stroke(width = 4f, cap = StrokeCap.Round))
                            drawCircle(Color.White, radius = 5f, center = Offset(0f, h))
                            drawCircle(BrandPink, radius = 5f, center = Offset(w, 0f))
                        }
                    }
                }

                // Frame range sliders
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Frame Range",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "F${startFrame + 1} → F${endFrame + 1} (${endFrame - startFrame + 1}f)",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = BrandPink,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Start F${startFrame + 1}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Slider(
                                value = startFrame.toFloat(),
                                onValueChange = {
                                    val next = it.roundToInt().coerceIn(0, (maxIdx - 1).coerceAtLeast(0))
                                    startFrame = next
                                    if (endFrame <= next) endFrame = (next + 1).coerceAtMost(maxIdx)
                                },
                                valueRange = 0f..(maxIdx - 1).coerceAtLeast(1).toFloat(),
                                colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("End F${endFrame + 1}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Slider(
                                value = endFrame.toFloat(),
                                onValueChange = {
                                    endFrame = it.roundToInt().coerceIn((startFrame + 1).coerceAtMost(maxIdx), maxIdx)
                                },
                                valueRange = 1f..maxIdx.toFloat(),
                                colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                            )
                        }
                    }
                }

                // Ease sliders
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Ease In ${(easeIn * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Slider(
                            value = easeIn,
                            onValueChange = { easeIn = it },
                            valueRange = 0f..1f,
                            colors = SliderDefaults.colors(thumbColor = OnionPrevBlue, activeTrackColor = OnionPrevBlue),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Ease Out ${(easeOut * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Slider(
                            value = easeOut,
                            onValueChange = { easeOut = it },
                            valueRange = 0f..1f,
                            colors = SliderDefaults.colors(thumbColor = OnionPrevBlue, activeTrackColor = OnionPrevBlue),
                        )
                    }
                }

                if (!applyToCamera) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text("Tilt Along Path", style = MaterialTheme.typography.bodySmall, color = Color.White, fontWeight = FontWeight.Medium)
                            Text("Adds subtle squash-and-follow rotation", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        Switch(
                            checked = rotateAlongPath,
                            onCheckedChange = { rotateAlongPath = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = BrandPink),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = StudioSurfaceHigh, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            onApply(
                                selectedPreset,
                                startFrame,
                                endFrame,
                                easeIn,
                                easeOut,
                                applyToCamera,
                                rotateAlongPath,
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1.4f).testTag("apply_motion_path_button"),
                    ) {
                        Text(if (applyToCamera) "Apply Camera Path" else "Bake Motion Path", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun TargetModeTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) BrandPink.copy(alpha = 0.22f) else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, BrandPink.copy(alpha = 0.6f)) else null,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 8.dp),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = if (selected) BrandPink else TextSecondary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) BrandPink else TextSecondary,
            )
        }
    }
}

@Composable
private fun PreviewCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.height(126.dp),
        shape = RoundedCornerShape(14.dp),
        color = StudioSurfaceHigh,
        border = BorderStroke(1.dp, StudioOutline),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = TextSecondary,
                modifier = Modifier.padding(start = 10.dp, top = 6.dp),
            )
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                content()
            }
        }
    }
}
