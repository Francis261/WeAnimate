package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.Close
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
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun StrokeCleanupDialog(
    activeLayerName: String,
    currentFrameIndex: Int,
    onApply: (
        entireLayer: Boolean,
        smoothPasses: Int,
        simplifyTolerance: Float,
        widthMultiplier: Float,
        taperOverride: Boolean?,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    var entireLayer by remember { mutableStateOf(false) }
    var smoothPasses by remember { mutableIntStateOf(2) }
    var simplifyTolerance by remember { mutableFloatStateOf(0.008f) }
    var widthMultiplier by remember { mutableFloatStateOf(1.0f) }
    var taperChoice by remember { mutableIntStateOf(0) } // 0 = Keep, 1 = On, 2 = Off

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .studioDialogWidth(maxWidth = 520.dp, horizontalPadding = 16.dp)
                .testTag("stroke_cleanup_dialog"),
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
                        Icon(Icons.Rounded.AutoFixNormal, contentDescription = null, tint = BrandPink, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Stroke Cleanup & Weight", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text("Layer: $activeLayerName", color = TextSecondary, fontSize = 12.sp)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                // Scope toggle
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(false to "Current Frame (F${currentFrameIndex + 1})", true to "Whole Layer").forEach { (all, label) ->
                        val selected = entireLayer == all
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) BrandPink.copy(alpha = 0.22f) else StudioSurfaceHigh)
                                .clickable { entireLayer = all }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                color = if (selected) BrandPink else TextPrimary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 12.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }

                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Smooth Wobble", color = TextSecondary, fontSize = 12.sp)
                        Text(if (smoothPasses == 0) "Off" else "$smoothPasses pass", color = TextPrimary, fontFamily = MonoFontFamily, fontSize = 12.sp)
                    }
                    Slider(
                        value = smoothPasses.toFloat(),
                        onValueChange = { smoothPasses = it.toInt() },
                        valueRange = 0f..5f,
                        steps = 4,
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                    )
                }

                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Simplify Points", color = TextSecondary, fontSize = 12.sp)
                        Text(if (simplifyTolerance <= 0.001f) "Off" else "${(simplifyTolerance * 1000).toInt()}", color = TextPrimary, fontFamily = MonoFontFamily, fontSize = 12.sp)
                    }
                    Slider(
                        value = simplifyTolerance,
                        onValueChange = { simplifyTolerance = it },
                        valueRange = 0f..0.025f,
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                    )
                }

                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Line Weight Scale", color = TextSecondary, fontSize = 12.sp)
                        Text("${"%.2f".format(widthMultiplier)}×", color = TextPrimary, fontFamily = MonoFontFamily, fontSize = 12.sp)
                    }
                    Slider(
                        value = widthMultiplier,
                        onValueChange = { widthMultiplier = it },
                        valueRange = 0.5f..2.0f,
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Tapered Ends", color = TextSecondary, fontSize = 12.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "Keep", 1 to "Force On", 2 to "Uniform").forEach { (id, label) ->
                            val selected = taperChoice == id
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) BrandPink.copy(alpha = 0.22f) else StudioSurfaceHigh)
                                    .clickable { taperChoice = id }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(label, color = if (selected) BrandPink else TextPrimary, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        val taperOverride = when (taperChoice) {
                            1 -> true
                            2 -> false
                            else -> null
                        }
                        onApply(
                            entireLayer,
                            smoothPasses,
                            if (simplifyTolerance <= 0.001f) 0f else simplifyTolerance,
                            widthMultiplier,
                            taperOverride,
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("stroke_cleanup_apply_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Clean & Polish Strokes", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
