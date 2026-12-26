package com.example.engine

import android.content.Context
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.data.model.ClickAction
import com.example.data.model.ControllerAction
import com.example.data.model.ControllerPosition
import com.example.data.model.ControllerPreset
import com.example.data.model.ControllerType
import com.example.data.model.DirectionalControllerConfig
import com.example.data.model.DoubleClickAction
import com.example.data.model.DrawingTool
import com.example.data.model.HybridControllerConfig
import com.example.data.model.NormalizedPoint
import com.example.data.model.PrecisionControllerConfig
import com.example.data.model.SelectMode
import com.example.data.model.StrokeAssistanceConfig
import com.example.data.model.StrokeElement
import com.example.data.model.UniversalControllerSettings
import com.example.data.model.VirtualControllerStore
import com.example.data.model.VirtualJoystickConfig
import com.example.data.model.VirtualMouseConfig
import com.example.data.model.VirtualTouchpadConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Central state manager for the Virtual Drawing Control System.
 * High-frequency cursor coordinates & stroke previews live in fine-grained Compose
 * mutable state so continuous 60fps cursor movement only redraws the canvas & cursor
 * overlays without recomposing the entire EditorScreen.
 */
@Stable
class DrawingControllerManager(context: Context) {

    private val settingsManager = ControllerSettingsManager(context)
    val dispatcher = DrawingInputDispatcher()

    private val _store = MutableStateFlow(settingsManager.loadStore())
    val store: StateFlow<VirtualControllerStore> = _store.asStateFlow()

    // Fine-grained high-frequency cursor & runtime state (zero full-screen recomposition)
    var cursorX by mutableFloatStateOf(0.5f)
        private set
    var cursorY by mutableFloatStateOf(0.5f)
        private set
    var activeVirtualStroke by mutableStateOf<StrokeElement?>(null)
        private set
    var isDrawingHeld by mutableStateOf(false)
        private set
    var isEraseMode by mutableStateOf(false)
        private set
    var isDrawLocked by mutableStateOf(false)
        private set
    var isPrecisionActive by mutableStateOf(false)
        private set
    var isMinimized by mutableStateOf(false)
        private set
    var isAutoHidden by mutableStateOf(false)
        private set
    var lastInteractionMs by mutableLongStateOf(System.currentTimeMillis())
        private set
    var canUndoLiveMove by mutableStateOf(false)
        private set
    var canRedoLiveMove by mutableStateOf(false)
        private set
    var activeLassoPolygon by mutableStateOf<List<NormalizedPoint>>(emptyList())
        private set
    var activeTool by mutableStateOf(DrawingTool.DRAW)
        private set
    var activeSelectMode by mutableStateOf(SelectMode.STROKE)
        private set
    var isLassoActive by mutableStateOf(false)
        private set
    var isSelectDragActive by mutableStateOf(false)
        private set

    private val rawLassoPoints = mutableListOf<NormalizedPoint>()
    private var lastStrokeMoveMs: Long = 0L

    // Tool-specific callbacks bound from VirtualControllerOverlayHost
    private var boundOnLassoCommit: ((List<NormalizedPoint>) -> Unit)? = null
    private var boundOnFillTap: ((Float, Float) -> Unit)? = null
    private var boundOnEyedropperTap: ((Float, Float) -> Unit)? = null
    private var boundOnSelectTap: ((Float, Float) -> Unit)? = null
    private var boundOnSelectDrag: ((Float, Float) -> Unit)? = null
    private var boundOnSelectDragStart: (() -> Unit)? = null
    private var boundOnTextTap: ((Float, Float) -> Unit)? = null
    private var boundHasSelectedElement: (() -> Boolean)? = null
    private var selectDragCheckpointRecorded: Boolean = false

