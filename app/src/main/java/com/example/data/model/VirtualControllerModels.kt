package com.example.data.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class ControllerType(
    val displayName: String,
    val shortName: String,
    val description: String,
) {
    JOYSTICK(
        displayName = "Virtual Joystick",
        shortName = "Joystick",
        description = "Smooth 360° analog thumbstick with speed curves and precision hold.",
    ),
    MOUSE(
        displayName = "Virtual Mouse",
        shortName = "Mouse",
        description = "Pointer surface with left/right draw & erase buttons, click, and cursor lock.",
    ),
    TOUCHPAD(
        displayName = "Virtual Touchpad",
        shortName = "Touchpad",
        description = "Trackpad gestures with tap-to-click, drag draw, and two-finger pan/zoom.",
    ),
    DIRECTIONAL(
        displayName = "Directional Controller",
        shortName = "D-Pad",
        description = "8-way directional buttons with hold-to-repeat and crisp step increments.",
    ),
    PRECISION(
        displayName = "Precision Controller",
        shortName = "Precision",
        description = "Fine coordinate nudging with crosshair reticle and magnified loupe preview.",
    ),
    HYBRID(
        displayName = "Hybrid Controller",
        shortName = "Hybrid",
        description = "Customizable deck combining joystick, D-pad, mouse pad, and action keys.",
    ),
}

enum class ResponseCurve(val label: String) {
    LINEAR("Linear"),
    EASE_IN("Ease In"),
    EASE_OUT("Ease Out"),
    S_CURVE("S-Curve"),
    QUADRATIC("Quadratic"),
}

enum class CursorShape(val label: String) {
    CROSSHAIR("Crosshair"),
    ARROW("Arrow"),
    STYLUS_PEN("Pen Nib"),
    POINTER_HAND("Pointer"),
    DOT("Dot"),
    RING("Ring"),
    PRECISION_RETICLE("Reticle"),
    BRUSH_OUTLINE("Brush"),
    DIAMOND("Diamond"),
    TARGET_SCOPE("Target"),
    PLUS_THIN("Fine Plus"),
    STAR_SPARK("Star"),
}

enum class ClickAction(val label: String) {
    DRAW_STROKE("Draw Dot"),
    FILL_TAP("Fill Tap"),
    EYEDROPPER("Eyedrop"),
    SELECT("Select"),
    ERASE_TAP("Erase Dot"),
    NONE("None"),
}

enum class DoubleClickAction(val label: String) {
    TOGGLE_DRAW_ERASE("Draw/Erase"),
    TOGGLE_PRECISION("Precision"),
    UNDO("Undo"),
    RESET_CURSOR("Center"),
    EYEDROPPER("Eyedrop"),
    NONE("None"),
}

enum class ControllerAction(val label: String, val shortLabel: String) {
    DRAW("Draw", "Draw"),
    ERASE("Erase", "Erase"),
    UNDO("Undo", "Undo"),
    REDO("Redo", "Redo"),
    BRUSH_SIZE_UP("Size +", "Sz+"),
    BRUSH_SIZE_DOWN("Size -", "Sz-"),
    BRUSH_OPACITY_UP("Opacity +", "Op+"),
    BRUSH_OPACITY_DOWN("Opacity -", "Op-"),
    COLOR_PICKER("Color", "Color"),
    PRECISION_TOGGLE("Precision", "Fine"),
    RESET_CURSOR("Reset Cursor", "Ctr"),
    ZOOM_IN("Zoom +", "Zm+"),
    ZOOM_OUT("Zoom -", "Zm-"),
    PAN_RESET("Fit Canvas", "Fit"),
    FLIP_H("Flip H", "Flip"),
    NONE("Empty", "—"),
}

enum class DPadLayoutStyle(val label: String) {
    COMPACT_RING("Ring"),
    CROSS_AND_DIAGONALS("Cross+Diag"),
    WIDE_GRID("Grid"),
}

enum class LoupePosition(val label: String) {
    TOP_LEFT("Top Left"),
    TOP_RIGHT("Top Right"),
    ABOVE_CURSOR("Follow"),
    BOTTOM_LEFT("Bottom Left"),
}

enum class ControllerTheme(val label: String, val accentArgb: Long, val surfaceArgb: Long) {
    STUDIO_PINK("Studio Pink", 0xFFFF1F71L, 0xFF171822L),
    CYBER_BLUE("Cyber Blue", 0xFF00B8FFL, 0xFF101924L),
    AMBER_GOLD("Amber Gold", 0xFFFFC845L, 0xFF1F1A10L),
    EMERALD("Emerald", 0xFF2ED573L, 0xFF101F18L),
    MONOCHROME("Mono", 0xFFE6E8F0L, 0xFF1A1B20L),
}

enum class HybridArrangement(val label: String) {
    HORIZONTAL_DECK("Wide Deck"),
    STACKED_COMPACT("Stacked"),
    SPLIT_CORNERS("Split"),
}

