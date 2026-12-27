package com.example.ui.components.vdc

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ControllerAction
import com.example.data.model.DPadLayoutStyle
import com.example.data.model.DirectionalControllerConfig
import com.example.data.model.HybridArrangement
import com.example.data.model.HybridControllerConfig
import com.example.data.model.LoupePosition
import com.example.data.model.PrecisionControllerConfig
import com.example.data.model.UniversalControllerSettings
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextSecondary

// 4. Dedicated Directional (8-Way) Controller Settings Sheet
@Composable
fun DirectionalSettingsSheet(
    config: DirectionalControllerConfig,
    universal: UniversalControllerSettings = UniversalControllerSettings(),
    onChange: ((DirectionalControllerConfig) -> DirectionalControllerConfig) -> Unit,
    onUpdateUniversal: ((UniversalControllerSettings) -> UniversalControllerSettings) -> Unit = {},
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = Color(config.theme.accentArgb)
    VdcSettingsSheetFrame(
        title = "Directional Controller Settings",
        accent = accent,
        onReset = onReset,
        onDismiss = onDismiss,
        preview = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Step: ${(config.stepSizeNorm * 1000).toInt()}/1000", fontSize = 11.sp, fontFamily = MonoFontFamily, color = Color.White)
                Text("Repeat: ${config.repeatIntervalMs}ms", fontSize = 11.sp, fontFamily = MonoFontFamily, color = accent)
                Text(config.layoutStyle.label, fontSize = 11.sp, color = TextSecondary)
            }
        },
    ) {
        VdcSectionHeader("Movement & Timing", accent)
        VdcSliderRow("Movement Step Size", "${(config.stepSizeNorm * 1000).toInt()}", config.stepSizeNorm, 0.002f..0.06f, accent) { v -> onChange { it.copy(stepSizeNorm = v) } }
        VdcSliderRow("Repeat Interval", "${config.repeatIntervalMs}ms", config.repeatIntervalMs.toFloat(), 30f..220f, accent) { v -> onChange { it.copy(repeatIntervalMs = v.toInt()) } }
        VdcSliderRow("Initial Repeat Delay", "${config.initialRepeatDelayMs}ms", config.initialRepeatDelayMs.toFloat(), 80f..650f, accent) { v -> onChange { it.copy(initialRepeatDelayMs = v.toInt()) } }
        VdcSliderRow("Directional Sensitivity", "${"%.2f".format(config.directionalSensitivity)}×", config.directionalSensitivity, 0.25f..2.5f, accent) { v -> onChange { it.copy(directionalSensitivity = v) } }
        VdcSliderRow("Diagonal Speed Factor", "${"%.2f".format(config.diagonalSpeedFactor)}×", config.diagonalSpeedFactor, 0.5f..1.2f, accent) { v -> onChange { it.copy(diagonalSpeedFactor = v) } }

        VdcSectionHeader("Layout & Appearance", accent)
        VdcChipSelector("Layout Style", DPadLayoutStyle.entries, config.layoutStyle, accent, { it.label }) { v -> onChange { it.copy(layoutStyle = v) } }
        VdcSliderRow("Button Size", "${config.buttonSizeDp.toInt()}dp", config.buttonSizeDp, 32f..54f, accent) { v -> onChange { it.copy(buttonSizeDp = v) } }
        VdcSliderRow("Button Spacing", "${config.buttonSpacingDp.toInt()}dp", config.buttonSpacingDp, 2f..10f, accent) { v -> onChange { it.copy(buttonSpacingDp = v) } }
        VdcSliderRow("Opacity", "${(config.opacity * 100).toInt()}%", config.opacity, 0.35f..1f, accent) { v -> onChange { it.copy(opacity = v) } }
        VdcThemePicker(config.theme) { v -> onChange { it.copy(theme = v) } }

        CursorCustomizationSection(
            universal = universal,
            themeAccent = accent,
            onUpdateUniversal = onUpdateUniversal,
        )
    }
}

