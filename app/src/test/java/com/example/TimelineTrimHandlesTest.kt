package com.example

import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.AudioTrackData
import com.example.data.model.CameraKeyframe
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.ProjectData
import com.example.data.model.SceneMarker
import com.example.data.model.SfxClip
import com.example.engine.AudioMixerEngine
import com.example.ui.components.TrimAccentAmber
import com.example.ui.components.collectSnapTargets
import com.example.ui.components.detectLayerTypeBadge
import com.example.ui.components.computeClipDurationSeconds
import com.example.ui.components.computeClipExpandedCount
import com.example.ui.components.computeExpandedFrameStart
import com.example.ui.components.computeFrameSpans
import com.example.ui.components.computeRulerTimecodeLabel
import com.example.ui.components.formatTimecodeSeconds
import com.example.ui.components.formatTrimDurationLabel
import com.example.ui.components.resolveAudioTrimMs
import com.example.ui.components.resolvePlayheadFrame
import com.example.ui.components.resolveTrimEndFrame
import com.example.ui.components.resolveTrimStartFrame
import com.example.ui.components.snapFrameToTargets
import com.example.ui.components.timelineCellWidthDp
import com.example.ui.components.timelineGapDp
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TimelineTrimHandlesTest {

    @Test
    fun frameSpans_matchCellWidthFormulaAndZoomScaling() {
        val holds = listOf(1, 2, 1, 10)
        val spans = computeFrameSpans(
            frameCount = holds.size,
            holdForFrame = { holds[it] },
            gapDp = 4f,
        )

        assertEquals(4, spans.size)
        assertEquals(0f, spans[0].startDp, 0.001f)
        assertEquals(46f, spans[0].widthDp, 0.001f)
        assertEquals(50f, spans[1].startDp, 0.001f)
        assertEquals(64f, spans[1].widthDp, 0.001f)
        assertEquals(118f, spans[2].startDp, 0.001f)
        assertEquals(46f, spans[2].widthDp, 0.001f)
        assertEquals(168f, spans[3].startDp, 0.001f)
        assertEquals(118f, spans[3].widthDp, 0.001f)
        assertEquals(timelineCellWidthDp(1), 46f, 0.001f)
        assertEquals(timelineCellWidthDp(99), 118f, 0.001f)

        val zoomed = computeFrameSpans(frameCount = 2, holdForFrame = { 1 }, zoomScale = 1.5f)
        assertEquals(69f, zoomed[0].widthDp, 0.001f)
        assertEquals(6f, timelineGapDp(1.5f), 0.001f)
        assertEquals(75f, zoomed[1].startDp, 0.001f)
    }

    @Test
    fun trimAccentColor_isNotWhite() {
        assertNotEquals(Color.White, TrimAccentAmber)
    }

    @Test
    fun resolveTrimStartAndEndFrames_clampStrictly() {
        val spansPx = listOf(
            0f to 46f,
            50f to 96f,
            100f to 146f,
            150f to 196f,
        )

        assertEquals(0, resolveTrimStartFrame(-500f, spansPx, maxEndFrame = 3))
        assertEquals(1, resolveTrimStartFrame(52f, spansPx, maxEndFrame = 3))
        assertEquals(1, resolveTrimStartFrame(400f, spansPx, maxEndFrame = 1))

        assertEquals(2, resolveTrimEndFrame(-200f, spansPx, minStartFrame = 2))
        assertEquals(2, resolveTrimEndFrame(144f, spansPx, minStartFrame = 2))
        assertEquals(3, resolveTrimEndFrame(999f, spansPx, minStartFrame = 0))
    }

    @Test
    fun resolvePlayheadAndAudioTrim_snapAndClamp() {
        val spansPx = listOf(0f to 46f, 50f to 96f, 100f to 146f)
        assertEquals(0, resolvePlayheadFrame(-10f, spansPx))
        assertEquals(1, resolvePlayheadFrame(70f, spansPx))
        assertEquals(2, resolvePlayheadFrame(200f, spansPx))

        assertEquals(0L, resolveAudioTrimMs(-0.2f, 4000L))
        assertEquals(1000L, resolveAudioTrimMs(0.25f, 4000L))
        assertEquals(4000L, resolveAudioTrimMs(1.5f, 4000L))
    }

    @Test
    fun layerAndAudioTrimModels_isolateAndSerializeCleanly() {
        val l0 = LayerData(
            name = "Background",
            frames = List(6) { FrameData() },
            trimStartFrame = null,
            trimEndFrame = null,
        )
        val l1 = LayerData(
            name = "Hero",
            frames = List(6) { FrameData() },
            trimStartFrame = 1,
            trimEndFrame = 4,
        )
        assertFalse(l0.hasTrimRange)
        assertTrue(l0.isFrameInTrimRange(0, 6))
        assertTrue(l0.isFrameInTrimRange(5, 6))
        assertTrue(l1.hasTrimRange)
        assertFalse(l1.isFrameInTrimRange(0, 6))
        assertTrue(l1.isFrameInTrimRange(1, 6))
        assertTrue(l1.isFrameInTrimRange(4, 6))
        assertFalse(l1.isFrameInTrimRange(5, 6))

        val audio = AudioTrackData(
            filePath = "/tmp/music.m4a",
            displayName = "Beat",
            durationMs = 5000L,
            trimStartMs = 800L,
            trimEndMs = 3600L,
        )
        assertTrue(audio.hasTrim)
        assertEquals(2800L, audio.trimmedDurationMs)

        val project = ProjectData(
            title = "TrimRoundTrip",
            frameCount = 6,
            fps = 12,
            layers = listOf(l0, l1),
            audioTrack = audio,
        )
        val json = AnimationJsonSerializer.toJson(project)
        val restored = AnimationJsonSerializer.fromJson(json)

        assertEquals(null, restored.layers[0].trimStartFrame)
        assertEquals(null, restored.layers[0].trimEndFrame)
        assertEquals(1, restored.layers[1].trimStartFrame)
        assertEquals(4, restored.layers[1].trimEndFrame)
        assertEquals(800L, restored.audioTrack?.trimStartMs)
        assertEquals(3600L, restored.audioTrack?.trimEndMs)
    }

    @Test
    fun durationAndTimecodeHelpers_accountForFrameHoldsAndFps() {
        val holds = listOf(2, 1, 3, 1)
        assertEquals(0, computeExpandedFrameStart(0, { holds[it] }))
        assertEquals(2, computeExpandedFrameStart(1, { holds[it] }))
        assertEquals(3, computeExpandedFrameStart(2, { holds[it] }))
        assertEquals(6, computeExpandedFrameStart(3, { holds[it] }))

        assertEquals(4, computeClipExpandedCount(1, 2, { holds[it] }))
        val dur = computeClipDurationSeconds(1, 2, fps = 12, holdForFrame = { holds[it] })
        assertEquals(4f / 12f, dur, 0.0001f)
        assertEquals("0.33s", formatTrimDurationLabel(dur))
        assertEquals("00:00.33", formatTimecodeSeconds(dur))
        assertEquals("01:02.50", formatTimecodeSeconds(62.5f))
        assertTrue(computeClipDurationSeconds(0, 3, fps = 0, holdForFrame = { holds[it] }) > 0f)
    }

    @Test
    fun emptySpans_returnZeroSafely() {
        assertEquals(0, resolveTrimStartFrame(50f, emptyList(), maxEndFrame = 0))
        assertEquals(0, resolveTrimEndFrame(50f, emptyList(), minStartFrame = 0))
        assertEquals(0, resolvePlayheadFrame(50f, emptyList()))
        assertTrue(computeFrameSpans(0, { 1 }).isEmpty())
    }

    @Test
    fun collectSnapTargets_includesMarkersKeyframesSfxAndOtherLayerTrims() {
        val l0 = LayerData(name = "BG", frames = List(8) { FrameData() }, trimStartFrame = 2, trimEndFrame = 6)
        val l1 = LayerData(name = "Hero", frames = List(8) { FrameData() }, trimStartFrame = 1, trimEndFrame = 5)
        val project = ProjectData(
            title = "SnapTest",
            frameCount = 8,
            fps = 12,
            layers = listOf(l0, l1),
            sceneMarkers = listOf(SceneMarker(frameIndex = 3, name = "Drop")),
            cameraKeyframes = listOf(CameraKeyframe(frameIndex = 4)),
            sfxClips = listOf(SfxClip(filePath = "/tmp/pop.m4a", displayName = "Pop", frameIndex = 5)),
        )

        val targets = collectSnapTargets(project, activeLayerIndex = 1, linkTrimAllLayers = false)
        assertTrue(targets.any { it.frameIndex == 0 && it.label == "Start" })
        assertTrue(targets.any { it.frameIndex == 7 && it.label == "End" })
        assertTrue(targets.any { it.frameIndex == 3 && it.label == "Drop" })
        assertTrue(targets.any { it.frameIndex == 4 && it.label == "KF" })
        assertTrue(targets.any { it.frameIndex == 5 && it.label == "SFX" })
        assertTrue(targets.any { it.frameIndex == 2 && it.label == "BG In" })
        assertTrue(targets.any { it.frameIndex == 6 && it.label == "BG Out" })
        // Active layer's own edges must be excluded when trimming per-layer
        assertFalse(targets.any { it.label.startsWith("Hero ") })

        val linkedTargets = collectSnapTargets(project, activeLayerIndex = 1, linkTrimAllLayers = true)
        assertFalse(linkedTargets.any { it.label == "BG In" })
    }

    @Test
    fun snapFrameToTargets_snapsInsideThresholdAndIgnoresOutside() {
        val spansPx = listOf(
            0f to 46f,
            50f to 96f,
            100f to 146f,
            150f to 196f,
        )
        val l0 = LayerData(name = "BG", frames = List(4) { FrameData() })
        val project = ProjectData(
            title = "SnapMath",
            frameCount = 4,
            fps = 12,
            layers = listOf(l0),
            sceneMarkers = listOf(SceneMarker(frameIndex = 2, name = "Beat")),
        )
        val targets = collectSnapTargets(project, activeLayerIndex = 0, linkTrimAllLayers = false)

        val snapped = snapFrameToTargets(
            dragXPx = 107f,
            candidateFrame = 1,
            spansPx = spansPx,
            targets = targets,
            thresholdPx = 10f,
            useEndEdge = false,
        )
        assertEquals(2, snapped.frameIndex)
        assertEquals(100f, snapped.snapEdgePx ?: -1f, 0.001f)
        assertEquals("Beat", snapped.label)

        val missed = snapFrameToTargets(
            dragXPx = 75f,
            candidateFrame = 1,
            spansPx = spansPx,
            targets = targets,
            thresholdPx = 10f,
            useEndEdge = false,
        )
        assertEquals(1, missed.frameIndex)
        assertNull(missed.snapEdgePx)
        assertNull(missed.label)

        val snappedEnd = snapFrameToTargets(
            dragXPx = 142f,
            candidateFrame = 2,
            spansPx = spansPx,
            targets = targets,
            thresholdPx = 10f,
            useEndEdge = true,
        )
        assertEquals(2, snappedEnd.frameIndex)
        assertEquals(146f, snappedEnd.snapEdgePx ?: -1f, 0.001f)
    }

    @Test
    fun computeRulerTimecodeLabel_usesHalfSecondAndQuarterSecondSteps() {
        assertEquals("0.0s", computeRulerTimecodeLabel(0, fps = 12, holdForFrame = { 1 }, zoomScale = 1f))
        assertNull(computeRulerTimecodeLabel(3, fps = 12, holdForFrame = { 1 }, zoomScale = 1f))
        assertEquals("0.5s", computeRulerTimecodeLabel(6, fps = 12, holdForFrame = { 1 }, zoomScale = 1f))
        assertEquals("1.0s", computeRulerTimecodeLabel(12, fps = 12, holdForFrame = { 1 }, zoomScale = 1f))

        assertEquals("0.25s", computeRulerTimecodeLabel(3, fps = 12, holdForFrame = { 1 }, zoomScale = 1.8f))
        assertEquals("0.5s", computeRulerTimecodeLabel(6, fps = 12, holdForFrame = { 1 }, zoomScale = 1.8f))
        assertEquals("0.75s", computeRulerTimecodeLabel(9, fps = 12, holdForFrame = { 1 }, zoomScale = 1.8f))
    }

    @Test
    fun exportFrameRange_respectsPerLayerAndFullFilmChoice() {
        val l0 = LayerData(name = "BG", frames = List(10) { FrameData() })
        val l1 = LayerData(name = "Hero", frames = List(10) { FrameData() }, trimStartFrame = 2, trimEndFrame = 7)
        val project = ProjectData(
            title = "ExportRange",
            frameCount = 10,
            fps = 12,
            layers = listOf(l0, l1),
            loopInFrame = 1,
            loopOutFrame = 8,
        )

        // Isolated per-layer trim overrides loop range when Sync All is OFF
        assertEquals(2 to 7, project.trimmedRangeForExport(activeLayerIndex = 1, linkTrimAllLayers = false))
        assertEquals(2 to 7, project.resolveExportFrameRange(activeLayerIndex = 1, linkTrimAllLayers = false, exportTrimmedOnly = true))
        // Full film ignores trim/loop range
        assertEquals(0 to 9, project.resolveExportFrameRange(activeLayerIndex = 1, linkTrimAllLayers = false, exportTrimmedOnly = false))
        // Sync All uses project loop range
        assertEquals(1 to 8, project.trimmedRangeForExport(activeLayerIndex = 1, linkTrimAllLayers = true))
        assertEquals(1 to 8, project.resolveExportFrameRange(activeLayerIndex = 1, linkTrimAllLayers = true, exportTrimmedOnly = true))
    }

    @Test
    fun voiceoverTrack_persistsIndependentlyAndMixesAlongsideMusicAndSfx() {
        val music = AudioTrackData(
            filePath = "/tmp/music.m4a",
            displayName = "Backing Track",
            durationMs = 5000L,
            volume = 0.8f,
        )
        val vo = AudioTrackData(
            filePath = "/tmp/vo.m4a",
            displayName = "Voiceover 1.m4a",
            durationMs = 3000L,
            volume = 1.0f,
            trimStartMs = 200L,
            trimEndMs = 2500L,
        )
        val sfx = SfxClip(
            filePath = "/tmp/boom.m4a",
            displayName = "Boom",
            frameIndex = 2,
        )
        val project = ProjectData(
            title = "MultiTrackAudio",
            frameCount = 12,
            fps = 12,
            layers = listOf(LayerData(name = "Main", frames = List(12) { FrameData() })),
            audioTrack = music,
            voiceoverTrack = vo,
            sfxClips = listOf(sfx),
        )

        val restored = AnimationJsonSerializer.fromJson(AnimationJsonSerializer.toJson(project))
        assertEquals("/tmp/music.m4a", restored.audioTrack?.filePath)
        assertEquals("/tmp/vo.m4a", restored.voiceoverTrack?.filePath)
        assertEquals(200L, restored.voiceoverTrack?.trimStartMs)
        assertEquals(2500L, restored.voiceoverTrack?.trimEndMs)
        assertEquals(1, restored.sfxClips.size)

        val (scheduled, _) = AudioMixerEngine.buildSchedule(restored, exportFps = 12, exportAllScenes = false)
        assertEquals(3, scheduled.size)
        assertTrue(scheduled.any { it.filePath == "/tmp/music.m4a" })
        assertTrue(scheduled.any { it.filePath == "/tmp/vo.m4a" && it.trimStartMs == 200L })
        assertTrue(scheduled.any { it.filePath == "/tmp/boom.m4a" })
    }

    @Test
    fun detectLayerTypeBadge_identifiesVideoBackgroundTextAndDrawingLayers() {
        val drawLayer = LayerData(name = "Layer 1", frames = List(2) { FrameData() })
        val textLayer = LayerData(name = "Text", frames = List(2) { FrameData() })
        val bgLayer = LayerData(name = "Photo BG", frames = List(2) { FrameData() }, staticImagePath = "/tmp/bg.png")
        val videoLayer = LayerData(name = "Rotoscope Video", frames = List(2) { FrameData() })

        assertNull(detectLayerTypeBadge(drawLayer))
        assertEquals("TXT", detectLayerTypeBadge(textLayer)?.first)
        assertEquals("BG", detectLayerTypeBadge(bgLayer)?.first)
        assertEquals("VID", detectLayerTypeBadge(videoLayer)?.first)
    }
}
