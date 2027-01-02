package com.example

import android.graphics.Bitmap
import android.graphics.Color
import com.example.ai.artist.AiArtistContextManager
import com.example.ai.artist.AiStudioInspector
import com.example.ai.artist.ArtistLayerRole
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.ArtistViewportMode
import com.example.ai.artist.director.AiVisualContextEngine
import com.example.ai.artist.spatial.SpatialContextFormatter
import com.example.ai.artist.spatial.SpatialGridResolution
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SpatialGridAiUpgradeTest {

    @Test
    fun spatialGridSection_isProtectedWithHighPriorityAndSurvivesTightCompaction() {
        val state = ArtistTaskState(
            originalRequest = "Draw an anime knight beside a castle gate",
            mainObjective = "Compose the knight and gate with grounded contact",
            identifiedIssues = (1..5).map { "Issue $it: very verbose optional diagnostic note to force compaction pressure in working memory" },
            correctionsApplied = (1..6).map { "Correction $it: verbose completed step note describing prior brushwork adjustments" },
        )
        val spatialSummary = "SPATIAL_GRID(20x20, 1000x1000, id=1..400, norm=[0..1], F1/1): occ=14/400 avg=35% | objs: knight[142,162]@(0.52,0.58); " +
            "castle_gate[20..80]@(0.50,0.45)".repeat(4)

        val sections = AiArtistContextManager.buildSections(state, spatialSummary)
        val gridSection = sections.first { it.name == "SPATIAL_GRID" }
        assertTrue("SPATIAL_GRID must be protected from dropping", gridSection.protected)
        assertEquals(5, gridSection.priority)
        assertTrue("SPATIAL_GRID cap must allow >600 chars", gridSection.body.length > 120)

        // Force tight compaction so optional sections get dropped.
        val assembly = AiArtistContextManager.assemble(sections, charBudget = 900)
        assertTrue(assembly.wasCompacted)
        assertFalse(
            "SPATIAL_GRID must never be dropped under tight compaction",
            assembly.droppedSections.contains("SPATIAL_GRID"),
        )
        assertTrue(
            "Compacted context must retain SPATIAL_GRID payload",
            assembly.text.contains("SPATIAL_GRID(20x20"),
        )
    }

    @Test
    fun resolveAdaptiveGridResolution_selectsCoarseMediumOrFineByStageAndContext() {
        // Empty canvas / background -> COARSE (6x6)
        assertEquals(
            SpatialGridResolution.COARSE,
            SpatialContextFormatter.resolveAdaptiveGridResolution(
                stageRole = ArtistLayerRole.BACKGROUND,
                stageTitle = "Sky & Horizon",
                isFrameEmpty = false,
            ),
        )
        assertEquals(
            SpatialGridResolution.COARSE,
            SpatialContextFormatter.resolveAdaptiveGridResolution(
                stageRole = ArtistLayerRole.SKETCH,
                stageTitle = "Scene Blocking",
                isFrameEmpty = true,
            ),
        )

        // General non-empty blocking/base color -> MEDIUM (10x10)
        assertEquals(
            SpatialGridResolution.MEDIUM,
            SpatialContextFormatter.resolveAdaptiveGridResolution(
                stageRole = ArtistLayerRole.BASE_COLOR,
                stageTitle = "Flat Colors",
                isFrameEmpty = false,
            ),
        )
        assertEquals(
            SpatialGridResolution.MEDIUM,
            SpatialContextFormatter.resolveAdaptiveGridResolution(
                stageRole = ArtistLayerRole.SKETCH,
                stageTitle = "Prop Placement",
                isFrameEmpty = false,
            ),
        )

        // Zoomed region, fine roles, and detail tokens -> FINE (20x20)
        assertEquals(
            SpatialGridResolution.FINE,
            SpatialContextFormatter.resolveAdaptiveGridResolution(
                stageRole = ArtistLayerRole.BASE_COLOR,
                stageTitle = "Broad Fill",
                inspectionMode = ArtistViewportMode.ZOOM_REGION,
                isFrameEmpty = false,
            ),
        )
        listOf(
            ArtistLayerRole.LINE_ART,
            ArtistLayerRole.SHADING,
            ArtistLayerRole.HIGHLIGHTS,
            ArtistLayerRole.DETAILS,
        ).forEach { role ->
            assertEquals(
                "Role $role should use FINE grid",
                SpatialGridResolution.FINE,
                SpatialContextFormatter.resolveAdaptiveGridResolution(
                    stageRole = role,
                    stageTitle = "Pass",
                    isFrameEmpty = false,
                ),
            )
        }
        listOf("Eyes & Lashes", "Character Face", "Left Hand", "Hero Weapon Blade", "Hair Strands").forEach { title ->
            assertEquals(
                "Title '$title' should use FINE grid",
                SpatialGridResolution.FINE,
                SpatialContextFormatter.resolveAdaptiveGridResolution(
                    stageRole = ArtistLayerRole.SKETCH,
                    stageTitle = title,
                    isFrameEmpty = false,
                ),
            )
        }
    }

    @Test
    fun isFrameEmpty_ignoresBackgroundFillHiddenLayersAndErasers() {
        val bgLayer = LayerData(
            id = "bg_fill",
            name = "BG",
            isBackgroundFill = true,
            frames = listOf(FrameData(elements = listOf(sampleStroke("bg_stroke")))),
        )
        val hiddenLayer = LayerData(
            id = "hidden",
            name = "Hidden",
            isVisible = false,
            frames = listOf(FrameData(elements = listOf(sampleStroke("hidden_stroke")))),
        )
        val eraserOnlyLayer = LayerData(
            id = "eraser",
            name = "Sketch",
            frames = listOf(FrameData(elements = listOf(sampleStroke("erased", isEraser = true)))),
        )
        val emptyProj = ProjectData(
            id = "p_empty",
            title = "Empty",
            frameCount = 1,
            layers = listOf(bgLayer, hiddenLayer, eraserOnlyLayer),
        )
        assertTrue(SpatialContextFormatter.isFrameEmpty(emptyProj, frameIndex = 0))

        val populatedProj = emptyProj.copy(
            layers = emptyProj.layers + LayerData(
                id = "hero",
                name = "Hero",
                frames = listOf(FrameData(elements = listOf(sampleStroke("hero_body")))),
            ),
        )
        assertFalse(SpatialContextFormatter.isFrameEmpty(populatedProj, frameIndex = 0))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun drawVisionCoordinateRuler_stampsNumberedSpatialCellsWithoutMutatingSource() {
        val source = Bitmap.createBitmap(320, 320, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.WHITE)

        listOf(
            SpatialGridResolution.COARSE,
            SpatialGridResolution.MEDIUM,
            SpatialGridResolution.FINE,
        ).forEach { res ->
            val stamped = AiStudioInspector.drawVisionCoordinateRuler(
                source = source,
                showSpatialCells = true,
                spatialResolution = res,
            )
            assertNotSame("Must return disposable copy for $res", source, stamped)
            assertTrue("Copy must be mutable for $res", stamped.isMutable)

            var changedPixels = 0
            for (y in 0 until stamped.height step 4) {
                for (x in 0 until stamped.width step 4) {
                    if (source.getPixel(x, y) != Color.WHITE) {
                        throw AssertionError("Source bitmap must never be mutated")
                    }
                    if (stamped.getPixel(x, y) != source.getPixel(x, y)) {
                        changedPixels++
                    }
                }
            }
            assertTrue("Expected visible ruler/cell overlay pixels for $res, got $changedPixels", changedPixels > 50)
            stamped.recycle()
        }
        source.recycle()
    }

    @Test
    fun buildProviderVisualContext_adaptsSpatialGridDimensionsByStage() {
        val populatedProj = ProjectData(
            id = "p_grid",
            title = "Grid Test",
            aspectRatio = 1f,
            frameCount = 2,
            layers = listOf(
                LayerData(
                    id = "layer_main",
                    name = "Character",
                    frames = listOf(
                        FrameData(elements = listOf(sampleStroke("torso"))),
                        FrameData(elements = emptyList()),
                    ),
                ),
            ),
        )

        val lineArtCtx = AiVisualContextEngine.buildProviderVisualContext(
            project = populatedProj,
            frameIndex = 0,
            projectRevision = 1L,
            targetLayerId = "layer_main",
            requestedMode = ArtistViewportMode.FULL_CANVAS,
            supportsVision = false,
            lastSentSignature = null,
            stageRole = ArtistLayerRole.LINE_ART,
            stageTitle = "Clean Ink Pass",
        )
        assertTrue(
            "Expected FINE 20x20 grid for LINE_ART, got: ${lineArtCtx.structuredGeometrySummary}",
            lineArtCtx.structuredGeometrySummary.contains("SPATIAL_GRID(20x20"),
        )

        val bgCtx = AiVisualContextEngine.buildProviderVisualContext(
            project = populatedProj,
            frameIndex = 0,
            projectRevision = 1L,
            targetLayerId = "layer_main",
            requestedMode = ArtistViewportMode.FULL_CANVAS,
            supportsVision = false,
            lastSentSignature = null,
            stageRole = ArtistLayerRole.BACKGROUND,
            stageTitle = "Backdrop Wash",
        )
        assertTrue(
            "Expected COARSE 6x6 grid for BACKGROUND, got: ${bgCtx.structuredGeometrySummary}",
            bgCtx.structuredGeometrySummary.contains("SPATIAL_GRID(6x6"),
        )

        val baseColorCtx = AiVisualContextEngine.buildProviderVisualContext(
            project = populatedProj,
            frameIndex = 0,
            projectRevision = 1L,
            targetLayerId = "layer_main",
            requestedMode = ArtistViewportMode.FULL_CANVAS,
            supportsVision = false,
            lastSentSignature = null,
            stageRole = ArtistLayerRole.BASE_COLOR,
            stageTitle = "Flat Fill",
        )
        assertTrue(
            "Expected MEDIUM 10x10 grid for non-empty BASE_COLOR, got: ${baseColorCtx.structuredGeometrySummary}",
            baseColorCtx.structuredGeometrySummary.contains("SPATIAL_GRID(10x10"),
        )
    }

    private fun sampleStroke(id: String, isEraser: Boolean = false) = StrokeElement(
        id = id,
        colorArgb = 0xFF000000L,
        strokeWidthNorm = 0.01f,
        isEraser = isEraser,
        points = listOf(
            NormalizedPoint(0.25f, 0.25f),
            NormalizedPoint(0.75f, 0.75f),
        ),
    )
}
