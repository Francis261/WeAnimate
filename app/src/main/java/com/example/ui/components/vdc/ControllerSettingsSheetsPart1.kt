package com.example.ui.components.vdc

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ClickAction
import com.example.data.model.ControllerTheme
import com.example.data.model.CursorShape
import com.example.data.model.UniversalControllerSettings
import com.example.data.model.DoubleClickAction
import com.example.data.model.ResponseCurve
import com.example.data.model.VirtualJoystickConfig
import com.example.data.model.VirtualMouseConfig
import com.example.data.model.VirtualTouchpadConfig
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

// Shared lightweight widgets for the 6 independent controller configuration sheets
@Composable
fun VdcSectionHeader(title: String, accent: Color) {
    Text(
        text = title.uppercase(),
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        color = accent,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
    )
}

@Composable
fun VdcSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit,
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val frac = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val latestChange by rememberUpdatedState(onValueChange)
    val latestRange by rememberUpdatedState(valueRange)

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
            Text(valueText, style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = accent)
        }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val t = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        latestChange(latestRange.start + t * (latestRange.endInclusive - latestRange.start))
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val t = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        latestChange(latestRange.start + t * (latestRange.endInclusive - latestRange.start))
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackH = 4.dp.toPx()
                val cy = size.height * 0.5f
                val pad = 7.dp.toPx()
                val usableW = (size.width - pad * 2f).coerceAtLeast(1f)
                val thumbX = pad + frac * usableW
                drawRoundRect(StudioSurfaceHigh, Offset(pad, cy - trackH / 2f), Size(usableW, trackH), CornerRadius(trackH / 2f))
                drawRoundRect(accent, Offset(pad, cy - trackH / 2f), Size((thumbX - pad).coerceAtLeast(0f), trackH), CornerRadius(trackH / 2f))
                drawCircle(Color(0xFF0D0D12), 7.5.dp.toPx(), Offset(thumbX, cy))
                drawCircle(accent, 6.dp.toPx(), Offset(thumbX, cy))
            }
        }
    }
}

@Composable
fun VdcSwitchRow(label: String, checked: Boolean, accent: Color, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accent,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = StudioSurfaceHigh,
            ),
        )
    }
}

@Composable
fun <T> VdcChipSelector(
    label: String,
    options: List<T>,
    selected: T,
    accent: Color,
    itemLabel: (T) -> String,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            options.forEach { opt ->
                val isSel = opt == selected
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSel) accent.copy(alpha = 0.25f) else StudioSurfaceHigh,
                    border = BorderStroke(1.dp, if (isSel) accent else StudioOutline),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelect(opt) },
                ) {
                    Text(
                        text = itemLabel(opt),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSel) Color.White else TextSecondary,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun VdcThemePicker(selected: ControllerTheme, onSelect: (ControllerTheme) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Color Theme", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            ControllerTheme.entries.forEach { t ->
                val isSel = t == selected
                Box(
                    modifier = Modifier
                        .size(if (isSel) 32.dp else 28.dp)
                        .clip(CircleShape)
                        .background(Color(t.accentArgb))
                        .border(if (isSel) 2.5.dp else 1.dp, if (isSel) Color.White else StudioOutline, CircleShape)
                        .clickable { onSelect(t) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VdcSettingsSheetFrame(
    title: String,
    accent: Color,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    preview: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                    Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onReset,
                    border = BorderStroke(1.dp, StudioOutline),
                    modifier = Modifier.testTag("vdc_sheet_reset_btn"),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reset Defaults", tint = TextSecondary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reset", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                }
            }

            // Live mini preview
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF0E0F16),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth().height(84.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    preview()
                }
            }

            HorizontalDivider(color = StudioOutline.copy(alpha = 0.5f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                content()
            }
        }
    }
}

