package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import com.example.engine.CanvasRenderer
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

/**
 * Floating distraction-free Live Mirror preview window.
 * Renders ONLY the artwork on the current frame (including the live active stroke as you draw),
 * with NO brush cursor, NO ruler/guides, NO grid, NO onion skin, NO selection boxes, and NO lasso.
 * Includes a one-tap horizontal Mirror flip toggle to inspect proportions while drawing.
 */
@Composable
fun LiveMirrorOverlay(
    project: ProjectData,
    currentFrameIndex: Int,
    activeLayerIndex: Int,
    activeStroke: StrokeElement?,
    revision: Int,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var sizeMode by remember { mutableIntStateOf(0) } // 0 = S, 1 = M, 2 = L
    var mirroredH by remember { mutableStateOf(true) }

    val cardWidth = when (sizeMode) {
        0 -> 152.dp
        1 -> 212.dp
        else -> 272.dp
    }
    val sizeLabel = when (sizeMode) {
        0 -> "S"
        1 -> "M"
        else -> "L"
    }

    Surface(
        modifier = modifier
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .width(cardWidth)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    offsetX += dragAmount.x
                    offsetY += dragAmount.y
                }
            }
            .testTag("live_mirror_overlay"),
        shape = RoundedCornerShape(14.dp),
        color = StudioSurface.copy(alpha = 0.96f),
        border = BorderStroke(
            width = 1.dp,
            color = if (mirroredH) OnionPrevBlue.copy(alpha = 0.72f) else StudioOutline,
        ),
        shadowElevation = 12.dp,
    ) {
        Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragIndicator,
                        contentDescription = "Drag mirror preview",
                        tint = TextSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = if (mirroredH) "MIRROR" else "LIVE",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = if (mirroredH) OnionPrevBlue else Color(0xFF00E5A3),
                        maxLines = 1,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (mirroredH) OnionPrevBlue.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f))
                            .clickable { mirroredH = !mirroredH }
                            .testTag("live_mirror_flip_toggle"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Flip,
                            contentDescription = if (mirroredH) "Show unflipped live view" else "Mirror horizontally",
                            tint = if (mirroredH) OnionPrevBlue else Color.White,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable { sizeMode = (sizeMode + 1) % 3 }
                            .testTag("live_mirror_size_toggle"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = sizeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color.White,
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("live_mirror_close"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close live mirror preview",
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(project.aspectRatio.coerceIn(0.5f, 2.2f))
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color(project.backgroundColorArgb)),
            ) {
                Canvas(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer { scaleX = if (mirroredH) -1f else 1f }
                        .testTag("live_mirror_canvas"),
                ) {
                    val rev = revision
                    val liveStroke = activeStroke
                    if (rev >= 0) {
                        drawIntoCanvas { canvas ->
                            CanvasRenderer.drawProjectFrame(
                                canvas = canvas.nativeCanvas,
                                project = project,
                                frameIndex = currentFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0)),
                                width = size.width,
                                height = size.height,
                                includeOnionSkin = false,
                                includeGrid = false,
                                activeLayerIndex = activeLayerIndex,
                                activeStroke = liveStroke,
                                showSymmetryGuides = false,
                                selectedElementId = null,
                                selectedElementIds = emptySet(),
                                lassoPolygon = emptyList(),
                                soloLayerIndex = null,
                                applyCamera = false,
                                showCameraViewfinder = false,
                                showGuides = false,
                                showMotionHeatmap = false,
                                showRigOverlay = false,
                            )
                        }
                    }
                }
            }
        }
    }
}
