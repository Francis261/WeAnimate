package com.example

import com.example.data.model.AudioTrackData
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.SfxClip
import com.example.engine.AssetPackageEngine
import com.example.engine.ProjectBackupManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.nio.file.Files
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrePublishAuditTest {

    @Test
    fun backupRoundTrip_preservesAudioVoiceoverSfxAndReferenceImage() {
        val root = Files.createTempDirectory("weanim_audit_").toFile()
        try {
            val srcDir = File(root, "src").apply { mkdirs() }
            val backupsDir = File(root, "backups").apply { mkdirs() }
            val fillsDir = File(root, "fills").apply { mkdirs() }
            val mediaDir = File(root, "media").apply { mkdirs() }
            val audioDir = File(root, "audio").apply { mkdirs() }

            val audioFile = File(srcDir, "bgm.m4a").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
            val voiceFile = File(srcDir, "voice.m4a").apply { writeBytes(byteArrayOf(5, 6, 7, 8, 9)) }
            val sfxFile = File(srcDir, "pop.wav").apply { writeBytes(byteArrayOf(10, 11, 12)) }
            val refFile = File(srcDir, "ref.png").apply { writeBytes(byteArrayOf(13, 14, 15, 16)) }

            val project = ProjectData(
                title = "Full Media Backup",
                fps = 12,
                frameCount = 4,
                layers = listOf(
                    LayerData(
                        name = "Ink",
                        frames = List(4) { FrameData() },
                    ),
                ),
                audioTrack = AudioTrackData(filePath = audioFile.absolutePath, displayName = "BGM", durationMs = 2000L),
                voiceoverTrack = AudioTrackData(filePath = voiceFile.absolutePath, displayName = "Voice", durationMs = 1500L),
                referenceImagePath = refFile.absolutePath,
                sfxClips = listOf(
                    SfxClip(filePath = sfxFile.absolutePath, displayName = "Pop", frameIndex = 1),
                ),
            )

            val archive = ProjectBackupManager.exportProjectBackup(project, backupsDir)
            assertTrue("Backup archive should exist", archive.exists() && archive.length() > 0L)

            val restored = FileInputStream(archive).use { input ->
                ProjectBackupManager.extractBackupFromStream(input, fillsDir, mediaDir, audioDir)
            }
            assertNotNull("Backup should restore cleanly", restored)
            restored!!

            assertNotNull("Main audio track should be restored", restored.audioTrack)
            assertNotNull("Voiceover track should be restored", restored.voiceoverTrack)
            assertNotNull("Reference image should be restored", restored.referenceImagePath)
            assertEquals("SFX clip list should be restored", 1, restored.sfxClips.size)

            assertTrue(File(restored.audioTrack!!.filePath).exists())
            assertTrue(File(restored.voiceoverTrack!!.filePath).exists())
            assertTrue(File(restored.referenceImagePath!!).exists())
            assertTrue(File(restored.sfxClips.first().filePath).exists())

            assertEquals(5L, File(restored.voiceoverTrack!!.filePath).length())
            assertEquals(3L, File(restored.sfxClips.first().filePath).length())
            assertEquals(4L, File(restored.referenceImagePath!!).length())
            assertTrue(
                "Voiceover should be extracted into audioDir",
                File(restored.voiceoverTrack!!.filePath).parentFile?.canonicalPath == audioDir.canonicalPath,
            )
            assertTrue(
                "SFX should be extracted into audioDir",
                File(restored.sfxClips.first().filePath).parentFile?.canonicalPath == audioDir.canonicalPath,
            )
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun backupZipSafety_rejectsTraversalAndAbsolutePaths() {
        assertFalse(ProjectBackupManager.isSafeZipEntryName("../evil.txt"))
        assertFalse(ProjectBackupManager.isSafeZipEntryName("assets/../../evil.txt"))
        assertFalse(ProjectBackupManager.isSafeZipEntryName("/etc/passwd"))
        assertFalse(ProjectBackupManager.isSafeZipEntryName("\\windows\\system32"))
        assertFalse(ProjectBackupManager.isSafeZipEntryName("assets\\bad.png"))
        assertFalse(ProjectBackupManager.isSafeZipEntryName(""))
        assertTrue(ProjectBackupManager.isSafeZipEntryName("project.json"))
        assertTrue(ProjectBackupManager.isSafeZipEntryName("assets/audio_0.m4a"))

        val root = Files.createTempDirectory("weanim_zip_").toFile()
        try {
            val fillsDir = File(root, "fills")
            val mediaDir = File(root, "media")
            val audioDir = File(root, "audio")
            val baos = ByteArrayOutputStream()
            ZipOutputStream(baos).use { zip ->
                zip.putNextEntry(ZipEntry("../escape.txt"))
                zip.write("bad".toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("/abs.txt"))
                zip.write("bad".toByteArray())
                zip.closeEntry()
            }
            val result = ProjectBackupManager.extractBackupFromStream(
                ByteArrayInputStream(baos.toByteArray()),
                fillsDir,
                mediaDir,
                audioDir,
            )
            assertEquals(null, result)
            assertFalse(File(root, "escape.txt").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun assetPackageImport_usesUniqueFilenamesForRepeatedImports() {
        val root = Files.createTempDirectory("weanim_asset_").toFile()
        try {
            val fakePngB64 = Base64.getEncoder().encodeToString(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47))
            val json = """
                {
                  "asset": {
                    "id": "a1",
                    "name": "Hero Sprite",
                    "elements": [],
                    "imageBase64": "$fakePngB64"
                  }
                }
            """.trimIndent()
            val first = AssetPackageEngine.parseImportedAssetJson(json, root)
            val second = AssetPackageEngine.parseImportedAssetJson(json, root)
            assertNotNull(first?.imagePath)
            assertNotNull(second?.imagePath)
            assertNotEquals(
                "Rapidly imported assets should never overwrite each other's PNG",
                first!!.imagePath,
                second!!.imagePath,
            )
            assertTrue(File(first.imagePath!!).exists())
            assertTrue(File(second.imagePath!!).exists())
        } finally {
            root.deleteRecursively()
        }
    }
}
