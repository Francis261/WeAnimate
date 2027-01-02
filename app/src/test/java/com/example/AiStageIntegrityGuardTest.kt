package com.example

import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.AiArtistQualityPolicy
import com.example.ai.artist.AiArtistStageIntegrityGuard
import com.example.ai.artist.AiArtistSystemPrompts
import com.example.ai.artist.AiDefectSeverity
import com.example.ai.artist.ArtistElementSpec
import com.example.ai.artist.ArtistLayerRole
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistPoint
import com.example.ai.artist.ArtistStepResponse
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.NativeArtistExecOutcome
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiStageIntegrityGuardTest {

    @Test
    fun trimCleanly_neverSlicesWordsMidWord() {
        val sample = "Construction guides complete. Advancing to Stage 2: Clean Line Art & Structural Details. Will ink definitive table structure."
        val trimmed = AiArtistStageIntegrityGuard.trimCleanly(sample, 100)
        assertTrue(trimmed.length <= 100)
        assertFalse("Must not end in broken word 'definiti…'", trimmed.contains("definiti"))
    }

    @Test
    fun isFuturePromiseNote_distinguishesPromiseFromCompletedFix() {
        assertTrue(AiArtistStageIntegrityGuard.isFuturePromiseNote("Advancing to Stage 2. Will ink definitive table structure."))
        assertTrue(AiArtistStageIntegrityGuard.isFuturePromiseNote("Moving to clean line art next turn"))
        assertFalse(AiArtistStageIntegrityGuard.isFuturePromiseNote("Filled tabletop quad and aligned ball contact shadow to y=0.71."))
    }

    @Test
    fun resolveSafeDrawLayerName_redirectsGuidesPropsAndSubjectsOffBg() {
        val (guideLayer, guideNote) = AiArtistStageIntegrityGuard.resolveSafeDrawLayerName(
            requestedLayerName = "BG",
            elements = listOf(ArtistElementSpec(label = "construction_centerline")),
            stageTitle = "Blocking",
            stageRole = ArtistLayerRole.SKETCH,
        )
        assertEquals("Guides", guideLayer)
        assertNotNull(guideNote)

        val (propLayer, propNote) = AiArtistStageIntegrityGuard.resolveSafeDrawLayerName(
            requestedLayerName = "BG",
            elements = listOf(ArtistElementSpec(label = "table_leg_front_left")),
            stageTitle = "Clean Line Art",
            stageRole = ArtistLayerRole.LINE_ART,
        )
        assertEquals("Table", propLayer)
        assertNotNull(propNote)

        val (lineLayer, lineNote) = AiArtistStageIntegrityGuard.resolveSafeDrawLayerName(
            requestedLayerName = "BG",
            elements = listOf(ArtistElementSpec(label = "hero_head")),
            stageTitle = "Clean Line Art",
            stageRole = ArtistLayerRole.LINE_ART,
        )
        assertEquals("AI Line Art", lineLayer)
        assertNotNull(lineNote)

        val (skyLayer, skyNote) = AiArtistStageIntegrityGuard.resolveSafeDrawLayerName(
            requestedLayerName = "BG",
            elements = listOf(
                ArtistElementSpec(
                    label = "sky_gradient",
                    filled = true,
                    points = listOf(
                        ArtistPoint(0f, 0f), ArtistPoint(1f, 0f),
                        ArtistPoint(1f, 1f), ArtistPoint(0f, 1f),
                    ),
                ),
            ),
            stageTitle = "Background",
            stageRole = ArtistLayerRole.BACKGROUND,
        )
        assertEquals("BG", skyLayer)
        assertNull(skyNote)
    }

    @Test
    fun autoHideLeftoverGuides_hidesAiGuidesOnlyAndPreservesHumanArtwork() {
        val aiGuideLayer = LayerData(id = "ai_guide_layer", name = "Construction Guides", isVisible = true, frames = listOf(FrameData()))
        val userGuideLayer = LayerData(id = "user_guide_layer", name = "My Guide Notes", isVisible = true, frames = listOf(FrameData()))
        val aiGuideEl = StrokeElement(id = "ai_g_el", label = "construction_axis", isHidden = false, creationSource = "ai_artist")
        val userGuideEl = StrokeElement(id = "user_g_el", label = "construction_axis", isHidden = false, creationSource = "user")
        val mainLayer = LayerData(
            id = "main_layer",
            name = "Hero",
            isVisible = true,
            frames = listOf(FrameData(elements = listOf(aiGuideEl, userGuideEl))),
        )
        val project = ProjectData(title = "Test", layers = listOf(aiGuideLayer, userGuideLayer, mainLayer), frameCount = 1)
        val (cleaned, hiddenCount) = AiArtistStageIntegrityGuard.autoHideLeftoverGuides(
            project = project,
            aiAuthoredLayerIds = setOf("ai_guide_layer"),
            aiAuthoredElementIds = setOf("ai_g_el"),
        )
        assertEquals(2, hiddenCount)
        assertFalse(cleaned.layers.first { it.id == "ai_guide_layer" }.isVisible)
        assertTrue(cleaned.layers.first { it.id == "user_guide_layer" }.isVisible)
        val cleanedEls = cleaned.layers.first { it.id == "main_layer" }.frames.first().elements
        assertTrue(cleanedEls.first { it.id == "ai_g_el" }.isHidden)
        assertFalse(cleanedEls.first { it.id == "user_g_el" }.isHidden)
    }

    @Test
    fun wireframePropOnBg_isCaughtByQualityPolicyAndSayVsDoMismatch() {
        val wireframeTableCall = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
            layerName = "BG",
            elements = List(8) { idx ->
                ArtistElementSpec(
                    shape = "OVAL",
                    label = "table_part_$idx",
                    filled = false,
                    fillHex = "",
                    points = listOf(ArtistPoint(0.1f, 0.2f), ArtistPoint(0.9f, 0.9f)),
                )
            },
        )
        assertTrue(AiArtistQualityPolicy.isWireframePropDraw(wireframeTableCall))

        val stepResp = ArtistStepResponse(
            observation = "Table wireframe visible",
            critique = "Needs inking",
            detectedIssues = emptyList(),
            correctionsNote = "Advancing to Stage 2: Clean Line Art. Will ink definitive table structure.",
            decisionNote = "",
            reply = "Moving to clean line art — inking the table structure.",
            stageComplete = true,
            toolCalls = listOf(wireframeTableCall),
        )
        val exec = NativeArtistExecOutcome(
            updatedProject = ProjectData(title = "T", layers = emptyList(), frameCount = 1),
            updatedTask = ArtistTaskState(originalRequest = "Draw table", mainObjective = "Draw table"),
            activeLayerIndex = 0,
            appliedOps = listOf("Drew 8 element(s)"),
            skippedDuplicates = 0,
            elementsAddedCount = 8,
        )
        val mismatch = AiArtistStageIntegrityGuard.detectStageSayVsDoMismatch(stepResp, exec, "Clean Line Art")
        assertNotNull(mismatch)
        assertTrue(mismatch!!.contains("PLACE_STUDIO_PROP"))

        val summary = AiArtistStageIntegrityGuard.buildHonestStepSummary(
            stepResp = stepResp,
            exec = exec,
            curStageIndex = 0,
            totalStages = 5,
            stageTitle = "Clean Line Art",
            autoHiddenGuides = 2,
            sayVsDoMismatch = mismatch,
        )
        assertTrue(summary.contains("Done: added 8 element(s) · hid 2 guide(s)"))
        assertTrue(summary.contains("Planned:"))
        assertFalse("Future promise must not be labelled Fix:", summary.contains("\nFix:"))
        assertTrue(summary.contains("Check:"))
    }

    @Test
    fun crossFrameConsistency_detectsVolumePoppingMotionJumpAndSurfaceClipping() {
        val tableLayer = LayerData(
            id = "table",
            name = "Table",
            frames = List(3) {
                FrameData(
                    elements = listOf(
                        StrokeElement(
                            points = listOf(NormalizedPoint(0.1f, 0.70f), NormalizedPoint(0.9f, 0.85f)),
                            shapeFilled = true,
                            fillColorArgb = 0xFF8B5A2BL,
                        ),
                    ),
                )
            },
        )
        val ballLayer = LayerData(
            id = "ball",
            name = "Ball",
            frames = listOf(
                FrameData(
                    elements = listOf(
                        StrokeElement(points = listOf(NormalizedPoint(0.45f, 0.10f), NormalizedPoint(0.55f, 0.20f))),
                    ),
                ),
                FrameData(
                    // Huge jump down + volume pop + deep clipping below table y=0.70
                    elements = listOf(
                        StrokeElement(points = listOf(NormalizedPoint(0.35f, 0.65f), NormalizedPoint(0.65f, 0.92f))),
                    ),
                ),
                FrameData(
                    elements = listOf(
                        StrokeElement(points = listOf(NormalizedPoint(0.45f, 0.60f), NormalizedPoint(0.55f, 0.70f))),
                    ),
                ),
            ),
        )
        val project = ProjectData(title = "Bounce", layers = listOf(tableLayer, ballLayer), frameCount = 3)
        val issues = AiArtistStageIntegrityGuard.analyzeCrossFrameAnimationConsistency(project)
        assertTrue("Should flag volume jump", issues.any { it.problem.contains("Volume jumped") })
        assertTrue("Should flag large motion jump", issues.any { it.problem.contains("Large motion jump") })
        assertTrue("Should flag surface clipping as HIGH", issues.any { it.severity == AiDefectSeverity.HIGH && it.problem.contains("clips") })
    }

    @Test
    fun systemPrompts_discourageUnrequestedGuidesAndRequireKeyframeRigAnimation() {
        assertTrue(AiArtistSystemPrompts.PLAN_SYSTEM_PROMPT.contains("DO NOT add a visible \"Construction Guides\" stage"))
        assertTrue(AiArtistSystemPrompts.PLAN_SYSTEM_PROMPT.contains("TWEEN_FRAMES"))
        assertTrue(AiArtistSystemPrompts.STEP_SYSTEM_PROMPT.contains("DO NOT draw visible construction guides"))
        assertTrue(AiArtistSystemPrompts.STEP_SYSTEM_PROMPT.contains("Author KEY POSES ONLY"))
    }
}