    fun bindToolContext(
        tool: DrawingTool,
        selectMode: SelectMode,
        onLassoCommit: (List<NormalizedPoint>) -> Unit,
        onFillTap: (Float, Float) -> Unit,
        onEyedropperTap: (Float, Float) -> Unit,
        onSelectTap: (Float, Float) -> Unit,
        onSelectDrag: (Float, Float) -> Unit,
        onSelectDragStart: () -> Unit,
        onTextTap: (Float, Float) -> Unit,
        hasSelectedElement: () -> Boolean,
    ) {
        if (activeTool != tool || activeSelectMode != selectMode) {
            if (isLassoActive || isSelectDragActive) {
                cancelActiveStroke()
            }
            activeTool = tool
            activeSelectMode = selectMode
        }
        boundOnLassoCommit = onLassoCommit
        boundOnFillTap = onFillTap
        boundOnEyedropperTap = onEyedropperTap
        boundOnSelectTap = onSelectTap
        boundOnSelectDrag = onSelectDrag
        boundOnSelectDragStart = onSelectDragStart
        boundOnTextTap = onTextTap
        boundHasSelectedElement = hasSelectedElement
    }

    fun triggerBoundFill(x: Float, y: Float) { boundOnFillTap?.invoke(x, y) }
    fun triggerBoundEyedropper(x: Float, y: Float) { boundOnEyedropperTap?.invoke(x, y) }
    fun triggerBoundSelect(x: Float, y: Float) { boundOnSelectTap?.invoke(x, y) }

    /** Short badge text for the virtual cursor & controller status reflecting the active tool. */
    fun activeToolCursorLabel(): String = when {
        isEraseMode || activeTool == DrawingTool.ERASER -> "ERASE"
        activeTool == DrawingTool.SHAPES -> "SHAPE"
        activeTool == DrawingTool.SELECT -> when (activeSelectMode) {
            SelectMode.LASSO -> if (isLassoActive) "LASSO…" else "LASSO"
            SelectMode.LAYER -> if (isSelectDragActive) "MOVE LYR" else "LAYER"
            SelectMode.STROKE -> if (isSelectDragActive) "DRAG…" else "SELECT"
        }
        activeTool == DrawingTool.FILL -> "FILL"
        activeTool == DrawingTool.EYEDROPPER -> "PICK"
        activeTool == DrawingTool.TEXT -> "TEXT"
        activeTool == DrawingTool.DRAW -> "DRAW"
        else -> activeTool.name.take(5)
    }

    private fun syncLiveHistoryFlags() {
        canUndoLiveMove = dispatcher.canUndoLiveMove
        canRedoLiveMove = dispatcher.canRedoLiveMove
    }

    // Canvas transform synced from InteractiveAnimationCanvas layout
    var viewportTransform by mutableStateOf(
        CanvasCoordinateMapper.CanvasViewportTransform(canvasWidthPx = 600f, canvasHeightPx = 600f)
    )
        private set

    // Dialog/sheet visibility states
    var showSelectorSheet by mutableStateOf(false)
    var activeSettingsSheetType by mutableStateOf<ControllerType?>(null)

    fun syncViewportTransform(
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        zoom: Float,
        panX: Float,
        panY: Float,
        flipHorizontal: Boolean,
        flipVertical: Boolean,
    ) {
        viewportTransform = CanvasCoordinateMapper.CanvasViewportTransform(
            canvasWidthPx = canvasWidthPx.coerceAtLeast(1f),
            canvasHeightPx = canvasHeightPx.coerceAtLeast(1f),
            zoom = zoom,
            panX = panX,
            panY = panY,
            flipHorizontal = flipHorizontal,
            flipVertical = flipVertical,
        )
    }

    fun markInteraction() {
        lastInteractionMs = System.currentTimeMillis()
        if (isAutoHidden) isAutoHidden = false
    }

    fun checkAutoHide(nowMs: Long = System.currentTimeMillis()) {
        val secs = _store.value.universal.autoHideSeconds
        if (secs <= 0 || isDrawingHeld || isDrawLocked || dispatcher.isStrokeActive) {
            if (isAutoHidden) isAutoHidden = false
            return
        }
        val idleMs = nowMs - lastInteractionMs
        if (idleMs > secs * 1000L && !isAutoHidden) {
            isAutoHidden = true
        }
    }

