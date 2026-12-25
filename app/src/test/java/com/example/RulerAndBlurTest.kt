package com.example

import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.BrushStyle
import com.example.data.model.GuideConfig
import com.example.data.model.GuideMode
import com.example.data.model.NormalizedPoint
import com.example.data.model.StrokeElement
import com.example.engine.CanvasRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RulerAndBlurTest {

    @Test
    fun rulerHandlesNorm_areSymmetricAroundPivot() {
        val guide = GuideConfig(mode = GuideMode.RULER, centerX = 0.4f, centerY = 0.6f, angleDeg = 30f)
        val (left, right) = CanvasRenderer.rulerHandlesNorm(guide, width = 1000f, height = 500f)
        assertEquals(guide.centerX, (left.first + right.first) * 0.5f, 0.0005f)
        assertEquals(guide.centerY, (left.second + right.second) * 0.5f, 0.0005f)
        // Right handle should point right and downward in screen space at +30 deg
        assertTrue(right.first > guide.centerX)
        assertTrue(right.second > guide.centerY)
    }

    @Test
    fun computeRulerAngleDeg_accountsForAspectRatioAndFoldsToRange() {
        // Horizontal drag -> 0°
        assertEquals(0f, CanvasRenderer.computeRulerAngleDeg(0.5f, 0.5f, 0.9f, 0.5f, 1000f, 500f), 0.1f)
        // Vertical drag -> ±90°
        val vert = CanvasRenderer.computeRulerAngleDeg(0.5f, 0.5f, 0.5f, 0.9f, 1000f, 500f)
        assertEquals(90f, kotlin.math.abs(vert), 0.1f)
        // Equal pixel deltas on 2:1 canvas -> 45°
        val diag = CanvasRenderer.computeRulerAngleDeg(0.5f, 0.5f, 0.6f, 0.7f, 1000f, 500f)
        assertEquals(45f, diag, 0.2f)
        // Opposite quadrant folds cleanly into -90..90
        val opp = CanvasRenderer.computeRulerAngleDeg(0.5f, 0.5f, 0.4f, 0.3f, 1000f, 500f)
        assertEquals(45f, opp, 0.2f)
    }

    @Test
    fun boxBlurArgb_softensEdgeWithoutDarkTransparentFringe() {
        val w = 9
        val h = 9
        val pixels = IntArray(w * h)
        val opaqueRed = (0xFF shl 24) or (0xFF shl 16)
        for (y in 0 until h) {
            for (x in 0..3) {
                pixels[y * w + x] = opaqueRed
            }
        }
        val blurred = CanvasRenderer.boxBlurArgb(pixels, w, h, radius = 2, passes = 2)
        val fringePx = blurred[4 * w + 4]
        val a = (fringePx ushr 24) and 0xFF
        val r = (fringePx ushr 16) and 0xFF
        val g = (fringePx ushr 8) and 0xFF
        val b = fringePx and 0xFF
        assertTrue("Expected alpha to bleed into neighbor", a in 1..254)
        assertEquals("Expected premultiplied blur to preserve red channel", 255, r)
        assertEquals(0, g)
        assertEquals(0, b)
    }

    @Test
    fun blurStrength_roundTripsThroughStrokeJsonSerializer() {
        val stroke = StrokeElement(
            points = listOf(NormalizedPoint(0.2f, 0.3f), NormalizedPoint(0.6f, 0.7f)),
            colorArgb = 0xFF00D4FFL,
            strokeWidthNorm = 0.025f,
            opacity = 0.85f,
            brushStyle = BrushStyle.BLUR_BRUSH,
            blurStrength = 0.32f,
        )
        val json = AnimationJsonSerializer.strokeToJsonPublic(stroke)
        val decoded = AnimationJsonSerializer.strokeFromJsonPublic(json)
        assertEquals(BrushStyle.BLUR_BRUSH, decoded.brushStyle)
        assertEquals(0.32f, decoded.blurStrength, 0.001f)
    }

    @Test
    fun ellipseHandlesAndRadii_handleRotationAndClamping() {
        val guide = GuideConfig(
            mode = GuideMode.ELLIPSE,
            centerX = 0.5f,
            centerY = 0.5f,
            radiusX = 0.25f,
            radiusY = 0.15f,
            angleDeg = 0f,
        )
        val handles = CanvasRenderer.ellipseHandlesNorm(guide, width = 1000f, height = 1000f)
        assertEquals(0.75f, handles.rxHandle.first, 0.001f)
        assertEquals(0.50f, handles.rxHandle.second, 0.001f)
        assertEquals(0.50f, handles.ryHandle.first, 0.001f)
        assertEquals(0.65f, handles.ryHandle.second, 0.001f)
        assertTrue(handles.rotateHandle.second < 0.35f)

        // Resize RX (axis 1) -> keeps RY unchanged
        val (newRx, keptRy) = CanvasRenderer.computeEllipseRadii(guide, 0.85f, 0.50f, 1000f, 1000f, axis = 1)
        assertEquals(0.35f, newRx, 0.002f)
        assertEquals(0.15f, keptRy, 0.001f)

        // Resize RY (axis 2) -> clamps safely inside max bound
        val (keptRx, clampedRy) = CanvasRenderer.computeEllipseRadii(guide, 0.50f, 1.50f, 1000f, 1000f, axis = 2)
        assertEquals(0.25f, keptRx, 0.001f)
        assertEquals(0.48f, clampedRy, 0.001f)

        // Angle directly above pivot is 0°
        assertEquals(0f, CanvasRenderer.computeEllipseAngleDeg(0.5f, 0.5f, 0.5f, 0.2f, 1000f, 1000f), 0.2f)
        // Angle directly to the right folds cleanly to ±90°
        assertEquals(90f, kotlin.math.abs(CanvasRenderer.computeEllipseAngleDeg(0.5f, 0.5f, 0.8f, 0.5f, 1000f, 1000f)), 0.2f)
    }

    @Test
    fun perspectiveHorizonHandle_avoidsVpOverlapIn1PtAndCentersIn2Pt() {
        val g1 = GuideConfig(mode = GuideMode.PERSPECTIVE_1PT, vp1X = 0.5f, horizonY = 0.4f)
        val (h1x, h1y) = CanvasRenderer.perspectiveHorizonHandleNorm(g1)
        assertEquals(0.4f, h1y, 0.001f)
        assertTrue("Expected 1-pt horizon handle to be offset from VP1", kotlin.math.abs(h1x - g1.vp1X) >= 0.2f)

        val g2 = GuideConfig(mode = GuideMode.PERSPECTIVE_2PT, vp1X = 0.2f, vp2X = 0.8f, horizonY = 0.55f)
        val (h2x, h2y) = CanvasRenderer.perspectiveHorizonHandleNorm(g2)
        assertEquals(0.5f, h2x, 0.001f)
        assertEquals(0.55f, h2y, 0.001f)
    }

    @Test
    fun smudgePixelsAlongPath_dragsInkIntoTransparentSpaceWithoutDarkHalo() {
        val w = 24
        val h = 16
        val pixels = IntArray(w * h)
        val pureBlue = (0xFF shl 24) or 0xFF
        for (y in 0 until h) {
            for (x in 0..7) {
                pixels[y * w + x] = pureBlue
            }
        }
        CanvasRenderer.smudgePixelsAlongPath(
            pixels = pixels,
            w = w,
            h = h,
            pointsPx = listOf(4f to 8f, 16f to 8f),
            radiusPx = 4,
            strength = 0.85f,
        )
        // Pixel at (14, 8) started fully transparent, should now have dragged blue ink with zero red/green
        val dragged = pixels[8 * w + 14]
        val a = (dragged ushr 24) and 0xFF
        val r = (dragged ushr 16) and 0xFF
        val g = (dragged ushr 8) and 0xFF
        val b = dragged and 0xFF
        assertTrue("Expected ink to be dragged rightward into transparent space, got alpha=$a", a > 10)
        assertEquals("Expected pure blue channel preserved without dark fringe", 255, b)
        assertEquals(0, r)
        assertEquals(0, g)
    }

    @Test
    fun layerFxCache_cachesBlurFramesAndInvalidatesOnContentChange() {
        CanvasRenderer.clearLayerFxCache()
        assertEquals(0, CanvasRenderer.layerFxCacheSize())

        val bmp = android.graphics.Bitmap.createBitmap(120, 120, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val ink = StrokeElement(
            id = "s_ink",
            points = listOf(NormalizedPoint(0.2f, 0.5f), NormalizedPoint(0.8f, 0.5f)),
            colorArgb = 0xFFFF1F71L,
            strokeWidthNorm = 0.04f,
        )
        val blur = StrokeElement(
            id = "s_blur",
            points = listOf(NormalizedPoint(0.3f, 0.5f), NormalizedPoint(0.7f, 0.5f)),
            brushStyle = BrushStyle.BLUR_BRUSH,
            strokeWidthNorm = 0.05f,
            blurStrength = 0.7f,
        )
        val layer1 = com.example.data.model.LayerData(
            id = "layer_fx",
            name = "FX",
            frames = listOf(com.example.data.model.FrameData(id = "f0", elements = listOf(ink, blur))),
        )
        CanvasRenderer.drawLayerFrame(canvas, layer1, 0, 120f, 120f, null, 1f)
        assertEquals(1, CanvasRenderer.layerFxCacheSize())

        // Re-drawing identical frame hits cache (size stays 1)
        CanvasRenderer.drawLayerFrame(canvas, layer1, 0, 120f, 120f, null, 1f)
        assertEquals(1, CanvasRenderer.layerFxCacheSize())

        // Editing blurStrength produces a distinct cache entry
        val layer2 = layer1.copy(
            frames = listOf(com.example.data.model.FrameData(id = "f0", elements = listOf(ink, blur.copy(blurStrength = 0.25f)))),
        )
        CanvasRenderer.drawLayerFrame(canvas, layer2, 0, 120f, 120f, null, 1f)
        assertEquals(2, CanvasRenderer.layerFxCacheSize())

        CanvasRenderer.clearLayerFxCache()
        assertEquals(0, CanvasRenderer.layerFxCacheSize())
        bmp.recycle()
    }
}
