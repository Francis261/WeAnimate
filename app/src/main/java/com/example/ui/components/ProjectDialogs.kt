package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.CanvasPreset
import com.example.data.model.ExportFormat
import com.example.data.model.ExportedMovie
import com.example.data.model.ProjectData
import com.example.data.model.ProjectTemplate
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

private val PaperPresets = listOf(
    0xFFFFFFFF to "White",
    0xFFFFFBF2 to "Cream",
    0xFF1A1D24 to "Dark",
    0xFFEFF6FF to "Sketch Blue",
)

@Composable
fun NewProjectDialog(
    onDismiss: () -> Unit,
    onCreate: (title: String, preset: CanvasPreset, fps: Int, bgArgb: Long, frameCount: Int, template: ProjectTemplate) -> Unit,
) {
    var title by remember { mutableStateOf("My Cartoon") }
    var template by remember { mutableStateOf(ProjectTemplate.BLANK) }
    var preset by remember { mutableStateOf(CanvasPreset.SQUARE) }
    var fps by remember { mutableIntStateOf(12) }
    var bgColor by remember { mutableLongStateOf(0xFFFFFFFF) }
    var frames by remember { mutableIntStateOf(8) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.studioDialogSize(maxWidth = 540.dp, maxHeight = 760.dp, horizontalPadding = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("New Animation", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Project Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_project_title_input"),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandPink,
                        unfocusedBorderColor = StudioOutline,
                        focusedLabelColor = BrandPink,
                        cursorColor = BrandPink,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                )

                // Starter Template selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Starter Template", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ProjectTemplate.entries.forEach { tpl ->
                            val selected = template == tpl
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    template = tpl
                                    fps = tpl.defaultFps
                                    frames = tpl.defaultFrames
                                },
                                label = { Text(tpl.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BrandPinkContainer,
                                    selectedLabelColor = BrandPink,
                                    containerColor = StudioSurfaceHigh,
                                    labelColor = TextSecondary,
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = StudioOutline,
                                    selectedBorderColor = BrandPink,
                                ),
                            )
                        }
                    }
                    Text(
                        text = template.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                }

                // Aspect ratio chips
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Canvas Format", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CanvasPreset.entries.forEach { p ->
                            val selected = preset == p
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { preset = p },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) BrandPinkContainer else StudioSurfaceHigh,
                                border = BorderStroke(1.dp, if (selected) BrandPink else StudioOutline),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = p.label.substringBefore(" "),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) BrandPink else TextSecondary,
                                        fontFamily = MonoFontFamily,
                                    )
                                }
                            }
                        }
                    }
                }

                // FPS slider
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Frames Per Second", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text("$fps FPS", style = MaterialTheme.typography.titleSmall, fontFamily = MonoFontFamily, color = BrandPink)
                    }
                    Slider(
                        value = fps.toFloat(),
                        onValueChange = { fps = it.toInt() },
                        valueRange = 6f..30f,
                        steps = 23,
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink, inactiveTrackColor = StudioSurfaceHighest),
                    )
                }

                // Paper color swatches
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Background Paper", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PaperPresets.forEach { (hex, label) ->
                            val selected = bgColor == hex
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) BrandPink else StudioOutline,
                                        shape = CircleShape,
                                    )
                                    .padding(4.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex))
                                    .clickable { bgColor = hex },
                            )
                        }
                    }
                }

                // Initial frames count
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Starting Frames", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text("$frames frames", style = MaterialTheme.typography.titleSmall, fontFamily = MonoFontFamily, color = BrandPink)
                    }
                    Slider(
                        value = frames.toFloat(),
                        onValueChange = { frames = it.toInt() },
                        valueRange = 4f..24f,
                        steps = 19,
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink, inactiveTrackColor = StudioSurfaceHighest),
                    )
                }

                Button(
                    onClick = { onCreate(title.ifBlank { "Untitled" }, preset, fps, bgColor, frames, template) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("create_project_confirm_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                ) {
                    Text("Create Animation", style = MaterialTheme.typography.labelLarge, color = Color.White)
                }
            }
        }
    }
}

