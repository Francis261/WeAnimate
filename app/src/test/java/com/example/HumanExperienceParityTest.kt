package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.ai.artist.AiStudioInspector
import com.example.ai.artist.ArtistInspectionRequest
import com.example.data.model.CanvasAnnotation
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import com.example.engine.CanvasRenderer
import com.example.engine.SvgAndGameExportEngine
import com.example.ui.components.HumanInspectPreset
import com.example.ui.components.writeExportFile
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
class HumanExperienceParityTest {

    @Test
    fun annotationsOverlay_rendersActiveNotesForHuman_andSkipsResolvedOrOtherFrames() {
        val base = ProjectData(
            title = "Note Overlay Test",
            frameCount = 4,
            layers = listOf(LayerData(name = "Ink", frames = List(4) { FrameData() })),
        )
        val projectWithNotes = base.copy(
            annotations = listOf(
                CanvasAnnotation(text = "Fix elbow bend", x = 0.5f, y = 0.5f, frameIndex = 0, isResolved = false),
                CanvasAnnotation(text = "Keep hat steady", x = 0.25f, y = 0.25f, frameIndex = null, isResolved = false),
                CanvasAnnotation(text = "Already fixed", x = 0.75f, y = 0.75f, frameIndex = 0, isResolved = true),
                CanvasAnnotation(text = "Other frame note", x = 0.5f, y = 0.75f, frameIndex = 2, isResolved = false),
            ),
        )

        val bmpActive = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        bmpActive.eraseColor(Color.BLACK)
        CanvasRenderer.drawAnnotationsOverlay(Canvas(bmpActive), projectWithNotes, currentFrameIndex = 0, width = 400f, height = 300f)
        var nonBlackActive = 0
        for (y in 0 until bmpActive.height step 4) {
            for (x in 0 until bmpActive.width step 4) {
                if (bmpActive.getPixel(x, y) != Color.BLACK) nonBlackActive++
            }
        }
        assertTrue("Expected visible pin badges on frame 0", nonBlackActive > 50)
        bmpActive.recycle()

        // Only resolved note on frame 3 should draw nothing extra beyond the global note
        val resolvedOnly = base.copy(
            annotations = listOf(
                CanvasAnnotation(text = "Done", x = 0.5f, y = 0.5f, frameIndex = 0, isResolved = true),
                CanvasAnnotation(text = "Frame 2 only", x = 0.5f, y = 0.5f, frameIndex = 2, isResolved = false),
            ),
        )
        val bmpEmpty = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        bmpEmpty.eraseColor(Color.BLACK)
        CanvasRenderer.drawAnnotationsOverlay(Canvas(bmpEmpty), resolvedOnly, currentFrameIndex = 0, width = 400f, height = 300f)
        var nonBlackEmpty = 0
        for (y in 0 until bmpEmpty.height step 4) {
            for (x in 0 until bmpEmpty.width step 4) {
                if (bmpEmpty.getPixel(x, y) != Color.BLACK) nonBlackEmpty++
            }
        }
        assertEquals("Resolved or other-frame notes must not render on frame 0", 0, nonBlackEmpty)
        bmpEmpty.recycle()
    }

    @Test
    fun annotationsOverlay_neverAppearsInSvgExport() {
        val project = ProjectData(
            title = "Clean Export",
            frameCount = 2,
            layers = listOf(
                LayerData(
                    name = "Ink",
                    frames = listOf(
                        FrameData(
                            elements = listOf(
                                StrokeElement(
                                    points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.8f, 0.8f)),
                                )
                            )
                        ),
                        FrameData(),
                    ),
                )
            ),
            annotations = listOf(
                CanvasAnnotation(text = "SECRET_STUDIO_NOTE", x = 0.5f, y = 0.5f, frameIndex = 0),
            ),
        )
        val svg = SvgAndGameExportEngine.exportFrameToSvg(project, 0)
        assertFalse("Pinned studio notes must not leak into SVG export", svg.contains("SECRET_STUDIO_NOTE"))
    }

    @Test
    fun humanInspectPresets_allRenderValidBitmaps() {
        val project = ProjectData(
            title = "Inspect Presets",
            frameCount = 4,
            layers = listOf(
                LayerData(
                    name = "Hero",
                    frames = List(4) { fi ->
                        FrameData(
                            elements = listOf(
                                StrokeElement(
                                    partId = "torso",
                                    points = listOf(
                                        NormalizedPoint(0.3f + fi * 0.08f, 0.3f),
                                        NormalizedPoint(0.35f + fi * 0.08f, 0.7f),
                                    ),
                                )
                            )
                        )
                    },
                )
            ),
        )
        HumanInspectPreset.entries.forEach { preset ->
            val bmp = AiStudioInspector.renderInspectionBitmap(
                project = project,
                frameIndex = 0,
                request = ArtistInspectionRequest(mode = preset.mode),
            )
            assertTrue("${preset.label} bitmap width must be positive", bmp.width > 0)
            assertTrue("${preset.label} bitmap height must be positive", bmp.height > 0)
            bmp.recycle()
        }
    }

    @Test
    fun writeExportFile_sanitizesNameAndSavesIntoExportsDir() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val content = "<svg xmlns=\"http://www.w3.org/2000/svg\"/>"
        val file = writeExportFile(context, "../bad/name:frame 1.svg", content)
        assertNotNull("Expected export file to be written", file)
        assertEquals("exports", file!!.parentFile?.name)
        assertFalse("Sanitized filename must not contain path separators", file.name.contains("/"))
        assertEquals(content, file.readText(Charsets.UTF_8))
        file.delete()
    }
}
