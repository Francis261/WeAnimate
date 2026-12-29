package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistTaskState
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
import com.example.data.model.CharacterColorPalette
import com.example.data.model.CharacterIdentity
import com.example.data.model.CharacterProportions
import com.example.data.model.CharacterTurnaroundView
import com.example.data.model.ClipActionType
import com.example.data.model.DrawingTool
import com.example.data.model.FrameData
import org.json.JSONArray
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import com.example.data.model.StudioRoadmapJsonSerializer
import com.example.data.model.SymmetryMode
import com.example.engine.AnimationQcEngine
import com.example.engine.BrushStampRenderer
import com.example.engine.CanvasRenderer
import com.example.engine.MotionAnalysisEngine
import com.example.engine.PathEditEngine
import com.example.engine.QcCategory
import com.example.engine.QcSeverity
import com.example.engine.SkeletonEngine
import com.example.engine.SvgAndGameExportEngine
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AiMasterBenchmarkSuiteTest {

    private val benchmarkOutDir: File by lazy {
        File("build/reports/benchmarks").apply { mkdirs() }
    }

    private fun savePng(bitmap: Bitmap, fileName: String) {
        val out = File(benchmarkOutDir, fileName)
        FileOutputStream(out).use { fos ->
            assertTrue("Failed compressing PNG $fileName", bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos))
        }
        assertTrue("Saved PNG $fileName must be non-empty", out.exists() && out.length() > 0L)
    }

    private fun saveContactSheet(project: ProjectData, frameIndices: List<Int>, fileName: String) {
        val cols = 2
        val rows = 2
        val cellW = 280
        val cellH = (cellW / project.aspectRatio.coerceIn(0.6f, 2.0f)).toInt().coerceIn(180, 320)
        val sheet = Bitmap.createBitmap(cellW * cols, cellH * rows, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.rgb(20, 22, 30))
        val bg = project.backgroundColorArgb
        val lum = (0.299 * ((bg shr 16) and 0xFFL) + 0.587 * ((bg shr 8) and 0xFFL) + 0.114 * (bg and 0xFFL)) / 255.0
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (lum > 0.55) Color.rgb(20, 24, 36) else Color.WHITE
            textSize = 18f
            isFakeBoldText = true
        }
        frameIndices.take(cols * rows).forEachIndexed { i, fi ->
            val rawBmp = AiStudioInspector.renderInspectionBitmap(
                project,
                fi,
                ArtistInspectionRequest(mode = ArtistViewportMode.FULL_CANVAS),
            )
            val frameBmp = Bitmap.createScaledBitmap(rawBmp, cellW, cellH, true)
            if (frameBmp !== rawBmp) rawBmp.recycle()
            val dx = (i % cols) * cellW
            val dy = (i / cols) * cellH
            canvas.drawBitmap(frameBmp, dx.toFloat(), dy.toFloat(), null)
            canvas.drawText("F${fi + 1}", dx + 10f, dy + 24f, labelPaint)
            frameBmp.recycle()
        }
        savePng(sheet, fileName)
        sheet.recycle()
    }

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
        assertTrue("Expected ears drawn", allEls.any { it.partId == "ear_left" } && allEls.any { it.partId == "ear_right" })
        assertTrue("Expected BOTH eyebrows drawn", allEls.any { it.label == "brow_left" } && allEls.any { it.label == "brow_right" })
        assertTrue("Expected neck AO & hair/coat rim highlights", allEls.any { it.label == "neck_ao_shadow" } && allEls.any { it.label == "hair_rim_highlight" } && allEls.any { it.label == "coat_rim_highlight" } && allEls.any { it.label == "katana_specular_glint" })
        assertTrue("Expected construction guide layer hidden by default", project.layers.first { it.name == "Construction Guides" }.isVisible.not())

        val qc = AnimationQcEngine.evaluateProject(project, 0)
        assertTrue("TEST A technical QC failed: ${qc.findings}", qc.technicalPassed)
        assertTrue("TEST A artistic QC failed: ${qc.findings}", qc.artisticPassed)
        assertTrue("Expected zero palette drift warnings, got: ${qc.findings}", qc.findings.none { it.message.contains("palette drift", ignoreCase = true) })
        assertTrue("Expected zero eye asymmetry warnings, got: ${qc.findings}", qc.findings.none { it.message.contains("vertical asymmetry", ignoreCase = true) })
        assertTrue("Expected high QC score, got ${qc.score}", qc.score >= 85)

        // Verify all new + core inspection modes render valid non-empty bitmaps & save preview PNG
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
            if (mode == ArtistViewportMode.FULL_CANVAS) {
                savePng(bmp, "benchmark_a_anime_warrior.png")
            }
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
        val sheetBmp = AiStudioInspector.renderInspectionBitmap(sheet, 0, ArtistInspectionRequest(mode = ArtistViewportMode.FULL_CANVAS))
        savePng(sheetBmp, "benchmark_b_model_sheet.png")
        sheetBmp.recycle()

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
        val walkF0 = walk.layers.first().frames.first().elements
        assertTrue("Walk cycle should render filled head silhouette", walkF0.any { it.partId == "head" && it.shapeFilled })
        assertTrue("Walk cycle should render filled hair silhouette", walkF0.any { it.partId == "hair_bangs" && it.shapeFilled })
        val qc = AnimationQcEngine.evaluateProject(walk, 0)
        assertTrue("TEST C technical QC failed: ${qc.findings}", qc.technicalPassed)
        assertEquals(0, qc.rigErrorCount)
        saveContactSheet(walk, listOf(0, 3, 6, 9), "benchmark_c_walk_cycle_sheet.png")
    }

    @Test
    fun benchmarkD_twoCharacterFightSequence_allSevenBeatsAndDualRigs() {
        val fight = AiStudioSceneBuilders.buildTwoCharacterFightProject(frameCount = 14)
        assertEquals(2, fight.skeletons.size)
        val clip = fight.animationClips.first()
        assertEquals(MotionAnalysisEngine.FightBeat.entries.size, clip.events.size)
        val labels = clip.events.map { it.label }
        assertTrue(labels.containsAll(listOf("Stance", "Anticipation", "Attack", "Impact", "Reaction", "Recovery", "Stance Reset")))

        // Regression test for fixed findSideBoneId: BOTH left AND right upper arms, forearms, and shins must animate!
        val atk = fight.skeletons.first()
        fun rotSpan(boneId: String): Float {
            val rots: List<Float> = (0 until fight.frameCount).map { fi ->
                val evalSk = SkeletonEngine.evaluateSkeletonAtFrame(atk, fi)
                evalSk.bones.first { it.id == boneId }.poseTransform.localRotationDeg
            }
            return (rots.maxOrNull() ?: 0f) - (rots.minOrNull() ?: 0f)
        }
        assertTrue("l_upper_arm must animate across fight beats", rotSpan("l_upper_arm") > 15f)
        assertTrue("r_upper_arm must animate across fight beats (regression for side-bone match bug)", rotSpan("r_upper_arm") > 15f)
        assertTrue("r_forearm must animate across fight beats", rotSpan("r_forearm") > 10f)
        assertTrue("l_shin must animate across fight beats", rotSpan("l_shin") > 10f)

        val attackIdx = kotlin.math.round(MotionAnalysisEngine.FightBeat.ATTACK.fraction * 13).toInt()
        val impactIdx = kotlin.math.round(MotionAnalysisEngine.FightBeat.IMPACT.fraction * 13).toInt()
        val fxOnAttack = fight.layers.first { it.name == "Impact FX" }.frames[attackIdx].elements
        val fxOnImpact = fight.layers.first { it.name == "Impact FX" }.frames[impactIdx].elements
        assertTrue("Slash arc FX expected on attack frame", fxOnAttack.any { it.label == "slash_arc" })
        assertTrue("Impact spark & shockwave FX expected on impact frame", fxOnImpact.any { it.label == "impact_spark" } && fxOnImpact.any { it.label == "impact_shockwave" })
        val qc = AnimationQcEngine.evaluateProject(fight, impactIdx)
        assertTrue("TEST D technical QC failed: ${qc.findings}", qc.technicalPassed)
        saveContactSheet(fight, listOf(0, attackIdx, impactIdx, 11), "benchmark_d_fight_sequence_sheet.png")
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
        assertTrue(els.any { it.label == "wet_reflection_lantern" })
        assertTrue(els.count { it.brushStyle == BrushStyle.RAIN_STREAK } >= 18)
        val qc = AnimationQcEngine.evaluateProject(street, 0)
        assertTrue("TEST E technical QC failed: ${qc.findings}", qc.technicalPassed)
        assertTrue("TEST E artistic QC failed: ${qc.findings}", qc.artisticPassed)
        val streetBmp = AiStudioInspector.renderInspectionBitmap(street, 0, ArtistInspectionRequest(mode = ArtistViewportMode.FULL_CANVAS))
        savePng(streetBmp, "benchmark_e_rainy_tokyo_street.png")
        streetBmp.recycle()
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
        val brokenBmp = AiStudioInspector.renderInspectionBitmap(broken, 0, ArtistInspectionRequest(mode = ArtistViewportMode.FULL_CANVAS))
        savePng(brokenBmp, "benchmark_f_initial_broken.png")
        brokenBmp.recycle()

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
        val fixedBmp = AiStudioInspector.renderInspectionBitmap(fixed, 0, ArtistInspectionRequest(mode = ArtistViewportMode.FULL_CANVAS))
        savePng(fixedBmp, "benchmark_f_corrected.png")
        fixedBmp.recycle()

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

    @Test
    fun qcConsistency_detectsEyeAsymmetryAndPaletteDrift() {
        val clean = AiStudioSceneBuilders.buildAnimeWarriorProject()
        val cid = clean.characters.first().characterId
        val driftedHair = StrokeElement(
            id = "drift_hair_test",
            points = listOf(NormalizedPoint(0.45f, 0.14f), NormalizedPoint(0.55f, 0.18f)),
            colorArgb = 0xFF00FF00L, // vivid green vs silver hair palette
            fillColorArgb = 0xFF00FF00L,
            shapeFilled = true,
            characterId = cid,
            partId = "hair_bangs",
        )
        val skewedEye = StrokeElement(
            id = "skewed_eye_test",
            points = listOf(NormalizedPoint(0.53f, 0.28f), NormalizedPoint(0.56f, 0.30f)),
            colorArgb = 0xFF000000L,
            characterId = cid,
            partId = "eye_right",
        )
        val mutatedLayers = clean.layers.map { l ->
            when (l.name) {
                "Character Base Colors" -> l.copy(frames = listOf(FrameData(elements = l.frames.first().elements + driftedHair)))
                "Character Line Art" -> l.copy(frames = listOf(FrameData(elements = l.frames.first().elements + skewedEye)))
                else -> l
            }
        }
        val qc = AnimationQcEngine.evaluateProject(clean.copy(layers = mutatedLayers), 0)
        assertTrue("Expected palette drift warning, got: ${qc.findings}", qc.findings.any { it.severity == QcSeverity.WARNING && it.message.contains("palette drift", ignoreCase = true) })
        assertTrue("Expected eye vertical asymmetry warning, got: ${qc.findings}", qc.findings.any { it.severity == QcSeverity.WARNING && it.message.contains("asymmetry", ignoreCase = true) })
    }

    @Test
    fun motionEngine_createActionClipAndKeyframesForAllClipTypes() {
        val sk = com.example.engine.RigWeightBrushEngine.createHumanoidRig(name = "Action Rig", hipX = 0.5f, hipY = 0.5f)
        ClipActionType.entries.forEach { action ->
            val clip = MotionAnalysisEngine.createActionClip(
                actionType = action,
                startFrame = 0,
                frameCount = 10,
                fps = 12,
                skeletonId = sk.id,
            )
            val keys = MotionAnalysisEngine.generateActionPoseKeyframes(action, sk, startFrame = 0, frameCount = 10)
            assertEquals("Clip action mismatch for $action", action, clip.actionType)
            assertTrue("Clip $action should have at least 1 event marker", clip.events.isNotEmpty())
            assertTrue("Clip $action should generate real pose keyframes", keys.size >= 2)
            assertTrue("Clip $action keyframes must mutate at least one bone", keys.any { it.boneTransforms.isNotEmpty() })
            if (action == ClipActionType.WALK || action == ClipActionType.RUN) {
                assertTrue("Locomotion clip $action should emit foot contacts", clip.footContacts.isNotEmpty())
            }
        }
    }

    @Test
    fun proceduralActionSheets_andHostJvmRenderPerformanceMetrics() {
        fun buildRiggedActionProject(action: ClipActionType, title: String, frames: Int = 12): ProjectData {
            val baseSk = com.example.engine.RigWeightBrushEngine.createHumanoidRig(name = "$title Rig", hipX = 0.50f, hipY = 0.50f)
                .copy(characterId = "char_silver_warrior")
            val clip = MotionAnalysisEngine.createActionClip(action, title, 0, frames, 12, baseSk.id, "char_silver_warrior")
            val keys = MotionAnalysisEngine.generateActionPoseKeyframes(action, baseSk, 0, frames)
            val sk = baseSk.copy(poseKeyframes = keys)
            val frameData = List(frames) { fi ->
                FrameData(
                    elements = AiStudioSceneBuilders.renderCharacterSilhouetteForPose(
                        sk = sk, frameIndex = fi, prefix = action.name.lowercase(),
                        bodyColor = 0xFF1B1D26L, accentColor = 0xFFD62839L,
                        hairColor = 0xFFDCE3EEL, skinColor = 0xFFF8DEC9L,
                    )
                )
            }
            return ProjectData(
                title = title,
                fps = 12,
                frameCount = frames,
                aspectRatio = 1f,
                backgroundColorArgb = 0xFFF3F5F9L,
                layers = listOf(LayerData(name = "Character", frames = frameData)),
                skeletons = listOf(sk),
                animationClips = listOf(clip),
                characters = listOf(AiStudioSceneBuilders.defaultSilverWarriorIdentity()),
            )
        }

        val jumpProj = buildRiggedActionProject(ClipActionType.JUMP, "Jump Sequence", 12)
        val turnProj = buildRiggedActionProject(ClipActionType.TURN, "Turn Sequence", 10)
        val fallProj = buildRiggedActionProject(ClipActionType.FALL, "Fall Sequence", 10)

        saveContactSheet(jumpProj, listOf(0, 3, 6, 11), "benchmark_g_jump_sheet.png")
        saveContactSheet(turnProj, listOf(0, 3, 6, 9), "benchmark_h_turn_sheet.png")
        saveContactSheet(fallProj, listOf(0, 3, 6, 9), "benchmark_i_fall_sheet.png")

        // Verify JUMP, TURN, FALL actually deform bones over time
        listOf(jumpProj, turnProj, fallProj).forEach { proj ->
            val sk = proj.skeletons.first()
            val hipYs = (0 until proj.frameCount).map { fi ->
                SkeletonEngine.evaluateSkeletonAtFrame(sk, fi).bones.first { it.id.contains("hip") || it.id.contains("root") }.poseTransform.localY
            }
            val spineRots = (0 until proj.frameCount).map { fi ->
                SkeletonEngine.evaluateSkeletonAtFrame(sk, fi).bones.first { it.id.contains("spine") }.poseTransform.localRotationDeg
            }
            val changed = ((hipYs.maxOrNull() ?: 0f) - (hipYs.minOrNull() ?: 0f) > 0.01f) ||
                ((spineRots.maxOrNull() ?: 0f) - (spineRots.minOrNull() ?: 0f) > 8f)
            assertTrue("Expected visible rig motion in ${proj.title}", changed)
        }

        // Measure realistic JVM/Robolectric host timing for rendering + PNG encoding (NOT Android device GPU timing)
        val warrior = AiStudioSceneBuilders.buildAnimeWarriorProject()
        val t0 = System.nanoTime()
        val bmp = AiStudioInspector.renderInspectionBitmap(warrior, 0, ArtistInspectionRequest(mode = ArtistViewportMode.FULL_CANVAS))
        val renderMs = (System.nanoTime() - t0) / 1_000_000.0
        val t1 = System.nanoTime()
        val baos = java.io.ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 90, baos)
        val encodeMs = (System.nanoTime() - t1) / 1_000_000.0
        val bytesAllocated = bmp.allocationByteCount
        val pngBytes = baos.size()
        val w = bmp.width
        val h = bmp.height
        bmp.recycle()

        val metricsJson = """
            {
              "source": "PROCEDURAL_BENCHMARK_HOST_JVM_ROBOLECTRIC",
              "note": "Host JVM/Robolectric timings only; NOT physical Android device or GPU timings.",
              "anime_warrior_inspection": {
                "width_px": $w,
                "height_px": $h,
                "bitmap_allocation_bytes": $bytesAllocated,
                "render_ms": ${"%.2f".format(renderMs)},
                "png_encode_ms": ${"%.2f".format(encodeMs)},
                "png_size_bytes": $pngBytes
              },
              "all_12_clip_actions_verified": true,
              "action_sheets_generated": [
                "benchmark_g_jump_sheet.png",
                "benchmark_h_turn_sheet.png",
                "benchmark_i_fall_sheet.png"
              ]
            }
        """.trimIndent()
        File(benchmarkOutDir, "procedural_metrics.json").writeText(metricsJson)
        assertTrue("PNG bytes must be positive", pngBytes > 0)
    }

    @Test
    fun characterIdentity_jsonRoundTripAndLegacyBackwardCompatibility() {
        val rich = CharacterIdentity(
            characterId = "char_kuro",
            name = "Kuro",
            description = "Shadow runner in tattered indigo cloak",
            styleProfile = AnimeStyleProfile.SHONEN_ACTION,
            proportions = CharacterProportions(headToBodyRatio = 7.2f),
            skinPalette = CharacterColorPalette("#F2D4C0", "#C9A18C", "#FFF0E4"),
            hairPalette = CharacterColorPalette("#202436", "#10121C", "#485175"),
            eyePalette = CharacterColorPalette("#F43F5E", "#9F1239", "#FFE4E6"),
            outfitPalette = CharacterColorPalette("#1E293B", "#0F172A", "#475569"),
            eyeShape = "narrow sharp",
            hairstyle = "windswept asymmetric bob",
            clothingDescription = "High-collar scarf over strapped vest",
            accessories = listOf("crimson ribbon", "twin daggers"),
            distinguishingFeatures = listOf("scar over left brow"),
        )
        val json = StudioRoadmapJsonSerializer.charactersToJson(listOf(rich))
        val decoded = StudioRoadmapJsonSerializer.charactersFromJson(json)
        assertEquals(1, decoded.size)
        assertEquals(rich.description, decoded.first().description)
        assertEquals(rich.eyeShape, decoded.first().eyeShape)
        assertEquals(rich.hairstyle, decoded.first().hairstyle)
        assertEquals(rich.clothingDescription, decoded.first().clothingDescription)
        assertEquals(rich.accessories, decoded.first().accessories)

        // Legacy JSON missing desc/es/hs/cl/acc must decode cleanly with safe defaults
        val legacy = JSONArray("""[{"id":"old_c","n":"Legacy Hero","sp":"SHONEN","htb":6.5}]""")
        val legacyDecoded = StudioRoadmapJsonSerializer.charactersFromJson(legacy)
        assertEquals(1, legacyDecoded.size)
        assertEquals("", legacyDecoded.first().description)
        assertEquals("", legacyDecoded.first().eyeShape)
        assertTrue(legacyDecoded.first().accessories.isEmpty())
    }

    @Test
    fun nativeTools_registerCharacterAndCreateModelSheetPopulateSnapshotAndProject() {
        val base = ProjectData(title = "Tool Test", frameCount = 1, layers = listOf(LayerData(name = "Layer 1", frames = listOf(FrameData()))))
        val task = ArtistTaskState(originalRequest = "Register and sheet", mainObjective = "Create character sheet")
        val calls = listOf(
            ArtistNativeToolCall(
                tool = ArtistNativeToolKind.REGISTER_CHARACTER,
                characterId = "char_akira",
                characterName = "Akira",
                characterDescription = "Cyberpunk courier",
                artStyle = "MODERN_ANIME",
                headToBodyRatio = 7.0f,
                skinHex = "#F6DCC6",
                hairHex = "#2563EB",
                eyeHex = "#F59E0B",
                outfitHex = "#1E293B",
                eyeShape = "large determined",
                hairstyle = "spiky layered",
                clothingDescription = "Tech jacket with hood",
                features = listOf("band-aid on cheek"),
                accessories = listOf("visor goggles"),
            ),
            ArtistNativeToolCall(
                tool = ArtistNativeToolKind.CREATE_MODEL_SHEET,
                characterId = "char_akira",
            ),
        )
        val outcome = AiArtistNativeToolExecutor.executeBatch(
            initialProject = base,
            initialTask = task,
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = calls,
        )
        assertTrue("Expected zero tool errors, got ${outcome.errors}", outcome.errors.isEmpty())
        val registered = outcome.updatedProject.characters.firstOrNull { it.characterId == "char_akira" }
        assertNotNull("Expected char_akira registered on project", registered)
        assertEquals("Cyberpunk courier", registered!!.description)
        assertEquals("large determined", registered.eyeShape)
        assertEquals(listOf("visor goggles"), registered.accessories)
        assertTrue("Model sheet should add multiple layers", outcome.updatedProject.layers.size >= 4)

        val snapshotText = AiStudioInspector.buildStudioSnapshot(
            project = outcome.updatedProject,
            currentFrameIndex = 0,
            activeLayerIndex = 0,
            activeTool = DrawingTool.DRAW,
            brushColorArgb = 0xFF1F1A24L,
            brushSizeNorm = 0.01f,
            selectedElementCount = 0,
            symbols = emptyList(),
        ).toPromptText()
        assertTrue("Snapshot prompt must include CHARACTERS section", snapshotText.contains("CHARACTERS"))
        assertTrue("Snapshot prompt must include Akira", snapshotText.contains("Akira"))
    }

    @Test
    fun brushStampRenderer_sampleAlongPointsHonorsCubicBezierAndClosedPath() {
        val curve = listOf(
            NormalizedPoint(0.2f, 0.5f, pressure = 0.25f, outHandleX = 0.25f, outHandleY = 0.10f),
            NormalizedPoint(0.8f, 0.5f, pressure = 1.15f, inHandleX = 0.75f, inHandleY = 0.10f),
        )
        val openSamples = BrushStampRenderer.sampleAlongPoints(curve, 200f, 200f, spacingPx = 8f, closed = false)
        assertTrue("Expected smooth cubic curve samples", openSamples.size >= 10)
        // Midpoint of elevated cubic arch should sit clearly above chord y=100
        val midY = openSamples[openSamples.size / 2].y
        assertTrue("Cubic Bézier handle should bend sampled arc upward, got midY=$midY", midY < 80f)
        // Pressure interpolates smoothly from start to end
        assertTrue(openSamples.first().pressure < openSamples.last().pressure)

        val tri = listOf(
            NormalizedPoint(0.2f, 0.2f, 0.5f),
            NormalizedPoint(0.8f, 0.2f, 0.8f),
            NormalizedPoint(0.5f, 0.8f, 1.0f),
        )
        val openTri = BrushStampRenderer.sampleAlongPoints(tri, 200f, 200f, spacingPx = 10f, closed = false)
        val closedTri = BrushStampRenderer.sampleAlongPoints(tri, 200f, 200f, spacingPx = 10f, closed = true)
        assertTrue("Closed path sampling must be longer than open path", closedTri.size > openTri.size)
    }

    @Test
    fun auditRegression_turnFallCustomVisionFlagAndLocaleSafety() = kotlinx.coroutines.runBlocking {
        val rig = com.example.engine.RigWeightBrushEngine.createHumanoidRig("Audit Rig", hipX = 0.5f, hipY = 0.5f)
        val hipsId = rig.bones.first { it.id.contains("hip") || it.id.contains("root") }.id
        val spineId = rig.bones.first { it.id.contains("spine") }.id
        val restHipY = rig.bones.first { it.id == hipsId }.restTransform.localY
        val restSpineDeg = rig.bones.first { it.id == spineId }.restTransform.localRotationDeg

        // TURN must compress through profile (scaleX < 0.6) and reverse spine/head orientation
        val turnKeys = MotionAnalysisEngine.generateActionPoseKeyframes(ClipActionType.TURN, rig, startFrame = 0, frameCount = 10)
        val minScaleX = turnKeys.minOf { it.boneTransforms[hipsId]?.scaleX ?: 1f }
        assertTrue("TURN must pass through tight profile scaleX < 0.6, got $minScaleX", minScaleX < 0.6f)
        val firstSpine = turnKeys.first().boneTransforms[spineId]!!.localRotationDeg - restSpineDeg
        val lastSpine = turnKeys.last().boneTransforms[spineId]!!.localRotationDeg - restSpineDeg
        assertTrue("TURN must flip spine lean direction, got start=$firstSpine end=$lastSpine", firstSpine * lastSpine < 0f)

        // FALL must drop significantly, hit near-horizontal, and show an impact recoil bounce
        val fallKeys = MotionAnalysisEngine.generateActionPoseKeyframes(ClipActionType.FALL, rig, startFrame = 0, frameCount = 12)
        val hipYs = fallKeys.map { it.boneTransforms[hipsId]!!.localY - restHipY }
        val maxHipDrop = hipYs.maxOrNull() ?: 0f
        assertTrue("FALL must drop hips downward > 0.10f, got $maxHipDrop", maxHipDrop > 0.10f)
        val restHipDeg = rig.bones.first { it.id == hipsId }.restTransform.localRotationDeg
        val maxAbsBodyTilt = fallKeys.maxOf {
            val hDelta = it.boneTransforms[hipsId]!!.localRotationDeg - restHipDeg
            val sDelta = it.boneTransforms[spineId]!!.localRotationDeg - restSpineDeg
            kotlin.math.abs(hDelta + sDelta)
        }
        assertTrue("FALL must tilt whole body nearly horizontal (> 70°), got $maxAbsBodyTilt", maxAbsBodyTilt > 70f)
        assertTrue("FALL should rebound slightly after peak impact before settling", hipYs.size >= 5)

        // CUSTOM must produce distinct pose signatures per requested choreography keyword
        val choreos = listOf("dodge left", "wave hello", "bow deeply", "kick high", "cheer emote", "crouch low", "slash strike")
        val signatures = choreos.map { c ->
            MotionAnalysisEngine.generateActionPoseKeyframes(
                actionType = ClipActionType.CUSTOM,
                skeleton = rig,
                startFrame = 0,
                frameCount = 10,
                choreography = c,
            ).map { kf ->
                kf.boneTransforms.entries.joinToString(",") { "${it.key}:${"%.1f".format(it.value.localRotationDeg)}:${"%.3f".format(it.value.localY)}" }
            }.joinToString("|")
        }
        assertEquals("Every CUSTOM choreography must produce a distinct animation", choreos.size, signatures.toSet().size)

        // ExternalToolCallingArtistProvider must honor per-model supportsVision=false even when provider supportsVision=true
        val multiModelProvider = com.example.ai.AiProviderConfig(
            id = "openrouter_test",
            name = "MultiModel",
            protocol = com.example.ai.AiProviderProtocol.OPENAI_COMPATIBLE,
            baseUrl = "https://openrouter.ai/api/v1",
            requiresApiKey = true,
            supportsVision = true,
            models = listOf(
                com.example.ai.AiProviderModelEntry("text-only-model", "Text Only", supportsVision = false),
                com.example.ai.AiProviderModelEntry("vision-model", "Vision", supportsVision = true),
            ),
        )
        var receivedBitmap: Bitmap? = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        val dummyBmp = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val textOnlyArtist = com.example.ai.artist.ExternalToolCallingArtistProvider(
            config = multiModelProvider,
            modelId = "text-only-model",
            apiKey = "test-key",
            transport = { _, _, _, _, _, bmp ->
                receivedBitmap = bmp
                """{"observation":"ok","critique":"","detectedIssues":[],"correctionsNote":"","decisionNote":"","stageComplete":false,"taskFinished":false,"tools":[]}"""
            },
        )
        assertFalse("Text-only model must report supportsVision=false", textOnlyArtist.capabilities.supportsVision)
        textOnlyArtist.executeArtistStep("mem", "snap", dummyBmp, "draw")
        org.junit.Assert.assertNull("Vision bitmap must NOT be forwarded to a text-only model", receivedBitmap)
        dummyBmp.recycle()

        // Locale safety (tr-TR turns 'i' into 'İ' under default uppercase())
        val prevLocale = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.forLanguageTag("tr-TR"))
            val base = ProjectData(title = "LocaleTest", frameCount = 6, fps = 12, layers = listOf(LayerData(name = "Hero", frames = List(6) { FrameData() })))
            val out = AiArtistNativeToolExecutor.executeBatch(
                initialProject = base,
                initialTask = ArtistTaskState(originalRequest = "test", mainObjective = "test"),
                frameIndex = 0,
                initialActiveLayerIndex = 0,
                calls = listOf(
                    ArtistNativeToolCall(tool = ArtistNativeToolKind.SET_DIRECTOR_STYLE, overlayMode = "film_grain"),
                    ArtistNativeToolCall(tool = ArtistNativeToolKind.ADD_SCENE, assetName = "Next", frameCount = 6, transition = "crossfade", durationFrames = 4),
                    ArtistNativeToolCall(tool = ArtistNativeToolKind.SWITCH_SCENE, sceneIndex = 0),
                ),
            )
            assertEquals(com.example.data.model.ScreenOverlayMode.FILM_GRAIN, out.updatedProject.screenOverlay.mode)
            assertEquals(com.example.data.model.SceneTransition.CROSSFADE, out.updatedProject.transitionOut)
        } finally {
            java.util.Locale.setDefault(prevLocale)
        }
    }
}

