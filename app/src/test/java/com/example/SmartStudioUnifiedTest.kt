package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import com.example.ai.artist.AiArtistAnchorEngine
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.AiArtistSceneLayoutEngine
import com.example.ai.artist.ArtistElementSpec
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistPoint
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.FirebaseAiArtistProvider
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.ProjectData
import com.example.engine.CanvasRenderer
import com.example.engine.SceneLightingEngine
import com.example.engine.SceneLightingPreset
import com.example.engine.SmartMotionPreset
import com.example.engine.SmartPartMotionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SmartStudioUnifiedTest {

    @Test
    fun unifiedVillage_stagesAnimatesPartsAndAppliesSunsetLighting() {
        val outDir = File("build/blueprint-output").apply { mkdirs() }
        val project = ProjectData(
            title = "Living Sunset Village",
            aspectRatio = 16f / 9f,
            frameCount = 9,
            fps = 12,
            backgroundColorArgb = 0xFF1E293BL,
            layers = listOf(LayerData(name = "BG", frames = List(9) { FrameData() })),
        )
        val calls = listOf(
            ArtistNativeToolCall(tool = ArtistNativeToolKind.PAINT_ANIME_BACKDROP, preset = "ANIME_MEADOW", layerName = "Meadow"),
            ArtistNativeToolCall(
                tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                layerName = "Road",
                applyToAllFrames = true,
                elements = listOf(
                    ArtistElementSpec(
                        shape = "RECT",
                        label = "road_surface",
                        fillHex = "#475569",
                        filled = true,
                        points = listOf(ArtistPoint(0f, 0.80f), ArtistPoint(1f, 1f)),
                    )
                ),
            ),
            ArtistNativeToolCall(tool = ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT, preset = "HOUSE", layerName = "House", placeRelation = "CENTER_STAGE", scaleX = 0.82f, snapToSurface = true),
            ArtistNativeToolCall(tool = ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT, preset = "PINE_TREE", layerName = "PineTree", placeRelation = "BEHIND", relativeTo = "House", scaleX = 0.90f),
            ArtistNativeToolCall(tool = ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT, preset = "ANIME_BUST", layerName = "Hero", placeRelation = "LEFT_OF", relativeTo = "House", scaleX = 0.72f, hairHex = "#3E4C8A", eyeHex = "#2A6F97", outfitHex = "#E63946", features = listOf("happy"), snapToSurface = true),
            ArtistNativeToolCall(tool = ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT, preset = "CAR", layerName = "Car", placeRelation = "RIGHT_OF", relativeTo = "House", scaleX = 0.78f, snapToSurface = true),
            ArtistNativeToolCall(tool = ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT, preset = "LANTERN", layerName = "Lantern", attachTo = "House", anchor = "RIGHT_EDGE", scaleX = 0.42f),
            ArtistNativeToolCall(tool = ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT, preset = "BIRD", layerName = "SkyBird", placeRelation = "SKY_RIGHT", scaleX = 0.72f),
            ArtistNativeToolCall(tool = ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT, preset = "CLOUD", layerName = "SkyCloud", placeRelation = "SKY_CENTER", scaleX = 0.78f),
            // Animate every object's real named parts!
            ArtistNativeToolCall(tool = ArtistNativeToolKind.ANIMATE_PARTS, layerName = "Hero", motion = "BLINK_AND_BREATHE", intensity = 1.0f),
            ArtistNativeToolCall(tool = ArtistNativeToolKind.ANIMATE_PARTS, layerName = "Car", motion = "DRIVE", motionTravelX = -0.18f, motionCycles = 1.0f),
            ArtistNativeToolCall(tool = ArtistNativeToolKind.ANIMATE_PARTS, layerName = "PineTree", motion = "WIND_SWAY", intensity = 1.2f),
            ArtistNativeToolCall(tool = ArtistNativeToolKind.ANIMATE_PARTS, layerName = "Lantern", motion = "LANTERN_SWING", intensity = 1.2f),
            ArtistNativeToolCall(tool = ArtistNativeToolKind.ANIMATE_PARTS, layerName = "SkyBird", motion = "FLY_FLAP", intensity = 1.2f),
            ArtistNativeToolCall(tool = ArtistNativeToolKind.ANIMATE_PARTS, layerName = "SkyCloud", motion = "CLOUD_DRIFT", intensity = 1.2f),
            // Unified Golden Sunset lighting across all 9 frames!
            ArtistNativeToolCall(tool = ArtistNativeToolKind.SET_SCENE_LIGHTING, preset = "GOLDEN_SUNSET", intensity = 0.72f, applyToAllFrames = true),
        )

        val out = AiArtistNativeToolExecutor.executeBatch(
            project,
            ArtistTaskState(originalRequest = "living sunset village", mainObjective = "stage animate and light"),
            0, 0, calls,
        )
        val p = out.updatedProject

        // 1. Verify anime blink closes eye cleanly at midpoint frame F5 (index 4)
        val heroF0Eye = p.layers.first { it.name == "Hero" }.frames[0].elements.first { it.label == "left_eye_sclera" }
        val heroF4Eye = p.layers.first { it.name == "Hero" }.frames[4].elements.first { it.label == "left_eye_sclera" }
        val h0 = AiArtistAnchorEngine.elementBounds(heroF0Eye)!!.height
        val h4 = AiArtistAnchorEngine.elementBounds(heroF4Eye)!!.height
        assertTrue("Hero eye should blink shut at midpoint (F0 h=$h0, F4 h=$h4)", h4 < h0 * 0.25f)

        // 2. Verify car drives horizontally across frames
        val carF0 = AiArtistSceneLayoutEngine.unionBounds(p.layers.first { it.name == "Car" }.frames[0].elements.filter { it.creationSource != SceneLightingEngine.SMART_LIGHT_SOURCE })!!
        val carF8 = AiArtistSceneLayoutEngine.unionBounds(p.layers.first { it.name == "Car" }.frames[8].elements.filter { it.creationSource != SceneLightingEngine.SMART_LIGHT_SOURCE })!!
        assertTrue("Car should drive left across frames (F0=${carF0.centerX}, F8=${carF8.centerX})", carF8.centerX < carF0.centerX - 0.14f)

        // 3. Verify bird wings flap between frame 0 and frame 2
        val wingF0 = p.layers.first { it.name == "SkyBird" }.frames[0].elements.first { it.label == "left_wing" }
        val wingF2 = p.layers.first { it.name == "SkyBird" }.frames[2].elements.first { it.label == "left_wing" }
        val w0y = AiArtistAnchorEngine.elementBounds(wingF0)!!.minY
        val w2y = AiArtistAnchorEngine.elementBounds(wingF2)!!.minY
        assertTrue("Bird wing should visibly flap between F0 and F2 (F0=$w0y, F2=$w2y)", abs(w2y - w0y) > 0.015f)

        // 4. Verify unified lighting created directional cast shadows, rim highlights, and wash layer
        assertTrue("Expected Scene Lighting wash layer", p.layers.any { it.name == SceneLightingEngine.LIGHTING_LAYER_NAME })
        val houseEls = p.layers.first { it.name == "House" }.frames[0].elements
        val shadow = houseEls.first { it.label == "House_cast_shadow" }
        val houseBody = AiArtistSceneLayoutEngine.unionBounds(houseEls.filter { it.creationSource != SceneLightingEngine.SMART_LIGHT_SOURCE })!!
        val shadowBox = AiArtistAnchorEngine.elementBounds(shadow)!!
        assertTrue("Sunset light from LEFT should cast shadow toward RIGHT (house cx=${houseBody.centerX}, shadow cx=${shadowBox.centerX})", shadowBox.centerX > houseBody.centerX)
        assertTrue("Sunset cast shadow should be borderless transparent stroke", (shadow.colorArgb ushr 24) == 0L)

        // 5. Clearing lighting removes all generated lighting elements cleanly without harming artwork
        val cleared = SceneLightingEngine.clearSceneLighting(p)
        assertTrue("Wash layer removed on clear", cleared.layers.none { it.name == SceneLightingEngine.LIGHTING_LAYER_NAME })
        assertTrue("No shadow/rim remnants left on House", cleared.layers.first { it.name == "House" }.frames[0].elements.none { it.creationSource == SceneLightingEngine.SMART_LIGHT_SOURCE })

        // 6. Render single lit frame + 4-frame contact strip (F0, F2, F4, F8) for visual inspection!
        val litBmp = CanvasRenderer.renderProjectFrameToBitmap(p, 4, 640, 360)
        FileOutputStream(File(outDir, "smart_lit_scene.png")).use {
            litBmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        litBmp.recycle()

        val strip = Bitmap.createBitmap(640 * 2, 360 * 2, Bitmap.Config.ARGB_8888)
        val stripCanvas = Canvas(strip)
        listOf(0 to (0f to 0f), 2 to (640f to 0f), 4 to (0f to 360f), 8 to (640f to 360f)).forEach { (fi, pos) ->
            val fBmp = CanvasRenderer.renderProjectFrameToBitmap(p, fi, 640, 360)
            stripCanvas.drawBitmap(fBmp, pos.first, pos.second, null)
            fBmp.recycle()
        }
        FileOutputStream(File(outDir, "smart_motion_strip.png")).use {
            strip.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        strip.recycle()
    }

    @Test
    fun suggestPresets_andFreehandBounceWorkOnCustomDrawings() {
        val ballLayer = LayerData(
            name = "RedBall",
            frames = List(8) {
                FrameData(
                    elements = listOf(
                        AiArtistNativeToolExecutor.toNativeStrokeElement(
                            ArtistElementSpec(
                                shape = "OVAL",
                                label = "ball",
                                fillHex = "#EF4444",
                                filled = true,
                                points = listOf(ArtistPoint(0.45f, 0.65f), ArtistPoint(0.55f, 0.80f)),
                            )
                        )!!
                    )
                )
            },
        )
        val bounced = SmartPartMotionEngine.animateLayer(ballLayer, SmartMotionPreset.BOUNCE_PHYSICS, 0, 7, 8)
        val groundY = AiArtistAnchorEngine.elementBounds(bounced.frames[0].elements.first())!!.maxY
        val apexY = AiArtistAnchorEngine.elementBounds(bounced.frames[3].elements.first())!!.maxY
        assertTrue("Ball should launch upward at apex (ground=$groundY, apex=$apexY)", apexY < groundY - 0.05f)
        val f0W = AiArtistAnchorEngine.elementBounds(bounced.frames[0].elements.first())!!.width
        val f3W = AiArtistAnchorEngine.elementBounds(bounced.frames[3].elements.first())!!.width
        assertTrue("Ball should squash wider on ground contact than mid-air (f0=$f0W, f3=$f3W)", f0W > f3W)
    }

    @Test
    fun parseStepJson_parsesAnimatePartsAndSceneLightingTools() {
        val raw = """
            {
              "observation": "Animating scene and setting sunset light",
              "tools": [
                {
                  "tool": "ANIMATE_PARTS",
                  "layerName": "Car",
                  "motion": "DRIVE",
                  "cycles": 2.0,
                  "travel_x": 0.25,
                  "intensity": 1.1
                },
                {
                  "tool": "SET_SCENE_LIGHTING",
                  "preset": "MOONLIT_NIGHT",
                  "angleDeg": 42,
                  "intensity": 0.65
                }
              ]
            }
        """.trimIndent()
        val parsed = FirebaseAiArtistProvider.parseStepJson(raw, "test")
        assertEquals(ArtistNativeToolKind.ANIMATE_PARTS, parsed.toolCalls[0].tool)
        assertEquals("DRIVE", parsed.toolCalls[0].motion)
        assertEquals(2.0f, parsed.toolCalls[0].motionCycles, 0.01f)
        assertEquals(0.25f, parsed.toolCalls[0].motionTravelX, 0.01f)
        assertEquals(ArtistNativeToolKind.SET_SCENE_LIGHTING, parsed.toolCalls[1].tool)
        assertEquals("MOONLIT_NIGHT", parsed.toolCalls[1].preset)
        assertEquals(42f, parsed.toolCalls[1].lightAngleDeg!!, 0.01f)
    }
}
