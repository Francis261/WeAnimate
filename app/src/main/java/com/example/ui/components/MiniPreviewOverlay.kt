package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ProjectData
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun MiniPreviewOverlay(
    project: ProjectData,
    loopStartFrame: Int?,
    loopEndFrame: Int?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var isPlaying by remember { mutableStateOf(true) }
    var isLarge by remember { mutableStateOf(false) }
    var previewFrame by remember { mutableIntStateOf(0) }

    LaunchedEffect(isPlaying, project.fps, project.frameCount, loopStartFrame, loopEndFrame, project.layers) {
        if (!isPlaying || project.frameCount <= 0) return@LaunchedEffect
        val start = (loopStartFrame ?: 0).coerceIn(0, project.frameCount - 1)
        val end = (loopEndFrame ?: (project.frameCount - 1)).coerceIn(start, project.frameCount - 1)
        var current = previewFrame.coerceIn(start, end)
        while (true) {
            previewFrame = current
            val hold = project.effectiveHoldForFrame(current)
            val delayMs = ((1000L / project.fps.coerceAtLeast(1)) * hold).coerceAtLeast(16L)
            delay(delayMs)
            current = if (current >= end) start else current + 1
        }
    }

    Surface(
        modifier = modifier
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .width(if (isLarge) 216.dp else 148.dp)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    offsetX += dragAmount.x
                    offsetY += dragAmount.y
                }
            }
            .testTag("mini_preview_overlay"),
        shape = RoundedCornerShape(16.dp),
        color = StudioSurface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, StudioOutline),
        shadowElevation = 10.dp,
    ) {
        Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragIndicator,
                        contentDescription = "Drag mini preview",
                        tint = TextSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "${project.fps} FPS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = BrandPink,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable { isLarge = !isLarge }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .testTag("mini_preview_size_toggle"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (isLarge) "M" else "S",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("mini_preview_close"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close mini preview",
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
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(project.backgroundColorArgb)),
            ) {
                ProjectPosterCanvas(
                    project = project,
                    frameIndex = previewFrame.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0)),
                    modifier = Modifier.matchParentSize(),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "F${previewFrame + 1}/${project.frameCount}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontFamily = MonoFontFamily),
                    color = TextSecondary,
                    modifier = Modifier.padding(start = 4.dp),
                )
                IconButton(
                    onClick = { isPlaying = !isPlaying },
                    modifier = Modifier.testTag("mini_preview_play_pause"),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause preview" else "Play preview",
                        tint = BrandPink,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
