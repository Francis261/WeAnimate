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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RecordVoiceOver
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
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.ProjectData
import com.example.data.model.ShapeKind
import com.example.data.model.VisemeShape
import com.example.engine.LipSyncEngine
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextSecondary
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun LipSyncDialog(
    project: ProjectData,
    currentFrameIndex: Int,
    onStampViseme: (VisemeShape, Float) -> Unit,
    onAutoStampTrack: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val suggestions = remember(project.frameCount, project.audioTrack) {
        LipSyncEngine.suggestVisemesForProject(project)
    }
    val hasAudioPeaks = !project.audioTrack?.waveformPeaks.isNullOrEmpty()
    var mouthScale by remember { mutableFloatStateOf(1.1f) }
    val suggestedForCurrent = suggestions.getOrElse(currentFrameIndex) { VisemeShape.REST }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .studioDialogWidth(maxWidth = 580.dp, horizontalPadding = 16.dp)
                .testTag("lip_sync_dialog"),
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
                        Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = BrandPink)
                        Column {
                            Text(
                                text = "Lip-Sync Viseme Stamps",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                            Text(
                                text = if (hasAudioPeaks) {
                                    "Audio peaks analyzed for ${project.frameCount} frames"
                                } else {
                                    "Tap a mouth shape to stamp · add audio for auto-match"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                // Frame-by-frame viseme suggestion strip
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, StudioOutline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Suggested Strip (F${currentFrameIndex + 1} → ${suggestedForCurrent.code})",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            suggestions.take(36).forEachIndexed { idx, shape ->
                                val isCur = idx == currentFrameIndex
                                Column(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            when {
                                                isCur -> BrandPink.copy(alpha = 0.25f)
                                                shape == VisemeShape.A || shape == VisemeShape.O -> OnionPrevBlue.copy(alpha = 0.16f)
                                                else -> Color.White.copy(alpha = 0.05f)
                                            }
                                        )
                                        .padding(horizontal = 7.dp, vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 9.sp,
                                            fontFamily = MonoFontFamily,
                                        ),
                                        color = TextSecondary,
                                    )
                                    Text(
                                        text = shape.code,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (isCur) BrandPink else Color.White,
                                    )
                                }
                            }
                        }
                    }
                }

                // Mouth scale slider
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Mouth Scale", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        Text(
                            text = "${(mouthScale * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = BrandPink,
                        )
                    }
                    Slider(
                        value = mouthScale,
                        onValueChange = { mouthScale = it },
                        valueRange = 0.5f..1.9f,
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                    )
                }

                // 2x3 grid of Viseme mouth stamp cards
                val rows = VisemeShape.entries.chunked(3)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEach { rowShapes ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowShapes.forEach { shape ->
                                val isSuggested = shape == suggestedForCurrent
                                VisemeStampCard(
                                    shape = shape,
                                    isSuggested = isSuggested,
                                    onClick = { onStampViseme(shape, mouthScale) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("viseme_card_${shape.name.lowercase()}"),
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = { onAutoStampTrack(mouthScale) },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("auto_stamp_lipsync_button"),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Auto-Stamp Full Audio Track", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun VisemeStampCard(
    shape: VisemeShape,
    isSuggested: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .height(98.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (isSuggested) BrandPink.copy(alpha = 0.14f) else StudioSurfaceHigh,
        border = BorderStroke(1.dp, if (isSuggested) BrandPink else StudioOutline),
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFF6F2F4)),
                contentAlignment = Alignment.Center,
            ) {
                MiniVisemeCanvas(shape = shape, modifier = Modifier.size(56.dp, 42.dp))
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = shape.label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                fontWeight = if (isSuggested) FontWeight.Bold else FontWeight.Medium,
                color = if (isSuggested) BrandPink else Color.White,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun MiniVisemeCanvas(shape: VisemeShape, modifier: Modifier = Modifier) {
    val elements = remember(shape) {
        LipSyncEngine.createMouthElements(shape = shape, centerX = 0.5f, centerY = 0.5f, scale = 2.1f)
    }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val base = min(w, h)
        elements.forEach { el ->
            val col = Color(el.colorArgb)
            when (el.shapeKind) {
                ShapeKind.OVAL -> if (el.points.size >= 2) {
                    val p0 = el.points[0]
                    val p1 = el.points[1]
                    val left = minOf(p0.x, p1.x) * w
                    val top = minOf(p0.y, p1.y) * h
                    val rw = kotlin.math.abs(p1.x - p0.x) * w
                    val rh = kotlin.math.abs(p1.y - p0.y) * h
                    if (el.shapeFilled) {
                        drawOval(col, topLeft = Offset(left, top), size = Size(rw, rh))
                    } else {
                        drawOval(col, topLeft = Offset(left, top), size = Size(rw, rh), style = Stroke((el.strokeWidthNorm * base).coerceAtLeast(2f)))
                    }
                }
                ShapeKind.RECT -> if (el.points.size >= 2) {
                    val p0 = el.points[0]
                    val p1 = el.points[1]
                    val left = minOf(p0.x, p1.x) * w
                    val top = minOf(p0.y, p1.y) * h
                    val rw = kotlin.math.abs(p1.x - p0.x) * w
                    val rh = kotlin.math.abs(p1.y - p0.y) * h
                    if (el.shapeFilled) {
                        drawRect(col, topLeft = Offset(left, top), size = Size(rw, rh))
                    } else {
                        drawRect(col, topLeft = Offset(left, top), size = Size(rw, rh), style = Stroke((el.strokeWidthNorm * base).coerceAtLeast(2f)))
                    }
                }
                else -> if (el.points.size >= 2) {
                    val path = Path()
                    el.points.forEachIndexed { idx, p ->
                        val px = p.x * w
                        val py = p.y * h
                        if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    drawPath(
                        path = path,
                        color = col,
                        style = Stroke(
                            width = (el.strokeWidthNorm * base).coerceAtLeast(2.2f),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
            }
        }
    }
}
