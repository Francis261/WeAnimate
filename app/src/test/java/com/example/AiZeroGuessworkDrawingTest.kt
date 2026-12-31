package com.example

import android.graphics.Bitmap
import com.example.ai.artist.AiArtistAnchorEngine
import com.example.ai.artist.AiArtistDefectDetector
import com.example.ai.artist.AiArtistNativeToolExecutor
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
class AiZeroGuessworkDrawingTest {

    @Test
    fun anchorAndMirror_attachNonCharacterObjectPartsAndMirrorSymmetrically() {
        val project = ProjectData(
            title = "Anchor Car Test",
            aspectRatio = 16f / 9f,
            frameCount = 1,
            layers = listOf(
                LayerData(
                    name = "Ground",
                    frames = listOf(
                        FrameData(
                            elements = listOf(
                                AiArtistNativeToolExecutor.toNativeStrokeElement(
                                    ArtistElementSpec(
                                        shape = "RECT",
                                        label = "road_surface",
                                        fillHex = "#334155",
                                        filled = true,
                                        points = listOf(ArtistPoint(0f, 0.78f), ArtistPoint(1f, 1f)),
                                    )
                                )!!
                            )
                        )
                    ),
                ),
                LayerData(name = "Vehicle", frames = listOf(FrameData())),
            ),
        )
        val task = ArtistTaskState(originalRequest = "draw car", mainObjective = "draw car")
        // Draw chassis + ONE wheel attached to BOTTOM_LEFT with mirrorX=true + roof box ON_TOP + grounded prop snapped to road!
        val calls = listOf(
            ArtistNativeToolCall(
                tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                layerName = "Vehicle",
                elements = listOf(
                    ArtistElementSpec(
                        shape = "RECT",
                        label = "car_body",
                        fillHex = "#E63946",
                        filled = true,
                        points = listOf(ArtistPoint(0.30f, 0.56f), ArtistPoint(0.70f, 0.74f)),
                    ),
                    ArtistElementSpec(
                        shape = "OVAL",
                        label = "wheel_left",
                        fillHex = "#1E293B",
                        filled = true,
                        attachTo = "car_body",
                        anchor = "BOTTOM_LEFT",
                        radius = 0.045f,
                        mirrorX = true,
                    ),
                    ArtistElementSpec(
                        shape = "RECT",
                        label = "roof_rack",
                        fillHex = "#94A3B8",
                        filled = true,
                        attachTo = "car_body",
                        anchor = "ON_TOP",
                        points = listOf(ArtistPoint(0f, 0f), ArtistPoint(0.18f, 0.04f)),
                    ),
                ),
            ),
            ArtistNativeToolCall(
                tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                layerName = "Box",
                elements = listOf(
                    ArtistElementSpec(
                        shape = "RECT",
                        label = "traffic_cone",
                        fillHex = "#F97316",
                        filled = true,
                        snapToSurface = true,
                        points = listOf(ArtistPoint(0.12f, 0.30f), ArtistPoint(0.18f, 0.42f)), // starts high in air!
                    )
                ),
            ),
        )
        val out = AiArtistNativeToolExecutor.executeBatch(project, task, 0, 1, calls)
        val vehicleEls = out.updatedProject.layers.first { it.name == "Vehicle" }.frames.first().elements
        val leftWheel = vehicleEls.firstOrNull { it.label == "wheel_left" }
        val rightWheel = vehicleEls.firstOrNull { it.label == "wheel_right" }
        assertNotNull("Expected wheel_left attached via anchor", leftWheel)
        assertNotNull("Expected mirrored twin wheel_right created automatically", rightWheel)
        val lBox = AiArtistAnchorEngine.elementBounds(leftWheel!!)!!
        val rBox = AiArtistAnchorEngine.elementBounds(rightWheel!!)!!
        assertEquals("Mirrored wheels must share exact Y", lBox.centerY, rBox.centerY, 0.002f)
        assertEquals("Mirrored wheels must be symmetric around car center x=0.50", 1.0f, lBox.centerX + rBox.centerX, 0.004f)

        val rack = vehicleEls.first { it.label == "roof_rack" }
        val rackBox = AiArtistAnchorEngine.elementBounds(rack)!!
        assertEquals("Roof rack bottom must sit flush on car_body top y=0.56", 0.56f, rackBox.maxY, 0.005f)

        val cone = out.updatedProject.layers.first { it.name == "Box" }.frames.first().elements.first()
        val coneBox = AiArtistAnchorEngine.elementBounds(cone)!!
        assertEquals("Floating traffic cone must snap flush to road surface y=0.78", 0.78f, coneBox.maxY, 0.005f)

        val landmarkText = AiArtistAnchorEngine.buildLandmarkPromptSummary(out.updatedProject, 0)
        assertTrue("Landmark map should report measured surface_y=0.78", landmarkText.contains("surface_y=0.78"))
        assertTrue("Landmark map should report car_body", landmarkText.contains("car_body"))
    }

