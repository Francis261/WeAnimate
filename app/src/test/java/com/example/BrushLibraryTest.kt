package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.BrushCategory
import com.example.data.model.BrushStyle
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import com.example.data.repository.AnimationRepository
import com.example.engine.BrushEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BrushLibraryTest {

    @Test
    fun `every brush category has brushes and covers full catalog`() {
        val grouped = BrushCategory.entries.flatMap { cat ->
            val list = BrushEngine.brushesInCategory(cat)
            assertTrue("Category $cat should not be empty", list.isNotEmpty())
            list
        }
        assertEquals(BrushStyle.entries.size, grouped.distinct().size)
        assertTrue(BrushStyle.entries.size >= 90)
    }

    @Test
    fun `all brush styles render cleanly onto canvas without crashing`() {
        val width = 240
        val height = 72
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val pts = BrushEngine.buildPreviewStrokePoints()

        BrushStyle.entries.forEach { style ->
            val el = StrokeElement(
                id = "test_${style.name}",
                points = pts,
                colorArgb = BrushEngine.defaultPreviewColorArgb(style),
                strokeWidthNorm = 0.09f,
                opacity = 1f,
                brushStyle = style,
            )
            val strokePx = (el.strokeWidthNorm * height).coerceAtLeast(3f)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            BrushEngine.configureStrokePaint(paint, el, strokePx, isOnionTint = false)
            BrushEngine.drawBrushStroke(canvas, el, paint, width.toFloat(), height.toFloat(), strokePx, isOnionTint = false)
        }
    }

    @Test
    fun `json round trip preserves newly added brush styles`() {
        val samples = listOf(
            BrushStyle.DIP_PEN_HARD,
            BrushStyle.WATERCOLOR_EDGE,
            BrushStyle.CHAIN_LINK,
            BrushStyle.SPARKLE_GLOW,
            BrushStyle.PIXEL_1PX,
        )
        val elements = samples.map { style ->
            StrokeElement(
                points = BrushEngine.buildPreviewStrokePoints(),
                brushStyle = style,
                colorArgb = 0xFFFF1F71L,
            )
        }
        val project = ProjectData(
            title = "Brush Roundtrip",
            layers = listOf(LayerData(name = "Ink", frames = listOf(FrameData(elements = elements)))),
        )
        val restored = AnimationJsonSerializer.fromJson(AnimationJsonSerializer.toJson(project))
        assertNotNull(restored)
        val restoredStyles = restored!!.layers.first().frames.first().elements.map { it.brushStyle }
        assertEquals(samples, restoredStyles)
    }

    @Test
    fun `repository persists favorite and recent brushes`() {
        val repo = AnimationRepository(ApplicationProvider.getApplicationContext())
        val favs = listOf(BrushStyle.WATERCOLOR_MIX, BrushStyle.G_PEN, BrushStyle.HEART_STAMP)
        val recents = listOf(BrushStyle.SPARKLE_GLOW, BrushStyle.OIL_ROUGH, BrushStyle.DIP_PEN_HARD)
        repo.saveFavoriteBrushes(favs)
        repo.saveRecentBrushes(recents)
        assertEquals(favs, repo.getFavoriteBrushes())
        assertEquals(recents, repo.getRecentBrushes())
    }
}
