package com.example

import com.example.ai.artist.AiArtistDefectDetector
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.AiArtistQualityPolicy
import com.example.ai.artist.AiArtistSystemPrompts
import com.example.ai.artist.ArtistElementSpec
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistPoint
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.FirebaseAiArtistProvider
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiDrawingAccuracyFixTest {

    @Test
    fun multiPointRect_preservesTrueBoundingBoxInsteadOfCollapsingToLine() {
        val spec = ArtistElementSpec(
            shape = "RECT",
            colorHex = "#2A1E17",
            fillHex = "#8B5A2B",
            points = listOf(
                ArtistPoint(0.10f, 0.71f), // TL
                ArtistPoint(0.90f, 0.71f), // TR
                ArtistPoint(0.90f, 0.79f), // BR
                ArtistPoint(0.10f, 0.79f), // BL
            ),
        )
        val el = requireNotNull(AiArtistNativeToolExecutor.toNativeStrokeElement(spec))
        assertEquals(ShapeKind.RECT, el.shapeKind)
        assertTrue("RECT with explicit fillHex must mark shapeFilled=true", el.shapeFilled)
        assertEquals(2, el.points.size)
        assertEquals(0.10f, el.points[0].x, 1e-4f)
        assertEquals(0.71f, el.points[0].y, 1e-4f)
        assertEquals(0.90f, el.points[1].x, 1e-4f)
        assertEquals(0.79f, el.points[1].y, 1e-4f)
    }

    @Test
    fun multiPointTriangleAndOval_preserveFullBounds() {
        val tri = requireNotNull(
            AiArtistNativeToolExecutor.toNativeStrokeElement(
                ArtistElementSpec(
                    shape = "TRIANGLE",
                    fillHex = "#D946EF",
                    points = listOf(
                        ArtistPoint(0.50f, 0.20f),
                        ArtistPoint(0.80f, 0.70f),
                        ArtistPoint(0.20f, 0.70f),
                    ),
                ),
            ),
        )
        assertEquals(ShapeKind.TRIANGLE, tri.shapeKind)
        assertEquals(0.20f, tri.points[0].x, 1e-4f)
        assertEquals(0.20f, tri.points[0].y, 1e-4f)
        assertEquals(0.80f, tri.points[1].x, 1e-4f)
        assertEquals(0.70f, tri.points[1].y, 1e-4f)

        val oval = requireNotNull(
            AiArtistNativeToolExecutor.toNativeStrokeElement(
                ArtistElementSpec(
                    shape = "OVAL",
                    fillHex = "#38BDF8",
                    points = listOf(
                        ArtistPoint(0.50f, 0.30f),
                        ArtistPoint(0.70f, 0.50f),
                        ArtistPoint(0.50f, 0.70f),
                        ArtistPoint(0.30f, 0.50f),
                    ),
                ),
            ),
        )
        assertEquals(ShapeKind.OVAL, oval.shapeKind)
        assertEquals(0.30f, oval.points[0].x, 1e-4f)
        assertEquals(0.30f, oval.points[0].y, 1e-4f)
        assertEquals(0.70f, oval.points[1].x, 1e-4f)
        assertEquals(0.70f, oval.points[1].y, 1e-4f)
    }

    @Test
    fun shapeAliases_mapCircleSquarePolygonAndCurveCorrectly() {
        val circle = requireNotNull(
            AiArtistNativeToolExecutor.toNativeStrokeElement(
                ArtistElementSpec(
                    shape = "CIRCLE",
                    fillHex = "#EF4444",
                    centerX = 0.5f,
                    centerY = 0.5f,
                    radius = 0.12f,
                ),
                canvasWidth = 1600,
                canvasHeight = 900,
            ),
        )
        assertEquals(ShapeKind.OVAL, circle.shapeKind)
        assertTrue(circle.shapeFilled)
        val normDx = circle.points[1].x - circle.points[0].x
        val normDy = circle.points[1].y - circle.points[0].y
        // In pixel space on 16:9 canvas, rx*1600 should match ry*900 closely!
        assertEquals(normDx * 1600f, normDy * 900f, 2f)

        val square = requireNotNull(
            AiArtistNativeToolExecutor.toNativeStrokeElement(
                ArtistElementSpec(
                    shape = "SQUARE",
                    fillHex = "#10B981",
                    points = listOf(ArtistPoint(0.2f, 0.2f), ArtistPoint(0.4f, 0.4f)),
                ),
            ),
        )
        assertEquals(ShapeKind.RECT, square.shapeKind)
        assertTrue(square.shapeFilled)

        val quad = requireNotNull(
            AiArtistNativeToolExecutor.toNativeStrokeElement(
                ArtistElementSpec(
                    shape = "QUAD",
                    fillHex = "#8B5A2B",
                    smoothCurve = true, // QUAD alias must still preserve crisp corners
                    points = listOf(
                        ArtistPoint(0.20f, 0.65f),
                        ArtistPoint(0.80f, 0.65f),
                        ArtistPoint(0.90f, 0.78f),
                        ArtistPoint(0.10f, 0.78f),
                    ),
                ),
            ),
        )
        assertEquals(4, quad.points.size)
        assertTrue(quad.isClosedPath)
        assertTrue(quad.shapeFilled)

        val arc = requireNotNull(
            AiArtistNativeToolExecutor.toNativeStrokeElement(
                ArtistElementSpec(
                    shape = "ARC",
                    smoothCurve = false, // ARC alias should smooth anyway
                    points = listOf(
                        ArtistPoint(0.20f, 0.60f),
                        ArtistPoint(0.50f, 0.30f),
                        ArtistPoint(0.80f, 0.60f),
                    ),
                ),
            ),
        )
        assertTrue("ARC alias must subdivide into a smooth curve", arc.points.size > 3)
    }

    @Test
    fun closedFilledInkPath_doesNotForceFacetedTaperedRibbon() {
        val closedFill = requireNotNull(
            AiArtistNativeToolExecutor.toNativeStrokeElement(
                ArtistElementSpec(
                    shape = "PATH",
                    brushStyle = "G_PEN",
                    colorHex = "#1E1B2E",
                    fillHex = "#3E4C8A",
                    filled = true,
                    isClosedPath = true,
                    tapered = false,
                    points = listOf(
                        ArtistPoint(0.4f, 0.2f),
                        ArtistPoint(0.6f, 0.2f),
                        ArtistPoint(0.6f, 0.4f),
                        ArtistPoint(0.4f, 0.4f),
                    ),
                ),
            ),
        )
        assertFalse("Closed filled G_PEN path should stay smooth, not forced tapered ribbon", closedFill.tapered)

        val openInk = requireNotNull(
            AiArtistNativeToolExecutor.toNativeStrokeElement(
                ArtistElementSpec(
                    shape = "PATH",
                    brushStyle = "G_PEN",
                    colorHex = "#1E1B2E",
                    filled = false,
                    isClosedPath = false,
                    points = listOf(
                        ArtistPoint(0.2f, 0.3f, 0.3f),
                        ArtistPoint(0.4f, 0.35f, 1.0f),
                        ArtistPoint(0.6f, 0.3f, 0.3f),
                    ),
                ),
            ),
        )
        assertTrue("Open G_PEN ink stroke should keep tapered pressure linework", openInk.tapered)
    }

    @Test
    fun centripetalCatmullRom_avoidsWildOvershootOnUnevenPoints() {
        val uneven = listOf(
            NormalizedPoint(0.20f, 0.50f, 0.5f),
            NormalizedPoint(0.22f, 0.49f, 0.7f),
            NormalizedPoint(0.75f, 0.48f, 1.0f),
            NormalizedPoint(0.78f, 0.50f, 0.5f),
        )
        val smoothed = AiArtistNativeToolExecutor.catmullRomSmooth(uneven, subdivisions = 6, closed = false)
        assertEquals(19, smoothed.size)
        val maxOvershootY = smoothed.maxOf { abs(it.y - 0.50f) }
        assertTrue("Centripetal Catmull-Rom must not overshoot wildly (maxDy=$maxOvershootY)", maxOvershootY < 0.08f)
    }

    @Test
    fun parseStepJson_acceptsFillColorAndFillStringAliases() {
        val json = """
            {
              "observation": "Drawing table",
              "critique": "Needs solid fill",
              "tools": [
                {
                  "tool": "DRAW_ELEMENTS",
                  "layerName": "Table",
                  "elements": [
                    {
                      "shape": "RECT",
                      "fillColor": "#8B5A2B",
                      "points": [{"x": 0.1, "y": 0.7}, {"x": 0.9, "y": 0.8}]
                    },
                    {
                      "shape": "CIRCLE",
                      "fill": "#EF4444",
                      "points": [{"x": 0.45, "y": 0.55}, {"x": 0.55, "y": 0.65}]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val parsed = FirebaseAiArtistProvider.parseStepJson(json, "test-model")
        val els = parsed.toolCalls.first().elements
        assertEquals(2, els.size)
        assertEquals("#8B5A2B", els[0].fillHex)
        assertEquals("#EF4444", els[1].fillHex)
    }

    @Test
    fun executor_reportsSkippedInvalidElementsInsteadOfSilentlyDropping() {
        val project = ProjectData(
            title = "Test",
            layers = listOf(LayerData(name = "Sketch", frames = listOf(FrameData()))),
            frameCount = 1,
        )
        val res = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = ArtistTaskState(originalRequest = "test", mainObjective = "test"),
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                    layerName = "Sketch",
                    elements = listOf(
                        ArtistElementSpec(shape = "PATH", label = "broken_empty", points = emptyList()),
                    ),
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                    layerName = "Sketch",
                    elements = listOf(
                        ArtistElementSpec(
                            shape = "RECT",
                            label = "valid_box",
                            fillHex = "#336699",
                            points = listOf(ArtistPoint(0.2f, 0.2f), ArtistPoint(0.5f, 0.5f)),
                        ),
                    ),
                ),
            ),
        )
        assertTrue(
            "Expected actionable empty-element error in errors=${res.errors}",
            res.errors.any { it.contains("no points", ignoreCase = true) || it.contains("broken_empty") },
        )
        assertEquals(1, res.elementsAddedCount)
    }

    @Test
    fun defectDetector_ignoresIntentionalHollowRingAndAllowsSmallStylizedGap() {
        val ring = StrokeElement(
            points = listOf(
                NormalizedPoint(0.30f, 0.30f),
                NormalizedPoint(0.55f, 0.30f),
                NormalizedPoint(0.55f, 0.55f),
                NormalizedPoint(0.30f, 0.55f),
            ),
            isClosedPath = true,
            shapeFilled = false,
            fillColorArgb = null,
            label = "magic_halo_ring",
        )
        val torso = StrokeElement(
            points = listOf(NormalizedPoint(0.40f, 0.40f), NormalizedPoint(0.50f, 0.60f)),
            partId = "torso",
        )
        val arm = StrokeElement(
            points = listOf(NormalizedPoint(0.53f, 0.42f), NormalizedPoint(0.65f, 0.50f)),
            partId = "arm_right",
        )
        val project = ProjectData(
            title = "Test",
            layers = listOf(LayerData(name = "Hero", frames = listOf(FrameData(elements = listOf(ring, torso, arm))))),
            frameCount = 1,
        )
        assertTrue("Intentional halo ring should not be flagged unfilled", AiArtistDefectDetector.detectUnfilledRegions(project, 0).isEmpty())
        assertTrue("Small 0.03 stylized gap should not block floating limb", AiArtistDefectDetector.detectFloatingLimbs(project, 0).isEmpty())
    }

    @Test
    fun promptsAndSparsePolicy_guideModelTowardPropsAndBlueprints() {
        assertTrue(AiArtistSystemPrompts.STEP_SYSTEM_PROMPT.contains("ACCURACY-FIRST CREATION PRIORITY"))
        assertTrue(AiArtistSystemPrompts.STEP_SYSTEM_PROMPT.contains("PLACE_STUDIO_PROP"))
        assertTrue(AiArtistSystemPrompts.STEP_SYSTEM_PROMPT.contains("PLACE_OBJECT_BLUEPRINT"))

        val warnings = AiArtistQualityPolicy.buildSparseDrawWarnings(
            listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                    layerName = "Sports Car",
                    elements = listOf(
                        ArtistElementSpec(shape = "RECT", points = listOf(ArtistPoint(0.2f, 0.5f), ArtistPoint(0.7f, 0.7f))),
                    ),
                ),
            ),
        )
        assertNotNull(warnings.firstOrNull())
        assertTrue(warnings.first().contains("PLACE_OBJECT_BLUEPRINT"))
        assertTrue(warnings.first().contains("CAR"))
    }
}