    @Test
    fun parseStepJson_parsesBlueprintAndAnchorFields() {
        val raw = """
            {
              "observation": "Adding house and lantern",
              "tools": [
                {
                  "tool": "PLACE_OBJECT_BLUEPRINT",
                  "preset": "HOUSE",
                  "layerName": "Cottage",
                  "centerX": 0.35,
                  "centerY": 0.58,
                  "snapToSurface": true
                },
                {
                  "tool": "DRAW_ELEMENTS",
                  "layerName": "Decor",
                  "elements": [
                    {
                      "shape": "OVAL",
                      "label": "left_orb",
                      "fillHex": "#FFD166",
                      "attachTo": "Cottage",
                      "anchor": "LEFT_WINDOW",
                      "mirrorX": true,
                      "radius": 0.02
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val parsed = FirebaseAiArtistProvider.parseStepJson(raw, "test")
        assertEquals(ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT, parsed.toolCalls[0].tool)
        assertEquals("HOUSE", parsed.toolCalls[0].preset)
        assertTrue(parsed.toolCalls[0].snapToSurface)
        val orb = parsed.toolCalls[1].elements.single()
        assertEquals("Cottage", orb.attachTo)
        assertEquals("LEFT_WINDOW", orb.anchor)
        assertTrue(orb.mirrorX)
    }

    @Test
    fun blueprintEngine_rendersAnimeBustAndNonCharacterWorldCleanly() {
        val outDir = File("build/blueprint-output").apply { mkdirs() }

        // 1. Anime knight bust portrait
        val bustProject = ProjectData(
            title = "Blueprint Anime Knight",
            aspectRatio = 16f / 9f,
            frameCount = 1,
            backgroundColorArgb = 0xFF283459L,
            layers = listOf(LayerData(name = "BG", frames = listOf(FrameData()))),
        )
        val bustCalls = listOf(
            ArtistNativeToolCall(
                tool = ArtistNativeToolKind.PAINT_ANIME_BACKDROP,
                preset = "SUNSET_SKY",
                layerName = "Sky",
            ),
            ArtistNativeToolCall(
                tool = ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT,
                preset = "ANIME_BUST",
                layerName = "Knight",
                centerX = 0.50f,
                centerY = 0.56f,
                scaleX = 1.18f,
                hairHex = "#3E4C8A",
                eyeHex = "#2A6F97",
                outfitHex = "#94A3B8",
                features = listOf("happy"),
            ),
        )
        val bustOut = AiArtistNativeToolExecutor.executeBatch(
            bustProject,
            ArtistTaskState(originalRequest = "anime knight portrait", mainObjective = "anime knight"),
            0, 0, bustCalls,
        )
        val bustBmp = CanvasRenderer.renderProjectFrameToBitmap(bustOut.updatedProject, 0, 640, 360)
        FileOutputStream(File(outDir, "blueprint_anime_knight.png")).use {
            bustBmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        val bustCritique = AiArtistDefectDetector.critiqueFrame(bustOut.updatedProject, 0)
        assertTrue("Expected zero blocking defects on anime bust blueprint, got ${bustCritique.issues}", !bustCritique.hasBlockingIssue)
        val knightEls = bustOut.updatedProject.layers.first { it.name == "Knight" }.frames.first().elements
        val lEye = knightEls.first { it.label == "left_eye_sclera" }
        val rEye = knightEls.first { it.label == "right_eye_sclera" }
        val leB = AiArtistAnchorEngine.elementBounds(lEye)!!
        val reB = AiArtistAnchorEngine.elementBounds(rEye)!!
        assertTrue("Eyes must be perfectly level horizontally", abs(leB.centerY - reB.centerY) < 0.001f)
        assertTrue("Eyes must be symmetric around x=0.50", abs((leB.centerX + reB.centerX) - 1.0f) < 0.002f)
        bustBmp.recycle()

        // 2. Non-character scenic world (house, tree, car snapped to road, cloud, bird, rocket, lantern, crystal)
        val worldProject = ProjectData(
            title = "Blueprint Non-Character World",
            aspectRatio = 16f / 9f,
            frameCount = 1,
            backgroundColorArgb = 0xFF1E293BL,
            layers = listOf(LayerData(name = "BG", frames = listOf(FrameData()))),
        )
        val worldCalls = listOf(
            ArtistNativeToolCall(tool = ArtistNativeToolKind.PAINT_ANIME_BACKDROP, preset = "ANIME_MEADOW", layerName = "Meadow"),
            ArtistNativeToolCall(
                tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                layerName = "Road",
                elements = listOf(
                    ArtistElementSpec(shape = "RECT", label = "road_surface", fillHex = "#475569", filled = true, points = listOf(ArtistPoint(0f, 0.80f), ArtistPoint(1f, 1f)))
                ),
            ),
            ArtistNativeToolCall(tool = ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT, preset = "CLOUD", layerName = "Cloud", centerX = 0.48f, centerY = 0.16f, scaleX = 0.85f),
            ArtistNativeToolCall(tool = ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT, preset = "BIRD", layerName = "Bird", centerX = 0.72f, centerY = 0.24f, scaleX = 0.80f),
            ArtistNativeToolCall(tool = ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT, preset = "HOUSE", layerName = "House", centerX = 0.28f, centerY = 0.56f, scaleX = 0.95f, snapToSurface = true),
            ArtistNativeToolCall(tool = ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT, preset = "TREE", layerName = "Tree", centerX = 0.86f, centerY = 0.54f, scaleX = 0.95f, snapToSurface = true),
            ArtistNativeToolCall(tool = ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT, preset = "CAR", layerName = "Car", centerX = 0.58f, centerY = 0.65f, scaleX = 0.90f, snapToSurface = true),
            ArtistNativeToolCall(tool = ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT, preset = "LANTERN", layerName = "Lantern", attachTo = "House", anchor = "RIGHT_EDGE", scaleX = 0.45f),
        )
        val worldOut = AiArtistNativeToolExecutor.executeBatch(
            worldProject,
            ArtistTaskState(originalRequest = "village scene", mainObjective = "draw village"),
            0, 0, worldCalls,
        )
        val worldBmp = CanvasRenderer.renderProjectFrameToBitmap(worldOut.updatedProject, 0, 640, 360)
        FileOutputStream(File(outDir, "blueprint_world_scene.png")).use {
            worldBmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        val worldCritique = AiArtistDefectDetector.critiqueFrame(worldOut.updatedProject, 0)
        assertTrue("Expected zero blocking defects on non-character world scene, got ${worldCritique.issues}", !worldCritique.hasBlockingIssue)
        val carEls = worldOut.updatedProject.layers.first { it.name == "Car" }.frames.first().elements
        val carBot = carEls.maxOf { AiArtistAnchorEngine.elementBounds(it)!!.maxY }
        assertTrue("Car snapped to road surface y=0.80 should rest flush (bot=$carBot)", abs(carBot - 0.80f) < 0.02f)
        worldBmp.recycle()
    }
}