// 5. Dedicated Precision Controller Settings Sheet
@Composable
fun PrecisionSettingsSheet(
    config: PrecisionControllerConfig,
    universal: UniversalControllerSettings = UniversalControllerSettings(),
    onChange: ((PrecisionControllerConfig) -> PrecisionControllerConfig) -> Unit,
    onUpdateUniversal: ((UniversalControllerSettings) -> UniversalControllerSettings) -> Unit = {},
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = Color(config.theme.accentArgb)
    VdcSettingsSheetFrame(
        title = "Precision Controller Settings",
        accent = accent,
        onReset = onReset,
        onDismiss = onDismiss,
        preview = {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("${"%.1f".format(config.magnification)}×", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accent)
                }
                Column {
                    Text("Increment: ${"%.4f".format(config.movementIncrementNorm)}", fontSize = 10.sp, fontFamily = MonoFontFamily, color = Color.White)
                    Text("Loupe: ${if (config.showLoupe) config.previewPosition.label else "Hidden"}", fontSize = 10.sp, color = TextSecondary)
                }
            }
        },
    ) {
        VdcSectionHeader("Precision & Movement", accent)
        VdcSliderRow("Precision Level", "${(config.precisionLevel * 100).toInt()}%", config.precisionLevel, 0.1f..0.95f, accent) { v -> onChange { it.copy(precisionLevel = v) } }
        VdcSliderRow("Movement Increment", "${"%.4f".format(config.movementIncrementNorm)}", config.movementIncrementNorm, 0.0005f..0.015f, accent) { v -> onChange { it.copy(movementIncrementNorm = v) } }
        VdcSliderRow("Cursor Speed", "${"%.2f".format(config.cursorSpeed)}×", config.cursorSpeed, 0.05f..0.85f, accent) { v -> onChange { it.copy(cursorSpeed = v) } }
        VdcSliderRow("Fine Movement Sensitivity", "${"%.2f".format(config.fineSensitivity)}×", config.fineSensitivity, 0.1f..1.4f, accent) { v -> onChange { it.copy(fineSensitivity = v) } }
        VdcSliderRow("Stabilization", "${(config.stabilization * 100).toInt()}%", config.stabilization, 0f..0.9f, accent) { v -> onChange { it.copy(stabilization = v) } }

        VdcSectionHeader("Magnified Preview & Crosshair", accent)
        VdcSwitchRow("Show Magnified Loupe", config.showLoupe, accent) { v -> onChange { it.copy(showLoupe = v) } }
        VdcSliderRow("Magnification Level", "${"%.1f".format(config.magnification)}×", config.magnification, 1.5f..8f, accent) { v -> onChange { it.copy(magnification = v) } }
        VdcSliderRow("Preview Window Size", "${config.previewSizeDp.toInt()}dp", config.previewSizeDp, 80f..168f, accent) { v -> onChange { it.copy(previewSizeDp = v) } }
        VdcChipSelector("Preview Position", LoupePosition.entries, config.previewPosition, accent, { it.label }) { v -> onChange { it.copy(previewPosition = v) } }
        VdcSliderRow("Crosshair Size", "${config.crosshairSizeDp.toInt()}dp", config.crosshairSizeDp, 14f..56f, accent) { v ->
            onChange { it.copy(crosshairSizeDp = v) }
            onUpdateUniversal { it.copy(cursorSizeDp = v) }
        }

        CursorCustomizationSection(
            universal = universal,
            themeAccent = accent,
            onUpdateUniversal = onUpdateUniversal,
            onSyncMouseShapeAndSize = { _, sizeDp, _ ->
                if (sizeDp != null) onChange { it.copy(crosshairSizeDp = sizeDp) }
            },
        )

        VdcSectionHeader("Appearance", accent)
        VdcSliderRow("Opacity", "${(config.opacity * 100).toInt()}%", config.opacity, 0.35f..1f, accent) { v -> onChange { it.copy(opacity = v) } }
        VdcThemePicker(config.theme) { v -> onChange { it.copy(theme = v) } }
    }
}

