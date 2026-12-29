package com.example

import com.example.ai.artist.AiArtistInteractiveToolOps
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.AiToolEditorContext
import com.example.ai.artist.ArtistElementSpec
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistPoint
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.FirebaseAiArtistProvider
import com.example.data.model.BrushStyle
import com.example.data.model.DrawingTool
import com.example.data.model.FillMode
import com.example.data.model.FrameData
import com.example.data.model.GradientStyle
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import com.example.data.model.SymmetryMode
import com.example.data.model.TextAnimationKind
import com.example.data.model.TextEffectKind
import com.example.data.model.TextFontFamily
import com.example.data.model.TextStylePreset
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
class AiInteractiveHumanParityTest {

    private fun baseProject(): ProjectData {
        val pinkStroke = StrokeElement(
            id = "s_pink",
            points = listOf(
                NormalizedPoint(0.2f, 0.2f, 0.3f),
                NormalizedPoint(0.35f, 0.35f, 0.9f),
                NormalizedPoint(0.5f, 0.25f, 0.25f),
            ),
            colorArgb = 0xFFFF1F71L,
            brushStyle = BrushStyle.G_PEN,
            strokeWidthNorm = 0.015f,
            label = "cape",
        )
        val blueOutsideStroke = StrokeElement(
            id = "s_blue",
            points = listOf(
                NormalizedPoint(0.85f, 0.85f, 1f),
                NormalizedPoint(0.95f, 0.95f, 1f),
            ),
            colorArgb = 0xFF38BDF8L,
            brushStyle = BrushStyle.MARKER,
            strokeWidthNorm = 0.02f,
            label = "badge",
        )
        val titleText = StrokeElement(
            id = "s_text",
            points = listOf(NormalizedPoint(0.5f, 0.1f, 1f)),
            colorArgb = 0xFFFFFFFFL,
            textContent = "HELLO",
            label = "title",
        )
        return ProjectData(
            title = "Human Parity Studio",
            frameCount = 6,
            fps = 12,
            layers = listOf(
                LayerData(
                    name = "Hero",
                    frames = List(6) { idx ->
                        if (idx == 0) FrameData(elements = listOf(pinkStroke, blueOutsideStroke, titleText))
                        else FrameData()
                    },
                )
            ),
        )
    }

    private fun dummyTask() = ArtistTaskState(originalRequest = "Parity", mainObjective = "Parity")

    @Test
    fun stylusPressureAndBrushTuningPreservedInVectorConversion() {
        val spec = ArtistElementSpec(
            shape = "PATH",
            colorHex = "#FF1F71",
            brushStyle = "G-Pen",
            smoothCurve = false,
            strokeWidth = 0.018f,
            opacity = 0.92f,
            brushSpacing = 0.75f,
            brushJitter = 0.12f,
            brushTaper = 0.8f,
            pressureResponse = 1.6f,
            brushFlow = 0.88f,
            label = "ink_line",
            points = listOf(
                ArtistPoint(0.1f, 0.5f, pressure = 0.2f),
                ArtistPoint(0.5f, 0.3f, pressure = 0.98f),
                ArtistPoint(0.9f, 0.5f, pressure = 0.15f),
            ),
        )
        val el = requireNotNull(AiArtistNativeToolExecutor.toNativeStrokeElement(spec))
        assertEquals(BrushStyle.G_PEN, el.brushStyle)
        assertTrue(el.tapered)
        assertEquals(0.2f, el.points[0].pressure, 0.001f)
        assertEquals(0.98f, el.points[1].pressure, 0.001f)
        assertEquals(0.15f, el.points[2].pressure, 0.001f)
        val tuning = requireNotNull(el.brushTuning)
        assertEquals(0.75f, tuning.spacing, 0.001f)
        assertEquals(0.12f, tuning.jitter, 0.001f)
        assertEquals(0.8f, tuning.taper, 0.001f)
        assertEquals(1.6f, tuning.pressureResponse, 0.001f)
        assertEquals(0.88f, tuning.flow, 0.001f)
        assertEquals("ink_line", el.label)
    }

    @Test
    fun resolveBrushStyleHandlesLabelsAndEnumNames() {
        assertEquals(BrushStyle.DIP_PEN_HARD, AiArtistInteractiveToolOps.resolveBrushStyle("Dip Pen (Hard)"))
        assertEquals(BrushStyle.WATERCOLOR_ROUND, AiArtistInteractiveToolOps.resolveBrushStyle("watercolor_round"))
        assertEquals(BrushStyle.NEON_TUBE, AiArtistInteractiveToolOps.resolveBrushStyle("neon tube"))
        assertEquals(BrushStyle.IMPASTO, AiArtistInteractiveToolOps.resolveBrushStyle("IMPASTO"))
    }

