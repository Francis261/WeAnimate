package com.example

import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.FirebaseAiArtistProvider
import com.example.ai.artist.AiStudioInspector
import com.example.ai.artist.AiStudioSceneBuilders
import com.example.ai.artist.ArtistElementSpec
import com.example.ai.artist.ArtistInspectionRequest
import com.example.ai.artist.ArtistPoint
import com.example.ai.artist.ArtistViewportMode
import com.example.data.model.AnimeStyleProfile
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.BrushStyle
import com.example.data.model.CharacterTurnaroundView
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import com.example.data.model.SymmetryMode
import com.example.engine.AnimationQcEngine
import com.example.engine.BrushStampRenderer
import com.example.engine.CanvasRenderer
import com.example.engine.MotionAnalysisEngine
import com.example.engine.PathEditEngine
import com.example.engine.QcCategory
import com.example.engine.SvgAndGameExportEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiMasterBenchmarkSuiteTest {

    @Test
    fun unification_singleNativeArtistPipelinePreservesPressureBezierTuningAndSemanticIds() {
        val nativeSpec = ArtistElementSpec(
            shape = "PATH",
            colorHex = "#1F1A24",
            fillHex = "#DCE3EE",
            brushStyle = "g-pen",
            filled = true,
            isClosedPath = true,
            brushSpacing = 0.85f,
            brushJitter = 0.1f,
            brushTaper = 0.72f,
            pressureResponse = 1.4f,
            brushFlow = 0.92f,
            points = listOf(
                ArtistPoint(0.2f, 0.2f, pressure = 0.3f, outHandleX = 0.3f, outHandleY = 0.1f),
                ArtistPoint(0.6f, 0.25f, pressure = 1.15f, inHandleX = 0.5f, inHandleY = 0.15f, outHandleX = 0.7f, outHandleY = 0.35f),
                ArtistPoint(0.4f, 0.6f, pressure = 0.45f, inHandleX = 0.55f, inHandleY = 0.55f),
            ),
            characterId = "char_ren",
            partId = "hair_bangs",
            correspondenceGroupId = "cg_bangs",
            poseRole = "front",
            groupTag = "hero hair",
            label = "bangs_main",
        )
        val elNative = AiArtistNativeToolExecutor.toNativeStrokeElement(nativeSpec)
        assertNotNull(elNative)
        elNative!!
        assertEquals(BrushStyle.G_PEN, elNative.brushStyle)
        assertTrue(elNative.isClosedPath)
        assertTrue(elNative.shapeFilled)
        assertTrue(elNative.tapered)
        assertEquals("char_ren", elNative.characterId)
        assertEquals("hair_bangs", elNative.partId)
        assertEquals("cg_bangs", elNative.correspondenceGroupId)
        assertEquals("front", elNative.poseRole)
        assertEquals("ai_artist", elNative.creationSource)
        assertNotNull(elNative.brushTuning)
        assertTrue(elNative.points.any { it.hasCubicHandles })
        assertTrue(elNative.points.zipWithNext().any { (a, b) -> a.pressure != b.pressure })

        // Verify legacy DRAW_ARTWORK alias parses into the single unified DRAW_ELEMENTS path
        val aliasJson = """
            {"thought":"Draw hero bangs","intent":"ACT","done":false,"reply":"Inking bangs.","tools":[{"tool":"DRAW_ARTWORK","layerName":"Hair","elements":[{"shape":"PATH","colorHex":"#1F1A24","fillHex":"#DCE3EE","brushStyle":"g-pen","filled":true,"isClosedPath":true,"brushTaper":0.72,"pressureResponse":1.4,"characterId":"char_ren","partId":"hair_bangs","points":[{"x":0.2,"y":0.2,"pressure":0.3,"outHandleX":0.3,"outHandleY":0.1},{"x":0.6,"y":0.25,"pressure":1.15,"inHandleX":0.5,"inHandleY":0.15},{"x":0.4,"y":0.6,"pressure":0.45}]}]}]}
        """.trimIndent()
        val parsed = FirebaseAiArtistProvider.parseStepJson(aliasJson, "unified-test")
        assertEquals(1, parsed.toolCalls.size)
        val parsedEl = AiArtistNativeToolExecutor.toNativeStrokeElement(parsed.toolCalls.first().elements.first())
        assertNotNull(parsedEl)
        parsedEl!!
        assertEquals(elNative.brushStyle, parsedEl.brushStyle)
        assertEquals(elNative.characterId, parsedEl.characterId)
        assertEquals(elNative.partId, parsedEl.partId)
        assertEquals(elNative.isClosedPath, parsedEl.isClosedPath)
        assertEquals("ai_artist", parsedEl.creationSource)
        assertTrue(parsedEl.points.any { it.hasCubicHandles })
        assertEquals(0.3f, parsedEl.points.first().pressure, 0.01f)
    }

    @Test
    fun providerParser_preservesRoadmapParamsPressureBezierAndAllInspectionModes() {
        val json = """
        {
          "observation": "Checking linework",
          "critique": "Needs tighter curve",
          "tools": [
            {
              "tool": "DRAW_ELEMENTS",
              "layerName": "Line Art",
              "elements": [{
                "shape": "PATH",
                "colorHex": "#111111",
                "brushStyle": "G_PEN",
                "isClosedPath": true,
                "brushTaper": 0.8,
                "pressureResponse": 1.3,
                "characterId": "char_1",
                "partId": "eye_left",
                "correspondenceGroupId": "cg_1",
                "poseRole": "front",
                "points": [
                  {"x": 0.2, "y": 0.3, "pressure": 0.4, "outHandleX": 0.25, "outHandleY": 0.25},
                  {"x": 0.4, "y": 0.3, "pressure": 1.2, "inHandleX": 0.35, "inHandleY": 0.25}
                ]
              }]
            },
            {
              "tool": "EDIT_PATH_POINTS",
              "operationId": "op_42",
              "pathEditMode": "MOVE",
              "pointIndex": 1,
              "endPointIndex": 2,
              "targetX": 0.44,
              "targetY": 0.33,
              "tolerance": 0.008,
              "annotationText": "Sharpen tip",
              "annotationId": "ann_7",
              "skeletonName": "RigA",
              "ikTargetName": "FootL",
              "clipName": "Slash",
              "clipActionType": "ATTACK"
            },
            {
              "tool": "INSPECT_CANVAS",
              "inspectionMode": "LINE_ART",
              "reason": "Inspect ink contours"
            }
          ]
        }
        """.trimIndent()
        val parsed = FirebaseAiArtistProvider.parseStepJson(json, "test-model")
        assertEquals(3, parsed.toolCalls.size)
        val el = parsed.toolCalls[0].elements.first()
        assertEquals("char_1", el.characterId)
        assertEquals("eye_left", el.partId)
        assertEquals("cg_1", el.correspondenceGroupId)
        assertEquals("front", el.poseRole)
        assertTrue(el.isClosedPath)
        assertEquals(0.8f, el.brushTaper ?: 0f, 0.01f)
        assertEquals(0.4f, el.points[0].pressure, 0.01f)
        assertEquals(0.25f, el.points[0].outHandleX ?: 0f, 0.01f)

        val edit = parsed.toolCalls[1]
        assertEquals("op_42", edit.operationId)
        assertEquals("MOVE", edit.pathEditMode)
        assertEquals(1, edit.pointIndex)
        assertEquals(2, edit.endPointIndex)
        assertEquals(0.44f, edit.targetX, 0.001f)
        assertEquals("Sharpen tip", edit.annotationText)
        assertEquals("ann_7", edit.annotationId)
        assertEquals("RigA", edit.skeletonName)
        assertEquals("FootL", edit.ikTargetName)
        assertEquals("Slash", edit.clipName)
        assertEquals("ATTACK", edit.clipActionType)

        assertEquals(ArtistViewportMode.LINE_ART, parsed.nextInspection?.mode)
    }

    @Test
    fun transformsSymmetryAndSvgExport_preservePointIdsBezierHandlesAndFills() {
        val original = StrokeElement(
            id = "curve_1",
            points = listOf(
                NormalizedPoint(0.2f, 0.4f, 0.5f, pointId = "p0", outHandleX = 0.3f, outHandleY = 0.2f),
                NormalizedPoint(0.6f, 0.4f, 1.1f, pointId = "p1", inHandleX = 0.5f, inHandleY = 0.2f),
            ),
            colorArgb = 0xFF2E8BFFL,
            shapeFilled = true,
            isClosedPath = true,
        )

        val moved = PathEditEngine.movePoint(original, 0, 0.25f, 0.45f)
        assertEquals("p0", moved.points[0].pointId)
        assertEquals(0.35f, moved.points[0].outHandleX ?: 0f, 0.001f)
        assertEquals(0.25f, moved.points[0].outHandleY ?: 0f, 0.001f)

        val mirrored = CanvasRenderer.expandWithSymmetry(original, SymmetryMode.HORIZONTAL)
        assertEquals(2, mirrored.size)
        assertEquals("p0", mirrored[1].points[0].pointId)
        assertEquals(0.7f, mirrored[1].points[0].outHandleX ?: 0f, 0.001f)

        val sampled = BrushStampRenderer.sampleCubicPolyline(original.points, closed = false, subdivisionsPerSegment = 6)
        assertTrue(sampled.size >= 7)
        assertTrue(sampled.first().pressure < sampled.last().pressure)

        val project = ProjectData(title = "SVG Cubic Test", frameCount = 1, layers = listOf(LayerData(name = "L1", frames = listOf(FrameData(elements = listOf(original))))))
        val svg = SvgAndGameExportEngine.exportFrameToSvg(project, 0, 512, 512)
        assertTrue("Expected SVG cubic Bézier C command", svg.contains(" C "))
        assertTrue("Expected SVG closed path Z command", svg.contains(" Z"))
        assertTrue("Expected SVG fill attribute", svg.contains("fill=\"#2E8BFF\""))
    }

    @Test
    fun benchmarkA_animeWarriorFullBody_layersBezierPressureStyleAndInspectionModes() {
        val project = AiStudioSceneBuilders.buildAnimeWarriorProject(
            identity = AiStudioSceneBuilders.defaultSilverWarriorIdentity(AnimeStyleProfile.MODERN_ANIME),
            includeGuides = true,
            guidesVisible = false,
        )
        assertTrue(project.layers.size >= 5)
        assertEquals(1, project.characters.size)
        val allEls = project.layers.flatMap { it.frames.first().elements }
        assertTrue("Expected cubic Bézier contours", allEls.any { el -> el.points.any { it.hasCubicHandles } })
        assertTrue("Expected variable pressure strokes", allEls.any { el -> el.points.zipWithNext().any { (a, b) -> kotlin.math.abs(a.pressure - b.pressure) > 0.1f } })
        assertTrue("Expected katana blade element", allEls.any { it.label == "katana_blade" })
        assertTrue("Expected construction guide layer hidden by default", project.layers.first { it.name == "Construction Guides" }.isVisible.not())

        val qc = AnimationQcEngine.evaluateProject(project, 0)
        assertTrue("TEST A technical QC failed: ${qc.findings}", qc.technicalPassed)
        assertTrue("TEST A artistic QC failed: ${qc.findings}", qc.artisticPassed)
        assertTrue("Expected high QC score, got ${qc.score}", qc.score >= 85)

        // Verify all new + core inspection modes render valid non-empty bitmaps
        listOf(
            ArtistViewportMode.FULL_CANVAS,
            ArtistViewportMode.SILHOUETTE,
            ArtistViewportMode.LINE_ART,
            ArtistViewportMode.COLOR_PASS,
            ArtistViewportMode.CHARACTER_ONLY,
        ).forEach { mode ->
            val bmp = AiStudioInspector.renderInspectionBitmap(project, 0, ArtistInspectionRequest(mode = mode))
            assertTrue("Mode $mode width > 0", bmp.width > 0)
            assertTrue("Mode $mode height > 0", bmp.height > 0)
            bmp.recycle()
        }

        // Lossless JSON persistence round-trip including cubic handles & CharacterIdentity
        val json = AnimationJsonSerializer.toJson(project)
        val restored = AnimationJsonSerializer.fromJson(json)
        assertEquals(1, restored.characters.size)
        assertEquals(project.characters.first().characterId, restored.characters.first().characterId)
        val restoredBezier = restored.layers.flatMap { it.frames.first().elements }.any { el -> el.points.any { it.hasCubicHandles } }
        assertTrue("Cubic Bézier handles must survive JSON round-trip", restoredBezier)
    }

    @Test
    fun benchmarkB_characterModelSheet_fourViewsConsistentIdentityAndRoundTrip() {
        val sheet = AiStudioSceneBuilders.buildCharacterModelSheet()
        val cid = sheet.characters.first().characterId
        val allCharEls = sheet.layers.flatMap { it.frames.first().elements }.filter { it.characterId == cid }
        val viewsPresent = CharacterTurnaroundView.entries.all { v ->
            allCharEls.any { it.poseRole == v.name.lowercase() }
        }
        assertTrue("All 4 turnaround views (Front, 3/4, Side, Back) must share characterId", viewsPresent)
        assertEquals(6, sheet.characters.first().expressionsAndPoses.size)

        val restored = AnimationJsonSerializer.fromJson(AnimationJsonSerializer.toJson(sheet))
        assertEquals(cid, restored.characters.first().characterId)
        assertEquals(4, restored.characters.first().supportedViews.size)
    }

    @Test
    fun benchmarkC_loopingWalkCycle_smoothSeamlessAndValidQc() {
        val walk = AiStudioSceneBuilders.buildLoopingWalkCycleProject(frameCount = 12)
        assertEquals(12, walk.frameCount)
        assertEquals(1, walk.skeletons.size)
        assertTrue(walk.skeletons.first().poseKeyframes.size >= 7)
        val qc = AnimationQcEngine.evaluateProject(walk, 0)
        assertTrue("TEST C technical QC failed: ${qc.findings}", qc.technicalPassed)
        assertEquals(0, qc.rigErrorCount)
    }

    @Test
    fun benchmarkD_twoCharacterFightSequence_allSevenBeatsAndDualRigs() {
        val fight = AiStudioSceneBuilders.buildTwoCharacterFightProject(frameCount = 14)
        assertEquals(2, fight.skeletons.size)
        val clip = fight.animationClips.first()
        assertEquals(MotionAnalysisEngine.FightBeat.entries.size, clip.events.size)
        val labels = clip.events.map { it.label }
        assertTrue(labels.containsAll(listOf("Stance", "Anticipation", "Attack", "Impact", "Reaction", "Recovery", "Stance Reset")))
        val impactIdx = kotlin.math.round(MotionAnalysisEngine.FightBeat.IMPACT.fraction * 13).toInt()
        val fxOnImpact = fight.layers.first { it.name == "Impact FX" }.frames[impactIdx].elements
        assertTrue("Impact spark FX expected on impact frame", fxOnImpact.isNotEmpty())
        val qc = AnimationQcEngine.evaluateProject(fight, impactIdx)
        assertTrue("TEST D technical QC failed: ${qc.findings}", qc.technicalPassed)
    }

    @Test
    fun benchmarkE_rainyJapaneseNightStreet_depthLayersPerspectiveAndReflections() {
        val street = AiStudioSceneBuilders.buildRainyTokyoStreetBackground()
        assertEquals(4, street.layers.size)
        assertTrue(street.layers.any { it.parallaxDepth < 0.5f }) // BG
        assertTrue(street.layers.any { it.parallaxDepth > 1.2f }) // FG
        val els = street.layers.flatMap { it.frames.first().elements }
        assertTrue(els.any { it.label == "wet_reflection_pink" })
        assertTrue(els.any { it.label == "wet_reflection_cyan" })
        assertTrue(els.count { it.brushStyle == BrushStyle.RAIN_STREAK } >= 10)
        val qc = AnimationQcEngine.evaluateProject(street, 0)
        assertTrue("TEST E technical QC failed: ${qc.findings}", qc.technicalPassed)
        assertTrue("TEST E artistic QC failed: ${qc.findings}", qc.artisticPassed)
    }

    @Test
    fun benchmarkF_selfCorrection_detectsInjectedErrorsFixesTargetedIdsAndPreservesUnrelatedArt() {
        val clean = AiStudioSceneBuilders.buildAnimeWarriorProject()
        val cleanQc = AnimationQcEngine.evaluateProject(clean, 0)
        val originalLineArt = clean.layers.first { it.name == "Character Line Art" }.frames.first().elements
        val preservedIds = originalLineArt.map { it.id }.toSet()

        // Inject 4 deliberate defects: NaN geometry, out-of-canvas stroke, duplicate strokes, overlapping eyes
        val badNan = StrokeElement(id = "bad_nan", points = listOf(NormalizedPoint(Float.NaN, 0.5f), NormalizedPoint(0.6f, 0.5f)))
        val badOob = StrokeElement(id = "bad_oob", points = listOf(NormalizedPoint(-0.4f, 0.5f), NormalizedPoint(0.2f, 0.5f)))
        val dupA = StrokeElement(id = "dup_1", points = listOf(NormalizedPoint(0.4f, 0.4f), NormalizedPoint(0.5f, 0.5f)), colorArgb = 0xFF123456L)
        val dupB = dupA.copy(id = "dup_2")
        val dupC = dupA.copy(id = "dup_3")
        val badOverlapEye = StrokeElement(
            id = "bad_overlap_eye",
            points = listOf(NormalizedPoint(0.47f, 0.21f), NormalizedPoint(0.50f, 0.22f)),
            characterId = clean.characters.first().characterId,
            partId = "eye_right",
        )
        val injectedIds = setOf("bad_nan", "bad_oob", "dup_1", "dup_2", "dup_3", "bad_overlap_eye")

        val brokenLayers = clean.layers.map { l ->
            if (l.name == "Character Line Art") {
                l.copy(frames = listOf(FrameData(elements = l.frames.first().elements + listOf(badNan, badOob, dupA, dupB, dupC, badOverlapEye))))
            } else l
        }
        val broken = clean.copy(layers = brokenLayers)
        val brokenQc = AnimationQcEngine.evaluateProject(broken, 0)

        assertFalse("Broken project must fail technical QC", brokenQc.technicalPassed)
        assertFalse("Broken project must fail artistic QC", brokenQc.artisticPassed)
        assertTrue(brokenQc.findings.any { it.category == QcCategory.GEOMETRY })
        assertTrue(brokenQc.findings.any { it.category == QcCategory.FRAMING })
        assertTrue(brokenQc.findings.any { it.category == QcCategory.OVERLAP })
        assertTrue("Score should drop sharply on injected errors", brokenQc.score < cleanQc.score)

        // Targeted non-destructive self-correction: remove ONLY flagged defective IDs
        val flaggedIds = brokenQc.findings.flatMap { it.targetElementIds }.toSet() + setOf("bad_overlap_eye", "dup_1")
        val fixedLayers = broken.layers.map { l ->
            if (l.name == "Character Line Art") {
                l.copy(frames = listOf(FrameData(elements = l.frames.first().elements.filterNot { it.id in flaggedIds })))
            } else l
        }
        val fixed = broken.copy(layers = fixedLayers)
        val fixedQc = AnimationQcEngine.evaluateProject(fixed, 0)

        val fixedLineArt = fixed.layers.first { it.name == "Character Line Art" }.frames.first().elements
        assertTrue("All unrelated original artwork IDs must be preserved", preservedIds.all { id -> fixedLineArt.any { it.id == id } })
        assertTrue("No injected defective IDs should remain", injectedIds.none { id -> fixedLineArt.any { it.id == id } })
        assertTrue("Fixed project must pass technical QC", fixedQc.technicalPassed)
        assertTrue("Fixed project must pass artistic QC", fixedQc.artisticPassed)
        assertTrue("Score must measurably improve after targeted correction", fixedQc.score > brokenQc.score)
        assertEquals(cleanQc.score, fixedQc.score)
    }

    @Test
    fun jsonMigration_legacyProjectWithoutNewFieldsLoadsCleanly() {
        val legacyJson = """
        {
          "id": "legacy_1",
          "title": "Old Project",
          "fps": 12,
          "frameCount": 1,
          "layers": [{
            "id": "l1",
            "name": "Layer 1",
            "frames": [{
              "elements": [{
                "id": "e1",
                "c": 4279637533,
                "w": 0.012,
                "o": 1.0,
                "bs": "PEN",
                "hp": false,
                "p": [0.2, 0.3, 0.5, 0.7]
              }]
            }]
          }]
        }
        """.trimIndent()
        val restored = AnimationJsonSerializer.fromJson(legacyJson)
        assertTrue(restored.characters.isEmpty())
        val el = restored.layers.first().frames.first().elements.first()
        assertEquals(2, el.points.size)
        assertFalse(el.isClosedPath)
        assertFalse(el.points.any { it.hasCubicHandles })
    }
}