data class VirtualJoystickConfig(
    // Movement
    val sensitivity: Float = 1.0f,
    val minSpeed: Float = 0.04f,
    val maxSpeed: Float = 0.65f,
    val acceleration: Float = 6.5f,
    val deceleration: Float = 9.0f,
    val smoothing: Float = 0.25f,
    val deadZone: Float = 0.12f,
    val responseCurve: ResponseCurve = ResponseCurve.EASE_IN,
    // Appearance
    val joystickSizeDp: Float = 128f,
    val outerRingScale: Float = 1.0f,
    val thumbstickScale: Float = 0.38f,
    val opacity: Float = 0.90f,
    val theme: ControllerTheme = ControllerTheme.STUDIO_PINK,
    val backgroundAlpha: Float = 0.58f,
    // Behavior
    val fixedBase: Boolean = true,
    val autoReturnToCenter: Boolean = true,
    val invertX: Boolean = false,
    val invertY: Boolean = false,
    val canvasRelativeMovement: Boolean = true,
    val enableDiagonalMovement: Boolean = true,
)

data class VirtualMouseConfig(
    // Pointer
    val pointerSpeed: Float = 1.15f,
    val pointerAcceleration: Float = 1.35f,
    val pointerSmoothing: Float = 0.20f,
    val cursorSizeDp: Float = 24f,
    val cursorShape: CursorShape = CursorShape.ARROW,
    val cursorVisible: Boolean = true,
    val cursorColorArgb: Long = 0xFFFF1F71L,
    // Interaction
    val singleClickAction: ClickAction = ClickAction.DRAW_STROKE,
    val doubleClickAction: DoubleClickAction = DoubleClickAction.TOGGLE_DRAW_ERASE,
    val holdToDraw: Boolean = true,
    val holdToErase: Boolean = true,
    val clickAndDrag: Boolean = true,
    val cursorLocked: Boolean = false,
    // Appearance
    val controllerSizeDp: Float = 172f,
    val opacity: Float = 0.90f,
    val theme: ControllerTheme = ControllerTheme.CYBER_BLUE,
)

data class VirtualTouchpadConfig(
    // Sensitivity
    val horizontalSensitivity: Float = 1.1f,
    val verticalSensitivity: Float = 1.1f,
    val pointerSpeed: Float = 1.0f,
    val acceleration: Float = 1.25f,
    val precisionSensitivity: Float = 0.35f,
    // Gestures
    val singleTapEnabled: Boolean = true,
    val doubleTapEnabled: Boolean = true,
    val tapAndHoldDraw: Boolean = true,
    val oneFingerDragDraw: Boolean = false,
    val twoFingerPan: Boolean = true,
    val twoFingerZoom: Boolean = true,
    // Appearance
    val widthDp: Float = 212f,
    val heightDp: Float = 132f,
    val opacity: Float = 0.88f,
    val showBorder: Boolean = true,
    val backgroundAlpha: Float = 0.56f,
    val theme: ControllerTheme = ControllerTheme.STUDIO_PINK,
)

data class DirectionalControllerConfig(
    val stepSizeNorm: Float = 0.015f,
    val repeatIntervalMs: Int = 65,
    val initialRepeatDelayMs: Int = 240,
    val directionalSensitivity: Float = 1.0f,
    val diagonalSpeedFactor: Float = 0.78f,
    val buttonSizeDp: Float = 42f,
    val buttonSpacingDp: Float = 4f,
    val opacity: Float = 0.90f,
    val layoutStyle: DPadLayoutStyle = DPadLayoutStyle.CROSS_AND_DIAGONALS,
    val theme: ControllerTheme = ControllerTheme.AMBER_GOLD,
)

data class PrecisionControllerConfig(
    val precisionLevel: Float = 0.5f,
    val movementIncrementNorm: Float = 0.003f,
    val magnification: Float = 3.0f,
    val crosshairSizeDp: Float = 32f,
    val cursorSpeed: Float = 0.25f,
    val fineSensitivity: Float = 0.45f,
    val previewSizeDp: Float = 112f,
    val previewPosition: LoupePosition = LoupePosition.TOP_LEFT,
    val stabilization: Float = 0.55f,
    val showLoupe: Boolean = true,
    val theme: ControllerTheme = ControllerTheme.EMERALD,
    val opacity: Float = 0.94f,
)

data class HybridControllerConfig(
    val showJoystick: Boolean = true,
    val showDPad: Boolean = false,
    val showMousePad: Boolean = false,
    val showPrecisionNudge: Boolean = true,
    val showActionButtons: Boolean = true,
    val arrangement: HybridArrangement = HybridArrangement.HORIZONTAL_DECK,
    val actionButtons: List<ControllerAction> = listOf(
        ControllerAction.DRAW,
        ControllerAction.ERASE,
        ControllerAction.UNDO,
        ControllerAction.REDO,
        ControllerAction.PRECISION_TOGGLE,
    ),
    val scale: Float = 1.0f,
    val opacity: Float = 0.90f,
    val theme: ControllerTheme = ControllerTheme.STUDIO_PINK,
)

data class StrokeAssistanceConfig(
    val enabled: Boolean = true,
    val stabilizationEnabled: Boolean = true,
    val smoothingEnabled: Boolean = true,
    val jitterReductionEnabled: Boolean = true,
    val lineAssistEnabled: Boolean = false,
    val curveAssistEnabled: Boolean = false,
    val smoothingStrength: Float = 0.35f,
    val stabilizationDelayMs: Int = 24,
    val drawingSensitivity: Float = 1.0f,
    val simulatedPressureEnabled: Boolean = true,
    val simulatedPressureStrength: Float = 0.72f,
)

