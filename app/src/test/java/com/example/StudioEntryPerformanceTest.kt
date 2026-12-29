package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import com.example.data.model.FrameData
import com.example.data.model.GuideConfig
import com.example.data.model.GuideMode
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.ScreenOverlayConfig
import com.example.data.model.ScreenOverlayMode
import com.example.data.model.StrokeElement
import com.example.engine.CanvasRenderer
import com.example.engine.ThumbnailCache
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudioEntryPerformanceTest {

    private fun sampleProject(
        overlayMode: ScreenOverlayMode = ScreenOverlayMode.NONE,
        guideMode: GuideMode = GuideMode.OFF,
    ): ProjectData = ProjectData(
        id = "p_perf_test",
        title = "Perf Regression",
        fps = 12,
        frameCount = 4,
        showGrid = true,
        guideConfig = GuideConfig(mode = guideMode),
        screenOverlay = ScreenOverlayConfig(mode = overlayMode, intensity = 0.6f),
        layers = listOf(
            LayerData(
                id = "l_ink",
                name = "Ink",
                frames = listOf(
                    FrameData(
                        elements = listOf(
                            StrokeElement(
                                id = "s1",
                                colorArgb = 0xFF111111L,
                                strokeWidthNorm = 0.01f,
                                points = listOf(
                                    NormalizedPoint(0.2f, 0.2f),
                                    NormalizedPoint(0.8f, 0.8f),
                                ),
                            ),
                        ),
                    ),
                    FrameData(),
                    FrameData(),
                    FrameData(),
                ),
            ),
        ),
    )

    @Test
    fun drawProjectFrame_terminatesOnDegenerateSizes() {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val degenerateSizes = listOf(
            0f to 0f,
            0.01f to 0.01f,
            Float.NaN to 100f,
            100f to Float.POSITIVE_INFINITY,
            -50f to 50f,
        )
        val overlays = listOf(
            ScreenOverlayMode.NONE,
            ScreenOverlayMode.SCANLINES,
            ScreenOverlayMode.HALFTONE,
        )
        for (overlay in overlays) {
            val project = sampleProject(overlayMode = overlay, guideMode = GuideMode.RULER)
            for ((w, h) in degenerateSizes) {
                CanvasRenderer.drawProjectFrame(
                    canvas = canvas,
                    project = project,
                    frameIndex = 0,
                    width = w,
                    height = h,
                    includeOnionSkin = false,
                    includeGrid = true,
                    activeLayerIndex = 0,
                )
            }
        }
        bmp.recycle()
    }

    @Test
    fun drawLayerFrame_opaqueNormalLayerWithoutEraser_rendersCleanly() {
        val project = sampleProject()
        val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        CanvasRenderer.drawProjectFrame(
            canvas = canvas,
            project = project,
            frameIndex = 0,
            width = 128f,
            height = 128f,
            includeOnionSkin = false,
            includeGrid = true,
            activeLayerIndex = 0,
        )
        // Verify something non-white was drawn from the stroke
        assertTrue(bmp.getPixel(64, 64) != 0xFFFFFFFF.toInt())
        bmp.recycle()
    }

    @Test
    fun thumbnailCache_getIfCached_isReadOnlyAndThreadSafeWithConcurrentRender() {
        ThumbnailCache.clear()
        val project = sampleProject()

        assertNull(ThumbnailCache.getIfCached(project, layerIndex = 0, frameIndex = 0, widthPx = 96, heightPx = 72))

        val rendered = ThumbnailCache.getOrRender(project, layerIndex = 0, frameIndex = 0, widthPx = 96, heightPx = 72)
        assertNotNull(rendered)

        val cached = ThumbnailCache.getIfCached(project, layerIndex = 0, frameIndex = 0, widthPx = 96, heightPx = 72)
        assertNotNull(cached)

        val pool = Executors.newFixedThreadPool(4)
        try {
            val tasks = (0 until 16).map { i ->
                Callable {
                    val fIdx = i % project.frameCount
                    val bmp = ThumbnailCache.getOrRender(project, layerIndex = 0, frameIndex = fIdx, widthPx = 80 + (i % 3) * 8, heightPx = 60)
                    assertNotNull(bmp)
                    if (i % 4 == 0) {
                        CanvasRenderer.clearImageCache()
                    }
                    true
                }
            }
            val futures = pool.invokeAll(tasks, 15, TimeUnit.SECONDS)
            for (f in futures) {
                assertTrue(f.get(5, TimeUnit.SECONDS))
            }
        } finally {
            pool.shutdownNow()
        }
    }
}