    private fun updateStore(transform: (VirtualControllerStore) -> VirtualControllerStore) {
        val updated = transform(_store.value)
        _store.value = updated
        settingsManager.saveStore(updated)
    }

    // Enable / switch without ever losing existing canvas strokes
    fun setEnabled(enabled: Boolean) {
        if (!enabled) cancelActiveStroke()
        markInteraction()
        updateStore { it.copy(enabled = enabled) }
    }

    fun selectController(type: ControllerType, enableNow: Boolean = true) {
        cancelActiveStroke()
        markInteraction()
        isMinimized = false
        updateStore {
            it.copy(
                selectedType = type,
                lastUsedType = type,
                enabled = if (enableNow) true else it.enabled,
            )
        }
    }

    fun toggleVisibility() {
        markInteraction()
        updateStore { it.copy(universal = it.universal.copy(visible = !it.universal.visible)) }
    }

    fun toggleMinimized() {
        markInteraction()
        isMinimized = !isMinimized
    }

    fun resetCursor() {
        markInteraction()
        cursorX = 0.5f
        cursorY = 0.5f
        if (dispatcher.isStrokeActive) {
            dispatcher.moveStroke(
                normX = cursorX,
                normY = cursorY,
                assistance = _store.value.strokeAssistance,
                extraStabilization = activeExtraStabilization(),
                onPreviewChanged = { activeVirtualStroke = it },
            )
        }
    }

    fun setCursorPosition(x: Float, y: Float) {
        val clamped = CanvasCoordinateMapper.clampCursor(x, y)
        cursorX = clamped.x
        cursorY = clamped.y
    }

    fun beginLiveMoveGesture() {
        markInteraction()
        if (dispatcher.isStrokeActive) {
            dispatcher.markLiveMoveCheckpoint()
            syncLiveHistoryFlags()
        }
    }

    fun endLiveMoveGesture() {
        if (dispatcher.isStrokeActive) {
            dispatcher.markLiveMoveCheckpoint()
            syncLiveHistoryFlags()
        }
    }

    fun undoLiveMove(): Boolean {
        markInteraction()
        val tip = dispatcher.undoLiveMove { activeVirtualStroke = it }
        syncLiveHistoryFlags()
        if (tip != null) {
            val clamped = CanvasCoordinateMapper.clampCursor(tip.x, tip.y)
            cursorX = clamped.x
            cursorY = clamped.y
            return true
        }
        return false
    }

    fun redoLiveMove(): Boolean {
        markInteraction()
        val tip = dispatcher.redoLiveMove { activeVirtualStroke = it }
        syncLiveHistoryFlags()
        if (tip != null) {
            val clamped = CanvasCoordinateMapper.clampCursor(tip.x, tip.y)
            cursorX = clamped.x
            cursorY = clamped.y
            return true
        }
        return false
    }