data class UniversalControllerSettings(
    val scale: Float = 1.0f,
    val opacity: Float = 0.92f,
    val visible: Boolean = true,
    val dockedMode: Boolean = false,
    val leftHanded: Boolean = false,
    val autoHideSeconds: Int = 0, // 0 = never auto-hide
    val hapticFeedback: Boolean = true,
    val showCursor: Boolean = true,
    val visibleDuringPlayback: Boolean = false,
    val cursorShape: CursorShape = CursorShape.CROSSHAIR,
    val cursorSizeDp: Float = 26f,
    val cursorStrokeWidthDp: Float = 1.8f,
    val cursorOpacity: Float = 1.0f,
    val cursorColorArgb: Long = 0xFFFF1F71L,
    val useThemeColorForCursor: Boolean = true,
    val showCursorCenterDot: Boolean = true,
    val showCursorHalo: Boolean = true,
    val showCursorToolBadge: Boolean = true,
    val showCursorActiveRing: Boolean = true,
    val cursorOffsetYDp: Float = 0f,
    val quickActionSlots: List<ControllerAction> = listOf(
        ControllerAction.DRAW,
        ControllerAction.ERASE,
        ControllerAction.UNDO,
        ControllerAction.REDO,
        ControllerAction.PRECISION_TOGGLE,
    ),
)

data class ControllerPosition(
    val xFrac: Float = 0.5f,
    val yFrac: Float = 0.78f,
)

data class ControllerPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val isBuiltIn: Boolean = false,
    val controllerType: ControllerType = ControllerType.JOYSTICK,
    val universal: UniversalControllerSettings = UniversalControllerSettings(),
    val joystick: VirtualJoystickConfig = VirtualJoystickConfig(),
    val mouse: VirtualMouseConfig = VirtualMouseConfig(),
    val touchpad: VirtualTouchpadConfig = VirtualTouchpadConfig(),
    val directional: DirectionalControllerConfig = DirectionalControllerConfig(),
    val precision: PrecisionControllerConfig = PrecisionControllerConfig(),
    val hybrid: HybridControllerConfig = HybridControllerConfig(),
    val strokeAssistance: StrokeAssistanceConfig = StrokeAssistanceConfig(),
)

data class VirtualControllerStore(
    val enabled: Boolean = false,
    val selectedType: ControllerType = ControllerType.JOYSTICK,
    val lastUsedType: ControllerType = ControllerType.JOYSTICK,
    val activePresetId: String? = null,
    val universal: UniversalControllerSettings = UniversalControllerSettings(),
    val joystick: VirtualJoystickConfig = VirtualJoystickConfig(),
    val mouse: VirtualMouseConfig = VirtualMouseConfig(),
    val touchpad: VirtualTouchpadConfig = VirtualTouchpadConfig(),
    val directional: DirectionalControllerConfig = DirectionalControllerConfig(),
    val precision: PrecisionControllerConfig = PrecisionControllerConfig(),
    val hybrid: HybridControllerConfig = HybridControllerConfig(),
    val strokeAssistance: StrokeAssistanceConfig = StrokeAssistanceConfig(),
    val positions: Map<ControllerType, ControllerPosition> = defaultPositions(),
    val customPresets: List<ControllerPreset> = emptyList(),
) {
    fun positionFor(type: ControllerType): ControllerPosition =
        positions[type] ?: defaultPositions()[type] ?: ControllerPosition()

    companion object {
        fun defaultPositions(): Map<ControllerType, ControllerPosition> = mapOf(
            ControllerType.JOYSTICK to ControllerPosition(0.76f, 0.72f),
            ControllerType.MOUSE to ControllerPosition(0.50f, 0.76f),
            ControllerType.TOUCHPAD to ControllerPosition(0.50f, 0.78f),
            ControllerType.DIRECTIONAL to ControllerPosition(0.78f, 0.72f),
            ControllerType.PRECISION to ControllerPosition(0.50f, 0.76f),
            ControllerType.HYBRID to ControllerPosition(0.50f, 0.80f),
        )
    }
}

object VirtualControllerJsonSerializer {

    private inline fun <reified E : Enum<E>> parseEnum(raw: String?, fallback: E): E =
        if (raw.isNullOrBlank()) fallback else runCatching { enumValueOf<E>(raw) }.getOrDefault(fallback)

    private fun actionListToJson(list: List<ControllerAction>): JSONArray =
        JSONArray().apply { list.forEach { put(it.name) } }

    private fun actionListFromJson(arr: JSONArray?, fallback: List<ControllerAction>): List<ControllerAction> {
        if (arr == null || arr.length() == 0) return fallback
        return buildList {
            for (i in 0 until arr.length()) {
                add(parseEnum(arr.optString(i), ControllerAction.NONE))
            }
        }
    }

