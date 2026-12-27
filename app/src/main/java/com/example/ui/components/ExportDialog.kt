package com.example.ui.components

import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.net.Uri
import android.os.Build
import android.widget.ImageView
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Gif
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Timelapse
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.ExportFormat
import com.example.data.model.ExportResolution
import com.example.data.model.ExportSocialPreset
import com.example.data.model.ExportedMovie
import com.example.data.model.ProjectData
import com.example.data.model.SpriteSheetLayout
import com.example.engine.Mp4Exporter
import com.example.ui.theme.BrandPink
import com.example.ui.theme.BrandPinkContainer
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.StudioSurfaceHighest
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.ExportUiState
import java.io.File

@Composable
fun ExportAnimationDialog(
    project: ProjectData,
    exportState: ExportUiState,
    initialWatermark: String = "",
    activeLayerIndex: Int = 0,
    linkTrimAllLayers: Boolean = false,
    onWatermarkChange: (String) -> Unit = {},
    onDismiss: () -> Unit,
    onStartExport: (ExportFormat, ExportResolution, Int, Int, SpriteSheetLayout, Boolean, String, Float?, Boolean, Boolean) -> Unit,
    onGallerySaved: (String) -> Unit,
) {
    val context = LocalContext.current
    val trimmedRange = remember(project, activeLayerIndex, linkTrimAllLayers) {
        project.trimmedRangeForExport(activeLayerIndex, linkTrimAllLayers)
    }
    var exportTrimmedOnly by remember(project.id, trimmedRange != null) {
        mutableStateOf(trimmedRange != null)
    }
    var socialPreset by remember { mutableStateOf(ExportSocialPreset.CUSTOM) }
    var selectedFormat by remember { mutableStateOf(ExportFormat.MP4) }
    var selectedRes by remember { mutableStateOf(ExportResolution.HD_720) }
    var exportFps by remember(project.fps) { mutableIntStateOf(project.fps) }
    var loopCount by remember { mutableIntStateOf(2) }
    var spriteLayout by remember { mutableStateOf(SpriteSheetLayout.GRID) }
    var transparentBg by remember { mutableStateOf(false) }
    var exportAllScenes by remember { mutableStateOf(true) }
    var watermark by remember(initialWatermark) { mutableStateOf(initialWatermark) }
    var galleryMessage by remember { mutableStateOf<String?>(null) }

    val (effectiveStart, effectiveEnd) = project.resolveExportFrameRange(
        activeLayerIndex = activeLayerIndex,
        linkTrimAllLayers = linkTrimAllLayers,
        exportTrimmedOnly = exportTrimmedOnly && trimmedRange != null,
    )
    val effectiveFrameCount = (effectiveEnd - effectiveStart + 1).coerceAtLeast(1)
    val effectiveExpandedFrames = remember(project, effectiveStart, effectiveEnd) {
        (effectiveStart..effectiveEnd).sumOf { project.effectiveHoldForFrame(it) }.coerceAtLeast(1)
    }
    val effectiveDurationSec = effectiveExpandedFrames.toFloat() / exportFps.coerceAtLeast(1).toFloat()

    Dialog(
        onDismissRequest = { if (exportState !is ExportUiState.Rendering) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.studioDialogSize(maxWidth = 600.dp, maxHeight = 780.dp, horizontalPadding = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
            tonalElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "Export Animation",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                        )
                        Text(
                            text = if (exportTrimmedOnly && trimmedRange != null) {
                                "${project.title} · Trimmed F${effectiveStart + 1}–F${effectiveEnd + 1} (${effectiveFrameCount}f · ${formatTrimDurationLabel(effectiveDurationSec)})"
                            } else {
                                "${project.title} · ${project.frameCount} frames (${formatTrimDurationLabel(effectiveDurationSec)})"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        enabled = exportState !is ExportUiState.Rendering,
                        modifier = Modifier.testTag("export_close_button"),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                when (exportState) {
                    is ExportUiState.Idle -> {
                        if (trimmedRange != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    val fullDur = remember(project, exportFps) {
                                        (0 until project.frameCount).sumOf { project.effectiveHoldForFrame(it) }.toFloat() / exportFps.coerceAtLeast(1)
                                    }
                                    val trimCount = (trimmedRange.second - trimmedRange.first + 1).coerceAtLeast(1)
                                    val trimDur = remember(project, trimmedRange, exportFps) {
                                        (trimmedRange.first..trimmedRange.second).sumOf { project.effectiveHoldForFrame(it) }.toFloat() / exportFps.coerceAtLeast(1)
                                    }
                                    FilterChip(
                                        selected = !exportTrimmedOnly,
                                        onClick = { exportTrimmedOnly = false },
                                        label = {
                                            Text(
                                                "Full Film (${project.frameCount}f · ${formatTrimDurationLabel(fullDur)})",
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = BrandPinkContainer,
                                            selectedLabelColor = BrandPink,
                                            containerColor = StudioSurfaceHigh,
                                            labelColor = TextSecondary,
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = !exportTrimmedOnly,
                                            borderColor = StudioOutline,
                                            selectedBorderColor = BrandPink,
                                        ),
                                        modifier = Modifier.weight(1f).testTag("export_range_full"),
                                    )
                                    FilterChip(
                                        selected = exportTrimmedOnly,
                                        onClick = { exportTrimmedOnly = true },
                                        label = {
                                            Text(
                                                "Trimmed ${trimmedRange.first + 1}–${trimmedRange.second + 1} (${trimCount}f · ${formatTrimDurationLabel(trimDur)})",
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = TrimAccentAmber.copy(alpha = 0.2f),
                                            selectedLabelColor = TrimAccentAmber,
                                            containerColor = StudioSurfaceHigh,
                                            labelColor = TextSecondary,
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = exportTrimmedOnly,
                                            borderColor = StudioOutline,
                                            selectedBorderColor = TrimAccentAmber,
                                        ),
                                        modifier = Modifier.weight(1f).testTag("export_range_trimmed"),
                                    )
                                }
                                Text(
                                    text = "Per-layer trims and audio fades are preserved.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                )
                            }
                        } else if (project.layers.any { it.hasTrimRange } || project.audioFadeInMs > 0L || project.audioFadeOutMs > 0L) {
                            Text(
                                text = "Per-layer trims and audio fades are preserved.",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                        }
                        val skipSummary = remember(project) {
                            com.example.engine.TagTrackerEngine.countSkippedForExport(project)
                        }
                        if (skipSummary.hasSkippedItems) {
                            val parts = buildList {
                                if (skipSummary.layerCount > 0) add("${skipSummary.layerCount} layer${if (skipSummary.layerCount == 1) "" else "s"}")
                                if (skipSummary.elementCount > 0) add("${skipSummary.elementCount} item${if (skipSummary.elementCount == 1) "" else "s"}")
                                if (skipSummary.audioMutedCount > 0) add("${skipSummary.audioMutedCount} audio")
                                if (skipSummary.referenceSkipped) add("reference")
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = TrimAccentAmber.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, TrimAccentAmber.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("export_skip_warning_card"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = "Skipped tags on export: ${skipSummary.skippedTagNames.joinToString(", ")}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = TrimAccentAmber,
                                    )
                                    Text(
                                        text = if (parts.isNotEmpty()) {
                                            "Excluded/muted: ${parts.joinToString(" · ")}. Change in Tag Tracker to include."
                                        } else {
                                            "Marked to skip on export (currently 0 items matched)."
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                    )
                                }
                            }
                        }
                        // One-tap Social Presets
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ExportSocialPreset.entries.forEach { preset ->
                                val active = socialPreset == preset
                                FilterChip(
                                    selected = active,
                                    onClick = {
                                        socialPreset = preset
                                        preset.format?.let { selectedFormat = it }
                                        preset.resolution?.let { selectedRes = it }
                                        preset.fpsOverride?.let { exportFps = it }
                                    },
                                    label = { Text(preset.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = BrandPinkContainer,
                                        selectedLabelColor = BrandPink,
                                        containerColor = StudioSurfaceHigh,
                                        labelColor = TextSecondary,
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = active,
                                        borderColor = StudioOutline,
                                        selectedBorderColor = BrandPink,
                                    ),
                                )
                            }
                        }

                        // Format Selector Cards
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ExportFormatCard(
                                title = "MP4",
                                subtitle = "H.264 HD",
                                icon = Icons.Rounded.Movie,
                                selected = selectedFormat == ExportFormat.MP4,
                                onClick = { selectedFormat = ExportFormat.MP4 },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("export_format_mp4"),
                            )
                            ExportFormatCard(
                                title = "GIF",
                                subtitle = "Looping",
                                icon = Icons.Rounded.Gif,
                                selected = selectedFormat == ExportFormat.GIF,
                                onClick = { selectedFormat = ExportFormat.GIF },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("export_format_gif"),
                            )
                            ExportFormatCard(
                                title = "Sprite",
                                subtitle = "PNG",
                                icon = Icons.Rounded.GridView,
                                selected = selectedFormat == ExportFormat.SPRITE_SHEET,
                                onClick = { selectedFormat = ExportFormat.SPRITE_SHEET },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("export_format_sprite"),
                            )
                            ExportFormatCard(
                                title = "TL",
                                subtitle = "Process",
                                icon = Icons.Rounded.Timelapse,
                                selected = selectedFormat == ExportFormat.TIMELAPSE,
                                onClick = { selectedFormat = ExportFormat.TIMELAPSE },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("export_format_timelapse"),
                            )
                        }

                        // Export scope toggle when project has multiple scenes
                        if (project.totalSceneCount > 1 && (selectedFormat == ExportFormat.MP4 || selectedFormat == ExportFormat.GIF)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilterChip(
                                    selected = exportAllScenes,
                                    onClick = { exportAllScenes = true },
                                    label = { Text("All ${project.totalSceneCount} Scenes") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = BrandPinkContainer,
                                        selectedLabelColor = BrandPink,
                                        containerColor = StudioSurfaceHigh,
                                        labelColor = TextSecondary,
                                    ),
                                    modifier = Modifier.weight(1f).testTag("export_scope_all_scenes"),
                                )
                                FilterChip(
                                    selected = !exportAllScenes,
                                    onClick = { exportAllScenes = false },
                                    label = { Text("This Scene Only") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = BrandPinkContainer,
                                        selectedLabelColor = BrandPink,
                                        containerColor = StudioSurfaceHigh,
                                        labelColor = TextSecondary,
                                    ),
                                    modifier = Modifier.weight(1f).testTag("export_scope_single_scene"),
                                )
                            }
                        }

                        // Resolution chips
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Resolution",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ExportResolution.entries.forEach { res ->
                                    val active = selectedRes == res
                                    FilterChip(
                                        selected = active,
                                        onClick = { selectedRes = res },
                                        label = {
                                            Text(
                                                text = res.label,
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = BrandPinkContainer,
                                            selectedLabelColor = BrandPink,
                                            containerColor = StudioSurfaceHigh,
                                            labelColor = TextSecondary,
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = active,
                                            borderColor = StudioOutline,
                                            selectedBorderColor = BrandPink,
                                        ),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }

                        // FPS Slider (video & GIF only)
                        AnimatedVisibility(visible = selectedFormat != ExportFormat.SPRITE_SHEET) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("Frame Rate", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                    Text(
                                        "$exportFps FPS",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontFamily = MonoFontFamily,
                                        color = BrandPink,
                                    )
                                }
                                Slider(
                                    value = exportFps.toFloat(),
                                    onValueChange = { exportFps = it.toInt() },
                                    valueRange = 4f..30f,
                                    steps = 25,
                                    colors = SliderDefaults.colors(
                                        thumbColor = BrandPink,
                                        activeTrackColor = BrandPink,
                                        inactiveTrackColor = StudioSurfaceHighest,
                                    ),
                                )
                            }
                        }

                        // Sprite Sheet Layout & Transparency options
                        AnimatedVisibility(visible = selectedFormat == ExportFormat.SPRITE_SHEET) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Sheet Layout", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    SpriteSheetLayout.entries.forEach { layout ->
                                        val active = spriteLayout == layout
                                        FilterChip(
                                            selected = active,
                                            onClick = { spriteLayout = layout },
                                            label = { Text(layout.label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = BrandPinkContainer,
                                                selectedLabelColor = BrandPink,
                                                containerColor = StudioSurfaceHigh,
                                                labelColor = TextSecondary,
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = active,
                                                borderColor = StudioOutline,
                                                selectedBorderColor = BrandPink,
                                            ),
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Transparent Background", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                    Switch(
                                        checked = transparentBg,
                                        onCheckedChange = { transparentBg = it },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = BrandPink,
                                        ),
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = selectedFormat == ExportFormat.MP4) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("Video Loop Repeats", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                    Text(
                                        "${loopCount}x (${"%.1f".format(effectiveDurationSec * loopCount)}s)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontFamily = MonoFontFamily,
                                        color = BrandPink,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(1, 2, 3, 4).forEach { count ->
                                        val active = loopCount == count
                                        FilterChip(
                                            selected = active,
                                            onClick = { loopCount = count },
                                            label = { Text("${count}x", fontFamily = MonoFontFamily) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = BrandPinkContainer,
                                                selectedLabelColor = BrandPink,
                                                containerColor = StudioSurfaceHigh,
                                                labelColor = TextSecondary,
                                            ),
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(visible = selectedFormat != ExportFormat.SPRITE_SHEET) {
                            OutlinedTextField(
                                value = watermark,
                                onValueChange = {
                                    watermark = it.take(28)
                                    onWatermarkChange(watermark)
                                },
                                label = { Text("Creator Watermark (optional)") },
                                placeholder = { Text("@yourhandle") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("export_watermark_input"),
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = BrandPink,
                                    unfocusedBorderColor = StudioOutline,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary,
                                ),
                            )
                        }

                        Button(
                            onClick = {
                                onStartExport(
                                    selectedFormat,
                                    selectedRes,
                                    exportFps,
                                    loopCount,
                                    spriteLayout,
                                    transparentBg,
                                    watermark,
                                    socialPreset.aspectOverride,
                                    exportAllScenes && !(exportTrimmedOnly && trimmedRange != null),
                                    exportTrimmedOnly && trimmedRange != null,
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("render_export_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                        ) {
                            Icon(
                                imageVector = when (selectedFormat) {
                                    ExportFormat.MP4 -> Icons.Rounded.Movie
                                    ExportFormat.GIF -> Icons.Rounded.Gif
                                    ExportFormat.SPRITE_SHEET -> Icons.Rounded.GridView
                                    ExportFormat.TIMELAPSE -> Icons.Rounded.Timelapse
                                },
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = when (selectedFormat) {
                                    ExportFormat.SPRITE_SHEET -> "Render Sprite Sheet (PNG)"
                                    ExportFormat.TIMELAPSE -> "Render Timelapse MP4"
                                    else -> "Render ${selectedFormat.extension.uppercase()}"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                            )
                        }
                    }

                    is ExportUiState.Rendering -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(BrandPinkContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = when (exportState.format) {
                                        ExportFormat.MP4 -> Icons.Rounded.Movie
                                        ExportFormat.GIF -> Icons.Rounded.Gif
                                        ExportFormat.SPRITE_SHEET -> Icons.Rounded.GridView
                                        ExportFormat.TIMELAPSE -> Icons.Rounded.Timelapse
                                    },
                                    contentDescription = null,
                                    tint = BrandPink,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                            Text(
                                text = "Encoding ${exportState.format.label}…",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                            )
                            LinearProgressIndicator(
                                progress = { exportState.progress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(99.dp)),
                                color = BrandPink,
                                trackColor = StudioSurfaceHighest,
                            )
                            Text(
                                text = "${(exportState.progress * 100).toInt()}%",
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = MonoFontFamily,
                                color = BrandPink,
                            )
                        }
                    }

                    is ExportUiState.Completed -> {
                        val movie = exportState.movie
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(StudioSuccess.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = StudioSuccess, modifier = Modifier.size(30.dp))
                            }
                            Text(
                                text = "Export Ready!",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary,
                            )
                            Text(
                                text = if (movie.format == ExportFormat.SPRITE_SHEET) {
                                    "PNG · ${movie.width}×${movie.height} · ${movie.formattedSize()}"
                                } else {
                                    "${movie.format.extension.uppercase()} · ${movie.width}×${movie.height} · ${movie.fps} fps · ${movie.formattedSize()}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = MonoFontFamily,
                                color = TextSecondary,
                            )

                            // Compact preview of rendered movie/GIF
                            MoviePreviewBox(
                                movie = movie,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(190.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(1.dp, StudioOutline, RoundedCornerShape(14.dp)),
                            )

                            galleryMessage?.let { msg ->
                                Text(msg, style = MaterialTheme.typography.bodySmall, color = StudioSuccess)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val res = Mp4Exporter.saveToGallery(context, movie.filePath, movie.format, movie.title)
                                        galleryMessage = res.fold(
                                            onSuccess = {
                                                val msg = "Saved to Gallery (${if (movie.format == ExportFormat.MP4 || movie.format == ExportFormat.TIMELAPSE) "Movies/WeAnimate" else "Pictures/WeAnimate"})"
                                                onGallerySaved(msg)
                                                msg
                                            },
                                            onFailure = { "Could not save: ${it.message}" },
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("export_save_gallery_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, StudioOutline),
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp), tint = TextPrimary)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Gallery", color = TextPrimary)
                                }
                                Button(
                                    onClick = {
                                        Mp4Exporter.shareExportedFile(context, movie.filePath, movie.format, movie.title)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("export_share_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Share", color = Color.White)
                                }
                            }
                        }
                    }

                    is ExportUiState.Error -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = StudioError, modifier = Modifier.size(44.dp))
                            Text("Export Failed", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(exportState.message, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Button(
                                onClick = onDismiss,
                                colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("Close", color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportFormatCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) BrandPinkContainer else StudioSurfaceHigh,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) BrandPink else StudioOutline,
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) BrandPink else TextSecondary,
                modifier = Modifier.size(24.dp),
            )
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1)
        }
    }
}

@Composable
fun MoviePreviewBox(
    movie: ExportedMovie,
    modifier: Modifier = Modifier,
) {
    val file = remember(movie.filePath) { File(movie.filePath) }
    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        if (!file.exists()) {
            Text("File missing", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            return@Box
        }
        if (movie.format == ExportFormat.MP4 || movie.format == ExportFormat.TIMELAPSE) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        val mc = MediaController(ctx)
                        mc.setAnchorView(this)
                        setMediaController(mc)
                        setVideoURI(Uri.fromFile(file))
                        setOnPreparedListener { mp ->
                            mp.isLooping = true
                            start()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        } else if (movie.format == ExportFormat.SPRITE_SHEET) {
            val bmp = remember(movie.filePath) {
                BitmapFactory.decodeFile(file.absolutePath)
            }
            if (bmp != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1F222B)),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = movie.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                Text("Preview unavailable", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                AndroidView(
                    factory = { ctx ->
                        ImageView(ctx).apply {
                            scaleType = ImageView.ScaleType.FIT_CENTER
                            runCatching {
                                val src = ImageDecoder.createSource(file)
                                val drawable = ImageDecoder.decodeDrawable(src)
                                setImageDrawable(drawable)
                                if (drawable is AnimatedImageDrawable) drawable.start()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                val bmp = remember(movie.thumbnailPath) {
                    movie.thumbnailPath?.let { BitmapFactory.decodeFile(it) }
                }
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = movie.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
