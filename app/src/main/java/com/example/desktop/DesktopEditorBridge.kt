package com.example.desktop

import android.content.Context
import android.graphics.Bitmap
import com.example.ai.artist.AiArtistRunMode
import com.example.ai.artist.director.AiAnimationDirector
import com.example.data.model.BrushStyle
import com.example.data.model.CanvasPreset
import com.example.data.model.DrawingTool
import com.example.data.model.EnhancePreset
import com.example.data.model.ExportFormat
import com.example.data.model.ExportResolution
import com.example.data.model.FillMode
import com.example.data.model.LayerBlendMode
import com.example.data.model.LayerEffectConfig
import com.example.data.model.LayerRigConfig
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import com.example.data.model.SymmetryMode
import com.example.data.repository.AnimationRepository
import com.example.data.sample.StarterProjects
import com.example.engine.CanvasRenderer
import com.example.engine.SvgAndGameExportEngine
import com.example.viewmodel.EditorUiState
import com.example.viewmodel.EditorViewModel
import com.example.viewmodel.ExportUiState
import com.example.viewmodel.pauseResumeAiArtist
import com.example.viewmodel.setAiArtistRunMode
import com.example.viewmodel.startAutonomousAiArtist
import com.example.viewmodel.stopAiArtist
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Authoritative command bridge mapping authenticated Desktop Connect requests
 * directly onto WeAnimate's real native [EditorViewModel], [AnimationRepository],
 * [CanvasRenderer], Export engines, and Native AI Artist pipeline.
 *
 * No competing animation engine, storage format, or mock AI pipeline is created here.
 * Secrets and API keys are never exposed in serialized state or responses.
 */
