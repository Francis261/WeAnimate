package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AudioTrackData
import com.example.data.model.BrushTrackerTag
import com.example.data.model.CameraKeyframe
import com.example.data.model.LayerData
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import java.io.File
import java.util.Locale

val CameraTrackAccent = Color(0xFF00D2FF)
val ReferenceTrackAccent = Color(0xFF9B7BFF)
val VoiceoverTrackAccent = Color(0xFFFF5C8A)

/**
 * Identifies special visual layer kinds so timeline headers display clear type pills
 * (VID for rotoscope video trace, BG for imported photo background, TXT for text layers).
 */
fun detectLayerTypeBadge(layer: LayerData): Pair<String, Color>? {
    val n = layer.name
    return when {
        n.contains("Video", ignoreCase = true) || n.contains("Roto", ignoreCase = true) ->
            "VID" to Color(0xFFFF9F43)
        layer.staticImagePath != null || n.contains("Photo BG", ignoreCase = true) ->
            "BG" to Color(0xFF4CD964)
        n.startsWith("Text", ignoreCase = true) ||
            layer.frames.any { f -> f.elements.any { !it.textContent.isNullOrBlank() } } ->
            "TXT" to Color(0xFFFFD166)
        else -> null
    }
}

/**
 * Dedicated frame-aligned Camera Keyframe track row on the timeline.
 */
