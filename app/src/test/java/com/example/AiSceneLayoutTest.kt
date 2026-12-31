package com.example

import android.graphics.Bitmap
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
import kotlin.math.max
import kotlin.math.min

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AiSceneLayoutTest {

    @Test
    fun zeroCoordinateScene_stagesCharactersAndObjectsWithoutOverlapAndRespectsDepthOrder() {
        val outDir = File("build/blueprint-output").apply { mkdirs() }
        val project = ProjectData(
            title = "Auto-Staged Village",
            aspectRatio = 16f / 9f,
            frameCount = 1,
            backgroundColorArgb = 0xFF1E293BL,
            layers = listOf(LayerData(name = "BG", frames = listOf(FrameData()))),
        )
        // Notice: ZERO raw centerX / centerY coordinates passed for ANY object!
        val calls = listOf(
            ArtistNativeToolCall(tool = ArtistNativeToolKind.PAINT_ANIME_BACKDROP, preset = "ANIME_MEADOW", layerName = "Meadow"),
            ArtistNativeToolCall(
                tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                layerName = "Road",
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
            ArtistNativeToolCall(
                tool = ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT,
                preset = "HOUSE",
                layerName = "House",
                placeRelation = "CENTER_STAGE",
                scaleX = 0.82f,
                snapToSurface = true,
            ),
            ArtistNativeToolCall(
                tool = ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT,
                preset = "PINE_TREE",
                layerName = "PineTree",
                placeRelation = "BEHIND",
                relativeTo = "House",
                scaleX = 0.90f,
            ),
            ArtistNativeToolCall(
                tool = ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT,
                preset = "CAR",
                layerName = "Car",
                placeRelation = "RIGHT_OF",
                relativeTo = "House",
                scaleX = 0.80f,
                spacing = 0.03f,
                snapToSurface = true,
            ),
            ArtistNativeToolCall(
                tool = ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT,
                preset = "ANIME_BUST",
                layerName = "Hero",
                placeRelation = "LEFT_OF",
                relativeTo = "House",
                scaleX = 0.72f,
                spacing = 0.03f,
                hairHex = "#3E4C8A",
                eyeHex = "#2A6F97",
                outfitHex = "#E63946",
                features = listOf("happy"),
                snapToSurface = true,
            ),
            ArtistNativeToolCall(
                tool = ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT,
                preset = "CLOUD",
                layerName = "SkyCloud",
                placeRelation = "SKY_CENTER",
                scaleX = 0.80f,
            ),
            ArtistNativeToolCall(
                tool = ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT,
                preset = "BIRD",
                layerName = "SkyBird",
                placeRelation = "SKY_RIGHT",
                scaleX = 0.72f,
            ),
            ArtistNativeToolCall(
                tool = ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT,
                preset = "LANTERN",
                layerName = "PorchLantern",
                attachTo = "House",
                anchor = "RIGHT_EDGE",
                scaleX = 0.42f,
            ),
        )

        val out = AiArtistNativeToolExecutor.executeBatch(
            project,
            ArtistTaskState(originalRequest = "auto staged village", mainObjective = "village"),
            0, 0, calls,
        )
        val p = out.updatedProject

        val bmp = CanvasRenderer.renderProjectFrameToBitmap(p, 0, 640, 360)
        FileOutputStream(File(outDir, "auto_staged_scene.png")).use {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        bmp.recycle()

        fun boxOf(name: String) = AiArtistSceneLayoutEngine.unionBounds(
            p.layers.first { it.name == name }.frames.first().elements
        )!!

        val heroBox = boxOf("Hero")
        val houseBox = boxOf("House")
        val carBox = boxOf("Car")
        val pineBox = boxOf("PineTree")
        val birdBox = boxOf("SkyBird")

        // 1. Sibling ground objects do NOT collide horizontally
        assertTrue("Hero (${heroBox.maxX}) must sit left of House (${houseBox.minX})", heroBox.maxX <= houseBox.minX + 0.01f)
        assertTrue("Car (${carBox.minX}) must sit right of House (${houseBox.maxX})", carBox.minX >= houseBox.maxX - 0.01f)

        // 2. Grounded objects sit flush on road y=0.80
        assertTrue("House must sit flush on road (maxY=${houseBox.maxY})", abs(houseBox.maxY - 0.80f) < 0.025f)
        assertTrue("Car must sit flush on road (maxY=${carBox.maxY})", abs(carBox.maxY - 0.80f) < 0.025f)
        assertTrue("Hero must sit flush on road (maxY=${heroBox.maxY})", abs(heroBox.maxY - 0.80f) < 0.025f)

        // 3. Depth ordering: PineTree (BEHIND House) sits BELOW House, yet ABOVE Meadow backdrop
        val meadowIdx = p.layers.indexOfFirst { it.name == "Meadow" }
        val pineIdx = p.layers.indexOfFirst { it.name == "PineTree" }
        val houseIdx = p.layers.indexOfFirst { it.name == "House" }
        assertTrue("PineTree ($pineIdx) must render above Meadow ($meadowIdx)", pineIdx > meadowIdx)
        assertTrue("PineTree ($pineIdx) must render behind House ($houseIdx)", pineIdx < houseIdx)
        assertTrue("PineTree bottom (${pineBox.maxY}) should recede above House bottom (${houseBox.maxY})", pineBox.maxY < houseBox.maxY)

        // 4. All staged objects stay strictly inside safe frame margins
        listOf(heroBox, houseBox, carBox, pineBox, birdBox).forEach { b ->
            assertTrue("Box $b escaped horizontal frame", b.minX >= 0f && b.maxX <= 1f)
            assertTrue("Box $b escaped vertical frame", b.minY >= 0f && b.maxY <= 1f)
        }

        // 5. Layout prompt summary reports occupied bands & ground line
        val summary = AiArtistSceneLayoutEngine.buildLayoutPromptSummary(p, 0)
        assertTrue("Layout summary must report ground_y=0.80: $summary", summary.contains("ground_y=0.80"))
        assertTrue("Layout summary must list House and Car: $summary", summary.contains("House") && summary.contains("Car"))
        assertTrue("Layout summary must report open_x_slots: $summary", summary.contains("open_x_slots"))
    }

    @Test
    fun crowdedRow_autoShrinksAndShiftsToAvoidClippingAndOverlap() {
        val project = ProjectData(
            title = "Crowded Parking",
            aspectRatio = 16f / 9f,
            frameCount = 1,
            layers = listOf(
                LayerData(
                    name = "Road",
                    frames = listOf(
                        FrameData(
                            elements = listOf(
                                AiArtistNativeToolExecutor.toNativeStrokeElement(
                                    ArtistElementSpec(
                                        shape = "RECT",
                                        label = "road_surface",
                                        fillHex = "#334155",
                                        filled = true,
                                        points = listOf(ArtistPoint(0f, 0.80f), ArtistPoint(1f, 1f)),
                                    )
                                )!!
                            )
                        )
                    ),
                )
            ),
        )
        // Intentionally drop 4 large cars at the EXACT SAME centerX=0.50!
        val calls = (1..4).map { i ->
            ArtistNativeToolCall(
                tool = ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT,
                preset = "CAR",
                layerName = "Car$i",
                centerX = 0.50f,
                centerY = 0.65f,
                scaleX = 0.52f,
                snapToSurface = true,
            )
        }
        val out = AiArtistNativeToolExecutor.executeBatch(
            project,
            ArtistTaskState(originalRequest = "4 cars", mainObjective = "line up cars"),
            0, 0, calls,
        )
        val boxes = (1..4).map { i ->
            AiArtistSceneLayoutEngine.unionBounds(
                out.updatedProject.layers.first { it.name == "Car$i" }.frames.first().elements
            )!!
        }
        boxes.forEachIndexed { idx, b ->
            assertTrue("Car${idx + 1} clipped off-screen: $b", b.minX >= 0f && b.maxX <= 1f)
            assertTrue("Car${idx + 1} floated off road: $b", abs(b.maxY - 0.80f) < 0.025f)
        }
        for (i in boxes.indices) {
            for (j in i + 1 until boxes.size) {
                val overlapX = min(boxes[i].maxX, boxes[j].maxX) - max(boxes[i].minX, boxes[j].minX)
                val minW = min(boxes[i].width, boxes[j].width)
                assertTrue(
                    "Cars ${i + 1} and ${j + 1} still heavily overlap: ${boxes[i]} vs ${boxes[j]}",
                    overlapX <= minW * 0.20f,
                )
            }
        }
    }

    @Test
    fun parseStepJson_parsesSceneLayoutAndDepthFields() {
        val raw = """
            {
              "observation": "Staging car beside house",
              "tools": [
                {
                  "tool": "PLACE_OBJECT_BLUEPRINT",
                  "preset": "CAR",
                  "layerName": "Sedan",
                  "place_relation": "RIGHT_OF",
                  "relative_to": "House",
                  "depth_plane": "MIDGROUND",
                  "spacing": 0.04,
                  "avoid_overlap": true,
                  "allow_overlap": false
                }
              ]
            }
        """.trimIndent()
        val parsed = FirebaseAiArtistProvider.parseStepJson(raw, "test")
        val c = parsed.toolCalls.single()
        assertEquals("RIGHT_OF", c.placeRelation)
        assertEquals("House", c.relativeTo)
        assertEquals("MIDGROUND", c.depthPlane)
        assertEquals(0.04f, c.spacing, 0.001f)
        assertTrue(c.avoidOverlap)
        assertTrue(!c.allowOverlap)
    }
}