    fun moveCursorByCanvasDelta(
        dxNorm: Float,
        dyNorm: Float,
        canvasRelative: Boolean = true,
        discreteStep: Boolean = false,
    ) {
        val now = System.currentTimeMillis()
        if (dispatcher.isStrokeActive && (discreteStep || (lastStrokeMoveMs > 0L && now - lastStrokeMoveMs > 280L))) {
            dispatcher.markLiveMoveCheckpoint()
        }
        val mapped = CanvasCoordinateMapper.deltaNormToCanvasNorm(dxNorm, dyNorm, viewportTransform, canvasRelative)
        val clamped = CanvasCoordinateMapper.clampCursor(cursorX + mapped.x, cursorY + mapped.y)
        val actualDx = clamped.x - cursorX
        val actualDy = clamped.y - cursorY
        cursorX = clamped.x
        cursorY = clamped.y
        if (isLassoActive) {
            if (LassoEngine.appendFreehandPoint(rawLassoPoints, NormalizedPoint(cursorX, cursorY, 1f))) {
                activeLassoPolygon = rawLassoPoints.toList()
            }
            lastStrokeMoveMs = now
        } else if (isSelectDragActive) {
            if (kotlin.math.abs(actualDx) > 0.0004f || kotlin.math.abs(actualDy) > 0.0004f) {
                if (!selectDragCheckpointRecorded) {
                    boundOnSelectDragStart?.invoke()
                    selectDragCheckpointRecorded = true
                }
                boundOnSelectDrag?.invoke(actualDx, actualDy)
            }
            lastStrokeMoveMs = now
        } else if (dispatcher.isStrokeActive) {
            dispatcher.moveStroke(
                normX = cursorX,
                normY = cursorY,
                assistance = _store.value.strokeAssistance,
                extraStabilization = activeExtraStabilization(),
                nowMs = now,
                onPreviewChanged = { activeVirtualStroke = it },
            )
            if (discreteStep) {
                dispatcher.markLiveMoveCheckpoint()
            }
            lastStrokeMoveMs = now
            syncLiveHistoryFlags()
        }
        markInteraction()
    }

    private fun activeExtraStabilization(): Float {
        return when (_store.value.selectedType) {
            ControllerType.PRECISION -> _store.value.precision.stabilization
            ControllerType.JOYSTICK -> _store.value.joystick.smoothing * 0.4f
            else -> 0f
        }
    }

    // Stroke / tool-aware action lifecycle
    fun beginStroke(
        brush: DrawingInputDispatcher.BrushSnapshot,
        forceErase: Boolean = isEraseMode,
        onSmudgeStart: (Float, Float) -> Unit = { _, _ -> },
    ) {
        markInteraction()
        val effectiveTool = if (forceErase) DrawingTool.ERASER else brush.tool
        when (effectiveTool) {
            DrawingTool.SELECT -> {
                isDrawingHeld = true
                lastStrokeMoveMs = System.currentTimeMillis()
                when (activeSelectMode) {
                    SelectMode.LASSO -> {
                        rawLassoPoints.clear()
                        LassoEngine.appendFreehandPoint(rawLassoPoints, NormalizedPoint(cursorX, cursorY, 1f))
                        activeLassoPolygon = rawLassoPoints.toList()
                        isLassoActive = true
                        isSelectDragActive = false
                    }
                    SelectMode.STROKE -> {
                        boundOnSelectTap?.invoke(cursorX, cursorY)
                        isSelectDragActive = true
                        isLassoActive = false
                        selectDragCheckpointRecorded = false
                    }
                    SelectMode.LAYER -> {
                        isSelectDragActive = true
                        isLassoActive = false
                        selectDragCheckpointRecorded = false
                    }
                }
            }
            DrawingTool.FILL -> {
                boundOnFillTap?.invoke(cursorX, cursorY)
                isDrawingHeld = false
                isDrawLocked = false
            }
            DrawingTool.EYEDROPPER -> {
                boundOnEyedropperTap?.invoke(cursorX, cursorY)
                isDrawingHeld = false
                isDrawLocked = false
            }
            DrawingTool.TEXT -> {
                if (boundHasSelectedElement?.invoke() == true) {
                    isDrawingHeld = true
                    isSelectDragActive = true
                    selectDragCheckpointRecorded = false
                } else {
                    boundOnTextTap?.invoke(cursorX, cursorY)
                    isDrawingHeld = false
                    isDrawLocked = false
                }
            }
            DrawingTool.DRAW, DrawingTool.ERASER, DrawingTool.SHAPES -> {
                isDrawingHeld = true
                isLassoActive = false
                isSelectDragActive = false
                lastStrokeMoveMs = System.currentTimeMillis()
                dispatcher.beginStroke(
                    normX = cursorX,
                    normY = cursorY,
                    brush = brush,
                    assistance = _store.value.strokeAssistance,
                    extraStabilization = activeExtraStabilization(),
                    forceErase = forceErase,
                    onPreviewChanged = { activeVirtualStroke = it },
                    onSmudgeStart = onSmudgeStart,
                )
                syncLiveHistoryFlags()
            }
            else -> {
                // Non-canvas tools (Audio, Camera, Guides, Layers, etc.): avoid accidental ink strokes.
                isDrawingHeld = false
                isDrawLocked = false
            }
        }
    }

