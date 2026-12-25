package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import com.example.ai.AiAssetAgent
import com.example.data.model.FrameData
import com.example.data.model.GradientStyle
import com.example.data.model.LayerData
import com.example.data.model.ShapeKind
import com.example.engine.AssetCategory
import com.example.engine.AssetLibraryCatalog
import com.example.engine.CanvasRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AssetLibraryTest {

    @Test
    fun `every asset category has items and covers full catalog`() {
        val grouped = AssetCategory.entries.flatMap { category ->
            val items = AssetLibraryCatalog.assetsInCategory(category)
            assertTrue("Category ${category.label} should not be empty", items.isNotEmpty())
            items
        }
        assertEquals(AssetLibraryCatalog.allAssets.size, grouped.size)
        assertEquals(AssetLibraryCatalog.allAssets.size, grouped.map { it.id }.distinct().size)
    }

    @Test
    fun `all built in library assets render cleanly onto canvas`() {
        val size = 192
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        AssetLibraryCatalog.allAssets.forEach { asset ->
            assertTrue("Asset ${asset.id} must contain at least one element", asset.elements.isNotEmpty())
            val layer = LayerData(
                id = "preview_${asset.id}",
                name = asset.name,
                frames = listOf(FrameData(elements = asset.elements)),
            )
            CanvasRenderer.drawLayerFrame(
                canvas = canvas,
                layer = layer,
                frameIndex = 0,
                width = size.toFloat(),
                height = size.toFloat(),
                tintColorArgb = null,
                alphaMultiplier = 1f,
            )
        }
    }

    @Test
    fun `parseAssetJson parses gradient bg shapes and freehand path accurately`() {
        val raw = """
            {
              "name": "Sunset Island",
              "prefersDarkPreview": true,
              "elements": [
                {
                  "kind": "BG",
                  "colorHex": "#FF6B6B",
                  "gradientEndHex": "#2C1654",
                  "filled": true,
                  "strokeWidth": 0.02,
                  "opacity": 1.0,
                  "points": [{"x": 0.0, "y": 0.0}, {"x": 1.0, "y": 1.0}]
                },
                {
                  "kind": "OVAL",
                  "colorHex": "#FFD166",
                  "gradientEndHex": "#FF9F1C",
                  "filled": true,
                  "strokeWidth": 0.015,
                  "opacity": 0.95,
                  "points": [{"x": 0.35, "y": 0.25}, {"x": 0.65, "y": 0.55}]
                },
                {
                  "kind": "PATH",
                  "colorHex": "#06D6A0",
                  "filled": false,
                  "strokeWidth": 0.03,
                  "opacity": 1.0,
                  "points": [
                    {"x": 0.2, "y": 0.72},
                    {"x": 0.5, "y": 0.62},
                    {"x": 0.8, "y": 0.72}
                  ]
                }
              ]
            }
        """.trimIndent()

        val parsed = AiAssetAgent.parseAssetJson(raw, AssetCategory.BACKGROUNDS, "Fallback")
        assertEquals("Sunset Island", parsed.name)
        assertEquals(AssetCategory.BACKGROUNDS, parsed.category)
        assertTrue(parsed.prefersDarkPreview)
        assertEquals(3, parsed.elements.size)

        val bg = parsed.elements[0]
        assertEquals(GradientStyle.LINEAR, bg.gradientStyle)
        assertEquals(0xFFFF6B6BL, bg.colorArgb)
        assertEquals(0xFF2C1654L, bg.gradientEndColorArgb)

        val sun = parsed.elements[1]
        assertEquals(ShapeKind.OVAL, sun.shapeKind)
        assertTrue(sun.shapeFilled)
        assertNotNull(sun.gradientEndColorArgb)

        val wave = parsed.elements[2]
        assertEquals(null, wave.shapeKind)
        assertEquals(3, wave.points.size)
        assertEquals(0xFF06D6A0L, wave.colorArgb)
    }
}
