package com.example.engine

import com.example.data.model.ControllerAction
import com.example.data.model.ControllerPreset
import com.example.data.model.ControllerTheme
import com.example.data.model.ControllerType
import com.example.data.model.CursorShape
import com.example.data.model.DPadLayoutStyle
import com.example.data.model.DirectionalControllerConfig
import com.example.data.model.HybridArrangement
import com.example.data.model.HybridControllerConfig
import com.example.data.model.LoupePosition
import com.example.data.model.PrecisionControllerConfig
import com.example.data.model.ResponseCurve
import com.example.data.model.StrokeAssistanceConfig
import com.example.data.model.UniversalControllerSettings
import com.example.data.model.VirtualControllerStore
import com.example.data.model.VirtualJoystickConfig
import com.example.data.model.VirtualMouseConfig
import com.example.data.model.VirtualTouchpadConfig
import java.util.UUID

/**
 * Manages the 7 built-in presets and user-authored custom controller presets.
 * Applying a preset updates real engine configurations, not just visuals.
 */
object ControllerPresetManager {

    val builtInPresets: List<ControllerPreset> = listOf(
        ControllerPreset(
            id = "builtin_beginner",
            name = "Beginner Drawing",
            description = "Forgiving analog joystick with gentle speed curve and smooth stabilization.",
            isBuiltIn = true,
            controllerType = ControllerType.JOYSTICK,
            joystick = VirtualJoystickConfig(
                sensitivity = 0.85f,
                minSpeed = 0.03f,
                maxSpeed = 0.48f,
                acceleration = 5.5f,
                deceleration = 10.0f,
                smoothing = 0.35f,
                deadZone = 0.16f,
                responseCurve = ResponseCurve.EASE_IN,
                theme = ControllerTheme.STUDIO_PINK,
            ),
            strokeAssistance = StrokeAssistanceConfig(
                enabled = true,
                stabilizationEnabled = true,
                smoothingEnabled = true,
                jitterReductionEnabled = true,
                smoothingStrength = 0.45f,
                stabilizationDelayMs = 28,
            ),
        ),
        ControllerPreset(
            id = "builtin_precision",
            name = "Precision Illustration",
            description = "Ultra-fine nudging with magnified loupe preview, crosshair reticle, and line assist.",
            isBuiltIn = true,
            controllerType = ControllerType.PRECISION,
            precision = PrecisionControllerConfig(
                precisionLevel = 0.8f,
                movementIncrementNorm = 0.002f,
                magnification = 4.0f,
                crosshairSizeDp = 34f,
                cursorSpeed = 0.2f,
                fineSensitivity = 0.35f,
                previewSizeDp = 124f,
                previewPosition = LoupePosition.TOP_LEFT,
                stabilization = 0.7f,
                showLoupe = true,
                theme = ControllerTheme.EMERALD,
            ),
            strokeAssistance = StrokeAssistanceConfig(
                enabled = true,
                stabilizationEnabled = true,
                smoothingEnabled = true,
                lineAssistEnabled = true,
                curveAssistEnabled = true,
                smoothingStrength = 0.52f,
                stabilizationDelayMs = 36,
            ),
        ),
        ControllerPreset(
            id = "builtin_character_anim",
            name = "Character Animation",
            description = "Hybrid deck combining joystick steering, precision nudger, and quick Undo/Redo.",
            isBuiltIn = true,
            controllerType = ControllerType.HYBRID,
            hybrid = HybridControllerConfig(
                showJoystick = true,
                showDPad = false,
                showMousePad = false,
                showPrecisionNudge = true,
                showActionButtons = true,
                arrangement = HybridArrangement.HORIZONTAL_DECK,
                actionButtons = listOf(
                    ControllerAction.DRAW,
                    ControllerAction.ERASE,
                    ControllerAction.UNDO,
                    ControllerAction.REDO,
                    ControllerAction.BRUSH_SIZE_UP,
                    ControllerAction.PRECISION_TOGGLE,
                ),
                theme = ControllerTheme.STUDIO_PINK,
            ),
            strokeAssistance = StrokeAssistanceConfig(
                enabled = true,
                smoothingEnabled = true,
                curveAssistEnabled = true,
                smoothingStrength = 0.38f,
                simulatedPressureEnabled = true,
            ),
        ),
        ControllerPreset(
            id = "builtin_pixel_art",
            name = "Pixel Art",
            description = "Crisp 8-way directional buttons with small step increments and zero smoothing.",
            isBuiltIn = true,
            controllerType = ControllerType.DIRECTIONAL,
            directional = DirectionalControllerConfig(
                stepSizeNorm = 0.01f,
                repeatIntervalMs = 55,
                initialRepeatDelayMs = 190,
                directionalSensitivity = 1.0f,
                diagonalSpeedFactor = 1.0f,
                buttonSizeDp = 44f,
                layoutStyle = DPadLayoutStyle.WIDE_GRID,
                theme = ControllerTheme.AMBER_GOLD,
            ),
            strokeAssistance = StrokeAssistanceConfig(
                enabled = false,
                stabilizationEnabled = false,
                smoothingEnabled = false,
                jitterReductionEnabled = false,
                simulatedPressureEnabled = false,
            ),
        ),
        ControllerPreset(
            id = "builtin_fast_sketch",
            name = "Fast Sketching",
            description = "Snappy trackpad with acceleration, tap-to-click, and light natural line smoothing.",
            isBuiltIn = true,
            controllerType = ControllerType.TOUCHPAD,
            touchpad = VirtualTouchpadConfig(
                horizontalSensitivity = 1.35f,
                verticalSensitivity = 1.35f,
                pointerSpeed = 1.3f,
                acceleration = 1.6f,
                precisionSensitivity = 0.4f,
                singleTapEnabled = true,
                doubleTapEnabled = true,
                tapAndHoldDraw = true,
                oneFingerDragDraw = false,
                twoFingerPan = true,
                twoFingerZoom = true,
                theme = ControllerTheme.CYBER_BLUE,
            ),
            strokeAssistance = StrokeAssistanceConfig(
                enabled = true,
                stabilizationEnabled = false,
                smoothingEnabled = true,
                smoothingStrength = 0.2f,
                simulatedPressureEnabled = true,
            ),
        ),
        ControllerPreset(
            id = "builtin_left_handed",
            name = "Left-Handed Drawing",
            description = "Joystick layout mirrored to the left edge for effortless left-thumb drawing.",
            isBuiltIn = true,
            controllerType = ControllerType.JOYSTICK,
            universal = UniversalControllerSettings(
                leftHanded = true,
                hapticFeedback = true,
                showCursor = true,
            ),
            joystick = VirtualJoystickConfig(
                sensitivity = 1.0f,
                responseCurve = ResponseCurve.S_CURVE,
                theme = ControllerTheme.CYBER_BLUE,
            ),
        ),
        ControllerPreset(
            id = "builtin_right_handed",
            name = "Right-Handed Drawing",
            description = "Virtual mouse docked comfortably on the right with cursor lock & hold-to-draw.",
            isBuiltIn = true,
            controllerType = ControllerType.MOUSE,
            universal = UniversalControllerSettings(
                leftHanded = false,
                hapticFeedback = true,
                showCursor = true,
            ),
            mouse = VirtualMouseConfig(
                pointerSpeed = 1.2f,
                pointerAcceleration = 1.4f,
                cursorShape = CursorShape.ARROW,
                cursorVisible = true,
                holdToDraw = true,
                holdToErase = true,
                theme = ControllerTheme.STUDIO_PINK,
            ),
        ),
    )