    fun endStroke(onCommit: (StrokeElement) -> Unit) {
        isDrawingHeld = false
        lastStrokeMoveMs = 0L
        if (isLassoActive) {
            isLassoActive = false
            val raw = rawLassoPoints.toList()
            rawLassoPoints.clear()
            activeLassoPolygon = emptyList()
            if (raw.size >= 3) {
                val smoothed = LassoEngine.smoothLassoPoints(raw)
                boundOnLassoCommit?.invoke(smoothed)
            }
            return
        }
        if (isSelectDragActive) {
            isSelectDragActive = false
            selectDragCheckpointRecorded = false
            return
        }
        dispatcher.endStroke(
            assistance = _store.value.strokeAssistance,
            onPreviewChanged = { activeVirtualStroke = it },
            onCommit = onCommit,
        )
        syncLiveHistoryFlags()
    }

    fun cancelActiveStroke() {
        isDrawingHeld = false
        isDrawLocked = false
        isLassoActive = false
        isSelectDragActive = false
        selectDragCheckpointRecorded = false
        rawLassoPoints.clear()
        activeLassoPolygon = emptyList()
        lastStrokeMoveMs = 0L
        dispatcher.cancelStroke { activeVirtualStroke = it }
        syncLiveHistoryFlags()
    }

    fun toggleEraseMode() {
        markInteraction()
        isEraseMode = !isEraseMode
    }

    @JvmName("applyEraseMode")
    fun setEraseMode(erase: Boolean) {
        markInteraction()
        isEraseMode = erase
    }

    fun toggleDrawLock(
        brush: DrawingInputDispatcher.BrushSnapshot,
        onCommit: (StrokeElement) -> Unit,
        onSmudgeStart: (Float, Float) -> Unit = { _, _ -> },
    ) {
        toggleModeStrokeLock(
            erase = isEraseMode,
            brush = brush,
            onCommit = onCommit,
            onSmudgeStart = onSmudgeStart,
        )
    }

    /**
     * Tap-to-lock Draw or Erase toggle shared across all 6 controllers so users
     * never need to hold down a button while steering the joystick, mouse,
     * touchpad, D-pad, or precision pad.
     * - Tapping the currently locked button unlocks & commits the stroke.
     * - Tapping the opposite mode commits the previous stroke first and locks the new mode immediately.
     */
    fun toggleModeStrokeLock(
        erase: Boolean,
        brush: DrawingInputDispatcher.BrushSnapshot,
        onCommit: (StrokeElement) -> Unit,
        onSmudgeStart: (Float, Float) -> Unit = { _, _ -> },
    ) {
        markInteraction()
        // Instant single-tap tools never stay "locked"
        if (!erase && (brush.tool == DrawingTool.FILL || brush.tool == DrawingTool.EYEDROPPER)) {
            beginStroke(brush, forceErase = false, onSmudgeStart = onSmudgeStart)
            return
        }
        if (!erase && brush.tool == DrawingTool.TEXT && boundHasSelectedElement?.invoke() != true) {
            beginStroke(brush, forceErase = false, onSmudgeStart = onSmudgeStart)
            return
        }
        val activeIsErase = activeVirtualStroke?.isEraser ?: isEraseMode
        val sameModeActive = (isDrawLocked || isDrawingHeld || dispatcher.isStrokeActive || isLassoActive || isSelectDragActive) &&
            (activeIsErase == erase || (!erase && (isLassoActive || isSelectDragActive)))
        if (sameModeActive) {
            isDrawLocked = false
            endStroke(onCommit)
        } else {
            if (dispatcher.isStrokeActive || isLassoActive || isSelectDragActive) {
                endStroke(onCommit)
            }
            isEraseMode = erase
            isDrawLocked = true
            beginStroke(brush, forceErase = erase, onSmudgeStart = onSmudgeStart)
            if (!isDrawingHeld) {
                isDrawLocked = false
            }
        }
    }

