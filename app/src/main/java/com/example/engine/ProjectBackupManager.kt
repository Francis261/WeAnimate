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

    fun importProjectBackup(
        context: Context,
        uri: Uri,
        fillsDir: File,
        mediaDir: File,
        audioDir: File,
    ): ProjectData? {
        fillsDir.mkdirs()
        mediaDir.mkdirs()
        audioDir.mkdirs()

        var jsonText: String? = null
        val entryToLocalPath = HashMap<String, String>()

        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ZipInputStream(BufferedInputStream(stream)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val name = entry.name
                        // Zip Slip guard
                        if (!entry.isDirectory && !name.contains("..")) {
                            if (name == "project.json") {
                                jsonText = zis.readBytes().toString(Charsets.UTF_8)
                            } else if (name.startsWith("assets/")) {
                                val fileName = File(name).name
                                val destDir = when {
                                    fileName.startsWith("fill_") -> fillsDir
                                    fileName.startsWith("audio_") -> audioDir
                                    else -> mediaDir
                                }
                                val uniqueDest = File(destDir, "${UUID.randomUUID()}_$fileName")
                                FileOutputStream(uniqueDest).use { out -> zis.copyTo(out) }
                                entryToLocalPath[name] = uniqueDest.absolutePath
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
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

    fun shareBackupFile(context: Context, backupFile: File, title: String) {
        if (!backupFile.exists()) return
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", backupFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "$title.weanim")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share WeAnimate Backup"))
    }
}
