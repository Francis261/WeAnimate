package com.example

import com.example.data.model.DrawingTool
import com.example.data.model.NormalizedPoint
import com.example.data.model.SelectMode
import com.example.data.model.StrokeElement
import com.example.engine.DrawingControllerManager
import com.example.engine.DrawingInputDispatcher
import com.example.engine.LassoEngine
import com.example.ui.components.TimelineSheetMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TimelineAndControllerPolishTest {

    @Test
    fun lassoEngine_appendsAndDecimatesCloseSamples() {
        val pts = mutableListOf<NormalizedPoint>()
        assertTrue(LassoEngine.appendFreehandPoint(pts, NormalizedPoint(0.2f, 0.2f)))
        assertFalse(LassoEngine.appendFreehandPoint(pts, NormalizedPoint(0.201f, 0.201f)))
        assertTrue(LassoEngine.appendFreehandPoint(pts, NormalizedPoint(0.25f, 0.22f)))
        assertEquals(2, pts.size)
    }

    @Test
    fun lassoEngine_smoothingProducesValidClosedCurve() {
        val raw = listOf(
            NormalizedPoint(0.1f, 0.1f),
            NormalizedPoint(0.5f, 0.1f),
            NormalizedPoint(0.5f, 0.5f),
            NormalizedPoint(0.1f, 0.5f),
        )
        val smoothed = LassoEngine.smoothLassoPoints(raw, laplacianIterations = 2, chaikinPasses = 1, closed = true)
        assertTrue("Expected Chaikin smoothing to increase point density", smoothed.size > raw.size)
        assertTrue(smoothed.all { it.x in 0f..1f && it.y in 0f..1f })
        val path = LassoEngine.buildSmoothPath(smoothed, 1000f, 1000f, closed = true)
        assertNotNull(path)
    }

    @Test
    fun timelineSheetMode_minimizeAndMaximizeToggleCleanly() {
        assertEquals(TimelineSheetMode.MINIMIZED, TimelineSheetMode.NORMAL.nextToggleMinimize())
        assertEquals(TimelineSheetMode.NORMAL, TimelineSheetMode.MINIMIZED.nextToggleMinimize())
        assertEquals(TimelineSheetMode.MAXIMIZED, TimelineSheetMode.NORMAL.nextToggleMaximize())
        assertEquals(TimelineSheetMode.NORMAL, TimelineSheetMode.MAXIMIZED.nextToggleMaximize())
        assertEquals(TimelineSheetMode.MAXIMIZED, TimelineSheetMode.MINIMIZED.nextToggleMaximize())
    }

    @Test
    fun controllerManager_routesLassoFillEyedropperSelectAndTextWithoutStrayStrokes() {
        val ctx = RuntimeEnvironment.getApplication()
        val manager = DrawingControllerManager(ctx)
        var committedStrokes = 0
        var lassoCommits = 0
        var lastLassoSize = 0
        var fillTaps = 0
        var eyedropperTaps = 0
        var selectTaps = 0
        var selectDrags = 0
        var textTaps = 0

        val onStrokeCommit: (StrokeElement) -> Unit = { committedStrokes++ }

        // 1. LASSO via controller: begin -> move loop -> end commits smoothed polygon, zero strokes
        manager.bindToolContext(
            tool = DrawingTool.SELECT,
            selectMode = SelectMode.LASSO,
            onLassoCommit = { poly -> lassoCommits++; lastLassoSize = poly.size },
            onFillTap = { _, _ -> fillTaps++ },
            onEyedropperTap = { _, _ -> eyedropperTaps++ },
            onSelectTap = { _, _ -> selectTaps++ },
            onSelectDrag = { _, _ -> selectDrags++ },
            onSelectDragStart = {},
            onTextTap = { _, _ -> textTaps++ },
            hasSelectedElement = { false },
        )
        val lassoBrush = testBrushSnapshot(DrawingTool.SELECT)
        manager.setCursorPosition(0.2f, 0.2f)
        manager.toggleModeStrokeLock(erase = false, brush = lassoBrush, onCommit = onStrokeCommit)
        assertTrue(manager.isLassoActive)
        assertEquals("LASSO…", manager.activeToolCursorLabel())
        manager.moveCursorByCanvasDelta(0.2f, 0f)
        manager.moveCursorByCanvasDelta(0f, 0.2f)
        manager.moveCursorByCanvasDelta(-0.2f, 0f)
        assertTrue(manager.activeLassoPolygon.size >= 3)
        manager.toggleModeStrokeLock(erase = false, brush = lassoBrush, onCommit = onStrokeCommit)
        assertFalse(manager.isLassoActive)
        assertEquals(1, lassoCommits)
        assertTrue(lastLassoSize >= 3)
        assertEquals(0, committedStrokes)

        // 2. FILL via controller: triggers fill tap, does not lock or commit a stroke
        manager.bindToolContext(
            tool = DrawingTool.FILL,
            selectMode = SelectMode.STROKE,
            onLassoCommit = { lassoCommits++ },
            onFillTap = { _, _ -> fillTaps++ },
            onEyedropperTap = { _, _ -> eyedropperTaps++ },
            onSelectTap = { _, _ -> selectTaps++ },
            onSelectDrag = { _, _ -> selectDrags++ },
            onSelectDragStart = {},
            onTextTap = { _, _ -> textTaps++ },
            hasSelectedElement = { false },
        )
        manager.toggleModeStrokeLock(erase = false, brush = testBrushSnapshot(DrawingTool.FILL), onCommit = onStrokeCommit)
        assertEquals(1, fillTaps)
        assertFalse(manager.isDrawLocked)
        assertEquals(0, committedStrokes)

        // 3. EYEDROPPER via controller
        manager.bindToolContext(
            tool = DrawingTool.EYEDROPPER,
            selectMode = SelectMode.STROKE,
            onLassoCommit = {},
            onFillTap = { _, _ -> fillTaps++ },
            onEyedropperTap = { _, _ -> eyedropperTaps++ },
            onSelectTap = { _, _ -> selectTaps++ },
            onSelectDrag = { _, _ -> selectDrags++ },
            onSelectDragStart = {},
            onTextTap = { _, _ -> textTaps++ },
            hasSelectedElement = { false },
        )
        manager.toggleModeStrokeLock(erase = false, brush = testBrushSnapshot(DrawingTool.EYEDROPPER), onCommit = onStrokeCommit)
        assertEquals(1, eyedropperTaps)
        assertEquals(0, committedStrokes)

        // 4. SELECT (STROKE) drag via controller
        manager.bindToolContext(
            tool = DrawingTool.SELECT,
            selectMode = SelectMode.STROKE,
            onLassoCommit = {},
            onFillTap = { _, _ -> },
            onEyedropperTap = { _, _ -> },
            onSelectTap = { _, _ -> selectTaps++ },
            onSelectDrag = { _, _ -> selectDrags++ },
            onSelectDragStart = {},
            onTextTap = { _, _ -> },
            hasSelectedElement = { true },
        )
        manager.toggleModeStrokeLock(erase = false, brush = testBrushSnapshot(DrawingTool.SELECT), onCommit = onStrokeCommit)
        manager.moveCursorByCanvasDelta(0.05f, 0.04f)
        manager.toggleModeStrokeLock(erase = false, brush = testBrushSnapshot(DrawingTool.SELECT), onCommit = onStrokeCommit)
        assertEquals(1, selectTaps)
        assertEquals(1, selectDrags)
        assertEquals(0, committedStrokes)

        // 5. TEXT tap via controller when nothing selected
        manager.bindToolContext(
            tool = DrawingTool.TEXT,
            selectMode = SelectMode.STROKE,
            onLassoCommit = {},
            onFillTap = { _, _ -> },
            onEyedropperTap = { _, _ -> },
            onSelectTap = { _, _ -> },
            onSelectDrag = { _, _ -> },
            onSelectDragStart = {},
            onTextTap = { _, _ -> textTaps++ },
            hasSelectedElement = { false },
        )
        manager.toggleModeStrokeLock(erase = false, brush = testBrushSnapshot(DrawingTool.TEXT), onCommit = onStrokeCommit)
        assertEquals(1, textTaps)
        assertEquals(0, committedStrokes)
    }

    private fun testBrushSnapshot(tool: DrawingTool) = DrawingInputDispatcher.BrushSnapshot(
        tool = tool,
        colorArgb = 0xFF16161DL,
        sizeNorm = 0.016f,
        opacity = 1f,
        style = com.example.data.model.BrushStyle.PEN,
        shapeKind = com.example.data.model.ShapeKind.OVAL,
        shapeFilled = false,
        gradientStyle = com.example.data.model.GradientStyle.NONE,
        gradientEndColorArgb = 0xFF00A6FFL,
        guideConfig = com.example.data.model.GuideConfig(),
    )
}
