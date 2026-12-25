package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.model.BrushStyle
import com.example.data.model.ControllerAction
import com.example.data.model.ControllerPosition
import com.example.data.model.ControllerTheme
import com.example.data.model.ControllerType
import com.example.data.model.CursorShape
import com.example.data.model.DirectionalControllerConfig
import com.example.data.model.DrawingTool
import com.example.data.model.GradientStyle
import com.example.data.model.GuideConfig
import com.example.data.model.NormalizedPoint
import com.example.data.model.ResponseCurve
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeAssistanceConfig
import com.example.data.model.StrokeElement
import com.example.data.model.VirtualControllerJsonSerializer
import com.example.data.model.VirtualControllerStore
import com.example.data.model.VirtualJoystickConfig
import com.example.data.model.VirtualMouseConfig
import com.example.data.model.VirtualTouchpadConfig
import com.example.engine.CanvasCoordinateMapper
import com.example.engine.ControllerPresetManager
import com.example.engine.ControllerSettingsManager
import com.example.engine.DrawingControllerManager
import com.example.engine.DrawingInputDispatcher
import com.example.engine.PointerMovementEngine
import com.example.engine.StrokeAssistanceEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VirtualDrawingControllerTest {

    @Test
    fun coordinateMapper_handlesZoomPanFlipAndBounds() {
        val t = CanvasCoordinateMapper.CanvasViewportTransform(
            canvasWidthPx = 400f,
            canvasHeightPx = 200f,
            zoom = 2f,
            panX = 40f,
            panY = -20f,
            flipHorizontal = true,
            flipVertical = false,
        )

        // Screen-to-canvas delta shrinks by zoom and flips X when mirrored horizontally
        val d = CanvasCoordinateMapper.deltaScreenToCanvasNorm(80f, 40f, t, canvasRelative = true)
        assertEquals(-0.1f, d.x, 0.001f)
        assertEquals(0.1f, d.y, 0.001f)

        // Non-canvas-relative ignores zoom division
        val dRaw = CanvasCoordinateMapper.deltaNormToCanvasNorm(0.2f, 0.2f, t, canvasRelative = false)
        assertEquals(-0.2f, dRaw.x, 0.001f)
        assertEquals(0.2f, dRaw.y, 0.001f)

        // Viewport center relative reverses pan, zoom, and flip
        val center = CanvasCoordinateMapper.viewportCenterRelToCanvasNorm(40f, -20f, t)
        assertEquals(0.5f, center.x, 0.001f)
        assertEquals(0.5f, center.y, 0.001f)

        // Bounds clamping
        val clamped = CanvasCoordinateMapper.clampCursor(-0.5f, 1.8f)
        assertTrue(clamped.x >= 0f && clamped.x <= 1f)
        assertTrue(clamped.y >= 0f && clamped.y <= 1f)
    }

    @Test
    fun pointerMovementEngine_joystickCurvesDeadZoneMouseTouchpadAndDPad() {
        // Response curves stay bounded
        for (curve in ResponseCurve.entries) {
            assertEquals(0f, PointerMovementEngine.applyResponseCurve(0f, curve), 0.001f)
            assertEquals(1f, PointerMovementEngine.applyResponseCurve(1f, curve), 0.001f)
            val mid = PointerMovementEngine.applyResponseCurve(0.5f, curve)
            assertTrue(mid in 0f..1f)
        }

        // Dead zone suppresses micro noise
        val insideDz = PointerMovementEngine.applyDeadZone(0.05f, 0.05f, 0.15f)
        assertEquals(0f, insideDz.x, 0.0001f)
        assertEquals(0f, insideDz.y, 0.0001f)

        // Joystick acceleration, inversion, diagonal lock, precision mode
        val jCfg = VirtualJoystickConfig(
            maxSpeed = 0.8f,
            deadZone = 0.1f,
            invertX = true,
            enableDiagonalMovement = false,
            smoothing = 0f,
        )
        val v1 = PointerMovementEngine.stepJoystickVelocity(0.9f, 0.3f, PointerMovementEngine.VelocityState(), jCfg, 0.05f)
        assertTrue(v1.vx < 0f) // inverted X
        assertEquals(0f, v1.vy, 0.001f) // diagonal disabled

        val vPrecision = PointerMovementEngine.stepJoystickVelocity(0.9f, 0f, PointerMovementEngine.VelocityState(), jCfg, 0.05f, precisionMode = true)
        assertTrue(kotlin.math.abs(vPrecision.vx) < kotlin.math.abs(v1.vx))

        // Mouse acceleration increases gain on faster movements
        val mCfg = VirtualMouseConfig(pointerSpeed = 1f, pointerAcceleration = 2f, pointerSmoothing = 0f)
        val smallM = PointerMovementEngine.computeMouseDelta(5f, 0f, 200f, mCfg)
        val largeM = PointerMovementEngine.computeMouseDelta(40f, 0f, 200f, mCfg)
        assertTrue(largeM.x / 8f > smallM.x)

        // Touchpad respects independent H/V sensitivity
        val tpCfg = VirtualTouchpadConfig(horizontalSensitivity = 2f, verticalSensitivity = 0.5f, acceleration = 1f)
        val tpDelta = PointerMovementEngine.computeTouchpadDelta(20f, 20f, 200f, 200f, tpCfg)
        assertTrue(tpDelta.x > tpDelta.y * 3f)

        // D-Pad 8-way step honors diagonal speed factor
        val dCfg = DirectionalControllerConfig(stepSizeNorm = 0.02f, diagonalSpeedFactor = 0.7f, directionalSensitivity = 1f)
        val card = PointerMovementEngine.computeDirectionalStep(1, 0, dCfg)
        val diag = PointerMovementEngine.computeDirectionalStep(1, 1, dCfg)
        assertEquals(0.02f, card.x, 0.0001f)
        assertEquals(0.014f, diag.x, 0.0001f)
        assertEquals(0.014f, diag.y, 0.0001f)
    }

    @Test
    fun strokeAssistanceEngine_separatesRawFromProcessedAndAssistsLines() {
        val rawPts = listOf(
            NormalizedPoint(0.1f, 0.2f),
            NormalizedPoint(0.3f, 0.205f),
            NormalizedPoint(0.5f, 0.198f),
            NormalizedPoint(0.7f, 0.202f),
        )

        // Disabled assistance preserves exact raw points untouched
        val disabled = StrokeAssistanceConfig(enabled = false)
        assertEquals(rawPts, StrokeAssistanceEngine.finalizeStroke(rawPts, emptyList(), disabled))

        // Line assist straightens nearly-straight stroke to 2 clean endpoints
        val lineCfg = StrokeAssistanceConfig(enabled = true, lineAssistEnabled = true)
        val straightened = StrokeAssistanceEngine.finalizeStroke(rawPts, rawPts, lineCfg)
        assertEquals(2, straightened.size)
        assertEquals(0.1f, straightened.first().x, 0.001f)
        assertEquals(0.7f, straightened.last().x, 0.001f)

        // Jitter reduction rejects sub-threshold movement
        val jitCfg = StrokeAssistanceConfig(enabled = true, jitterReductionEnabled = true)
        val skipped = StrokeAssistanceEngine.filterIncomingPoint(
            rawPoint = NormalizedPoint(0.5005f, 0.5005f),
            previousProcessed = NormalizedPoint(0.5f, 0.5f),
            elapsedMs = 16L,
            config = jitCfg,
        )
        assertNull(skipped)
    }

    @Test
    fun drawingInputDispatcher_managesStrokeLifecycleDuplicateGuardAndCancel() {
        val dispatcher = DrawingInputDispatcher()
        val brush = DrawingInputDispatcher.BrushSnapshot(
            tool = DrawingTool.DRAW,
            colorArgb = 0xFFFF1F71L,
            sizeNorm = 0.016f,
            opacity = 0.9f,
            style = BrushStyle.PEN,
            shapeKind = ShapeKind.OVAL,
            shapeFilled = false,
            gradientStyle = GradientStyle.NONE,
            gradientEndColorArgb = null,
            guideConfig = GuideConfig(),
        )
        val assistance = StrokeAssistanceConfig(enabled = true, jitterReductionEnabled = false)
        var preview: StrokeElement? = null
        val committed = mutableListOf<StrokeElement>()

        dispatcher.beginStroke(0.2f, 0.2f, brush, assistance, onPreviewChanged = { preview = it })
        assertTrue(dispatcher.isStrokeActive)
        assertNotNull(preview)

        // Duplicate point ignored
        dispatcher.moveStroke(0.2f, 0.2f, assistance, onPreviewChanged = { preview = it })
        assertEquals(1, dispatcher.rawPoints.size)

        dispatcher.moveStroke(0.4f, 0.3f, assistance, onPreviewChanged = { preview = it })
        dispatcher.moveStroke(0.6f, 0.4f, assistance, onPreviewChanged = { preview = it })
        assertEquals(3, dispatcher.rawPoints.size)

        val didCommit = dispatcher.endStroke(assistance, onPreviewChanged = { preview = it }, onCommit = { committed.add(it) })
        assertTrue(didCommit)
        assertNull(preview)
        assertFalse(dispatcher.isStrokeActive)
        assertEquals(1, committed.size)
        assertEquals(3, committed.first().points.size)
        assertFalse(committed.first().isEraser)

        // Force erase + cancel drops stroke cleanly without committing
        dispatcher.beginStroke(0.1f, 0.1f, brush, assistance, forceErase = true, onPreviewChanged = { preview = it })
        assertTrue(preview?.isEraser == true)
        dispatcher.cancelStroke { preview = it }
        assertNull(preview)
        assertFalse(dispatcher.isStrokeActive)
        assertEquals(1, committed.size)
    }

    @Test
    fun presetManager_andSettingsPersistence_roundTripAllConfigs() {
        assertEquals(7, ControllerPresetManager.builtInPresets.size)
        val pixelPreset = ControllerPresetManager.builtInPresets.first { it.id == "builtin_pixel_art" }
        var store = ControllerPresetManager.applyPreset(VirtualControllerStore(), pixelPreset)
        assertTrue(store.enabled)
        assertEquals(ControllerType.DIRECTIONAL, store.selectedType)
        assertFalse(store.strokeAssistance.enabled)

        // Save, rename, duplicate, delete custom preset
        store = store.copy(
            mouse = store.mouse.copy(cursorShape = CursorShape.PRECISION_RETICLE, pointerSpeed = 2.1f),
            joystick = store.joystick.copy(theme = ControllerTheme.EMERALD, deadZone = 0.22f),
            universal = store.universal.copy(leftHanded = true, quickActionSlots = listOf(ControllerAction.UNDO, ControllerAction.REDO)),
            positions = store.positions + (ControllerType.JOYSTICK to ControllerPosition(0.25f, 0.65f)),
        )
        store = ControllerPresetManager.saveCurrentAsPreset(store, "My Studio", "Custom setup")
        assertEquals(1, store.customPresets.size)
        val customId = store.customPresets.first().id
        store = ControllerPresetManager.renamePreset(store, customId, "Renamed Studio", "Updated")
        assertEquals("Renamed Studio", store.customPresets.first().name)
        store = ControllerPresetManager.duplicatePreset(store, store.customPresets.first())
        assertEquals(2, store.customPresets.size)

        // JSON serializer round-trip
        val json = VirtualControllerJsonSerializer.storeToJson(store)
        val decoded = VirtualControllerJsonSerializer.storeFromJson(json)
        assertEquals(ControllerType.DIRECTIONAL, decoded.selectedType)
        assertEquals(CursorShape.PRECISION_RETICLE, decoded.mouse.cursorShape)
        assertEquals(2.1f, decoded.mouse.pointerSpeed, 0.001f)
        assertEquals(ControllerTheme.EMERALD, decoded.joystick.theme)
        assertEquals(0.22f, decoded.joystick.deadZone, 0.001f)
        assertTrue(decoded.universal.leftHanded)
        assertEquals(0.25f, decoded.positionFor(ControllerType.JOYSTICK).xFrac, 0.001f)
        assertEquals(2, decoded.customPresets.size)

        // SharedPreferences persistence via ControllerSettingsManager
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val mgr = ControllerSettingsManager(context)
        mgr.saveStore(store)
        val reloaded = mgr.loadStore()
        assertEquals("Renamed Studio", reloaded.customPresets.first().name)
        assertTrue(reloaded.enabled)

        // Reset single controller leaves other controller configs intact
        val afterResetMouse = mgr.resetController(reloaded, ControllerType.MOUSE)
        assertEquals(CursorShape.ARROW, afterResetMouse.mouse.cursorShape)
        assertEquals(ControllerTheme.EMERALD, afterResetMouse.joystick.theme)

        // Malformed JSON recovers gracefully
        val fallback = VirtualControllerJsonSerializer.storeFromJson("{broken json")
        assertFalse(fallback.enabled)
    }

    private fun testBrush(tool: DrawingTool = DrawingTool.DRAW): DrawingInputDispatcher.BrushSnapshot {
        return DrawingInputDispatcher.BrushSnapshot(
            tool = tool,
            colorArgb = 0xFFFF1F71L,
            sizeNorm = 0.016f,
            opacity = 1f,
            style = BrushStyle.PEN,
            shapeKind = ShapeKind.OVAL,
            shapeFilled = false,
            gradientStyle = GradientStyle.NONE,
            gradientEndColorArgb = null,
            guideConfig = GuideConfig(),
        )
    }

    @Test
    fun controllerManager_tapToLockDrawAndSeamlessSwitchToEraseEndToEnd() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val manager = DrawingControllerManager(context)
        manager.updateAssistance { it.copy(enabled = false) }
        manager.setCursorPosition(0.2f, 0.25f)
        val committed = mutableListOf<StrokeElement>()
        val brush = testBrush()

        // 1. Tap L/Draw once -> locks Draw ON without holding
        manager.toggleModeStrokeLock(erase = false, brush = brush, onCommit = { committed.add(it) })
        assertTrue(manager.isDrawLocked)
        assertTrue(manager.isDrawingHeld)
        assertFalse(manager.isEraseMode)
        assertNotNull(manager.activeVirtualStroke)
        assertFalse(manager.activeVirtualStroke!!.isEraser)
        assertTrue(committed.isEmpty())

        // Move cursor while Draw is locked (simulating joystick / mouse / touchpad / d-pad steering)
        manager.moveCursorByCanvasDelta(0.15f, 0.05f, canvasRelative = true)
        manager.moveCursorByCanvasDelta(0.10f, 0.10f, canvasRelative = true)
        assertTrue(manager.activeVirtualStroke!!.points.size >= 3)

        // 2. Tap R/Erase while Draw is locked -> commits Draw stroke & immediately locks Erase ON
        manager.toggleModeStrokeLock(erase = true, brush = brush, onCommit = { committed.add(it) })
        assertEquals(1, committed.size)
        assertFalse(committed[0].isEraser)
        assertTrue(committed[0].points.size >= 3)
        assertTrue(manager.isDrawLocked)
        assertTrue(manager.isDrawingHeld)
        assertTrue(manager.isEraseMode)
        assertNotNull(manager.activeVirtualStroke)
        assertTrue(manager.activeVirtualStroke!!.isEraser)

        // Move cursor while Erase is locked
        manager.moveCursorByCanvasDelta(-0.10f, 0.10f, canvasRelative = true)
        manager.moveCursorByCanvasDelta(-0.10f, -0.05f, canvasRelative = true)

        // 3. Tap R/Erase again -> unlocks & commits Erase stroke
        manager.toggleModeStrokeLock(erase = true, brush = brush, onCommit = { committed.add(it) })
        assertEquals(2, committed.size)
        assertTrue(committed[1].isEraser)
        assertTrue(committed[1].points.size >= 3)
        assertFalse(manager.isDrawLocked)
        assertFalse(manager.isDrawingHeld)
        assertNull(manager.activeVirtualStroke)

        // 4. toggleDrawLock delegates to active mode (currently Erase) and unlocks cleanly
        manager.toggleDrawLock(brush = brush, onCommit = { committed.add(it) })
        assertTrue(manager.isDrawLocked)
        assertTrue(manager.isEraseMode)
        manager.moveCursorByCanvasDelta(0.05f, 0.05f, canvasRelative = true)
        manager.toggleDrawLock(brush = brush, onCommit = { committed.add(it) })
        assertEquals(3, committed.size)
        assertTrue(committed[2].isEraser)
        assertFalse(manager.isDrawLocked)

        // 5. Mid-stroke mode flag desync is handled safely by checking activeVirtualStroke?.isEraser
        manager.toggleModeStrokeLock(erase = false, brush = brush, onCommit = { committed.add(it) })
        manager.setEraseMode(true) // force desync externally
        manager.toggleModeStrokeLock(erase = false, brush = brush, onCommit = { committed.add(it) })
        assertEquals(4, committed.size)
        assertFalse(committed[3].isEraser)
        assertFalse(manager.isDrawLocked)
    }

    @Test
    fun controllerManager_cancelSwitchingViewportActionsAndRestartPersistence() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val manager = DrawingControllerManager(context)
        manager.updateAssistance { it.copy(enabled = false) }
        val committed = mutableListOf<StrokeElement>()
        val brush = testBrush()

        // Commit a stroke first
        manager.setCursorPosition(0.5f, 0.5f)
        manager.toggleModeStrokeLock(erase = false, brush = brush, onCommit = { committed.add(it) })
        manager.moveCursorByCanvasDelta(0.1f, 0f, canvasRelative = true)
        manager.toggleModeStrokeLock(erase = false, brush = brush, onCommit = { committed.add(it) })
        assertEquals(1, committed.size)

        // Start a locked stroke, then switch through all 6 controller types -> cancels only uncommitted preview
        manager.toggleModeStrokeLock(erase = true, brush = brush, onCommit = { committed.add(it) })
        assertTrue(manager.isDrawLocked)
        for (type in ControllerType.entries) {
            manager.selectController(type, enableNow = true)
            assertEquals(type, manager.store.value.selectedType)
            assertFalse(manager.isDrawLocked)
            assertNull(manager.activeVirtualStroke)
        }
        assertEquals(1, committed.size)

        // Viewport zoom + flipH maps cursor movement accurately and clamps inside 0..1
        manager.syncViewportTransform(
            canvasWidthPx = 500f,
            canvasHeightPx = 500f,
            zoom = 2f,
            panX = 30f,
            panY = -10f,
            flipHorizontal = true,
            flipVertical = false,
        )
        manager.setCursorPosition(0.5f, 0.5f)
        manager.moveCursorByCanvasDelta(0.2f, 0.2f, canvasRelative = true)
        assertEquals(0.4f, manager.cursorX, 0.001f)
        assertEquals(0.6f, manager.cursorY, 0.001f)
        manager.moveCursorByCanvasDelta(5f, 5f, canvasRelative = true)
        assertTrue(manager.cursorX in 0f..1f && manager.cursorY in 0f..1f)

        // Cancel clears lock & preview without committing
        manager.toggleModeStrokeLock(erase = false, brush = brush, onCommit = { committed.add(it) })
        manager.cancelActiveStroke()
        assertFalse(manager.isDrawLocked)
        assertFalse(manager.isDrawingHeld)
        assertNull(manager.activeVirtualStroke)
        assertEquals(1, committed.size)

        // Universal action routing
        var undoCount = 0
        var redoCount = 0
        var sizeDeltaSum = 0f
        var opacityDeltaSum = 0f
        var zoomFactor = 1f
        var resetZoomCalled = false
        var flipped = false
        var colorOpened = false
        var drawSelected = false
        var eraserSelected = false

        val dispatch: (ControllerAction) -> Unit = { action ->
            manager.executeAction(
                action = action,
                onUndo = { undoCount++ },
                onRedo = { redoCount++ },
                onAdjustBrushSize = { sizeDeltaSum += it },
                onAdjustBrushOpacity = { opacityDeltaSum += it },
                onOpenColorPicker = { colorOpened = true },
                onZoomDelta = { zoomFactor *= it },
                onResetZoomPan = { resetZoomCalled = true },
                onFlipH = { flipped = true },
                onSelectDrawTool = { drawSelected = true },
                onSelectEraserTool = { eraserSelected = true },
            )
        }

        dispatch(ControllerAction.UNDO)
        dispatch(ControllerAction.REDO)
        dispatch(ControllerAction.BRUSH_SIZE_UP)
        dispatch(ControllerAction.BRUSH_SIZE_DOWN)
        dispatch(ControllerAction.BRUSH_OPACITY_UP)
        dispatch(ControllerAction.BRUSH_OPACITY_DOWN)
        dispatch(ControllerAction.COLOR_PICKER)
        dispatch(ControllerAction.PRECISION_TOGGLE)
        dispatch(ControllerAction.RESET_CURSOR)
        dispatch(ControllerAction.ZOOM_IN)
        dispatch(ControllerAction.ZOOM_OUT)
        dispatch(ControllerAction.PAN_RESET)
        dispatch(ControllerAction.FLIP_H)
        dispatch(ControllerAction.ERASE)
        dispatch(ControllerAction.DRAW)

        assertEquals(0, undoCount)
        assertEquals(0, redoCount)
        assertEquals(0f, sizeDeltaSum, 0.0001f)
        assertEquals(0f, opacityDeltaSum, 0.0001f)
        assertTrue(colorOpened)
        assertTrue(manager.isPrecisionActive)
        assertEquals(0.5f, manager.cursorX, 0.001f)
        assertEquals(0.5f, manager.cursorY, 0.001f)
        assertEquals(1f, zoomFactor, 0.001f)
        assertTrue(resetZoomCalled)
        assertTrue(flipped)
        assertTrue(eraserSelected)
        assertTrue(drawSelected)
        assertFalse(manager.isEraseMode)

        // Simulate app restart persistence across a fresh DrawingControllerManager instance
        manager.selectController(ControllerType.MOUSE, enableNow = true)
        manager.updatePosition(ControllerType.MOUSE, ControllerPosition(0.32f, 0.78f))
        manager.updateMouse { it.copy(pointerSpeed = 1.75f, cursorShape = CursorShape.CROSSHAIR) }
        manager.saveCurrentAsPreset("E2E Mouse Preset", "Saved in test")

        val restarted = DrawingControllerManager(context)
        val reloaded = restarted.store.value
        assertTrue(reloaded.enabled)
        assertEquals(ControllerType.MOUSE, reloaded.selectedType)
        assertEquals(0.32f, reloaded.positionFor(ControllerType.MOUSE).xFrac, 0.001f)
        assertEquals(0.78f, reloaded.positionFor(ControllerType.MOUSE).yFrac, 0.001f)
        assertEquals(1.75f, reloaded.mouse.pointerSpeed, 0.001f)
        assertEquals(CursorShape.CROSSHAIR, reloaded.mouse.cursorShape)
        assertTrue(reloaded.customPresets.any { it.name == "E2E Mouse Preset" })
    }

    @Test
    fun controllerManager_liveUndoRedoStepsPerMoveOnlyWhileLocked() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val manager = DrawingControllerManager(context)
        manager.updateAssistance { it.copy(enabled = false) }
        val brush = testBrush()
        val committed = mutableListOf<StrokeElement>()
        var globalUndoCount = 0
        var globalRedoCount = 0

        manager.setCursorPosition(0.10f, 0.50f)
        manager.toggleModeStrokeLock(erase = false, brush = brush, onCommit = { committed.add(it) })
        assertFalse(manager.canUndoLiveMove)
        assertFalse(manager.canRedoLiveMove)

        // Move 1 (simulating mouse drag then lifting finger)
        manager.beginLiveMoveGesture()
        manager.moveCursorByCanvasDelta(0.10f, 0.00f, canvasRelative = false)
        manager.moveCursorByCanvasDelta(0.10f, 0.00f, canvasRelative = false)
        manager.endLiveMoveGesture()
        val afterMove1Count = manager.activeVirtualStroke!!.points.size
        val afterMove1X = manager.cursorX

        // Move 2 (second mouse drag then lifting finger)
        manager.beginLiveMoveGesture()
        manager.moveCursorByCanvasDelta(0.15f, 0.05f, canvasRelative = false)
        manager.moveCursorByCanvasDelta(0.05f, 0.05f, canvasRelative = false)
        manager.endLiveMoveGesture()
        val afterMove2Count = manager.activeVirtualStroke!!.points.size
        val afterMove2X = manager.cursorX
        assertTrue(afterMove2Count > afterMove1Count)
        assertTrue(manager.canUndoLiveMove)

        // Undo once via controller action -> reverts ONLY Move 2, never calls global undo
        manager.executeAction(
            action = ControllerAction.UNDO,
            onUndo = { globalUndoCount++ },
            onRedo = { globalRedoCount++ },
            onAdjustBrushSize = {},
            onAdjustBrushOpacity = {},
            onOpenColorPicker = {},
            onZoomDelta = {},
            onResetZoomPan = {},
            onFlipH = {},
            onSelectDrawTool = {},
            onSelectEraserTool = {},
        )
        assertEquals(0, globalUndoCount)
        assertEquals(afterMove1Count, manager.activeVirtualStroke!!.points.size)
        assertEquals(afterMove1X, manager.cursorX, 0.001f)
        assertTrue(manager.canUndoLiveMove)
        assertTrue(manager.canRedoLiveMove)

        // Redo once -> restores Move 2 and cursor tip
        manager.executeAction(
            action = ControllerAction.REDO,
            onUndo = { globalUndoCount++ },
            onRedo = { globalRedoCount++ },
            onAdjustBrushSize = {},
            onAdjustBrushOpacity = {},
            onOpenColorPicker = {},
            onZoomDelta = {},
            onResetZoomPan = {},
            onFlipH = {},
            onSelectDrawTool = {},
            onSelectEraserTool = {},
        )
        assertEquals(0, globalRedoCount)
        assertEquals(afterMove2Count, manager.activeVirtualStroke!!.points.size)
        assertEquals(afterMove2X, manager.cursorX, 0.001f)
        assertFalse(manager.canRedoLiveMove)

        // Undo twice -> steps back through Move 2 then Move 1 to initial point
        assertTrue(manager.undoLiveMove())
        assertTrue(manager.undoLiveMove())
        assertEquals(1, manager.activeVirtualStroke!!.points.size)
        assertEquals(0.10f, manager.cursorX, 0.001f)
        assertFalse(manager.canUndoLiveMove)
        assertTrue(manager.canRedoLiveMove)

        // Drawing a new discrete step clears redo history
        manager.moveCursorByCanvasDelta(0.05f, 0.00f, canvasRelative = false, discreteStep = true)
        assertFalse(manager.canRedoLiveMove)
        assertTrue(manager.canUndoLiveMove)

        // Committing stroke clears live undo/redo stacks cleanly
        manager.toggleModeStrokeLock(erase = false, brush = brush, onCommit = { committed.add(it) })
        assertEquals(1, committed.size)
        assertFalse(manager.canUndoLiveMove)
        assertFalse(manager.canRedoLiveMove)
    }
}
