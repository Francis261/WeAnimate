package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.model.ProjectData
import com.example.engine.LoopCheckerEngine
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun LoopCheckerDialog(
    project: ProjectData,
    onBridgeLoop: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val report = remember(project) { LoopCheckerEngine.evaluateLoopSeam(project) }
    var bridgeCount by remember { mutableIntStateOf(2) }
    val scoreColor = when {
        report.scorePercent >= 82 -> StudioSuccess
        report.scorePercent >= 62 -> Color(0xFFFFD166)
        else -> BrandPink
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .studioDialogWidth(maxWidth = 520.dp, horizontalPadding = 16.dp)
                .testTag("loop_checker_dialog"),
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
                        Icon(Icons.Rounded.Repeat, contentDescription = null, tint = OnionPrevBlue)
                        Column {
                            Text("Loop Seam Checker", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("Compare final frame returning to Frame 1", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                // Side-by-side Last vs First frame comparison
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(project.aspectRatio.coerceIn(0.7f, 1.8f))
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(project.backgroundColorArgb)),
                        ) {
                            ProjectPosterCanvas(
                                project = project,
                                frameIndex = project.effectiveLoopEnd,
                                modifier = Modifier.matchParentSize(),
                            )
                        }
                        Text("Last (F${project.effectiveLoopEnd + 1})", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = TextSecondary)
                    }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(project.aspectRatio.coerceIn(0.7f, 1.8f))
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(project.backgroundColorArgb)),
                        ) {
                            ProjectPosterCanvas(
                                project = project,
                                frameIndex = project.effectiveLoopStart,
                                modifier = Modifier.matchParentSize(),
                            )
                        }
                        Text("First (F${project.effectiveLoopStart + 1})", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = TextSecondary)
                    }
                }

                // Score badge card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, scoreColor.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(scoreColor.copy(alpha = 0.18f))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = "${report.scorePercent}%",
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                                color = scoreColor,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(if (report.isSeamless) "Seamless Cycle" else "Visible Seam Jump", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White)
                            Text(report.recommendation, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = TextSecondary)
                        }
                    }
                }

                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Bridge Transition Frames", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        Text("+$bridgeCount frame(s)", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = BrandPink)
                    }
                    Slider(
                        value = bridgeCount.toFloat(),
                        onValueChange = { bridgeCount = it.roundToInt().coerceIn(1, 4) },
                        valueRange = 1f..4f,
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = StudioSurfaceHigh, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) { Text("Close") }
                    Button(
                        onClick = { onBridgeLoop(bridgeCount) },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1.4f).testTag("bridge_loop_button"),
                    ) { Text("Bridge Loop", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