    fun joystickToJson(c: VirtualJoystickConfig): JSONObject = JSONObject().apply {
        put("sensitivity", c.sensitivity.toDouble())
        put("minSpeed", c.minSpeed.toDouble())
        put("maxSpeed", c.maxSpeed.toDouble())
        put("acceleration", c.acceleration.toDouble())
        put("deceleration", c.deceleration.toDouble())
        put("smoothing", c.smoothing.toDouble())
        put("deadZone", c.deadZone.toDouble())
        put("responseCurve", c.responseCurve.name)
        put("joystickSizeDp", c.joystickSizeDp.toDouble())
        put("outerRingScale", c.outerRingScale.toDouble())
        put("thumbstickScale", c.thumbstickScale.toDouble())
        put("opacity", c.opacity.toDouble())
        put("theme", c.theme.name)
        put("backgroundAlpha", c.backgroundAlpha.toDouble())
        put("fixedBase", c.fixedBase)
        put("autoReturnToCenter", c.autoReturnToCenter)
        put("invertX", c.invertX)
        put("invertY", c.invertY)
        put("canvasRelativeMovement", c.canvasRelativeMovement)
        put("enableDiagonalMovement", c.enableDiagonalMovement)
    }

    fun joystickFromJson(o: JSONObject?): VirtualJoystickConfig {
        if (o == null) return VirtualJoystickConfig()
        val d = VirtualJoystickConfig()
        return VirtualJoystickConfig(
            sensitivity = o.optDouble("sensitivity", d.sensitivity.toDouble()).toFloat(),
            minSpeed = o.optDouble("minSpeed", d.minSpeed.toDouble()).toFloat(),
            maxSpeed = o.optDouble("maxSpeed", d.maxSpeed.toDouble()).toFloat(),
            acceleration = o.optDouble("acceleration", d.acceleration.toDouble()).toFloat(),
            deceleration = o.optDouble("deceleration", d.deceleration.toDouble()).toFloat(),
            smoothing = o.optDouble("smoothing", d.smoothing.toDouble()).toFloat(),
            deadZone = o.optDouble("deadZone", d.deadZone.toDouble()).toFloat(),
            responseCurve = parseEnum(o.optString("responseCurve"), d.responseCurve),
            joystickSizeDp = o.optDouble("joystickSizeDp", d.joystickSizeDp.toDouble()).toFloat(),
            outerRingScale = o.optDouble("outerRingScale", d.outerRingScale.toDouble()).toFloat(),
            thumbstickScale = o.optDouble("thumbstickScale", d.thumbstickScale.toDouble()).toFloat(),
            opacity = o.optDouble("opacity", d.opacity.toDouble()).toFloat(),
            theme = parseEnum(o.optString("theme"), d.theme),
            backgroundAlpha = o.optDouble("backgroundAlpha", d.backgroundAlpha.toDouble()).toFloat(),
            fixedBase = o.optBoolean("fixedBase", d.fixedBase),
            autoReturnToCenter = o.optBoolean("autoReturnToCenter", d.autoReturnToCenter),
            invertX = o.optBoolean("invertX", d.invertX),
            invertY = o.optBoolean("invertY", d.invertY),
            canvasRelativeMovement = o.optBoolean("canvasRelativeMovement", d.canvasRelativeMovement),
            enableDiagonalMovement = o.optBoolean("enableDiagonalMovement", d.enableDiagonalMovement),
        )
    }

    fun mouseToJson(c: VirtualMouseConfig): JSONObject = JSONObject().apply {
        put("pointerSpeed", c.pointerSpeed.toDouble())
        put("pointerAcceleration", c.pointerAcceleration.toDouble())
        put("pointerSmoothing", c.pointerSmoothing.toDouble())
        put("cursorSizeDp", c.cursorSizeDp.toDouble())
        put("cursorShape", c.cursorShape.name)
        put("cursorVisible", c.cursorVisible)
        put("cursorColorArgb", c.cursorColorArgb)
        put("singleClickAction", c.singleClickAction.name)
        put("doubleClickAction", c.doubleClickAction.name)
        put("holdToDraw", c.holdToDraw)
        put("holdToErase", c.holdToErase)
        put("clickAndDrag", c.clickAndDrag)
        put("cursorLocked", c.cursorLocked)
        put("controllerSizeDp", c.controllerSizeDp.toDouble())
        put("opacity", c.opacity.toDouble())
        put("theme", c.theme.name)
    }

    fun mouseFromJson(o: JSONObject?): VirtualMouseConfig {
        if (o == null) return VirtualMouseConfig()
        val d = VirtualMouseConfig()
        return VirtualMouseConfig(
            pointerSpeed = o.optDouble("pointerSpeed", d.pointerSpeed.toDouble()).toFloat(),
            pointerAcceleration = o.optDouble("pointerAcceleration", d.pointerAcceleration.toDouble()).toFloat(),
            pointerSmoothing = o.optDouble("pointerSmoothing", d.pointerSmoothing.toDouble()).toFloat(),
            cursorSizeDp = o.optDouble("cursorSizeDp", d.cursorSizeDp.toDouble()).toFloat(),
            cursorShape = parseEnum(o.optString("cursorShape"), d.cursorShape),
            cursorVisible = o.optBoolean("cursorVisible", d.cursorVisible),
            cursorColorArgb = o.optLong("cursorColorArgb", d.cursorColorArgb),
            singleClickAction = parseEnum(o.optString("singleClickAction"), d.singleClickAction),
            doubleClickAction = parseEnum(o.optString("doubleClickAction"), d.doubleClickAction),
            holdToDraw = o.optBoolean("holdToDraw", d.holdToDraw),
            holdToErase = o.optBoolean("holdToErase", d.holdToErase),
            clickAndDrag = o.optBoolean("clickAndDrag", d.clickAndDrag),
            cursorLocked = o.optBoolean("cursorLocked", d.cursorLocked),
            controllerSizeDp = o.optDouble("controllerSizeDp", d.controllerSizeDp.toDouble()).toFloat(),
            opacity = o.optDouble("opacity", d.opacity.toDouble()).toFloat(),
            theme = parseEnum(o.optString("theme"), d.theme),
        )
    }

