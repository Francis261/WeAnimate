package com.example.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.ProjectData
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Exports and imports complete editable .weanim backup archives (ZIP containing project.json + assets).
 */
object ProjectBackupManager {

    fun exportProjectBackup(
        project: ProjectData,
        backupsDir: File,
    ): File {
        backupsDir.mkdirs()
        val safeName = project.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24).ifBlank { "project" }
        val outFile = File(backupsDir, "${safeName}_backup.weanim")
        if (outFile.exists()) outFile.delete()

        // Collect all referenced asset files and map original path -> archive entry name
        val pathToEntry = linkedMapOf<String, String>()
        var assetIdx = 0

        fun registerAsset(path: String?, prefix: String) {
            if (path == null || path in pathToEntry) return
            val f = File(path)
            if (f.exists() && f.isFile) {
                val ext = f.extension.ifBlank { "bin" }
                pathToEntry[path] = "assets/${prefix}_${assetIdx++}.$ext"
            }
        }

        registerAsset(project.audioTrack?.filePath, "audio")
        registerAsset(project.voiceoverTrack?.filePath, "voiceover")
        registerAsset(project.referenceImagePath, "ref")
        for (sfx in project.sfxClips) {
            registerAsset(sfx.filePath, "sfx")
        }
        for (layer in project.layers) {
            registerAsset(layer.staticImagePath, "media")
            for (frame in layer.frames) {
                registerAsset(frame.backgroundImagePath, "media")
                for (el in frame.elements) {
                    registerAsset(el.fillBitmapPath, "fill")
                }
            }
        }

        // Rewrite project JSON paths to archive-relative entries so restore works on any device
        val portableProject = project.copy(
            audioTrack = project.audioTrack?.let { a ->
                pathToEntry[a.filePath]?.let { a.copy(filePath = it) } ?: a
            },
            voiceoverTrack = project.voiceoverTrack?.let { v ->
                pathToEntry[v.filePath]?.let { v.copy(filePath = it) } ?: v
            },
            referenceImagePath = project.referenceImagePath?.let { pathToEntry[it] ?: it },
            sfxClips = project.sfxClips.map { sfx ->
                pathToEntry[sfx.filePath]?.let { sfx.copy(filePath = it) } ?: sfx
            },
            layers = project.layers.map { l ->
                l.copy(
                    staticImagePath = l.staticImagePath?.let { pathToEntry[it] ?: it },
                    frames = l.frames.map { f ->
                        f.copy(
                            backgroundImagePath = f.backgroundImagePath?.let { pathToEntry[it] ?: it },
                            elements = f.elements.map { el ->
                                el.copy(fillBitmapPath = el.fillBitmapPath?.let { pathToEntry[it] ?: it })
                            },
                        )
                    },
                )
            },
        )

        ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zip ->
            val jsonBytes = AnimationJsonSerializer.toJson(portableProject).toByteArray(Charsets.UTF_8)
            zip.putNextEntry(ZipEntry("project.json"))
            zip.write(jsonBytes)
            zip.closeEntry()

