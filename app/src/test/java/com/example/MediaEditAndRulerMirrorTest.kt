package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.BrushStyle
import com.example.data.model.FrameData
import com.example.data.model.GuideConfig
import com.example.data.model.GuideMode
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import com.example.data.model.SymbolItem
import com.example.engine.BgRemovalMode
import com.example.engine.CanvasRenderer
import com.example.engine.MediaEditEngine
import com.example.engine.NormRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MediaEditAndRulerMirrorTest {

    @Test
    fun cropNormalized_cropsToRequestedRegion() {
        val src = Bitmap.createBitmap(100, 80, Bitmap.Config.ARGB_8888)
        src.eraseColor(Color.WHITE)
        val c = Canvas(src)
        val p = android.graphics.Paint().apply { color = Color.RED }
        c.drawRect(25f, 20f, 75f, 60f, p)

        val cropped = MediaEditEngine.cropNormalized(src, NormRect(0.25f, 0.25f, 0.75f, 0.75f))
        assertEquals(50, cropped.width)
        assertEquals(40, cropped.height)
        assertEquals(Color.RED, cropped.getPixel(25, 20))
    }

    @Test
    fun transformBitmap_rotates90AndFlipsHorizontally() {
        val src = Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888)
        src.eraseColor(Color.BLUE)
        // Mark left half green
        for (y in 0 until 40) {
            for (x in 0 until 40) src.setPixel(x, y, Color.GREEN)
        }

        val flipped = MediaEditEngine.transformBitmap(src, rotationDeg = 0f, flipH = true, flipV = false)
        assertEquals(80, flipped.width)
        assertEquals(40, flipped.height)
        assertEquals(Color.BLUE, flipped.getPixel(10, 20))
        assertEquals(Color.GREEN, flipped.getPixel(70, 20))

        val rotated = MediaEditEngine.transformBitmap(src, rotationDeg = 90f, flipH = false, flipV = false)
        assertEquals(40, rotated.width)
        assertEquals(80, rotated.height)
    }

    @Test
    fun applyLassoCutout_supportsKeepInsideAndEraseInside() {
        val src = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        src.eraseColor(Color.MAGENTA)
        val poly = listOf(
            NormalizedPoint(0.25f, 0.25f),
            NormalizedPoint(0.75f, 0.25f),
            NormalizedPoint(0.75f, 0.75f),
            NormalizedPoint(0.25f, 0.75f),
        )

        val kept = MediaEditEngine.applyLassoCutout(src, poly, keepInside = true, featherPx = 0f)
        assertTrue("Outside corner should be transparent", Color.alpha(kept.getPixel(5, 5)) == 0)
        assertTrue("Inside center should remain opaque", Color.alpha(kept.getPixel(50, 50)) > 200)

        val erased = MediaEditEngine.applyLassoCutout(src, poly, keepInside = false, featherPx = 0f)
        assertTrue("Outside corner should remain opaque", Color.alpha(erased.getPixel(5, 5)) > 200)
        assertTrue("Inside center should be punched transparent", Color.alpha(erased.getPixel(50, 50)) == 0)
    }

    @Test
    fun removeBackground_autoCornersRemovesOuterWhiteAndKeepsCenterSubject() {
        val src = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888)
        src.eraseColor(Color.WHITE)
        val c = Canvas(src)
        val p = android.graphics.Paint().apply { color = Color.rgb(220, 40, 60) }
        c.drawRect(22f, 22f, 58f, 58f, p)
        // Put a white highlight deep inside the subject — AUTO_CORNERS should keep it opaque
        src.setPixel(40, 40, Color.WHITE)

        val result = MediaEditEngine.removeBackground(
            src = src,
            mode = BgRemovalMode.AUTO_CORNERS,
            toleranceFraction = 0.2f,
            featherFraction = 0f,
        )
        assertEquals(0, Color.alpha(result.getPixel(2, 2)))
        assertEquals(255, Color.alpha(result.getPixel(30, 30)))
        assertEquals(255, Color.alpha(result.getPixel(40, 40)))

        val keyed = MediaEditEngine.removeBackground(
            src = src,
            mode = BgRemovalMode.COLOR_KEY,
            toleranceFraction = 0.2f,
            featherFraction = 0f,
            seedColorArgb = Color.WHITE,
        )
        assertEquals(0, Color.alpha(keyed.getPixel(2, 2)))
        assertEquals(0, Color.alpha(keyed.getPixel(40, 40)))
        assertEquals(255, Color.alpha(keyed.getPixel(30, 30)))
    }

    @Test
    fun symbolItem_roundTripsPhotoImagePathInJson() {
        val sym = SymbolItem(
            id = "sym_photo_1",
            name = "Photo Asset #1",
            elements = emptyList(),
            folder = "Photos",
            imagePath = "/data/user/0/com.example/files/media/edited_sample.png",
        )
        val json = AnimationJsonSerializer.symbolsToJson(listOf(sym))
        val parsed = AnimationJsonSerializer.symbolsFromJson(json)
        assertEquals(1, parsed.size)
        assertEquals(sym.imagePath, parsed.first().imagePath)
        assertEquals("Photos", parsed.first().folder)
    }

    @Test
    fun rulerActiveStroke_remainsVisibleInExactBrushColorOnTopOfRulerEdge() {
        val project = ProjectData(
            title = "Ruler Test",
            fps = 12,
            frameCount = 4,
            backgroundColorArgb = 0xFFFFFFFFL,
            layers = listOf(LayerData(name = "Ink", frames = List(4) { FrameData() })),
            guideConfig = GuideConfig(mode = GuideMode.RULER, centerX = 0.5f, centerY = 0.5f, angleDeg = 0f, snapEnabled = true),
        )
        val redStroke = StrokeElement(
            points = listOf(
                NormalizedPoint(0.2f, 0.5f, pressure = 1f),
                NormalizedPoint(0.8f, 0.5f, pressure = 1f),
            ),
            colorArgb = 0xFFFF0000L,
            strokeWidthNorm = 0.04f,
            opacity = 1f,
            brushStyle = BrushStyle.PEN,
        )
        val bmp = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        CanvasRenderer.drawProjectFrame(
            canvas = canvas,
            project = project,
            frameIndex = 0,
            width = 240f,
            height = 240f,
            includeOnionSkin = false,
            includeGrid = false,
            activeLayerIndex = 0,
            activeStroke = redStroke,
            showGuides = true,
            activeDrawingColorArgb = 0xFFFF0000L,
            isDrawingNow = true,
        )
        // Sample directly on the ruler line (y = 120) away from the center pivot handle
        val pixel = bmp.getPixel(80, 120)
        assertTrue(
            "Expected vivid red stroke color on top of ruler edge, got R=${Color.red(pixel)} G=${Color.green(pixel)} B=${Color.blue(pixel)}",
            Color.red(pixel) > 200 && Color.green(pixel) < 60 && Color.blue(pixel) < 60,
        )
    }
}