    fun togglePrecisionMode() {
        markInteraction()
        isPrecisionActive = !isPrecisionActive
    }

    fun dispatchClickAction(
        action: ClickAction,
        brush: DrawingInputDispatcher.BrushSnapshot,
        onCommit: (StrokeElement) -> Unit,
        onFillTap: (Float, Float) -> Unit,
        onEyedropperTap: (Float, Float) -> Unit,
        onSelectTap: (Float, Float) -> Unit,
    ) {
        markInteraction()
        when (action) {
            ClickAction.DRAW_STROKE -> when (brush.tool) {
                DrawingTool.FILL -> onFillTap(cursorX, cursorY)
                DrawingTool.EYEDROPPER -> onEyedropperTap(cursorX, cursorY)
                DrawingTool.SELECT -> {
                    if (activeSelectMode == SelectMode.LASSO) {
                        toggleModeStrokeLock(erase = false, brush = brush, onCommit = onCommit)
                    } else {
                        onSelectTap(cursorX, cursorY)
                    }
                }
                DrawingTool.TEXT -> boundOnTextTap?.invoke(cursorX, cursorY)
                DrawingTool.DRAW, DrawingTool.ERASER, DrawingTool.SHAPES ->
                    dispatcher.dispatchDot(cursorX, cursorY, brush, forceErase = false, onCommit = onCommit)
                else -> Unit
            }
            ClickAction.ERASE_TAP -> dispatcher.dispatchDot(cursorX, cursorY, brush, forceErase = true, onCommit = onCommit)
            ClickAction.FILL_TAP -> onFillTap(cursorX, cursorY)
            ClickAction.EYEDROPPER -> onEyedropperTap(cursorX, cursorY)
            ClickAction.SELECT -> onSelectTap(cursorX, cursorY)
            ClickAction.NONE -> Unit
        }
    }

    fun dispatchDoubleClickAction(
        action: DoubleClickAction,
        onUndo: () -> Unit,
        onEyedropperTap: (Float, Float) -> Unit,
    ) {
        markInteraction()
        when (action) {
            DoubleClickAction.TOGGLE_DRAW_ERASE -> toggleEraseMode()
            DoubleClickAction.TOGGLE_PRECISION -> togglePrecisionMode()
            DoubleClickAction.UNDO -> onUndo()
            DoubleClickAction.RESET_CURSOR -> resetCursor()
            DoubleClickAction.EYEDROPPER -> onEyedropperTap(cursorX, cursorY)
            DoubleClickAction.NONE -> Unit
        }
    }

    // Config updates & resets
    fun updatePosition(type: ControllerType, pos: ControllerPosition) {
        val clamped = ControllerPosition(
            xFrac = pos.xFrac.coerceIn(0.02f, 0.98f),
            yFrac = pos.yFrac.coerceIn(0.02f, 0.98f),
        )
        updateStore { it.copy(positions = it.positions + (type to clamped)) }
    }

    fun updateJoystick(transform: (VirtualJoystickConfig) -> VirtualJoystickConfig) =
        updateStore { it.copy(joystick = transform(it.joystick), activePresetId = null) }

    fun updateMouse(transform: (VirtualMouseConfig) -> VirtualMouseConfig) =
        updateStore { it.copy(mouse = transform(it.mouse), activePresetId = null) }

    fun updateTouchpad(transform: (VirtualTouchpadConfig) -> VirtualTouchpadConfig) =
        updateStore { it.copy(touchpad = transform(it.touchpad), activePresetId = null) }

