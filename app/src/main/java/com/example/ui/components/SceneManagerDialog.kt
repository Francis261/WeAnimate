package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BurstMode
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ControlPointDuplicate
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.ProjectData
import com.example.data.model.SceneData
import com.example.data.model.SceneTransition
import com.example.ui.theme.BrandPink
import com.example.ui.theme.BrandPinkContainer
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.StudioSurfaceHighest
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private val SceneBgPresets = listOf(
    0xFFFFFFFFL to "Paper",
    0xFFEBF5FFL to "Day Sky",
    0xFFFFE5D0L to "Sunset",
    0xFF14182BL to "Night",
    0xFF1E2D24L to "Forest",
    0xFF2B221EL to "Room",
    0xFF16161DL to "Studio",
)

@Composable
fun SceneManagerDialog(
    project: ProjectData,
    onSelectScene: (Int) -> Unit,
    onAddScene: (name: String, frameCount: Int, fps: Int, bgArgb: Long, copyBgLayers: Boolean) -> Unit,
    onDuplicateScene: (Int) -> Unit,
    onRenameScene: (Int, String) -> Unit,
    onUpdateSceneBg: (Int, Long) -> Unit,
    onMoveScene: (Int, Int) -> Unit,
    onDeleteScene: (Int) -> Unit,
    onUpdateSceneTransition: (Int, SceneTransition, Int) -> Unit = { _, _, _ -> },
    onUpdateSceneAudioMix: (Int, Long, Long, Float) -> Unit = { _, _, _, _ -> },
    onDismiss: () -> Unit,
) {
    val scenes = remember(project, project.scenes, project.activeSceneIndex, project.frameCount, project.backgroundColorArgb, project.layers) {
        project.normalizedScenes()
    }
    val activeIdx = project.activeSceneIndex.coerceIn(0, scenes.lastIndex)

    var newSceneName by remember(scenes.size) { mutableStateOf("Scene ${scenes.size + 1}") }
    var newFrameCount by remember { mutableIntStateOf(8) }
    var newFps by remember(project.fps) { mutableIntStateOf(project.fps) }
    var newBgArgb by remember(project.backgroundColorArgb) { mutableLongStateOf(project.backgroundColorArgb) }
    var copyBgLayers by remember { mutableStateOf(false) }

    var renameTargetIdx by remember { mutableStateOf<Int?>(null) }
    var renameText by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f)
                .testTag("scene_manager_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioSurfaceHigh)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(OnionPrevBlue.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Movie, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(21.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Scenes Manager",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                            )
                            Text(
                                text = "${scenes.size} scene${if (scenes.size == 1) "" else "s"} · ${project.totalFramesAcrossAllScenes} total frames",
                                color = TextSecondary,
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("scene_manager_close")) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Concept quick guide: Scene vs Frame vs Keyframe
                    item(key = "concept_guide") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = StudioSurfaceHigh,
                            border = BorderStroke(1.dp, StudioOutline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ConceptBadge(
                                    icon = Icons.Rounded.Movie,
                                    accent = OnionPrevBlue,
                                    title = "Scene",
                                    desc = "Separate setting & timeline",
                                    modifier = Modifier.weight(1f),
                                )
                                ConceptBadge(
                                    icon = Icons.Rounded.BurstMode,
                                    accent = BrandPink,
                                    title = "Frame",
                                    desc = "1 moment of drawing",
                                    modifier = Modifier.weight(1f),
                                )
                                ConceptBadge(
                                    icon = Icons.Rounded.Diamond,
                                    accent = Color(0xFFFFD166),
                                    title = "Keyframe",
                                    desc = "Pose / motion change",
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    // Existing Scenes list
                    itemsIndexed(scenes, key = { idx, s -> "${s.id}_$idx" }) { idx, scene ->
                        val isActive = idx == activeIdx
                        SceneRowCard(
                            index = idx,
                            scene = scene,
                            isActive = isActive,
                            canMoveUp = idx > 0,
                            canMoveDown = idx < scenes.lastIndex,
                            canDelete = scenes.size > 1,
                            onSelect = {
                                onSelectScene(idx)
                                onDismiss()
                            },
                            onMoveUp = { onMoveScene(idx, idx - 1) },
                            onMoveDown = { onMoveScene(idx, idx + 1) },
                            onRename = {
                                renameTargetIdx = idx
                                renameText = scene.name
                            },
                            onDuplicate = { onDuplicateScene(idx) },
                            onDelete = { onDeleteScene(idx) },
                            onCycleBg = {
                                val curBgIdx = SceneBgPresets.indexOfFirst { it.first == scene.backgroundColorArgb }
                                val nextBg = SceneBgPresets[(curBgIdx + 1) % SceneBgPresets.size].first
                                onUpdateSceneBg(idx, nextBg)
                            },
                            onUpdateTransition = { tr, frames -> onUpdateSceneTransition(idx, tr, frames) },
                            onUpdateAudioMix = { fIn, fOut, sfxVol -> onUpdateSceneAudioMix(idx, fIn, fOut, sfxVol) },
                        )
                    }

                    item(key = "divider_add_scene") {
                        HorizontalDivider(color = StudioOutline, modifier = Modifier.padding(vertical = 4.dp))
                    }

                    // Create New Scene Card
                    item(key = "create_scene_card") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = StudioSurfaceHigh,
                            border = BorderStroke(1.dp, OnionPrevBlue.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth().testTag("add_scene_card"),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(18.dp))
                                    Text("Add New Scene", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }

                                OutlinedTextField(
                                    value = newSceneName,
                                    onValueChange = { newSceneName = it.take(28) },
                                    label = { Text("Scene name", color = TextSecondary, fontSize = 12.sp) },
                                    placeholder = { Text("e.g., Enters Room", color = TextSecondary) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("new_scene_name_input"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = OnionPrevBlue,
                                        unfocusedBorderColor = StudioOutline,
                                        focusedTextColor = TextPrimary,
                                        unfocusedTextColor = TextPrimary,
                                    ),
                                )

                                // Frame count & FPS steppers
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    StepperChip(
                                        label = "Frames",
                                        value = "$newFrameCount",
                                        onMinus = { newFrameCount = (newFrameCount - 2).coerceAtLeast(2) },
                                        onPlus = { newFrameCount = (newFrameCount + 2).coerceAtMost(48) },
                                        modifier = Modifier.weight(1f),
                                    )
                                    StepperChip(
                                        label = "FPS",
                                        value = "$newFps",
                                        onMinus = { newFps = (newFps - 2).coerceAtLeast(4) },
                                        onPlus = { newFps = (newFps + 2).coerceAtMost(30) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }

                                // Background preset swatches
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Scene Background", color = TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        SceneBgPresets.forEach { (argb, label) ->
                                            val selected = newBgArgb == argb
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable { newBgArgb = argb }
                                                    .padding(4.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(30.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(argb))
                                                        .border(
                                                            width = if (selected) 2.5.dp else 1.dp,
                                                            color = if (selected) OnionPrevBlue else StudioOutline,
                                                            shape = CircleShape,
                                                        ),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    if (selected) {
                                                        val checkTint = if (argb == 0xFFFFFFFFL || argb == 0xFFEBF5FFL || argb == 0xFFFFE5D0L) Color(0xFF101828) else Color.White
                                                        Icon(Icons.Rounded.Check, contentDescription = null, tint = checkTint, modifier = Modifier.size(16.dp))
                                                    }
                                                }
                                                Spacer(Modifier.height(2.dp))
                                                Text(label, color = if (selected) OnionPrevBlue else TextSecondary, fontSize = 9.5.sp)
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                                        Text("Copy current BG image layer", color = TextSecondary, fontSize = 12.sp)
                                    }
                                    Switch(
                                        checked = copyBgLayers,
                                        onCheckedChange = { copyBgLayers = it },
                                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = OnionPrevBlue),
                                    )
                                }

                                Button(
                                    onClick = {
                                        onAddScene(
                                            newSceneName.ifBlank { "Scene ${scenes.size + 1}" },
                                            newFrameCount,
                                            newFps,
                                            newBgArgb,
                                            copyBgLayers,
                                        )
                                        onDismiss()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("create_scene_confirm_btn"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = OnionPrevBlue),
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, tint = Color(0xFF06131C), modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Create & Switch to Scene",
                                        color = Color(0xFF06131C),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (renameTargetIdx != null) {
        val target = renameTargetIdx!!
        AlertDialog(
            onDismissRequest = { renameTargetIdx = null },
            containerColor = StudioSurfaceHigh,
            title = { Text("Rename Scene", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it.take(28) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OnionPrevBlue,
                        unfocusedBorderColor = StudioOutline,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameScene(target, renameText)
                        renameTargetIdx = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = OnionPrevBlue),
                ) {
                    Text("Save", color = Color(0xFF06131C), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTargetIdx = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun ConceptBadge(
    icon: ImageVector,
    accent: Color,
    title: String,
    desc: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.11f))
            .padding(horizontal = 6.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
        Text(title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
        Text(desc, color = TextSecondary, fontSize = 9.sp, maxLines = 2, lineHeight = 11.sp)
    }
}

@Composable
private fun SceneRowCard(
    index: Int,
    scene: SceneData,
    isActive: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    canDelete: Boolean,
    onSelect: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onCycleBg: () -> Unit,
    onUpdateTransition: (SceneTransition, Int) -> Unit,
    onUpdateAudioMix: (Long, Long, Float) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isActive) OnionPrevBlue.copy(alpha = 0.14f) else StudioSurfaceHigh,
        border = BorderStroke(if (isActive) 1.5.dp else 1.dp, if (isActive) OnionPrevBlue else StudioOutline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("scene_row_$index"),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color(scene.backgroundColorArgb))
                        .border(1.dp, StudioOutline, RoundedCornerShape(9.dp))
                        .clickable(onClick = onCycleBg),
                    contentAlignment = Alignment.Center,
                ) {
                    val numColor = if (scene.backgroundColorArgb == 0xFFFFFFFFL || scene.backgroundColorArgb == 0xFFEBF5FFL || scene.backgroundColorArgb == 0xFFFFE5D0L) {
                        Color(0xFF101828)
                    } else Color.White
                    Text("${index + 1}", color = numColor, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = scene.name,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isActive) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(StudioSuccess.copy(alpha = 0.22f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text("ACTIVE", color = StudioSuccess, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Text(
                        text = "${scene.frameCount} frames · ${scene.layers.size}L · ${scene.fps}fps · ${scene.formattedShortDuration()}",
                        color = TextSecondary,
                        fontFamily = MonoFontFamily,
                        fontSize = 10.5.sp,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move scene up", tint = if (canMoveUp) TextSecondary else TextSecondary.copy(alpha = 0.3f), modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move scene down", tint = if (canMoveDown) TextSecondary else TextSecondary.copy(alpha = 0.3f), modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onRename) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Rename scene", tint = TextSecondary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDuplicate) {
                    Icon(Icons.Rounded.ControlPointDuplicate, contentDescription = "Duplicate scene", tint = TextSecondary, modifier = Modifier.size(17.dp))
                }
                IconButton(onClick = onDelete, enabled = canDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete scene", tint = if (canDelete) StudioError else TextSecondary.copy(alpha = 0.3f), modifier = Modifier.size(18.dp))
                }
            }

            if (isActive) {
                HorizontalDivider(color = StudioOutline.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 6.dp))
                Text("Transition Out", color = TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    SceneTransition.entries.forEach { tr ->
                        val selected = scene.transitionOut == tr
                        Surface(
                            onClick = { onUpdateTransition(tr, scene.transitionFrames) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) BrandPinkContainer else StudioSurfaceHighest,
                            border = BorderStroke(1.dp, if (selected) BrandPink else StudioOutline),
                        ) {
                            Text(
                                text = tr.label,
                                color = if (selected) BrandPink else TextSecondary,
                                fontSize = 10.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
                if (scene.transitionOut != SceneTransition.CUT) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Transition Length", color = TextSecondary, fontSize = 10.5.sp)
                        Text("${scene.transitionFrames}f", color = BrandPink, fontFamily = MonoFontFamily, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = scene.transitionFrames.toFloat(),
                        onValueChange = { onUpdateTransition(scene.transitionOut, it.toInt().coerceIn(2, 12)) },
                        valueRange = 2f..12f,
                        steps = 9,
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink, inactiveTrackColor = StudioOutline),
                    )
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("SFX Master Volume", color = TextSecondary, fontSize = 10.5.sp)
                    Text("${(scene.sfxMasterVolume * 100).toInt()}%", color = OnionPrevBlue, fontFamily = MonoFontFamily, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = scene.sfxMasterVolume.coerceIn(0f, 1f),
                    onValueChange = { onUpdateAudioMix(scene.audioFadeInMs, scene.audioFadeOutMs, it) },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(thumbColor = OnionPrevBlue, activeTrackColor = OnionPrevBlue, inactiveTrackColor = StudioOutline),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StepperChip(
                        label = "Fade In",
                        value = "${scene.audioFadeInMs}ms",
                        onMinus = { onUpdateAudioMix((scene.audioFadeInMs - 250L).coerceAtLeast(0L), scene.audioFadeOutMs, scene.sfxMasterVolume) },
                        onPlus = { onUpdateAudioMix((scene.audioFadeInMs + 250L).coerceAtMost(3000L), scene.audioFadeOutMs, scene.sfxMasterVolume) },
                        modifier = Modifier.weight(1f),
                    )
                    StepperChip(
                        label = "Fade Out",
                        value = "${scene.audioFadeOutMs}ms",
                        onMinus = { onUpdateAudioMix(scene.audioFadeInMs, (scene.audioFadeOutMs - 250L).coerceAtLeast(0L), scene.sfxMasterVolume) },
                        onPlus = { onUpdateAudioMix(scene.audioFadeInMs, (scene.audioFadeOutMs + 250L).coerceAtMost(3000L), scene.sfxMasterVolume) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun StepperChip(
    label: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = StudioSurfaceHighest,
        border = BorderStroke(1.dp, StudioOutline),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = onMinus) {
                Text("−", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(value, color = TextPrimary, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(label, color = TextSecondary, fontSize = 9.5.sp)
            }
            TextButton(onClick = onPlus) {
                Text("+", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
