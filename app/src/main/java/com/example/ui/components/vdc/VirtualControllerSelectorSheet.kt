package com.example.ui.components.vdc

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ControlPointDuplicate
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ControllerAction
import com.example.data.model.ControllerPreset
import com.example.data.model.ControllerType
import com.example.data.model.VirtualControllerStore
import com.example.engine.ControllerPresetManager
import com.example.engine.DrawingControllerManager
import com.example.ui.theme.BrandPink
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private fun controllerIcon(type: ControllerType): ImageVector = when (type) {
    ControllerType.JOYSTICK -> Icons.Rounded.Gamepad
    ControllerType.MOUSE -> Icons.Rounded.Mouse
    ControllerType.TOUCHPAD -> Icons.Rounded.TouchApp
    ControllerType.DIRECTIONAL -> Icons.Rounded.OpenWith
    ControllerType.PRECISION -> Icons.Rounded.GpsFixed
    ControllerType.HYBRID -> Icons.Rounded.DashboardCustomize
}

/**
 * Main "Drawing Controller" hub modal bottom sheet exposing:
 * - Controllers tab (all 6 types with icons, preview illustrations, Configure, Enable/Disable)
 * - Presets tab (7 built-in + custom CRUD: save, rename/edit, duplicate, delete, restore defaults)
 * - Universal & Assist tab (shared settings across all controllers + raw/processed stroke assistance)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VirtualControllerSelectorSheet(
    manager: DrawingControllerManager,
    store: VirtualControllerStore,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeTab by remember { mutableIntStateOf(0) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var editingPreset by remember { mutableStateOf<ControllerPreset?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Gamepad, contentDescription = null, tint = BrandPink, modifier = Modifier.size(22.dp))
                    Column {
                        Text("Drawing Controller", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                        Text(
                            if (store.enabled) "${store.selectedType.displayName} active" else "Disabled — touch drawing active",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (store.enabled) BrandPink else TextSecondary,
                        )
                    }
                }
                Switch(
                    checked = store.enabled,
                    onCheckedChange = { manager.setEnabled(it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = BrandPink),
                    modifier = Modifier.testTag("vdc_master_enable_switch"),
                )
            }

            // Tab pills
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("Controllers", "Presets", "Universal & Assist").forEachIndexed { idx, label ->
                    val sel = activeTab == idx
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (sel) BrandPink.copy(alpha = 0.22f) else StudioSurfaceHigh,
                        border = BorderStroke(1.dp, if (sel) BrandPink else StudioOutline),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { activeTab = idx }
                            .testTag("vdc_tab_$idx"),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (sel) Color.White else TextSecondary,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = StudioOutline.copy(alpha = 0.5f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(410.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (activeTab) {
                    0 -> ControllersTabContent(manager, store)
                    1 -> PresetsTabContent(
                        manager = manager,
                        store = store,
                        onOpenSave = { showSavePresetDialog = true },
                        onOpenEdit = { editingPreset = it },
                    )
                    else -> UniversalAndAssistTabContent(manager, store)
                }
            }
        }
    }

    if (showSavePresetDialog) {
        PresetEditorDialog(
            title = "Save Controller Preset",
            initialName = "${store.selectedType.shortName} Custom",
            initialDesc = "Custom ${store.selectedType.displayName} setup",
            onConfirm = { name, desc ->
                manager.saveCurrentAsPreset(name, desc)
                showSavePresetDialog = false
            },
            onDismiss = { showSavePresetDialog = false },
        )
    }
    editingPreset?.let { preset ->
        PresetEditorDialog(
            title = "Edit Preset",
            initialName = preset.name,
            initialDesc = preset.description,
            onConfirm = { name, desc ->
                manager.renamePreset(preset.id, name, desc)
                editingPreset = null
            },
            onDismiss = { editingPreset = null },
        )
    }
}

@Composable
private fun ControllersTabContent(
    manager: DrawingControllerManager,
    store: VirtualControllerStore,
) {
    ControllerType.entries.forEach { type ->
        val isSelected = store.selectedType == type
        val isActiveNow = store.enabled && isSelected
        val themeAccent = when (type) {
            ControllerType.JOYSTICK -> Color(store.joystick.theme.accentArgb)
            ControllerType.MOUSE -> Color(store.mouse.theme.accentArgb)
            ControllerType.TOUCHPAD -> Color(store.touchpad.theme.accentArgb)
            ControllerType.DIRECTIONAL -> Color(store.directional.theme.accentArgb)
            ControllerType.PRECISION -> Color(store.precision.theme.accentArgb)
            ControllerType.HYBRID -> Color(store.hybrid.theme.accentArgb)
        }
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (isActiveNow) themeAccent.copy(alpha = 0.14f) else StudioSurfaceHigh,
            border = BorderStroke(if (isActiveNow) 1.5.dp else 1.dp, if (isActiveNow) themeAccent else StudioOutline),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { manager.selectController(type, enableNow = true) }
                .testTag("vdc_select_card_${type.name.lowercase()}"),
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Mini custom preview illustration
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0E1017)),
                    contentAlignment = Alignment.Center,
                ) {
                    ControllerMiniIllustration(type, themeAccent)
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(controllerIcon(type), contentDescription = null, tint = themeAccent, modifier = Modifier.size(14.dp))
                        Text(type.displayName, style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Text(type.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary, fontSize = 11.sp, lineHeight = 14.sp)
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isActiveNow) themeAccent else Color(0xFF252836),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                if (isActiveNow) manager.setEnabled(false)
                                else manager.selectController(type, enableNow = true)
                            },
                    ) {
                        Text(
                            if (isActiveNow) "Active" else "Enable",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isActiveNow) Color(0xFF0D0D12) else Color.White,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, StudioOutline),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { manager.activeSettingsSheetType = type }
                            .testTag("vdc_configure_${type.name.lowercase()}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Configure ${type.displayName}", tint = themeAccent, modifier = Modifier.size(12.dp))
                            Text("Config", fontSize = 10.sp, color = TextPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ControllerMiniIllustration(type: ControllerType, accent: Color) {
    Canvas(modifier = Modifier.size(34.dp)) {
        val c = Offset(size.width * 0.5f, size.height * 0.5f)
        val r = size.minDimension * 0.42f
        when (type) {
            ControllerType.JOYSTICK -> {
                drawCircle(accent.copy(alpha = 0.45f), r, c, style = Stroke(2.dp.toPx()))
                drawCircle(accent, r * 0.42f, c + Offset(r * 0.2f, -r * 0.15f))
            }
            ControllerType.MOUSE -> {
                drawRoundRect(accent.copy(alpha = 0.45f), Offset(c.x - r * 0.65f, c.y - r * 0.9f), androidx.compose.ui.geometry.Size(r * 1.3f, r * 1.8f), androidx.compose.ui.geometry.CornerRadius(r * 0.65f), style = Stroke(2.dp.toPx()))
                drawLine(accent, Offset(c.x, c.y - r * 0.9f), Offset(c.x, c.y - r * 0.1f), 2.dp.toPx())
            }
            ControllerType.TOUCHPAD -> {
                drawRoundRect(accent.copy(alpha = 0.25f), Offset(c.x - r, c.y - r * 0.68f), androidx.compose.ui.geometry.Size(r * 2f, r * 1.36f), androidx.compose.ui.geometry.CornerRadius(6f))
                drawRoundRect(accent, Offset(c.x - r, c.y - r * 0.68f), androidx.compose.ui.geometry.Size(r * 2f, r * 1.36f), androidx.compose.ui.geometry.CornerRadius(6f), style = Stroke(1.8.dp.toPx()))
                drawCircle(Color.White, 3.dp.toPx(), c + Offset(r * 0.35f, -r * 0.1f))
            }
            ControllerType.DIRECTIONAL -> {
                for (dx in -1..1) for (dy in -1..1) {
                    if (dx == 0 && dy == 0) continue
                    drawCircle(accent.copy(alpha = if (dx == 0 || dy == 0) 0.9f else 0.45f), 3.dp.toPx(), c + Offset(dx * r * 0.68f, dy * r * 0.68f))
                }
            }
            ControllerType.PRECISION -> {
                drawCircle(accent, r * 0.7f, c, style = Stroke(1.8.dp.toPx()))
                drawLine(accent, Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1.4.dp.toPx())
                drawLine(accent, Offset(c.x, c.y - r), Offset(c.x, c.y + r), 1.4.dp.toPx())
                drawCircle(Color.White, 2.dp.toPx(), c)
            }
            ControllerType.HYBRID -> {
                drawCircle(accent, r * 0.42f, Offset(c.x - r * 0.45f, c.y))
                drawRoundRect(accent.copy(alpha = 0.65f), Offset(c.x + r * 0.12f, c.y - r * 0.45f), androidx.compose.ui.geometry.Size(r * 0.85f, r * 0.9f), androidx.compose.ui.geometry.CornerRadius(4f))
            }
        }
    }
}

@Composable
private fun PresetsTabContent(
    manager: DrawingControllerManager,
    store: VirtualControllerStore,
    onOpenSave: () -> Unit,
    onOpenEdit: (ControllerPreset) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = onOpenSave,
            colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
            modifier = Modifier.weight(1f).testTag("vdc_save_preset_btn"),
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Save Current", fontSize = 12.sp, color = Color.White)
        }
        OutlinedButton(
            onClick = { manager.restoreDefaultPresets() },
            border = BorderStroke(1.dp, StudioOutline),
            modifier = Modifier.testTag("vdc_restore_defaults_btn"),
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text("Defaults", fontSize = 12.sp, color = TextPrimary)
        }
    }

    val all = ControllerPresetManager.allPresets(store)
    all.forEach { preset ->
        val active = store.activePresetId == preset.id
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (active) BrandPink.copy(alpha = 0.16f) else StudioSurfaceHigh,
            border = BorderStroke(1.dp, if (active) BrandPink else StudioOutline),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { manager.applyPreset(preset) }
                .testTag("vdc_preset_${preset.id}"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = if (preset.isBuiltIn) OnionPrevBlue else BrandPink, modifier = Modifier.size(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(preset.name, style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                    Text("${preset.controllerType.shortName} · ${preset.description}", fontSize = 11.sp, color = TextSecondary, lineHeight = 14.sp)
                }
                IconButton(onClick = { manager.duplicatePreset(preset) }) {
                    Icon(Icons.Rounded.ControlPointDuplicate, contentDescription = "Duplicate Preset", tint = TextSecondary, modifier = Modifier.size(16.dp))
                }
                if (!preset.isBuiltIn) {
                    IconButton(onClick = { onOpenEdit(preset) }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit Preset", tint = TextSecondary, modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = { manager.deletePreset(preset.id) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete Preset", tint = Color(0xFFFF6B6B), modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun UniversalAndAssistTabContent(
    manager: DrawingControllerManager,
    store: VirtualControllerStore,
) {
    val u = store.universal
    val a = store.strokeAssistance
    VdcSectionHeader("Universal Controller Settings", BrandPink)
    VdcSliderRow("Global Scale", "${(u.scale * 100).toInt()}%", u.scale, 0.7f..1.35f, BrandPink) { v -> manager.updateUniversal { it.copy(scale = v) } }
    VdcSliderRow("Global Opacity", "${(u.opacity * 100).toInt()}%", u.opacity, 0.35f..1f, BrandPink) { v -> manager.updateUniversal { it.copy(opacity = v) } }
    VdcSliderRow("Auto-Hide Idle", if (u.autoHideSeconds == 0) "Off" else "${u.autoHideSeconds}s", u.autoHideSeconds.toFloat(), 0f..15f, BrandPink) { v -> manager.updateUniversal { it.copy(autoHideSeconds = v.toInt()) } }
    VdcSwitchRow("Docked Mode", u.dockedMode, BrandPink) { v -> manager.updateUniversal { it.copy(dockedMode = v) } }
    VdcSwitchRow("Left-Handed Layout", u.leftHanded, BrandPink) { v -> manager.updateUniversal { it.copy(leftHanded = v) } }
    VdcSwitchRow("Show Canvas Cursor", u.showCursor, BrandPink) { v -> manager.updateUniversal { it.copy(showCursor = v) } }
    VdcSwitchRow("Haptic Feedback", u.hapticFeedback, BrandPink) { v -> manager.updateUniversal { it.copy(hapticFeedback = v) } }
    VdcSwitchRow("Visible During Playback", u.visibleDuringPlayback, BrandPink) { v -> manager.updateUniversal { it.copy(visibleDuringPlayback = v) } }

    if (u.showCursor) {
        val activeThemeAccent = when (store.selectedType) {
            ControllerType.JOYSTICK -> Color(store.joystick.theme.accentArgb)
            ControllerType.MOUSE -> Color(store.mouse.cursorColorArgb)
            ControllerType.TOUCHPAD -> Color(store.touchpad.theme.accentArgb)
            ControllerType.DIRECTIONAL -> Color(store.directional.theme.accentArgb)
            ControllerType.PRECISION -> Color(store.precision.theme.accentArgb)
            ControllerType.HYBRID -> Color(store.hybrid.theme.accentArgb)
        }
        CursorCustomizationSection(
            universal = u,
            themeAccent = activeThemeAccent,
            onUpdateUniversal = manager::updateUniversal,
            onSyncMouseShapeAndSize = { shape, sizeDp, colorArgb ->
                manager.updateMouse { m ->
                    m.copy(
                        cursorShape = shape ?: m.cursorShape,
                        cursorSizeDp = sizeDp ?: m.cursorSizeDp,
                        cursorColorArgb = colorArgb ?: m.cursorColorArgb,
                    )
                }
            },
        )
    }

    VdcSectionHeader("Universal Quick Action Slots (up to 5)", BrandPink)
    val choices = ControllerAction.entries.filter { it != ControllerAction.NONE }
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        choices.forEach { act ->
            val sel = act in u.quickActionSlots
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (sel) BrandPink.copy(alpha = 0.25f) else StudioSurfaceHigh,
                border = BorderStroke(1.dp, if (sel) BrandPink else StudioOutline),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        manager.updateUniversal { cur ->
                            val list = cur.quickActionSlots.toMutableList()
                            if (act in list) list.remove(act) else list.add(act)
                            cur.copy(quickActionSlots = list.takeLast(5))
                        }
                    },
            ) {
                Text(act.shortLabel, fontSize = 10.sp, color = if (sel) Color.White else TextSecondary, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
            }
        }
    }

    VdcSectionHeader("Stroke Quality & Assistance (Separate from Raw Input)", OnionPrevBlue)
    VdcSwitchRow("Enable Stroke Assistance", a.enabled, OnionPrevBlue) { v -> manager.updateAssistance { it.copy(enabled = v) } }
    VdcSwitchRow("Stroke Stabilization", a.stabilizationEnabled, OnionPrevBlue) { v -> manager.updateAssistance { it.copy(stabilizationEnabled = v) } }
    VdcSwitchRow("Stroke Smoothing", a.smoothingEnabled, OnionPrevBlue) { v -> manager.updateAssistance { it.copy(smoothingEnabled = v) } }
    VdcSwitchRow("Jitter Reduction", a.jitterReductionEnabled, OnionPrevBlue) { v -> manager.updateAssistance { it.copy(jitterReductionEnabled = v) } }
    VdcSwitchRow("Straight Line Assist", a.lineAssistEnabled, OnionPrevBlue) { v -> manager.updateAssistance { it.copy(lineAssistEnabled = v) } }
    VdcSwitchRow("Curve Assist", a.curveAssistEnabled, OnionPrevBlue) { v -> manager.updateAssistance { it.copy(curveAssistEnabled = v) } }
    VdcSliderRow("Smoothing Strength", "${(a.smoothingStrength * 100).toInt()}%", a.smoothingStrength, 0f..0.9f, OnionPrevBlue) { v -> manager.updateAssistance { it.copy(smoothingStrength = v) } }
    VdcSliderRow("Stabilization Delay", "${a.stabilizationDelayMs}ms", a.stabilizationDelayMs.toFloat(), 0f..100f, OnionPrevBlue) { v -> manager.updateAssistance { it.copy(stabilizationDelayMs = v.toInt()) } }
    VdcSwitchRow("Simulated Pressure", a.simulatedPressureEnabled, OnionPrevBlue) { v -> manager.updateAssistance { it.copy(simulatedPressureEnabled = v) } }
    VdcSliderRow("Pressure Strength", "${(a.simulatedPressureStrength * 100).toInt()}%", a.simulatedPressureStrength, 0.1f..1f, OnionPrevBlue) { v -> manager.updateAssistance { it.copy(simulatedPressureStrength = v) } }
}

@Composable
private fun PresetEditorDialog(
    title: String,
    initialName: String,
    initialDesc: String,
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var desc by remember { mutableStateOf(initialDesc) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioSurface,
        title = { Text(title, color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Preset Name") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Description") },
                    maxLines = 2,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, desc) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
            ) {
                Text("Save", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        },
    )
}
