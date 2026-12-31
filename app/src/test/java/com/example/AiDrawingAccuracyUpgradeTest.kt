package com.example

import android.graphics.Bitmap
import android.graphics.Color
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.AiStudioInspector
import com.example.ai.artist.ArtistElementSpec
import com.example.ai.artist.ArtistPoint
import com.example.ai.artist.FirebaseAiArtistProvider
import com.example.data.model.FrameData
import com.example.data.model.GradientStyle
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.engine.CanvasRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.hypot

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AiDrawingAccuracyUpgradeTest {

    @Test
    fun catmullRomSmooth_closedWrapsSeamSmoothlyAndOpenPreservesEndpoints() {
        val square = listOf(
            NormalizedPoint(0.30f, 0.30f, 0.4f),
            NormalizedPoint(0.70f, 0.30f, 0.8f),
            NormalizedPoint(0.70f, 0.70f, 1.0f),
            NormalizedPoint(0.30f, 0.70f, 0.6f),
        )
        val closed = AiArtistNativeToolExecutor.catmullRomSmooth(square, subdivisions = 4, closed = true)
        assertEquals("Closed 4-pt path with 4 subdivisions yields 16 smooth vertices", 16, closed.size)
        // Closing segment points (indices 12..15) must smoothly traverse back from (0.30, 0.70) to (0.30, 0.30)
        // and curve outward slightly left of x=0.30 like the other 3 edges instead of a flat straight seam.
        val closingMid = closed[14]
        assertTrue("Closing edge should curve outward smoothly (x=${closingMid.x})", closingMid.x < 0.295f)
        assertTrue("Closing edge midpoint y should be near 0.5 (y=${closingMid.y})", abs(closingMid.y - 0.50f) < 0.05f)

        val open = AiArtistNativeToolExecutor.catmullRomSmooth(square, subdivisions = 4, closed = false)
        assertEquals("Open 4-pt path with 4 subdivisions yields 13 vertices", 13, open.size)
        assertEquals(square.first().x, open.first().x, 1e-4f)
        assertEquals(square.first().y, open.first().y, 1e-4f)
        assertEquals(square.last().x, open.last().x, 1e-4f)
        assertEquals(square.last().y, open.last().y, 1e-4f)
    }

    @Test
    fun parseHexColor_supportsShorthand3And4And6And8Digits() {
        assertEquals(0xFFFFFFFFL, AiArtistNativeToolExecutor.parseHexColor("#FFF"))
        assertEquals(0xFF11AAFFL, AiArtistNativeToolExecutor.parseHexColor("#1AF"))
        assertEquals(0x88FF4400L, AiArtistNativeToolExecutor.parseHexColor("#8F40"))
        assertEquals(0xFF2B2547L, AiArtistNativeToolExecutor.parseHexColor("#2B2547"))
        assertEquals(0xAA2B2547L, AiArtistNativeToolExecutor.parseHexColor("#AA2B2547"))
    }

    @Test
    fun toNativeStrokeElement_resolvesColorsAutoClosesFillAllowsFineWidthAndEdgeToEdge() {
        val spec = ArtistElementSpec(
            shape = "PATH",
            colorHex = "white",
            fillHex = "#F48",
            gradientEndHex = "gold",
            filled = false, // intentionally omitted — fillHex on 3+ pt path should auto-close & fill
            isClosedPath = false,
            smoothCurve = true,
            strokeWidth = 0.0015f,
            points = listOf(
                ArtistPoint(0.0f, 0.2f, 0.5f),
                ArtistPoint(0.5f, 0.0f, 0.9f),
                ArtistPoint(1.0f, 0.25f, 0.7f),
                ArtistPoint(0.6f, 0.8f, 0.6f),
            ),
        )
        val el = AiArtistNativeToolExecutor.toNativeStrokeElement(spec)
        assertNotNull(el)
        el!!
        assertEquals(0xFFFFFFFFL, el.colorArgb)
        assertEquals(0xFFFF4488L, el.fillColorArgb)
        assertEquals(0xFFFFE047L, el.gradientEndColorArgb)
        assertEquals(GradientStyle.LINEAR, el.gradientStyle)
        assertTrue("Path with fillHex should auto-fill", el.shapeFilled)
        assertTrue("Path with fillHex and >=3 pts should auto-close", el.isClosedPath)
        assertEquals("Fine anime stroke width 0.0015f should be preserved", 0.0015f, el.strokeWidthNorm, 1e-5f)
        assertTrue("Edge-to-edge x=0.0 must not be forced inward to 0.01", el.points.any { it.x <= 0.001f })
        assertTrue("Edge-to-edge y=0.0 must not be forced inward to 0.01", el.points.any { it.y <= 0.001f })
        assertTrue("Edge-to-edge x=1.0 must not be forced inward to 0.99", el.points.any { it.x >= 0.999f })
    }

    @Test
    fun detectCoordinateScale_mapsPixelCoordsIndependentlyPerAxisOn16By9() {
        val scale = AiArtistNativeToolExecutor.detectCoordinateScale(
            points = listOf(ArtistPoint(0f, 0f), ArtistPoint(1280f, 720f)),
            canvasWidth = 1280,
            canvasHeight = 720,
        )
        assertEquals(1.0f, 1280f * scale.first, 1e-4f)
        assertEquals(1.0f, 720f * scale.second, 1e-4f)
    }

    @Test
    fun parseStepJson_defaultsOmittedStrokeWidthToCrispAnimeWeight() {
        val raw = """
            {
              "observation": "Blank canvas",
              "critique": "Need fine ink lines",
              "tools": [
                {
                  "tool": "DRAW_ELEMENTS",
                  "layerName": "Ink",
                  "elements": [
                    {
                      "shape": "PATH",
                      "colorHex": "#1E1B2E",
                      "points": [{"x": 0.2, "y": 0.3}, {"x": 0.5, "y": 0.4}, {"x": 0.7, "y": 0.6}]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val parsed = FirebaseAiArtistProvider.parseStepJson(raw, "test-model")
        val width = parsed.toolCalls.single().elements.single().strokeWidth
        assertEquals(0.005f, width, 1e-4f)
    }

    @Test
    fun visionCoordinateRuler_returnsNewBitmapLeavesSourceCleanAndDrawsTicks() {
        val clean = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
        clean.eraseColor(Color.rgb(235, 240, 248))
        val stamped = AiStudioInspector.drawVisionCoordinateRuler(clean)
        try {
            assertNotSame(clean, stamped)
            assertEquals(clean.width, stamped.width)
            assertEquals(clean.height, stamped.height)

            // Source bitmap must remain completely untouched
            var cleanCenterChanged = false
            for (x in 0 until clean.width step 16) {
                if (clean.getPixel(x, 180) != Color.rgb(235, 240, 248)) {
                    cleanCenterChanged = true
                    break
                }
            }
            assertFalse("Original source bitmap must never be mutated by ruler overlay", cleanCenterChanged)

            // Stamped bitmap must differ along ruler grid/tick lines
            val changeRatio = AiStudioInspector.computeChangeRatio(clean, stamped, grid = 40)
            assertTrue("Ruler overlay should be subtly visible (changeRatio=$changeRatio)", changeRatio > 0.01f && changeRatio < 0.35f)
            // Top tick around x=0.2 (128px) should have drawn dark badge/label pixels
            var topTickDarkPixels = 0
            for (y in 0..24) {
                for (x in 112..144) {
                    val p = stamped.getPixel(x, y)
                    if (Color.red(p) < 160) topTickDarkPixels++
                }
            }
            assertTrue("Expected crisp '0.2' top ruler badge pixels, found $topTickDarkPixels", topTickDarkPixels > 20)
        } finally {
            stamped.recycle()
            clean.recycle()
        }
    }

    @Test
    fun nativeSkiaRender_layeredAnimePortraitIsFullBleedSmoothAndHighContrast() {
        val bgSky = AiArtistNativeToolExecutor.toNativeStrokeElement(
            ArtistElementSpec(
                shape = "RECT",
                colorHex = "#3A5BA0",
                fillHex = "#3A5BA0",
                gradientEndHex = "#F4A261",
                gradientStyle = "LINEAR",
                filled = true,
                strokeWidth = 0.002f,
                points = listOf(ArtistPoint(0.0f, 0.0f), ArtistPoint(1.0f, 1.0f)),
            ),
            canvasWidth = 1280,
            canvasHeight = 720,
        )!!
        val face = AiArtistNativeToolExecutor.toNativeStrokeElement(
            ArtistElementSpec(
                shape = "PATH",
                label = "head",
                colorHex = "#3B2828",
                fillHex = "#FFE5D0",
                gradientEndHex = "#F6C8AD",
                gradientStyle = "LINEAR",
                brushStyle = "G_PEN",
                tapered = true,
                strokeWidth = 0.005f,
                points = listOf(
                    ArtistPoint(0.41f, 0.25f, 0.6f),
                    ArtistPoint(0.50f, 0.20f, 0.85f),
                    ArtistPoint(0.59f, 0.25f, 0.7f),
                    ArtistPoint(0.60f, 0.44f, 0.9f),
                    ArtistPoint(0.50f, 0.59f, 1.0f),
                    ArtistPoint(0.40f, 0.44f, 0.8f),
                ),
            ),
            canvasWidth = 1280,
            canvasHeight = 720,
        )!!
        val hair = AiArtistNativeToolExecutor.toNativeStrokeElement(
            ArtistElementSpec(
                shape = "PATH",
                label = "hair_back",
                colorHex = "#1E1B2E",
                fillHex = "#3E4C8A",
                gradientEndHex = "#1E2547",
                gradientStyle = "LINEAR",
                brushStyle = "G_PEN",
                tapered = true,
                strokeWidth = 0.0055f,
                points = listOf(
                    ArtistPoint(0.36f, 0.28f, 0.6f),
                    ArtistPoint(0.44f, 0.13f, 0.9f),
                    ArtistPoint(0.56f, 0.14f, 0.95f),
                    ArtistPoint(0.64f, 0.30f, 0.8f),
                    ArtistPoint(0.58f, 0.33f, 0.55f),
                    ArtistPoint(0.50f, 0.25f, 0.7f),
                    ArtistPoint(0.42f, 0.33f, 0.55f),
                ),
            ),
            canvasWidth = 1280,
            canvasHeight = 720,
        )!!
        val leftEye = AiArtistNativeToolExecutor.toNativeStrokeElement(
            ArtistElementSpec(
                shape = "OVAL",
                label = "left_eye",
                colorHex = "#1E1B2E",
                fillHex = "#2A6F97",
                gradientEndHex = "#90E0EF",
                gradientStyle = "RADIAL",
                filled = true,
                strokeWidth = 0.002f,
                points = listOf(ArtistPoint(0.435f, 0.38f), ArtistPoint(0.472f, 0.445f)),
            ),
            canvasWidth = 1280,
            canvasHeight = 720,
        )!!
        val catchlight = AiArtistNativeToolExecutor.toNativeStrokeElement(
            ArtistElementSpec(
                shape = "OVAL",
                label = "left_catchlight",
                colorHex = "white",
                fillHex = "#FFF",
                filled = true,
                strokeWidth = 0.0012f,
                points = listOf(ArtistPoint(0.445f, 0.392f), ArtistPoint(0.456f, 0.408f)),
            ),
            canvasWidth = 1280,
            canvasHeight = 720,
        )!!

        val project = ProjectData(
            title = "Anime Accuracy Test",
            aspectRatio = 16f / 9f,
            frameCount = 1,
            layers = listOf(
                LayerData(name = "Background", frames = listOf(FrameData(elements = listOf(bgSky)))),
                LayerData(name = "Character", frames = listOf(FrameData(elements = listOf(face, hair, leftEye, catchlight)))),
            ),
        )
        val bmp = CanvasRenderer.renderProjectFrameToBitmap(
            project = project,
            frameIndex = 0,
            width = 640,
            height = 360,
            includeOnionSkin = false,
            includeGrid = false,
        )
        try {
            // Corners must be filled edge-to-edge by gradient sky (not white border)
            val topLeft = bmp.getPixel(2, 2)
            val bottomRight = bmp.getPixel(637, 357)
            assertTrue("Top-left sky should be cool blue, got $topLeft", Color.blue(topLeft) > Color.red(topLeft))
            assertTrue("Bottom-right sky should be warm orange, got $bottomRight", Color.red(bottomRight) > Color.blue(bottomRight))

            // Face center should show warm skin tone
            val cheek = bmp.getPixel(320, 175)
            assertTrue("Center face pixel should be warm skin tone, got R=${Color.red(cheek)} G=${Color.green(cheek)} B=${Color.blue(cheek)}",
                Color.red(cheek) > 210 && Color.green(cheek) > 170 && Color.blue(cheek) < 220)

            // Hair crown should show deep indigo fill
            val crown = bmp.getPixel(320, 72)
            assertTrue("Crown hair pixel should be darker indigo than skin, got R=${Color.red(crown)} B=${Color.blue(crown)}",
                Color.blue(crown) > Color.red(crown) && Color.red(crown) < 120)

            // Verify no AI ruler badge leaked into normal canvas render
            val topTickSample = bmp.getPixel(128, 8)
            assertTrue("Normal canvas render must not contain AI ruler badge pixels",
                hypot((Color.red(topTickSample) - Color.red(topLeft)).toDouble(),
                    (Color.blue(topTickSample) - Color.blue(topLeft)).toDouble()) < 25.0)
        } finally {
            bmp.recycle()
        }
    }

    @Test
    fun defectDetector_reportsExactNormalizedBoundsAndLimbGapVector() {
        val torso = AiArtistNativeToolExecutor.toNativeStrokeElement(
            ArtistElementSpec(
                shape = "RECT",
                partId = "torso",
                label = "hero_torso",
                colorHex = "#1E1B2E",
                fillHex = "#3E4C8A",
                filled = true,
                points = listOf(ArtistPoint(0.40f, 0.35f), ArtistPoint(0.60f, 0.65f)),
            ),
        )!!
        val floatingArm = AiArtistNativeToolExecutor.toNativeStrokeElement(
            ArtistElementSpec(
                shape = "PATH",
                partId = "arm_right",
                label = "hero_arm_right",
                colorHex = "#1E1B2E",
                isClosedPath = true,
                filled = false,
                smoothCurve = false,
                points = listOf(
                    ArtistPoint(0.75f, 0.38f),
                    ArtistPoint(0.90f, 0.38f),
                    ArtistPoint(0.90f, 0.52f),
                    ArtistPoint(0.75f, 0.52f),
                ),
            ),
        )!!
        val guide = AiArtistNativeToolExecutor.toNativeStrokeElement(
            ArtistElementSpec(
                shape = "LINE",
                partId = "construction_axis",
                label = "guide_center",
                colorHex = "#38BDF8",
                points = listOf(ArtistPoint(0.50f, 0.15f), ArtistPoint(0.50f, 0.85f)),
            ),
        )!!
        val project = ProjectData(
            title = "Defect Bounds Test",
            aspectRatio = 1f,
            frameCount = 1,
            layers = listOf(
                LayerData(name = "Hero", frames = listOf(FrameData(elements = listOf(torso, floatingArm, guide)))),
            ),
        )
        val critique = com.example.ai.artist.AiArtistDefectDetector.critiqueFrame(project, 0)
        val limbIssue = critique.issues.firstOrNull { it.component == "arm_right" }
        assertNotNull("Expected floating arm defect", limbIssue)
        assertNotNull("Floating arm defect must carry exact bounds", limbIssue!!.bounds)
        assertTrue("Suggested correction should include negative dx toward torso", limbIssue.suggestedCorrection.contains("dx=-"))
        assertTrue("Formatted bounds should include 0.75..0.90", limbIssue.formattedBounds().contains("0.75..0.90"))

        val unfilledIssue = critique.issues.firstOrNull { it.component == "hero_arm_right" }
        assertNotNull("Expected unfilled closed contour defect", unfilledIssue)
        assertNotNull(unfilledIssue!!.bounds)
        assertTrue("Unfilled contour suggestion should give FLOOD_FILL center", unfilledIssue.suggestedCorrection.contains("FLOOD_FILL"))

        val guideIssue = critique.issues.firstOrNull { it.component == "guide_center" }
        assertNotNull("Expected visible construction guide defect", guideIssue)
        assertNotNull(guideIssue!!.bounds)
    }

    @Test
    fun proportionGuide_drawsSymmetryAxisAndRightEdgeHeadTicksWithoutMutatingSource() {
        val clean = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
        clean.eraseColor(Color.rgb(28, 34, 52))
        val stamped = AiStudioInspector.drawVisionCoordinateRuler(
            source = clean,
            showProportionGuide = true,
            headUnits = 6.5f,
        )
        try {
            // Check right-edge amber head-ratio tick badges (e.g. near 0H at y=0.12*360=43)
            var warmBadgePixels = 0
            for (y in 34..54) {
                for (x in 600..638) {
                    val p = stamped.getPixel(x, y)
                    if (Color.red(p) > 140 && Color.green(p) > 130 && Color.blue(p) < 120) {
                        warmBadgePixels++
                    }
                }
            }
            assertTrue("Expected right-edge amber 0H proportion marker pixels, got $warmBadgePixels", warmBadgePixels > 8)

            // Check cyan dashed centerline along x=320
            var cyanPixels = 0
            for (y in 40..320) {
                val p = stamped.getPixel(320, y)
                if (Color.blue(p) > Color.red(p) + 25) cyanPixels++
            }
            assertTrue("Expected cyan symmetry centerline pixels at x=0.50, got $cyanPixels", cyanPixels > 25)
            assertEquals("Source bitmap must remain untouched", Color.rgb(28, 34, 52), clean.getPixel(320, 180))
        } finally {
            stamped.recycle()
            clean.recycle()
        }
    }

    @Test
    fun qualityPolicy_infersProportionRatioAndNonBlockingCelPolishHints() {
        val proj = ProjectData(title = "Knight Portrait", frameCount = 1, layers = emptyList())
        assertEquals(7.5f, com.example.ai.artist.AiArtistQualityPolicy.inferCharacterProportionRatio(proj, "Character Construction", "draw anime knight")!!, 1e-4f)
        assertEquals(null, com.example.ai.artist.AiArtistQualityPolicy.inferCharacterProportionRatio(proj, "Sunset Background", "paint sky backdrop"))

        val flatCall = com.example.ai.artist.ArtistNativeToolCall(
            tool = com.example.ai.artist.ArtistNativeToolKind.DRAW_ELEMENTS,
            layerName = "Hero",
            elements = List(4) { i ->
                ArtistElementSpec(
                    shape = "OVAL",
                    colorHex = "#000000",
                    fillHex = "#F5D0C5",
                    filled = true,
                    partId = "part_$i",
                    points = listOf(ArtistPoint(0.4f, 0.3f), ArtistPoint(0.6f, 0.5f)),
                )
            },
        )
        val hints = com.example.ai.artist.AiArtistQualityPolicy.buildCelPolishHints(listOf(flatCall))
        assertTrue("Expected gradient cel-shade polish hint, got $hints", hints.any { it.contains("ADD_CEL_SHADE") })
        assertTrue("Expected tinted-ink polish hint for pure #000000 ink, got $hints", hints.any { it.contains("#000000") })
    }

    @Test
    fun parseStepJson_acceptsPointArraysAndCommonAliases() {
        val raw = """
            {
              "observation": "Drawing knight hair",
              "tools": [
                {
                  "tool": "DRAW_ELEMENTS",
                  "layerName": "Character",
                  "elements": [
                    {
                      "id": "front_bangs",
                      "type": "PATH",
                      "color": "#1E1B2E",
                      "fillHex": "#3E4C8A",
                      "closedPath": true,
                      "points": [[0.4, 0.2, 0.5], [0.5, 0.14], [0.6, 0.22, 0.9]]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val parsed = FirebaseAiArtistProvider.parseStepJson(raw, "live-alias-test")
        val el = parsed.toolCalls.single().elements.single()
        assertEquals("front_bangs", el.label)
        assertEquals("PATH", el.shape)
        assertEquals("#1E1B2E", el.colorHex)
        assertTrue(el.isClosedPath)
        assertEquals(3, el.points.size)
        assertEquals(0.4f, el.points[0].x, 1e-4f)
        assertEquals(0.5f, el.points[0].pressure, 1e-4f)
        assertEquals(1.0f, el.points[1].pressure, 1e-4f)
        assertEquals(0.9f, el.points[2].pressure, 1e-4f)
    }

    @Test
    fun toNativeStrokeElement_keepsFullBleedBackdropQuadSharp() {
        val spec = ArtistElementSpec(
            shape = "PATH",
            fillHex = "#3A5BA0",
            gradientEndHex = "#1E2547",
            gradientStyle = "LINEAR",
            filled = true,
            isClosedPath = true,
            smoothCurve = true, // model often leaves smoothCurve=true on sky quads
            points = listOf(
                ArtistPoint(0.0f, 0.0f),
                ArtistPoint(1.0f, 0.0f),
                ArtistPoint(1.0f, 1.0f),
                ArtistPoint(0.0f, 1.0f),
            ),
        )
        val el = AiArtistNativeToolExecutor.toNativeStrokeElement(spec)!!
        assertEquals("Full-bleed backdrop quad must keep 4 sharp corner vertices", 4, el.points.size)
        assertTrue(el.shapeFilled)
        assertTrue(el.isClosedPath)
    }
}