    @Test
    fun setBrushAndColorAndEyedropperAndFillExecuteProperly() {
        val project = baseProject()
        val outcome = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = dummyTask(),
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.SET_BRUSH,
                    activeTool = "DRAW",
                    brushStyle = "AIRBRUSH_SOFT",
                    strokeWidth = 0.032f,
                    opacity = 0.65f,
                    brushStabilizer = 0.5f,
                    symmetryMode = "HORIZONTAL",
                    fillMode = "LAYER",
                    brushSpacing = 0.6f,
                    brushTaper = 0.7f,
                    pressureResponse = 1.5f,
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.SET_COLOR,
                    pickX = 0.35f,
                    pickY = 0.35f,
                    secondaryHex = "#38BDF8",
                    gradientStyle = "RADIAL",
                    harmonyMode = "TRIADIC",
                    assetName = "Sampled Triad",
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.FLOOD_FILL,
                    layerName = "Hero",
                    fillMode = "LAYER",
                    colorHex = "#101320",
                    secondaryHex = "#38BDF8",
                    gradientStyle = "LINEAR",
                    applyToAllFrames = true,
                    insertAtBottom = true,
                ),
            ),
            editorContext = AiToolEditorContext(
                eyedropperColorSampler = { _, _ -> 0xFF06D6A0L },
            ),
        )
        assertTrue("Expected no errors, got: ${outcome.errors}", outcome.errors.isEmpty())
        val bu = requireNotNull(outcome.brushUpdate)
        assertEquals(DrawingTool.DRAW, bu.activeTool)
        assertEquals(BrushStyle.AIRBRUSH_SOFT, bu.brushStyle)
        assertEquals(0.032f, bu.brushSizeNorm!!, 0.001f)
        assertEquals(0.65f, bu.brushOpacity!!, 0.001f)
        assertEquals(0.5f, bu.brushStabilizer!!, 0.001f)
        assertEquals(SymmetryMode.HORIZONTAL, bu.symmetryMode)
        assertEquals(FillMode.LAYER, bu.fillMode)
        assertEquals(0.6f, bu.brushTuning!!.spacing, 0.001f)

        val cu = requireNotNull(outcome.colorUpdate)
        assertEquals(0xFF06D6A0L, cu.brushColorArgb)
        assertEquals("#06D6A0", cu.sampledColorHex)
        assertEquals(GradientStyle.RADIAL, cu.gradientStyle)
        assertEquals(1, outcome.newPalettes.size)

        // Fill inserted at bottom across all 6 frames
        assertTrue(outcome.updatedProject.layers.first().frames.all { it.elements.first().shapeFilled })
    }

    @Test
    fun selectModesAndLassoAndTransformWorkEndToEnd() {
        val project = baseProject()
        // 1) Select by color (pink), then add text, then invert, then clear
        val selByColor = AiArtistNativeToolExecutor.executeBatch(
            project, dummyTask(), 0, 0,
            listOf(ArtistNativeToolCall(tool = ArtistNativeToolKind.SELECT_ELEMENTS, selectMode = "BY_COLOR", colorHex = "#FF1F71")),
        )
        assertEquals(setOf("s_pink"), selByColor.selectedElementIds)

        val selAddText = AiArtistNativeToolExecutor.executeBatch(
            project, dummyTask(), 0, 0,
            listOf(ArtistNativeToolCall(tool = ArtistNativeToolKind.SELECT_ELEMENTS, selectMode = "BY_TEXT", lassoOp = "ADD")),
            editorContext = AiToolEditorContext(selectedElementIds = setOf("s_pink")),
        )
        assertEquals(setOf("s_pink", "s_text"), selAddText.selectedElementIds)

        val selInvert = AiArtistNativeToolExecutor.executeBatch(
            project, dummyTask(), 0, 0,
            listOf(ArtistNativeToolCall(tool = ArtistNativeToolKind.SELECT_ELEMENTS, selectMode = "INVERT")),
            editorContext = AiToolEditorContext(selectedElementIds = setOf("s_pink", "s_text")),
        )
        assertEquals(setOf("s_blue"), selInvert.selectedElementIds)

        val selByBrush = AiArtistNativeToolExecutor.executeBatch(
            project, dummyTask(), 0, 0,
            listOf(ArtistNativeToolCall(tool = ArtistNativeToolKind.SELECT_ELEMENTS, selectMode = "BY_BRUSH", brushStyle = "MARKER")),
        )
        assertEquals(setOf("s_blue"), selByBrush.selectedElementIds)

        // 2) Freehand Lasso around pink stroke only
        val lassoOutcome = AiArtistNativeToolExecutor.executeBatch(
            project, dummyTask(), 0, 0,
            listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.LASSO_CUTOUT,
                    lassoOp = "REPLACE",
                    points = listOf(
                        ArtistPoint(0.1f, 0.1f),
                        ArtistPoint(0.6f, 0.1f),
                        ArtistPoint(0.6f, 0.5f),
                        ArtistPoint(0.1f, 0.5f),
                    ),
                )
            ),
        )
        assertTrue(lassoOutcome.errors.isEmpty())
        assertTrue(lassoOutcome.selectedElementIds!!.isNotEmpty())
        assertTrue(lassoOutcome.selectedLassoPolygon!!.size >= 3)

        // 3) Transform selected element: move, recolor, lock
        val transformed = AiArtistNativeToolExecutor.executeBatch(
            project, dummyTask(), 0, 0,
            listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.TRANSFORM_SELECTION,
                    transformOp = "LOCK",
                    offsetX = 0.1f,
                    offsetY = 0.05f,
                    colorHex = "#FFE047",
                )
            ),
            editorContext = AiToolEditorContext(selectedElementIds = setOf("s_pink")),
        )
        val pinkAfter = transformed.updatedProject.layers.first().frames[0].elements.first { it.id == "s_pink" }
        assertTrue(pinkAfter.isLocked)
        assertEquals(0xFFFFE047L, pinkAfter.colorArgb)
        assertEquals(0.3f, pinkAfter.points[0].x, 0.001f)
    }

    @Test
    fun copyCutPasteAndDuplicateUseRealClipboard() {
        val project = baseProject()
        val copied = AiArtistNativeToolExecutor.executeBatch(
            project, dummyTask(), 0, 0,
            listOf(ArtistNativeToolCall(tool = ArtistNativeToolKind.COPY_PASTE_ELEMENTS, clipboardOp = "COPY")),
            editorContext = AiToolEditorContext(selectedElementIds = setOf("s_pink")),
        )
        assertNotNull(copied.copiedElements)
        assertEquals(1, copied.copiedElements!!.size)

        val pasted = AiArtistNativeToolExecutor.executeBatch(
            project, dummyTask(), 0, 0,
            listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.COPY_PASTE_ELEMENTS,
                    clipboardOp = "PASTE",
                    frameIndex = 2,
                    offsetX = 0.1f,
                    offsetY = 0.0f,
                )
            ),
            editorContext = AiToolEditorContext(clipboardElements = copied.copiedElements),
        )
        assertTrue(pasted.errors.isEmpty())
        assertEquals(1, pasted.updatedProject.layers.first().frames[2].elements.size)
        assertEquals(2, pasted.requestedJumpToFrame)

        val cut = AiArtistNativeToolExecutor.executeBatch(
            project, dummyTask(), 0, 0,
            listOf(ArtistNativeToolCall(tool = ArtistNativeToolKind.COPY_PASTE_ELEMENTS, clipboardOp = "CUT")),
            editorContext = AiToolEditorContext(selectedElementIds = setOf("s_blue")),
        )
        assertFalse(cut.updatedProject.layers.first().frames[0].elements.any { it.id == "s_blue" })
        assertEquals(1, cut.copiedElements!!.size)
    }

    @Test
    fun addTextAndPlaybackControlAndJsonParsingWorkCleanly() {
        val json = """
            {
              "thought":"Adding animated title and running playback",
              "intent":"ACT",
              "done":true,
              "reply":"Added kinetic title and started playback.",
              "tools":[
                {
                  "tool":"ADD_TEXT",
                  "text":"BOOM!",
                  "layerName":"SFX Title",
                  "startFrame":0,
                  "durationFrames":4,
                  "textFont":"BANGERS",
                  "textStyle":"NEON",
                  "textEffect":"FIRE",
                  "textAnimation":"TYPEWRITER",
                  "colorHex":"#FFE047",
                  "secondaryHex":"#FF1F71",
                  "textSize":0.12
                },
                {
                  "tool":"PLAYBACK_CONTROL",
                  "playbackAction":"PLAY",
                  "fps":24,
                  "startFrame":0
                }
              ]
            }
        """.trimIndent()

        val parsed = FirebaseAiArtistProvider.parseStepJson(json, modelLabel = "TestModel")
        assertEquals(2, parsed.toolCalls.size)
        val outcome = AiArtistNativeToolExecutor.executeBatch(baseProject(), dummyTask(), 0, 0, parsed.toolCalls)
        assertTrue(outcome.errors.isEmpty())
        assertEquals(24, outcome.updatedProject.fps)
        assertEquals("PLAY", outcome.playbackCommand?.action)

        val titleLayer = outcome.updatedProject.layers.first { it.name == "SFX Title" }
        assertEquals(TextFontFamily.BANGERS, titleLayer.frames[3].elements.first().textFont)
        assertEquals(TextStylePreset.NEON, titleLayer.frames[3].elements.first().textStyle)
        assertEquals(TextEffectKind.FIRE, titleLayer.frames[3].elements.first().textEffect)
        assertEquals(TextAnimationKind.TYPEWRITER, titleLayer.frames[3].elements.first().textAnimation)
        assertTrue(titleLayer.frames[0].elements.first().textContent!!.length <= titleLayer.frames[3].elements.first().textContent!!.length)
    }
}
