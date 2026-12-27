package com.example

import android.graphics.RectF
import com.example.data.model.NormalizedPoint
import com.example.engine.SelectionHitTarget
import com.example.engine.SelectionInteractionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SelectionInteractionTest {

    @Test
    fun canvasScreenRoundTrip_handlesZoomPanFlipsAndOffCanvasCoords() {
        val canvasW = 800f
        val canvasH = 600f
        val containerW = 1080f
        val containerH = 1200f
        val testPoints = listOf(
            -0.5f to 1.6f,
            0.0f to 0.0f,
            0.5f to 0.5f,
            0.82f to 0.14f,
            1.45f to -0.35f,
        )
        val configs = listOf(
            Triple(0.7f, 42f to -88f, false to false),
            Triple(2.8f, -150f to 210f, true to false),
            Triple(1.5f, 0f to 64f, false to true),
            Triple(2.2f, 95f to -120f, true to true),
        )
        for ((zoom, pan, flips) in configs) {
            val (panX, panY) = pan
            val (flipH, flipV) = flips
            for ((nx, ny) in testPoints) {
                val (sx, sy) = SelectionInteractionEngine.canvasNormToScreen(
                    nx, ny, canvasW, canvasH, containerW, containerH, zoom, panX, panY, flipH, flipV,
                )
                val (rnX, rnY) = SelectionInteractionEngine.screenToCanvasNorm(
                    sx, sy, canvasW, canvasH, containerW, containerH, zoom, panX, panY, flipH, flipV,
                )
                assertEquals("roundTrip X z=$zoom fh=$flipH fv=$flipV", nx, rnX, 1e-4f)
                assertEquals("roundTrip Y z=$zoom fh=$flipH fv=$flipV", ny, rnY, 1e-4f)
            }
        }
    }

    @Test
    fun screenDeltaToCanvasNorm_respectsZoomAndFlips() {
        val (dx1, dy1) = SelectionInteractionEngine.screenDeltaToCanvasNorm(
            dxPx = 200f, dyPx = -100f, canvasW = 1000f, canvasH = 500f, zoom = 2f,
            flipHorizontal = false, flipVertical = false,
        )
        assertEquals(0.1f, dx1, 1e-4f)
        assertEquals(-0.1f, dy1, 1e-4f)

        val (dx2, dy2) = SelectionInteractionEngine.screenDeltaToCanvasNorm(
            dxPx = 200f, dyPx = -100f, canvasW = 1000f, canvasH = 500f, zoom = 2f,
            flipHorizontal = true, flipVertical = true,
        )
        assertEquals(-0.1f, dx2, 1e-4f)
        assertEquals(0.1f, dy2, 1e-4f)
    }

    @Test
    fun computeHandleLayout_pushesCornersOutForCompactCutOutAndDetectsOffScreen() {
        val density = 2f
        val compactBounds = RectF(0.45f, 0.45f, 0.50f, 0.50f) // ~40px x 40px = 20dp x 20dp
        val layout = SelectionInteractionEngine.computeHandleLayout(
            boundsNorm = compactBounds,
            canvasW = 800f, canvasH = 800f,
            containerW = 1000f, containerH = 1200f,
            zoom = 1f, panX = 0f, panY = 0f,
            flipHorizontal = false, flipVertical = false,
            density = density,
        )
        assertTrue(layout.isCompactBox)
        assertFalse(layout.isOffScreen)
        assertTrue("TL handle X must be pushed left", layout.tlHandleX < layout.leftPx)
        assertTrue("TL handle Y must be pushed up", layout.tlHandleY < layout.topPx)
        assertTrue("BR handle X must be pushed right", layout.brHandleX > layout.rightPx)
        assertTrue("BR handle Y must be pushed down", layout.brHandleY > layout.bottomPx)

        val offScreenBounds = RectF(2.2f, 2.2f, 2.5f, 2.5f)
        val offLayout = SelectionInteractionEngine.computeHandleLayout(
            boundsNorm = offScreenBounds,
            canvasW = 800f, canvasH = 800f,
            containerW = 1000f, containerH = 1200f,
            zoom = 1f, panX = 0f, panY = 0f,
            flipHorizontal = false, flipVertical = false,
            density = density,
        )
        assertTrue(offLayout.isOffScreen)
    }

    @Test
    fun hitTestSelection_compactInteriorAlwaysMovesWhileControlsRemainGrabbable() {
        val density = 2f
        val bounds = RectF(0.45f, 0.45f, 0.52f, 0.52f) // compact cut-out (~56px = 28dp)
        val layout = SelectionInteractionEngine.computeHandleLayout(
            boundsNorm = bounds,
            canvasW = 800f, canvasH = 800f,
            containerW = 1000f, containerH = 1200f,
            zoom = 1f, panX = 0f, panY = 0f,
            flipHorizontal = false, flipVertical = false,
            density = density,
        )
        val centerHit = SelectionInteractionEngine.hitTestSelection(
            touchX = layout.centerXPx,
            touchY = layout.centerYPx,
            layout = layout,
            selectedLassoScreenPoly = emptyList(),
            density = density,
            allowResizeAndRotate = true,
            moveOnlyLocked = false,
        )
        assertEquals(SelectionHitTarget.MOVE, centerHit)

        val innerEdgeHit = SelectionInteractionEngine.hitTestSelection(
            touchX = layout.leftPx + layout.widthPx * 0.30f,
            touchY = layout.topPx + layout.heightPx * 0.30f,
            layout = layout,
            selectedLassoScreenPoly = emptyList(),
            density = density,
            allowResizeAndRotate = true,
            moveOnlyLocked = false,
        )
        assertEquals(SelectionHitTarget.MOVE, innerEdgeHit)

        val movePillHit = SelectionInteractionEngine.hitTestSelection(
            touchX = layout.movePillCenterX,
            touchY = layout.movePillCenterY,
            layout = layout,
            selectedLassoScreenPoly = emptyList(),
            density = density,
            allowResizeAndRotate = true,
            moveOnlyLocked = false,
        )
        assertEquals(SelectionHitTarget.MOVE_HANDLE, movePillHit)

        val rotateHit = SelectionInteractionEngine.hitTestSelection(
            touchX = layout.rotateXPx,
            touchY = layout.rotateYPx,
            layout = layout,
            selectedLassoScreenPoly = emptyList(),
            density = density,
            allowResizeAndRotate = true,
            moveOnlyLocked = false,
        )
        assertEquals(SelectionHitTarget.ROTATE, rotateHit)

        val resizeBrHit = SelectionInteractionEngine.hitTestSelection(
            touchX = layout.brHandleX,
            touchY = layout.brHandleY,
            layout = layout,
            selectedLassoScreenPoly = emptyList(),
            density = density,
            allowResizeAndRotate = true,
            moveOnlyLocked = false,
        )
        assertEquals(SelectionHitTarget.RESIZE_BR, resizeBrHit)

        val moveOnlyLockedHit = SelectionInteractionEngine.hitTestSelection(
            touchX = 12f,
            touchY = 12f,
            layout = layout,
            selectedLassoScreenPoly = emptyList(),
            density = density,
            allowResizeAndRotate = true,
            moveOnlyLocked = true,
        )
        assertEquals(SelectionHitTarget.MOVE, moveOnlyLockedHit)
    }

    @Test
    fun hitTestSelection_lassoInteriorMovesEvenOutsideTightBounds() {
        val density = 2f
        val bounds = RectF(0.4f, 0.4f, 0.5f, 0.5f)
        val layout = SelectionInteractionEngine.computeHandleLayout(
            boundsNorm = bounds,
            canvasW = 800f, canvasH = 800f,
            containerW = 1000f, containerH = 1200f,
            zoom = 1f, panX = 0f, panY = 0f,
            flipHorizontal = false, flipVertical = false,
            density = density,
        )
        val bigLasso = SelectionInteractionEngine.lassoToScreenPoints(
            lassoNorm = listOf(
                NormalizedPoint(0.2f, 0.2f),
                NormalizedPoint(0.8f, 0.2f),
                NormalizedPoint(0.8f, 0.8f),
                NormalizedPoint(0.2f, 0.8f),
            ),
            canvasW = 800f, canvasH = 800f,
            containerW = 1000f, containerH = 1200f,
            zoom = 1f, panX = 0f, panY = 0f,
            flipHorizontal = false, flipVertical = false,
        )
        val (tx, ty) = SelectionInteractionEngine.canvasNormToScreen(
            0.28f, 0.72f, 800f, 800f, 1000f, 1200f, 1f, 0f, 0f,
        )
        val hit = SelectionInteractionEngine.hitTestSelection(
            touchX = tx, touchY = ty, layout = layout,
            selectedLassoScreenPoly = bigLasso, density = density,
            allowResizeAndRotate = true, moveOnlyLocked = false,
        )
        assertEquals(SelectionHitTarget.MOVE, hit)
    }

    @Test
    fun computeAutoPanVelocity_zeroInCenterAndCorrectDirectionNearEdges() {
        val d = 2f
        val w = 1000f
        val h = 1000f
        val (cvx, cvy) = SelectionInteractionEngine.computeAutoPanVelocityPxPerSec(500f, 500f, w, h, d)
        assertEquals(0f, cvx, 1e-4f)
        assertEquals(0f, cvy, 1e-4f)

        val (lvx, _) = SelectionInteractionEngine.computeAutoPanVelocityPxPerSec(10f, 500f, w, h, d)
        assertTrue("Near left edge pans canvas right (+vx)", lvx > 0f)

        val (rvx, _) = SelectionInteractionEngine.computeAutoPanVelocityPxPerSec(990f, 500f, w, h, d)
        assertTrue("Near right edge pans canvas left (-vx)", rvx < 0f)

        val (_, tvy) = SelectionInteractionEngine.computeAutoPanVelocityPxPerSec(500f, 10f, w, h, d)
        assertTrue("Near top edge pans canvas down (+vy)", tvy > 0f)

        val (_, bvy) = SelectionInteractionEngine.computeAutoPanVelocityPxPerSec(500f, 990f, w, h, d)
        assertTrue("Near bottom edge pans canvas up (-vy)", bvy < 0f)
    }
}
