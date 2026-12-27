package com.example

import com.example.data.model.BrushStyle
import com.example.data.model.FrameData
import com.example.data.model.LassoSelectionOp
import com.example.data.model.LayerTransform
import com.example.data.model.NormalizedPoint
import com.example.data.model.StrokeElement
import com.example.engine.FxIsolationEngine
import com.example.engine.FxViewMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FxIsolationTest {

    @Test
    fun combineSelectedIds_handlesReplaceAddSubtract() {
        val existing = setOf("hand", "arm")
        assertEquals(setOf("head"), FxIsolationEngine.combineSelectedIds(existing, setOf("head"), LassoSelectionOp.REPLACE))
        assertEquals(setOf("hand", "arm", "head"), FxIsolationEngine.combineSelectedIds(existing, setOf("head"), LassoSelectionOp.ADD))
        assertEquals(setOf("hand"), FxIsolationEngine.combineSelectedIds(existing, setOf("arm"), LassoSelectionOp.SUBTRACT))
    }

    @Test
    fun coordinateRoundTrip_matchesWithOffsetRotationScaleAndFlip() {
        val transform = LayerTransform(
            offsetX = 0.14f,
            offsetY = -0.09f,
            scale = 1.45f,
            scaleX = -1f, // horizontally flipped
            scaleY = 0.85f,
            rotationDeg = 37f,
        )
        val original = NormalizedPoint(0.62f, 0.31f, 1f)
        val local = FxIsolationEngine.canvasNormToLayerLocal(original, transform)
        val back = FxIsolationEngine.layerLocalToCanvasNorm(local, transform)
        assertEquals(original.x, back.x, 1e-4f)
        assertEquals(original.y, back.y, 1e-4f)
    }

    @Test
    fun previewScreenRoundTrip_matchesWithZoomAndPan() {
        val pt = NormalizedPoint(0.38f, 0.72f)
        val (sx, sy) = FxIsolationEngine.canvasNormToPreviewScreen(
            normX = pt.x,
            normY = pt.y,
            viewportW = 1080f,
            viewportH = 720f,
            aspectRatio = 16f / 9f,
            zoom = 2.4f,
            panX = -140f,
            panY = 85f,
        )
        val back = FxIsolationEngine.previewScreenToCanvasNorm(
            screenX = sx,
            screenY = sy,
            viewportW = 1080f,
            viewportH = 720f,
            aspectRatio = 16f / 9f,
            zoom = 2.4f,
            panX = -140f,
            panY = 85f,
        )
        assertEquals(pt.x, back.x, 1e-4f)
        assertEquals(pt.y, back.y, 1e-4f)
    }

    @Test
    fun partitionFrameElements_keepsUnselectedStrictlyProtected() {
        val hand = StrokeElement(id = "hand", points = listOf(NormalizedPoint(0.1f, 0.1f), NormalizedPoint(0.2f, 0.2f)), brushStyle = BrushStyle.PEN)
        val torso = StrokeElement(id = "torso", points = listOf(NormalizedPoint(0.4f, 0.4f), NormalizedPoint(0.6f, 0.6f)), brushStyle = BrushStyle.PEN)
        val eraser = StrokeElement(id = "iso_e", points = listOf(NormalizedPoint(0.15f, 0.15f)), isEraser = true)
        val frame = FrameData(elements = listOf(hand, torso))

        val (unselected, selected) = FxIsolationEngine.partitionFrameElements(
            frame = frame,
            selectedIds = setOf("hand"),
            isolatedEditStrokes = listOf(eraser),
        )

        assertEquals(listOf("torso"), unselected.elements.map { it.id })
        assertEquals(listOf("hand", "iso_e"), selected.elements.map { it.id })
    }

    @Test
    fun splitAndCombineFrameSelection_addAndSubtractDisconnectedParts() {
        val leftStroke = StrokeElement(
            id = "left",
            points = listOf(NormalizedPoint(0.1f, 0.5f), NormalizedPoint(0.2f, 0.5f)),
            brushStyle = BrushStyle.PEN,
        )
        val rightStroke = StrokeElement(
            id = "right",
            points = listOf(NormalizedPoint(0.8f, 0.5f), NormalizedPoint(0.9f, 0.5f)),
            brushStyle = BrushStyle.PEN,
        )
        val frame = FrameData(elements = listOf(leftStroke, rightStroke))

        val leftBox = FxIsolationEngine.rectToPolygon(NormalizedPoint(0.05f, 0.3f), NormalizedPoint(0.3f, 0.7f))
        val rightBox = FxIsolationEngine.rectToPolygon(NormalizedPoint(0.7f, 0.3f), NormalizedPoint(0.95f, 0.7f))

        // Select left
        val r1 = FxIsolationEngine.splitAndCombineFrameSelection(frame, leftBox, emptySet(), LassoSelectionOp.REPLACE, LayerTransform(), null)
        assertEquals(setOf("left"), r1.selectedIds)

        // Add right (disconnected!)
        val r2 = FxIsolationEngine.splitAndCombineFrameSelection(frame, rightBox, r1.selectedIds, LassoSelectionOp.ADD, LayerTransform(), null)
        assertEquals(setOf("left", "right"), r2.selectedIds)

        // Subtract left -> only right remains selected
        val r3 = FxIsolationEngine.splitAndCombineFrameSelection(frame, leftBox, r2.selectedIds, LassoSelectionOp.SUBTRACT, LayerTransform(), null)
        assertEquals(setOf("right"), r3.selectedIds)
    }

    @Test
    fun splitAndCombineFrameSelection_subtractSplitsSelectedStrokeAndKeepsOutsideHalf() {
        val longBar = StrokeElement(
            id = "bar",
            points = listOf(NormalizedPoint(0.1f, 0.5f), NormalizedPoint(0.9f, 0.5f)),
            brushStyle = BrushStyle.PEN,
        )
        val frame = FrameData(elements = listOf(longBar))
        val middleCut = FxIsolationEngine.rectToPolygon(NormalizedPoint(0.4f, 0.2f), NormalizedPoint(0.6f, 0.8f))

        val res = FxIsolationEngine.splitAndCombineFrameSelection(
            frame = frame,
            polygon = middleCut,
            existingSelectedIds = setOf("bar"),
            op = LassoSelectionOp.SUBTRACT,
            overrideTransform = LayerTransform(),
            rasterCutoutDir = null,
        )
        assertTrue(res.didSplit)
        // Both outer ends stay selected while the middle cut-out chunk is deselected
        assertEquals(2, res.selectedIds.size)
        assertEquals(3, res.updatedElements.size)
        val deselected = res.updatedElements.filter { it.id !in res.selectedIds }
        assertEquals(1, deselected.size)
        // Verify deselected chunk sits in the middle [0.4..0.6]
        val midXs = deselected.first().points.map { it.x }
        assertTrue(midXs.all { it in 0.39f..0.61f })
    }

    @Test
    fun multiPolygonMask_coversDisconnectedRegionsOnly() {
        val p1 = FxIsolationEngine.rectToPolygon(NormalizedPoint(0.05f, 0.05f), NormalizedPoint(0.25f, 0.25f))
        val p2 = FxIsolationEngine.rectToPolygon(NormalizedPoint(0.75f, 0.75f), NormalizedPoint(0.95f, 0.95f))
        val mask = FxIsolationEngine.rasterizePolygonsMask(100, 100, listOf(p1, p2))

        assertEquals(255, mask[15 * 100 + 15]) // inside p1
        assertEquals(255, mask[85 * 100 + 85]) // inside p2
        assertEquals(0, mask[50 * 100 + 50])   // outside both
    }

    @Test
    fun translateSelection_movesSelectedOnlyAndLeavesUnselectedExact() {
        val hand = StrokeElement(id = "hand", points = listOf(NormalizedPoint(0.2f, 0.2f)), brushStyle = BrushStyle.PEN)
        val body = StrokeElement(id = "body", points = listOf(NormalizedPoint(0.5f, 0.5f)), brushStyle = BrushStyle.PEN)
        val frame = FrameData(elements = listOf(hand, body))

        val moved = FxIsolationEngine.translateSelection(
            frame = frame,
            selectedIds = setOf("hand"),
            dxCanvas = 0.1f,
            dyCanvas = -0.05f,
            layerTransform = LayerTransform(scale = 2f),
        )
        val mHand = moved.elements.first { it.id == "hand" }.points.first()
        val mBody = moved.elements.first { it.id == "body" }.points.first()
        // At 2x scale, 0.1 canvas delta = 0.05 layer-local delta
        assertEquals(0.25f, mHand.x, 1e-4f)
        assertEquals(0.175f, mHand.y, 1e-4f)
        assertEquals(0.5f, mBody.x, 1e-6f)
        assertEquals(0.5f, mBody.y, 1e-6f)
    }

    @Test
    fun onionOpacityAndViewModes_areCompleteAndClamped() {
        assertEquals(0f, FxIsolationEngine.clampOnionOpacity(-0.4f), 1e-6f)
        assertEquals(0.95f, FxIsolationEngine.clampOnionOpacity(1.5f), 1e-6f)
        assertEquals(0.35f, FxIsolationEngine.clampOnionOpacity(0.35f), 1e-6f)
        assertFalse(FxViewMode.entries.isEmpty())
        assertEquals(3, FxViewMode.entries.size)
    }

    @Test
    fun invertSelectedIds_excludesSelectedHiddenLockedAndErasers() {
        val frame = FrameData(
            elements = listOf(
                StrokeElement(id = "sel", points = listOf(NormalizedPoint(0.1f, 0.1f))),
                StrokeElement(id = "keep", points = listOf(NormalizedPoint(0.2f, 0.2f))),
                StrokeElement(id = "hidden", points = listOf(NormalizedPoint(0.3f, 0.3f)), isHidden = true),
                StrokeElement(id = "locked", points = listOf(NormalizedPoint(0.4f, 0.4f)), isLocked = true),
                StrokeElement(id = "eraser", points = listOf(NormalizedPoint(0.5f, 0.5f)), isEraser = true),
            )
        )
        val inverted = FxIsolationEngine.invertSelectedIds(frame, setOf("sel"))
        assertEquals(setOf("keep"), inverted)
    }

    @Test
    fun refineMaskAlpha_expandContractFeatherAndInvertBehaveAccurately() {
        val w = 21
        val h = 21
        val base = IntArray(w * h)
        // Filled 5x5 square centered at (10,10)
        for (y in 8..12) {
            for (x in 8..12) {
                base[y * w + x] = 255
            }
        }
        val origCount = base.count { it > 0 }

        val expanded = FxIsolationEngine.refineMaskAlpha(base, w, h, expandPx = 2, featherPx = 0, invert = false)
        val expCount = expanded.count { it > 0 }
        assertTrue("Expected expanded mask ($expCount) > original ($origCount)", expCount > origCount)
        assertEquals(255, expanded[6 * w + 6]) // (8-2, 8-2)

        val contracted = FxIsolationEngine.refineMaskAlpha(base, w, h, expandPx = -1, featherPx = 0, invert = false)
        val conCount = contracted.count { it > 0 }
        assertTrue("Expected contracted mask ($conCount) < original ($origCount)", conCount < origCount)
        assertEquals(0, contracted[8 * w + 8])
        assertEquals(255, contracted[10 * w + 10])

        val feathered = FxIsolationEngine.refineMaskAlpha(base, w, h, expandPx = 0, featherPx = 2, invert = false)
        assertTrue("Expected soft intermediate alpha values in feathered mask", feathered.any { it in 1..254 })

        val inverted = FxIsolationEngine.refineMaskAlpha(base, w, h, expandPx = 0, featherPx = 0, invert = true)
        assertEquals(0, inverted[10 * w + 10])
        assertEquals(255, inverted[0])
    }

    @Test
    fun computeHistogramFromPixels_ignoresTransparentAndDetectsClipping() {
        val transparentOnly = IntArray(10) { 0x00FF0000 }
        assertFalse(FxIsolationEngine.computeHistogramFromPixels(transparentOnly).hasPixels)

        // 1 transparent + 2 opaque black (shadow clip) + 2 opaque white (highlight clip)
        val mixed = intArrayOf(
            0x0000FF00,          // transparent -> ignored
            0xFF000000.toInt(),  // black -> shadow clip
            0xFF000000.toInt(),  // black -> shadow clip
            0xFFFFFFFF.toInt(),  // white -> highlight clip
            0xFFFFFFFF.toInt(),  // white -> highlight clip
        )
        val hist = FxIsolationEngine.computeHistogramFromPixels(mixed, binCount = 64)
        assertTrue(hist.hasPixels)
        assertEquals(50f, hist.shadowClipPct, 0.1f)
        assertEquals(50f, hist.highlightClipPct, 0.1f)
        assertEquals(1f, hist.luma.first(), 1e-4f)
        assertEquals(1f, hist.luma.last(), 1e-4f)
        assertTrue(hist.r.all { it in 0f..1f })
        assertTrue(hist.g.all { it in 0f..1f })
        assertTrue(hist.b.all { it in 0f..1f })
    }

    @Test
    fun trackerTagHelpers_detectFindCountResolveAndUpsertRules() {
        val hair1 = StrokeElement(id = "h1", points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.4f, 0.2f)), trackerTagId = "tag_hair")
        val hair2 = StrokeElement(id = "h2", points = listOf(NormalizedPoint(0.3f, 0.3f)), trackerTagId = "tag_hair")
        val jacket = StrokeElement(id = "j1", points = listOf(NormalizedPoint(0.5f, 0.6f)), trackerTagId = "tag_jacket")
        val hiddenHair = StrokeElement(id = "h3", points = listOf(NormalizedPoint(0.25f, 0.25f)), trackerTagId = "tag_hair", isHidden = true)
        val lockedHair = StrokeElement(id = "h4", points = listOf(NormalizedPoint(0.25f, 0.25f)), trackerTagId = "tag_hair", isLocked = true)
        val frame0 = FrameData(elements = listOf(hair1, hair2, jacket, hiddenHair, lockedHair))
        val frame1 = FrameData(elements = listOf(jacket))
        val frame2 = FrameData(elements = listOf(hair1))

        assertEquals("tag_hair", FxIsolationEngine.detectCommonTrackerTagId(frame0, setOf("h1", "j1")))
        assertEquals(null, FxIsolationEngine.detectCommonTrackerTagId(frame0, emptySet()))
        assertEquals(setOf("h1", "h2"), FxIsolationEngine.findElementsByTag(frame0, "tag_hair"))
        assertEquals(emptySet<String>(), FxIsolationEngine.findElementsByTag(frame0, ""))

        val layer = com.example.data.model.LayerData(
            name = "Char",
            frames = listOf(frame0, frame1, frame2),
        )
        assertEquals(2, FxIsolationEngine.countTaggedFramesInRange(listOf(layer), "tag_hair", 0..2))
        assertEquals(1, FxIsolationEngine.countTaggedFramesInRange(listOf(layer), "tag_hair", 1..2))
        assertEquals(2, FxIsolationEngine.countTaggedFramesInRange(listOf(layer), "tag_jacket", 0..2))

        val fxGlow = com.example.data.model.LayerEffectConfig(brightness = 0.25f, contrast = 1.2f)
        val updatedRules = FxIsolationEngine.upsertTagEffectRules(
            existing = emptyList(),
            tagId = "tag_hair",
            frameIndices = listOf(0, 2),
            effects = fxGlow,
        )
        assertEquals(2, updatedRules.size)
        val withRules = layer.copy(tagEffectRules = updatedRules)
        assertEquals(fxGlow, FxIsolationEngine.resolveTagEffectAtFrame(withRules, "tag_hair", 0))
        assertEquals(null, FxIsolationEngine.resolveTagEffectAtFrame(withRules, "tag_hair", 1))
        assertEquals(fxGlow, FxIsolationEngine.resolveTagEffectAtFrame(withRules, "tag_hair", 2))

        // Clearing with default (no-op) effects removes matching frame entries only
        val cleared = FxIsolationEngine.upsertTagEffectRules(
            existing = updatedRules,
            tagId = "tag_hair",
            frameIndices = listOf(0),
            effects = com.example.data.model.LayerEffectConfig(),
        )
        assertEquals(1, cleared.size)
        assertEquals(2, cleared.first().frameIndex)
    }

    @Test
    fun lassoSplit_preservesTrackerTagIdOnBothInsideAndOutsidePieces() {
        val longHair = StrokeElement(
            id = "long_hair",
            points = listOf(NormalizedPoint(0.1f, 0.5f), NormalizedPoint(0.9f, 0.5f)),
            brushStyle = BrushStyle.PEN,
            trackerTagId = "tag_hair",
        )
        val frame = FrameData(elements = listOf(longHair))
        val cutPoly = FxIsolationEngine.rectToPolygon(NormalizedPoint(0.4f, 0.2f), NormalizedPoint(0.6f, 0.8f))
        val split = com.example.engine.LassoEngine.splitFrameByLasso(
            frame = frame,
            polygon = cutPoly,
            overrideTransform = LayerTransform(),
            rasterCutoutDir = null,
        )
        assertTrue(split.didSplit)
        assertTrue(split.updatedElements.size >= 2)
        assertTrue(split.updatedElements.all { it.trackerTagId == "tag_hair" })
    }
}
