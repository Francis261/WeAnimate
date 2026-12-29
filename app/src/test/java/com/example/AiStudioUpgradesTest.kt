package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.ai.AiArtStylePreset
import com.example.ai.AiImageQuality
import com.example.ai.AiImageStudioEngine
import com.example.ai.AiMediaMode
import com.example.ai.AiMotionPreset
import com.example.ai.SpriteGridSpec
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.ArtistElementSpec
import com.example.ai.artist.ArtistFrameSpec
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistPoint
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.FirebaseAiArtistProvider
import com.example.data.model.BrushStyle
import com.example.data.model.FrameTag
import com.example.data.model.GradientStyle
import com.example.data.model.ProjectData
import com.example.engine.AiSpriteSheetEngine
import com.google.firebase.ai.type.AspectRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AiStudioUpgradesTest {

    @Test
    fun spriteSheetEngine_slicesAllGridPresetsCorrectly() {
        val sheet = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)
        val c = Canvas(sheet)
        c.drawColor(Color.WHITE)

        val cells2x2 = AiSpriteSheetEngine.sliceGrid(sheet, SpriteGridSpec.FRAMES_4)
        assertEquals(4, cells2x2.size)
        assertTrue(cells2x2.all { it.width in 190..200 && it.height in 94..100 })

        val cells3x2 = AiSpriteSheetEngine.sliceGrid(sheet, SpriteGridSpec.FRAMES_6)
        assertEquals(6, cells3x2.size)

        val cells4x2 = AiSpriteSheetEngine.sliceGrid(sheet, SpriteGridSpec.FRAMES_8)
        assertEquals(8, cells4x2.size)

        (cells2x2 + cells3x2 + cells4x2).forEach { it.recycle() }
        sheet.recycle()
    }

    @Test
    fun spriteSheetEngine_borderCutoutRemovesOuterWhiteAndPreservesInteriorEyeHighlight() {
        val w = 64
        val h = 64
        val pixels = IntArray(w * h) { Color.WHITE }
        for (y in 0 until h) {
            for (x in 0 until w) {
                val dx = x - 32
                val dy = y - 32
                val distSq = dx * dx + dy * dy
                if (distSq <= 18 * 18) {
                    pixels[y * w + x] = Color.rgb(30, 30, 40)
                }
                if (distSq <= 4 * 4) {
                    pixels[y * w + x] = Color.WHITE
                }
            }
        }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }

        val cutout = AiSpriteSheetEngine.removeUniformBorderBackground(bmp, tolerance = 40f, feather = 16f)
        // Outer corner must be transparent.
        assertEquals(0, Color.alpha(cutout.getPixel(2, 2)))
        // Dark ring must stay opaque.
        assertEquals(255, Color.alpha(cutout.getPixel(20, 32)))
        // Interior white eye highlight must be preserved (NOT punched out!).
        assertEquals(255, Color.alpha(cutout.getPixel(32, 32)))

        bmp.recycle()
        cutout.recycle()
    }

    @Test
    fun spriteSheetEngine_autoCentersOffCenterSubjectAndBuildsAnimatedAssets() {
        val w = 100
        val h = 100
        val pixels = IntArray(w * h) { Color.TRANSPARENT }
        for (y in 4 until 24) {
            for (x in 4 until 24) {
                pixels[y * w + x] = Color.RED
            }
        }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }

        val centered = AiSpriteSheetEngine.autoCenterFrame(bmp, 100, 100, padRatio = 0.1f)
        val bounds = AiSpriteSheetEngine.findAlphaBounds(centered)
        assertNotNull(bounds)
        val centerX = (bounds!!.left + bounds.right) / 2
        val centerY = (bounds.top + bounds.bottom) / 2
        assertTrue("Expected centered X near 50, got $centerX", centerX in 45..55)
        assertTrue("Expected centered Y near 50, got $centerY", centerY in 45..55)

        val tmpDir = Files.createTempDirectory("ai_sprite_test").toFile()
        try {
            val sw = 200
            val sh = 200
            val spx = IntArray(sw * sh) { Color.WHITE }
            val centers = listOf(50 to 50, 150 to 50, 50 to 150, 150 to 150)
            for ((cx, cy) in centers) {
                for (y in (cy - 20)..(cy + 20)) {
                    for (x in (cx - 20)..(cx + 20)) {
                        val dx = x - cx
                        val dy = y - cy
                        if (dx * dx + dy * dy <= 20 * 20) spx[y * sw + x] = Color.RED
                    }
                }
            }
            val sheet = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888).apply {
                setPixels(spx, 0, sw, 0, 0, sw, sh)
            }

            val result = AiSpriteSheetEngine.processAndSaveSpriteSheet(
                sheet = sheet,
                grid = SpriteGridSpec.FRAMES_4,
                outputDir = tmpDir,
                removeBg = true,
                autoCenter = true,
            )
            assertEquals(4, result.framePaths.size)
            assertTrue(result.framePaths.all { File(it).exists() && File(it).length() > 0L })

            val layer = AiSpriteSheetEngine.buildAnimatedLayerFromPaths("Fox Run", result.framePaths, projectFrameCount = 8)
            assertEquals(8, layer.frames.size)
            assertEquals(result.framePaths[0], layer.frames[0].backgroundImagePath)
            assertEquals(result.framePaths[0], layer.frames[4].backgroundImagePath)

            val sym = AiSpriteSheetEngine.buildAnimatedSymbolFromPaths("Fox Run", result.framePaths, fps = 12, transparentBg = true)
            assertTrue(sym.isAnimated)
            assertEquals(4, sym.frames.size)
            assertEquals(true, sym.isTransparentBg)

            result.previewBitmaps.forEach { it.recycle() }
            sheet.recycle()
        } finally {
            tmpDir.deleteRecursively()
            bmp.recycle()
            centered.recycle()
        }
    }

    @Test
    fun imageStudioEngine_mapsAspectRatiosAndBuildsTargetedPrompts() {
        assertEquals(AspectRatio.LANDSCAPE_16x9, AiImageStudioEngine.mapAspectRatio(16f / 9f))
        assertEquals(AspectRatio.PORTRAIT_9x16, AiImageStudioEngine.mapAspectRatio(9f / 16f))
        assertEquals(AspectRatio.SQUARE_1x1, AiImageStudioEngine.mapAspectRatio(1f))
        assertEquals(AspectRatio.LANDSCAPE_4x3, AiImageStudioEngine.mapAspectRatio(4f / 3f))
        assertEquals(AspectRatio.PORTRAIT_3x4, AiImageStudioEngine.mapAspectRatio(3f / 4f))

        assertEquals(AspectRatio.LANDSCAPE_16x9, AiImageStudioEngine.aspectRatioForGrid(SpriteGridSpec.FRAMES_8))
        assertEquals(AspectRatio.LANDSCAPE_3x2, AiImageStudioEngine.aspectRatioForGrid(SpriteGridSpec.FRAMES_6))
        assertEquals(AspectRatio.SQUARE_1x1, AiImageStudioEngine.aspectRatioForGrid(SpriteGridSpec.FRAMES_4))

        val clipPrompt = AiImageStudioEngine.buildSpriteSheetPrompt(
            userPrompt = "Fox knight",
            style = AiArtStylePreset.ANIME_CEL,
            motion = AiMotionPreset.RUN,
            grid = SpriteGridSpec.FRAMES_6,
            removeBg = true,
        )
        assertTrue(clipPrompt.contains("3 columns by 2 rows"))
        assertTrue(clipPrompt.contains("#FFFFFF"))
        assertTrue(clipPrompt.contains("run cycle"))

        val cutoutPrompt = AiImageStudioEngine.buildCutoutAssetPrompt(
            userPrompt = "Magic sword",
            style = AiArtStylePreset.COMIC_INK,
            categoryLabel = "Objects",
            forCutoutBg = true,
        )
        assertTrue(cutoutPrompt.contains("NO ground shadow"))

        val nextPosePrompt = AiImageStudioEngine.buildRestyleOrNextPosePrompt(
            instruction = "leaps upward",
            style = AiArtStylePreset.ANIME_CEL,
            asNextPose = true,
        )
        assertTrue(nextPosePrompt.contains("NEXT sequential animation key pose"))
    }

    @Test
    fun toolExecutor_createProductionInterpolatesTransformsAndMorphsMatchingVectors() {
        val project = ProjectData(title = "Tween Test", frameCount = 5, fps = 12)
        val key0 = ArtistFrameSpec(
            frameIndex = 0,
            offsetX = 0f,
            offsetY = 0f,
            scaleX = 1f,
            scaleY = 1f,
            rotationDeg = 0f,
            elements = listOf(
                ArtistElementSpec(
                    shape = "OVAL",
                    colorHex = "#FF1F71",
                    gradientEndHex = "#FFD166",
                    brushStyle = "GOUACHE",
                    filled = true,
                    points = listOf(ArtistPoint(0.2f, 0.2f), ArtistPoint(0.4f, 0.4f)),
                )
            ),
        )
        val key4 = ArtistFrameSpec(
            frameIndex = 4,
            offsetX = 0.4f,
            offsetY = -0.2f,
            scaleX = 1.4f,
            scaleY = 0.8f,
            rotationDeg = 40f,
            elements = listOf(
                ArtistElementSpec(
                    shape = "OVAL",
                    colorHex = "#FF1F71",
                    gradientEndHex = "#FFD166",
                    brushStyle = "GOUACHE",
                    filled = true,
                    points = listOf(ArtistPoint(0.6f, 0.2f), ArtistPoint(0.8f, 0.4f)),
                )
            ),
        )
        val outcome = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = ArtistTaskState(originalRequest = "Tween Test", mainObjective = "Tween Test"),
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.CREATE_PRODUCTION,
                    layerName = "Bouncing Orb",
                    frameCount = 5,
                    fps = 12,
                    frames = listOf(key0, key4),
                )
            ),
        )
        val layer = outcome.updatedProject.layers.last()
        assertEquals(5, layer.frames.size)
        assertEquals(FrameTag.KEY, layer.frames[0].tag)
        assertEquals(FrameTag.INBETWEEN, layer.frames[2].tag)
        assertEquals(FrameTag.KEY, layer.frames[4].tag)

        // Midpoint frame (t=0.5 smoothstep=0.5) must interpolate both transform AND element geometry!
        assertEquals(0.2f, layer.frames[2].transform.offsetX, 0.01f)
        assertEquals(-0.1f, layer.frames[2].transform.offsetY, 0.01f)
        assertEquals(20f, layer.frames[2].transform.rotationDeg, 0.5f)
        assertEquals(0.4f, layer.frames[2].elements.first().points.first().x, 0.01f)
        assertEquals(BrushStyle.GOUACHE, layer.frames[2].elements.first().brushStyle)
        assertEquals(GradientStyle.LINEAR, layer.frames[2].elements.first().gradientStyle)
    }

    @Test
    fun animationAgent_parsesStudioMediaFieldsAndGradients() {
        val json = """
            {
              "reply": "Creating your animation clip!",
              "tools": [
                {
                  "tool": "GENERATE_IMAGE_ASSET",
                  "layerName": "Fox Run",
                  "prompt": "Fox knight running",
                  "mediaMode": "SPRITE_CLIP",
                  "quality": "STUDIO_PRO",
                  "artStyle": "ANIME_CEL",
                  "motion": "RUN",
                  "spriteFrames": 6,
                  "removeBg": true
                },
                {
                  "tool": "DRAW_ARTWORK",
                  "layerName": "Sky Orb",
                  "elements": [
                    {
                      "shape": "OVAL",
                      "colorHex": "#00A6FF",
                      "gradientEndHex": "#06D6A0",
                      "brushStyle": "GLOW",
                      "filled": true,
                      "strokeWidth": 0.02,
                      "opacity": 0.9,
                      "points": [{"x": 0.3, "y": 0.3}, {"x": 0.7, "y": 0.7}]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val result = FirebaseAiArtistProvider.parseStepJson(json, "test-model")
        assertEquals(2, result.toolCalls.size)

        val clipCall = result.toolCalls[0]
        assertEquals("SPRITE_CLIP", clipCall.mediaMode)
        assertEquals("STUDIO_PRO", clipCall.quality)
        assertEquals("ANIME_CEL", clipCall.artStyle)
        assertEquals("RUN", clipCall.motion)
        assertEquals(6, clipCall.spriteFrames)
        assertTrue(clipCall.removeBg)

        val outcome = AiArtistNativeToolExecutor.executeBatch(
            initialProject = ProjectData(title = "Test", frameCount = 6),
            initialTask = ArtistTaskState(originalRequest = "Test", mainObjective = "Test"),
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = result.toolCalls,
        )
        assertEquals(1, outcome.mediaRequestsToGenerate.size)
        val req = outcome.mediaRequestsToGenerate.first()
        assertEquals(AiMediaMode.SPRITE_CLIP, req.mediaMode)
        assertEquals(AiImageQuality.STUDIO_PRO, req.quality)
        assertEquals(AiArtStylePreset.ANIME_CEL, req.artStyle)
        assertEquals(AiMotionPreset.RUN, req.motion)
        assertEquals(6, req.spriteFrames)

        val orb = outcome.updatedProject.layers.last().frames[0].elements.first()
        assertEquals(BrushStyle.GLOW, orb.brushStyle)
        assertEquals(GradientStyle.LINEAR, orb.gradientStyle)
        assertNotNull(orb.gradientEndColorArgb)
    }
}