// 1. Dedicated Virtual Joystick Configuration Sheet
@Composable
fun JoystickSettingsSheet(
    config: VirtualJoystickConfig,
    universal: UniversalControllerSettings = UniversalControllerSettings(),
    onChange: ((VirtualJoystickConfig) -> VirtualJoystickConfig) -> Unit,
    onUpdateUniversal: ((UniversalControllerSettings) -> UniversalControllerSettings) -> Unit = {},
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = Color(config.theme.accentArgb)
    VdcSettingsSheetFrame(
        title = "Virtual Joystick Settings",
        accent = accent,
        onReset = onReset,
        onDismiss = onDismiss,
        preview = {
            Canvas(modifier = Modifier.size(68.dp)) {
                val r = (size.minDimension * 0.42f * config.outerRingScale.coerceIn(0.75f, 1.15f))
                val dz = r * config.deadZone.coerceIn(0.05f, 0.45f)
                val tr = r * config.thumbstickScale.coerceIn(0.24f, 0.52f)
                val c = Offset(size.width * 0.5f, size.height * 0.5f)
                drawCircle(Color(config.theme.surfaceArgb).copy(alpha = config.backgroundAlpha), r, c)
                drawCircle(accent.copy(alpha = config.opacity), r, c, style = Stroke(2.dp.toPx()))
                drawCircle(Color.White.copy(alpha = 0.25f), dz, c, style = Stroke(1.dp.toPx()))
                drawCircle(accent.copy(alpha = config.opacity), tr, c + Offset(r * 0.22f, -r * 0.14f))
            }
        },
    ) {
        VdcSectionHeader("Movement", accent)
        VdcSliderRow("Cursor Sensitivity", "${"%.2f".format(config.sensitivity)}×", config.sensitivity, 0.2f..2.5f, accent) { v -> onChange { it.copy(sensitivity = v) } }
        VdcSliderRow("Min Movement Speed", "${"%.2f".format(config.minSpeed)}", config.minSpeed, 0.01f..0.25f, accent) { v -> onChange { it.copy(minSpeed = v) } }
        VdcSliderRow("Max Movement Speed", "${"%.2f".format(config.maxSpeed)}", config.maxSpeed, 0.15f..1.5f, accent) { v -> onChange { it.copy(maxSpeed = v) } }
        VdcSliderRow("Acceleration", "${"%.1f".format(config.acceleration)}", config.acceleration, 1.5f..20f, accent) { v -> onChange { it.copy(acceleration = v) } }
        VdcSliderRow("Deceleration", "${"%.1f".format(config.deceleration)}", config.deceleration, 2f..25f, accent) { v -> onChange { it.copy(deceleration = v) } }
        VdcSliderRow("Movement Smoothing", "${(config.smoothing * 100).toInt()}%", config.smoothing, 0f..0.85f, accent) { v -> onChange { it.copy(smoothing = v) } }
        VdcSliderRow("Dead Zone", "${(config.deadZone * 100).toInt()}%", config.deadZone, 0.02f..0.45f, accent) { v -> onChange { it.copy(deadZone = v) } }
        VdcChipSelector("Response Curve", ResponseCurve.entries, config.responseCurve, accent, { it.label }) { v -> onChange { it.copy(responseCurve = v) } }

        VdcSectionHeader("Appearance", accent)
        VdcSliderRow("Joystick Size", "${config.joystickSizeDp.toInt()}dp", config.joystickSizeDp, 88f..188f, accent) { v -> onChange { it.copy(joystickSizeDp = v) } }
        VdcSliderRow("Outer Ring Scale", "${(config.outerRingScale * 100).toInt()}%", config.outerRingScale, 0.75f..1.25f, accent) { v -> onChange { it.copy(outerRingScale = v) } }
        VdcSliderRow("Thumbstick Scale", "${(config.thumbstickScale * 100).toInt()}%", config.thumbstickScale, 0.24f..0.55f, accent) { v -> onChange { it.copy(thumbstickScale = v) } }
        VdcSliderRow("Opacity", "${(config.opacity * 100).toInt()}%", config.opacity, 0.35f..1f, accent) { v -> onChange { it.copy(opacity = v) } }
        VdcSliderRow("Background Transparency", "${(config.backgroundAlpha * 100).toInt()}%", config.backgroundAlpha, 0.15f..0.95f, accent) { v -> onChange { it.copy(backgroundAlpha = v) } }
        VdcThemePicker(config.theme) { v -> onChange { it.copy(theme = v) } }

        VdcSectionHeader("Behavior", accent)
        VdcSwitchRow("Fixed Joystick Base", config.fixedBase, accent) { v -> onChange { it.copy(fixedBase = v) } }
        VdcSwitchRow("Auto Return to Center", config.autoReturnToCenter, accent) { v -> onChange { it.copy(autoReturnToCenter = v) } }
        VdcSwitchRow("Invert Horizontal Axis", config.invertX, accent) { v -> onChange { it.copy(invertX = v) } }
        VdcSwitchRow("Invert Vertical Axis", config.invertY, accent) { v -> onChange { it.copy(invertY = v) } }
        VdcSwitchRow("Canvas-Relative Movement", config.canvasRelativeMovement, accent) { v -> onChange { it.copy(canvasRelativeMovement = v) } }
        VdcSwitchRow("Enable Diagonal Movement", config.enableDiagonalMovement, accent) { v -> onChange { it.copy(enableDiagonalMovement = v) } }

        CursorCustomizationSection(
            universal = universal,
            themeAccent = accent,
            onUpdateUniversal = onUpdateUniversal,
        )
    }
}

