package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ControlPointDuplicate
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.data.model.FrameTag
import com.example.data.model.ProjectData
import com.example.ui.theme.BrandPink
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextSecondary

@Composable
fun StoryboardDialog(
    project: ProjectData,
    currentFrameIndex: Int,
    activeLayerIndex: Int,
    onJumpToFrame: (Int) -> Unit,
    onMoveFrame: (fromIndex: Int, toIndex: Int) -> Unit,
    onDuplicateFrame: (Int) -> Unit,
    onDeleteFrame: (Int) -> Unit,
    onAddFrame: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxWidth(0.95f)
                .padding(vertical = 20.dp),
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.GridOn, contentDescription = null, tint = BrandPink)
                        Column {
                            Text(
                                text = "Storyboard Grid",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                            Text(
                                text = "${project.frameCount} shots · ${project.formattedDuration()} @ ${project.fps} fps",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = onAddFrame,
                            colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("storyboard_add_frame"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Shot", modifier = Modifier.padding(start = 4.dp))
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                        }
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(148.dp),
                    modifier = Modifier.fillMaxWidth().height(420.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(project.frameCount, key = { it }) { idx ->
                        val isCurrent = idx == currentFrameIndex
                        val hold = project.effectiveHoldForFrame(idx)
                        val tag = project.layers.getOrNull(activeLayerIndex)?.frames?.getOrNull(idx)?.tag ?: FrameTag.NONE
                        val hasSfx = project.sfxClips.any { it.frameIndex == idx && !it.isMuted }
                        val marker = project.sceneMarkers.firstOrNull { it.frameIndex == idx }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = StudioSurfaceHigh,
                            border = BorderStroke(if (isCurrent) 2.dp else 1.dp, if (isCurrent) BrandPink else StudioOutline),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onJumpToFrame(idx)
                                    onDismiss()
                                }
                                .testTag("storyboard_shot_$idx"),
                        ) {
                            Column(modifier = Modifier.padding(6.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(project.aspectRatio.coerceIn(0.65f, 1.85f))
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(project.backgroundColorArgb)),
                                ) {
                                    ProjectPosterCanvas(
                                        project = project,
                                        frameIndex = idx,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    // Top-left shot number + tag badge
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = Color(0xCC0D0D12),
                                        ) {
                                            Text(
                                                text = "F${idx + 1}" + if (hold > 1) " ×$hold" else "",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                            )
                                        }
                                        if (tag != FrameTag.NONE) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color(tag.colorArgb),
                                            ) {
                                                Text(
                                                    text = tag.shortLabel,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                    if (hasSfx) {
                                        Icon(
                                            imageVector = Icons.Rounded.VolumeUp,
                                            contentDescription = "Has SFX",
                                            tint = Color(0xFF00D4FF),
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(16.dp),
                                        )
                                    }
                                    if (marker != null) {
                                        Surface(
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(4.dp),
                                            shape = RoundedCornerShape(6.dp),
                                            color = Color(marker.colorArgb),
                                        ) {
                                            Text(
                                                text = marker.name,
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF0D0D12),
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(2.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    IconButton(
                                        onClick = { onMoveFrame(idx, idx - 1) },
                                        enabled = idx > 0,
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = "Move earlier",
                                            tint = if (idx > 0) Color.White else TextSecondary.copy(alpha = 0.35f),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    IconButton(onClick = { onDuplicateFrame(idx) }) {
                                        Icon(
                                            Icons.Rounded.ControlPointDuplicate,
                                            contentDescription = "Duplicate shot",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteFrame(idx) },
                                        enabled = project.frameCount > 1,
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete shot",
                                            tint = if (project.frameCount > 1) Color(0xFFFF6B8A) else TextSecondary.copy(alpha = 0.35f),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = { onMoveFrame(idx, idx + 1) },
                                        enabled = idx < project.frameCount - 1,
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.ArrowForward,
                                            contentDescription = "Move later",
                                            tint = if (idx < project.frameCount - 1) Color.White else TextSecondary.copy(alpha = 0.35f),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
