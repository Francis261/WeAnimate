package com.example

import com.example.ai.AiAnimeBackdropEngine
import com.example.ai.AiChatMode
import com.example.ai.AiStudioMemoryManager
import com.example.ai.AiStudioPropEngine
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.AiArtistQualityPolicy
import com.example.ai.artist.AiToolEditorContext
import com.example.ai.artist.ArtistElementSpec
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistPoint
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.FirebaseAiArtistProvider
import com.example.data.model.BrushStyle
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.LayerTransform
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiAgenticImprovementsTest {

    private fun makeBallElement(cx: Float, cy: Float, radius: Float = 0.06f, label: String = "ball"): StrokeElement =
        StrokeElement(
            points = listOf(
                NormalizedPoint(cx - radius, cy - radius),
                NormalizedPoint(cx + radius, cy + radius),
            ),
            colorArgb = 0xFFFF1F71L,
            strokeWidthNorm = 0.01f,
            shapeKind = ShapeKind.OVAL,
            shapeFilled = true,
            fillColorArgb = 0xFFFF1F71L,
            label = label,
        )

    private fun makeBouncingBallProject(): ProjectData {
        // Ball bounces from y=0.24..0.36 (F1) down to y=0.78..0.90 (F3) and back up (F5).
        val frameCentersY = listOf(0.30f, 0.56f, 0.84f, 0.56f, 0.30f)
        val ballLayer = LayerData(
            name = "Bouncing Ball",
            frames = frameCentersY.map { cy ->
                FrameData(elements = listOf(makeBallElement(0.50f, cy)))
            },
        )
        val bgLayer = LayerData(
            name = "Sky Background",
            frames = List(5) { FrameData(elements = listOf(makeBallElement(0.5f, 0.5f, 0.45f, "Fill"))) },
        )
        return ProjectData(
            title = "Bounce Demo",
            fps = 12,
            frameCount = 5,
            layers = listOf(bgLayer, ballLayer),
        )
    }

    @Test
    fun canvasInventory_reportsBoundingBoxAndLowestBounceContactFrame() {
        val project = makeBouncingBallProject()
        val inv = AiStudioMemoryManager.buildCompactCanvasInventory(
            project = project,
            currentFrameIndex = 0,
            activeLayerIndex = 1,
            symbols = emptyList(),
        )
        assertTrue("Inventory should include active bbox: $inv", inv.contains("bbox=x[0.44..0.56],y[0.24..0.36]"))
        assertTrue("Inventory should report lowest bounce contact frame F3 y=0.90: $inv", inv.contains("low@F3:y=0.90"))
        assertTrue("Inventory should report highest frame F1 y=0.24: $inv", inv.contains("high@F1:y=0.24"))
        assertTrue("Inventory should include element label: $inv", inv.contains("parts=ball"))
    }

    private fun dummyTask() = ArtistTaskState(originalRequest = "Test", mainObjective = "Test")

    @Test
    fun drawArtwork_staticPropSpansAllFramesAndSitsBetweenBackgroundAndForeground() {
        val project = makeBouncingBallProject()
        val tableCall = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
            layerName = "Wooden Table",
            applyToAllFrames = false, // intentionally omitted by AI
            insertAtBottom = false,   // intentionally omitted by AI
            elements = List(8) { idx ->
                ArtistElementSpec(
                    shape = "RECT",
                    colorHex = "#8B5A2B",
                    filled = true,
                    points = listOf(
                        ArtistPoint(0.20f, 0.62f + idx * 0.01f),
                        ArtistPoint(0.80f, 0.66f + idx * 0.01f),
                    ),
                )
            },
        )
        val outcome = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = dummyTask(),
            frameIndex = 0,
            initialActiveLayerIndex = 1,
            calls = listOf(tableCall),
        )
        val layers = outcome.updatedProject.layers
        assertEquals(3, layers.size)
        assertEquals("Sky Background", layers[0].name)
        assertEquals("Wooden Table", layers[1].name)
        assertEquals("Bouncing Ball", layers[2].name)
        assertTrue("Table must span all 5 frames", layers[1].frames.all { it.elements.size == 8 })
    }

    @Test
    fun drawArtwork_staticPropWithInsertAtBottomStillStaysAboveBackground() {
        val project = makeBouncingBallProject()
        val tableCall = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
            layerName = "Table",
            insertAtBottom = true,
            elements = listOf(
                ArtistElementSpec(
                    shape = "RECT",
                    colorHex = "#8B5A2B",
                    filled = true,
                    points = listOf(ArtistPoint(0.2f, 0.62f), ArtistPoint(0.8f, 0.66f)),
                )
            ),
        )
        val outcome = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = dummyTask(),
            frameIndex = 0,
            initialActiveLayerIndex = 1,
            calls = listOf(tableCall),
        )
        assertEquals("Sky Background", outcome.updatedProject.layers[0].name)
        assertEquals("Table", outcome.updatedProject.layers[1].name)
        assertEquals("Bouncing Ball", outcome.updatedProject.layers[2].name)
    }

    @Test
    fun transformLayerFrames_targetSurfaceYSeatsLowestBounceFrameAndKeepsTopInFrame() {
        val project = makeBouncingBallProject()
        val alignCall = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.TRANSFORM_LAYER_FRAMES,
            layerName = "Bouncing Ball",
            targetSurfaceY = 0.62f,
        )
        val outcome = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = dummyTask(),
            frameIndex = 0,
            initialActiveLayerIndex = 1,
            calls = listOf(alignCall),
        )
        assertTrue(outcome.errors.isEmpty())
        val alignedBall = outcome.updatedProject.layers.first { it.name == "Bouncing Ball" }
        val boundsAfter = alignedBall.frames.mapNotNull(AiArtistQualityPolicy::computeFrameWorldBounds)
        val lowestAfter = boundsAfter.maxOf { it.maxY }
        val highestAfter = boundsAfter.minOf { it.minY }
        assertEquals(0.62f, lowestAfter, 0.005f)
        assertTrue("Top of bounce should stay within 0.04 top margin, got $highestAfter", highestAfter >= 0.035f)
        // Confirm F3 (contact frame) lands right on 0.62f
        val f3Bounds = AiArtistQualityPolicy.computeFrameWorldBounds(alignedBall.frames[2])
        assertNotNull(f3Bounds)
        assertEquals(0.62f, f3Bounds!!.maxY, 0.005f)
    }

    @Test
    fun transformLayerFrames_respectsExistingFrameTransformsAndLockedLayers() {
        val shiftedBall = LayerData(
            name = "Hero Ball",
            frames = listOf(
                FrameData(
                    elements = listOf(makeBallElement(0.5f, 0.5f, 0.05f)),
                    transform = LayerTransform(offsetY = 0.20f), // bottom = 0.75
                ),
                FrameData(
                    elements = listOf(makeBallElement(0.5f, 0.5f, 0.05f)),
                    transform = LayerTransform(offsetY = 0.30f), // bottom = 0.85
                ),
            ),
        )
        val lockedLayer = shiftedBall.copy(name = "Locked Ball", isLocked = true)
        val project = ProjectData(title = "Test", fps = 12, frameCount = 2, layers = listOf(shiftedBall, lockedLayer))

        val okOutcome = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = dummyTask(),
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(ArtistNativeToolCall(tool = ArtistNativeToolKind.TRANSFORM_LAYER_FRAMES, layerName = "Hero Ball", targetSurfaceY = 0.60f)),
        )
        val maxY = okOutcome.updatedProject.layers[0].frames.mapNotNull(AiArtistQualityPolicy::computeFrameWorldBounds).maxOf { it.maxY }
        assertEquals(0.60f, maxY, 0.005f)

        val lockedOutcome = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = dummyTask(),
            frameIndex = 0,
            initialActiveLayerIndex = 1,
            calls = listOf(ArtistNativeToolCall(tool = ArtistNativeToolKind.TRANSFORM_LAYER_FRAMES, layerName = "Locked Ball", targetSurfaceY = 0.60f)),
        )
        assertTrue(lockedOutcome.errors.isNotEmpty())
    }

    @Test
    fun sparseDrawQualityGate_catchesSingleStrokeTableAndExemptsTextAndShadows() {
        val sparseTable = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
            layerName = "Table",
            elements = listOf(
                ArtistElementSpec(
                    shape = "LINE",
                    colorHex = "#8B5A2B",
                    points = listOf(ArtistPoint(0.2f, 0.6f), ArtistPoint(0.8f, 0.6f)),
                )
            ),
        )
        val textTitle = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
            layerName = "Title",
            elements = listOf(
                ArtistElementSpec(shape = "TEXT", colorHex = "#FFFFFF", text = "Hi", points = listOf(ArtistPoint(0.5f, 0.2f)))
            ),
        )
        val contactShadow = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
            layerName = "Contact Shadow",
            elements = listOf(
                ArtistElementSpec(shape = "OVAL", colorHex = "#000000", filled = true, points = listOf(ArtistPoint(0.4f, 0.6f), ArtistPoint(0.6f, 0.64f)))
            ),
        )

        val sparse = AiArtistQualityPolicy.detectSparseDrawCalls(listOf(sparseTable, textTitle, contactShadow))
        assertEquals(1, sparse.size)
        assertEquals("Table", sparse.first().layerName)

        val warnings = AiArtistQualityPolicy.buildSparseDrawWarnings(sparse)
        assertTrue(warnings.first().contains("QUALITY GATE FAILED"))
        assertTrue(warnings.first().contains("TRANSFORM_LAYER_FRAMES"))
        assertTrue(
            AiArtistQualityPolicy.shouldForceContinueForQuality(
                sparseWarnings = warnings,
                forcedRetriesSoFar = 0,
                hasUserQuestion = false,
                chatMode = AiChatMode.DRAW,
            )
        )
        assertFalse(
            AiArtistQualityPolicy.shouldForceContinueForQuality(
                sparseWarnings = warnings,
                forcedRetriesSoFar = AiArtistQualityPolicy.MAX_QUALITY_RETRIES,
                hasUserQuestion = false,
                chatMode = AiChatMode.DRAW,
            )
        )
        assertFalse(
            AiArtistQualityPolicy.shouldForceContinueForQuality(
                sparseWarnings = warnings,
                forcedRetriesSoFar = 0,
                hasUserQuestion = false,
                chatMode = AiChatMode.PLAN,
            )
        )
    }

    @Test
    fun parsers_acceptTransformLayerFramesAndAliases() {
        val json = """
            {
              "thought": "Seat ball onto tabletop",
              "intent": "ACT",
              "done": false,
              "reply": "Aligned ball onto table.",
              "tools": [
                {"tool": "ALIGN_LAYER", "layerName": "Bouncing Ball", "startFrame": 0, "endFrame": 4, "targetSurfaceY": 0.64}
              ]
            }
        """.trimIndent()
        val parsed = FirebaseAiArtistProvider.parseStepJson(json, "test")
        assertEquals(1, parsed.toolCalls.size)
        val c1 = parsed.toolCalls.first()
        assertEquals(ArtistNativeToolKind.TRANSFORM_LAYER_FRAMES, c1.tool)
        assertEquals("Bouncing Ball", c1.layerName)
        assertEquals(0, c1.frameIndex)
        assertEquals(4, c1.endFrameIndex)
        assertEquals(0.64f, c1.targetSurfaceY ?: -1f, 0.001f)
    }

    @Test
    fun shouldAttachInitialCanvas_onlyWhenVisibleArtExistsAndNoUserAttachment() {
        val emptyProj = ProjectData(title = "Empty", fps = 12, frameCount = 4, layers = listOf(LayerData(name = "Layer 1", frames = List(4) { FrameData() })))
        val artProj = makeBouncingBallProject()

        assertFalse(AiArtistQualityPolicy.shouldAttachInitialCanvas(emptyProj, hasUserAttachment = false, hasVisionCapable = true))
        assertFalse(AiArtistQualityPolicy.shouldAttachInitialCanvas(artProj, hasUserAttachment = true, hasVisionCapable = true))
        assertFalse(AiArtistQualityPolicy.shouldAttachInitialCanvas(artProj, hasUserAttachment = false, hasVisionCapable = false))
        assertTrue(AiArtistQualityPolicy.shouldAttachInitialCanvas(artProj, hasUserAttachment = false, hasVisionCapable = true))
    }

    @Test
    fun animatedLayerNamedWithTable_isNotPromotedToStaticProp() {
        assertFalse(AiArtistQualityPolicy.isStaticPropOrBackdropLayer("Table Ball"))
        assertFalse(AiArtistQualityPolicy.isStaticPropOrBackdropLayer("Bouncing Ball"))
        assertTrue(AiArtistQualityPolicy.isStaticPropOrBackdropLayer("Table"))
        assertTrue(AiArtistQualityPolicy.isStaticPropOrBackdropLayer("Wooden Desk"))
        assertTrue(AiArtistQualityPolicy.isStaticPropOrBackdropLayer("Stage Platform"))
    }

    @Test
    fun studioPropEngine_woodenTableIsSolidMultiPartWithCrispStructuralBrushes() {
        val prop = AiStudioPropEngine.generateProp("WOODEN_TABLE", centerX = 0.50f, surfaceY = 0.66f, widthNorm = 0.58f)
        assertEquals("WOODEN_TABLE", prop.preset)
        assertTrue("Expected rich multi-part table, got ${prop.elements.size}", prop.elements.size >= 14)

        val structural = prop.elements.filter {
            val lbl = it.label.orEmpty()
            lbl.startsWith("table_top") || lbl.startsWith("table_front") || lbl.startsWith("table_back") || lbl == "table_apron" || lbl == "table_stretcher"
        }
        assertTrue("Expected solid labeled table structure parts", structural.size >= 6)
        assertTrue("Structural table fills must be filled", structural.all { it.shapeFilled })
        assertTrue("Structural table fills must use crisp DIGITAL_PEN, never AIRBRUSH_SOFT", structural.all { it.brushStyle == BrushStyle.DIGITAL_PEN })

        val allYs = prop.elements.flatMap { it.points.map(NormalizedPoint::y) }
        val spanY = (allYs.maxOrNull() ?: 0f) - (allYs.minOrNull() ?: 0f)
        assertTrue("Wooden table should have proper 3D leg height (> 0.25), got $spanY", spanY > 0.25f)
    }

    @Test
    fun dojoBackdrop_usesCrispDigitalPenForSolidWallsAndFloor() {
        val (preset, elements) = AiAnimeBackdropEngine.generateBackdrop("DOJO_INTERIOR")
        assertEquals("DOJO_INTERIOR", preset)
        val opaqueRects = elements.filter { it.shapeKind == ShapeKind.RECT && it.shapeFilled && it.opacity >= 0.85f }
        assertTrue("Dojo should have multiple solid walls/shoji/pillars/floor rects", opaqueRects.size >= 8)
        assertTrue(
            "Solid structural dojo fills must not use AIRBRUSH_SOFT blur",
            opaqueRects.all { it.brushStyle == BrushStyle.DIGITAL_PEN }
        )
    }

    @Test
    fun placeStudioProp_insertsBetweenBgAndBallAndAlignsBallWithHeadroom() {
        // Put the ball slightly off-center (x=0.35) so we verify horizontal centering too.
        val shiftedBallLayer = LayerData(
            name = "Bouncing Ball",
            frames = listOf(0.24f, 0.50f, 0.84f, 0.50f, 0.24f).map { cy ->
                FrameData(elements = listOf(makeBallElement(0.35f, cy, radius = 0.06f)))
            },
        )
        val bgLayer = LayerData(
            name = "Sky Background",
            frames = List(5) { FrameData(elements = listOf(makeBallElement(0.5f, 0.5f, 0.45f, "Fill"))) },
        )
        val project = ProjectData(title = "Bounce", fps = 12, frameCount = 5, layers = listOf(bgLayer, shiftedBallLayer))

        val outcome = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = dummyTask(),
            frameIndex = 0,
            initialActiveLayerIndex = 1,
            calls = listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.PLACE_STUDIO_PROP,
                    preset = "WOODEN_TABLE",
                    layerName = "Wooden Table",
                    cameraCenterX = 0.50f,
                    cameraCenterY = 0.66f,
                    scaleX = 0.58f,
                    alignLayerName = "Bouncing Ball",
                )
            ),
        )
        assertTrue(outcome.errors.isEmpty())
        assertEquals(listOf("Sky Background", "Wooden Table", "Bouncing Ball"), outcome.updatedProject.layers.map { it.name })
        val tableLayer = outcome.updatedProject.layers[1]
        assertTrue("Table must span all 5 frames", tableLayer.frames.all { it.elements.size >= 14 })

        val alignedBall = outcome.updatedProject.layers[2]
        val bounds = alignedBall.frames.mapNotNull(AiArtistQualityPolicy::computeFrameWorldBounds)
        val lowestAfter = bounds.maxOf { it.maxY }
        val highestAfter = bounds.minOf { it.minY }
        val avgCenterX = bounds.map { it.centerX }.average().toFloat()
        assertEquals(0.66f, lowestAfter, 0.008f)
        assertEquals(0.50f, avgCenterX, 0.01f)
        assertTrue("Top of bounce must preserve headroom >= 0.055, got $highestAfter", highestAfter >= 0.055f)
    }

    @Test
    fun createSymbolAsset_capturesExistingLayerWithoutRepaintingAndPlaceAssetReusesIt() {
        val project = makeBouncingBallProject()
        val saveCall = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.SAVE_TO_ASSET_LIBRARY,
            assetName = "Hero Ball",
            layerName = "Bouncing Ball",
            elements = emptyList(), // must capture real artwork from layer!
        )
        val saveOutcome = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = dummyTask(),
            frameIndex = 0,
            initialActiveLayerIndex = 1,
            calls = listOf(saveCall),
        )
        assertTrue(saveOutcome.errors.isEmpty())
        assertEquals(1, saveOutcome.newSymbols.size)
        val savedSymbol = saveOutcome.newSymbols.first()
        assertEquals("Hero Ball", savedSymbol.name)
        assertEquals(1, savedSymbol.elements.size)
        assertEquals(ShapeKind.OVAL, savedSymbol.elements.first().shapeKind)
        assertEquals(0xFFFF1F71L, savedSymbol.elements.first().colorArgb)

        // Reuse the saved symbol onto a new layer at (0.72, 0.58) with offset test (cameraCenterX default + offsetX)
        val placeCall = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.PLACE_ASSET_SYMBOL,
            assetName = "Hero Ball",
            layerName = "Ball Copy",
            cameraCenterX = 0.50f,
            cameraCenterY = 0.58f,
            offsetX = 0.22f,
            scaleX = 1.0f,
            scaleY = 1.0f,
            applyToAllFrames = true,
        )
        val placeOutcome = AiArtistNativeToolExecutor.executeBatch(
            initialProject = saveOutcome.updatedProject,
            initialTask = saveOutcome.updatedTask,
            frameIndex = 0,
            initialActiveLayerIndex = 1,
            calls = listOf(placeCall),
            editorContext = AiToolEditorContext(availableSymbols = listOf(savedSymbol)),
        )
        assertTrue(placeOutcome.errors.isEmpty())
        val copyLayer = placeOutcome.updatedProject.layers.first { it.name == "Ball Copy" }
        assertTrue("Placed asset should populate all frames when applyToAllFrames=true", copyLayer.frames.all { it.elements.size == 1 })
        val placedBounds = AiArtistQualityPolicy.computeFrameWorldBounds(copyLayer.frames[0])
        assertNotNull(placedBounds)
        // offsetX should NOT be double-applied: 0.50 + 0.22 = 0.72 (not 0.94!)
        assertEquals(0.72f, placedBounds!!.centerX, 0.01f)
        assertEquals(0.58f, placedBounds.centerY, 0.01f)
    }

    @Test
    fun addCelShade_targetsNamedLayerAndSkipsBackdropLayers() {
        val strokeBall = LayerData(
            name = "Bouncing Ball",
            frames = List(5) {
                FrameData(
                    elements = listOf(
                        StrokeElement(
                            points = listOf(NormalizedPoint(0.44f, 0.44f), NormalizedPoint(0.56f, 0.56f)),
                            colorArgb = 0xFFFF1F71L,
                            strokeWidthNorm = 0.012f,
                            shapeKind = ShapeKind.OVAL,
                            shapeFilled = true,
                        )
                    )
                )
            },
        )
        val bgLayer = LayerData(
            name = "Dojo Background",
            frames = List(5) {
                FrameData(
                    elements = listOf(
                        StrokeElement(
                            points = listOf(NormalizedPoint(0f, 0f), NormalizedPoint(1f, 1f)),
                            colorArgb = 0xFF332211L,
                            shapeKind = ShapeKind.RECT,
                            shapeFilled = true,
                        )
                    )
                )
            },
        )
        val project = ProjectData(title = "Cel Test", fps = 12, frameCount = 5, layers = listOf(bgLayer, strokeBall))

        // Attempt to cel-shade the backdrop -> must be skipped
        val skipOutcome = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = dummyTask(),
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(ArtistNativeToolCall(tool = ArtistNativeToolKind.ADD_CEL_SHADE, layerName = "Dojo Background", preset = "DUAL_TONE")),
        )
        assertTrue(skipOutcome.errors.isNotEmpty())
        assertEquals(2, skipOutcome.updatedProject.layers.size)

        // Cel-shade the foreground ball explicitly by layerName even when activeLayerIndex is 0
        val okOutcome = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = dummyTask(),
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(ArtistNativeToolCall(tool = ArtistNativeToolKind.ADD_CEL_SHADE, layerName = "Bouncing Ball", preset = "DUAL_TONE")),
        )
        assertTrue(okOutcome.errors.isEmpty())
        assertEquals(3, okOutcome.updatedProject.layers.size)
        assertEquals("Bouncing Ball", okOutcome.updatedProject.layers[1].name)
        assertTrue(okOutcome.updatedProject.layers[2].name.lowercase().contains("cel"))
    }

    @Test
    fun wireframePropPolicy_catchesUnfilledWireframeAndFlatTableStrips() {
        val wireframeTable = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
            layerName = "Table",
            elements = List(6) { idx ->
                ArtistElementSpec(
                    shape = "LINE",
                    colorHex = "#8B5A2B",
                    filled = false,
                    points = listOf(ArtistPoint(0.2f, 0.6f + idx * 0.03f), ArtistPoint(0.8f, 0.6f + idx * 0.03f)),
                )
            },
        )
        val flatTableStrip = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
            layerName = "Wooden Table",
            elements = List(4) {
                ArtistElementSpec(
                    shape = "RECT",
                    colorHex = "#8B5A2B",
                    filled = true,
                    points = listOf(ArtistPoint(0.2f, 0.62f), ArtistPoint(0.8f, 0.66f)),
                )
            },
        )
        assertTrue(AiArtistQualityPolicy.isWireframePropDraw(wireframeTable))
        assertTrue(AiArtistQualityPolicy.isWireframePropDraw(flatTableStrip))

        val sparse = AiArtistQualityPolicy.detectSparseDrawCalls(listOf(wireframeTable, flatTableStrip))
        assertEquals(2, sparse.size)
        val warnings = AiArtistQualityPolicy.buildSparseDrawWarnings(sparse)
        assertTrue(warnings.all { it.contains("PLACE_STUDIO_PROP") && it.contains("DELETE_LAYER") })
    }

    @Test
    fun parsers_acceptStudioPropAssetReuseAndAliases() {
        val json = """
            {
              "thought": "Place solid table, align ball, and save asset",
              "intent": "ACT",
              "done": false,
              "reply": "Placed wooden table and saved ball asset.",
              "tools": [
                {"tool": "ADD_TABLE", "preset": "WOODEN_TABLE", "layerName": "Wooden Table", "centerX": 0.50, "centerY": 0.66, "scaleX": 0.58, "alignLayerName": "Ball"},
                {"tool": "SAVE_ASSET", "assetName": "Hero Ball", "layerName": "Ball"},
                {"tool": "REUSE_ASSET", "assetName": "Hero Ball", "layerName": "Ball Copy", "centerX": 0.72, "centerY": 0.58}
              ]
            }
        """.trimIndent()
        val parsed = FirebaseAiArtistProvider.parseStepJson(json, "gemini-hydrogen")
        assertEquals(3, parsed.toolCalls.size)
        assertEquals(ArtistNativeToolKind.PLACE_STUDIO_PROP, parsed.toolCalls[0].tool)
        assertEquals("Ball", parsed.toolCalls[0].alignLayerName)
        assertEquals(ArtistNativeToolKind.SAVE_TO_ASSET_LIBRARY, parsed.toolCalls[1].tool)
        assertEquals(ArtistNativeToolKind.PLACE_ASSET_SYMBOL, parsed.toolCalls[2].tool)
    }
}