    fun touchpadToJson(c: VirtualTouchpadConfig): JSONObject = JSONObject().apply {
        put("horizontalSensitivity", c.horizontalSensitivity.toDouble())
        put("verticalSensitivity", c.verticalSensitivity.toDouble())
        put("pointerSpeed", c.pointerSpeed.toDouble())
        put("acceleration", c.acceleration.toDouble())
        put("precisionSensitivity", c.precisionSensitivity.toDouble())
        put("singleTapEnabled", c.singleTapEnabled)
        put("doubleTapEnabled", c.doubleTapEnabled)
        put("tapAndHoldDraw", c.tapAndHoldDraw)
        put("oneFingerDragDraw", c.oneFingerDragDraw)
        put("twoFingerPan", c.twoFingerPan)
        put("twoFingerZoom", c.twoFingerZoom)
        put("widthDp", c.widthDp.toDouble())
        put("heightDp", c.heightDp.toDouble())
        put("opacity", c.opacity.toDouble())
        put("showBorder", c.showBorder)
        put("backgroundAlpha", c.backgroundAlpha.toDouble())
        put("theme", c.theme.name)
    }

    fun touchpadFromJson(o: JSONObject?): VirtualTouchpadConfig {
        if (o == null) return VirtualTouchpadConfig()
        val d = VirtualTouchpadConfig()
        return VirtualTouchpadConfig(
            horizontalSensitivity = o.optDouble("horizontalSensitivity", d.horizontalSensitivity.toDouble()).toFloat(),
            verticalSensitivity = o.optDouble("verticalSensitivity", d.verticalSensitivity.toDouble()).toFloat(),
            pointerSpeed = o.optDouble("pointerSpeed", d.pointerSpeed.toDouble()).toFloat(),
            acceleration = o.optDouble("acceleration", d.acceleration.toDouble()).toFloat(),
            precisionSensitivity = o.optDouble("precisionSensitivity", d.precisionSensitivity.toDouble()).toFloat(),
            singleTapEnabled = o.optBoolean("singleTapEnabled", d.singleTapEnabled),
            doubleTapEnabled = o.optBoolean("doubleTapEnabled", d.doubleTapEnabled),
            tapAndHoldDraw = o.optBoolean("tapAndHoldDraw", d.tapAndHoldDraw),
            oneFingerDragDraw = o.optBoolean("oneFingerDragDraw", d.oneFingerDragDraw),
            twoFingerPan = o.optBoolean("twoFingerPan", d.twoFingerPan),
            twoFingerZoom = o.optBoolean("twoFingerZoom", d.twoFingerZoom),
            widthDp = o.optDouble("widthDp", d.widthDp.toDouble()).toFloat(),
            heightDp = o.optDouble("heightDp", d.heightDp.toDouble()).toFloat(),
            opacity = o.optDouble("opacity", d.opacity.toDouble()).toFloat(),
            showBorder = o.optBoolean("showBorder", d.showBorder),
            backgroundAlpha = o.optDouble("backgroundAlpha", d.backgroundAlpha.toDouble()).toFloat(),
            theme = parseEnum(o.optString("theme"), d.theme),
        )
    }

    fun directionalToJson(c: DirectionalControllerConfig): JSONObject = JSONObject().apply {
        put("stepSizeNorm", c.stepSizeNorm.toDouble())
        put("repeatIntervalMs", c.repeatIntervalMs)
        put("initialRepeatDelayMs", c.initialRepeatDelayMs)
        put("directionalSensitivity", c.directionalSensitivity.toDouble())
        put("diagonalSpeedFactor", c.diagonalSpeedFactor.toDouble())
        put("buttonSizeDp", c.buttonSizeDp.toDouble())
        put("buttonSpacingDp", c.buttonSpacingDp.toDouble())
        put("opacity", c.opacity.toDouble())
        put("layoutStyle", c.layoutStyle.name)
        put("theme", c.theme.name)
    }