// 6. Dedicated Hybrid Controller Settings Sheet
@Composable
fun HybridSettingsSheet(
    config: HybridControllerConfig,
    universal: UniversalControllerSettings = UniversalControllerSettings(),
    onChange: ((HybridControllerConfig) -> HybridControllerConfig) -> Unit,
    onUpdateUniversal: ((UniversalControllerSettings) -> UniversalControllerSettings) -> Unit = {},
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = Color(config.theme.accentArgb)
    val toggleableActions = listOf(
        ControllerAction.UNDO,
        ControllerAction.REDO,
        ControllerAction.BRUSH_SIZE_UP,
        ControllerAction.BRUSH_SIZE_DOWN,
        ControllerAction.COLOR_PICKER,
        ControllerAction.PRECISION_TOGGLE,
        ControllerAction.RESET_CURSOR,
        ControllerAction.ZOOM_IN,
        ControllerAction.ZOOM_OUT,
        ControllerAction.FLIP_H,
    )
    VdcSettingsSheetFrame(
        title = "Hybrid Controller Settings",
        accent = accent,
        onReset = onReset,
        onDismiss = onDismiss,
        preview = {
            val activeMods = buildList {
                if (config.showJoystick) add("Joystick")
                if (config.showDPad) add("D-Pad")
                if (config.showMousePad) add("Mouse")
                if (config.showPrecisionNudge) add("Precision")
                if (config.showActionButtons) add("Actions")
            }
            Text(
                text = if (activeMods.isEmpty()) "Enable at least one module" else activeMods.joinToString(" + "),
                style = MaterialTheme.typography.labelMedium,
                color = accent,
                fontWeight = FontWeight.Bold,
            )
        },
    ) {
        VdcSectionHeader("Active Input Modules", accent)
        VdcSwitchRow("Analog Joystick", config.showJoystick, accent) { v -> onChange { it.copy(showJoystick = v) } }
        VdcSwitchRow("8-Way Directional Pad", config.showDPad, accent) { v -> onChange { it.copy(showDPad = v) } }
        VdcSwitchRow("Mini Mouse Surface", config.showMousePad, accent) { v -> onChange { it.copy(showMousePad = v) } }
        VdcSwitchRow("Precision XY Nudger", config.showPrecisionNudge, accent) { v -> onChange { it.copy(showPrecisionNudge = v) } }
        VdcSwitchRow("Quick Action Buttons", config.showActionButtons, accent) { v -> onChange { it.copy(showActionButtons = v) } }

        VdcSectionHeader("Arrangement & Appearance", accent)
        VdcChipSelector("Deck Arrangement", HybridArrangement.entries, config.arrangement, accent, { it.label }) { v -> onChange { it.copy(arrangement = v) } }
        VdcSliderRow("Module Scale", "${(config.scale * 100).toInt()}%", config.scale, 0.8f..1.25f, accent) { v -> onChange { it.copy(scale = v) } }
        VdcSliderRow("Opacity", "${(config.opacity * 100).toInt()}%", config.opacity, 0.35f..1f, accent) { v -> onChange { it.copy(opacity = v) } }
        VdcThemePicker(config.theme) { v -> onChange { it.copy(theme = v) } }

        VdcSectionHeader("Assigned Quick Action Buttons (up to 4)", accent)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            toggleableActions.forEach { act ->
                val selected = act in config.actionButtons
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) accent.copy(alpha = 0.28f) else StudioSurfaceHigh,
                    border = BorderStroke(1.dp, if (selected) accent else StudioOutline),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            onChange { cur ->
                                val list = cur.actionButtons.toMutableList()
                                if (act in list) list.remove(act) else list.add(act)
                                cur.copy(actionButtons = list.takeLast(6))
                            }
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(controllerActionIcon(act), contentDescription = act.label, tint = if (selected) accent else TextSecondary, modifier = Modifier.size(14.dp))
                        Text(act.shortLabel, fontSize = 10.sp, color = if (selected) Color.White else TextSecondary)
                    }
                }
            }
        }

        CursorCustomizationSection(
            universal = universal,
            themeAccent = accent,
            onUpdateUniversal = onUpdateUniversal,
        )
    }
}
