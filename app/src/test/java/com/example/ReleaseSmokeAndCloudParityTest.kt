package com.example

import com.example.cloud.CloudAssetRecord
import com.example.cloud.FirestoreCodec
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.BrushStyle
import com.example.data.model.FrameData
import com.example.data.model.NormalizedPoint
import com.example.data.model.SpriteSheetLayout
import com.example.data.model.StrokeElement
import com.example.data.model.SymbolItem
import com.example.data.sample.StarterProjects
import com.example.engine.AssetPackageEngine
import com.example.engine.CanvasRenderer
import com.example.engine.ContactSheetExporter
import com.example.engine.GifEncoder
import com.example.engine.ProjectBackupManager
import com.example.engine.SpriteSheetExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileInputStream
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReleaseSmokeAndCloudParityTest {

    @Test
    fun animatedAsset_cloudPayloadRoundTrip_preservesAllMetadataAndFrames() {
        val stroke1 = StrokeElement(
            points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.8f, 0.8f)),
            colorArgb = 0xFFFF1F71L,
            brushStyle = BrushStyle.DIP_PEN_HARD,
            strokeWidthNorm = 0.02f,
        )
        val stroke2 = StrokeElement(
            points = listOf(NormalizedPoint(0.8f, 0.2f), NormalizedPoint(0.2f, 0.8f)),
            colorArgb = 0xFF00B8FFL,
            brushStyle = BrushStyle.PEN,
            strokeWidthNorm = 0.018f,
        )
        val original = SymbolItem(
            id = "sym_anim_1",
            name = "Hero Wave",
            elements = listOf(stroke1),
            folder = "Animations",
            tags = "hero wave loop",
            isPinned = true,
            imagePath = "/local/only/path/ignored.png",
            frames = listOf(
                FrameData(id = "f1", elements = listOf(stroke1), holdCount = 1, label = "Up"),
                FrameData(id = "f2", elements = listOf(stroke2), holdCount = 3, label = "Down"),
            ),
            fps = 24,
            isTransparentBg = false,
            backgroundColorArgb = 0xFF101820L,
            defaultTrackerTagId = "tag_hero",
        )

        val payload = FirestoreCodec.symbolToCloudAssetFields(original)
        // Must never leak @DocumentId `id` or local device `imagePath` or `is`-prefixed booleans
        assertFalse(payload.containsKey("id"))
        assertFalse(payload.containsKey("imagePath"))
        assertFalse(payload.containsKey("isPinned"))
        assertFalse(payload.containsKey("isTransparentBg"))
        assertEquals(true, payload["pinned"])
        assertEquals(false, payload["transparentBg"])
        assertEquals(24L, payload["fps"])
        assertEquals(0xFF101820L, payload["bgArgb"])
        assertEquals("tag_hero", payload["defaultTrackerTagId"])

        // Simulate Firestore round-trip into CloudAssetRecord -> SymbolItem
        @Suppress("UNCHECKED_CAST")
        val rec = CloudAssetRecord(
            id = original.id,
            userId = "uid_test",
            name = payload["name"] as String,
            folder = payload["folder"] as String,
            tags = payload["tags"] as String,
            elementCount = payload["elementCount"] as Long,
            elements = payload["elements"] as List<Map<String, Any?>>,
            frames = payload["frames"] as List<Map<String, Any?>>,
            fps = payload["fps"] as Long,
            transparentBg = payload["transparentBg"] as Boolean,
            pinned = payload["pinned"] as Boolean,
            bgArgb = payload["bgArgb"] as Long?,
            defaultTrackerTagId = payload["defaultTrackerTagId"] as String?,
        )
        val restored = FirestoreCodec.cloudAssetRecordToSymbol(rec)
        assertEquals(original.id, restored.id)
        assertEquals("Hero Wave", restored.name)
        assertEquals("Animations", restored.folder)
        assertEquals("hero wave loop", restored.tags)
        assertTrue(restored.isPinned)
        assertFalse(restored.isTransparentBg)
        assertEquals(24, restored.fps)
        assertEquals(0xFF101820L, restored.backgroundColorArgb)
        assertEquals("tag_hero", restored.defaultTrackerTagId)
        assertNull("Cloud record must not contain device-local imagePath", restored.imagePath)
        assertEquals(2, restored.frames.size)
        assertEquals("Up", restored.frames[0].label)
        assertEquals(1, restored.frames[0].holdCount)
        assertEquals("Down", restored.frames[1].label)
        assertEquals(3, restored.frames[1].holdCount)
        assertEquals(1, restored.frames[1].elements.size)
    }

    @Test
    fun legacyCloudAsset_withoutOptionalFields_decodesSafely() {
        val legacy = CloudAssetRecord(
            id = "legacy_1",
            userId = "uid_test",
            name = "Old Star",
            folder = "Props",
            tags = "star",
            elementCount = 0L,
            elements = emptyList(),
        )
        val sym = FirestoreCodec.cloudAssetRecordToSymbol(legacy)
        assertEquals("Old Star", sym.name)
        assertEquals(12, sym.fps)
        assertTrue(sym.isTransparentBg)
        assertFalse(sym.isPinned)
        assertTrue(sym.frames.isEmpty())
        assertNull(sym.backgroundColorArgb)
        assertNull(sym.defaultTrackerTagId)
    }

    @Test
    fun endToEndSmoke_starterProjectBackupAssetGifSpriteAndContactSheet() {
        val root = Files.createTempDirectory("weanim_smoke_").toFile()
        try {
            val project = StarterProjects.createBlankProject(
                title = "Smoke Check",
                fps = 12,
                aspectRatio = 1f,
                backgroundColorArgb = 0xFF101218L,
                frameCount = 3,
            ).let { p ->
                val stroke = StrokeElement(
                    points = listOf(NormalizedPoint(0.25f, 0.5f), NormalizedPoint(0.75f, 0.5f)),
                    colorArgb = 0xFFFF1F71L,
                    brushStyle = BrushStyle.PEN,
                    strokeWidthNorm = 0.03f,
                )
                p.copy(
                    layers = listOf(
                        p.layers.first().copy(
                            frames = List(3) { idx ->
                                FrameData(elements = listOf(stroke.copy(colorArgb = if (idx == 1) 0xFF00B8FFL else 0xFFFF1F71L)))
                            },
                        ),
                    ),
                )
            }

            // 1. JSON serialization round-trip
            val json = AnimationJsonSerializer.toJson(project)
            val fromJson = AnimationJsonSerializer.fromJson(json)
            assertEquals(project.title, fromJson.title)
            assertEquals(3, fromJson.frameCount)

            // 2. .weanim backup export/import round-trip
            val backupFile = ProjectBackupManager.exportProjectBackup(project, File(root, "backups"))
            assertTrue(backupFile.exists() && backupFile.length() > 0L)
            val restored = FileInputStream(backupFile).use { stream ->
                ProjectBackupManager.extractBackupFromStream(
                    stream,
                    File(root, "fills"),
                    File(root, "media"),
                    File(root, "audio"),
                )
            }
            assertNotNull(restored)
            assertEquals(3, restored!!.frameCount)

            // 3. Animated asset package export/import round-trip
            val asset = AssetPackageEngine.buildAssetFromProjectOrCells(
                project = project,
                name = "Smoke Loop",
                removeBackground = true,
                selectedCells = emptySet(),
            )
            assertEquals(3, asset.frames.size)
            val pkgFile = AssetPackageEngine.exportAssetToFile(asset, File(root, "assets"), removeBackground = true)
            assertTrue(pkgFile.exists())
            val imported = AssetPackageEngine.parseImportedAssetJson(pkgFile.readText(), File(root, "img"))
            assertNotNull(imported)
            assertEquals(3, imported!!.frames.size)
            assertTrue(imported.isTransparentBg)

            // 4. GIF encoder smoke test
            val gifFile = File(root, "smoke.gif")
            GifEncoder.encode(
                outputFile = gifFile,
                width = 64,
                height = 64,
                fps = 12,
                loopForever = true,
                frameCount = 3,
                frameProvider = { idx ->
                    CanvasRenderer.renderProjectFrameToBitmap(project, idx, 64, 64)
                },
            )
            assertTrue("GIF output should be non-empty", gifFile.exists() && gifFile.length() > 100L)

            // 5. Sprite sheet & contact sheet smoke tests
            val spriteFile = File(root, "sprite.png")
            val (sw, sh) = SpriteSheetExporter.encode(
                outputFile = spriteFile,
                project = project,
                cellWidth = 64,
                cellHeight = 64,
                layout = SpriteSheetLayout.GRID,
                transparentBg = true,
            )
            assertTrue(spriteFile.exists() && spriteFile.length() > 0L)
            assertTrue(sw >= 64 && sh >= 64)

            val sheetFile = File(root, "contact.png")
            ContactSheetExporter.exportContactSheet(project, sheetFile, columns = 2)
            assertTrue(sheetFile.exists() && sheetFile.length() > 0L)
        } finally {
            root.deleteRecursively()
        }
    }
}