// 2. Dedicated Virtual Mouse Configuration Sheet
@Composable
fun MouseSettingsSheet(
    config: VirtualMouseConfig,
    universal: UniversalControllerSettings = UniversalControllerSettings(),
    onChange: ((VirtualMouseConfig) -> VirtualMouseConfig) -> Unit,
    onUpdateUniversal: ((UniversalControllerSettings) -> UniversalControllerSettings) -> Unit = {},
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = Color(config.theme.accentArgb)
    VdcSettingsSheetFrame(
        title = "Virtual Mouse Settings",
        accent = accent,
        onReset = onReset,
        onDismiss = onDismiss,
        preview = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Pointer: ${config.cursorShape.label} · ${config.cursorSizeDp.toInt()}dp", style = MaterialTheme.typography.labelMedium, color = Color.White)
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF191C28)),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val c = when (config.cursorShape) {
                            CursorShape.ARROW, CursorShape.POINTER_HAND -> Offset(size.width * 0.34f, size.height * 0.28f)
                            CursorShape.STYLUS_PEN -> Offset(size.width * 0.24f, size.height * 0.72f)
                            else -> Offset(size.width * 0.5f, size.height * 0.5f)
                        }
                        drawCursorGlyph(
                            shape = config.cursorShape,
                            center = c,
                            radiusPx = (config.cursorSizeDp.dp.toPx() * 0.46f).coerceIn(7f, 24f),
                            color = Color(config.cursorColorArgb),
                            strokeWidthPx = 1.9.dp.toPx(),
                            showHalo = true,
                        )
                    }
                }
            }
        },
    ) {
        VdcSectionHeader("Pointer", accent)
        VdcSliderRow("Pointer Speed", "${"%.2f".format(config.pointerSpeed)}×", config.pointerSpeed, 0.3f..3.0f, accent) { v -> onChange { it.copy(pointerSpeed = v) } }
        VdcSliderRow("Pointer Acceleration", "${"%.2f".format(config.pointerAcceleration)}×", config.pointerAcceleration, 1.0f..2.8f, accent) { v -> onChange { it.copy(pointerAcceleration = v) } }
        VdcSliderRow("Pointer Smoothing", "${(config.pointerSmoothing * 100).toInt()}%", config.pointerSmoothing, 0f..0.8f, accent) { v -> onChange { it.copy(pointerSmoothing = v) } }
        VdcSwitchRow("Cursor Visible", config.cursorVisible, accent) { v -> onChange { it.copy(cursorVisible = v) } }
        CursorCustomizationSection(
            universal = universal.copy(
                cursorShape = config.cursorShape,
                cursorSizeDp = config.cursorSizeDp,
                cursorColorArgb = config.cursorColorArgb,
            ),
            themeAccent = accent,
            onUpdateUniversal = onUpdateUniversal,
            onSyncMouseShapeAndSize = { shape, sizeDp, colorArgb ->
                onChange { cur ->
                    cur.copy(
                        cursorShape = shape ?: cur.cursorShape,
                        cursorSizeDp = sizeDp ?: cur.cursorSizeDp,
                        cursorColorArgb = colorArgb ?: cur.cursorColorArgb,
                    )
                }
            },
        )

        VdcSectionHeader("Interaction", accent)
        VdcChipSelector("Single-Click Action", ClickAction.entries, config.singleClickAction, accent, { it.label }) { v -> onChange { it.copy(singleClickAction = v) } }
        VdcChipSelector("Double-Click Action", DoubleClickAction.entries, config.doubleClickAction, accent, { it.label }) { v -> onChange { it.copy(doubleClickAction = v) } }
        VdcSwitchRow("Tap-to-Lock Draw (L Btn)", config.holdToDraw, accent) { v -> onChange { it.copy(holdToDraw = v) } }
        VdcSwitchRow("Tap-to-Lock Erase (R Btn)", config.holdToErase, accent) { v -> onChange { it.copy(holdToErase = v) } }
        VdcSwitchRow("Click & Drag Support", config.clickAndDrag, accent) { v -> onChange { it.copy(clickAndDrag = v) } }
        VdcSwitchRow("Cursor Locked", config.cursorLocked, accent) { v -> onChange { it.copy(cursorLocked = v) } }

        VdcSectionHeader("Appearance", accent)
        VdcSliderRow("Controller Size", "${config.controllerSizeDp.toInt()}dp", config.controllerSizeDp, 128f..230f, accent) { v -> onChange { it.copy(controllerSizeDp = v) } }
        VdcSliderRow("Opacity", "${(config.opacity * 100).toInt()}%", config.opacity, 0.35f..1f, accent) { v -> onChange { it.copy(opacity = v) } }
        VdcThemePicker(config.theme) { v -> onChange { it.copy(theme = v) } }
    }
}

