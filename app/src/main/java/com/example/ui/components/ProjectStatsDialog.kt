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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.ProjectData
import com.example.engine.ProjectStatsEngine
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextSecondary

@Composable
fun ProjectStatsDialog(
    project: ProjectData,
    heatmapEnabled: Boolean,
    onToggleHeatmap: () -> Unit,
    onJumpToFrame: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val stats = remember(project) { ProjectStatsEngine.computeStats(project) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .studioDialogWidth(maxWidth = 560.dp, horizontalPadding = 16.dp)
                .testTag("project_stats_dialog"),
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
                        Icon(Icons.Rounded.Analytics, contentDescription = null, tint = BrandPink)
                        Column {
                            Text("Project Insights", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                            Text(project.title, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                // KPI Grid
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    StatKpiCard("Duration", "${"%.1f".format(stats.durationSeconds)}s", "${stats.fps} fps", Modifier.weight(1f))
                    StatKpiCard("Frames", "${stats.frameCount}", "${stats.expandedFrameCount} held", Modifier.weight(1f))
                    StatKpiCard("Layers", "${stats.visibleLayerCount}/${stats.totalLayerCount}", "visible", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    StatKpiCard("Strokes", "${stats.totalStrokes}", "${stats.totalShapes} shapes", Modifier.weight(1f))
                    StatKpiCard("Fills & Txt", "${stats.totalFills}", "${stats.totalTextElements} text", Modifier.weight(1f))
                    StatKpiCard("Timeline", "${stats.markerCount}", "${stats.cameraKeyframeCount} cam · ${stats.sfxCount} sfx", Modifier.weight(1f))
                }

                // Frame Stroke Density & Motion Delta Chart
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, StudioOutline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Stroke Density (Pink) & Motion Delta (Cyan)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
                            val counts = stats.perFrameElementCounts
                            val deltas = stats.perFrameMotionDeltas
                            if (counts.isEmpty()) return@Canvas
                            val maxCount = (counts.maxOrNull() ?: 1).coerceAtLeast(1).toFloat()
                            val gap = 4f
                            val slotW = ((size.width - gap * (counts.size - 1)) / counts.size.toFloat()).coerceAtLeast(3f)
                            counts.forEachIndexed { idx, c ->
                                val barH = (c / maxCount) * (size.height * 0.85f)
                                val x = idx * (slotW + gap)
                                drawRoundRect(
                                    color = if (c == 0) Color.White.copy(alpha = 0.08f) else BrandPink.copy(alpha = 0.78f),
                                    topLeft = Offset(x, size.height - barH.coerceAtLeast(4f)),
                                    size = Size(slotW, barH.coerceAtLeast(4f)),
                                    cornerRadius = CornerRadius(4f, 4f),
                                )
                                val d = deltas.getOrElse(idx) { 0f }
                                if (d > 0.05f) {
                                    val dotY = size.height - (d * size.height * 0.85f)
                                    drawCircle(
                                        color = OnionPrevBlue,
                                        radius = 4f,
                                        center = Offset(x + slotW / 2f, dotY.coerceIn(6f, size.height - 6f)),
                                    )
                                }
                            }
                        }
                    }
                }

                // Blank Frames quick-jump chips
                if (stats.blankFrameIndices.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Blank Frames (${stats.blankFrameIndices.size}) — tap to jump:",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFFD166),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            stats.blankFrameIndices.take(18).forEach { fIdx ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFFFFD166).copy(alpha = 0.16f))
                                        .clickable {
                                            onJumpToFrame(fIdx)
                                            onDismiss()
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Text("F${fIdx + 1}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = Color(0xFFFFD166))
                                }
                            }
                        }
                    }
                }

                // Live Motion Heatmap Toggle
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, StudioOutline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Canvas Motion Check Heatmap", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = Color.White)
                            Text("Highlights new or changed strokes vs previous frame", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        Switch(
                            checked = heatmapEnabled,
                            onCheckedChange = { onToggleHeatmap() },
                            colors = SwitchDefaults.colors(checkedTrackColor = OnionPrevBlue),
                            modifier = Modifier.testTag("toggle_heatmap_switch"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatKpiCard(label: String, value: String, subtitle: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = StudioSurfaceHigh,
        border = BorderStroke(1.dp, StudioOutline),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = TextSecondary)
            Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold), color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = BrandPink, maxLines = 1)
        }
    }
}