    fun directionalFromJson(o: JSONObject?): DirectionalControllerConfig {
        if (o == null) return DirectionalControllerConfig()
        val d = DirectionalControllerConfig()
        return DirectionalControllerConfig(
            stepSizeNorm = o.optDouble("stepSizeNorm", d.stepSizeNorm.toDouble()).toFloat(),
            repeatIntervalMs = o.optInt("repeatIntervalMs", d.repeatIntervalMs),
            initialRepeatDelayMs = o.optInt("initialRepeatDelayMs", d.initialRepeatDelayMs),
            directionalSensitivity = o.optDouble("directionalSensitivity", d.directionalSensitivity.toDouble()).toFloat(),
            diagonalSpeedFactor = o.optDouble("diagonalSpeedFactor", d.diagonalSpeedFactor.toDouble()).toFloat(),
            buttonSizeDp = o.optDouble("buttonSizeDp", d.buttonSizeDp.toDouble()).toFloat(),
            buttonSpacingDp = o.optDouble("buttonSpacingDp", d.buttonSpacingDp.toDouble()).toFloat(),
            opacity = o.optDouble("opacity", d.opacity.toDouble()).toFloat(),
            layoutStyle = parseEnum(o.optString("layoutStyle"), d.layoutStyle),
            theme = parseEnum(o.optString("theme"), d.theme),
        )
    }

    fun precisionToJson(c: PrecisionControllerConfig): JSONObject = JSONObject().apply {
        put("precisionLevel", c.precisionLevel.toDouble())
        put("movementIncrementNorm", c.movementIncrementNorm.toDouble())
        put("magnification", c.magnification.toDouble())
        put("crosshairSizeDp", c.crosshairSizeDp.toDouble())
        put("cursorSpeed", c.cursorSpeed.toDouble())
        put("fineSensitivity", c.fineSensitivity.toDouble())
        put("previewSizeDp", c.previewSizeDp.toDouble())
        put("previewPosition", c.previewPosition.name)
        put("stabilization", c.stabilization.toDouble())
        put("showLoupe", c.showLoupe)
        put("theme", c.theme.name)
        put("opacity", c.opacity.toDouble())
    }

    fun precisionFromJson(o: JSONObject?): PrecisionControllerConfig {
        if (o == null) return PrecisionControllerConfig()
        val d = PrecisionControllerConfig()
        return PrecisionControllerConfig(
            precisionLevel = o.optDouble("precisionLevel", d.precisionLevel.toDouble()).toFloat(),
            movementIncrementNorm = o.optDouble("movementIncrementNorm", d.movementIncrementNorm.toDouble()).toFloat(),
            magnification = o.optDouble("magnification", d.magnification.toDouble()).toFloat(),
            crosshairSizeDp = o.optDouble("crosshairSizeDp", d.crosshairSizeDp.toDouble()).toFloat(),
            cursorSpeed = o.optDouble("cursorSpeed", d.cursorSpeed.toDouble()).toFloat(),
            fineSensitivity = o.optDouble("fineSensitivity", d.fineSensitivity.toDouble()).toFloat(),
            previewSizeDp = o.optDouble("previewSizeDp", d.previewSizeDp.toDouble()).toFloat(),
            previewPosition = parseEnum(o.optString("previewPosition"), d.previewPosition),
            stabilization = o.optDouble("stabilization", d.stabilization.toDouble()).toFloat(),
            showLoupe = o.optBoolean("showLoupe", d.showLoupe),
            theme = parseEnum(o.optString("theme"), d.theme),
            opacity = o.optDouble("opacity", d.opacity.toDouble()).toFloat(),
        )
    }

    fun hybridToJson(c: HybridControllerConfig): JSONObject = JSONObject().apply {
        put("showJoystick", c.showJoystick)
        put("showDPad", c.showDPad)
        put("showMousePad", c.showMousePad)
        put("showPrecisionNudge", c.showPrecisionNudge)
        put("showActionButtons", c.showActionButtons)
        put("arrangement", c.arrangement.name)
        put("actionButtons", actionListToJson(c.actionButtons))
        put("scale", c.scale.toDouble())
        put("opacity", c.opacity.toDouble())
        put("theme", c.theme.name)
    }

    fun hybridFromJson(o: JSONObject?): HybridControllerConfig {
        if (o == null) return HybridControllerConfig()
        val d = HybridControllerConfig()
        return HybridControllerConfig(
            showJoystick = o.optBoolean("showJoystick", d.showJoystick),
            showDPad = o.optBoolean("showDPad", d.showDPad),
            showMousePad = o.optBoolean("showMousePad", d.showMousePad),
            showPrecisionNudge = o.optBoolean("showPrecisionNudge", d.showPrecisionNudge),
            showActionButtons = o.optBoolean("showActionButtons", d.showActionButtons),
            arrangement = parseEnum(o.optString("arrangement"), d.arrangement),
            actionButtons = actionListFromJson(o.optJSONArray("actionButtons"), d.actionButtons),
            scale = o.optDouble("scale", d.scale.toDouble()).toFloat(),
            opacity = o.optDouble("opacity", d.opacity.toDouble()).toFloat(),
            theme = parseEnum(o.optString("theme"), d.theme),
        )
    }

    fun assistanceToJson(c: StrokeAssistanceConfig): JSONObject = JSONObject().apply {
        put("enabled", c.enabled)
        put("stabilizationEnabled", c.stabilizationEnabled)
        put("smoothingEnabled", c.smoothingEnabled)
        put("jitterReductionEnabled", c.jitterReductionEnabled)
        put("lineAssistEnabled", c.lineAssistEnabled)
        put("curveAssistEnabled", c.curveAssistEnabled)
        put("smoothingStrength", c.smoothingStrength.toDouble())
        put("stabilizationDelayMs", c.stabilizationDelayMs)
        put("drawingSensitivity", c.drawingSensitivity.toDouble())
        put("simulatedPressureEnabled", c.simulatedPressureEnabled)
        put("simulatedPressureStrength", c.simulatedPressureStrength.toDouble())
    }