@Composable
fun ProjectSettingsDialog(
    project: ProjectData,
    stylusOnlyMode: Boolean = false,
    onStylusOnlyChange: (Boolean) -> Unit = {},
    pressureCurve: Float = 1f,
    onPressureCurveChange: (Float) -> Unit = {},
    audioScrubEnabled: Boolean = false,
    onAudioScrubChange: (Boolean) -> Unit = {},
    onExportBackup: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (title: String, fps: Int, bgArgb: Long, showGrid: Boolean) -> Unit,
) {
    var title by remember(project.title) { mutableStateOf(project.title) }
    var fps by remember(project.fps) { mutableIntStateOf(project.fps) }
    var bgColor by remember(project.backgroundColorArgb) { mutableLongStateOf(project.backgroundColorArgb) }
    var showGrid by remember(project.showGrid) { mutableStateOf(project.showGrid) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.studioDialogSize(maxWidth = 520.dp, maxHeight = 760.dp, horizontalPadding = 16.dp),
            shape = RoundedCornerShape(22.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Canvas Settings", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandPink,
                        unfocusedBorderColor = StudioOutline,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                )
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Frame Rate (FPS)", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text("$fps FPS", fontFamily = MonoFontFamily, color = BrandPink, fontWeight = FontWeight.SemiBold)
                    }
                    Slider(
                        value = fps.toFloat(),
                        onValueChange = { fps = it.toInt() },
                        valueRange = 1f..60f,
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Reference Grid Overlay", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Switch(
                        checked = showGrid,
                        onCheckedChange = { showGrid = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = BrandPink),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Stylus-Only Mode", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text("Fingers pan canvas; stylus draws", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    Switch(
                        checked = stylusOnlyMode,
                        onCheckedChange = onStylusOnlyChange,
                        modifier = Modifier.testTag("stylus_only_switch"),
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = BrandPink),
                    )
                }
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Pressure Curve", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        val feel = when {
                            pressureCurve < 0.85f -> "Soft"
                            pressureCurve > 1.2f -> "Firm"
                            else -> "Linear"
                        }
                        Text("${"%.2f".format(pressureCurve)} · $feel", fontFamily = MonoFontFamily, color = BrandPink, fontWeight = FontWeight.SemiBold)
                    }
                    Slider(
                        value = pressureCurve,
                        onValueChange = onPressureCurveChange,
                        valueRange = 0.5f..2.0f,
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Audio Scrub Tick", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text("Play soft click while stepping frames", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    Switch(
                        checked = audioScrubEnabled,
                        onCheckedChange = onAudioScrubChange,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = BrandPink),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PaperPresets.forEach { (hex, _) ->
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .border(if (bgColor == hex) 2.5.dp else 1.dp, if (bgColor == hex) BrandPink else StudioOutline, CircleShape)
                                .padding(4.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .clickable { bgColor = hex },
                        )
                    }
                }
                if (onExportBackup != null) {
                    OutlinedButton(
                        onClick = onExportBackup,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, StudioOutline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_export_backup_button"),
                    ) {
                        Icon(Icons.Rounded.Archive, contentDescription = null, tint = BrandPink, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Export Editable Backup (.weanim)", color = TextPrimary, style = MaterialTheme.typography.labelLarge)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onSave(title, fps, bgColor, showGrid) },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("Apply", color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
fun RenameProjectDialog(
    currentTitle: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember(currentTitle) { mutableStateOf(currentTitle) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioSurface,
        title = { Text("Rename Animation", color = TextPrimary) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = BrandPink,
                    unfocusedBorderColor = StudioOutline,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                ),
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name) },
                colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
            ) { Text("Save", color = Color.White) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        },
    )
}

@Composable
fun AddTextElementDialog(
    initialText: String = "",
    isEditing: Boolean = false,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit,
) {
    var text by remember(initialText, isEditing) { mutableStateOf(initialText) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioSurface,
        title = { Text(if (isEditing) "Edit Text" else "Add Text to Frame", color = TextPrimary) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("BAM! / Zzz / Hi!") },
                singleLine = false,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth().testTag("text_dialog_input"),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = BrandPink,
                    unfocusedBorderColor = StudioOutline,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                ),
            )
        },
        confirmButton = {
            Button(
                onClick = { onAdd(text) },
                colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                enabled = text.isNotBlank(),
                modifier = Modifier.testTag("text_dialog_confirm"),
            ) { Text(if (isEditing) "Save Text" else "Add Text", color = Color.White) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        },
    )
}

@Composable
fun MoviePlayerDialog(
    movie: ExportedMovie,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var saveStatus by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.studioDialogSize(maxWidth = 640.dp, maxHeight = 760.dp, horizontalPadding = 18.dp),
            shape = RoundedCornerShape(24.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(movie.title, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                        Text(
                            "${movie.format.extension.uppercase()} · ${movie.width}×${movie.height} · ${movie.fps} fps · ${movie.formattedSize()}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = MonoFontFamily,
                            color = TextSecondary,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                MoviePreviewBox(
                    movie = movie,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(270.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, StudioOutline, RoundedCornerShape(16.dp)),
                )

                saveStatus?.let { msg ->
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = StudioSuccess)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            val res = Mp4Exporter.saveToGallery(context, movie.filePath, movie.format, movie.title)
                            saveStatus = res.fold(
                                onSuccess = { "Saved to Gallery" },
                                onFailure = { "Save failed: ${it.message}" },
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, StudioOutline),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp), tint = TextPrimary)
                        Spacer(Modifier.width(4.dp))
                        Text("Save", color = TextPrimary)
                    }
                    Button(
                        onClick = {
                            Mp4Exporter.shareExportedFile(context, movie.filePath, movie.format, movie.title)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                        Spacer(Modifier.width(4.dp))
                        Text("Share", color = Color.White)
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(StudioSurfaceHigh),
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete Movie", tint = StudioError)
                    }
                }
            }
        }
    }
}
