package com.example

import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.CursorShape
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import com.example.data.model.UniversalControllerSettings
import com.example.data.model.VirtualControllerJsonSerializer
import com.example.data.model.VirtualControllerStore
import com.example.engine.AssetPackageEngine
import com.example.engine.CanvasRenderer
import com.example.engine.TimelineCellRef
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AssetsLassoAndCursorTest {

    private fun buildSampleProject(): ProjectData {
        val bgStroke = StrokeElement(
            points = listOf(NormalizedPoint(0.1f, 0.1f), NormalizedPoint(0.9f, 0.9f)),
            colorArgb = 0xFF102030L,
            shapeKind = ShapeKind.RECT,
            shapeFilled = true,
        )
        val fgFrame0 = StrokeElement(
            points = listOf(NormalizedPoint(0.4f, 0.4f), NormalizedPoint(0.5f, 0.5f)),
            colorArgb = 0xFFFF1F71L,
        )
        val fgFrame1 = StrokeElement(
            points = listOf(NormalizedPoint(0.45f, 0.35f), NormalizedPoint(0.55f, 0.45f)),
            colorArgb = 0xFFFF1F71L,
        )
        val fgFrame2 = StrokeElement(
            points = listOf(NormalizedPoint(0.5f, 0.3f), NormalizedPoint(0.6f, 0.4f)),
            colorArgb = 0xFFFF1F71L,
        )
        val bgLayer = LayerData(
            name = "Background",
            isBackgroundFill = true,
            frames = listOf(
                FrameData(elements = listOf(bgStroke)),
                FrameData(elements = listOf(bgStroke)),
                FrameData(elements = listOf(bgStroke)),
            ),
        )
        val heroLayer = LayerData(
            name = "Hero",
            frames = listOf(
                FrameData(elements = listOf(fgFrame0)),
                FrameData(elements = listOf(fgFrame1)),
                FrameData(elements = listOf(fgFrame2)),
            ),
        )
        return ProjectData(
            title = "Bounce Demo",
            fps = 16,
            frameCount = 3,
            backgroundColorArgb = 0xFFFFFFFFL,
            layers = listOf(bgLayer, heroLayer),
        )
    }

    @Test
    fun `animated asset export removes background fill layers when requested`() {
        val project = buildSampleProject()
        val transparent = AssetPackageEngine.buildAssetFromProjectOrCells(
            project = project,
            name = "Hero No BG",
            removeBackground = true,
        )
        assertTrue(transparent.isAnimated)
        assertTrue(transparent.isTransparentBg)
        assertNull(transparent.backgroundColorArgb)
        assertEquals(3, transparent.frames.size)
        assertEquals(16, transparent.fps)
        assertTrue(transparent.frames.all { it.elements.size == 1 && it.elements.first().colorArgb == 0xFFFF1F71L })

        val withBg = AssetPackageEngine.buildAssetFromProjectOrCells(
            project = project,
            name = "Hero With BG",
            removeBackground = false,
        )
        assertFalse(withBg.isTransparentBg)
        assertEquals(0xFFFFFFFFL, withBg.backgroundColorArgb)
        assertTrue(withBg.frames.all { it.elements.size == 2 })
    }

    @Test
    fun `selected timeline cells convert into ordered animated asset`() {
        val project = buildSampleProject()
        val cells = setOf(
            TimelineCellRef(layerIndex = 1, frameIndex = 2),
            TimelineCellRef(layerIndex = 1, frameIndex = 0),
        )
        val clip = AssetPackageEngine.buildAssetFromProjectOrCells(
            project = project,
            name = "Jump Clip",
            removeBackground = true,
            selectedCells = cells,
        )
        assertTrue(clip.isAnimated)
        assertEquals(2, clip.frames.size)
        assertEquals(0.4f, clip.frames[0].elements.first().points.first().x, 0.001f)
        assertEquals(0.5f, clip.frames[1].elements.first().points.first().x, 0.001f)
    }

    @Test
    fun `portable asset json round trips animated frames and regenerates ids`() {
        val project = buildSampleProject()
        val original = AssetPackageEngine.buildAssetFromProjectOrCells(
            project = project,
            name = "Portable Clip",
            removeBackground = true,
        )
        val payload = AssetPackageEngine.toPortableJson(original, removeBackground = true)
        val imported = AssetPackageEngine.parseImportedAssetJson(payload)
        assertNotNull(imported)
        assertNotEquals(original.id, imported!!.id)
        assertEquals("Portable Clip", imported.name)
        assertTrue(imported.isAnimated)
        assertEquals(3, imported.frames.size)
        assertEquals(16, imported.fps)
        assertTrue(imported.isTransparentBg)

        // Legacy static symbol JSON still deserializes cleanly
        val legacyJson = JSONArray().put(
            org.json.JSONObject().apply {
                put("id", "old_1")
                put("name", "Legacy")
                put("elements", JSONArray())
            }
        ).toString()
        val parsedLegacy = AnimationJsonSerializer.symbolsFromJson(legacyJson).first()
        assertFalse(parsedLegacy.isAnimated)
        assertTrue(parsedLegacy.isTransparentBg)
        assertEquals(12, parsedLegacy.fps)
    }

    @Test
    fun `lasso polygon selects shape interior and long stroke midpoint`() {
        val rect = StrokeElement(
            points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.8f, 0.8f)),
            shapeKind = ShapeKind.RECT,
            shapeFilled = true,
        )
        val longLine = StrokeElement(
            points = listOf(NormalizedPoint(0.1f, 0.5f), NormalizedPoint(0.9f, 0.5f)),
            colorArgb = 0xFF000000L,
        )
        val frame = FrameData(elements = listOf(rect, longLine))
        val smallLoopOverCenter = listOf(
            NormalizedPoint(0.45f, 0.45f),
            NormalizedPoint(0.55f, 0.45f),
            NormalizedPoint(0.55f, 0.55f),
            NormalizedPoint(0.45f, 0.55f),
        )
        val hits = CanvasRenderer.findElementsInPolygon(frame, smallLoopOverCenter)
        assertTrue(rect.id in hits)
        assertTrue(longLine.id in hits)
    }

    @Test
    fun `virtual controller serializer preserves all 12 cursor shapes and sizing settings`() {
        assertEquals(12, CursorShape.entries.size)
        for (shape in CursorShape.entries) {
            val store = VirtualControllerStore(
                universal = UniversalControllerSettings(
                    cursorShape = shape,
                    cursorSizeDp = 38f,
                    cursorStrokeWidthDp = 2.7f,
                    cursorOpacity = 0.82f,
                    cursorColorArgb = 0xFF00E5A3L,
                    useThemeColorForCursor = false,
                    showCursorCenterDot = false,
                    showCursorHalo = true,
                    showCursorToolBadge = false,
                    showCursorActiveRing = true,
                    cursorOffsetYDp = -14f,
                )
            )
            val json = VirtualControllerJsonSerializer.storeToJson(store)
            val restored = VirtualControllerJsonSerializer.storeFromJson(json)
            assertEquals(shape, restored.universal.cursorShape)
            assertEquals(38f, restored.universal.cursorSizeDp, 0.01f)
            assertEquals(2.7f, restored.universal.cursorStrokeWidthDp, 0.01f)
            assertEquals(0.82f, restored.universal.cursorOpacity, 0.01f)
            assertEquals(0xFF00E5A3L, restored.universal.cursorColorArgb)
            assertFalse(restored.universal.useThemeColorForCursor)
            assertFalse(restored.universal.showCursorCenterDot)
            assertTrue(restored.universal.showCursorHalo)
            assertFalse(restored.universal.showCursorToolBadge)
            assertTrue(restored.universal.showCursorActiveRing)
            assertEquals(-14f, restored.universal.cursorOffsetYDp, 0.01f)
        }
    }

    @Test
    fun `lasso geometrically cuts freehand stroke instead of selecting whole drawing`() {
        val longStroke = StrokeElement(
            points = listOf(
                NormalizedPoint(0.1f, 0.5f),
                NormalizedPoint(0.3f, 0.5f),
                NormalizedPoint(0.5f, 0.5f),
                NormalizedPoint(0.7f, 0.5f),
                NormalizedPoint(0.9f, 0.5f),
            ),
            colorArgb = 0xFFFF1F71L,
            groupId = "grp_body",
        )
        val frame = FrameData(elements = listOf(longStroke))
        // Lasso strictly around the middle segment [0.4..0.6]
        val midLoop = listOf(
            NormalizedPoint(0.4f, 0.35f),
            NormalizedPoint(0.6f, 0.35f),
            NormalizedPoint(0.6f, 0.65f),
            NormalizedPoint(0.4f, 0.65f),
        )
        val result = com.example.engine.LassoEngine.splitFrameByLasso(frame, midLoop)
        assertTrue(result.didSplit)
        assertEquals(1, result.selectedIds.size)
        // Left outside, right outside, and middle inside piece
        assertEquals(3, result.updatedElements.size)
        val selected = result.updatedElements.first { it.id in result.selectedIds }
        assertNull(selected.groupId)
        assertTrue(selected.points.all { it.x in 0.39f..0.61f })
        val remaining = result.updatedElements.filterNot { it.id in result.selectedIds }
        assertEquals(2, remaining.size)
        assertTrue(remaining.any { it.points.maxOf { p -> p.x } <= 0.41f })
        assertTrue(remaining.any { it.points.minOf { p -> p.x } >= 0.59f })
    }

    @Test
    fun `lasso cuts outlined and filled shapes into separate inside and outside pieces`() {
        val outlinedRect = StrokeElement(
            points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.8f, 0.8f)),
            shapeKind = ShapeKind.RECT,
            shapeFilled = false,
        )
        val rightHalfLoop = listOf(
            NormalizedPoint(0.55f, 0.1f),
            NormalizedPoint(0.95f, 0.1f),
            NormalizedPoint(0.95f, 0.9f),
            NormalizedPoint(0.55f, 0.9f),
        )
        val outRes = com.example.engine.LassoEngine.splitFrameByLasso(
            FrameData(elements = listOf(outlinedRect)),
            rightHalfLoop,
        )
        assertTrue(outRes.didSplit)
        assertTrue(outRes.selectedIds.isNotEmpty())
        assertTrue(outRes.updatedElements.size >= 2)
        assertTrue(outRes.updatedElements.filter { it.id in outRes.selectedIds }.all { el -> el.points.all { it.x >= 0.54f } })

        val filledRect = outlinedRect.copy(id = "filled_1", shapeFilled = true)
        val fillRes = com.example.engine.LassoEngine.splitFrameByLasso(
            FrameData(elements = listOf(filledRect)),
            rightHalfLoop,
        )
        assertTrue(fillRes.didSplit)
        assertTrue(fillRes.selectedIds.isNotEmpty())
        assertTrue(fillRes.updatedElements.size >= 2)
        assertTrue(fillRes.updatedElements.all { it.shapeFilled && it.shapeKind == null })

        // Interior hole cutout inside a filled shape
        val holeLoop = listOf(
            NormalizedPoint(0.4f, 0.4f),
            NormalizedPoint(0.6f, 0.4f),
            NormalizedPoint(0.6f, 0.6f),
            NormalizedPoint(0.4f, 0.6f),
        )
        val holeRes = com.example.engine.LassoEngine.splitFrameByLasso(
            FrameData(elements = listOf(filledRect)),
            holeLoop,
        )
        assertTrue(holeRes.didSplit)
        assertEquals(1, holeRes.selectedIds.size)
        assertEquals(2, holeRes.updatedElements.size)
    }

    @Test
    fun `lasso selects and computes bounds across multiple layers including hand and body`() {
        val body = StrokeElement(
            points = listOf(NormalizedPoint(0.25f, 0.3f), NormalizedPoint(0.55f, 0.8f)),
            colorArgb = 0xFF3366FFL,
            shapeKind = ShapeKind.RECT,
            shapeFilled = true,
        )
        val hand = StrokeElement(
            points = listOf(NormalizedPoint(0.58f, 0.42f), NormalizedPoint(0.75f, 0.56f)),
            colorArgb = 0xFFFFAA00L,
            shapeKind = ShapeKind.OVAL,
            shapeFilled = true,
        )
        val farProp = StrokeElement(
            points = listOf(NormalizedPoint(0.02f, 0.02f), NormalizedPoint(0.12f, 0.12f)),
            colorArgb = 0xFF22AA22L,
            shapeKind = ShapeKind.RECT,
            shapeFilled = true,
        )
        val layerBody = LayerData(name = "Body", frames = listOf(FrameData(elements = listOf(body, farProp))))
        val layerHand = LayerData(name = "Hand", frames = listOf(FrameData(elements = listOf(hand))))
        val lockedLayer = LayerData(
            name = "Locked BG",
            isLocked = true,
            frames = listOf(FrameData(elements = listOf(
                StrokeElement(
                    points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.8f, 0.8f)),
                    shapeKind = ShapeKind.RECT,
                    shapeFilled = true,
                )
            ))),
        )
        val project = ProjectData(
            title = "Character",
            frameCount = 1,
            layers = listOf(lockedLayer, layerBody, layerHand),
        )
        val loopAroundBoth = listOf(
            NormalizedPoint(0.2f, 0.25f),
            NormalizedPoint(0.8f, 0.25f),
            NormalizedPoint(0.8f, 0.85f),
            NormalizedPoint(0.2f, 0.85f),
        )
        val selected = mutableSetOf<String>()
        project.layers.forEachIndexed { idx, layer ->
            if (!layer.isVisible || layer.isLocked) return@forEachIndexed
            val res = com.example.engine.LassoEngine.splitFrameByLasso(
                frame = layer.frames[0],
                polygon = loopAroundBoth,
                overrideTransform = com.example.engine.SceneSequenceEngine.resolveHierarchyTransform(project.layers, idx, 0),
            )
            selected.addAll(res.selectedIds)
        }
        assertEquals(2, selected.size)
        assertTrue(body.id in selected)
        assertTrue(hand.id in selected)
        assertFalse(farProp.id in selected)

        val bounds = CanvasRenderer.computeProjectSelectionBounds(project, 0, selected)
        assertNotNull(bounds)
        assertTrue(bounds!!.left <= 0.26f)
        assertTrue(bounds.right >= 0.74f)
        assertTrue(bounds.top <= 0.31f)
        assertTrue(bounds.bottom >= 0.79f)
    }

    @Test
    fun `transform point round trip handles offset rotation and horizontal flip`() {
        val t = com.example.data.model.LayerTransform(
            offsetX = 0.14f,
            offsetY = -0.09f,
            scale = 1.25f,
            rotationDeg = 32f,
            scaleX = -1f,
            scaleY = 1f,
        )
        val original = NormalizedPoint(0.32f, 0.64f)
        val canvasPt = com.example.engine.LassoEngine.transformPointToCanvas(original, t)
        val restored = com.example.engine.LassoEngine.transformPointToLayerLocal(canvasPt, t)
        assertEquals(original.x, restored.x, 0.001f)
        assertEquals(original.y, restored.y, 0.001f)

        // Lasso drawn in canvas space over the flipped/rotated stroke selects it cleanly
        val localStroke = StrokeElement(
            points = listOf(NormalizedPoint(0.28f, 0.58f), NormalizedPoint(0.36f, 0.68f)),
            colorArgb = 0xFFFF1F71L,
        )
        val worldCenter = com.example.engine.LassoEngine.transformPointToCanvas(NormalizedPoint(0.32f, 0.63f), t)
        val worldLoop = listOf(
            NormalizedPoint(worldCenter.x - 0.12f, worldCenter.y - 0.12f),
            NormalizedPoint(worldCenter.x + 0.12f, worldCenter.y - 0.12f),
            NormalizedPoint(worldCenter.x + 0.12f, worldCenter.y + 0.12f),
            NormalizedPoint(worldCenter.x - 0.12f, worldCenter.y + 0.12f),
        )
        val res = com.example.engine.LassoEngine.splitFrameByLasso(
            frame = FrameData(elements = listOf(localStroke)),
            polygon = worldLoop,
            overrideTransform = t,
        )
        assertTrue(localStroke.id in res.selectedIds)
    }

    @Test
    fun `lasso splits raster fillBitmapPath element at pixel level and skips transparent space`() {
        val tempDir = java.io.File.createTempFile("lasso_test", "").apply {
            delete()
            mkdirs()
        }
        try {
            // Paint a 100x100 transparent image with a solid colored rectangle at x=[20..80), y=[20..80)
            val src = android.graphics.Bitmap.createBitmap(100, 100, android.graphics.Bitmap.Config.ARGB_8888)
            val buf = IntArray(100 * 100)
            val solid = android.graphics.Color.argb(255, 255, 40, 110)
            for (y in 20 until 80) {
                for (x in 20 until 80) {
                    buf[y * 100 + x] = solid
                }
            }
            src.setPixels(buf, 0, 100, 0, 0, 100, 100)
            val srcFile = java.io.File(tempDir, "raster_body.png")
            java.io.FileOutputStream(srcFile).use { src.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            src.recycle()

            val rasterEl = StrokeElement(
                colorArgb = 0xFFFF286EL,
                fillBitmapPath = srcFile.absolutePath,
            )
            val frame = FrameData(elements = listOf(rasterEl))

            // 1. Lassoing transparent corner selects nothing
            val emptyLoop = listOf(
                NormalizedPoint(0.01f, 0.01f),
                NormalizedPoint(0.15f, 0.01f),
                NormalizedPoint(0.15f, 0.15f),
                NormalizedPoint(0.01f, 0.15f),
            )
            val emptyRes = com.example.engine.LassoEngine.splitFrameByLasso(
                frame = frame,
                polygon = emptyLoop,
                rasterCutoutDir = tempDir,
            )
            assertFalse(emptyRes.didSplit)
            assertTrue(emptyRes.selectedIds.isEmpty())

            // 2. Lassoing right half splits into tightly cropped inside cutout + remaining outside piece
            val rightHalfLoop = listOf(
                NormalizedPoint(0.5f, 0.1f),
                NormalizedPoint(0.95f, 0.1f),
                NormalizedPoint(0.95f, 0.9f),
                NormalizedPoint(0.5f, 0.9f),
            )
            val splitRes = com.example.engine.LassoEngine.splitFrameByLasso(
                frame = frame,
                polygon = rightHalfLoop,
                rasterCutoutDir = tempDir,
            )
            assertTrue(splitRes.didSplit)
            assertEquals(1, splitRes.selectedIds.size)
            assertEquals(2, splitRes.updatedElements.size)

            val insideEl = splitRes.updatedElements.first { it.id in splitRes.selectedIds }
            val outsideEl = splitRes.updatedElements.first { it.id !in splitRes.selectedIds }
            assertNotNull(insideEl.fillBitmapPath)
            assertNotNull(outsideEl.fillBitmapPath)
            assertEquals(2, insideEl.points.size)
            assertEquals(2, outsideEl.points.size)
            assertTrue(insideEl.points.first().x >= 0.48f)
            assertTrue(outsideEl.points.last().x <= 0.52f)
            val insideBmp = android.graphics.BitmapFactory.decodeFile(insideEl.fillBitmapPath)
            val outsideBmp = android.graphics.BitmapFactory.decodeFile(outsideEl.fillBitmapPath)
            assertNotNull(insideBmp)
            assertNotNull(outsideBmp)
            assertTrue(insideBmp!!.width > 0 && insideBmp.height > 0)
            assertTrue(outsideBmp!!.width > 0 && outsideBmp.height > 0)
            insideBmp.recycle()
            outsideBmp.recycle()
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
