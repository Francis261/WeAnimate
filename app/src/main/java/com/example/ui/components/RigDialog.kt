package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Timeline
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.LayerData
import com.example.data.model.LayerRigConfig
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun RigAndParallaxDialog(
    layer: LayerData,
    frameCount: Int,
    currentFrameIndex: Int,
    onUpdateParallax: (Float) -> Unit,
    onUpdateRigOverlay: (LayerRigConfig) -> Unit,
    onBakeSwing: (rig: LayerRigConfig, startFrame: Int, endFrame: Int, easeInOut: Boolean, pingPong: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val maxIdx = (frameCount - 1).coerceAtLeast(1)
    var pivotX by remember { mutableFloatStateOf(layer.rigConfig.pivotX) }
    var pivotY by remember { mutableFloatStateOf(layer.rigConfig.pivotY) }
    var jointX by remember { mutableFloatStateOf(layer.rigConfig.jointX) }
    var jointY by remember { mutableFloatStateOf(layer.rigConfig.jointY) }
    var swingStart by remember { mutableFloatStateOf(layer.rigConfig.swingStartDeg) }
    var swingEnd by remember { mutableFloatStateOf(layer.rigConfig.swingEndDeg) }
    var pinModePivot by remember { mutableStateOf(true) }
    var startFrame by remember { mutableIntStateOf(currentFrameIndex.coerceIn(0, (maxIdx - 1).coerceAtLeast(0))) }
    var endFrame by remember { mutableIntStateOf((currentFrameIndex + 7).coerceIn(startFrame + 1, maxIdx)) }
    var easeInOut by remember { mutableStateOf(true) }
    var pingPong by remember { mutableStateOf(true) }
    var parallaxDepth by remember { mutableFloatStateOf(layer.parallaxDepth) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .studioDialogWidth(maxWidth = 580.dp, horizontalPadding = 16.dp)
                .testTag("rig_parallax_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Timeline, contentDescription = null, tint = BrandPink)
                        Column {
                            Text("2D Rig & Parallax · ${layer.name}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("Tap to place Pivot/Joint · bake smooth swings", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                // Parallax Depth section
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, StudioOutline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Parallax Camera Depth", style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = when {
                                    parallaxDepth < 0.85f -> "${"%.2f".format(parallaxDepth)}x (BG)"
                                    parallaxDepth > 1.15f -> "${"%.2f".format(parallaxDepth)}x (FG)"
                                    else -> "${"%.2f".format(parallaxDepth)}x (Mid)"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = OnionPrevBlue,
                            )
                        }
                        Slider(
                            value = parallaxDepth,
                            onValueChange = {
                                parallaxDepth = it
                                onUpdateParallax(it)
                            },
                            valueRange = 0.2f..1.8f,
                            colors = SliderDefaults.colors(thumbColor = OnionPrevBlue, activeTrackColor = OnionPrevBlue),
                            modifier = Modifier.testTag("parallax_depth_slider"),
                        )
                        Text(
                            text = "Lower values drift slowly like distant skies; higher values sweep faster in front of CineCam.",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }
                }

                // Interactive Pivot / Joint Pin Canvas
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = pinModePivot,
                        onClick = { pinModePivot = true },
                        label = { Text("Pin Pivot (Pink)") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BrandPink.copy(alpha = 0.22f), selectedLabelColor = BrandPink),
                    )
                    FilterChip(
                        selected = !pinModePivot,
                        onClick = { pinModePivot = false },
                        label = { Text("Pin Tip (Cyan)") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OnionPrevBlue.copy(alpha = 0.22f), selectedLabelColor = OnionPrevBlue),
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(142.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF151520))
                        .pointerInput(pinModePivot) {
                            detectTapGestures { offset ->
                                val nx = (offset.x / size.width.toFloat()).coerceIn(0.08f, 0.92f)
                                val ny = (offset.y / size.height.toFloat()).coerceIn(0.08f, 0.92f)
                                if (pinModePivot) {
                                    pivotX = nx; pivotY = ny
                                } else {
                                    jointX = nx; jointY = ny
                                }
                            }
                        },
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        drawLine(StudioOutline, Offset(0f, h / 2f), Offset(w, h / 2f), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                        drawLine(StudioOutline, Offset(w / 2f, 0f), Offset(w / 2f, h), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                        val p = Offset(pivotX * w, pivotY * h)
                        val j = Offset(jointX * w, jointY * h)
                        drawLine(Color(0xFFFFD166), p, j, strokeWidth = 6f, cap = StrokeCap.Round)
                        drawCircle(BrandPink, radius = 14f, center = p)
                        drawCircle(Color.White, radius = 14f, center = p, style = Stroke(2.5f))
                        drawCircle(OnionPrevBlue, radius = 10f, center = j)
                        drawCircle(Color.White, radius = 10f, center = j, style = Stroke(2f))
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Start ${swingStart.roundToInt()}°", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Slider(
                            value = swingStart,
                            onValueChange = { swingStart = it },
                            valueRange = -90f..90f,
                            colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("End ${swingEnd.roundToInt()}°", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Slider(
                            value = swingEnd,
                            onValueChange = { swingEnd = it },
                            valueRange = -90f..90f,
                            colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Frames F${startFrame + 1} → F${endFrame + 1}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = BrandPink)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Slider(
                        value = startFrame.toFloat(),
                        onValueChange = {
                            startFrame = it.roundToInt().coerceIn(0, (maxIdx - 1).coerceAtLeast(0))
                            if (endFrame <= startFrame) endFrame = (startFrame + 1).coerceAtMost(maxIdx)
                        },
                        valueRange = 0f..(maxIdx - 1).coerceAtLeast(1).toFloat(),
                        modifier = Modifier.weight(1f),
                    )
                    Slider(
                        value = endFrame.toFloat(),
                        onValueChange = { endFrame = it.roundToInt().coerceIn((startFrame + 1).coerceAtMost(maxIdx), maxIdx) },
                        valueRange = 1f..maxIdx.toFloat(),
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Smooth Ease", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        Switch(checked = easeInOut, onCheckedChange = { easeInOut = it }, colors = SwitchDefaults.colors(checkedTrackColor = BrandPink))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Ping-Pong", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        Switch(checked = pingPong, onCheckedChange = { pingPong = it }, colors = SwitchDefaults.colors(checkedTrackColor = OnionPrevBlue))
                    }
                }

                val currentRig = LayerRigConfig(
                    enabled = true,
                    pivotX = pivotX,
                    pivotY = pivotY,
                    jointX = jointX,
                    jointY = jointY,
                    swingStartDeg = swingStart,
                    swingEndDeg = swingEnd,
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            onUpdateRigOverlay(currentRig.copy(enabled = !layer.rigConfig.enabled))
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioSurfaceHigh, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) { Text(if (layer.rigConfig.enabled) "Hide Pin" else "Show Pin") }
                    Button(
                        onClick = { onBakeSwing(currentRig, startFrame, endFrame, easeInOut, pingPong) },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1.4f).testTag("bake_rig_button"),
                    ) { Text("Bake Swing", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