// 3. Dedicated Virtual Touchpad Configuration Sheet
@Composable
fun TouchpadSettingsSheet(
    config: VirtualTouchpadConfig,
    universal: UniversalControllerSettings = UniversalControllerSettings(),
    onChange: ((VirtualTouchpadConfig) -> VirtualTouchpadConfig) -> Unit,
    onUpdateUniversal: ((UniversalControllerSettings) -> UniversalControllerSettings) -> Unit = {},
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = Color(config.theme.accentArgb)
    VdcSettingsSheetFrame(
        title = "Virtual Touchpad Settings",
        accent = accent,
        onReset = onReset,
        onDismiss = onDismiss,
        preview = {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(config.theme.surfaceArgb).copy(alpha = config.backgroundAlpha),
                border = if (config.showBorder) BorderStroke(1.5.dp, accent) else null,
                modifier = Modifier.width(120.dp).height(58.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("${config.widthDp.toInt()} × ${config.heightDp.toInt()}", fontSize = 10.sp, fontFamily = MonoFontFamily, color = Color.White)
                }
            }
        },
    ) {
        VdcSectionHeader("Sensitivity", accent)
        VdcSliderRow("Horizontal Sensitivity", "${"%.2f".format(config.horizontalSensitivity)}×", config.horizontalSensitivity, 0.3f..2.5f, accent) { v -> onChange { it.copy(horizontalSensitivity = v) } }
        VdcSliderRow("Vertical Sensitivity", "${"%.2f".format(config.verticalSensitivity)}×", config.verticalSensitivity, 0.3f..2.5f, accent) { v -> onChange { it.copy(verticalSensitivity = v) } }
        VdcSliderRow("Pointer Speed", "${"%.2f".format(config.pointerSpeed)}×", config.pointerSpeed, 0.3f..3.0f, accent) { v -> onChange { it.copy(pointerSpeed = v) } }
        VdcSliderRow("Acceleration", "${"%.2f".format(config.acceleration)}×", config.acceleration, 1.0f..2.8f, accent) { v -> onChange { it.copy(acceleration = v) } }
        VdcSliderRow("Precision Sensitivity", "${"%.2f".format(config.precisionSensitivity)}×", config.precisionSensitivity, 0.1f..0.9f, accent) { v -> onChange { it.copy(precisionSensitivity = v) } }

        VdcSectionHeader("Gestures", accent)
        VdcSwitchRow("Single Tap Dot", config.singleTapEnabled, accent) { v -> onChange { it.copy(singleTapEnabled = v) } }
        VdcSwitchRow("Double Tap Draw/Erase", config.doubleTapEnabled, accent) { v -> onChange { it.copy(doubleTapEnabled = v) } }
        VdcSwitchRow("Tap & Hold to Draw", config.tapAndHoldDraw, accent) { v -> onChange { it.copy(tapAndHoldDraw = v) } }
        VdcSwitchRow("One-Finger Drag Draws", config.oneFingerDragDraw, accent) { v -> onChange { it.copy(oneFingerDragDraw = v) } }
        VdcSwitchRow("Two-Finger Canvas Pan", config.twoFingerPan, accent) { v -> onChange { it.copy(twoFingerPan = v) } }
        VdcSwitchRow("Two-Finger Canvas Zoom", config.twoFingerZoom, accent) { v -> onChange { it.copy(twoFingerZoom = v) } }

        VdcSectionHeader("Appearance", accent)
        VdcSliderRow("Touchpad Width", "${config.widthDp.toInt()}dp", config.widthDp, 140f..300f, accent) { v -> onChange { it.copy(widthDp = v) } }
        VdcSliderRow("Touchpad Height", "${config.heightDp.toInt()}dp", config.heightDp, 84f..200f, accent) { v -> onChange { it.copy(heightDp = v) } }
        VdcSliderRow("Opacity", "${(config.opacity * 100).toInt()}%", config.opacity, 0.35f..1f, accent) { v -> onChange { it.copy(opacity = v) } }
        VdcSliderRow("Background Alpha", "${(config.backgroundAlpha * 100).toInt()}%", config.backgroundAlpha, 0.18f..0.95f, accent) { v -> onChange { it.copy(backgroundAlpha = v) } }
        VdcSwitchRow("Show Border", config.showBorder, accent) { v -> onChange { it.copy(showBorder = v) } }
        VdcThemePicker(config.theme) { v -> onChange { it.copy(theme = v) } }

        CursorCustomizationSection(
            universal = universal,
            themeAccent = accent,
            onUpdateUniversal = onUpdateUniversal,
        )
    }
}
