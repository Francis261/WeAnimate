package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.BrushStyle
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import com.example.engine.CanvasRenderer
import com.example.engine.LassoEngine
import com.example.ui.components.frameElementDisplayName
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
class FrameContentsTest {

    @Test
    fun serializer_roundTripsHiddenFlagAndCustomLabel() {
        val visibleStroke = StrokeElement(
            id = "s1",
            points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.6f, 0.6f)),
            colorArgb = 0xFFFF1F71L,
            brushStyle = BrushStyle.PEN,
            label = "Candle Outline",
            isHidden = false,
        )
        val hiddenFill = StrokeElement(
            id = "s2",
            points = listOf(NormalizedPoint(0.3f, 0.3f), NormalizedPoint(0.5f, 0.5f)),
            colorArgb = 0xFFFFB800L,
            shapeKind = ShapeKind.OVAL,
            shapeFilled = true,
            label = "Flame Glow",
            isHidden = true,
        )
        val project = ProjectData(
            title = "Z-Index Test",
            frameCount = 2,
            layers = listOf(
                LayerData(
                    name = "Character",
                    frames = listOf(
                        FrameData(elements = listOf(visibleStroke, hiddenFill)),
                        FrameData(),
                    ),
                )
            ),
        )
        val json = AnimationJsonSerializer.toJson(project)
        val restored = AnimationJsonSerializer.fromJson(json)
        val restoredEls = restored.layers.first().frames.first().elements
        assertEquals(2, restoredEls.size)
        assertEquals("Candle Outline", restoredEls[0].label)
        assertFalse(restoredEls[0].isHidden)
        assertEquals("Flame Glow", restoredEls[1].label)
        assertTrue(restoredEls[1].isHidden)
    }

    @Test
    fun hiddenElement_isSkippedByHitTestBoundsAndLasso() {
        val bottomVisible = StrokeElement(
            id = "bottom",
            points = listOf(NormalizedPoint(0.2f, 0.5f), NormalizedPoint(0.5f, 0.5f), NormalizedPoint(0.8f, 0.5f)),
            strokeWidthNorm = 0.03f,
            colorArgb = 0xFF000000L,
            isHidden = false,
        )
        val topHidden = StrokeElement(
            id = "top_hidden",
            points = listOf(NormalizedPoint(0.2f, 0.5f), NormalizedPoint(0.5f, 0.5f), NormalizedPoint(0.8f, 0.5f)),
            strokeWidthNorm = 0.05f,
            colorArgb = 0xFFFF0000L,
            isHidden = true,
        )
        val frame = FrameData(elements = listOf(bottomVisible, topHidden))

        // Hit-test skips hidden top element and selects the visible bottom element
        val hit = CanvasRenderer.findElementAt(frame, 0.5f, 0.5f)
        assertNotNull(hit)
        assertEquals("bottom", hit!!.id)

        // Selection bounds ignore hidden elements
        assertNull(CanvasRenderer.computeSelectionBounds(frame, setOf("top_hidden")))
        assertNotNull(CanvasRenderer.computeSelectionBounds(frame, setOf("bottom")))

        // Lasso split leaves hidden element untouched and unselected
        val poly = listOf(
            NormalizedPoint(0.1f, 0.1f),
            NormalizedPoint(0.9f, 0.1f),
            NormalizedPoint(0.9f, 0.9f),
            NormalizedPoint(0.1f, 0.9f),
        )
        val lassoRes = LassoEngine.splitFrameByLasso(frame, poly)
        assertTrue(lassoRes.selectedIds.contains("bottom"))
        assertFalse(lassoRes.selectedIds.contains("top_hidden"))
        assertTrue(lassoRes.updatedElements.any { it.id == "top_hidden" && it.isHidden })
    }

    @Test
    fun drawElementPreview_rendersAllElementTypesAndHiddenItemsSafely() {
        val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val items = listOf(
            StrokeElement(
                id = "stroke",
                points = listOf(NormalizedPoint(0.3f, 0.3f), NormalizedPoint(0.7f, 0.7f)),
                colorArgb = 0xFFFF1F71L,
            ),
            StrokeElement(
                id = "hidden_shape",
                points = listOf(NormalizedPoint(0.4f, 0.4f), NormalizedPoint(0.6f, 0.6f)),
                shapeKind = ShapeKind.OVAL,
                shapeFilled = true,
                colorArgb = 0xFFFFB800L,
                isHidden = true,
            ),
            StrokeElement(
                id = "eraser",
                points = listOf(NormalizedPoint(0.2f, 0.8f), NormalizedPoint(0.8f, 0.2f)),
                isEraser = true,
            ),
            StrokeElement(
                id = "text",
                points = listOf(NormalizedPoint(0.5f, 0.5f)),
                textContent = "Hi",
                colorArgb = 0xFFFFFFFFL,
            ),
        )
        for (el in items) {
            CanvasRenderer.drawElementPreview(canvas, el, 96f, 96f)
        }
        assertFalse(bmp.isRecycled)
    }

    @Test
    fun frameElementDisplayName_usesCustomLabelOrSmartFallback() {
        val labeled = StrokeElement(id = "a", label = "Flame Core")
        assertEquals("Flame Core", frameElementDisplayName(labeled, 3))

        val eraser = StrokeElement(id = "b", isEraser = true)
        assertEquals("Eraser #2", frameElementDisplayName(eraser, 2))

        val text = StrokeElement(id = "c", textContent = "Hello World Animation")
        assertTrue(frameElementDisplayName(text, 1).startsWith("Text: "))

        val shape = StrokeElement(id = "d", shapeKind = ShapeKind.OVAL)
        assertEquals("${ShapeKind.OVAL.label} #4", frameElementDisplayName(shape, 4))
    }
}
