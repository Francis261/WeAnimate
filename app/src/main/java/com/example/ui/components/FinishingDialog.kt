package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.LetterboxPreset
import com.example.data.model.ModelSheetPreset
import com.example.data.model.ProjectData
import com.example.data.model.SafeZoneMode
import com.example.data.model.ScreenOverlayConfig
import com.example.data.model.ScreenOverlayMode
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun FinishingAndModelSheetDialog(
    project: ProjectData,
    currentFrameIndex: Int,
    onUpdateOverlay: (ScreenOverlayConfig) -> Unit,
    onUpdateModelSheet: (ModelSheetPreset) -> Unit,
    onUpdateSafeZone: (SafeZoneMode) -> Unit = {},
    onUpdateLetterbox: (LetterboxPreset) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val overlay = project.screenOverlay
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .studioDialogWidth(maxWidth = 560.dp, horizontalPadding = 16.dp)
                .testTag("finishing_dialog"),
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
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = BrandPink)
                        Column {
                            Text("Finishing Look & Model Sheet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("Baked into live preview, GIF & MP4 exports", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                // Live Preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.68f)
                        .aspectRatio(project.aspectRatio.coerceIn(0.6f, 1.9f))
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(project.backgroundColorArgb)),
                ) {
                    ProjectPosterCanvas(
                        project = project,
                        frameIndex = currentFrameIndex,
                        modifier = Modifier.matchParentSize(),
                    )
                }

                Text("Screen Finish", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ScreenOverlayMode.entries.forEach { mode ->
                        FilterChip(
                            selected = overlay.mode == mode,
                            onClick = { onUpdateOverlay(overlay.copy(mode = mode)) },
                            label = { Text(mode.label, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BrandPink.copy(alpha = 0.22f),
                                selectedLabelColor = BrandPink,
                            ),
                            modifier = Modifier.testTag("overlay_${mode.name.lowercase()}"),
                        )
                    }
                }

                if (overlay.mode != ScreenOverlayMode.NONE) {
                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Intensity", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Text("${(overlay.intensity * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = BrandPink)
                        }
                        Slider(
                            value = overlay.intensity,
                            onValueChange = { onUpdateOverlay(overlay.copy(intensity = it)) },
                            valueRange = 0.1f..1.0f,
                            colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                        )
                    }
                }

                HorizontalDivider(color = StudioOutline.copy(alpha = 0.6f))

                Text("Character Model Sheet Guides", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White)
                Text("Editor-only head-count & turnaround proportion lines", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ModelSheetPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = project.modelSheetPreset == preset,
                            onClick = { onUpdateModelSheet(preset) },
                            label = { Text(preset.label, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OnionPrevBlue.copy(alpha = 0.22f),
                                selectedLabelColor = OnionPrevBlue,
                            ),
                            modifier = Modifier.testTag("modelsheet_${preset.name.lowercase()}"),
                        )
                    }
                }

                HorizontalDivider(color = StudioOutline.copy(alpha = 0.6f))

                Text("Social Safe-Zones", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White)
                Text("Editor-only UI danger zone guides for Reels, Shorts & TV", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SafeZoneMode.entries.forEach { sz ->
                        FilterChip(
                            selected = project.safeZoneMode == sz,
                            onClick = { onUpdateSafeZone(sz) },
                            label = { Text(sz.label, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFFFFD166).copy(alpha = 0.22f),
                                selectedLabelColor = Color(0xFFFFD166),
                            ),
                            modifier = Modifier.testTag("safezone_${sz.name.lowercase()}"),
                        )
                    }
                }

                Text("Cinema Letterbox", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White)
                Text("Framing bars shown live and baked into exports", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LetterboxPreset.entries.forEach { lb ->
                        FilterChip(
                            selected = project.letterboxPreset == lb,
                            onClick = { onUpdateLetterbox(lb) },
                            label = { Text(lb.label, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BrandPink.copy(alpha = 0.22f),
                                selectedLabelColor = BrandPink,
                            ),
                            modifier = Modifier.testTag("letterbox_${lb.name.lowercase()}"),
                        )
                    }
                }

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Done", fontWeight = FontWeight.Bold) }
            }
        }
    }
}
