package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.FirebaseAiArtistProvider
import com.example.ai.artist.ArtistElementSpec
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistPoint
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.ArtistViewportMode
import com.example.ai.artist.DrawingOpValidator
import com.example.ai.artist.director.AiVisualContextEngine
import com.example.ai.artist.spatial.SpatialContextFormatter
import com.example.ai.artist.spatial.SpatialFrameTracker
import com.example.ai.artist.spatial.SpatialGridEngine
import com.example.ai.artist.spatial.SpatialGridOverlayConfig
import com.example.ai.artist.spatial.SpatialGridResolution
import com.example.ai.artist.spatial.SpatialObjectPlan
import com.example.ai.artist.spatial.SpatialOccupancyIndex
import com.example.ai.artist.spatial.SpatialPlanner
import com.example.ai.artist.spatial.SpatialRect
import com.example.ai.artist.spatial.SpatialRelationKind
import com.example.ai.artist.spatial.SpatialRelationship
import com.example.ai.artist.spatial.SpatialVerifier
import com.example.data.model.BrushStyle
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import com.example.engine.CanvasRenderer
import com.example.engine.SpatialGridOverlayRenderer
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
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SpatialGridSystemTest {

    private fun outputDir(): File = File("build/spatial-grid-output").apply { mkdirs() }

    private fun savePng(bitmap: Bitmap, name: String): File {
        val file = File(outputDir(), name)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return file
    }

    private fun baseProject(frameCount: Int = 5, aspectRatio: Float = 1f): ProjectData =
        ProjectData(
            title = "Spatial Grid Test",
            aspectRatio = aspectRatio,
            frameCount = frameCount,
            backgroundColorArgb = 0xFF1A1D2EL,
            layers = listOf(
                LayerData(
                    name = "Scene",
                    frames = List(frameCount) { FrameData() },
                ),
            ),
        )

    private fun runExec(project: ProjectData, call: ArtistNativeToolCall, frameIndex: Int = 0): ProjectData {
        val task = ArtistTaskState(
            originalRequest = "spatial test",
            mainObjective = "spatial test",
            activeFrameIndex = frameIndex,
        )
        return AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = task,
            frameIndex = frameIndex,
            initialActiveLayerIndex = 0,
            calls = listOf(call),
        ).updatedProject
    }

    // ------------------------------------------------------------------
    // Phase 1: Grid Math, Numbering, Neighbors, Resolution Switching
    // ------------------------------------------------------------------

    @Test
    fun gridMath_tenByTenNumberingBoundariesAndNeighbors() {
        val spec = SpatialGridEngine.specFor(SpatialGridResolution.MEDIUM, 1000, 1000)
        assertEquals(10, spec.cols)
        assertEquals(10, spec.rows)
        assertEquals(100, spec.cellCount)

        val cell1 = SpatialGridEngine.cellForId(spec, 1)!!
        assertEquals("01", cell1.label)
        assertEquals(0, cell1.row)
        assertEquals(0, cell1.col)
        assertEquals(0f, cell1.left, 1e-4f)
        assertEquals(0f, cell1.top, 1e-4f)
        assertEquals(0.1f, cell1.right, 1e-4f)
        assertEquals(0.1f, cell1.bottom, 1e-4f)
        assertEquals(0.05f, cell1.centerX, 1e-4f)
        assertEquals(0.05f, cell1.centerY, 1e-4f)
        assertEquals(listOf(2, 11, 12), cell1.neighbors.sorted())

        val cell10 = SpatialGridEngine.cellForId(spec, 10)!!
        assertEquals("10", cell10.label)
        assertEquals(0, cell10.row)
        assertEquals(9, cell10.col)

        val cell11 = SpatialGridEngine.cellForId(spec, 11)!!
        assertEquals("11", cell11.label)
        assertEquals(1, cell11.row)
        assertEquals(0, cell11.col)

        val cell45 = SpatialGridEngine.cellForId(spec, 45)!!
        assertEquals(4, cell45.row)
        assertEquals(4, cell45.col)
        assertEquals(8, cell45.neighbors.size)

        val cell100 = SpatialGridEngine.cellForId(spec, 100)!!
        assertEquals("100", cell100.label)
        assertEquals(1f, cell100.right, 1e-4f)
        assertEquals(1f, cell100.bottom, 1e-4f)
        assertEquals(listOf(89, 90, 99), cell100.neighbors.sorted())

        // Invalid lookups
        assertNull(SpatialGridEngine.cellForId(spec, 0))
        assertNull(SpatialGridEngine.cellForId(spec, 101))
        assertNull(SpatialGridEngine.cellIdForPoint(spec, -0.1f, 0.5f))
        assertNull(SpatialGridEngine.cellIdForPoint(spec, 0.5f, 1.2f))
        assertNull(SpatialGridEngine.cellIdForPoint(spec, Float.NaN, 0.5f))
        assertEquals(1, SpatialGridEngine.cellIdForPoint(spec, 0f, 0f))
        assertEquals(100, SpatialGridEngine.cellIdForPoint(spec, 1f, 1f))
    }

    @Test
    fun gridMath_resolutionSwitchingAndAspectAdaptationPreserveCoverage() {
        val coarse = SpatialGridEngine.specFor(SpatialGridResolution.COARSE)
        val medium = SpatialGridEngine.specFor(SpatialGridResolution.MEDIUM)
        val fine = SpatialGridEngine.specFor(SpatialGridResolution.FINE)
        val extraFine = SpatialGridEngine.specFor(SpatialGridResolution.EXTRA_FINE)

        val targetCell = SpatialGridEngine.cellForId(medium, 45)!!
        val remappedFine = SpatialGridEngine.remapCells(medium, fine, listOf(45))
        assertEquals(4, remappedFine.size)
        val fineBounds = SpatialGridEngine.boundsForCells(fine, remappedFine)!!
        assertTrue(targetCell.bounds.almostEquals(fineBounds, eps = 1e-3f))

        val remappedExtra = SpatialGridEngine.remapCells(medium, extraFine, listOf(45))
        assertEquals(16, remappedExtra.size)
        val backToMedium = SpatialGridEngine.remapCells(extraFine, medium, remappedExtra)
        assertEquals(listOf(45), backToMedium)

        assertTrue(coarse.cellCount < medium.cellCount)
        assertTrue(fine.cellCount < extraFine.cellCount)

        // Wide 16:9 canvas keeps cells closer to square
        val wideSpec = SpatialGridEngine.adaptiveAspectSpec(SpatialGridResolution.MEDIUM, 1920, 1080)
        assertTrue(wideSpec.cols > wideSpec.rows)
        assertEquals(10, wideSpec.rows)
    }

    @Test
    fun gridMath_validationRejectsInvalidIdsAndHandlesHybridRefinement() {
        val spec = SpatialGridEngine.specFor(SpatialGridResolution.MEDIUM)
        val invalid = SpatialGridEngine.validateCellIds(spec, listOf(0, 45, 105))
        assertFalse(invalid.isValid)
        assertEquals(2, invalid.errors.size)

        val dup = SpatialGridEngine.validateCellIds(spec, listOf(12, 12, 13))
        assertTrue(dup.isValid)
        assertEquals(listOf(12, 13), dup.normalizedCells)
        assertTrue(dup.warnings.isNotEmpty())

        // Continuous coordinate overrides cell center while warning if outside region
        val (pt, res) = SpatialGridEngine.resolveHybridPoint(spec, listOf(45, 46), 0.5123f, 0.4489f)
        assertTrue(res.isValid)
        assertNotNull(pt)
        assertEquals(0.5123f, pt!!.x, 1e-5f)
        assertEquals(0.4489f, pt.y, 1e-5f)

        val (_, outWarn) = SpatialGridEngine.resolveHybridPoint(spec, listOf(1, 2), 0.85f, 0.85f)
        assertTrue(outWarn.isValid)
        assertTrue(outWarn.warnings.any { it.contains("outside") })
    }

    // ------------------------------------------------------------------
    // Phase 2: Drawing Integration & Backward Compatibility
    // ------------------------------------------------------------------

    @Test
    fun drawingIntegration_validatorAcceptsLegacyAndHybridAndRejectsInvalid() {
        val proj = baseProject()

        // Existing coordinate-only call stays 100% valid
        val legacyCall = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
            elements = listOf(
                ArtistElementSpec(
                    shape = "OVAL",
                    points = listOf(ArtistPoint(0.2f, 0.2f), ArtistPoint(0.4f, 0.4f)),
                ),
            ),
        )
        assertTrue(DrawingOpValidator.validateCall(legacyCall, proj).isValid)

        // Spatial cell + radius call without explicit points is valid
        val spatialCall = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
            gridResolution = "MEDIUM",
            elements = listOf(
                ArtistElementSpec(
                    shape = "OVAL",
                    regionCells = listOf(45, 46, 55, 56),
                    centerX = 0.5f,
                    centerY = 0.5f,
                    radius = 0.14f,
                    filled = true,
                    fillHex = "#F97316",
                ),
            ),
        )
        assertTrue(DrawingOpValidator.validateCall(spatialCall, proj).isValid)

        // Out-of-range cell ID rejected
        val badCell = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
            gridResolution = "COARSE",
            elements = listOf(ArtistElementSpec(shape = "OVAL", regionCells = listOf(99))),
        )
        assertFalse(DrawingOpValidator.validateCall(badCell, proj).isValid)

        // Unknown resolution rejected
        val badRes = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
            gridResolution = "HYPER_1000X",
            elements = listOf(ArtistElementSpec(shape = "OVAL", regionCells = listOf(1))),
        )
        assertFalse(DrawingOpValidator.validateCall(badRes, proj).isValid)

        // Non-positive radius rejected
        val badRadius = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
            elements = listOf(ArtistElementSpec(shape = "OVAL", centerX = 0.5f, centerY = 0.5f, radius = -0.1f)),
        )
        assertFalse(DrawingOpValidator.validateCall(badRadius, proj).isValid)
    }

    @Test
    fun drawingIntegration_providerJsonParserReadsSpatialFields() {
        val json = """
            {
              "observation": "Placing centered basketball using hybrid grid",
              "tools": [
                {
                  "tool": "DRAW_ELEMENTS",
                  "layerName": "Ball",
                  "grid_resolution": "MEDIUM",
                  "region_cells": [45, 46, 55, 56],
                  "elements": [
                    {
                      "shape": "OVAL",
                      "center": [0.5, 0.5],
                      "radius": 0.15,
                      "filled": true,
                      "fillHex": "#F97316",
                      "colorHex": "#1F2937",
                      "label": "basketball"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val parsed = FirebaseAiArtistProvider.parseStepJson(json, "test-model")
        assertEquals(1, parsed.toolCalls.size)
        val tc = parsed.toolCalls.first()
        assertEquals("MEDIUM", tc.gridResolution)
        assertEquals(listOf(45, 46, 55, 56), tc.regionCells)
        val el = tc.elements.first()
        assertEquals(0.5f, el.centerX!!, 1e-4f)
        assertEquals(0.5f, el.centerY!!, 1e-4f)
        assertEquals(0.15f, el.radius!!, 1e-4f)
        assertTrue(el.points.isEmpty())

        // Execute and verify continuous vector bounds landed right at (0.5, 0.5)
        val updated = runExec(baseProject(), tc)
        val drawn = updated.layers.flatMap { it.frames.first().elements }.first()
        val bounds = SpatialGridEngine.computeElementBounds(drawn)!!
        assertEquals(0.5f, bounds.centerX, 0.01f)
        assertEquals(0.5f, bounds.centerY, 0.01f)
        assertEquals(0.30f, bounds.width, 0.02f)
    }

    // ------------------------------------------------------------------
    // Phase 3: Planning, Conflicts, Occupancy & Context Budget
    // ------------------------------------------------------------------

    @Test
    fun planning_detectsConflictsAndValidatesRelationships() {
        val goodPlan = SpatialPlanner.buildAndValidatePlan(
            resolution = SpatialGridResolution.MEDIUM,
            objects = listOf(
                SpatialObjectPlan(
                    id = "sky", name = "Sky", layerName = "BG", drawOrder = 0, depthPlane = "BACKGROUND",
                    bounds = SpatialRect(0f, 0f, 1f, 0.6f), allowOverlap = true,
                ),
                SpatialObjectPlan(
                    id = "head", name = "Head", layerName = "Hero", drawOrder = 2,
                    bounds = SpatialRect(0.4f, 0.15f, 0.6f, 0.35f),
                    relationships = listOf(
                        SpatialRelationship(SpatialRelationKind.ABOVE, "torso"),
                        SpatialRelationship(SpatialRelationKind.IN_FRONT_OF, "sky"),
                    ),
                ),
                SpatialObjectPlan(
                    id = "torso", name = "Torso", layerName = "Hero", drawOrder = 2,
                    bounds = SpatialRect(0.38f, 0.36f, 0.62f, 0.65f),
                ),
            ),
        )
        assertFalse(goodPlan.hasBlockers)
        assertTrue(goodPlan.conflicts.isEmpty())

        val badPlan = SpatialPlanner.buildAndValidatePlan(
            resolution = SpatialGridResolution.MEDIUM,
            objects = listOf(
                SpatialObjectPlan(
                    id = "a", name = "Box A", layerName = "Main", drawOrder = 3,
                    bounds = SpatialRect(0.2f, 0.2f, 0.6f, 0.6f),
                    relationships = listOf(SpatialRelationship(SpatialRelationKind.BEHIND, "b")),
                ),
                SpatialObjectPlan(
                    id = "b", name = "Box B", layerName = "Main", drawOrder = 1,
                    bounds = SpatialRect(0.25f, 0.25f, 0.65f, 0.65f),
                ),
                SpatialObjectPlan(
                    id = "c", name = "Clipped", layerName = "Main", drawOrder = 2,
                    bounds = SpatialRect(0.9f, 0.9f, 1.2f, 1.2f),
                    regionCells = listOf(105),
                ),
            ),
        )
        assertTrue(badPlan.hasBlockers)
        assertTrue(badPlan.conflicts.any { it.kind == "DEPTH_ORDER" })
        assertTrue(badPlan.conflicts.any { it.kind == "INVALID_CELL" })
        assertTrue(badPlan.conflicts.any { it.kind == "OUT_OF_BOUNDS" })
    }

    @Test
    fun occupancy_nonBinaryCoverageMultiLayerIncrementalAndContextBudget() {
        val proj = baseProject()
        val rectFull = StrokeElement(
            points = listOf(NormalizedPoint(0.20f, 0.20f), NormalizedPoint(0.30f, 0.30f)),
            shapeKind = ShapeKind.RECT,
            fillColorArgb = 0xFFFF5722L,
            opacity = 1f,
            label = "solid_block",
        )
        val rectHalfTransparent = StrokeElement(
            points = listOf(NormalizedPoint(0.20f, 0.20f), NormalizedPoint(0.30f, 0.30f)),
            shapeKind = ShapeKind.RECT,
            fillColorArgb = 0xFF38BDF8L,
            opacity = 0.4f,
            label = "glass_overlay",
        )
        val tinyStroke = StrokeElement(
            points = listOf(NormalizedPoint(0.51f, 0.51f), NormalizedPoint(0.54f, 0.53f)),
            strokeWidthNorm = 0.004f,
            opacity = 0.8f,
            label = "tiny_detail",
        )
        val withEls = proj.copy(
            layers = listOf(
                LayerData(id = "l1", name = "Base", frames = listOf(FrameData(elements = listOf(rectFull, tinyStroke)))),
                LayerData(id = "l2", name = "Glass", frames = listOf(FrameData(elements = listOf(rectHalfTransparent)))),
            ),
        )
        val idx = SpatialOccupancyIndex.fromProject(withEls, 0, SpatialGridResolution.MEDIUM)
        val cell23 = idx.occupancyForCell(23)!! // [0.2..0.3, 0.2..0.3]
        assertTrue("Expected high coverage in cell 23, got ${cell23.coveragePercent}%", cell23.coveragePercent in 80..100)
        assertEquals(setOf("solid_block", "glass_overlay"), cell23.objectIds)
        assertEquals(2, cell23.layerIds.size)
        assertFalse(cell23.isTransparentOnly)

        val cell56 = idx.occupancyForCell(56)!! // [0.5..0.6, 0.5..0.6]
        assertTrue("Tiny stroke must stay non-binary (<50%), got ${cell56.coveragePercent}%", cell56.coveragePercent in 1..49)

        // Incremental removal clears object occupancy
        idx.removeObject("tiny_detail")
        assertNull(idx.occupancyForCell(56))

        // Context summary respects tight budget and is injected into AiVisualContextEngine
        val summary = SpatialContextFormatter.buildSpatialContextSummary(withEls, 0, maxChars = 220)
        assertTrue(summary.length <= 220)
        assertTrue(summary.contains("SPATIAL_GRID"))

        val vCtx = AiVisualContextEngine.buildProviderVisualContext(
            project = withEls,
            frameIndex = 0,
            projectRevision = 1L,
            targetLayerId = "l1",
            requestedMode = ArtistViewportMode.FULL_CANVAS,
            supportsVision = false,
            lastSentSignature = null,
        )
        assertTrue(vCtx.structuredGeometrySummary.contains("SPATIAL_GRID"))
    }

    // ------------------------------------------------------------------
    // Phase 4: Cross-Frame Animation Spatial Tracking
    // ------------------------------------------------------------------

    @Test
    fun animationTracking_tracksHorizontalMotionResizeAppearAndDisappear() {
        val frames = List(5) { fi ->
            val els = mutableListOf<StrokeElement>()
            val cx = 0.20f + fi * 0.14f
            val r = if (fi == 4) 0.09f else 0.06f
            els.add(
                StrokeElement(
                    points = listOf(NormalizedPoint(cx - r, 0.45f - r), NormalizedPoint(cx + r, 0.45f + r)),
                    shapeKind = ShapeKind.OVAL,
                    fillColorArgb = 0xFF38BDF8L,
                    label = "runner",
                    characterId = "runner",
                ),
            )
            if (fi >= 2 && fi <= 3) {
                els.add(
                    StrokeElement(
                        points = listOf(NormalizedPoint(0.7f, 0.2f), NormalizedPoint(0.8f, 0.3f)),
                        shapeKind = ShapeKind.STAR,
                        fillColorArgb = 0xFFFACC15L,
                        label = "spark",
                        characterId = "spark",
                    ),
                )
            }
            FrameData(elements = els)
        }
        val proj = ProjectData(
            title = "Motion Track Test",
            frameCount = 5,
            layers = listOf(LayerData(name = "Action", frames = frames)),
        )
        val tracks = SpatialFrameTracker.buildTracks(proj, SpatialGridResolution.MEDIUM)
        val runnerTrack = tracks.values.first { it.name.contains("runner", ignoreCase = true) || it.name.contains("Action", ignoreCase = true) }
        assertEquals(5, runnerTrack.frames.size)
        val d01 = runnerTrack.deltas.first { it.fromFrame == 0 && it.toFrame == 1 }
        assertTrue("Expected positive horizontal delta", d01.dx > 0.10f)
        assertTrue("Expected new cells entered", d01.enteredCells.isNotEmpty())
        val d34 = runnerTrack.deltas.first { it.fromFrame == 3 && it.toFrame == 4 }
        assertTrue("Expected resize ratio > 1.3", d34.scaleRatioX > 1.3f)

        val deltaSummary = SpatialFrameTracker.summarizeFrameDelta(proj, 0, 1, SpatialGridResolution.MEDIUM)
        assertTrue(deltaSummary.contains("ΔF1->F2"))
    }

    // ------------------------------------------------------------------
    // Phase 5: Post-Drawing Spatial Verification & Targeted Corrections
    // ------------------------------------------------------------------

    @Test
    fun verifier_detectsMisplacementAndProducesTargetedCorrectionWithoutRedraw() {
        val plan = SpatialPlanner.buildAndValidatePlan(
            resolution = SpatialGridResolution.MEDIUM,
            objects = listOf(
                SpatialObjectPlan(
                    id = "ball",
                    name = "ball",
                    layerName = "BallLayer",
                    bounds = SpatialRect(0.35f, 0.35f, 0.65f, 0.65f),
                ),
                SpatialObjectPlan(
                    id = "hoop",
                    name = "hoop",
                    layerName = "HoopLayer",
                    bounds = SpatialRect(0.70f, 0.10f, 0.90f, 0.25f),
                ),
            ),
        )
        // Draw ball shifted right & smaller than planned, omit hoop
        val badBall = StrokeElement(
            points = listOf(NormalizedPoint(0.58f, 0.42f), NormalizedPoint(0.72f, 0.56f)),
            shapeKind = ShapeKind.OVAL,
            fillColorArgb = 0xFFF97316L,
            label = "ball",
        )
        val proj = ProjectData(
            title = "Verify Test",
            frameCount = 1,
            layers = listOf(LayerData(name = "BallLayer", frames = listOf(FrameData(elements = listOf(badBall))))),
        )
        val report = SpatialVerifier.verifyFrame(proj, 0, plan)
        assertFalse(report.passed)
        assertTrue(report.issues.any { it.kind == "MISSING" && it.objectName == "hoop" })
        assertTrue(report.issues.any { it.kind == "CENTER_OFFSET" && it.objectName == "ball" })
        assertTrue(report.issues.any { it.kind == "SIZE_MISMATCH" && it.objectName == "ball" })

        val ballFix = report.corrections.first { it.objectName == "ball" }
        assertTrue("Correction dx should pull ball left (< 0), was ${ballFix.dx}", ballFix.dx < -0.10f)
        assertTrue("Correction scaleX should grow ball (> 1.3), was ${ballFix.scaleX}", ballFix.scaleX > 1.3f)
        assertTrue(ballFix.actionHint.contains("TRANSFORM_ELEMENTS"))
    }

    @Test
    fun verifier_bitmapPassCatchesInvisibleStrokesAndPassesVisibleOnes() {
        val plan = SpatialPlanner.buildAndValidatePlan(
            resolution = SpatialGridResolution.MEDIUM,
            objects = listOf(
                SpatialObjectPlan(
                    id = "disc",
                    name = "disc",
                    layerName = "Main",
                    bounds = SpatialRect(0.35f, 0.35f, 0.65f, 0.65f),
                ),
            ),
        )
        // Visible bright orange disc on dark background passes both geometry & pixel checks
        val visibleProj = ProjectData(
            title = "Visible Bitmap Verify",
            frameCount = 1,
            backgroundColorArgb = 0xFF1A1D2EL,
            layers = listOf(
                LayerData(
                    name = "Main",
                    frames = listOf(
                        FrameData(
                            elements = listOf(
                                StrokeElement(
                                    points = listOf(NormalizedPoint(0.35f, 0.35f), NormalizedPoint(0.65f, 0.65f)),
                                    shapeKind = ShapeKind.OVAL,
                                    fillColorArgb = 0xFFF97316L,
                                    label = "disc",
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )
        val visBmp = CanvasRenderer.renderProjectFrameToBitmap(visibleProj, 0, 300, 300)
        val visReport = SpatialVerifier.verifyFrameWithBitmap(visibleProj, 0, plan, visBmp)
        assertTrue(visReport.passed)
        assertEquals("GEOMETRY_AND_BITMAP_PIXELS", visReport.source)

        // Same-color invisible disc passes vector bounds alone, MUST be blocked by pixel check
        val invisibleProj = visibleProj.copy(
            layers = listOf(
                LayerData(
                    name = "Main",
                    frames = listOf(
                        FrameData(
                            elements = listOf(
                                StrokeElement(
                                    points = listOf(NormalizedPoint(0.35f, 0.35f), NormalizedPoint(0.65f, 0.65f)),
                                    shapeKind = ShapeKind.OVAL,
                                    colorArgb = 0xFF1A1D2EL,
                                    fillColorArgb = 0xFF1A1D2EL,
                                    label = "disc",
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )
        val invisBmp = CanvasRenderer.renderProjectFrameToBitmap(invisibleProj, 0, 300, 300)
        val invisReport = SpatialVerifier.verifyFrameWithBitmap(invisibleProj, 0, plan, invisBmp)
        assertFalse("Invisible same-color disc must fail bitmap verification", invisReport.passed)
        assertTrue(invisReport.issues.any { it.kind == "INVISIBLE_OR_UNRENDERED" })
    }

    @Test
    fun contracts_toolLevelFallbackPartialCenterRejectionAndOpSignature() {
        val proj = baseProject()

        // Tool-level regionCells with element omitting points must pass BOTH validator and executor
        val toolLevelCall = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
            layerName = "Ball",
            gridResolution = "MEDIUM",
            regionCells = listOf(45, 46, 55, 56),
            elements = listOf(
                ArtistElementSpec(shape = "OVAL", radius = 0.14f, filled = true, fillHex = "#F97316", label = "ball"),
            ),
        )
        val toolVal = DrawingOpValidator.validateCall(toolLevelCall, proj)
        assertTrue("Expected tool-level spatial call to validate cleanly, errors=${toolVal.errors}", toolVal.isValid)
        val afterTool = runExec(proj, toolLevelCall)
        val drawn = afterTool.layers.first { it.name == "Ball" }.frames.first().elements.single()
        val drawnBounds = SpatialGridEngine.computeElementBounds(drawn)!!
        assertEquals(0.5f, drawnBounds.centerX, 0.01f)
        assertEquals(0.5f, drawnBounds.centerY, 0.01f)

        // Element specifying ONLY centerX must be rejected rather than silently stitched with tool-level centerY
        val partialCall = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
            layerName = "Ball",
            centerX = 0.5f,
            centerY = 0.5f,
            elements = listOf(
                ArtistElementSpec(shape = "OVAL", centerX = 0.2f, radius = 0.08f, filled = true),
            ),
        )
        val partialVal = DrawingOpValidator.validateCall(partialCall, proj)
        assertFalse("Partial element centerX without centerY must fail validation", partialVal.isValid)
        assertTrue(partialVal.errors.any { it.contains("centerX and centerY") })

        // Distinct spatial regions with empty points must produce distinct SHA-256 op signatures
        val callA = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
            layerName = "Ball",
            gridResolution = "MEDIUM",
            regionCells = listOf(12, 13),
            elements = listOf(ArtistElementSpec(shape = "OVAL", radius = 0.06f, filled = true)),
        )
        val callB = callA.copy(regionCells = listOf(77, 78))
        val sigA = com.example.ai.artist.AiArtistWorkingMemory.computeOpSignature("stage1", callA)
        val sigB = com.example.ai.artist.AiArtistWorkingMemory.computeOpSignature("stage1", callB)
        assertNotEquals("Different tool-level regionCells must not collide in op signature", sigA, sigB)

        val elA = callA.copy(regionCells = emptyList(), elements = listOf(ArtistElementSpec(shape = "OVAL", centerX = 0.2f, centerY = 0.2f, radius = 0.05f)))
        val elB = callA.copy(regionCells = emptyList(), elements = listOf(ArtistElementSpec(shape = "OVAL", centerX = 0.8f, centerY = 0.8f, radius = 0.05f)))
        assertNotEquals(
            "Different element-level spatial centers must not collide in op signature",
            com.example.ai.artist.AiArtistWorkingMemory.computeOpSignature("stage1", elA),
            com.example.ai.artist.AiArtistWorkingMemory.computeOpSignature("stage1", elB),
        )

        // Spatial context summary must include explicit logical canvas dimensions
        val wideProj = proj.copy(aspectRatio = 1.6f)
        val wideSummary = SpatialContextFormatter.buildSpatialContextSummary(wideProj, 0, maxChars = 400)
        assertTrue("Expected canvas dimensions in spatial summary: $wideSummary", wideSummary.contains("1600x1000"))

        // WorkingMemory default overload forwards spatialContextSummary end-to-end
        val task = ArtistTaskState(originalRequest = "Draw ball", mainObjective = "Center ball")
        val promptWithSpatial = com.example.ai.artist.AiArtistWorkingMemory.buildCompactSummary(
            state = task,
            spatialContextSummary = wideSummary,
        )
        assertTrue(promptWithSpatial.contains("1600x1000"))
    }

    @Test
    fun contextManager_includesAndCompactsSpatialGridSection() {
        val task = ArtistTaskState(
            originalRequest = "Draw a centered basketball",
            mainObjective = "Place basketball cleanly in cells 45,46,55,56",
        )
        val spatialLine = "SPATIAL_GRID(10x10, id=1..100, norm=[0..1], F1/1): occ=4/100 avg=62% | objs: ball[45,46,55,56]@(0.50,0.50)"
        val sections = com.example.ai.artist.AiArtistContextManager.buildSections(task, spatialContextSummary = spatialLine)
        assertTrue(sections.any { it.name == "SPATIAL_GRID" && it.body.contains("ball[45,46,55,56]") })

        val budget = com.example.ai.artist.AiContextBudget(
            contextWindowTokens = 8_192,
            maxOutputTokens = 1_024,
            reserveTokens = 512,
            source = "test",
        )
        val (text, assembly) = com.example.ai.artist.AiArtistContextManager.buildWorkingMemory(
            state = task,
            budget = budget,
            spatialContextSummary = spatialLine,
        )
        assertTrue(text.contains("SPATIAL_GRID"))
        assertTrue(assembly.estimatedTokens > 0)
    }

    // ------------------------------------------------------------------
    // Phase 6: Editor-Only Overlay Export Isolation
    // ------------------------------------------------------------------

    @Test
    fun editorOverlay_neverContaminatesExportedFrameBitmap() {
        val proj = baseProject()
        val drawn = runExec(
            proj,
            ArtistNativeToolCall(
                tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                elements = listOf(
                    ArtistElementSpec(
                        shape = "OVAL",
                        centerX = 0.5f,
                        centerY = 0.5f,
                        radius = 0.16f,
                        filled = true,
                        fillHex = "#F97316",
                        label = "ball",
                    ),
                ),
            ),
        )
        val exportA = CanvasRenderer.renderProjectFrameToBitmap(drawn, 0, 400, 400)
        val exportB = CanvasRenderer.renderProjectFrameToBitmap(drawn, 0, 400, 400, includeGrid = false)
        assertEquals(exportA.width, exportB.width)
        var exportDiff = 0
        for (y in 0 until 400 step 4) {
            for (x in 0 until 400 step 4) {
                if (exportA.getPixel(x, y) != exportB.getPixel(x, y)) exportDiff++
            }
        }
        assertEquals("Export bitmap must remain 100% deterministic without overlay", 0, exportDiff)

        // Editor overlay renders visibly on top of a copy without touching exportA
        val editorBmp = exportA.copy(Bitmap.Config.ARGB_8888, true)
        SpatialGridOverlayRenderer.drawOverlay(
            canvas = Canvas(editorBmp),
            project = drawn,
            frameIndex = 0,
            width = 400f,
            height = 400f,
            config = SpatialGridOverlayConfig(
                enabled = true,
                showCellNumbers = true,
                resolution = SpatialGridResolution.MEDIUM,
                showOccupiedCells = true,
                showSelectedRegion = true,
                showObjectBounds = true,
                selectedCells = setOf(45, 46, 55, 56),
            ),
        )
        var overlayDiff = 0
        for (y in 0 until 400 step 4) {
            for (x in 0 until 400 step 4) {
                if (exportA.getPixel(x, y) != editorBmp.getPixel(x, y)) overlayDiff++
            }
        }
        assertTrue("Editor overlay should visibly render grid, numbers & occupancy", overlayDiff > 200)
    }

    // ------------------------------------------------------------------
    // Phase 7: Performance Benchmark (Large Grid, Many Objects, Updates)
    // ------------------------------------------------------------------

    @Test
    fun performance_largeGridManyObjectsAndIncrementalUpdatesStayFast() {
        val els = List(200) { i ->
            val x = (i % 20) * 0.045f + 0.04f
            val y = (i / 20) * 0.09f + 0.04f
            StrokeElement(
                points = listOf(NormalizedPoint(x, y), NormalizedPoint(x + 0.03f, y + 0.04f)),
                shapeKind = if (i % 2 == 0) ShapeKind.OVAL else ShapeKind.RECT,
                fillColorArgb = 0xFF60A5FAL,
                label = "obj_$i",
            )
        }
        val proj = ProjectData(
            title = "Perf Test",
            aspectRatio = 1f,
            frameCount = 24,
            layers = listOf(LayerData(id = "crowd", name = "Crowd", frames = List(24) { FrameData(elements = els) })),
        )

        val t0 = System.nanoTime()
        val extraSpec = SpatialGridEngine.specFor(SpatialGridResolution.EXTRA_FINE, 2000, 2000)
        val idx = SpatialOccupancyIndex(extraSpec)
        idx.rebuildFromProject(proj, 0)
        assertTrue(idx.allOccupiedCells().isNotEmpty())
        repeat(10) { f -> idx.updateLayerFrame(proj.layers.first(), f) }
        repeat(500) { k -> SpatialGridEngine.cellForId(extraSpec, (k % extraSpec.cellCount) + 1) }
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        assertTrue("Expected fast occupancy/lookup benchmark (< 3000ms), took ${elapsedMs}ms", elapsedMs < 3000L)
    }

    // ------------------------------------------------------------------
    // Phase 7: 5 Native-Rendered Visual Test Scenarios
    // ------------------------------------------------------------------

    @Test
    fun visualRenders_allFiveSpatialGridScenariosProduceValidArtwork() {
        // 1. Centered basketball (hybrid cell + center/radius + curved seam strokes)
        var ballProj = baseProject(frameCount = 1)
        ballProj = runExec(
            ballProj,
            ArtistNativeToolCall(
                tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                layerName = "Basketball",
                gridResolution = "MEDIUM",
                regionCells = listOf(45, 46, 55, 56),
                elements = listOf(
                    ArtistElementSpec(shape = "OVAL", centerX = 0.5f, centerY = 0.5f, radius = 0.16f, filled = true, fillHex = "#F97316", colorHex = "#1E293B", strokeWidth = 0.008f, label = "ball_body"),
                    ArtistElementSpec(shape = "LINE", points = listOf(ArtistPoint(0.34f, 0.50f), ArtistPoint(0.66f, 0.50f)), colorHex = "#1E293B", strokeWidth = 0.006f, label = "seam_h"),
                    ArtistElementSpec(shape = "LINE", points = listOf(ArtistPoint(0.50f, 0.34f), ArtistPoint(0.50f, 0.66f)), colorHex = "#1E293B", strokeWidth = 0.006f, label = "seam_v"),
                    ArtistElementSpec(shape = "PATH", smoothCurve = true, points = listOf(ArtistPoint(0.39f, 0.38f), ArtistPoint(0.45f, 0.50f), ArtistPoint(0.39f, 0.62f)), colorHex = "#1E293B", strokeWidth = 0.006f, label = "seam_l"),
                    ArtistElementSpec(shape = "PATH", smoothCurve = true, points = listOf(ArtistPoint(0.61f, 0.38f), ArtistPoint(0.55f, 0.50f), ArtistPoint(0.61f, 0.62f)), colorHex = "#1E293B", strokeWidth = 0.006f, label = "seam_r"),
                ),
            ),
        )
        val ballBmp = renderWithEditorOverlay(ballProj, 0, 500, 500, SpatialGridResolution.MEDIUM, setOf(45, 46, 55, 56))
        assertTrue(savePng(ballBmp, "01_centered_basketball.png").length() > 1000L)

        // 2. Human character with clearly positioned body parts
        var heroProj = baseProject(frameCount = 1)
        heroProj = runExec(
            heroProj,
            ArtistNativeToolCall(
                tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                layerName = "Hero",
                gridResolution = "FINE",
                elements = listOf(
                    ArtistElementSpec(shape = "OVAL", centerX = 0.50f, centerY = 0.22f, radius = 0.075f, filled = true, fillHex = "#FDE68A", colorHex = "#1F2937", strokeWidth = 0.006f, characterId = "hero", partId = "head", label = "head"),
                    ArtistElementSpec(shape = "RECT", points = listOf(ArtistPoint(0.42f, 0.30f), ArtistPoint(0.58f, 0.54f)), filled = true, fillHex = "#3B82F6", colorHex = "#1F2937", strokeWidth = 0.006f, characterId = "hero", partId = "torso", label = "torso"),
                    ArtistElementSpec(shape = "LINE", points = listOf(ArtistPoint(0.42f, 0.33f), ArtistPoint(0.30f, 0.48f)), colorHex = "#FDE68A", strokeWidth = 0.018f, characterId = "hero", partId = "left_arm", label = "left_arm"),
                    ArtistElementSpec(shape = "LINE", points = listOf(ArtistPoint(0.58f, 0.33f), ArtistPoint(0.70f, 0.48f)), colorHex = "#FDE68A", strokeWidth = 0.018f, characterId = "hero", partId = "right_arm", label = "right_arm"),
                    ArtistElementSpec(shape = "LINE", points = listOf(ArtistPoint(0.45f, 0.54f), ArtistPoint(0.41f, 0.80f)), colorHex = "#1E3A8A", strokeWidth = 0.022f, characterId = "hero", partId = "left_leg", label = "left_leg"),
                    ArtistElementSpec(shape = "LINE", points = listOf(ArtistPoint(0.55f, 0.54f), ArtistPoint(0.59f, 0.80f)), colorHex = "#1E3A8A", strokeWidth = 0.022f, characterId = "hero", partId = "right_leg", label = "right_leg"),
                ),
            ),
        )
        val heroPlan = SpatialPlanner.buildAndValidatePlan(
            SpatialGridResolution.MEDIUM,
            listOf(
                SpatialObjectPlan("head", "head", layerName = "Hero", bounds = SpatialRect(0.42f, 0.14f, 0.58f, 0.30f)),
                SpatialObjectPlan("torso", "torso", layerName = "Hero", bounds = SpatialRect(0.42f, 0.30f, 0.58f, 0.54f), relationships = listOf(SpatialRelationship(SpatialRelationKind.BELOW, "head"))),
            ),
        )
        assertTrue(SpatialVerifier.verifyFrame(heroProj, 0, heroPlan).passed)
        val heroBmp = renderWithEditorOverlay(heroProj, 0, 500, 500, SpatialGridResolution.MEDIUM)
        assertTrue(savePng(heroBmp, "02_human_character_parts.png").length() > 1000L)

        // 3. Character moving horizontally across frames
        var moveProj = baseProject(frameCount = 5)
        for (fi in 0 until 5) {
            val cx = 0.18f + fi * 0.16f
            moveProj = runExec(
                moveProj,
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                    layerName = "Mover",
                    elements = listOf(
                        ArtistElementSpec(shape = "OVAL", centerX = cx, centerY = 0.38f, radius = 0.055f, filled = true, fillHex = "#34D399", colorHex = "#064E3B", characterId = "mover", partId = "head"),
                        ArtistElementSpec(shape = "RECT", points = listOf(ArtistPoint(cx - 0.045f, 0.44f), ArtistPoint(cx + 0.045f, 0.68f)), filled = true, fillHex = "#059669", colorHex = "#064E3B", characterId = "mover", partId = "body"),
                    ),
                ),
                frameIndex = fi,
            )
        }
        val strip = Bitmap.createBitmap(900, 300, Bitmap.Config.ARGB_8888)
        val stripCanvas = Canvas(strip)
        listOf(0, 2, 4).forEachIndexed { idx, fi ->
            val sub = renderWithEditorOverlay(moveProj, fi, 300, 300, SpatialGridResolution.MEDIUM)
            stripCanvas.drawBitmap(sub, idx * 300f, 0f, null)
        }
        assertTrue(savePng(strip, "03_moving_character_f1_f3_f5.png").length() > 1000L)

        // 4. Complex overlapping scene (background -> midground prop -> foreground translucent glass)
        val overlapProj = ProjectData(
            title = "Overlap Scene",
            frameCount = 1,
            backgroundColorArgb = 0xFF0F172AL,
            layers = listOf(
                LayerData(name = "Sky", frames = listOf(FrameData(elements = listOf(StrokeElement(points = listOf(NormalizedPoint(0.05f, 0.05f), NormalizedPoint(0.95f, 0.55f)), shapeKind = ShapeKind.RECT, fillColorArgb = 0xFF1E3A8AL, label = "sky"))))),
                LayerData(name = "Sun", frames = listOf(FrameData(elements = listOf(StrokeElement(points = listOf(NormalizedPoint(0.32f, 0.22f), NormalizedPoint(0.58f, 0.48f)), shapeKind = ShapeKind.OVAL, fillColorArgb = 0xFFFACC15L, label = "sun"))))),
                LayerData(name = "Mist", opacity = 0.45f, frames = listOf(FrameData(elements = listOf(StrokeElement(points = listOf(NormalizedPoint(0.20f, 0.35f), NormalizedPoint(0.80f, 0.72f)), shapeKind = ShapeKind.RECT, fillColorArgb = 0xFF38BDF8L, opacity = 0.5f, label = "mist"))))),
            ),
        )
        val overlapBmp = renderWithEditorOverlay(overlapProj, 0, 500, 500, SpatialGridResolution.MEDIUM)
        assertTrue(savePng(overlapBmp, "04_overlapping_scene.png").length() > 1000L)

        // 5. Fine details placed freely inside a single coarse cell (continuous precision proof)
        var detailProj = baseProject(frameCount = 1)
        detailProj = runExec(
            detailProj,
            ArtistNativeToolCall(
                tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                layerName = "EyeDetail",
                gridResolution = "COARSE",
                regionCells = listOf(15), // single coarse cell [0.33..0.50, 0.33..0.50]
                elements = listOf(
                    ArtistElementSpec(shape = "OVAL", centerX = 0.415f, centerY = 0.415f, radius = 0.052f, filled = true, fillHex = "#F8FAFC", colorHex = "#0F172A", strokeWidth = 0.004f, label = "eye_white"),
                    ArtistElementSpec(shape = "OVAL", centerX = 0.418f, centerY = 0.415f, radius = 0.028f, filled = true, fillHex = "#0EA5E9", colorHex = "#0369A1", strokeWidth = 0.003f, label = "iris"),
                    ArtistElementSpec(shape = "OVAL", centerX = 0.419f, centerY = 0.415f, radius = 0.012f, filled = true, fillHex = "#0F172A", colorHex = "#0F172A", label = "pupil"),
                    ArtistElementSpec(shape = "OVAL", centerX = 0.408f, centerY = 0.403f, radius = 0.007f, filled = true, fillHex = "#FFFFFF", colorHex = "#FFFFFF", label = "catchlight"),
                ),
            ),
        )
        val detailIdx = SpatialOccupancyIndex.fromProject(detailProj, 0, SpatialGridResolution.COARSE)
        val cell15 = detailIdx.occupancyForCell(15)!!
        assertEquals(4, cell15.elementCount)
        assertTrue("Expected iris/pupil/catchlight to retain sub-cell continuous centers", abs(cell15.coverageFraction) in 0.05f..0.75f)
        val detailBmp = renderWithEditorOverlay(detailProj, 0, 500, 500, SpatialGridResolution.COARSE, setOf(15))
        assertTrue(savePng(detailBmp, "05_fine_detail_inside_coarse_cell.png").length() > 1000L)
    }

    private fun renderWithEditorOverlay(
        project: ProjectData,
        frameIndex: Int,
        width: Int,
        height: Int,
        resolution: SpatialGridResolution,
        selectedCells: Set<Int> = emptySet(),
    ): Bitmap {
        val bmp = CanvasRenderer.renderProjectFrameToBitmap(project, frameIndex, width, height)
        val mutable = bmp.copy(Bitmap.Config.ARGB_8888, true)
        SpatialGridOverlayRenderer.drawOverlay(
            canvas = Canvas(mutable),
            project = project,
            frameIndex = frameIndex,
            width = width.toFloat(),
            height = height.toFloat(),
            config = SpatialGridOverlayConfig(
                enabled = true,
                showCellNumbers = true,
                resolution = resolution,
                showOccupiedCells = true,
                showSelectedRegion = selectedCells.isNotEmpty(),
                showObjectBounds = true,
                selectedCells = selectedCells,
            ),
        )
        return mutable
    }
}