    fun assistanceFromJson(o: JSONObject?): StrokeAssistanceConfig {
        if (o == null) return StrokeAssistanceConfig()
        val d = StrokeAssistanceConfig()
        return StrokeAssistanceConfig(
            enabled = o.optBoolean("enabled", d.enabled),
            stabilizationEnabled = o.optBoolean("stabilizationEnabled", d.stabilizationEnabled),
            smoothingEnabled = o.optBoolean("smoothingEnabled", d.smoothingEnabled),
            jitterReductionEnabled = o.optBoolean("jitterReductionEnabled", d.jitterReductionEnabled),
            lineAssistEnabled = o.optBoolean("lineAssistEnabled", d.lineAssistEnabled),
            curveAssistEnabled = o.optBoolean("curveAssistEnabled", d.curveAssistEnabled),
            smoothingStrength = o.optDouble("smoothingStrength", d.smoothingStrength.toDouble()).toFloat(),
            stabilizationDelayMs = o.optInt("stabilizationDelayMs", d.stabilizationDelayMs),
            drawingSensitivity = o.optDouble("drawingSensitivity", d.drawingSensitivity.toDouble()).toFloat(),
            simulatedPressureEnabled = o.optBoolean("simulatedPressureEnabled", d.simulatedPressureEnabled),
            simulatedPressureStrength = o.optDouble("simulatedPressureStrength", d.simulatedPressureStrength.toDouble()).toFloat(),
        )
    }

    fun universalToJson(c: UniversalControllerSettings): JSONObject = JSONObject().apply {
        put("scale", c.scale.toDouble())
        put("opacity", c.opacity.toDouble())
        put("visible", c.visible)
        put("dockedMode", c.dockedMode)
        put("leftHanded", c.leftHanded)
        put("autoHideSeconds", c.autoHideSeconds)
        put("hapticFeedback", c.hapticFeedback)
        put("showCursor", c.showCursor)
        put("visibleDuringPlayback", c.visibleDuringPlayback)
        put("cursorShape", c.cursorShape.name)
        put("cursorSizeDp", c.cursorSizeDp.toDouble())
        put("cursorStrokeWidthDp", c.cursorStrokeWidthDp.toDouble())
        put("cursorOpacity", c.cursorOpacity.toDouble())
        put("cursorColorArgb", c.cursorColorArgb)
        put("useThemeColorForCursor", c.useThemeColorForCursor)
        put("showCursorCenterDot", c.showCursorCenterDot)
        put("showCursorHalo", c.showCursorHalo)
        put("showCursorToolBadge", c.showCursorToolBadge)
        put("showCursorActiveRing", c.showCursorActiveRing)
        put("cursorOffsetYDp", c.cursorOffsetYDp.toDouble())
        put("quickActionSlots", actionListToJson(c.quickActionSlots))
    }

    fun universalFromJson(o: JSONObject?): UniversalControllerSettings {
        if (o == null) return UniversalControllerSettings()
        val d = UniversalControllerSettings()
        return UniversalControllerSettings(
            scale = o.optDouble("scale", d.scale.toDouble()).toFloat(),
            opacity = o.optDouble("opacity", d.opacity.toDouble()).toFloat(),
            visible = o.optBoolean("visible", d.visible),
            dockedMode = o.optBoolean("dockedMode", d.dockedMode),
            leftHanded = o.optBoolean("leftHanded", d.leftHanded),
            autoHideSeconds = o.optInt("autoHideSeconds", d.autoHideSeconds),
            hapticFeedback = o.optBoolean("hapticFeedback", d.hapticFeedback),
            showCursor = o.optBoolean("showCursor", d.showCursor),
            visibleDuringPlayback = o.optBoolean("visibleDuringPlayback", d.visibleDuringPlayback),
            cursorShape = parseEnum(o.optString("cursorShape"), d.cursorShape),
            cursorSizeDp = o.optDouble("cursorSizeDp", d.cursorSizeDp.toDouble()).toFloat().coerceIn(14f, 56f),
            cursorStrokeWidthDp = o.optDouble("cursorStrokeWidthDp", d.cursorStrokeWidthDp.toDouble()).toFloat().coerceIn(1f, 4f),
            cursorOpacity = o.optDouble("cursorOpacity", d.cursorOpacity.toDouble()).toFloat().coerceIn(0.3f, 1f),
            cursorColorArgb = o.optLong("cursorColorArgb", d.cursorColorArgb),
            useThemeColorForCursor = o.optBoolean("useThemeColorForCursor", d.useThemeColorForCursor),
            showCursorCenterDot = o.optBoolean("showCursorCenterDot", d.showCursorCenterDot),
            showCursorHalo = o.optBoolean("showCursorHalo", d.showCursorHalo),
            showCursorToolBadge = o.optBoolean("showCursorToolBadge", d.showCursorToolBadge),
            showCursorActiveRing = o.optBoolean("showCursorActiveRing", d.showCursorActiveRing),
            cursorOffsetYDp = o.optDouble("cursorOffsetYDp", d.cursorOffsetYDp.toDouble()).toFloat().coerceIn(-36f, 36f),
            quickActionSlots = actionListFromJson(o.optJSONArray("quickActionSlots"), d.quickActionSlots),
        )
    }

