package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.HarmonyMode
import com.example.data.model.PaletteSet
import com.example.data.model.ProjectData
import com.example.engine.ColorHarmonyEngine
import com.example.ui.theme.BrandPink
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun PaletteSetsDialog(
    project: ProjectData,
    activeColorArgb: Long,
    savedPalette: List<Long>,
    paletteSets: List<PaletteSet>,
    onApplyPalette: (List<Long>) -> Unit,
    onSavePaletteSet: (name: String, colors: List<Long>) -> Unit,
    onDeletePaletteSet: (String) -> Unit,
    onGlobalRecolor: (fromArgb: Long, toArgb: Long, entireProject: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var harmonyMode by remember { mutableStateOf(HarmonyMode.COMPLEMENTARY) }
    var newName by remember { mutableStateOf("") }
    val usedColors = remember(project) {
        ColorHarmonyEngine.extractUsedColors(project).ifEmpty { listOf(activeColorArgb) }
    }
    var fromColor by remember { mutableLongStateOf(usedColors.firstOrNull() ?: activeColorArgb) }
    var toColor by remember { mutableLongStateOf(activeColorArgb) }
    var entireProject by remember { mutableStateOf(false) }

    val harmonyColors = remember(activeColorArgb, harmonyMode) {
        ColorHarmonyEngine.generateHarmony(activeColorArgb, harmonyMode)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .studioDialogWidth(maxWidth = 560.dp, horizontalPadding = 16.dp)
                .testTag("palette_sets_dialog"),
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
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = BrandPink)
                        Column {
                            Text("Palette Sets & Recolor", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("Themes, color harmonies & one-tap global swap", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                // Auto Harmony Generator
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, StudioOutline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Harmony Generator", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            HarmonyMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = harmonyMode == mode,
                                    onClick = { harmonyMode = mode },
                                    label = { Text(mode.label, maxLines = 1) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = BrandPink.copy(alpha = 0.22f),
                                        selectedLabelColor = BrandPink,
                                    ),
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                harmonyColors.forEach { argb ->
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(Color(argb))
                                            .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                                    )
                                }
                            }
                            Button(
                                onClick = { onApplyPalette(harmonyColors) },
                                colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                                shape = RoundedCornerShape(10.dp),
                            ) { Text("Load") }
                        }
                    }
                }

                // Global Color Swap / Recolor
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, StudioOutline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(18.dp))
                            Text("Global Recolor", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        Text("Pick color to replace (from scene):", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            usedColors.forEach { argb ->
                                val selected = fromColor == argb
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(if (selected) 28.dp else 22.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .border(if (selected) 2.5.dp else 1.dp, if (selected) Color.White else StudioOutline, CircleShape)
                                        .clickable { fromColor = argb },
                                )
                            }
                        }
                        Text("Replace with:", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            (listOf(activeColorArgb) + savedPalette).distinct().take(12).forEach { argb ->
                                val selected = toColor == argb
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(if (selected) 28.dp else 22.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .border(if (selected) 2.5.dp else 1.dp, if (selected) Color.White else StudioOutline, CircleShape)
                                        .clickable { toColor = argb },
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(if (entireProject) "All Layers" else "Active Layer", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                Switch(checked = entireProject, onCheckedChange = { entireProject = it }, colors = SwitchDefaults.colors(checkedTrackColor = BrandPink))
                            }
                            Button(
                                onClick = { onGlobalRecolor(fromColor, toColor, entireProject) },
                                colors = ButtonDefaults.buttonColors(containerColor = OnionPrevBlue),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("apply_recolor_button"),
                            ) { Text("Swap Color", color = Color(0xFF0B131C), fontWeight = FontWeight.Bold) }
                        }
                    }
                }

                HorizontalDivider(color = StudioOutline.copy(alpha = 0.6f))

                // Save current palette
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it.take(18) },
                        placeholder = { Text("Save current palette as…", color = TextSecondary) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BrandPink,
                            unfocusedBorderColor = StudioOutline,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            onSavePaletteSet(newName, savedPalette.take(8))
                            newName = ""
                        },
                        enabled = newName.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Save") }
                }

                // Saved & built-in palette cards
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    paletteSets.forEach { set ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onApplyPalette(set.colors) },
                            shape = RoundedCornerShape(12.dp),
                            color = StudioSurfaceHigh,
                            border = BorderStroke(1.dp, StudioOutline),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(set.name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = Color.White)
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        set.colors.forEach { argb ->
                                            Box(
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(argb)),
                                            )
                                        }
                                    }
                                }
                                if (!set.isBuiltIn) {
                                    IconButton(onClick = { onDeletePaletteSet(set.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete palette", tint = TextSecondary)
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