    fun allPresets(store: VirtualControllerStore): List<ControllerPreset> =
        builtInPresets + store.customPresets

    fun applyPreset(store: VirtualControllerStore, preset: ControllerPreset): VirtualControllerStore {
        val nextPos = store.positions.toMutableMap()
        if (preset.universal.leftHanded) {
            nextPos[preset.controllerType] = com.example.data.model.ControllerPosition(0.22f, 0.72f)
        } else if (preset.id == "builtin_right_handed") {
            nextPos[preset.controllerType] = com.example.data.model.ControllerPosition(0.76f, 0.74f)
        }
        return store.copy(
            enabled = true,
            selectedType = preset.controllerType,
            lastUsedType = preset.controllerType,
            activePresetId = preset.id,
            universal = preset.universal,
            joystick = preset.joystick,
            mouse = preset.mouse,
            touchpad = preset.touchpad,
            directional = preset.directional,
            precision = preset.precision,
            hybrid = preset.hybrid,
            strokeAssistance = preset.strokeAssistance,
            positions = nextPos,
        )
    }

    fun saveCurrentAsPreset(
        store: VirtualControllerStore,
        name: String,
        description: String = "",
    ): VirtualControllerStore {
        val cleanName = name.trim().ifBlank { "${store.selectedType.shortName} Preset" }.take(32)
        val created = ControllerPreset(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            description = description.trim().ifBlank { "Custom ${store.selectedType.displayName} setup" }.take(90),
            isBuiltIn = false,
            controllerType = store.selectedType,
            universal = store.universal,
            joystick = store.joystick,
            mouse = store.mouse,
            touchpad = store.touchpad,
            directional = store.directional,
            precision = store.precision,
            hybrid = store.hybrid,
            strokeAssistance = store.strokeAssistance,
        )
        return store.copy(
            activePresetId = created.id,
            customPresets = store.customPresets + created,
        )
    }

    fun renamePreset(store: VirtualControllerStore, presetId: String, newName: String, newDesc: String): VirtualControllerStore {
        val trimmed = newName.trim().take(32)
        if (trimmed.isEmpty()) return store
        return store.copy(
            customPresets = store.customPresets.map { p ->
                if (p.id == presetId) p.copy(name = trimmed, description = newDesc.trim().take(90)) else p
            }
        )
    }

    fun duplicatePreset(store: VirtualControllerStore, preset: ControllerPreset): VirtualControllerStore {
        val copy = preset.copy(
            id = UUID.randomUUID().toString(),
            name = "${preset.name.take(26)} Copy",
            isBuiltIn = false,
        )
        return store.copy(customPresets = store.customPresets + copy)
    }

    fun deletePreset(store: VirtualControllerStore, presetId: String): VirtualControllerStore =
        store.copy(
            activePresetId = if (store.activePresetId == presetId) null else store.activePresetId,
            customPresets = store.customPresets.filterNot { it.id == presetId },
        )

    fun restoreDefaultConfigs(store: VirtualControllerStore): VirtualControllerStore =
        store.copy(
            universal = UniversalControllerSettings(),
            joystick = VirtualJoystickConfig(),
            mouse = VirtualMouseConfig(),
            touchpad = VirtualTouchpadConfig(),
            directional = DirectionalControllerConfig(),
            precision = PrecisionControllerConfig(),
            hybrid = HybridControllerConfig(),
            strokeAssistance = StrokeAssistanceConfig(),
            positions = VirtualControllerStore.defaultPositions(),
            activePresetId = null,
        )
}