    fun presetToJson(p: ControllerPreset): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("name", p.name)
        put("description", p.description)
        put("isBuiltIn", p.isBuiltIn)
        put("controllerType", p.controllerType.name)
        put("universal", universalToJson(p.universal))
        put("joystick", joystickToJson(p.joystick))
        put("mouse", mouseToJson(p.mouse))
        put("touchpad", touchpadToJson(p.touchpad))
        put("directional", directionalToJson(p.directional))
        put("precision", precisionToJson(p.precision))
        put("hybrid", hybridToJson(p.hybrid))
        put("strokeAssistance", assistanceToJson(p.strokeAssistance))
    }

    fun presetFromJson(o: JSONObject): ControllerPreset = ControllerPreset(
        id = o.optString("id", UUID.randomUUID().toString()),
        name = o.optString("name", "Preset"),
        description = o.optString("description", ""),
        isBuiltIn = o.optBoolean("isBuiltIn", false),
        controllerType = parseEnum(o.optString("controllerType"), ControllerType.JOYSTICK),
        universal = universalFromJson(o.optJSONObject("universal")),
        joystick = joystickFromJson(o.optJSONObject("joystick")),
        mouse = mouseFromJson(o.optJSONObject("mouse")),
        touchpad = touchpadFromJson(o.optJSONObject("touchpad")),
        directional = directionalFromJson(o.optJSONObject("directional")),
        precision = precisionFromJson(o.optJSONObject("precision")),
        hybrid = hybridFromJson(o.optJSONObject("hybrid")),
        strokeAssistance = assistanceFromJson(o.optJSONObject("strokeAssistance")),
    )

    fun storeToJson(s: VirtualControllerStore): String {
        val root = JSONObject()
        root.put("enabled", s.enabled)
        root.put("selectedType", s.selectedType.name)
        root.put("lastUsedType", s.lastUsedType.name)
        if (s.activePresetId != null) root.put("activePresetId", s.activePresetId)
        root.put("universal", universalToJson(s.universal))
        root.put("joystick", joystickToJson(s.joystick))
        root.put("mouse", mouseToJson(s.mouse))
        root.put("touchpad", touchpadToJson(s.touchpad))
        root.put("directional", directionalToJson(s.directional))
        root.put("precision", precisionToJson(s.precision))
        root.put("hybrid", hybridToJson(s.hybrid))
        root.put("strokeAssistance", assistanceToJson(s.strokeAssistance))
        val posObj = JSONObject()
        s.positions.forEach { (type, pos) ->
            posObj.put(type.name, JSONObject().apply {
                put("x", pos.xFrac.toDouble())
                put("y", pos.yFrac.toDouble())
            })
        }
        root.put("positions", posObj)
        val presetsArr = JSONArray()
        s.customPresets.forEach { presetsArr.put(presetToJson(it)) }
        root.put("customPresets", presetsArr)
        return root.toString()
    }

    fun storeFromJson(raw: String): VirtualControllerStore {
        return runCatching {
            val root = JSONObject(raw)
            val d = VirtualControllerStore()
            val posMap = VirtualControllerStore.defaultPositions().toMutableMap()
            root.optJSONObject("positions")?.let { po ->
                ControllerType.entries.forEach { type ->
                    po.optJSONObject(type.name)?.let { xy ->
                        posMap[type] = ControllerPosition(
                            xFrac = xy.optDouble("x", posMap[type]?.xFrac?.toDouble() ?: 0.5).toFloat().coerceIn(0.05f, 0.95f),
                            yFrac = xy.optDouble("y", posMap[type]?.yFrac?.toDouble() ?: 0.78).toFloat().coerceIn(0.08f, 0.95f),
                        )
                    }
                }
            }
            val presets = buildList {
                val arr = root.optJSONArray("customPresets")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { add(presetFromJson(it)) }
                    }
                }
            }
            VirtualControllerStore(
                enabled = root.optBoolean("enabled", d.enabled),
                selectedType = parseEnum(root.optString("selectedType"), d.selectedType),
                lastUsedType = parseEnum(root.optString("lastUsedType"), d.lastUsedType),
                activePresetId = root.optString("activePresetId").takeIf { it.isNotBlank() },
                universal = universalFromJson(root.optJSONObject("universal")),
                joystick = joystickFromJson(root.optJSONObject("joystick")),
                mouse = mouseFromJson(root.optJSONObject("mouse")),
                touchpad = touchpadFromJson(root.optJSONObject("touchpad")),
                directional = directionalFromJson(root.optJSONObject("directional")),
                precision = precisionFromJson(root.optJSONObject("precision")),
                hybrid = hybridFromJson(root.optJSONObject("hybrid")),
                strokeAssistance = assistanceFromJson(root.optJSONObject("strokeAssistance")),
                positions = posMap,
                customPresets = presets,
            )
        }.getOrDefault(VirtualControllerStore())
    }
}
