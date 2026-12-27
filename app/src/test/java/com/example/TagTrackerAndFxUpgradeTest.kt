package com.example

import android.graphics.BitmapFactory
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.AudioTrackData
import com.example.data.model.BrushStyle
import com.example.data.model.BrushTrackerTag
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.LayerTransform
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.SfxClip
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import com.example.engine.FxIsolationEngine
import com.example.engine.FxWorkspaceTool
import com.example.engine.TagTrackerEngine
import com.example.engine.TagUsageKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.io.path.createTempDirectory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TagTrackerAndFxUpgradeTest {

    @Test
    fun uniqueTagNameAndDuplicateDetection_areCaseInsensitive() {
        val existing = listOf(
            BrushTrackerTag(id = "t1", name = "Tag-01"),
            BrushTrackerTag(id = "t2", name = "tag-02"),
            BrushTrackerTag(id = "t3", name = "Hero Jacket"),
        )
        assertEquals("Tag-03", TagTrackerEngine.generateUniqueTagName(existing))
        assertEquals("t3", TagTrackerEngine.findDuplicateTag(existing, "  hero jacket ")?.id)
        assertNull(TagTrackerEngine.findDuplicateTag(existing, "Hero Jacket", excludeTagId = "t3"))
        assertNull(TagTrackerEngine.findDuplicateTag(existing, "Unique Name"))
        assertEquals(listOf("t3"), TagTrackerEngine.filterTagsByQuery(existing, "jacket").map { it.id })
        assertEquals(3, TagTrackerEngine.filterTagsByQuery(existing, "  ").size)
    }

    @Test
    fun collectTagUsagesAndJsonRoundTrip_coverAllMediaAndElementKinds() {
        val tagId = "tag_hero"
        val project = ProjectData(
            title = "All Tags",
            trackerTags = listOf(BrushTrackerTag(id = tagId, name = "Hero", badgeColorArgb = 0xFFFF1F71L)),
            referenceImagePath = "/tmp/ref.png",
            referenceImageTagId = tagId,
            audioTrack = AudioTrackData(filePath = "/tmp/bgm.mp3", displayName = "BGM", durationMs = 2000L, trackerTagId = tagId),
            voiceoverTrack = AudioTrackData(filePath = "/tmp/vo.mp3", displayName = "VO", durationMs = 1500L, trackerTagId = tagId),
            sfxClips = listOf(SfxClip(id = "s1", filePath = "/tmp/boom.wav", displayName = "Boom", frameIndex = 2, trackerTagId = tagId)),
            layers = listOf(
                LayerData(
                    id = "l1",
                    name = "Character",
                    trackerTagId = tagId,
                    frames = listOf(
                        FrameData(
                            elements = listOf(
                                StrokeElement(id = "e_stroke", points = listOf(NormalizedPoint(0.1f, 0.1f)), brushStyle = BrushStyle.PEN, trackerTagId = tagId),
                                StrokeElement(id = "e_fill", points = listOf(NormalizedPoint(0.2f, 0.2f)), fillColorArgb = 0xFF00E5A3L, trackerTagId = tagId),
                                StrokeElement(id = "e_shape", points = listOf(NormalizedPoint(0.3f, 0.3f)), shapeKind = ShapeKind.OVAL, trackerTagId = tagId),
                                StrokeElement(id = "e_text", points = listOf(NormalizedPoint(0.4f, 0.4f)), textContent = "POW!", trackerTagId = tagId),
                                StrokeElement(id = "e_img", points = listOf(NormalizedPoint(0.5f, 0.5f)), fillBitmapPath = "/tmp/cut.png", trackerTagId = tagId),
                                StrokeElement(id = "e_other", points = listOf(NormalizedPoint(0.6f, 0.6f)), trackerTagId = "other"),
                            )
                        )
                    ),
                )
            ),
        )

        val restored = AnimationJsonSerializer.fromJson(AnimationJsonSerializer.toJson(project))
        val usages = TagTrackerEngine.collectTagUsages(restored, tagId)
        val kinds = usages.map { it.kind }.toSet()
        assertEquals(
            setOf(
                TagUsageKind.REFERENCE,
                TagUsageKind.AUDIO,
                TagUsageKind.VOICEOVER,
                TagUsageKind.SFX,
                TagUsageKind.LAYER,
                TagUsageKind.STROKE,
                TagUsageKind.FILL,
                TagUsageKind.SHAPE,
                TagUsageKind.TEXT,
                TagUsageKind.IMAGE,
            ),
            kinds,
        )
        assertEquals(10, TagTrackerEngine.countAllTagUsages(restored)[tagId])
        assertEquals(1, TagTrackerEngine.countAllTagUsages(restored)["other"])
    }

    @Test
    fun fxWorkspaceTools_separateBrushDrawFromPaintFillAndIncludePan() {
        assertEquals("Brush", FxWorkspaceTool.BRUSH.label)
        assertEquals("Paint", FxWorkspaceTool.PAINT_FILL.label)
        assertEquals("Pan", FxWorkspaceTool.PAN.label)
    }

    @Test
    fun computeFocalZoomPan_keepsPointUnderCentroidStationary() {
        val vw = 600f
        val vh = 400f
        val centroidX = 420f
        val centroidY = 260f
        val curZoom = 1.0f
        val curPanX = 0f
        val curPanY = 0f

        val (nextZoom, nextPanX, nextPanY) = FxIsolationEngine.computeFocalZoomPan(
            currentZoom = curZoom,
            currentPanX = curPanX,
            currentPanY = curPanY,
            zoomFactor = 2.0f,
            panDeltaX = 0f,
            panDeltaY = 0f,
            centroidX = centroidX,
            centroidY = centroidY,
            viewportW = vw,
            viewportH = vh,
        )
        assertEquals(2.0f, nextZoom, 1e-4f)
        // Before zoom, offset of centroid from center was (120, 60) -> local content coord = (120, 60)
        // After 2x zoom, that content coord must still sit at screen offset (120, 60): pan + 2*(120) = 120 => pan = -120
        assertEquals(-120f, nextPanX, 1e-3f)
        assertEquals(-60f, nextPanY, 1e-3f)
    }

    @Test
    fun floodFillWorkingFrameToElement_fillsInsideBoxWithoutLeakingOutside() {
        val tmpDir = createTempDirectory("fx_fill_test").toFile()
        try {
            val boxStroke = StrokeElement(
                id = "box",
                points = listOf(
                    NormalizedPoint(0.25f, 0.25f),
                    NormalizedPoint(0.75f, 0.25f),
                    NormalizedPoint(0.75f, 0.75f),
                    NormalizedPoint(0.25f, 0.75f),
                    NormalizedPoint(0.25f, 0.25f),
                ),
                colorArgb = 0xFF000000L,
                strokeWidthNorm = 0.025f,
                brushStyle = BrushStyle.PEN,
            )
            val layer = LayerData(name = "Ink", frames = listOf(FrameData(elements = listOf(boxStroke))))
            val filled = FxIsolationEngine.floodFillWorkingFrameToElement(
                layer = layer,
                workingFrame = layer.frames.first(),
                existingPaintStrokes = emptyList(),
                frameIndex = 0,
                resolvedTransform = LayerTransform(),
                tapCanvasNorm = NormalizedPoint(0.5f, 0.5f),
                fillColorArgb = 0xFFFF1F71L,
                opacity = 1f,
                canvasBackgroundArgb = 0xFFFFFFFFL,
                selectionMaskPolygons = emptyList(),
                outputDir = tmpDir,
                aspectRatio = 1f,
                tolerance = 36,
                fillSize = 240,
            )
            assertNotNull(filled)
            val path = filled!!.fillBitmapPath
            assertNotNull(path)
            assertTrue(File(path!!).exists())
            // Tightly cropped fill should stay inside the box (~0.25..0.75), not bleed to edges (0..1)
            assertTrue("Expected left bound > 0.20, was ${filled.points[0].x}", filled.points[0].x > 0.20f)
            assertTrue("Expected right bound < 0.80, was ${filled.points[1].x}", filled.points[1].x < 0.80f)
            val bmp = BitmapFactory.decodeFile(path)
            assertNotNull(bmp)
            val centerPx = bmp.getPixel(bmp.width / 2, bmp.height / 2)
            assertEquals(0xFFFF1F71.toInt(), centerPx)
            bmp.recycle()
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun bulkTagActions_recolorHideMuteAndExportFilter_workAcrossProject() {
        val tagId = "tag_fx"
        val skipTagId = "tag_guide"
        val project = ProjectData(
            title = "Bulk Test",
            trackerTags = listOf(
                BrushTrackerTag(id = tagId, name = "FX", badgeColorArgb = 0xFFFF1F71L),
                BrushTrackerTag(id = skipTagId, name = "Guides", badgeColorArgb = 0xFF33B5E5L, skipOnExport = true),
            ),
            referenceImagePath = "/tmp/ref.png",
            referenceImageTagId = skipTagId,
            audioTrack = AudioTrackData(filePath = "/tmp/bgm.mp3", displayName = "BGM", durationMs = 2000L, trackerTagId = tagId),
            voiceoverTrack = AudioTrackData(filePath = "/tmp/vo.mp3", displayName = "VO", durationMs = 1500L, trackerTagId = skipTagId),
            sfxClips = listOf(
                SfxClip(id = "s1", filePath = "/tmp/hit.wav", displayName = "Hit", frameIndex = 1, trackerTagId = tagId),
                SfxClip(id = "s2", filePath = "/tmp/cue.wav", displayName = "Cue", frameIndex = 2, trackerTagId = skipTagId),
            ),
            layers = listOf(
                LayerData(
                    id = "l_main",
                    name = "Main",
                    frames = listOf(
                        FrameData(
                            elements = listOf(
                                StrokeElement(id = "e1", points = listOf(NormalizedPoint(0.2f, 0.2f)), colorArgb = 0xFF000000L, trackerTagId = tagId),
                                StrokeElement(id = "e2", points = listOf(NormalizedPoint(0.3f, 0.3f)), colorArgb = 0xFF111111L, fillColorArgb = 0xFF222222L, trackerTagId = skipTagId),
                            )
                        )
                    ),
                ),
                LayerData(
                    id = "l_guide",
                    name = "Rough Guide",
                    trackerTagId = skipTagId,
                    frames = listOf(
                        FrameData(
                            elements = listOf(
                                StrokeElement(id = "e3", points = listOf(NormalizedPoint(0.4f, 0.4f)))
                            )
                        )
                    ),
                ),
            ),
        )

        // JSON round-trip preserves skipOnExport
        val restored = AnimationJsonSerializer.fromJson(AnimationJsonSerializer.toJson(project))
        assertEquals(false, restored.trackerTags.first { it.id == tagId }.skipOnExport)
        assertEquals(true, restored.trackerTags.first { it.id == skipTagId }.skipOnExport)

        // Recolor all elements matching tagId
        val (recolored, recolorCount) = TagTrackerEngine.recolorByTag(restored, tagId, 0xFF00E5A3L)
        assertEquals(1, recolorCount)
        assertEquals(0xFF00E5A3L, recolored.layers[0].frames[0].elements[0].colorArgb)
        assertEquals(0xFF111111L, recolored.layers[0].frames[0].elements[1].colorArgb)

        // Hide / Show by tag
        val (hidden, hideCount) = TagTrackerEngine.setHiddenByTag(recolored, skipTagId, hidden = true)
        assertTrue(hideCount >= 1)
        assertEquals(false, hidden.layers[1].isVisible)
        val (shown, showCount) = TagTrackerEngine.setHiddenByTag(hidden, skipTagId, hidden = false)
        assertTrue(showCount >= 1)
        assertEquals(true, shown.layers[1].isVisible)

        // Mute / Unmute by tag across audio, voiceover, and SFX
        val (muted, muteCount) = TagTrackerEngine.setMutedByTag(shown, tagId, muted = true)
        assertEquals(2, muteCount) // audioTrack + s1
        assertEquals(true, muted.audioTrack?.isMuted)
        assertEquals(true, muted.sfxClips.first { it.id == "s1" }.isMuted)
        assertEquals(false, muted.sfxClips.first { it.id == "s2" }.isMuted)
        val (unmuted, _) = TagTrackerEngine.setMutedByTag(muted, tagId, muted = false)
        assertEquals(false, unmuted.audioTrack?.isMuted)
        assertEquals(false, unmuted.sfxClips.first { it.id == "s1" }.isMuted)

        // Export filter hides tagged layers/elements, mutes tagged audio/VO/SFX, and nulls tagged reference
        val filtered = TagTrackerEngine.filterProjectForExport(restored)
        assertNull(filtered.referenceImagePath)
        assertEquals(true, filtered.voiceoverTrack?.isMuted)
        assertEquals(false, filtered.audioTrack?.isMuted)
        assertEquals(false, filtered.sfxClips.first { it.id == "s1" }.isMuted)
        assertEquals(true, filtered.sfxClips.first { it.id == "s2" }.isMuted)
        assertEquals(true, filtered.layers[0].isVisible)
        assertEquals(false, filtered.layers[1].isVisible)
        assertEquals(false, filtered.layers[0].frames[0].elements[0].isHidden)
        assertEquals(true, filtered.layers[0].frames[0].elements[1].isHidden)
    }

    @Test
    fun sampleBitmapColorAt_samplesSolidPixelAndFallsBackOnTransparentOrNull() {
        assertEquals("Pick", FxWorkspaceTool.EYEDROPPER.label)
        val fallback = 0xFF123456L
        assertEquals(fallback, FxIsolationEngine.sampleBitmapColorAt(null, NormalizedPoint(0.5f, 0.5f), fallback))

        val bmp = android.graphics.Bitmap.createBitmap(10, 10, android.graphics.Bitmap.Config.ARGB_8888)
        try {
            bmp.eraseColor(android.graphics.Color.TRANSPARENT)
            bmp.setPixel(5, 5, 0xFFFF1F71.toInt())
            assertEquals(0xFFFF1F71L, FxIsolationEngine.sampleBitmapColorAt(bmp, NormalizedPoint(0.55f, 0.55f), fallback))
            assertEquals(fallback, FxIsolationEngine.sampleBitmapColorAt(bmp, NormalizedPoint(0.1f, 0.1f), fallback))
        } finally {
            bmp.recycle()
        }
    }
}

