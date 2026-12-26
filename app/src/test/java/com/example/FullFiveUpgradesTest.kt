package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.cloud.CloudMediaInspector
import com.example.cloud.CloudSyncStatus
import com.example.data.local.EditorUiPrefs
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.AudioTrackData
import com.example.data.model.FrameData
import com.example.data.model.LassoSelectionOp
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.SfxClip
import com.example.data.model.StrokeElement
import com.example.engine.AudioMixerEngine
import com.example.engine.CanvasRenderer
import com.example.engine.ThumbnailCache
import com.example.ui.components.TimelineSheetMode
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FullFiveUpgradesTest {

    private fun testProject(): ProjectData = ProjectData(
        id = "p_full_five",
        title = "Full Five Test",
        fps = 12,
        frameCount = 12,
        layers = listOf(
            LayerData(
                id = "l1",
                name = "Ink",
                frames = List(12) { FrameData() },
            ),
        ),
    )

    @Test
    fun filledVectorElement_isSelectableByLassoAndHasBounds() {
        val filled = StrokeElement(
            id = "filled_1",
            colorArgb = 0xFFFF1F71L,
            fillColorArgb = 0xFF00E5A3L,
            strokeWidthNorm = 0.01f,
            points = listOf(
                NormalizedPoint(0.2f, 0.2f),
                NormalizedPoint(0.4f, 0.2f),
                NormalizedPoint(0.4f, 0.4f),
                NormalizedPoint(0.2f, 0.4f),
            ),
        )
        val frame = FrameData(elements = listOf(filled))
        val bounds = CanvasRenderer.computeElementBounds(filled)
        assertNotNull(bounds)
        val poly = listOf(
            NormalizedPoint(0.1f, 0.1f),
            NormalizedPoint(0.5f, 0.1f),
            NormalizedPoint(0.5f, 0.5f),
            NormalizedPoint(0.1f, 0.5f),
        )
        val hits = CanvasRenderer.findElementsInPolygon(frame, poly)
        assertTrue(hits.contains("filled_1"))
    }

    @Test
    fun lassoSelectionOp_enumCoversReplaceAddSubtract() {
        assertEquals(3, LassoSelectionOp.entries.size)
        assertEquals(LassoSelectionOp.REPLACE, LassoSelectionOp.valueOf("REPLACE"))
        assertEquals(LassoSelectionOp.ADD, LassoSelectionOp.valueOf("ADD"))
        assertEquals(LassoSelectionOp.SUBTRACT, LassoSelectionOp.valueOf("SUBTRACT"))
    }

    @Test
    fun audioStartFrameOffset_roundTripsJsonAndShiftsMixerSchedule() {
        val base = testProject().copy(
            audioTrack = AudioTrackData(
                filePath = "/tmp/music.m4a",
                displayName = "music.m4a",
                durationMs = 2000L,
                startFrameOffset = 6,
            ),
            voiceoverTrack = AudioTrackData(
                filePath = "/tmp/vo.m4a",
                displayName = "vo.m4a",
                durationMs = 1500L,
                startFrameOffset = 3,
            ),
        )
        val json = AnimationJsonSerializer.toJson(base)
        val decoded = AnimationJsonSerializer.fromJson(json)
        assertEquals(6, decoded.audioTrack?.startFrameOffset)
        assertEquals(3, decoded.voiceoverTrack?.startFrameOffset)

        val (clips, _) = AudioMixerEngine.buildSchedule(decoded, exportFps = 12, exportAllScenes = false)
        assertEquals(2, clips.size)
        // 6 frames at 12fps = 500ms; 3 frames at 12fps = 250ms
        assertEquals(500L, clips.first { it.filePath.contains("music") }.startMs)
        assertEquals(250L, clips.first { it.filePath.contains("vo") }.startMs)
    }

    @Test
    fun cloudMediaInspector_flagsMissingAndLocalOnlyMedia() {
        val proj = testProject().copy(
            audioTrack = AudioTrackData("/exists/a.m4a", "a.m4a", 1000L),
            voiceoverTrack = AudioTrackData("/missing/vo.m4a", "vo.m4a", 1000L),
            sfxClips = listOf(SfxClip(filePath = "/missing/boom.wav", displayName = "boom.wav", frameIndex = 2)),
            referenceImagePath = "/exists/ref.png",
        )
        val audit = CloudMediaInspector.inspect(proj) { path -> path.startsWith("/exists/") }
        assertEquals(4, audit.totalReferencedFiles)
        assertEquals(2, audit.missingPaths.size)
        assertEquals(2, audit.localOnlyLabels.size)
        assertTrue(audit.hasWarnings)
        assertTrue(audit.hasLocalOnlyMedia)

        assertEquals(
            CloudSyncStatus.SYNCING,
            CloudMediaInspector.resolveTopBarStatus(isSyncing = true, hasError = true, lastSyncedMs = 100L, missingMediaCount = 2),
        )
        assertEquals(
            CloudSyncStatus.ERROR,
            CloudMediaInspector.resolveTopBarStatus(isSyncing = false, hasError = true, lastSyncedMs = 100L, missingMediaCount = 2),
        )
        assertEquals(
            CloudSyncStatus.MEDIA_WARNING,
            CloudMediaInspector.resolveTopBarStatus(isSyncing = false, hasError = false, lastSyncedMs = 100L, missingMediaCount = 2),
        )
        assertEquals(
            CloudSyncStatus.SYNCED,
            CloudMediaInspector.resolveTopBarStatus(isSyncing = false, hasError = false, lastSyncedMs = 100L, missingMediaCount = 0),
        )
        assertEquals(
            CloudSyncStatus.LOCAL_ONLY,
            CloudMediaInspector.resolveTopBarStatus(isSyncing = false, hasError = false, lastSyncedMs = null, missingMediaCount = 0),
        )
    }

    @Test
    fun thumbnailCache_invalidatesKeyOnContentChangeAndCachesBitmap() {
        ThumbnailCache.clear()
        val p1 = testProject()
        val k1 = ThumbnailCache.buildKey(p1, 0, 0, 64, 48)
        val updatedLayer = p1.layers[0].copy(
            frames = p1.layers[0].frames.toMutableList().also {
                it[0] = FrameData(
                    elements = listOf(
                        StrokeElement(
                            colorArgb = 0xFF000000L,
                            strokeWidthNorm = 0.02f,
                            points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.8f, 0.8f)),
                        ),
                    ),
                )
            },
        )
        val p2 = p1.copy(layers = listOf(updatedLayer))
        val k2 = ThumbnailCache.buildKey(p2, 0, 0, 64, 48)
        assertNotEquals(k1, k2)

        val bmp = ThumbnailCache.getOrRender(p2, 0, 0, 64, 48)
        assertNotNull(bmp)
        assertEquals(bmp, ThumbnailCache.getOrRender(p2, 0, 0, 64, 48))
        assertTrue(ThumbnailCache.size() > 0)
        ThumbnailCache.clear()
        assertEquals(0, ThumbnailCache.size())
    }

    @Test
    fun editorUiPrefs_persistsZoomSheetModeAndCloudSyncTimestamp() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = EditorUiPrefs(ctx)
        assertNull(prefs.loadLastCloudSyncMs("unknown_proj"))

        prefs.saveTimelineZoom(1.65f)
        prefs.saveTimelineSheetMode(TimelineSheetMode.MAXIMIZED)
        prefs.saveLastCloudSyncMs("p_full_five", 123456789L)

        assertEquals(1.65f, prefs.loadTimelineZoom(), 0.001f)
        assertEquals(TimelineSheetMode.MAXIMIZED, prefs.loadTimelineSheetMode())
        assertEquals(123456789L, prefs.loadLastCloudSyncMs("p_full_five"))
        assertFalse(prefs.loadTimelineZoom(99f) > 2.5f)
    }
}
