package com.example

import androidx.compose.ui.geometry.Offset
import com.example.ui.components.CANVAS_MAX_ZOOM
import com.example.ui.components.CANVAS_MIN_ZOOM
import com.example.ui.components.computeCanvasPanBounds
import com.example.ui.components.computeFocalZoomPan
import com.example.ui.components.computeTimelineEdgeScrollDelta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CanvasZoomLayerAndAutoScrollTest {

    @Test
    fun computeFocalZoomPan_keepsCentroidAnchoredAndAllowsCornerPan() {
        val containerW = 800f
        val containerH = 600f
        val canvasW = 720f
        val canvasH = 540f
        // Pinch at right-of-center focal point (600, 300)
        val centroid = Offset(600f, 300f)
        val (zoom2x, pan2x) = computeFocalZoomPan(
            currentZoom = 1f,
            currentPan = Offset.Zero,
            zoomChange = 2f,
            panChangeScreen = Offset.Zero,
            centroidScreen = centroid,
            containerW = containerW,
            containerH = containerH,
            canvasW = canvasW,
            canvasH = canvasH,
        )
        assertEquals(2f, zoom2x, 0.001f)
        // Center is (400, 300); s = (200, 0) -> pan shifts left by -200 to keep centroid stationary
        assertEquals(-200f, pan2x.x, 0.5f)
        assertEquals(0f, pan2x.y, 0.5f)

        // Pure 2-finger pan moves exact 1:1 pixels in screen space
        val (zStay, pMoved) = computeFocalZoomPan(
            currentZoom = zoom2x,
            currentPan = pan2x,
            zoomChange = 1f,
            panChangeScreen = Offset(75f, -50f),
            centroidScreen = Offset(400f, 300f),
            containerW = containerW,
            containerH = containerH,
            canvasW = canvasW,
            canvasH = canvasH,
        )
        assertEquals(2f, zStay, 0.001f)
        assertEquals(-125f, pMoved.x, 0.5f)
        assertEquals(-50f, pMoved.y, 0.5f)

        // Zoom clamping bounds
        val (maxZ, _) = computeFocalZoomPan(
            currentZoom = 4f,
            currentPan = Offset.Zero,
            zoomChange = 5f,
            panChangeScreen = Offset.Zero,
            centroidScreen = Offset(400f, 300f),
            containerW = containerW,
            containerH = containerH,
            canvasW = canvasW,
            canvasH = canvasH,
        )
        assertEquals(CANVAS_MAX_ZOOM, maxZ, 0.001f)
        val (minZ, _) = computeFocalZoomPan(
            currentZoom = 1f,
            currentPan = Offset.Zero,
            zoomChange = 0.2f,
            panChangeScreen = Offset.Zero,
            centroidScreen = Offset(400f, 300f),
            containerW = containerW,
            containerH = containerH,
            canvasW = canvasW,
            canvasH = canvasH,
        )
        assertEquals(CANVAS_MIN_ZOOM, minZ, 0.001f)

        // Pan bounds grow cleanly as zoom increases so corners are always reachable
        val (px1, py1) = computeCanvasPanBounds(canvasW, canvasH, containerW, containerH, 1f)
        val (px3, py3) = computeCanvasPanBounds(canvasW, canvasH, containerW, containerH, 3f)
        assertTrue(px3 > px1 && py3 > py1)
    }

    @Test
    fun computeTimelineEdgeScrollDelta_scrollsRightAndLeftAndStopsAtBounds() {
        val vw = 600f
        val edge = 80f
        val maxScroll = 1200

        // Center of viewport -> no auto-scroll
        assertEquals(0f, computeTimelineEdgeScrollDelta(300f, vw, 400, maxScroll, edge), 0.001f)

        // Inside right edge zone -> positive scroll speed
        val mildRight = computeTimelineEdgeScrollDelta(560f, vw, 400, maxScroll, edge)
        val hardRight = computeTimelineEdgeScrollDelta(620f, vw, 400, maxScroll, edge)
        assertTrue(mildRight > 0f)
        assertTrue(hardRight > mildRight)

        // Already at right end -> stops cleanly
        assertEquals(0f, computeTimelineEdgeScrollDelta(590f, vw, maxScroll, maxScroll, edge), 0.001f)

        // Inside left edge zone -> negative scroll speed
        val mildLeft = computeTimelineEdgeScrollDelta(40f, vw, 400, maxScroll, edge)
        val hardLeft = computeTimelineEdgeScrollDelta(-20f, vw, 400, maxScroll, edge)
        assertTrue(mildLeft < 0f)
        assertTrue(hardLeft < mildLeft)

        // Already at left start -> stops cleanly
        assertEquals(0f, computeTimelineEdgeScrollDelta(10f, vw, 0, maxScroll, edge), 0.001f)
    }
}
