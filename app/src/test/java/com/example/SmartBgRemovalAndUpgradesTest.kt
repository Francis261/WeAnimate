package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.EditorUiPrefs
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.AudioTrackData
import com.example.data.model.BrushTrackerTag
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.SfxClip
import com.example.data.model.StrokeElement
import com.example.data.model.SymbolItem
import com.example.engine.RefineStroke
import com.example.engine.SmartBgRemovalEngine
import com.example.engine.TagTrackerEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SmartBgRemovalAndUpgradesTest {

    @Test
    fun rgbToLabAndDeltaE_reflectPerceptualSeparation() {
        val white = FloatArray(3)
        val black = FloatArray(3)
        val red = FloatArray(3)
        val nearRed = FloatArray(3)
        SmartBgRemovalEngine.rgbToLab(Color.WHITE, white)
        SmartBgRemovalEngine.rgbToLab(Color.BLACK, black)
        SmartBgRemovalEngine.rgbToLab(Color.rgb(220, 40, 40), red)
        SmartBgRemovalEngine.rgbToLab(Color.rgb(215, 44, 42), nearRed)

        assertTrue("White L* should be near 100", white[0] > 98f)
        assertTrue("Black L* should be near 0", black[0] < 2f)
        assertTrue(
            "Near-identical reds should have tiny ΔE compared to white vs black",
            SmartBgRemovalEngine.deltaE(red, nearRed) < 6f &&
                SmartBgRemovalEngine.deltaE(white, black) > 95f,
        )
    }

    @Test
    fun runLocalSmartAuto_removesBackgroundAndPreservesEnclosedHole() {
        val w = 120
        val h = 120
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        // Bright neutral sky/background
        canvas.drawColor(Color.rgb(245, 245, 248))
        // Bold cobalt foreground subject in the center
        val fgPaint = Paint().apply { color = Color.rgb(30, 80, 210); style = Paint.Style.FILL }
        canvas.drawRect(30f, 30f, 90f, 90f, fgPaint)
        // Enclosed white eye/interior highlight matching background color
        val holePaint = Paint().apply { color = Color.rgb(245, 245, 248); style = Paint.Style.FILL }
        canvas.drawCircle(60f, 60f, 7f, holePaint)

        val result = SmartBgRemovalEngine.runLocalSmartAuto(
            src = bmp,
            sensitivity = 0.42f,
            edgeSmooth = 0.35f,
            feather = 0.2f,
            fillHoles = true,
            decontaminate = true,
        )
        val out = result.bitmap
        assertTrue("Corner background pixel should be transparent", Color.alpha(out.getPixel(4, 4)) < 20)
        assertTrue("Foreground core pixel should remain solid", Color.alpha(out.getPixel(42, 42)) > 230)
        assertTrue("Enclosed white interior hole should be filled and kept", Color.alpha(out.getPixel(60, 60)) > 200)
        bmp.recycle()
        out.recycle()
    }

    @Test
    fun edgeAwareTapRemove_stopsAtStrongObjectBoundary() {
        val w = 120
        val h = 100
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        // Left half: warm yellow region
        canvas.drawColor(Color.rgb(245, 220, 60))
        // Right half: overlapping deep purple object with crisp boundary
        val rightPaint = Paint().apply { color = Color.rgb(110, 30, 170); style = Paint.Style.FILL }
        canvas.drawRect(60f, 0f, 120f, 100f, rightPaint)

        val out = SmartBgRemovalEngine.edgeAwareTapRemove(
            src = bmp,
            seedXNorm = 0.2f,
            seedYNorm = 0.5f,
            toleranceFraction = 0.28f,
            edgeSmooth = 0.45f,
            feather = 0.15f,
            decontaminate = false,
        )
        assertTrue("Tapped yellow region should be cleared", Color.alpha(out.getPixel(24, 50)) < 25)
        assertTrue("Adjacent purple object should remain untouched", Color.alpha(out.getPixel(90, 50)) > 240)
        bmp.recycle()
        out.recycle()
    }

    @Test
    fun applyRefineStrokes_keepRestoresAndCutClearsPixels() {
        val w = 100
        val h = 100
        val orig = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(orig)
        canvas.drawColor(Color.rgb(240, 240, 240))
        canvas.drawRect(15f, 20f, 45f, 80f, Paint().apply { color = Color.rgb(210, 50, 50) })
        canvas.drawRect(55f, 20f, 85f, 80f, Paint().apply { color = Color.rgb(40, 180, 90) })

        // Start with only the right (green) box kept, left (red) box erased
        val cutout = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cutCanvas = Canvas(cutout)
        cutCanvas.drawRect(55f, 20f, 85f, 80f, Paint().apply { color = Color.rgb(40, 180, 90) })

        val strokes = listOf(
            RefineStroke(
                points = listOf(NormalizedPoint(0.30f, 0.50f)),
                radiusNorm = 0.08f,
                isKeep = true,
            ),
            RefineStroke(
                points = listOf(NormalizedPoint(0.70f, 0.50f)),
                radiusNorm = 0.08f,
                isKeep = false,
            ),
        )
        val refined = SmartBgRemovalEngine.applyRefineStrokes(
            originalSrc = orig,
            currentCutout = cutout,
            strokes = strokes,
            edgeSmooth = 0.4f,
            feather = 0.1f,
            fillHoles = false,
            decontaminate = false,
        )
        assertTrue("Keep stroke should restore red object pixels", Color.alpha(refined.getPixel(30, 50)) > 210)
        assertTrue("Cut stroke should clear green object pixels", Color.alpha(refined.getPixel(70, 50)) < 30)
        orig.recycle()
        cutout.recycle()
        refined.recycle()
    }

    @Test
    fun countSkippedForExport_summarizesSkippedTagsAndCounts() {
        val skipTag = BrushTrackerTag(id = "t_skip", name = "Sketch", badgeColorArgb = 0xFFFFAA00L, skipOnExport = true)
        val keepTag = BrushTrackerTag(id = "t_keep", name = "Final", badgeColorArgb = 0xFF00AAFFL, skipOnExport = false)
        val project = ProjectData(
            title = "Export Preview",
            trackerTags = listOf(skipTag, keepTag),
            sfxClips = listOf(
                SfxClip(id = "s1", filePath = "/tmp/a.wav", displayName = "A", frameIndex = 0, trackerTagId = skipTag.id),
            ),
            audioTrack = AudioTrackData(filePath = "/tmp/m.mp3", displayName = "Music", durationMs = 1000L, trackerTagId = keepTag.id),
            layers = listOf(
                LayerData(
                    id = "l1",
                    name = "Rough",
                    trackerTagId = skipTag.id,
                    frames = listOf(
                        FrameData(
                            elements = listOf(
                                StrokeElement(id = "e1", points = listOf(NormalizedPoint(0.2f, 0.2f)), trackerTagId = skipTag.id),
                            )
                        )
                    ),
                ),
                LayerData(
                    id = "l2",
                    name = "Ink",
                    frames = listOf(
                        FrameData(
                            elements = listOf(
                                StrokeElement(id = "e2", points = listOf(NormalizedPoint(0.3f, 0.3f)), trackerTagId = skipTag.id),
                                StrokeElement(id = "e3", points = listOf(NormalizedPoint(0.4f, 0.4f)), trackerTagId = keepTag.id),
                            )
                        )
                    ),
                ),
            ),
        )
        val summary = TagTrackerEngine.countSkippedForExport(project)
        assertEquals(listOf("Sketch"), summary.skippedTagNames)
        assertEquals(1, summary.layerCount)
        assertEquals(1, summary.elementCount)
        assertEquals(1, summary.audioMutedCount)
        assertEquals(3, summary.totalSkipped) // skipped layer (no double-count) + element on visible layer + sfx
    }

    @Test
    fun symbolItemDefaultTrackerTagId_roundTripsThroughJson() {
        val sym = SymbolItem(
            id = "sym_1",
            name = "Hero Pose",
            elements = listOf(StrokeElement(id = "el1", points = listOf(NormalizedPoint(0.1f, 0.1f)))),
            defaultTrackerTagId = "tag_hero",
        )
        val restored = AnimationJsonSerializer.symbolsFromJson(AnimationJsonSerializer.symbolsToJson(listOf(sym)))
        assertEquals(1, restored.size)
        assertEquals("tag_hero", restored.first().defaultTrackerTagId)
    }

    @Test
    fun recentColors_deduplicatesOrdersNewestFirstAndCapsAt12() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = EditorUiPrefs(ctx)
        for (i in 1..15) {
            prefs.recordRecentColor(0xFF000000L or i.toLong())
        }
        // Re-record an older entry to verify move-to-front dedup
        prefs.recordRecentColor(0xFF000006L)
        val loaded = prefs.loadRecentColors()
        assertEquals(12, loaded.size)
        assertEquals(0xFF000006L, loaded.first())
        assertEquals(1, loaded.count { it == 0xFF000006L })
        assertEquals(0xFF00000FL, loaded[1])
    }
}