    fun updateDirectional(transform: (DirectionalControllerConfig) -> DirectionalControllerConfig) =
        updateStore { it.copy(directional = transform(it.directional), activePresetId = null) }

    fun updatePrecision(transform: (PrecisionControllerConfig) -> PrecisionControllerConfig) =
        updateStore { it.copy(precision = transform(it.precision), activePresetId = null) }

    fun updateHybrid(transform: (HybridControllerConfig) -> HybridControllerConfig) =
        updateStore { it.copy(hybrid = transform(it.hybrid), activePresetId = null) }

    fun updateAssistance(transform: (StrokeAssistanceConfig) -> StrokeAssistanceConfig) =
        updateStore { it.copy(strokeAssistance = transform(it.strokeAssistance), activePresetId = null) }

    fun updateUniversal(transform: (UniversalControllerSettings) -> UniversalControllerSettings) =
        updateStore { it.copy(universal = transform(it.universal), activePresetId = null) }

    fun resetController(type: ControllerType) {
        _store.value = settingsManager.resetController(_store.value, type)
    }

    fun resetUniversal() {
        _store.value = settingsManager.resetUniversal(_store.value)
    }

    // Presets
    fun applyPreset(preset: ControllerPreset) {
        cancelActiveStroke()
        updateStore { ControllerPresetManager.applyPreset(it, preset) }
    }

    fun saveCurrentAsPreset(name: String, description: String = "") {
        updateStore { ControllerPresetManager.saveCurrentAsPreset(it, name, description) }
    }

    fun renamePreset(presetId: String, newName: String, newDesc: String) {
        updateStore { ControllerPresetManager.renamePreset(it, presetId, newName, newDesc) }
    }

    fun duplicatePreset(preset: ControllerPreset) {
        updateStore { ControllerPresetManager.duplicatePreset(it, preset) }
    }

    fun deletePreset(presetId: String) {
        updateStore { ControllerPresetManager.deletePreset(it, presetId) }
    }

    fun restoreDefaultPresets() {
        updateStore { ControllerPresetManager.restoreDefaultConfigs(it) }
    }

    // Helper for universal action routing
    fun executeAction(
        action: ControllerAction,
        onUndo: () -> Unit,
        onRedo: () -> Unit,
        onAdjustBrushSize: (Float) -> Unit,
        onAdjustBrushOpacity: (Float) -> Unit,
        onOpenColorPicker: () -> Unit,
        onZoomDelta: (Float) -> Unit,
        onResetZoomPan: () -> Unit,
        onFlipH: () -> Unit,
        onSelectDrawTool: () -> Unit,
        onSelectEraserTool: () -> Unit,
    ) {
        markInteraction()
        when (action) {
            ControllerAction.DRAW -> {
                isEraseMode = false
                onSelectDrawTool()
            }
            ControllerAction.ERASE -> {
                isEraseMode = true
                onSelectEraserTool()
            }
            ControllerAction.UNDO -> undoLiveMove()
            ControllerAction.REDO -> redoLiveMove()
            ControllerAction.BRUSH_SIZE_UP -> onAdjustBrushSize(+0.004f)
            ControllerAction.BRUSH_SIZE_DOWN -> onAdjustBrushSize(-0.004f)
            ControllerAction.BRUSH_OPACITY_UP -> onAdjustBrushOpacity(+0.10f)
            ControllerAction.BRUSH_OPACITY_DOWN -> onAdjustBrushOpacity(-0.10f)
            ControllerAction.COLOR_PICKER -> onOpenColorPicker()
            ControllerAction.PRECISION_TOGGLE -> togglePrecisionMode()
            ControllerAction.RESET_CURSOR -> resetCursor()
            ControllerAction.ZOOM_IN -> onZoomDelta(1.25f)
            ControllerAction.ZOOM_OUT -> onZoomDelta(0.8f)
            ControllerAction.PAN_RESET -> onResetZoomPan()
            ControllerAction.FLIP_H -> onFlipH()
            ControllerAction.NONE -> Unit
        }
    }
}
