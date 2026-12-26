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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Picker dialog shown when the user taps "+ Layer" on the timeline,
 * presenting every real layer and media track type supported by the studio.
 */
@Composable
fun AddLayerTypeDialog(
    hasAudioTrack: Boolean,
    hasReference: Boolean,
    hasVideoTrace: Boolean,
    sfxCount: Int,
    onDismiss: () -> Unit,
    onSelectDrawingLayer: () -> Unit,
    onSelectTextLayer: () -> Unit,
    onSelectAudioLayer: () -> Unit,
    onSelectVoiceover: () -> Unit,
    onSelectSfx: () -> Unit,
    onSelectImageLayer: () -> Unit,
    onSelectReferenceLayer: () -> Unit,
    onSelectVideoTrace: () -> Unit,
    onSelectCameraTrack: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
            shadowElevation = 16.dp,
            modifier = Modifier
                .studioDialogWidth(maxWidth = 520.dp, horizontalPadding = 16.dp)
                .heightIn(max = 580.dp)
                .testTag("add_layer_type_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Layers,
                        contentDescription = null,
                        tint = OnionPrevBlue,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Add Layer or Track",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                        )
                        Text(
                            text = "Choose what kind of layer to add to your timeline",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("add_layer_dialog_close"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = TextSecondary,
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    SectionLabel("LAYERS")
                    LayerOptionRow(
                        title = "Drawing Layer",
                        subtitle = "Blank layer for freehand ink, shapes & fills",
                        badge = "Draw",
                        icon = Icons.Rounded.Layers,
                        accent = OnionPrevBlue,
                        testTag = "add_layer_option_drawing",
                        onClick = onSelectDrawingLayer,
                    )
                    LayerOptionRow(
                        title = "Text Layer",
                        subtitle = "New layer ready for captions & kinetic typography",
                        badge = "Text",
                        icon = Icons.Rounded.Title,
                        accent = Color(0xFFFFD166),
                        testTag = "add_layer_option_text",
                        onClick = onSelectTextLayer,
                    )
                    LayerOptionRow(
                        title = "Image / Background",
                        subtitle = "Import a photo from your device behind layers",
                        badge = "Photo",
                        icon = Icons.Rounded.Image,
                        accent = Color(0xFF4CD964),
                        testTag = "add_layer_option_image",
                        onClick = onSelectImageLayer,
                    )
                    LayerOptionRow(
                        title = "Reference Layer",
                        subtitle = if (hasReference) "Replace your tracing reference overlay image" else "Pin an image guide to trace over",
                        badge = if (hasReference) "Active" else "Ref",
                        icon = Icons.Rounded.PhotoLibrary,
                        accent = Color(0xFF9B7BFF),
                        testTag = "add_layer_option_reference",
                        onClick = onSelectReferenceLayer,
                    )
                    LayerOptionRow(
                        title = "Video Trace (Rotoscope)",
                        subtitle = if (hasVideoTrace) "Add another video clip layer to trace" else "Import a video clip as a new tracing layer",
                        badge = "Video",
                        icon = Icons.Rounded.VideoLibrary,
                        accent = Color(0xFFFF9F43),
                        testTag = "add_layer_option_video",
                        onClick = onSelectVideoTrace,
                    )

                    SectionLabel("AUDIO & TIMELINE TRACKS", modifier = Modifier.padding(top = 6.dp))
                    LayerOptionRow(
                        title = "Audio Layer",
                        subtitle = if (hasAudioTrack) "Replace the current music or dialogue track" else "Import music, dialogue, or backing audio",
                        badge = if (hasAudioTrack) "Replace" else "Audio",
                        icon = Icons.Rounded.MusicNote,
                        accent = BrandPink,
                        testTag = "add_layer_option_audio",
                        onClick = onSelectAudioLayer,
                    )
                    LayerOptionRow(
                        title = "Voiceover (Mic)",
                        subtitle = "Record voiceover onto its own Mic track",
                        badge = "Mic",
                        icon = Icons.Rounded.Mic,
                        accent = Color(0xFFFF5C8A),
                        testTag = "add_layer_option_voice",
                        onClick = onSelectVoiceover,
                    )
                    LayerOptionRow(
                        title = "Sound Effect (SFX)",
                        subtitle = if (sfxCount > 0) "Add another SFX clip ($sfxCount on timeline)" else "Drop a sound effect at the current frame",
                        badge = if (sfxCount > 0) "$sfxCount" else "SFX",
                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                        accent = Color(0xFFFF6B9D),
                        testTag = "add_layer_option_sfx",
                        onClick = onSelectSfx,
                    )
                    LayerOptionRow(
                        title = "Camera Track",
                        subtitle = "Animate zoom, pan & rotation keyframes",
                        badge = "Cam",
                        icon = Icons.Rounded.Videocam,
                        accent = Color(0xFF00D2FF),
                        testTag = "add_layer_option_camera",
                        onClick = onSelectCameraTrack,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        fontSize = 10.sp,
        fontFamily = MonoFontFamily,
        fontWeight = FontWeight.Bold,
        color = TextSecondary,
        modifier = modifier.padding(horizontal = 2.dp),
    )
}

@Composable
private fun LayerOptionRow(
    title: String,
    subtitle: String,
    badge: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = StudioSurfaceHigh,
        border = BorderStroke(1.dp, StudioOutline.copy(alpha = 0.72f)),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(6.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = accent.copy(alpha = 0.16f),
            ) {
                Text(
                    text = badge,
                    fontSize = 10.sp,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }
        }
    }
}