            for ((origPath, entryName) in pathToEntry) {
                val f = File(origPath)
                if (!f.exists()) continue
                zip.putNextEntry(ZipEntry(entryName))
                BufferedInputStream(FileInputStream(f)).use { input -> input.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return outFile
    }

    private const val MAX_ENTRY_BYTES = 50L * 1024L * 1024L
    private const val MAX_TOTAL_BYTES = 250L * 1024L * 1024L
    private const val MAX_JSON_BYTES = 32L * 1024L * 1024L

    internal fun isSafeZipEntryName(name: String): Boolean {
        if (name.isBlank()) return false
        if (name.startsWith("/") || name.startsWith("\\")) return false
        if (name.contains("\\")) return false
        if (name.contains("..")) return false
        return true
    }

    internal fun extractBackupFromStream(
        stream: java.io.InputStream,
        fillsDir: File,
        mediaDir: File,
        audioDir: File,
    ): ProjectData? {
        fillsDir.mkdirs()
        mediaDir.mkdirs()
        audioDir.mkdirs()

        var jsonText: String? = null
        val entryToLocalPath = HashMap<String, String>()
        var totalBytesRead = 0L

        return runCatching {
            ZipInputStream(BufferedInputStream(stream)).use { zis ->
                val buffer = ByteArray(16 * 1024)
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (!entry.isDirectory && isSafeZipEntryName(name)) {
                        if (name == "project.json") {
                            val baos = java.io.ByteArrayOutputStream()
                            var entryBytes = 0L
                            while (true) {
                                val read = zis.read(buffer)
                                if (read <= 0) break
                                entryBytes += read
                                totalBytesRead += read
                                if (entryBytes > MAX_JSON_BYTES || totalBytesRead > MAX_TOTAL_BYTES) {
                                    error("Backup archive exceeds safe size limits")
                                }
                                baos.write(buffer, 0, read)
                            }
                            jsonText = baos.toByteArray().toString(Charsets.UTF_8)
                        } else if (name.startsWith("assets/")) {
                            val fileName = File(name).name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                            if (fileName.isNotBlank()) {
                                val destDir = when {
                                    fileName.startsWith("fill_") -> fillsDir
                                    fileName.startsWith("audio_") ||
                                        fileName.startsWith("voiceover_") ||
                                        fileName.startsWith("sfx_") -> audioDir
                                    else -> mediaDir
                                }
                                val uniqueDest = File(destDir, "${UUID.randomUUID()}_$fileName")
                                var entryBytes = 0L
                                val ok = runCatching {
                                    FileOutputStream(uniqueDest).use { out ->
                                        while (true) {
                                            val read = zis.read(buffer)
                                            if (read <= 0) break
                                            entryBytes += read
                                            totalBytesRead += read
                                            if (entryBytes > MAX_ENTRY_BYTES || totalBytesRead > MAX_TOTAL_BYTES) {
                                                error("Backup asset exceeds safe size limits")
                                            }
                                            out.write(buffer, 0, read)
                                        }
                                    }
                                    true
                                }.getOrElse {
                                    uniqueDest.delete()
                                    throw it
                                }
                                if (ok) entryToLocalPath[name] = uniqueDest.absolutePath
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val raw = jsonText ?: return@runCatching null
            val parsed = AnimationJsonSerializer.fromJson(raw)
            val now = System.currentTimeMillis()

            // Assign a fresh ID & remap all restored asset paths to local files
            parsed.copy(
                id = UUID.randomUUID().toString(),
                title = "${parsed.title} (Imported)",
                audioTrack = parsed.audioTrack?.let { a ->
                    val mapped = entryToLocalPath[a.filePath]
                    if (mapped != null) a.copy(filePath = mapped) else null
                },
                voiceoverTrack = parsed.voiceoverTrack?.let { v ->
                    val mapped = entryToLocalPath[v.filePath]
                    if (mapped != null) v.copy(filePath = mapped) else null
                },
                referenceImagePath = parsed.referenceImagePath?.let { entryToLocalPath[it] },
                sfxClips = parsed.sfxClips.mapNotNull { sfx ->
                    val mapped = entryToLocalPath[sfx.filePath]
                    if (mapped != null) sfx.copy(filePath = mapped) else null
                },
                layers = parsed.layers.map { l ->
                    l.copy(
                        staticImagePath = l.staticImagePath?.let { entryToLocalPath[it] },
                        frames = l.frames.map { f ->
                            f.copy(
                                backgroundImagePath = f.backgroundImagePath?.let { entryToLocalPath[it] },
                                elements = f.elements.map { el ->
                                    el.copy(fillBitmapPath = el.fillBitmapPath?.let { entryToLocalPath[it] })
                                },
                            )
                        },
                    )
                },
                updatedAt = now,
                createdAt = now,
            )
        }.getOrNull()
    }

    fun importProjectBackup(
        context: Context,
        uri: Uri,
        fillsDir: File,
        mediaDir: File,
        audioDir: File,
    ): ProjectData? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            extractBackupFromStream(stream, fillsDir, mediaDir, audioDir)
        }
    }.getOrNull()

    fun shareBackupFile(context: Context, backupFile: File, title: String): Boolean {
        if (!backupFile.exists()) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", backupFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "$title.weanim")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Share WeAnimate Backup").apply {
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }
}
