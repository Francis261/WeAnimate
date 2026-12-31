package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.example.data.local.AppDatabase
import com.example.data.local.ExportedMovieEntity
import com.example.data.local.ProjectEntity
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.ExportFormat
import com.example.data.model.ExportedMovie
import com.example.data.model.ProjectData
import com.example.data.model.ProjectSummary
import com.example.data.sample.StarterProjects
import com.example.engine.CanvasRenderer
import com.example.ui.theme.ArtistPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class AnimationRepository(private val context: Context) {

    private val db = AppDatabase.getInstance(context)
    private val projectDao = db.projectDao()
    private val movieDao = db.exportedMovieDao()
    private val prefs = context.getSharedPreferences("weanimate_prefs", Context.MODE_PRIVATE)

    private val projectsDir: File = File(context.filesDir, "projects").apply { mkdirs() }
    private val thumbsDir: File = File(context.filesDir, "thumbs").apply { mkdirs() }
    val mediaDir: File = File(context.filesDir, "media").apply { mkdirs() }
    val fillsDir: File = File(context.filesDir, "fills").apply { mkdirs() }
    val audioDir: File = File(context.filesDir, "audio").apply { mkdirs() }
    val backupsDir: File = File(context.filesDir, "backups").apply { mkdirs() }
    val exportsDir: File = File(context.filesDir, "exports").apply { mkdirs() }
    private val symbolsFile: File = File(context.filesDir, "symbols/symbols.json").apply {
        parentFile?.mkdirs()
    }

    val projectSummaries: Flow<List<ProjectSummary>> = projectDao.observeAll().map { list ->
        list.map { it.toSummary() }
    }

    val exportedMovies: Flow<List<ExportedMovie>> = movieDao.observeAll().map { list ->
        list.mapNotNull { entity ->
            val fmt = runCatching { ExportFormat.valueOf(entity.format) }.getOrDefault(ExportFormat.MP4)
            ExportedMovie(
                id = entity.id,
                projectId = entity.projectId,
                title = entity.title,
                format = fmt,
                filePath = entity.filePath,
                thumbnailPath = entity.thumbnailPath,
                width = entity.width,
                height = entity.height,
                fps = entity.fps,
                frameCount = entity.frameCount,
                fileSizeBytes = entity.fileSizeBytes,
                createdAt = entity.createdAt,
            )
        }
    }

    fun getCustomPalette(): List<Long> {
        val raw = prefs.getString("custom_palette", null) ?: return ArtistPalette
        val parsed = raw.split(",").mapNotNull { it.toLongOrNull() }
        return if (parsed.isEmpty()) ArtistPalette else parsed
    }

    fun saveCustomPalette(colors: List<Long>) {
        prefs.edit().putString("custom_palette", colors.distinct().take(24).joinToString(",")).apply()
    }

    fun getFavoriteBrushes(): List<com.example.data.model.BrushStyle> {
        val raw = prefs.getString("favorite_brushes", null)
            ?: return com.example.engine.BrushEngine.defaultFavoriteBrushes
        if (raw.isBlank()) return emptyList()
        return raw.split(",")
            .mapNotNull { name -> runCatching { com.example.data.model.BrushStyle.valueOf(name) }.getOrNull() }
            .distinct()
    }

    fun saveFavoriteBrushes(brushes: List<com.example.data.model.BrushStyle>) {
        prefs.edit().putString("favorite_brushes", brushes.distinct().joinToString(",") { it.name }).apply()
    }

    fun getRecentBrushes(): List<com.example.data.model.BrushStyle> {
        val raw = prefs.getString("recent_brushes", null)
            ?: return com.example.engine.BrushEngine.defaultRecentBrushes
        if (raw.isBlank()) return com.example.engine.BrushEngine.defaultRecentBrushes
        val parsed = raw.split(",")
            .mapNotNull { name -> runCatching { com.example.data.model.BrushStyle.valueOf(name) }.getOrNull() }
            .distinct()
            .take(16)
        return parsed.ifEmpty { com.example.engine.BrushEngine.defaultRecentBrushes }
    }

    fun saveRecentBrushes(brushes: List<com.example.data.model.BrushStyle>) {
        prefs.edit().putString("recent_brushes", brushes.distinct().take(16).joinToString(",") { it.name }).apply()
    }

    fun getCustomBrushPresets(): List<com.example.data.model.CustomBrushPreset> {
        val raw = prefs.getString("custom_brush_presets", null) ?: return emptyList()
        return AnimationJsonSerializer.brushPresetsFromJson(raw)
    }

    fun saveCustomBrushPresets(presets: List<com.example.data.model.CustomBrushPreset>) {
        prefs.edit().putString(
            "custom_brush_presets",
            AnimationJsonSerializer.brushPresetsToJson(presets.take(48)),
        ).apply()
    }

    fun isStylusOnlyMode(): Boolean = prefs.getBoolean("stylus_only_mode", false)

    fun setStylusOnlyMode(enabled: Boolean) {
        prefs.edit().putBoolean("stylus_only_mode", enabled).apply()
    }

    fun getPressureCurve(): Float = prefs.getFloat("pressure_curve", 1f).coerceIn(0.5f, 2.0f)

    fun setPressureCurve(curve: Float) {
        prefs.edit().putFloat("pressure_curve", curve.coerceIn(0.5f, 2.0f)).apply()
    }

    fun isAudioScrubEnabled(): Boolean = prefs.getBoolean("audio_scrub_enabled", false)

    fun setAudioScrubEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("audio_scrub_enabled", enabled).apply()
    }

    fun loadSymbols(): List<com.example.data.model.SymbolItem> {
        if (!symbolsFile.exists()) return emptyList()
        return runCatching {
            AnimationJsonSerializer.symbolsFromJson(symbolsFile.readText())
        }.getOrDefault(emptyList())
    }

    fun saveSymbols(symbols: List<com.example.data.model.SymbolItem>) {
        runCatching {
            symbolsFile.parentFile?.mkdirs()
            symbolsFile.writeText(AnimationJsonSerializer.symbolsToJson(symbols))
        }
    }

    // Wave 6: Project Folders & Organization
    fun loadFolders(): List<String> {
        val raw = prefs.getString("project_folders", null) ?: return listOf("Favorites", "Cycles", "Shorts")
        return raw.split("||").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    fun saveFolders(folders: List<String>) {
        prefs.edit().putString("project_folders", folders.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("||")).apply()
    }

    fun loadProjectFolderMap(): Map<String, String> {
        val raw = prefs.getString("project_folder_map", null) ?: return emptyMap()
        return buildMap {
            for (entry in raw.split(";;")) {
                val sep = entry.indexOf('=')
                if (sep > 0) {
                    put(entry.substring(0, sep), entry.substring(sep + 1))
                }
            }
        }
    }

    fun assignProjectFolder(projectId: String, folderName: String?) {
        val map = loadProjectFolderMap().toMutableMap()
        if (folderName.isNullOrBlank()) map.remove(projectId) else map[projectId] = folderName
        val serialized = map.entries.joinToString(";;") { "${it.key}=${it.value}" }
        prefs.edit().putString("project_folder_map", serialized).apply()
    }

    // Wave 7: Named Palette Sets
    fun loadPaletteSets(): List<com.example.data.model.PaletteSet> {
        val raw = prefs.getString("saved_palette_sets", null) ?: return emptyList()
        return AnimationJsonSerializer.paletteSetsFromJson(raw)
    }

    fun savePaletteSets(sets: List<com.example.data.model.PaletteSet>) {
        prefs.edit().putString("saved_palette_sets", AnimationJsonSerializer.paletteSetsToJson(sets)).apply()
    }

    suspend fun ensureStarterProjectsSeeded() = withContext(Dispatchers.IO) {
        if (projectDao.count() > 0) return@withContext
        val starters = StarterProjects.allStarters()
        for (project in starters) {
            saveProject(project)
        }
    }

    suspend fun loadProject(projectId: String): ProjectData? = withContext(Dispatchers.IO) {
        val entity = projectDao.getById(projectId) ?: return@withContext null
        val file = File(entity.dataFilePath)
        if (!file.exists()) return@withContext null
        runCatching {
            AnimationJsonSerializer.fromJson(file.readText())
        }.getOrNull()
    }

    suspend fun saveProject(project: ProjectData, generateThumbnail: Boolean = true): Unit =
        withContext(Dispatchers.IO) {
            require(project.id.matches(Regex("^[a-zA-Z0-9_-]{1,120}$"))) {
                "Invalid project ID for persistence."
            }
            val dataFile = File(projectsDir, "${project.id}.json")
            val dataTmp = File(projectsDir, "${project.id}.json.tmp")
            try {
                dataTmp.writeText(AnimationJsonSerializer.toJson(project))
                if (!dataTmp.renameTo(dataFile)) {
                    dataTmp.copyTo(dataFile, overwrite = true)
                    dataTmp.delete()
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                runCatching { dataTmp.delete() }
                throw ce
            } catch (t: Throwable) {
                runCatching { dataTmp.delete() }
                throw t
            }

            val thumbFile = File(thumbsDir, "${project.id}.png")
            if (generateThumbnail) {
                val thumbTmp = File(thumbsDir, "${project.id}.png.tmp")
                val thumbW = if (project.aspectRatio >= 1f) 360 else (360f * project.aspectRatio).toInt()
                val thumbH = if (project.aspectRatio >= 1f) (360f / project.aspectRatio).toInt() else 360
                val previewIdx = (project.frameCount / 3).coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
                val bmp = CanvasRenderer.renderProjectFrameToBitmap(
                    project = project,
                    frameIndex = previewIdx,
                    width = thumbW,
                    height = thumbH,
                    includeOnionSkin = false,
                    includeGrid = project.showGrid && project.layers.all { l ->
                        l.backgroundGradientTopArgb == null && l.staticImagePath == null
                    },
                )
                try {
                    FileOutputStream(thumbTmp).use { out ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 90, out)
                    }
                    if (!thumbTmp.renameTo(thumbFile)) {
                        thumbTmp.copyTo(thumbFile, overwrite = true)
                        thumbTmp.delete()
                    }
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    runCatching { thumbTmp.delete() }
                    throw ce
                } catch (t: Throwable) {
                    runCatching { thumbTmp.delete() }
                    throw t
                } finally {
                    bmp.recycle()
                }
            }

            projectDao.upsert(
                ProjectEntity(
                    id = project.id,
                    title = project.title,
                    fps = project.fps,
                    frameCount = project.frameCount,
                    aspectRatio = project.aspectRatio,
                    backgroundColorArgb = project.backgroundColorArgb,
                    dataFilePath = dataFile.absolutePath,
                    thumbnailPath = if (thumbFile.exists()) thumbFile.absolutePath else null,
                    updatedAt = project.updatedAt,
                    createdAt = project.createdAt,
                )
            )
        }

    suspend fun renameProject(projectId: String, newTitle: String) = withContext(Dispatchers.IO) {
        val trimmed = newTitle.trim().ifBlank { return@withContext }
        val loaded = loadProject(projectId)
        val now = System.currentTimeMillis()
        if (loaded != null) {
            saveProject(loaded.copy(title = trimmed, updatedAt = now), generateThumbnail = false)
        } else {
            projectDao.rename(projectId, trimmed, now)
        }
    }

    suspend fun duplicateProject(projectId: String): ProjectData? = withContext(Dispatchers.IO) {
        val original = loadProject(projectId) ?: return@withContext null
        val now = System.currentTimeMillis()
        val copy = original.copy(
            id = UUID.randomUUID().toString(),
            title = "${original.title} Copy",
            createdAt = now,
            updatedAt = now,
        )
        saveProject(copy, generateThumbnail = true)
        copy
    }

    suspend fun deleteProject(projectId: String) = withContext(Dispatchers.IO) {
        projectDao.deleteById(projectId)
        File(projectsDir, "$projectId.json").delete()
        File(thumbsDir, "$projectId.png").delete()
    }

    suspend fun recordExportedMovie(movie: ExportedMovie) = withContext(Dispatchers.IO) {
        movieDao.upsert(
            ExportedMovieEntity(
                id = movie.id,
                projectId = movie.projectId,
                title = movie.title,
                format = movie.format.name,
                filePath = movie.filePath,
                thumbnailPath = movie.thumbnailPath,
                width = movie.width,
                height = movie.height,
                fps = movie.fps,
                frameCount = movie.frameCount,
                fileSizeBytes = movie.fileSizeBytes,
                createdAt = movie.createdAt,
            )
        )
    }

    suspend fun deleteExportedMovie(movie: ExportedMovie) = withContext(Dispatchers.IO) {
        movieDao.deleteById(movie.id)
        File(movie.filePath).delete()
        movie.thumbnailPath?.let { File(it).delete() }
    }

    suspend fun copyPickedImageToMedia(uri: Uri, prefix: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
            val ext = when {
                "png" in mime -> "png"
                "webp" in mime -> "webp"
                else -> "jpg"
            }
            val dest = File(mediaDir, "${prefix}_${UUID.randomUUID()}.$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            }
            if (dest.exists() && dest.length() > 0) dest.absolutePath else null
        }.getOrNull()
    }

    suspend fun saveBitmapAsMediaPng(bitmap: android.graphics.Bitmap, prefix: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val dest = File(mediaDir, "${prefix}_${UUID.randomUUID()}.png")
            FileOutputStream(dest).use { out ->
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            }
            if (dest.exists() && dest.length() > 0) dest.absolutePath else null
        }.getOrNull()
    }

    private fun ProjectEntity.toSummary() = ProjectSummary(
        id = id,
        title = title,
        fps = fps,
        frameCount = frameCount,
        aspectRatio = aspectRatio,
        backgroundColorArgb = backgroundColorArgb,
        thumbnailPath = thumbnailPath,
        updatedAt = updatedAt,
        createdAt = createdAt,
    )
}