class DesktopEditorBridge(
    private val context: Context?,
    private val repositoryProvider: () -> AnimationRepository?,
    private val editorViewModelProvider: () -> EditorViewModel?,
    private val onOpenProjectRequested: ((String) -> Unit)? = null,
    private val onStatusChangedCallback: () -> Unit = {},
    private val onClientAuthCallback: (String, DesktopSessionInfo) -> Unit = { _, _ -> },
    private val assetLoaderOverride: ((String) -> Pair<String, ByteArray>?)? = null,
    private val exportsDirOverride: File? = null,
    private val thumbsDirOverride: File? = null,
) : DesktopServerBackend {

    override fun loadStaticAsset(relativePath: String): Pair<String, ByteArray>? {
        assetLoaderOverride?.let { return it(relativePath) }
        val ctx = context ?: return null
        return runCatching {
            ctx.assets.open("desktop/$relativePath").use { input ->
                DesktopConnectServer.guessMimeType(relativePath) to input.readBytes()
            }
        }.getOrNull()
    }

    override fun resolveExportFile(fileName: String): File? {
        val baseDir = exportsDirOverride ?: repositoryProvider()?.exportsDir ?: return null
        return DesktopSecurityManager.resolveSafeChild(baseDir, fileName)
    }

    override fun resolveProjectThumbnail(projectId: String): File? {
        val baseDir = thumbsDirOverride
            ?: context?.let { File(it.filesDir, "thumbs") }
            ?: return null
        return DesktopSecurityManager.resolveSafeChild(baseDir, "$projectId.png")
    }

    override fun onStatusChanged() = onStatusChangedCallback()

    override fun onClientAuthenticated(clientId: String, session: DesktopSessionInfo) {
        onClientAuthCallback(clientId, session)
    }

    override suspend fun buildInitialState(session: DesktopSessionInfo): JSONObject {
        val vm = editorViewModelProvider()
        val repo = repositoryProvider()
        val uiState = vm?.uiState?.value
        val projectsArr = buildProjectsJsonArray(repo)
        val moviesArr = buildMoviesJsonArray(repo)
        return JSONObject()
            .put("session", session.toJson())
            .put("hasEditor", vm != null)
            .put("editor", if (uiState != null) serializeEditorState(uiState) else JSONObject.NULL)
            .put("projects", projectsArr)
            .put("exports", moviesArr)
            .put("catalog", buildStaticCatalog())
    }

    override suspend fun handleImageUpload(
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        session: DesktopSessionInfo,
    ): DesktopCommandResponse {
        val repo = repositoryProvider()
        val vm = editorViewModelProvider()
        if (repo == null || vm == null || vm.uiState.value.project == null) {
            return DesktopCommandResponse(
                id = "upload",
                command = "asset.upload_image",
                ok = false,
                message = "Open a project on Android before uploading images.",
                errorCode = DesktopErrorCode.NO_PROJECT,
            )
        }
        val ext = when (mimeType) {
            "image/jpeg" -> "jpg"
            "image/webp" -> "webp"
            else -> "png"
        }
        val savedName = "desk_${UUID.randomUUID().toString().replace("-", "").take(12)}.$ext"
        val destFile = DesktopSecurityManager.resolveSafeChild(repo.mediaDir, savedName)
            ?: return DesktopCommandResponse(
                id = "upload",
                command = "asset.upload_image",
                ok = false,
                message = "Rejected invalid upload destination.",
                errorCode = DesktopErrorCode.PATH_REJECTED,
            )
        withContext(Dispatchers.IO) {
            destFile.parentFile?.mkdirs()
            FileOutputStream(destFile).use { it.write(bytes) }
        }
        val displayName = fileName.substringBeforeLast('.').replace('_', ' ').take(24).ifBlank { "Image" }
        var layerAdded = false
        try {
            withContext(Dispatchers.Main) {
                if (vm.uiState.value.project != null) {
                    vm.addDesktopUploadedImageLayer(destFile.absolutePath, displayName)
                    layerAdded = vm.uiState.value.project?.layers?.any { it.staticImagePath == destFile.absolutePath } == true
                }
            }
        } catch (ce: CancellationException) {
            runCatching { destFile.delete() }
            throw ce
        } catch (t: Throwable) {
            runCatching { destFile.delete() }
            return DesktopCommandResponse(
                id = "upload",
                command = "asset.upload_image",
                ok = false,
                message = t.message ?: "Failed to add uploaded image layer.",
                errorCode = DesktopErrorCode.INTERNAL_ERROR,
            )
        }
        if (!layerAdded) {
            runCatching { destFile.delete() }
            return DesktopCommandResponse(
                id = "upload",
                command = "asset.upload_image",
                ok = false,
                message = "Active project closed before image layer could be added.",
                errorCode = DesktopErrorCode.NO_PROJECT,
            )
        }
        return DesktopCommandResponse(
            id = "upload",
            command = "asset.upload_image",
            ok = true,
            message = "Added \"$displayName\" as a new image layer.",
            revision = vm.uiState.value.revision,
            data = JSONObject().put("layerName", displayName),
        )
    }

    override suspend fun handleCommand(
        request: DesktopCommandRequest,
        session: DesktopSessionInfo,
    ): DesktopCommandResponse {
        val cmd = request.command.lowercase()
        val p = request.params
        val vm = editorViewModelProvider()
        val repo = repositoryProvider()

        // Project list / create / open commands work even from HomeScreen
        when (cmd) {
            "state.get" -> {
                return ok(request, vm, "State synced.", buildInitialState(session))
            }
            "project.list" -> {
                return ok(request, vm, "Listed projects.", JSONObject().put("projects", buildProjectsJsonArray(repo)))
            }
            "project.create" -> {
                if (repo == null) return err(request, DesktopErrorCode.INTERNAL_ERROR, "Repository unavailable.")
                val title = p.optString("title", "Untitled Desktop").trim().take(48).ifBlank { "Untitled Desktop" }
                val fps = p.optInt("fps", 12).coerceIn(1, 60)
                val frames = p.optInt("frameCount", 8).coerceIn(1, 120)
                val presetName = p.optString("preset", CanvasPreset.LANDSCAPE.name)
                val preset = runCatching { CanvasPreset.valueOf(presetName) }.getOrDefault(CanvasPreset.LANDSCAPE)
                val bgColor = parseColorArgb(p.optString("backgroundColor", "#FFFFFF"), 0xFFFFFFFFL)
                val created = StarterProjects.createBlankProject(
                    title = title,
                    fps = fps,
                    aspectRatio = preset.aspectRatio,
                    backgroundColorArgb = bgColor,
                    frameCount = frames,
                )
                repo.saveProject(created, generateThumbnail = true)
                withContext(Dispatchers.Main) {
                    if (onOpenProjectRequested != null) {
                        onOpenProjectRequested.invoke(created.id)
                    } else {
                        vm?.openProject(created.id)
                    }
                }
                val loaded = if (vm != null) awaitProjectLoaded(vm, created.id) else true
                return ok(
                    request,
                    vm,
                    if (loaded) "Created project \"$title\"." else "Created project \"$title\" (loading on Android).",
                    JSONObject()
                        .put("projectId", created.id)
                        .put("loaded", loaded)
                        .put("projects", buildProjectsJsonArray(repo)),
                )
            }
            "project.open" -> {
                val projectId = p.optString("projectId", "").trim()
                if (!projectId.matches(Regex("^[a-zA-Z0-9_-]{1,80}$"))) {
                    return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Invalid project ID.")
                }
                val exists = repo?.loadProject(projectId) != null
                if (!exists) return err(request, DesktopErrorCode.NOT_FOUND, "Project not found.")
                withContext(Dispatchers.Main) {
                    if (onOpenProjectRequested != null) {
                        onOpenProjectRequested.invoke(projectId)
                    } else {
                        vm?.openProject(projectId)
                    }
                }
                val loaded = if (vm != null) awaitProjectLoaded(vm, projectId) else true
                return ok(
                    request,
                    vm,
                    if (loaded) "Opened project." else "Opening project on Android.",
                    JSONObject().put("projectId", projectId).put("loaded", loaded),
                )
            }
            "export.list" -> {
                return ok(request, vm, "Listed exports.", JSONObject().put("exports", buildMoviesJsonArray(repo)))
            }
        }

        // All remaining commands act directly on the live EditorViewModel & active ProjectData
        if (vm == null) return err(request, DesktopErrorCode.NO_PROJECT, "Editor is not active.")
        val state = vm.uiState.value
        val project = state.project
            ?: return err(request, DesktopErrorCode.NO_PROJECT, "Open a project on Android or select one from Projects.")

        return when (cmd) {
            "project.save" -> {
                val saveResult = withContext(Dispatchers.Main) {
                    vm.saveCurrentProjectSuspending(generateThumbnail = true)
                }
                if (saveResult.isSuccess) {
                    ok(request, vm, "Project saved.", JSONObject().put("savedAtMs", System.currentTimeMillis()))
                } else {
                    val reason = saveResult.exceptionOrNull()?.message ?: "Failed to persist project."
                    err(request, DesktopErrorCode.INTERNAL_ERROR, reason)
                }
            }

            "project.update_settings" -> {
                val title = if (p.has("title")) p.optString("title").trim().take(48).ifBlank { null } else null
                val fps = if (p.has("fps")) p.optInt("fps", project.fps).coerceIn(1, 60) else null
                val bg = if (p.has("backgroundColor")) parseColorArgb(p.optString("backgroundColor"), project.backgroundColorArgb) else null
                val grid = if (p.has("showGrid")) p.optBoolean("showGrid", project.showGrid) else null
                withContext(Dispatchers.Main) { vm.updateProjectSettings(title, fps, bg, grid) }
                ok(request, vm, "Updated project settings.")
            }

            "undo" -> {
                withContext(Dispatchers.Main) { vm.undo() }
                ok(request, vm, "Undid last action.")
            }

            "redo" -> {
                withContext(Dispatchers.Main) { vm.redo() }
                ok(request, vm, "Redid action.")
            }

            "tool.set" -> {
                val toolName = p.optString("tool", "").uppercase()
                val tool = runCatching { DrawingTool.valueOf(toolName) }.getOrNull()
                    ?: return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Unsupported tool \"$toolName\".")
                withContext(Dispatchers.Main) { vm.selectTool(tool) }
                ok(request, vm, "Tool: ${tool.label}.")
            }

            "brush.set" -> {
                val style = if (p.has("style")) {
                    val raw = p.optString("style").uppercase()
                    runCatching { BrushStyle.valueOf(raw) }.getOrNull()
                        ?: return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Unsupported brush style \"$raw\".")
                } else null
                val shapeKind = if (p.has("shapeKind")) {
                    val raw = p.optString("shapeKind").uppercase()
                    runCatching { ShapeKind.valueOf(raw) }.getOrNull()
                        ?: return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Unsupported shape kind \"$raw\".")
                } else null
                val fillMode = if (p.has("fillMode")) {
                    val raw = p.optString("fillMode").uppercase()
                    runCatching { FillMode.valueOf(raw) }.getOrNull()
                        ?: return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Unsupported fill mode \"$raw\".")
                } else null
                val symmetry = if (p.has("symmetry")) {
                    val raw = p.optString("symmetry").uppercase()
                    runCatching { SymmetryMode.valueOf(raw) }.getOrNull()
                        ?: return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Unsupported symmetry mode \"$raw\".")
                } else null
                val sizeNorm = if (p.has("sizeNorm")) {
                    val v = p.optDouble("sizeNorm", Double.NaN).toFloat()
                    if (!v.isFinite()) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Invalid brush size.")
                    v.coerceIn(0.002f, 0.25f)
                } else null
                val opacity = if (p.has("opacity")) {
                    val v = p.optDouble("opacity", Double.NaN).toFloat()
                    if (!v.isFinite()) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Invalid brush opacity.")
                    v.coerceIn(0.05f, 1f)
                } else null
                val stabilizer = if (p.has("stabilizer")) {
                    val v = p.optDouble("stabilizer", Double.NaN).toFloat()
                    if (!v.isFinite()) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Invalid stabilizer value.")
                    v.coerceIn(0f, 1f)
                } else null
                withContext(Dispatchers.Main) {
                    style?.let { vm.setBrushStyle(it) }
                    if (p.has("color")) {
                        vm.setBrushColor(parseColorArgb(p.optString("color"), state.brushColorArgb))
                    }
                    sizeNorm?.let { vm.setBrushSize(it) }
                    opacity?.let { vm.setBrushOpacity(it) }
                    stabilizer?.let { vm.setBrushStabilizer(it) }
                    shapeKind?.let { vm.setShapeKind(it) }
                    if (p.has("shapeFilled")) {
                        vm.setShapeFilled(p.optBoolean("shapeFilled", state.shapeFilled))
                    }
                    fillMode?.let { vm.setFillMode(it) }
                    if (p.has("fillTolerance")) {
                        vm.setFillTolerance(p.optInt("fillTolerance", state.fillTolerance))
                    }
                    symmetry?.let { vm.setSymmetryMode(it) }
                }
                ok(request, vm, "Updated brush settings.")
            }

            "view.toggle_onion" -> {
                withContext(Dispatchers.Main) { vm.toggleOnionSkinQuick() }
                ok(request, vm, "Toggled onion skin.")
            }

            "view.toggle_grid" -> {
                withContext(Dispatchers.Main) { vm.toggleGrid() }
                ok(request, vm, "Toggled grid.")
            }

            "view.toggle_flip_h" -> {
                withContext(Dispatchers.Main) { vm.toggleFlipHorizontal() }
                ok(request, vm, "Toggled horizontal flip.")
            }

            "view.set_onion" -> {
                withContext(Dispatchers.Main) {
                    vm.updateOnionSkin { cur ->
                        cur.copy(
                            enabled = if (p.has("enabled")) p.optBoolean("enabled", cur.enabled) else cur.enabled,
                            prevFrames = if (p.has("prevFrames")) p.optInt("prevFrames", cur.prevFrames).coerceIn(0, 5) else cur.prevFrames,
                            nextFrames = if (p.has("nextFrames")) p.optInt("nextFrames", cur.nextFrames).coerceIn(0, 5) else cur.nextFrames,
                            opacity = if (p.has("opacity")) p.optDouble("opacity", cur.opacity.toDouble()).toFloat().coerceIn(0.05f, 0.9f) else cur.opacity,
                        )
                    }
                }
                ok(request, vm, "Updated onion skin.")
            }

            "canvas.draw_stroke" -> {
                val activeLayer = project.layers.getOrNull(state.activeLayerIndex)
                    ?: return err(request, DesktopErrorCode.NOT_FOUND, "No active layer.")
                if (activeLayer.isLocked) {
                    return err(request, DesktopErrorCode.LOCKED_LAYER, "Layer \"${activeLayer.name}\" is locked.")
                }
                val ptsArr = p.optJSONArray("points")
                if (ptsArr == null || ptsArr.length() == 0) {
                    return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Missing stroke points.")
                }
                if (ptsArr.length() > 4000) {
                    return err(request, DesktopErrorCode.PAYLOAD_TOO_LARGE, "Too many points in single stroke (max 4000).")
                }
                val points = ArrayList<NormalizedPoint>(ptsArr.length())
                for (i in 0 until ptsArr.length()) {
                    val item = ptsArr.optJSONObject(i)
                        ?: return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Invalid point at $i.")
                    val x = item.optDouble("x", Double.NaN).toFloat()
                    val y = item.optDouble("y", Double.NaN).toFloat()
                    val pressure = item.optDouble("p", 0.5).toFloat().coerceIn(0.05f, 1.5f)
                    if (!x.isFinite() || !y.isFinite()) {
                        return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Non-finite coordinate at $i.")
                    }
                    points.add(NormalizedPoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f), pressure))
                }
                if (points.size == 1) {
                    val first = points[0]
                    points.add(NormalizedPoint((first.x + 0.0008f).coerceIn(0f, 1f), first.y, first.pressure))
                }
                val isEraser = p.optBoolean("isEraser", state.activeTool == DrawingTool.ERASER)
                val style = runCatching { BrushStyle.valueOf(p.optString("brushStyle", state.brushStyle.name).uppercase()) }
                    .getOrDefault(state.brushStyle)
                val color = if (p.has("color")) parseColorArgb(p.optString("color"), state.brushColorArgb) else state.brushColorArgb
                val sizeNorm = p.optDouble("sizeNorm", state.brushSizeNorm.toDouble()).toFloat().coerceIn(0.003f, 0.1f)
                val opacity = p.optDouble("opacity", state.brushOpacity.toDouble()).toFloat().coerceIn(0.05f, 1f)
                val element = StrokeElement(
                    points = points,
                    colorArgb = if (isEraser) 0xFFFFFFFFL else color,
                    strokeWidthNorm = sizeNorm,
                    opacity = if (isEraser) 1f else opacity,
                    brushStyle = style,
                    isEraser = isEraser,
                    creationSource = "desktop_connect",
                    createdAtMs = System.currentTimeMillis(),
                )
                withContext(Dispatchers.Main) { vm.addStroke(element) }
                ok(request, vm, if (isEraser) "Erased stroke." else "Drew stroke.", JSONObject().put("elementId", element.id))
            }

            "canvas.add_shape" -> {
                val activeLayer = project.layers.getOrNull(state.activeLayerIndex)
                    ?: return err(request, DesktopErrorCode.NOT_FOUND, "No active layer.")
                if (activeLayer.isLocked) {
                    return err(request, DesktopErrorCode.LOCKED_LAYER, "Layer \"${activeLayer.name}\" is locked.")
                }
                val kind = runCatching { ShapeKind.valueOf(p.optString("shapeKind", state.shapeKind.name).uppercase()) }
                    .getOrDefault(state.shapeKind)
                val x1 = p.optDouble("x1", Double.NaN).toFloat()
                val y1 = p.optDouble("y1", Double.NaN).toFloat()
                val x2 = p.optDouble("x2", Double.NaN).toFloat()
                val y2 = p.optDouble("y2", Double.NaN).toFloat()
                if (!x1.isFinite() || !y1.isFinite() || !x2.isFinite() || !y2.isFinite()) {
                    return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Invalid shape bounds.")
                }
                val color = if (p.has("color")) parseColorArgb(p.optString("color"), state.brushColorArgb) else state.brushColorArgb
                val filled = p.optBoolean("filled", state.shapeFilled)
                val sizeNorm = p.optDouble("sizeNorm", state.brushSizeNorm.toDouble()).toFloat().coerceIn(0.003f, 0.08f)
                val opacity = p.optDouble("opacity", state.brushOpacity.toDouble()).toFloat().coerceIn(0.05f, 1f)
                val element = StrokeElement(
                    points = listOf(
                        NormalizedPoint(x1.coerceIn(0f, 1f), y1.coerceIn(0f, 1f)),
                        NormalizedPoint(x2.coerceIn(0f, 1f), y2.coerceIn(0f, 1f)),
                    ),
                    colorArgb = color,
                    strokeWidthNorm = sizeNorm,
                    opacity = opacity,
                    shapeKind = kind,
                    shapeFilled = filled,
                    creationSource = "desktop_connect",
                    createdAtMs = System.currentTimeMillis(),
                )
                withContext(Dispatchers.Main) { vm.addStroke(element) }
                ok(request, vm, "Added ${kind.label}.", JSONObject().put("elementId", element.id))
            }

            "canvas.fill_tap" -> {
                val x = p.optDouble("x", Double.NaN).toFloat()
                val y = p.optDouble("y", Double.NaN).toFloat()
                if (!x.isFinite() || !y.isFinite()) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Invalid fill coordinate.")
                val fillRes = withContext(Dispatchers.Main) { vm.fillTapSuspending(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f)) }
                if (fillRes.isSuccess) {
                    ok(request, vm, "Applied fill.")
                } else {
                    val msg = fillRes.exceptionOrNull()?.message ?: "Fill failed."
                    val code = if (msg.contains("locked", ignoreCase = true)) DesktopErrorCode.LOCKED_LAYER else DesktopErrorCode.INTERNAL_ERROR
                    err(request, code, msg)
                }
            }

            "canvas.pick_color" -> {
                val x = p.optDouble("x", Double.NaN).toFloat()
                val y = p.optDouble("y", Double.NaN).toFloat()
                if (!x.isFinite() || !y.isFinite()) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Invalid coordinate.")
                val pickRes = withContext(Dispatchers.Main) { vm.pickColorSuspending(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f)) }
                if (pickRes.isSuccess) {
                    ok(request, vm, "Picked color.", JSONObject().put("color", formatColorHex(pickRes.getOrThrow())))
                } else {
                    err(request, DesktopErrorCode.INTERNAL_ERROR, pickRes.exceptionOrNull()?.message ?: "Color pick failed.")
                }
            }

            "canvas.add_text" -> {
                val text = p.optString("text", "").trim().take(120)
                if (text.isEmpty()) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Text cannot be empty.")
                withContext(Dispatchers.Main) { vm.addTextElement(text) }
                ok(request, vm, "Added text.")
            }

            "canvas.select_at" -> {
                val x = p.optDouble("x", Double.NaN).toFloat()
                val y = p.optDouble("y", Double.NaN).toFloat()
                if (!x.isFinite() || !y.isFinite()) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Invalid selection point.")
                withContext(Dispatchers.Main) { vm.selectStrokeAt(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f)) }
                ok(
                    request,
                    vm,
                    "Selection updated.",
                    JSONObject()
                        .put("selectedElementId", vm.uiState.value.selectedElementId ?: JSONObject.NULL)
                        .put("selectedCount", vm.uiState.value.selectedElementIds.size),
                )
            }

            "canvas.clear_selection" -> {
                withContext(Dispatchers.Main) { vm.clearSelection() }
                ok(request, vm, "Selection cleared.")
            }

            "canvas.move_selected" -> {
                val dx = p.optDouble("dx", 0.0).toFloat()
                val dy = p.optDouble("dy", 0.0).toFloat()
                if (!dx.isFinite() || !dy.isFinite()) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Invalid delta.")
                withContext(Dispatchers.Main) { vm.moveSelectedStroke(dx.coerceIn(-1f, 1f), dy.coerceIn(-1f, 1f)) }
                ok(request, vm, "Moved selection.")
            }

            "canvas.transform_selected" -> {
                val scale = p.optDouble("scale", 1.0).toFloat().coerceIn(0.2f, 5f)
                val rot = p.optDouble("rotateDeg", 0.0).toFloat().coerceIn(-360f, 360f)
                withContext(Dispatchers.Main) { vm.transformSelectedStroke(scale, rot) }
                ok(request, vm, "Transformed selection.")
            }

            "canvas.delete_selected" -> {
                withContext(Dispatchers.Main) { vm.deleteSelectedStroke() }
                ok(request, vm, "Deleted selection.")
            }

            "canvas.duplicate_selected" -> {
                withContext(Dispatchers.Main) { vm.duplicateSelectedStroke() }
                ok(request, vm, "Duplicated selection.")
            }

            "layer.select" -> {
                val idx = p.optInt("index", -1)
                if (idx !in project.layers.indices) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Invalid layer index.")
                withContext(Dispatchers.Main) { vm.selectLayer(idx) }
                ok(request, vm, "Selected layer.")
            }

            "layer.add" -> {
                val name = p.optString("name", "").trim().take(28)
                withContext(Dispatchers.Main) {
                    if (name.isEmpty()) vm.addLayer() else vm.addNamedLayer(name)
                }
                ok(request, vm, "Added layer.")
            }

            "layer.duplicate" -> {
                val idx = p.optInt("index", state.activeLayerIndex)
                if (idx !in project.layers.indices) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Invalid layer index.")
                withContext(Dispatchers.Main) { vm.duplicateLayer(idx) }
                ok(request, vm, "Duplicated layer.")
            }

            "layer.delete" -> {
                val idx = p.optInt("index", state.activeLayerIndex)
                if (idx !in project.layers.indices) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Invalid layer index.")
                if (project.layers.size <= 1) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Cannot delete the last layer.")
                withContext(Dispatchers.Main) { vm.deleteLayer(idx) }
                ok(request, vm, "Deleted layer.")
            }

            "layer.toggle_visibility" -> {
                val idx = p.optInt("index", state.activeLayerIndex)
                if (idx !in project.layers.indices) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Invalid layer index.")
                withContext(Dispatchers.Main) { vm.toggleLayerVisibility(idx) }
                ok(request, vm, "Toggled layer visibility.")
            }

            "layer.toggle_lock" -> {
                val idx = p.optInt("index", state.activeLayerIndex)
                if (idx !in project.layers.indices) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Invalid layer index.")
                withContext(Dispatchers.Main) { vm.toggleLayerLock(idx) }
                ok(request, vm, "Toggled layer lock.")
            }

            "layer.rename" -> {
                val idx = p.optInt("index", state.activeLayerIndex)
                val name = p.optString("name", "").trim().take(28)
                if (idx !in project.layers.indices || name.isEmpty()) {
                    return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Invalid layer index or name.")
                }
                withContext(Dispatchers.Main) { vm.renameLayer(idx, name) }
                ok(request, vm, "Renamed layer.")
            }

            "layer.set_opacity" -> {
                val idx = p.optInt("index", state.activeLayerIndex)
                val rawOpacity = p.optDouble("opacity", 1.0).toFloat()
                if (!rawOpacity.isFinite()) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Invalid layer opacity.")
                val opacity = rawOpacity.coerceIn(0f, 1f)
                if (idx !in project.layers.indices) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Invalid layer index.")
                withContext(Dispatchers.Main) { vm.setLayerOpacity(idx, opacity) }
                ok(request, vm, "Updated layer opacity.")
            }

            "layer.set_blend" -> {
                val idx = p.optInt("index", state.activeLayerIndex)
                val mode = runCatching { LayerBlendMode.valueOf(p.optString("blendMode", "NORMAL").uppercase()) }.getOrNull()
                    ?: return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Unknown blend mode.")
                if (idx !in project.layers.indices) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Invalid layer index.")
                withContext(Dispatchers.Main) { vm.setLayerBlendMode(idx, mode) }
                ok(request, vm, "Updated blend mode.")
            }

            "layer.move" -> {
                val idx = p.optInt("index", -1)
                val delta = p.optInt("delta", 0)
                if (idx !in project.layers.indices || (delta != -1 && delta != 1)) {
                    return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Invalid layer move.")
                }
                withContext(Dispatchers.Main) { vm.moveLayer(idx, delta) }
                ok(request, vm, "Reordered layer.")
            }

            "timeline.select_frame" -> {
                val idx = p.optInt("index", 0).coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
                withContext(Dispatchers.Main) { vm.selectFrame(idx) }
                ok(request, vm, "Frame ${idx + 1}.")
            }

            "timeline.step_frame" -> {
                val delta = p.optInt("delta", 1).coerceIn(-10, 10)
                withContext(Dispatchers.Main) { vm.stepFrame(delta) }
                ok(request, vm, "Stepped frame.")
            }

            "timeline.add_frame" -> {
                withContext(Dispatchers.Main) { vm.addBlankFrameAfterCurrent() }
                ok(request, vm, "Added blank frame.")
            }

            "timeline.duplicate_frame" -> {
                withContext(Dispatchers.Main) { vm.duplicateCurrentFrame() }
                ok(request, vm, "Duplicated frame.")
            }

            "timeline.clear_frame" -> {
                withContext(Dispatchers.Main) { vm.clearActiveLayerOnCurrentFrame() }
                ok(request, vm, "Cleared active layer on current frame.")
            }

            "timeline.delete_frame" -> {
                if (project.frameCount <= 1) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Cannot delete the last frame.")
                withContext(Dispatchers.Main) { vm.deleteCurrentFrame() }
                ok(request, vm, "Deleted frame.")
            }

            "playback.toggle" -> {
                withContext(Dispatchers.Main) { vm.togglePlayback() }
                ok(request, vm, "Toggled playback.")
            }

            "playback.toggle_loop" -> {
                withContext(Dispatchers.Main) { vm.toggleLooping() }
                ok(request, vm, "Toggled loop.")
            }

            "asset.insert_symbol" -> {
                val symId = p.optString("symbolId", "").trim()
                val sym = state.symbols.firstOrNull { it.id == symId }
                    ?: return err(request, DesktopErrorCode.NOT_FOUND, "Asset not found.")
                withContext(Dispatchers.Main) { vm.insertSymbol(sym) }
                ok(request, vm, "Inserted asset \"${sym.name}\".")
            }

            "asset.save_selection" -> {
                val name = p.optString("name", "Desktop Asset").trim().take(24).ifBlank { "Desktop Asset" }
                withContext(Dispatchers.Main) { vm.saveSelectionAsSymbol(name) }
                ok(request, vm, "Saved asset \"$name\".")
            }

            "asset.delete_symbol" -> {
                val symId = p.optString("symbolId", "").trim()
                if (symId.isEmpty()) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Missing symbolId.")
                withContext(Dispatchers.Main) { vm.deleteSymbol(symId) }
                ok(request, vm, "Deleted asset.")
            }

            "export.start" -> {
                val fmt = runCatching { ExportFormat.valueOf(p.optString("format", "GIF").uppercase()) }
                    .getOrDefault(ExportFormat.GIF)
                val res = runCatching { ExportResolution.valueOf(p.optString("resolution", "HD_720").uppercase()) }
                    .getOrDefault(ExportResolution.HD_720)
                val fps = p.optInt("fps", project.fps).coerceIn(1, 60)
                withContext(Dispatchers.Main) {
                    vm.exportAnimation(format = fmt, resolution = res, fps = fps, loopCount = 0)
                }
                ok(request, vm, "Started ${fmt.label} export (rendering in background).", JSONObject().put("status", "rendering"))
            }

            "export.svg_frame" -> {
                val fi = p.optInt("frameIndex", state.currentFrameIndex).coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
                val svg = withContext(Dispatchers.Default) { SvgAndGameExportEngine.exportFrameToSvg(project, fi) }
                ok(request, vm, "Exported SVG frame ${fi + 1}.", JSONObject().put("svg", svg).put("frameIndex", fi))
            }

            "ai.start" -> {
                val prompt = p.optString("prompt", "").trim().take(1200)
                if (prompt.isEmpty()) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Enter an AI Artist prompt.")
                val modeName = p.optString("runMode", state.aiArtistState.runMode.name).uppercase()
                val mode = runCatching { AiArtistRunMode.valueOf(modeName) }.getOrDefault(state.aiArtistState.runMode)
                withContext(Dispatchers.Main) {
                    vm.setAiArtistRunMode(mode)
                    vm.startAutonomousAiArtist(userRequest = prompt, attachFrame = true)
                }
                ok(request, vm, "Started Native AI Artist (running in background).", JSONObject().put("status", "running"))
            }

            "ai.pause_resume" -> {
                withContext(Dispatchers.Main) { vm.pauseResumeAiArtist() }
                ok(request, vm, "Toggled AI Artist pause/resume.")
            }

            "ai.stop" -> {
                withContext(Dispatchers.Main) { vm.stopAiArtist() }
                ok(request, vm, "Stopped AI Artist.")
            }

            // ---- FX Studio & Saved Looks ----
            "fx.set_layer_adjust" -> {
                val idx = p.optInt("layerIndex", state.activeLayerIndex)
                val target = project.layers.getOrNull(idx)
                    ?: return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Layer index out of range.")
                val presetName = p.optString("enhancePreset", "").uppercase()
                val glowColor = p.optString("glowColor", "").takeIf { it.isNotBlank() }
                withContext(Dispatchers.Main) {
                    vm.updateLayerEffects(idx) { cur ->
                        cur.copy(
                            brightness = if (p.has("brightness")) p.optDouble("brightness", cur.brightness.toDouble()).toFloat().coerceIn(-100f, 100f) else cur.brightness,
                            contrast = if (p.has("contrast")) p.optDouble("contrast", cur.contrast.toDouble()).toFloat().coerceIn(0.2f, 2.2f) else cur.contrast,
                            saturation = if (p.has("saturation")) p.optDouble("saturation", cur.saturation.toDouble()).toFloat().coerceIn(0f, 2.2f) else cur.saturation,
                            temperature = if (p.has("temperature")) p.optDouble("temperature", cur.temperature.toDouble()).toFloat().coerceIn(-100f, 100f) else cur.temperature,
                            glowRadius = if (p.has("glowRadius")) p.optDouble("glowRadius", cur.glowRadius.toDouble()).toFloat().coerceIn(0f, 24f) else cur.glowRadius,
                            glowColorArgb = if (glowColor != null) parseColorArgb(glowColor, cur.glowColorArgb) else cur.glowColorArgb,
                            vignette = if (p.has("vignette")) p.optDouble("vignette", cur.vignette.toDouble()).toFloat().coerceIn(0f, 1f) else cur.vignette,
                            chromaticShift = if (p.has("chromaticShift")) p.optDouble("chromaticShift", cur.chromaticShift.toDouble()).toFloat().coerceIn(0f, 1f) else cur.chromaticShift,
                            pixelate = if (p.has("pixelate")) p.optDouble("pixelate", cur.pixelate.toDouble()).toFloat().coerceIn(0f, 1f) else cur.pixelate,
                            enhancePreset = if (presetName.isNotEmpty()) {
                                runCatching { EnhancePreset.valueOf(presetName) }.getOrDefault(cur.enhancePreset)
                            } else {
                                cur.enhancePreset
                            },
                            enhanceStrength = if (p.has("enhanceStrength")) p.optDouble("enhanceStrength", cur.enhanceStrength.toDouble()).toFloat().coerceIn(0f, 1f) else cur.enhanceStrength,
                        )
                    }
                }
                ok(request, vm, "Updated FX on ${target.name}.")
            }

            "fx.reset_layer" -> {
                val idx = p.optInt("layerIndex", state.activeLayerIndex)
                if (idx !in project.layers.indices) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Layer index out of range.")
                withContext(Dispatchers.Main) { vm.updateLayerEffects(idx) { LayerEffectConfig() } }
                ok(request, vm, "Reset layer FX.")
            }

            "fx.apply_preset" -> {
                val presetId = p.optString("presetId", "").trim()
                val preset = state.savedFxPresets.firstOrNull { it.id == presetId }
                    ?: return err(request, DesktopErrorCode.NOT_FOUND, "FX preset not found.")
                withContext(Dispatchers.Main) { vm.applyFxLookFromAssets(preset) }
                ok(request, vm, "Applied FX look \"${preset.name}\".")
            }

            "fx.save_look" -> {
                val name = p.optString("name", "").trim().take(28)
                if (name.isEmpty()) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Enter a look name.")
                val idx = p.optInt("layerIndex", state.activeLayerIndex)
                val layer = project.layers.getOrNull(idx)
                    ?: return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Layer index out of range.")
                withContext(Dispatchers.Main) { vm.saveFxLookToAssets(name, layer.effects) }
                ok(request, vm, "Saved FX look \"$name\" to Assets.")
            }

            // ---- Tracker Tags ----
            "tag.create" -> {
                val name = p.optString("name", "").trim().take(28)
                if (name.isEmpty()) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Enter a tag name.")
                val color = p.optString("color", "").takeIf { it.isNotBlank() }?.let { parseColorArgb(it, 0xFF00E5A3L) }
                var createdId: String? = null
                withContext(Dispatchers.Main) { createdId = vm.createTrackerTag(name, color) }
                if (createdId == null) {
                    return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Could not create tracker tag (may already exist).")
                }
                ok(request, vm, "Created tracker tag \"$name\".", JSONObject().put("tagId", createdId))
            }

            "tag.set_brush" -> {
                val tagId = p.optString("tagId", "").trim().ifEmpty { null }
                if (tagId != null && project.trackerTags.none { it.id == tagId }) {
                    return err(request, DesktopErrorCode.NOT_FOUND, "Tracker tag not found.")
                }
                withContext(Dispatchers.Main) { vm.setActiveBrushTag(tagId) }
                ok(request, vm, if (tagId == null) "Brush tag cleared." else "Brush tracker tag set.")
            }

            "tag.assign_layer" -> {
                val idx = p.optInt("layerIndex", state.activeLayerIndex)
                val tagId = p.optString("tagId", "").trim().ifEmpty { null }
                if (idx !in project.layers.indices) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Layer index out of range.")
                withContext(Dispatchers.Main) { vm.assignLayerTrackerTag(idx, tagId) }
                ok(request, vm, "Updated layer tracker tag.")
            }

            "tag.toggle_skip_export" -> {
                val tagId = p.optString("tagId", "").trim()
                if (project.trackerTags.none { it.id == tagId }) return err(request, DesktopErrorCode.NOT_FOUND, "Tracker tag not found.")
                withContext(Dispatchers.Main) { vm.toggleTrackerTagSkipOnExport(tagId) }
                ok(request, vm, "Toggled tag export visibility.")
            }

            "tag.select_elements" -> {
                val tagId = p.optString("tagId", "").trim()
                if (project.trackerTags.none { it.id == tagId }) return err(request, DesktopErrorCode.NOT_FOUND, "Tracker tag not found.")
                withContext(Dispatchers.Main) { vm.selectElementsByTrackerTag(tagId) }
                ok(request, vm, "Selected tagged elements.")
            }

            "tag.recolor_all" -> {
                val tagId = p.optString("tagId", "").trim()
                val hex = p.optString("color", "#FF1F71")
                if (project.trackerTags.none { it.id == tagId }) return err(request, DesktopErrorCode.NOT_FOUND, "Tracker tag not found.")
                withContext(Dispatchers.Main) { vm.recolorAllByTrackerTag(tagId, parseColorArgb(hex, 0xFFFF1F71L)) }
                ok(request, vm, "Recolored elements carrying tag.")
            }

            "tag.delete" -> {
                val tagId = p.optString("tagId", "").trim()
                if (project.trackerTags.none { it.id == tagId }) return err(request, DesktopErrorCode.NOT_FOUND, "Tracker tag not found.")
                withContext(Dispatchers.Main) { vm.deleteTrackerTag(tagId) }
                ok(request, vm, "Deleted tracker tag.")
            }

            // ---- Rig / IK Pivot Controls ----
            "rig.toggle_overlay" -> {
                withContext(Dispatchers.Main) { vm.toggleRigOverlay() }
                ok(request, vm, "Toggled rig overlay.")
            }

            "rig.update" -> {
                val idx = p.optInt("layerIndex", state.activeLayerIndex)
                val layer = project.layers.getOrNull(idx)
                    ?: return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Layer index out of range.")
                val cur = layer.rigConfig
                val updatedRig = cur.copy(
                    enabled = if (p.has("enabled")) p.optBoolean("enabled", cur.enabled) else cur.enabled,
                    pivotX = if (p.has("pivotX")) p.optDouble("pivotX", cur.pivotX.toDouble()).toFloat().coerceIn(0f, 1f) else cur.pivotX,
                    pivotY = if (p.has("pivotY")) p.optDouble("pivotY", cur.pivotY.toDouble()).toFloat().coerceIn(0f, 1f) else cur.pivotY,
                    jointX = if (p.has("jointX")) p.optDouble("jointX", cur.jointX.toDouble()).toFloat().coerceIn(0f, 1f) else cur.jointX,
                    jointY = if (p.has("jointY")) p.optDouble("jointY", cur.jointY.toDouble()).toFloat().coerceIn(0f, 1f) else cur.jointY,
                    swingStartDeg = if (p.has("swingStartDeg")) p.optDouble("swingStartDeg", cur.swingStartDeg.toDouble()).toFloat().coerceIn(-180f, 180f) else cur.swingStartDeg,
                    swingEndDeg = if (p.has("swingEndDeg")) p.optDouble("swingEndDeg", cur.swingEndDeg.toDouble()).toFloat().coerceIn(-180f, 180f) else cur.swingEndDeg,
                )
                withContext(Dispatchers.Main) { vm.updateLayerRig(idx, updatedRig) }
                ok(request, vm, "Updated rig on ${layer.name}.")
            }

            "rig.bake_swing" -> {
                val idx = p.optInt("layerIndex", state.activeLayerIndex)
                val layer = project.layers.getOrNull(idx)
                    ?: return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Layer index out of range.")
                if (layer.isLocked) return err(request, DesktopErrorCode.LOCKED_LAYER, "Layer is locked.")
                val startFrame = p.optInt("startFrame", 0).coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
                val endFrame = p.optInt("endFrame", (project.frameCount - 1).coerceAtLeast(0)).coerceIn(startFrame, (project.frameCount - 1).coerceAtLeast(0))
                val ease = p.optBoolean("easeInOut", true)
                val pingPong = p.optBoolean("pingPong", true)
                withContext(Dispatchers.Main) {
                    vm.selectLayer(idx)
                    vm.bakeRigSwing(layer.rigConfig.copy(enabled = true), startFrame, endFrame, ease, pingPong)
                }
                ok(request, vm, "Baked rig swing F${startFrame + 1}–F${endFrame + 1}.")
            }

            // ---- Audio Timeline Controls ----
            "audio.toggle_mute" -> {
                if (project.audioTrack == null) return err(request, DesktopErrorCode.NOT_FOUND, "No audio track loaded.")
                withContext(Dispatchers.Main) { vm.toggleAudioMute() }
                ok(request, vm, "Toggled audio mute.")
            }

            "audio.set_volume" -> {
                val rawVol = p.optDouble("volume", Double.NaN).toFloat()
                if (!rawVol.isFinite()) return err(request, DesktopErrorCode.INVALID_ARGUMENT, "Invalid audio volume.")
                if (project.audioTrack == null) return err(request, DesktopErrorCode.NOT_FOUND, "No audio track loaded.")
                val vol = rawVol.coerceIn(0f, 1f)
                withContext(Dispatchers.Main) { vm.setAudioVolume(vol) }
                ok(request, vm, "Updated audio volume.")
            }

            "audio.set_offset" -> {
                if (project.audioTrack == null) return err(request, DesktopErrorCode.NOT_FOUND, "No audio track loaded.")
                val offset = p.optInt("offsetFrames", 0).coerceIn(0, 500)
                withContext(Dispatchers.Main) { vm.setAudioStartFrameOffset(offset) }
                ok(request, vm, "Moved audio offset to F${offset + 1}.")
            }

            "audio.set_fade" -> {
                val fadeIn = p.optLong("fadeInMs", project.audioFadeInMs).coerceIn(0L, 4000L)
                val fadeOut = p.optLong("fadeOutMs", project.audioFadeOutMs).coerceIn(0L, 4000L)
                withContext(Dispatchers.Main) { vm.setActiveAudioFade(fadeIn, fadeOut) }
                ok(request, vm, "Updated audio fade.")
            }

            "audio.set_scrub" -> {
                val enabled = p.optBoolean("enabled", !state.audioScrubEnabled)
                withContext(Dispatchers.Main) { vm.setAudioScrubEnabled(enabled) }
                ok(request, vm, if (enabled) "Audio scrubbing enabled." else "Audio scrubbing disabled.")
            }

            "audio.remove" -> {
                if (project.audioTrack == null) return err(request, DesktopErrorCode.NOT_FOUND, "No audio track loaded.")
                withContext(Dispatchers.Main) { vm.removeAudioTrack() }
                ok(request, vm, "Removed audio track.")
            }

            "canvas.render_frame" -> {
                val maxEdge = p.optInt("maxEdge", 1080).coerceIn(240, 1440)
                val packet = renderPreviewPacket(vm.uiState.value, maxEdge)
                val payload = JSONObject()
                if (packet != null) {
                    payload.put("width", packet.width).put("height", packet.height)
                }
                ok(request, vm, "Rendered frame.", payload)
            }

            else -> err(request, DesktopErrorCode.UNKNOWN_COMMAND, "Unknown command \"$cmd\".")
        }
    }

    data class RenderedFramePacket(
        val bytes: ByteArray,
        val width: Int,
        val height: Int,
        val frameIndex: Int,
        val revision: Int,
    )

    suspend fun renderPreviewPacket(state: EditorUiState, maxEdge: Int = 1080): RenderedFramePacket? {
        val project = state.project ?: return null
        return withContext(Dispatchers.Default) {
            runCatching {
                val aspect = project.aspectRatio.coerceIn(0.4f, 2.5f)
                val (w, h) = if (aspect >= 1f) {
                    maxEdge to (maxEdge / aspect).toInt().coerceAtLeast(16)
                } else {
                    (maxEdge * aspect).toInt().coerceAtLeast(16) to maxEdge
                }
                val bmp = CanvasRenderer.renderProjectFrameToBitmap(
                    project = project,
                    frameIndex = state.currentFrameIndex,
                    width = w,
                    height = h,
                    includeOnionSkin = project.onionSkin.enabled && !state.isPlaying,
                    includeGrid = project.showGrid && !state.isPlaying,
                    activeLayerIndex = state.activeLayerIndex,
                    applyCamera = state.applyCameraPreview,
                )
                val out = ByteArrayOutputStream(64 * 1024)
                bmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
                bmp.recycle()
                val packet = DesktopEventBuilder.encodeBinaryFrame(
                    imageBytes = out.toByteArray(),
                    isPng = false,
                    frameIndex = state.currentFrameIndex,
                    revision = state.revision,
                    width = w,
                    height = h,
                )
                RenderedFramePacket(packet, w, h, state.currentFrameIndex, state.revision)
            }.getOrNull()
        }
    }

    fun serializeEditorState(state: EditorUiState): JSONObject {
        val project = state.project
        val exportObj = when (val ex = state.exportState) {
            is ExportUiState.Idle -> JSONObject().put("status", "idle")
            is ExportUiState.Rendering -> JSONObject()
                .put("status", "rendering")
                .put("format", ex.format.label)
                .put("progress", ex.progress.toDouble())
            is ExportUiState.Completed -> JSONObject()
                .put("status", "completed")
                .put("fileName", File(ex.movie.filePath).name)
                .put("format", ex.movie.format.label)
                .put("sizeLabel", ex.movie.formattedSize())
            is ExportUiState.Error -> JSONObject()
                .put("status", "error")
                .put("message", ex.message)
        }

        val artist = state.aiArtistState
        val stagesArr = JSONArray()
        artist.task?.stages?.forEach { st ->
            stagesArr.put(
                JSONObject()
                    .put("id", st.id)
                    .put("title", st.title)
                    .put("role", st.layerRole.name)
                    .put("layerName", st.targetLayerName)
                    .put("goal", st.goal)
                    .put("status", st.status.name)
                    .put("verified", st.verified)
            )
        }
        val dir = artist.directorSummary
        val dirObj = if (dir != null) {
            JSONObject()
                .put("overallStatusLabel", dir.overallStatusLabel)
                .put("isAccepted", dir.isAccepted)
                .put("hasUnfinishedResume", dir.hasUnfinishedResume)
                .put("checkpointCount", dir.checkpointCount)
                .put("continuityDefectCount", dir.continuityDefectCount)
                .put("canRollback", dir.canRollback)
                .put("aiLayerCount", dir.aiLayerCount)
                .put("taggedElementCount", dir.taggedElementCount)
                .put("visualReviewSource", dir.visualReviewSource)
                .put("highlights", dir.continuityHighlights.take(5).toJsonArray())
        } else {
            JSONObject.NULL
        }
        val artistObj = JSONObject()
            .put("isActive", artist.isActive)
            .put("isRunning", artist.isRunning)
            .put("runMode", artist.runMode.name)
            .put("isPaused", artist.task?.isPaused ?: false)
            .put("isCompleted", artist.task?.isCompleted ?: false)
            .put("isStopped", artist.task?.isStopped ?: false)
            .put("objective", artist.task?.mainObjective.orEmpty())
            .put("lastOperation", artist.task?.lastOperation.orEmpty())
            .put("directorSummary", dir?.overallStatusLabel.orEmpty())
            .put("visualReviewSource", dir?.visualReviewSource.orEmpty())
            .put("director", dirObj)
            .put("stages", stagesArr)
            .put("paletteHexes", (artist.task?.paletteHexes ?: emptyList()).toJsonArray())
            .put("logFeed", artist.logFeed.takeLast(16).toJsonArray())

        val fxPresetsArr = JSONArray()
        state.savedFxPresets.take(40).forEach { fp ->
            fxPresetsArr.put(
                JSONObject()
                    .put("id", fp.id)
                    .put("name", fp.name)
                    .put("savedToAssets", fp.savedToAssets)
                    .put("defaultTagName", fp.defaultTagName ?: "")
            )
        }

        return JSONObject()
            .put("revision", state.revision)
            .put("isLoading", state.isLoading)
            .put("currentFrameIndex", state.currentFrameIndex)
            .put("activeLayerIndex", state.activeLayerIndex)
            .put("activeTool", state.activeTool.name)
            .put("brushStyle", state.brushStyle.name)
            .put("brushColor", formatColorHex(state.brushColorArgb))
            .put("brushSizeNorm", state.brushSizeNorm.toDouble())
            .put("brushOpacity", state.brushOpacity.toDouble())
            .put("brushStabilizer", state.brushStabilizer.toDouble())
            .put("activeBrushTagId", state.activeBrushTagId ?: JSONObject.NULL)
            .put("showRigOverlay", state.showRigOverlay)
            .put("audioScrubEnabled", state.audioScrubEnabled)
            .put("shapeKind", state.shapeKind.name)
            .put("shapeFilled", state.shapeFilled)
            .put("fillMode", state.fillMode.name)
            .put("fillTolerance", state.fillTolerance)
            .put("isPlaying", state.isPlaying)
            .put("isLooping", state.isLooping)
            .put("flipHorizontal", state.flipHorizontal)
            .put("canUndo", state.canUndo)
            .put("canRedo", state.canRedo)
            .put("undoCount", state.undoLabels.size)
            .put("redoCount", state.redoLabels.size)
            .put("selectedElementId", state.selectedElementId ?: JSONObject.NULL)
            .put("selectedCount", state.selectedElementIds.size)
            .put("statusMessage", state.statusMessage ?: "")
            .put("palette", JSONArray(state.savedPalette.map { formatColorHex(it) }))
            .put("symbols", serializeSymbols(state))
            .put("fxPresets", fxPresetsArr)
            .put("exportState", exportObj)
            .put("aiArtist", artistObj)
            .put("project", if (project != null) serializeProjectSummary(project) else JSONObject.NULL)
    }

    private fun serializeProjectSummary(project: ProjectData): JSONObject {
        val layersArr = JSONArray()
        project.layers.forEachIndexed { idx, layer ->
            val counts = JSONArray()
            for (fi in 0 until project.frameCount) {
                counts.put(layer.frames.getOrNull(fi)?.elements?.size ?: 0)
            }
            val fx = layer.effects
            val fxObj = JSONObject()
                .put("brightness", fx.brightness.toDouble())
                .put("contrast", fx.contrast.toDouble())
                .put("saturation", fx.saturation.toDouble())
                .put("temperature", fx.temperature.toDouble())
                .put("glowRadius", fx.glowRadius.toDouble())
                .put("glowColor", formatColorHex(fx.glowColorArgb))
                .put("vignette", fx.vignette.toDouble())
                .put("chromaticShift", fx.chromaticShift.toDouble())
                .put("pixelate", fx.pixelate.toDouble())
                .put("enhancePreset", fx.enhancePreset.name)
                .put("enhanceStrength", fx.enhanceStrength.toDouble())
            val rig = layer.rigConfig
            val rigObj = JSONObject()
                .put("enabled", rig.enabled)
                .put("pivotX", rig.pivotX.toDouble())
                .put("pivotY", rig.pivotY.toDouble())
                .put("jointX", rig.jointX.toDouble())
                .put("jointY", rig.jointY.toDouble())
                .put("swingStartDeg", rig.swingStartDeg.toDouble())
                .put("swingEndDeg", rig.swingEndDeg.toDouble())
            layersArr.put(
                JSONObject()
                    .put("index", idx)
                    .put("id", layer.id)
                    .put("name", layer.name)
                    .put("visible", layer.isVisible)
                    .put("locked", layer.isLocked)
                    .put("opacity", layer.opacity.toDouble())
                    .put("blendMode", layer.blendMode.name)
                    .put("alphaLock", layer.alphaLock)
                    .put("hasStaticImage", layer.staticImagePath != null)
                    .put("trackerTagId", layer.trackerTagId ?: JSONObject.NULL)
                    .put("tagEffectRuleCount", layer.tagEffectRules.size)
                    .put("effects", fxObj)
                    .put("rig", rigObj)
                    .put("frameCounts", counts)
            )
        }
        val tagsArr = JSONArray()
        project.trackerTags.forEach { t ->
            tagsArr.put(
                JSONObject()
                    .put("id", t.id)
                    .put("name", t.name)
                    .put("color", formatColorHex(t.badgeColorArgb))
                    .put("skipOnExport", t.skipOnExport)
            )
        }
        val audioObj = project.audioTrack?.let { a ->
            JSONObject()
                .put("displayName", a.displayName)
                .put("durationMs", a.durationMs)
                .put("volume", a.volume.toDouble())
                .put("isMuted", a.isMuted)
                .put("startFrameOffset", a.effectiveStartFrameOffset)
                .put("hasTrim", a.hasTrim)
                .put("trimStartMs", a.effectiveTrimStartMs)
                .put("trimEndMs", a.effectiveTrimEndMs)
        } ?: JSONObject.NULL
        val frameHasAny = JSONArray()
        for (fi in 0 until project.frameCount) {
            frameHasAny.put(project.layers.any { (it.frames.getOrNull(fi)?.elements?.size ?: 0) > 0 })
        }
        return JSONObject()
            .put("id", project.id)
            .put("title", project.title)
            .put("fps", project.fps)
            .put("frameCount", project.frameCount)
            .put("aspectRatio", project.aspectRatio.toDouble())
            .put("backgroundColor", formatColorHex(project.backgroundColorArgb))
            .put("showGrid", project.showGrid)
            .put("symmetryMode", project.symmetryMode.name)
            .put("activeSceneName", project.activeSceneName)
            .put("sceneCount", project.normalizedScenes().size)
            .put("trackerTags", tagsArr)
            .put("audioTrack", audioObj)
            .put("audioFadeInMs", project.audioFadeInMs)
            .put("audioFadeOutMs", project.audioFadeOutMs)
            .put(
                "onionSkin",
                JSONObject()
                    .put("enabled", project.onionSkin.enabled)
                    .put("prevFrames", project.onionSkin.prevFrames)
                    .put("nextFrames", project.onionSkin.nextFrames)
                    .put("opacity", project.onionSkin.opacity.toDouble()),
            )
            .put("layers", layersArr)
            .put("framePopulated", frameHasAny)
    }

    private fun serializeSymbols(state: EditorUiState): JSONArray {
        val arr = JSONArray()
        state.symbols.take(100).forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("folder", s.folder)
                    .put("isAnimated", s.isAnimated)
                    .put("elementCount", s.elements.size)
            )
        }
        return arr
    }

    private suspend fun buildProjectsJsonArray(repo: AnimationRepository?): JSONArray {
        val arr = JSONArray()
        if (repo == null) return arr
        val list = runCatching { repo.projectSummaries.first() }.getOrDefault(emptyList())
        list.forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("title", s.title)
                    .put("fps", s.fps)
                    .put("frameCount", s.frameCount)
                    .put("aspectRatio", s.aspectRatio.toDouble())
                    .put("updatedAt", s.updatedAt)
                    .put("hasThumbnail", s.thumbnailPath != null)
            )
        }
        return arr
    }

    private suspend fun buildMoviesJsonArray(repo: AnimationRepository?): JSONArray {
        val arr = JSONArray()
        if (repo == null) return arr
        val list = runCatching { repo.exportedMovies.first() }.getOrDefault(emptyList())
        list.take(30).forEach { m ->
            arr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("title", m.title)
                    .put("format", m.format.label)
                    .put("fileName", File(m.filePath).name)
                    .put("sizeLabel", m.formattedSize())
                    .put("width", m.width)
                    .put("height", m.height)
                    .put("fps", m.fps)
                    .put("createdAt", m.createdAt)
            )
        }
        return arr
    }

    private fun buildStaticCatalog(): JSONObject {
        // Expose ONLY real native supported tools/brushes/modes
        val brushes = JSONArray()
        BrushStyle.entries.take(32).forEach { b ->
            brushes.put(JSONObject().put("id", b.name).put("label", b.label).put("category", b.category.label))
        }
        return JSONObject()
            .put("brushes", brushes)
            .put("blendModes", JSONArray(LayerBlendMode.entries.map { it.name }))
            .put("shapes", JSONArray(ShapeKind.entries.map { JSONObject().put("id", it.name).put("label", it.label) }))
            .put("symmetries", JSONArray(SymmetryMode.entries.map { JSONObject().put("id", it.name).put("label", it.label) }))
            .put("exportFormats", JSONArray(ExportFormat.entries.map { JSONObject().put("id", it.name).put("label", it.label) }))
            .put("exportResolutions", JSONArray(ExportResolution.entries.map { JSONObject().put("id", it.name).put("label", it.label) }))
            .put("canvasPresets", JSONArray(CanvasPreset.entries.map { JSONObject().put("id", it.name).put("label", it.label) }))
            .put("enhancePresets", JSONArray(EnhancePreset.entries.map { JSONObject().put("id", it.name).put("label", it.label) }))
            .put("aiRunModes", JSONArray(AiArtistRunMode.entries.map { it.name }))
    }

    private fun ok(
        request: DesktopCommandRequest,
        vm: EditorViewModel?,
        message: String,
        data: JSONObject = JSONObject(),
    ): DesktopCommandResponse = DesktopCommandResponse(
        id = request.id,
        opId = request.opId,
        command = request.command,
        ok = true,
        message = message,
        data = data,
        revision = vm?.uiState?.value?.revision ?: 0,
    )

    private fun err(
        request: DesktopCommandRequest,
        code: DesktopErrorCode,
        message: String,
    ): DesktopCommandResponse = DesktopCommandResponse(
        id = request.id,
        opId = request.opId,
        command = request.command,
        ok = false,
        message = message,
        errorCode = code,
    )

    private suspend fun awaitProjectLoaded(vm: EditorViewModel, projectId: String, timeoutMs: Long = 4_000L): Boolean {
        val loaded = withTimeoutOrNull(timeoutMs) {
            while (vm.uiState.value.project?.id != projectId) {
                delay(25L)
            }
            true
        }
        return loaded == true
    }

    companion object {
        fun parseColorArgb(hex: String, fallback: Long): Long {
            val clean = hex.trim().removePrefix("#")
            return when (clean.length) {
                6 -> ("FF$clean").toLongOrNull(16) ?: fallback
                8 -> clean.toLongOrNull(16) ?: fallback
                else -> fallback
            }
        }

        fun formatColorHex(argb: Long): String {
            val rgb = argb and 0xFFFFFFL
            return "#%06X".format(rgb)
        }
    }
}