@Composable
fun CameraTimelineTrackRow(
    frameCount: Int,
    currentFrameIndex: Int,
    cameraKeyframes: List<CameraKeyframe>,
    applyCameraPreview: Boolean,
    timelineZoom: Float,
    holdForFrame: (Int) -> Int,
    hScroll: ScrollState,
    scrollEnabled: Boolean,
    onToggleCameraPreview: () -> Unit,
    onSelectFrameAndEdit: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scaledGapDp = timelineGapDp(timelineZoom)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(26.dp)
            .padding(horizontal = 6.dp)
            .testTag("timeline_camera_track"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = CameraTrackAccent.copy(alpha = 0.14f),
            border = BorderStroke(0.5.dp, CameraTrackAccent.copy(alpha = 0.65f)),
            modifier = Modifier.width(92.dp).fillMaxHeight(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 3.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(22.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(onClick = onToggleCameraPreview)
                        .testTag("camera_track_visibility_toggle"),
                ) {
                    Icon(
                        imageVector = if (applyCameraPreview) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        contentDescription = if (applyCameraPreview) "Hide camera preview" else "Show camera preview",
                        tint = if (applyCameraPreview) CameraTrackAccent else TextTertiary,
                        modifier = Modifier.size(12.dp),
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.Videocam,
                    contentDescription = null,
                    tint = CameraTrackAccent,
                    modifier = Modifier.size(11.dp),
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = if (cameraKeyframes.isNotEmpty()) "Cam ${cameraKeyframes.size}" else "Cam",
                    fontSize = 8.5.sp,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = CameraTrackAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(20.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { onSelectFrameAndEdit(currentFrameIndex) }
                        .testTag("camera_track_add_kf_btn"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add camera keyframe",
                        tint = CameraTrackAccent,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
        Spacer(Modifier.width(5.dp))
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .horizontalScroll(hScroll, enabled = scrollEnabled)
                .padding(horizontal = TIMELINE_TRIM_SIDE_PAD_DP.dp),
            horizontalArrangement = Arrangement.spacedBy(scaledGapDp.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (fIdx in 0 until frameCount) {
                val cellWidth = timelineCellWidthDp(holdForFrame(fIdx), timelineZoom).dp
                val kf = cameraKeyframes.firstOrNull { it.frameIndex == fIdx }
                val isCurrent = fIdx == currentFrameIndex
                Surface(
                    onClick = { onSelectFrameAndEdit(fIdx) },
                    shape = RoundedCornerShape(5.dp),
                    color = when {
                        kf != null -> CameraTrackAccent.copy(alpha = if (applyCameraPreview) 0.28f else 0.10f)
                        isCurrent -> CameraTrackAccent.copy(alpha = 0.10f)
                        else -> StudioSurfaceHigh.copy(alpha = 0.45f)
                    },
                    border = BorderStroke(
                        width = if (kf != null || isCurrent) 1.dp else 0.5.dp,
                        color = when {
                            kf != null -> CameraTrackAccent
                            isCurrent -> CameraTrackAccent.copy(alpha = 0.55f)
                            else -> StudioOutlineSubtle
                        },
                    ),
                    modifier = Modifier
                        .width(cellWidth)
                        .fillMaxHeight()
                        .testTag("camera_track_cell_$fIdx"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (kf != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Diamond,
                                    contentDescription = "Camera Keyframe F${fIdx + 1}",
                                    tint = CameraTrackAccent,
                                    modifier = Modifier.size(9.dp),
                                )
                                Text(
                                    text = "${String.format(Locale.US, "%.1f", kf.zoom)}×",
                                    fontSize = 7.5.sp,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                )
                            }
                        } else if (isCurrent) {
                            Text(
                                text = "+",
                                fontSize = 9.sp,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = CameraTrackAccent.copy(alpha = 0.8f),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dedicated Reference Layer track row shown whenever the user has attached a reference image.
 */
@Composable
fun ReferenceTimelineTrackRow(
    referenceImagePath: String,
    referenceVisible: Boolean,
    onToggleVisible: () -> Unit,
    onReplaceReference: () -> Unit,
    onRemoveReference: () -> Unit,
    assignedTag: BrushTrackerTag? = null,
    onOpenTagPicker: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val fileName = File(referenceImagePath).name.ifBlank { "Reference" }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(26.dp)
            .padding(horizontal = 6.dp)
            .testTag("timeline_reference_track"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = ReferenceTrackAccent.copy(alpha = 0.16f),
            border = BorderStroke(0.5.dp, ReferenceTrackAccent.copy(alpha = 0.65f)),
            modifier = Modifier.width(92.dp).fillMaxHeight(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 3.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(22.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(onClick = onToggleVisible)
                        .testTag("reference_track_visibility_toggle"),
                ) {
                    Icon(
                        imageVector = if (referenceVisible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        contentDescription = if (referenceVisible) "Hide reference overlay" else "Show reference overlay",
                        tint = if (referenceVisible) ReferenceTrackAccent else TextTertiary,
                        modifier = Modifier.size(12.dp),
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.PhotoLibrary,
                    contentDescription = null,
                    tint = ReferenceTrackAccent,
                    modifier = Modifier.size(11.dp),
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = "Ref",
                    fontSize = 8.5.sp,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = if (referenceVisible) Color.White else TextTertiary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(20.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(onClick = onRemoveReference)
                        .testTag("reference_track_remove_btn"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Remove reference layer",
                        tint = TextSecondary,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
        }
        Spacer(Modifier.width(5.dp))
        Surface(
            onClick = onReplaceReference,
            shape = RoundedCornerShape(6.dp),
            color = if (referenceVisible) ReferenceTrackAccent.copy(alpha = 0.20f) else StudioSurfaceHigh,
            border = BorderStroke(
                width = 0.8.dp,
                color = if (referenceVisible) ReferenceTrackAccent.copy(alpha = 0.8f) else StudioOutlineSubtle,
            ),
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .testTag("reference_track_bar"),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (referenceVisible) ReferenceTrackAccent else TextTertiary),
                )
                Text(
                    text = "Reference Overlay · ${fileName.take(22)}",
                    fontSize = 8.5.sp,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    color = if (referenceVisible) Color.White else TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (onOpenTagPicker != null) {
                    val tagTint = assignedTag?.let { Color(it.badgeColorArgb) } ?: TextSecondary
                    Surface(
                        onClick = onOpenTagPicker,
                        shape = RoundedCornerShape(6.dp),
                        color = if (assignedTag != null) tagTint.copy(alpha = 0.22f) else StudioSurfaceHigh,
                        border = BorderStroke(0.5.dp, if (assignedTag != null) tagTint else StudioOutlineSubtle),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("reference_track_tag_btn"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        ) {
                            Icon(Icons.Rounded.Label, contentDescription = "Tag reference image", tint = tagTint, modifier = Modifier.size(10.dp))
                            Text(
                                text = assignedTag?.name ?: "Tag",
                                fontSize = 7.5.sp,
                                color = if (assignedTag != null) Color.White else TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (onOpenTagPicker != null) {
                    val tagTint = assignedTag?.let { Color(it.badgeColorArgb) } ?: TextSecondary
                    Surface(
                        onClick = onOpenTagPicker,
                        shape = RoundedCornerShape(6.dp),
                        color = if (assignedTag != null) tagTint.copy(alpha = 0.22f) else StudioSurfaceHigh,
                        border = BorderStroke(0.5.dp, if (assignedTag != null) tagTint else StudioOutlineSubtle),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("reference_track_tag_btn"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        ) {
                            Icon(Icons.Rounded.Label, contentDescription = "Tag reference image", tint = tagTint, modifier = Modifier.size(10.dp))
                            Text(
                                text = assignedTag?.name ?: "Tag",
                                fontSize = 7.5.sp,
                                color = if (assignedTag != null) Color.White else TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Text(
                    text = if (referenceVisible) "Visible · Replace" else "Hidden · Tap",
                    fontSize = 7.5.sp,
                    color = if (referenceVisible) ReferenceTrackAccent else TextTertiary,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Dedicated Voiceover (Mic) track row shown both while recording live and after a take is attached.
 */
@Composable
fun VoiceoverTimelineTrackRow(
    voiceover: AudioTrackData?,
    isRecording: Boolean,
    recordingElapsedMs: Long,
    onStopRecording: () -> Unit,
    onToggleMute: () -> Unit,
    onTrimCommit: (Long, Long?) -> Unit,
    onLiveTrimChange: (TrimDragSide, Long, Long) -> Unit,
    onRemove: () -> Unit,
    maxFrameOffset: Int = 120,
    onStartFrameOffsetCommit: ((Int) -> Unit)? = null,
    assignedTag: BrushTrackerTag? = null,
    onOpenTagPicker: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .padding(horizontal = 6.dp)
            .testTag("timeline_voiceover_track"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isRecording) {
            Surface(
                onClick = onStopRecording,
                shape = RoundedCornerShape(6.dp),
                color = VoiceoverTrackAccent,
                modifier = Modifier
                    .width(92.dp)
                    .fillMaxHeight()
                    .testTag("voiceover_track_stop_btn"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    Icon(
                        Icons.Rounded.Stop,
                        contentDescription = "Stop voiceover recording",
                        tint = Color.White,
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = "Stop ${String.format(Locale.US, "%.1fs", recordingElapsedMs / 1000f)}",
                        fontSize = 8.5.sp,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.width(5.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = VoiceoverTrackAccent.copy(alpha = 0.22f),
                border = BorderStroke(1.dp, VoiceoverTrackAccent),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFF3B30)),
                    )
                    Text(
                        text = "Recording Voiceover (Mic)… tap Stop to attach",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else if (voiceover != null) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = VoiceoverTrackAccent.copy(alpha = 0.16f),
                border = BorderStroke(0.5.dp, VoiceoverTrackAccent.copy(alpha = 0.65f)),
                modifier = Modifier.width(92.dp).fillMaxHeight(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 3.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(22.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(onClick = onToggleMute)
                            .testTag("voiceover_track_mute_toggle"),
                    ) {
                        Icon(
                            imageVector = if (voiceover.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = if (voiceover.isMuted) "Unmute voiceover" else "Mute voiceover",
                            tint = if (voiceover.isMuted) TextTertiary else VoiceoverTrackAccent,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = null,
                        tint = if (voiceover.isMuted) TextTertiary else VoiceoverTrackAccent,
                        modifier = Modifier.size(11.dp),
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(
                        text = "Mic",
                        fontSize = 8.5.sp,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = if (voiceover.isMuted) TextTertiary else Color.White,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(20.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(onClick = onRemove)
                            .testTag("voiceover_track_remove_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove voiceover track",
                            tint = TextSecondary,
                            modifier = Modifier.size(11.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.width(5.dp))
            AudioTrimWaveformStrip(
                audio = voiceover,
                accentColor = TrimAccentAmber,
                onTrimCommit = onTrimCommit,
                onLiveTrimChange = onLiveTrimChange,
                maxFrameOffset = maxFrameOffset,
                onStartFrameOffsetCommit = onStartFrameOffsetCommit,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            if (onOpenTagPicker != null) {
                val tagTint = assignedTag?.let { Color(it.badgeColorArgb) } ?: TextSecondary
                Spacer(Modifier.width(3.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(22.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (assignedTag != null) tagTint.copy(alpha = 0.24f) else StudioSurfaceHigh)
                        .clickable(onClick = onOpenTagPicker)
                        .testTag("voiceover_track_tag_btn"),
                ) {
                    Icon(
                        Icons.Rounded.Label,
                        contentDescription = assignedTag?.let { "Voiceover tag: ${it.name}" } ?: "Tag voiceover",
                        tint = tagTint,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
    }
}
