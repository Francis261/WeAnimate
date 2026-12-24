package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.BrushStyle
import com.example.data.model.CameraKeyframe
import com.example.data.model.DrawingTool
import com.example.data.model.ExportFormat
import com.example.data.model.ExportResolution
import com.example.data.model.ExportedMovie
import com.example.data.model.FillMode
import com.example.data.model.FrameData
import com.example.data.model.FrameTag
import com.example.data.model.GradientStyle
import com.example.data.model.GuideConfig
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator
import com.example.data.model.LayerBlendMode
import com.example.data.model.LayerData
import com.example.data.model.LayerEffectConfig
import com.example.data.model.LayerTransform
import com.example.data.model.MotionPathPreset
import com.example.data.model.NormalizedPoint
import com.example.data.model.OnionSkinConfig
import com.example.data.model.ProjectData
import com.example.data.model.SceneMarker
import com.example.data.model.SelectMode
import com.example.data.model.SfxClip
import com.example.data.model.ShapeKind
import com.example.data.model.SpriteSheetLayout
import com.example.data.model.StrokeElement
import com.example.data.model.SymbolItem
import com.example.data.model.SymmetryMode
import com.example.data.model.TweenEasing
import com.example.data.model.VisemeShape
import com.example.data.repository.AnimationRepository
import com.example.engine.AudioEngine
import com.example.engine.CanvasRenderer
import com.example.engine.FloodFillEngine
import com.example.engine.GifEncoder
import com.example.engine.LipSyncEngine
import com.example.engine.MotionPathEngine
import com.example.engine.Mp4Exporter
import com.example.engine.ProjectBackupManager
import com.example.engine.RotoscopeEngine
import com.example.engine.SpriteSheetExporter
import com.example.engine.TimelapseEngine
import com.example.engine.TimelineAudioPlayer
import com.example.engine.TweenEngine
import com.example.engine.VoiceRecorderEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Rendering(val format: ExportFormat, val progress: Float) : ExportUiState
    data class Completed(val movie: ExportedMovie) : ExportUiState
    data class Error(val message: String) : ExportUiState
}

data class EditorUiState(
    val isLoading: Boolean = true,
    val project: ProjectData? = null,
    val currentFrameIndex: Int = 0,
    val activeLayerIndex: Int = 0,
    val activeTool: DrawingTool = DrawingTool.DRAW,
    val brushColorArgb: Long = 0xFF16161D,
    val brushSizeNorm: Float = 0.016f,
    val brushOpacity: Float = 1f,
    val brushStyle: BrushStyle = BrushStyle.PEN,
    val brushStabilizer: Float = 0.25f,
    val shapeKind: ShapeKind = ShapeKind.OVAL,
    val shapeFilled: Boolean = false,
    val fillMode: FillMode = FillMode.BUCKET,
    val fillTolerance: Int = 46,
    val selectMode: SelectMode = SelectMode.STROKE,
    val selectedElementId: String? = null,
    val selectedElementIds: Set<String> = emptySet(),
    val hasCopiedElements: Boolean = false,
    val hasCopiedFrame: Boolean = false,
    val savedPalette: List<Long> = emptyList(),
    val isPlaying: Boolean = false,
    val isLooping: Boolean = true,
    val isFullscreenPreview: Boolean = false,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val inspectorExpanded: Boolean = true,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val revision: Int = 0,
    val exportState: ExportUiState = ExportUiState.Idle,
    val statusMessage: String? = null,
    val showTextDialog: Boolean = false,
    val showSettingsDialog: Boolean = false,
    val showExportDialog: Boolean = false,
    val showColorPicker: Boolean = false,
    val showTweenDialog: Boolean = false,
    val isBusy: Boolean = false,
    val isRecordingVoice: Boolean = false,
    val recordingElapsedMs: Long = 0L,
    val stylusOnlyMode: Boolean = false,
    val applyCameraPreview: Boolean = true,
    // Wave 4 fields
    val gradientStyle: GradientStyle = GradientStyle.NONE,
    val gradientEndColorArgb: Long = 0xFF00A6FF,
    val showXSheetDialog: Boolean = false,
    val showMarkerDialog: Boolean = false,
    val showReferenceOverlay: Boolean = false,
    val referenceOpacity: Float = 0.9f,
    val referenceScale: Float = 1f,
    // Wave 5 fields
    val pressureCurve: Float = 1f,
    val audioScrubEnabled: Boolean = false,
    val symbols: List<SymbolItem> = emptyList(),
    val showSymbolDialog: Boolean = false,
    val showStoryboardDialog: Boolean = false,
    val showLayerFxMode: Boolean = false,
    val showSfxMode: Boolean = false,
    val watermarkText: String = "",
    // Wave 6 fields
    val showMotionPathDialog: Boolean = false,
    val showLipSyncDialog: Boolean = false,
    val showHistoryDialog: Boolean = false,
    val showMiniPreview: Boolean = false,
    val showRadialMenu: Boolean = false,
    val undoLabels: List<String> = emptyList(),
    val redoLabels: List<String> = emptyList(),
)

class EditorViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = AnimationRepository(application)
    private val audioPlayer = TimelineAudioPlayer()
    private val voiceRecorder = VoiceRecorderEngine()
    private var recordingTimerJob: Job? = null
    private var scrubTone: ToneGenerator? = null
    private val activeSfxPlayers = mutableListOf<MediaPlayer>()

    private val _uiState = MutableStateFlow(
        EditorUiState(
            savedPalette = repository.getCustomPalette(),
            stylusOnlyMode = repository.isStylusOnlyMode(),
            pressureCurve = repository.getPressureCurve(),
            audioScrubEnabled = repository.isAudioScrubEnabled(),
            symbols = repository.loadSymbols(),
        )
    )
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<ProjectData>()
    private val redoStack = ArrayDeque<ProjectData>()
    private val undoLabelStack = ArrayDeque<String>()
    private val redoLabelStack = ArrayDeque<String>()
    private var copiedFrame: FrameData? = null
    private var copiedElements: List<StrokeElement> = emptyList()
    private var playbackJob: Job? = null
    private var autoSaveJob: Job? = null
    private var currentProjectId: String? = null

    fun openProject(projectId: String) {
        if (currentProjectId == projectId && _uiState.value.project != null) return
        stopPlayback()
        currentProjectId = projectId
        undoStack.clear()
        redoStack.clear()
        _uiState.value = EditorUiState(
            isLoading = true,
            savedPalette = repository.getCustomPalette(),
            hasCopiedFrame = copiedFrame != null,
        )

        viewModelScope.launch {
            val loaded = repository.loadProject(projectId)
            if (loaded != null) {
                val topLayerIdx = (loaded.layers.size - 1).coerceAtLeast(0)
                audioPlayer.prepare(loaded.audioTrack)
                _uiState.value = EditorUiState(
                    isLoading = false,
                    project = loaded,
                    currentFrameIndex = 0,
                    activeLayerIndex = topLayerIdx,
                    savedPalette = repository.getCustomPalette(),
                    stylusOnlyMode = repository.isStylusOnlyMode(),
                    pressureCurve = repository.getPressureCurve(),
                    audioScrubEnabled = repository.isAudioScrubEnabled(),
                    symbols = repository.loadSymbols(),
                    hasCopiedFrame = copiedFrame != null,
                )
            } else {
                _uiState.value = EditorUiState(
                    isLoading = false,
                    statusMessage = "Could not open project",
                    savedPalette = repository.getCustomPalette(),
                )
            }
        }
    }

    fun closeProjectAndSave(onSaved: () -> Unit = {}) {
        stopPlayback()
        audioPlayer.release()
        autoSaveJob?.cancel()
        val project = _uiState.value.project
        if (project == null) {
            onSaved()
            return
        }
        viewModelScope.launch {
            repository.saveProject(project, generateThumbnail = true)
            currentProjectId = null
            onSaved()
        }
    }

    private fun commitMutation(
        recordUndo: Boolean = true,
        historyLabel: String = "Edit canvas",
        transform: (ProjectData) -> ProjectData,
    ) {
        val current = _uiState.value.project ?: return
        if (recordUndo) {
            undoStack.addLast(current)
            undoLabelStack.addLast(historyLabel)
            if (undoStack.size > 35) {
                undoStack.removeFirst()
                undoLabelStack.removeFirstOrNull()
            }
            redoStack.clear()
            redoLabelStack.clear()
        }
        val updated = transform(current).copy(updatedAt = System.currentTimeMillis())
        val safeFrame = _uiState.value.currentFrameIndex.coerceIn(0, (updated.frameCount - 1).coerceAtLeast(0))
        val safeLayer = _uiState.value.activeLayerIndex.coerceIn(0, (updated.layers.size - 1).coerceAtLeast(0))
        _uiState.update {
            it.copy(
                project = updated,
                currentFrameIndex = safeFrame,
                activeLayerIndex = safeLayer,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                undoLabels = undoLabelStack.toList(),
                redoLabels = redoLabelStack.toList(),
                revision = it.revision + 1,
            )
        }
        scheduleAutoSave(updated)
    }

    private fun scheduleAutoSave(project: ProjectData) {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(750L)
            repository.saveProject(project, generateThumbnail = true)
        }
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        val label = undoLabelStack.removeLastOrNull() ?: "Edit"
        _uiState.value.project?.let {
            redoStack.addLast(it)
            redoLabelStack.addLast(label)
        }
        val safeFrame = _uiState.value.currentFrameIndex.coerceIn(0, (previous.frameCount - 1).coerceAtLeast(0))
        val safeLayer = _uiState.value.activeLayerIndex.coerceIn(0, (previous.layers.size - 1).coerceAtLeast(0))
        _uiState.update {
            it.copy(
                project = previous,
                currentFrameIndex = safeFrame,
                activeLayerIndex = safeLayer,
                selectedElementId = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                undoLabels = undoLabelStack.toList(),
                redoLabels = redoLabelStack.toList(),
                revision = it.revision + 1,
            )
        }
        scheduleAutoSave(previous)
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        val label = redoLabelStack.removeLastOrNull() ?: "Edit"
        _uiState.value.project?.let {
            undoStack.addLast(it)
            undoLabelStack.addLast(label)
        }
        val safeFrame = _uiState.value.currentFrameIndex.coerceIn(0, (next.frameCount - 1).coerceAtLeast(0))
        val safeLayer = _uiState.value.activeLayerIndex.coerceIn(0, (next.layers.size - 1).coerceAtLeast(0))
        _uiState.update {
            it.copy(
                project = next,
                currentFrameIndex = safeFrame,
                activeLayerIndex = safeLayer,
                selectedElementId = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                undoLabels = undoLabelStack.toList(),
                redoLabels = redoLabelStack.toList(),
                revision = it.revision + 1,
            )
        }
        scheduleAutoSave(next)
    }

    fun jumpToUndoSteps(stepsBack: Int) {
        repeat(stepsBack.coerceAtLeast(0)) { if (undoStack.isNotEmpty()) undo() }
        _uiState.update { it.copy(showHistoryDialog = false) }
    }

    fun jumpToRedoSteps(stepsForward: Int) {
        repeat(stepsForward.coerceAtLeast(0)) { if (redoStack.isNotEmpty()) redo() }
        _uiState.update { it.copy(showHistoryDialog = false) }
    }

    // Tool controls
    fun selectTool(tool: DrawingTool) {
        if (tool == DrawingTool.TEXT) {
            _uiState.update { it.copy(activeTool = tool, showTextDialog = true) }
            return
        }
        _uiState.update {
            it.copy(
                activeTool = tool,
                inspectorExpanded = true,
                selectedElementId = if (tool == DrawingTool.SELECT) it.selectedElementId else null,
            )
        }
    }

    fun setBrushColor(colorArgb: Long) {
        _uiState.update { it.copy(brushColorArgb = colorArgb) }
    }

    fun saveColorToPalette(colorArgb: Long) {
        val next = (listOf(colorArgb) + _uiState.value.savedPalette).distinct().take(24)
        repository.saveCustomPalette(next)
        _uiState.update { it.copy(savedPalette = next, brushColorArgb = colorArgb) }
    }

    fun removeColorFromPalette(colorArgb: Long) {
        val next = _uiState.value.savedPalette.filter { it != colorArgb }.ifEmpty { repository.getCustomPalette() }
        repository.saveCustomPalette(next)
        _uiState.update { it.copy(savedPalette = next) }
    }

    fun setBrushSize(sizeNorm: Float) = _uiState.update { it.copy(brushSizeNorm = sizeNorm.coerceIn(0.004f, 0.08f)) }
    fun setBrushOpacity(opacity: Float) = _uiState.update { it.copy(brushOpacity = opacity.coerceIn(0.1f, 1f)) }
    fun setBrushStyle(style: BrushStyle) = _uiState.update { it.copy(brushStyle = style) }
    fun setShapeKind(kind: ShapeKind) = _uiState.update { it.copy(shapeKind = kind) }
    fun setShapeFilled(filled: Boolean) = _uiState.update { it.copy(shapeFilled = filled) }
    fun setGradientStyle(style: GradientStyle) = _uiState.update { it.copy(gradientStyle = style) }
    fun setGradientEndColor(colorArgb: Long) = _uiState.update { it.copy(gradientEndColorArgb = colorArgb) }
    fun setFillMode(mode: FillMode) = _uiState.update { it.copy(fillMode = mode) }
    fun setFillTolerance(tol: Int) = _uiState.update { it.copy(fillTolerance = tol.coerceIn(10, 120)) }
    fun setSelectMode(mode: SelectMode) = _uiState.update {
        it.copy(selectMode = mode, selectedElementId = if (mode == SelectMode.LAYER) null else it.selectedElementId)
    }

    fun setSymmetryMode(mode: SymmetryMode) {
        commitMutation(recordUndo = false) { it.copy(symmetryMode = mode) }
        showStatus("Symmetry: ${mode.label}")
    }

    fun toggleInspector() = _uiState.update { it.copy(inspectorExpanded = !it.inspectorExpanded) }
    fun toggleFullscreenPreview() = _uiState.update { it.copy(isFullscreenPreview = !it.isFullscreenPreview) }

    fun toggleOnionSkinQuick() {
        commitMutation(recordUndo = false) { project ->
            project.copy(onionSkin = project.onionSkin.copy(enabled = !project.onionSkin.enabled))
        }
    }

    fun updateOnionSkin(transform: (OnionSkinConfig) -> OnionSkinConfig) {
        commitMutation(recordUndo = false) { project ->
            project.copy(onionSkin = transform(project.onionSkin))
        }
    }

    fun toggleGrid() {
        commitMutation(recordUndo = false) { it.copy(showGrid = !it.showGrid) }
    }

    fun updateProjectSettings(
        title: String? = null,
        fps: Int? = null,
        backgroundColorArgb: Long? = null,
        showGrid: Boolean? = null,
    ) {
        commitMutation(recordUndo = true) { p ->
            p.copy(
                title = title?.trim()?.ifBlank { p.title } ?: p.title,
                fps = fps?.coerceIn(1, 60) ?: p.fps,
                backgroundColorArgb = backgroundColorArgb ?: p.backgroundColorArgb,
                showGrid = showGrid ?: p.showGrid,
            )
        }
    }

    // Drawing & symmetry commit
    fun addStroke(element: StrokeElement) {
        val state = _uiState.value
        val project = state.project ?: return
        val layer = project.layers.getOrNull(state.activeLayerIndex) ?: return
        if (layer.isLocked) {
            showStatus("Layer \"${layer.name}\" is locked")
            return
        }
        if (state.isPlaying) stopPlayback()

        val clipAlpha = layer.alphaLock && !element.isEraser && element.fillColorArgb == null && element.fillBitmapPath == null
        val prepared = if (clipAlpha) element.copy(alphaClipped = true) else element
        val expanded = CanvasRenderer.expandWithSymmetry(prepared, project.symmetryMode)
        commitMutation(recordUndo = true) { p ->
            val updatedLayers = p.layers.toMutableList()
            val targetLayer = updatedLayers[state.activeLayerIndex]
            val frames = ensureFrameListSize(targetLayer.frames, p.frameCount)
            val currentFrame = frames[state.currentFrameIndex]
            frames[state.currentFrameIndex] = currentFrame.copy(
                elements = currentFrame.elements + expanded,
            )
            updatedLayers[state.activeLayerIndex] = targetLayer.copy(frames = frames)
            p.copy(layers = updatedLayers)
        }
    }

    fun setBrushStabilizer(value: Float) = _uiState.update { it.copy(brushStabilizer = value.coerceIn(0f, 0.85f)) }

    fun toggleFlipHorizontal() = _uiState.update { it.copy(flipHorizontal = !it.flipHorizontal) }

    fun toggleFlipVertical() = _uiState.update { it.copy(flipVertical = !it.flipVertical) }

    // True region flood fill & whole-layer fill
    fun handleFillTap(normX: Float, normY: Float) {
        val state = _uiState.value
        if (state.fillMode == FillMode.LAYER) {
            fillCurrentLayerFrame()
            return
        }
        val project = state.project ?: return
        val layer = project.layers.getOrNull(state.activeLayerIndex) ?: return
        if (layer.isLocked) {
            showStatus("Layer \"${layer.name}\" is locked")
            return
        }
        if (state.isBusy) return
        _uiState.update { it.copy(isBusy = true) }

        viewModelScope.launch {
            val fillPath = withContext(Dispatchers.Default) {
                FloodFillEngine.floodFillRegionToPng(
                    project = project,
                    layerIndex = state.activeLayerIndex,
                    frameIndex = state.currentFrameIndex,
                    normX = normX,
                    normY = normY,
                    fillColorArgb = state.brushColorArgb,
                    opacity = state.brushOpacity,
                    fillsDir = repository.fillsDir,
                    tolerance = state.fillTolerance,
                )
            }
            _uiState.update { it.copy(isBusy = false) }
            if (fillPath != null) {
                val fillEl = StrokeElement(
                    colorArgb = state.brushColorArgb,
                    opacity = 1f,
                    fillBitmapPath = fillPath,
                )
                commitMutation(recordUndo = true) { p ->
                    val updatedLayers = p.layers.toMutableList()
                    val targetLayer = updatedLayers[state.activeLayerIndex]
                    val frames = ensureFrameListSize(targetLayer.frames, p.frameCount)
                    val frame = frames[state.currentFrameIndex]
                    // Insert bucket fill behind line art strokes so black outlines stay sharp
                    val firstLineIdx = frame.elements.indexOfFirst { it.fillBitmapPath == null && it.fillColorArgb == null }
                    val newElements = if (firstLineIdx >= 0) {
                        frame.elements.toMutableList().apply { add(firstLineIdx, fillEl) }
                    } else {
                        frame.elements + fillEl
                    }
                    frames[state.currentFrameIndex] = frame.copy(elements = newElements)
                    updatedLayers[state.activeLayerIndex] = targetLayer.copy(frames = frames)
                    p.copy(layers = updatedLayers)
                }
            }
        }
    }

    fun fillCurrentLayerFrame() {
        val state = _uiState.value
        val project = state.project ?: return
        val layer = project.layers.getOrNull(state.activeLayerIndex) ?: return
        if (layer.isLocked) {
            showStatus("Layer \"${layer.name}\" is locked")
            return
        }
        val fillEl = StrokeElement(
            fillColorArgb = state.brushColorArgb,
            opacity = state.brushOpacity,
            gradientStyle = state.gradientStyle,
            gradientEndColorArgb = if (state.gradientStyle != GradientStyle.NONE) state.gradientEndColorArgb else null,
        )
        commitMutation(recordUndo = true) { p ->
            val updatedLayers = p.layers.toMutableList()
            val targetLayer = updatedLayers[state.activeLayerIndex]
            val frames = ensureFrameListSize(targetLayer.frames, p.frameCount)
            val currentFrame = frames[state.currentFrameIndex]
            frames[state.currentFrameIndex] = currentFrame.copy(
                elements = listOf(fillEl) + currentFrame.elements.filter { it.fillColorArgb == null },
            )
            updatedLayers[state.activeLayerIndex] = targetLayer.copy(frames = frames)
            p.copy(layers = updatedLayers)
        }
        showStatus("Filled ${layer.name}")
    }

    fun sampleColorForSmudge(normX: Float, normY: Float) {
        val state = _uiState.value
        val project = state.project ?: return
        viewModelScope.launch {
            val picked = withContext(Dispatchers.Default) {
                FloodFillEngine.pickColorAt(project, state.currentFrameIndex, normX, normY)
            }
            _uiState.update { it.copy(brushColorArgb = picked) }
        }
    }

    // Eyedropper color picker from canvas
    fun pickColorFromCanvas(normX: Float, normY: Float) {
        val state = _uiState.value
        val project = state.project ?: return
        viewModelScope.launch {
            val picked = withContext(Dispatchers.Default) {
                FloodFillEngine.pickColorAt(project, state.currentFrameIndex, normX, normY)
            }
            _uiState.update { it.copy(brushColorArgb = picked, activeTool = DrawingTool.DRAW) }
            showStatus("Picked #${"%06X".format(picked.toInt() and 0xFFFFFF)}")
        }
    }

    fun addTextElement(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(showTextDialog = false) }
            return
        }
        val state = _uiState.value
        val el = StrokeElement(
            points = listOf(NormalizedPoint(0.5f, 0.5f)),
            colorArgb = state.brushColorArgb,
            opacity = state.brushOpacity,
            textContent = trimmed,
            textSizeNorm = (state.brushSizeNorm * 5.2f).coerceIn(0.055f, 0.18f),
        )
        _uiState.update { it.copy(showTextDialog = false) }
        addStroke(el)
    }

    // Individual Stroke & Lasso Multi-Selection Manipulation
    private fun currentSelectionIds(state: EditorUiState): Set<String> {
        return buildSet {
            state.selectedElementId?.let { add(it) }
            addAll(state.selectedElementIds)
        }
    }

    fun selectStrokeAt(normX: Float, normY: Float) {
        val state = _uiState.value
        val project = state.project ?: return
        val layer = project.layers.getOrNull(state.activeLayerIndex) ?: return
        val frame = layer.frames.getOrNull(state.currentFrameIndex) ?: return
        val hit = CanvasRenderer.findElementAt(frame, normX, normY)
        _uiState.update { it.copy(selectedElementId = hit?.id, selectedElementIds = emptySet()) }
    }

    fun selectElementsInLasso(polygon: List<NormalizedPoint>) {
        val state = _uiState.value
        val project = state.project ?: return
        val layer = project.layers.getOrNull(state.activeLayerIndex) ?: return
        val frame = layer.frames.getOrNull(state.currentFrameIndex) ?: return
        val hits = CanvasRenderer.findElementsInPolygon(frame, polygon)
        _uiState.update {
            it.copy(
                selectedElementId = null,
                selectedElementIds = hits,
            )
        }
        if (hits.isNotEmpty()) {
            showStatus("Selected ${hits.size} stroke${if (hits.size == 1) "" else "s"}")
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedElementId = null, selectedElementIds = emptySet()) }
    }

    fun copySelectedElements() {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) return
        val project = state.project ?: return
        val frame = project.layers.getOrNull(state.activeLayerIndex)?.frames?.getOrNull(state.currentFrameIndex) ?: return
        copiedElements = frame.elements.filter { it.id in selIds }.map { it.copy(id = UUID.randomUUID().toString()) }
        _uiState.update { it.copy(hasCopiedElements = copiedElements.isNotEmpty()) }
        showStatus("Copied ${copiedElements.size} stroke${if (copiedElements.size == 1) "" else "s"}")
    }

    fun pasteSelectedElements() {
        if (copiedElements.isEmpty()) {
            showStatus("Select & copy strokes first")
            return
        }
        val state = _uiState.value
        val project = state.project ?: return
        val layer = project.layers.getOrNull(state.activeLayerIndex) ?: return
        if (layer.isLocked) {
            showStatus("Layer \"${layer.name}\" is locked")
            return
        }
        val pasted = copiedElements.map { el ->
            el.copy(
                id = UUID.randomUUID().toString(),
                points = el.points.map { NormalizedPoint(it.x + 0.03f, it.y + 0.03f, it.pressure) },
            )
        }
        commitMutation(recordUndo = true) { p ->
            val updatedLayers = p.layers.toMutableList()
            val target = updatedLayers[state.activeLayerIndex]
            val frames = ensureFrameListSize(target.frames, p.frameCount)
            val frame = frames[state.currentFrameIndex]
            frames[state.currentFrameIndex] = frame.copy(elements = frame.elements + pasted)
            updatedLayers[state.activeLayerIndex] = target.copy(frames = frames)
            p.copy(layers = updatedLayers)
        }
        _uiState.update { it.copy(selectedElementId = null, selectedElementIds = pasted.map { e -> e.id }.toSet()) }
        showStatus("Pasted ${pasted.size} stroke${if (pasted.size == 1) "" else "s"}")
    }

    fun moveSelectedStroke(dxNorm: Float, dyNorm: Float) {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) return
        commitMutation(recordUndo = false) { p ->
            val updatedLayers = p.layers.toMutableList()
            val layer = updatedLayers.getOrNull(state.activeLayerIndex) ?: return@commitMutation p
            val frames = ensureFrameListSize(layer.frames, p.frameCount)
            val frame = frames[state.currentFrameIndex]
            val newEls = frame.elements.map { el ->
                if (el.id in selIds) {
                    el.copy(points = el.points.map { NormalizedPoint(it.x + dxNorm, it.y + dyNorm, it.pressure) })
                } else el
            }
            frames[state.currentFrameIndex] = frame.copy(elements = newEls)
            updatedLayers[state.activeLayerIndex] = layer.copy(frames = frames)
            p.copy(layers = updatedLayers)
        }
    }

    fun transformSelectedStroke(scaleFactor: Float = 1f, rotateDeg: Float = 0f) {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) return
        commitMutation(recordUndo = true) { p ->
            val updatedLayers = p.layers.toMutableList()
            val layer = updatedLayers.getOrNull(state.activeLayerIndex) ?: return@commitMutation p
            val frames = ensureFrameListSize(layer.frames, p.frameCount)
            val frame = frames[state.currentFrameIndex]
            val selectedPts = frame.elements.filter { it.id in selIds }.flatMap { it.points }
            if (selectedPts.isEmpty()) return@commitMutation p
            val cx = selectedPts.sumOf { it.x.toDouble() }.toFloat() / selectedPts.size
            val cy = selectedPts.sumOf { it.y.toDouble() }.toFloat() / selectedPts.size
            val rad = Math.toRadians(rotateDeg.toDouble())
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()

            val newEls = frame.elements.map { el ->
                if (el.id in selIds && el.points.isNotEmpty()) {
                    val transformedPts = el.points.map { pt ->
                        val dx = (pt.x - cx) * scaleFactor
                        val dy = (pt.y - cy) * scaleFactor
                        NormalizedPoint(
                            x = cx + dx * cosA - dy * sinA,
                            y = cy + dx * sinA + dy * cosA,
                            pressure = pt.pressure,
                        )
                    }
                    el.copy(points = transformedPts, strokeWidthNorm = (el.strokeWidthNorm * scaleFactor).coerceIn(0.004f, 0.08f))
                } else el
            }
            frames[state.currentFrameIndex] = frame.copy(elements = newEls)
            updatedLayers[state.activeLayerIndex] = layer.copy(frames = frames)
            p.copy(layers = updatedLayers)
        }
    }

    fun recolorSelectedStroke(colorArgb: Long) {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) return
        commitMutation(recordUndo = true) { p ->
            val updatedLayers = p.layers.toMutableList()
            val layer = updatedLayers.getOrNull(state.activeLayerIndex) ?: return@commitMutation p
            val frames = ensureFrameListSize(layer.frames, p.frameCount)
            val frame = frames[state.currentFrameIndex]
            frames[state.currentFrameIndex] = frame.copy(
                elements = frame.elements.map { if (it.id in selIds) it.copy(colorArgb = colorArgb) else it }
            )
            updatedLayers[state.activeLayerIndex] = layer.copy(frames = frames)
            p.copy(layers = updatedLayers)
        }
    }

    fun duplicateSelectedStroke() {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) return
        var newIds: Set<String> = emptySet()
        commitMutation(recordUndo = true) { p ->
            val updatedLayers = p.layers.toMutableList()
            val layer = updatedLayers.getOrNull(state.activeLayerIndex) ?: return@commitMutation p
            val frames = ensureFrameListSize(layer.frames, p.frameCount)
            val frame = frames[state.currentFrameIndex]
            val copies = frame.elements.filter { it.id in selIds }.map { target ->
                target.copy(
                    id = UUID.randomUUID().toString(),
                    points = target.points.map { NormalizedPoint(it.x + 0.04f, it.y + 0.04f, it.pressure) },
                )
            }
            newIds = copies.map { it.id }.toSet()
            frames[state.currentFrameIndex] = frame.copy(elements = frame.elements + copies)
            updatedLayers[state.activeLayerIndex] = layer.copy(frames = frames)
            p.copy(layers = updatedLayers)
        }
        _uiState.update { it.copy(selectedElementId = null, selectedElementIds = newIds) }
    }

    fun deleteSelectedStroke() {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) return
        commitMutation(recordUndo = true) { p ->
            val updatedLayers = p.layers.toMutableList()
            val layer = updatedLayers.getOrNull(state.activeLayerIndex) ?: return@commitMutation p
            val frames = ensureFrameListSize(layer.frames, p.frameCount)
            val frame = frames[state.currentFrameIndex]
            frames[state.currentFrameIndex] = frame.copy(elements = frame.elements.filterNot { it.id in selIds })
            updatedLayers[state.activeLayerIndex] = layer.copy(frames = frames)
            p.copy(layers = updatedLayers)
        }
        _uiState.update { it.copy(selectedElementId = null, selectedElementIds = emptySet()) }
    }

    // Whole-layer frame transform
    fun updateCurrentFrameTransform(transform: (LayerTransform) -> LayerTransform) {
        val state = _uiState.value
        commitMutation(recordUndo = false) { p ->
            val updatedLayers = p.layers.toMutableList()
            val targetLayer = updatedLayers.getOrNull(state.activeLayerIndex) ?: return@commitMutation p
            val frames = ensureFrameListSize(targetLayer.frames, p.frameCount)
            val frame = frames[state.currentFrameIndex]
            frames[state.currentFrameIndex] = frame.copy(transform = transform(frame.transform))
            updatedLayers[state.activeLayerIndex] = targetLayer.copy(frames = frames)
            p.copy(layers = updatedLayers)
        }
    }

    fun resetCurrentFrameTransform() {
        updateCurrentFrameTransform { LayerTransform() }
    }

    // Copy / Paste frames
    fun copyCurrentFrame() {
        val state = _uiState.value
        val project = state.project ?: return
        val layer = project.layers.getOrNull(state.activeLayerIndex) ?: return
        val frame = layer.frames.getOrNull(state.currentFrameIndex) ?: return
        copiedFrame = frame.copy(
            id = UUID.randomUUID().toString(),
            elements = frame.elements.map { it.copy(id = UUID.randomUUID().toString()) },
        )
        _uiState.update { it.copy(hasCopiedFrame = true) }
        showStatus("Copied frame ${state.currentFrameIndex + 1} (${layer.name})")
    }

    fun pasteFrame() {
        val clip = copiedFrame ?: run {
            showStatus("Copy a frame first")
            return
        }
        val state = _uiState.value
        commitMutation(recordUndo = true) { p ->
            val updatedLayers = p.layers.toMutableList()
            val layer = updatedLayers.getOrNull(state.activeLayerIndex) ?: return@commitMutation p
            val frames = ensureFrameListSize(layer.frames, p.frameCount)
            val pasted = clip.copy(
                id = UUID.randomUUID().toString(),
                elements = clip.elements.map { it.copy(id = UUID.randomUUID().toString()) },
            )
            frames[state.currentFrameIndex] = pasted
            updatedLayers[state.activeLayerIndex] = layer.copy(frames = frames)
            p.copy(layers = updatedLayers)
        }
        showStatus("Pasted into frame ${state.currentFrameIndex + 1}")
    }

    // Frame-Hold Durations (Draw on 1s, 2s, 3s, 4s...)
    fun adjustCurrentFrameHold(delta: Int) {
        val state = _uiState.value
        commitMutation(recordUndo = true) { p ->
            val updatedLayers = p.layers.toMutableList()
            val layer = updatedLayers.getOrNull(state.activeLayerIndex) ?: return@commitMutation p
            val frames = ensureFrameListSize(layer.frames, p.frameCount)
            val frame = frames[state.currentFrameIndex]
            val nextHold = (frame.holdCount + delta).coerceIn(1, 8)
            frames[state.currentFrameIndex] = frame.copy(holdCount = nextHold)
            updatedLayers[state.activeLayerIndex] = layer.copy(frames = frames)
            p.copy(layers = updatedLayers)
        }
        val newHold = _uiState.value.project?.effectiveHoldForFrame(state.currentFrameIndex) ?: 1
        showStatus("Frame hold: ×$newHold (on ${newHold}s)")
    }

    // Auto Motion Tweening (generate in-betweens from current frame to next frame)
    fun generateInBetweens(count: Int, easing: TweenEasing) {
        val state = _uiState.value
        val project = state.project ?: return
        if (project.frameCount < 2 || state.currentFrameIndex >= project.frameCount - 1) {
            showStatus("Need a next frame to tween toward")
            _uiState.update { it.copy(showTweenDialog = false) }
            return
        }
        val startIdx = state.currentFrameIndex
        val endIdx = startIdx + 1
        commitMutation(recordUndo = true) { p ->
            val newFrameCount = p.frameCount + count
            val updatedLayers = p.layers.map { layer ->
                val frames = ensureFrameListSize(layer.frames, p.frameCount)
                val tweens = TweenEngine.generateInBetweens(frames[startIdx], frames[endIdx], count, easing)
                frames.addAll(endIdx, tweens)
                layer.copy(frames = frames)
            }
            p.copy(frameCount = newFrameCount, layers = updatedLayers)
        }
        _uiState.update { it.copy(showTweenDialog = false) }
        showStatus("Generated $count ${easing.label.lowercase()} in-betweens!")
    }

    // Audio Track management
    fun importAudio(uri: Uri) {
        val project = _uiState.value.project ?: return
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            val track = AudioEngine.importAudioTrack(getApplication(), uri, repository.audioDir)
            _uiState.update { it.copy(isBusy = false) }
            if (track != null) {
                commitMutation(recordUndo = false) { it.copy(audioTrack = track) }
                audioPlayer.prepare(track)
                showStatus("Imported \"${track.displayName}\"")
            } else {
                showStatus("Could not import audio file")
            }
        }
    }

    fun toggleAudioMute() {
        val cur = _uiState.value.project?.audioTrack ?: return
        val updated = cur.copy(isMuted = !cur.isMuted)
        commitMutation(recordUndo = false) { it.copy(audioTrack = updated) }
        audioPlayer.prepare(updated)
        if (updated.isMuted) audioPlayer.pause()
    }

    fun setAudioVolume(volume: Float) {
        val cur = _uiState.value.project?.audioTrack ?: return
        val updated = cur.copy(volume = volume.coerceIn(0f, 1f))
        commitMutation(recordUndo = false) { it.copy(audioTrack = updated) }
        audioPlayer.prepare(updated)
    }

    fun removeAudioTrack() {
        audioPlayer.release()
        commitMutation(recordUndo = false) { it.copy(audioTrack = null) }
        showStatus("Removed audio track")
    }

    // In-App Live Voiceover Recording (AAC .m4a straight onto timeline)
    fun startVoiceRecording() {
        if (_uiState.value.isRecordingVoice) return
        stopPlayback()
        val ok = voiceRecorder.startRecording(getApplication(), repository.audioDir)
        if (!ok) {
            showStatus("Could not start microphone recorder")
            return
        }
        _uiState.update { it.copy(isRecordingVoice = true, recordingElapsedMs = 0L) }
        recordingTimerJob?.cancel()
        recordingTimerJob = viewModelScope.launch {
            while (voiceRecorder.isRecording) {
                _uiState.update { it.copy(recordingElapsedMs = voiceRecorder.elapsedMs) }
                delay(120L)
            }
        }
    }

    fun stopVoiceRecording() {
        if (!_uiState.value.isRecordingVoice) return
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        val file = voiceRecorder.stopRecording()
        _uiState.update { it.copy(isRecordingVoice = false, recordingElapsedMs = 0L, isBusy = file != null) }
        if (file == null) {
            showStatus("Recording discarded (too short)")
            return
        }
        viewModelScope.launch {
            val stamp = (System.currentTimeMillis() % 10000).toString()
            val track = AudioEngine.createTrackFromFile(file, "Voiceover $stamp.m4a")
            _uiState.update { it.copy(isBusy = false) }
            if (track != null) {
                commitMutation(recordUndo = false) { it.copy(audioTrack = track) }
                audioPlayer.prepare(track)
                showStatus("Attached voiceover (${"%.1f".format(track.durationMs / 1000f)}s)")
            } else {
                showStatus("Could not process voiceover")
            }
        }
    }

    fun cancelVoiceRecording() {
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        voiceRecorder.cancel()
        _uiState.update { it.copy(isRecordingVoice = false, recordingElapsedMs = 0L) }
    }

    // Playback & timeline (respects frame holdCount + synced audio + SFX + scrub tick!)
    fun selectFrame(index: Int) {
        val p = _uiState.value.project ?: return
        val safe = index.coerceIn(0, (p.frameCount - 1).coerceAtLeast(0))
        val changed = safe != _uiState.value.currentFrameIndex
        _uiState.update { it.copy(currentFrameIndex = safe, selectedElementId = null) }
        if (changed && _uiState.value.audioScrubEnabled) {
            playScrubTick()
        }
    }

    fun stepFrame(delta: Int) {
        val p = _uiState.value.project ?: return
        if (p.frameCount <= 0) return
        stopPlayback()
        val next = (_uiState.value.currentFrameIndex + delta + p.frameCount) % p.frameCount
        _uiState.update { it.copy(currentFrameIndex = next, selectedElementId = null) }
        if (_uiState.value.audioScrubEnabled) playScrubTick()
    }

    fun togglePlayback() {
        if (_uiState.value.isPlaying) stopPlayback() else startPlayback()
    }

    fun toggleLooping() = _uiState.update { it.copy(isLooping = !it.isLooping) }

    private fun startPlayback() {
        val p = _uiState.value.project ?: return
        val loopStart = p.effectiveLoopStart
        val loopEnd = p.effectiveLoopEnd
        if (p.frameCount <= 1 || loopEnd <= loopStart) return
        playbackJob?.cancel()
        val initialIdx = _uiState.value.currentFrameIndex.coerceIn(loopStart, loopEnd)
        _uiState.update { it.copy(isPlaying = true, currentFrameIndex = initialIdx, selectedElementId = null) }

        val startExpanded = p.startExpandedIndexOf(initialIdx)
        val startMs = (startExpanded * 1000L) / p.fps.coerceIn(1, 60)
        audioPlayer.startFrom(startMs, p.audioTrack)
        playSfxAtFrame(p, initialIdx)

        playbackJob = viewModelScope.launch {
            while (true) {
                val curState = _uiState.value
                val proj = curState.project ?: break
                val rStart = proj.effectiveLoopStart
                val rEnd = proj.effectiveLoopEnd
                val hold = proj.effectiveHoldForFrame(curState.currentFrameIndex)
                val frameDelayMs = ((1000L * hold) / proj.fps.coerceIn(1, 60)).coerceAtLeast(16L)
                delay(frameDelayMs)
                val nextIdx = curState.currentFrameIndex + 1
                if (nextIdx > rEnd) {
                    if (curState.isLooping) {
                        _uiState.update { it.copy(currentFrameIndex = rStart) }
                        val loopMs = (proj.startExpandedIndexOf(rStart) * 1000L) / proj.fps.coerceIn(1, 60)
                        audioPlayer.startFrom(loopMs, proj.audioTrack)
                        playSfxAtFrame(proj, rStart)
                    } else {
                        _uiState.update { it.copy(isPlaying = false, currentFrameIndex = rStart) }
                        audioPlayer.pause()
                        stopAllSfx()
                        break
                    }
                } else {
                    _uiState.update { it.copy(currentFrameIndex = nextIdx) }
                    playSfxAtFrame(proj, nextIdx)
                }
            }
        }
    }

    private fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        audioPlayer.pause()
        stopAllSfx()
        _uiState.update { it.copy(isPlaying = false) }
    }

    fun addBlankFrameAfterCurrent() {
        stopPlayback()
        val insertIdx = _uiState.value.currentFrameIndex + 1
        commitMutation(recordUndo = true) { p ->
            val newCount = p.frameCount + 1
            val updatedLayers = p.layers.map { layer ->
                val frames = ensureFrameListSize(layer.frames, p.frameCount)
                val safePos = insertIdx.coerceIn(0, frames.size)
                frames.add(safePos, FrameData())
                layer.copy(frames = frames)
            }
            p.copy(frameCount = newCount, layers = updatedLayers)
        }
        _uiState.update { it.copy(currentFrameIndex = insertIdx.coerceAtMost((it.project?.frameCount ?: 1) - 1)) }
        showStatus("Added frame ${insertIdx + 1}")
    }

    fun duplicateCurrentFrame() {
        stopPlayback()
        val srcIdx = _uiState.value.currentFrameIndex
        commitMutation(recordUndo = true) { p ->
            val newCount = p.frameCount + 1
            val updatedLayers = p.layers.map { layer ->
                val frames = ensureFrameListSize(layer.frames, p.frameCount)
                val safeSrc = srcIdx.coerceIn(0, (frames.size - 1).coerceAtLeast(0))
                val copy = frames[safeSrc].copy(id = UUID.randomUUID().toString())
                frames.add((safeSrc + 1).coerceAtMost(frames.size), copy)
                layer.copy(frames = frames)
            }
            p.copy(frameCount = newCount, layers = updatedLayers)
        }
        _uiState.update { it.copy(currentFrameIndex = srcIdx + 1) }
        showStatus("Duplicated frame ${srcIdx + 1}")
    }

    fun clearActiveLayerOnCurrentFrame() {
        val state = _uiState.value
        commitMutation(recordUndo = true) { p ->
            val updatedLayers = p.layers.toMutableList()
            val layer = updatedLayers.getOrNull(state.activeLayerIndex) ?: return@commitMutation p
            val frames = ensureFrameListSize(layer.frames, p.frameCount)
            frames[state.currentFrameIndex] = FrameData()
            updatedLayers[state.activeLayerIndex] = layer.copy(frames = frames)
            p.copy(layers = updatedLayers)
        }
        _uiState.update { it.copy(selectedElementId = null) }
        showStatus("Cleared current frame")
    }

    fun deleteCurrentFrame() {
        val p = _uiState.value.project ?: return
        if (p.frameCount <= 1) {
            clearActiveLayerOnCurrentFrame()
            return
        }
        stopPlayback()
        val delIdx = _uiState.value.currentFrameIndex
        commitMutation(recordUndo = true) { proj ->
            val newCount = proj.frameCount - 1
            val updatedLayers = proj.layers.map { layer ->
                val frames = ensureFrameListSize(layer.frames, proj.frameCount)
                if (delIdx in frames.indices) frames.removeAt(delIdx)
                layer.copy(frames = frames)
            }
            proj.copy(frameCount = newCount, layers = updatedLayers)
        }
        _uiState.update { it.copy(selectedElementId = null) }
        showStatus("Deleted frame ${delIdx + 1}")
    }

    // Layer management
    fun selectLayer(index: Int) {
        val p = _uiState.value.project ?: return
        if (index in p.layers.indices) {
            _uiState.update { it.copy(activeLayerIndex = index, selectedElementId = null) }
        }
    }

    fun addLayer() {
        commitMutation(recordUndo = true) { p ->
            val newLayer = LayerData(name = "Layer ${p.layers.size + 1}", frames = List(p.frameCount) { FrameData() })
            p.copy(layers = p.layers + newLayer)
        }
        _uiState.update { it.copy(activeLayerIndex = ((it.project?.layers?.size ?: 1) - 1).coerceAtLeast(0)) }
    }

    fun toggleLayerVisibility(index: Int) {
        commitMutation(recordUndo = false) { p ->
            val updated = p.layers.toMutableList()
            val layer = updated.getOrNull(index) ?: return@commitMutation p
            updated[index] = layer.copy(isVisible = !layer.isVisible)
            p.copy(layers = updated)
        }
    }

    fun toggleLayerLock(index: Int) {
        commitMutation(recordUndo = false) { p ->
            val updated = p.layers.toMutableList()
            val layer = updated.getOrNull(index) ?: return@commitMutation p
            updated[index] = layer.copy(isLocked = !layer.isLocked)
            p.copy(layers = updated)
        }
    }

    fun deleteLayer(index: Int) {
        val p = _uiState.value.project ?: return
        if (p.layers.size <= 1) {
            showStatus("At least one layer is required")
            return
        }
        commitMutation(recordUndo = true) { proj ->
            val updated = proj.layers.toMutableList().apply { if (index in indices) removeAt(index) }
            proj.copy(layers = updated)
        }
    }

    fun setLayerBlendMode(index: Int, mode: LayerBlendMode) {
        commitMutation(recordUndo = false) { p ->
            val updated = p.layers.toMutableList()
            val layer = updated.getOrNull(index) ?: return@commitMutation p
            updated[index] = layer.copy(blendMode = mode)
            p.copy(layers = updated)
        }
    }

    fun setLayerOpacity(index: Int, opacity: Float) {
        commitMutation(recordUndo = false) { p ->
            val updated = p.layers.toMutableList()
            val layer = updated.getOrNull(index) ?: return@commitMutation p
            updated[index] = layer.copy(opacity = opacity.coerceIn(0.05f, 1f))
            p.copy(layers = updated)
        }
    }

    fun moveLayer(index: Int, delta: Int) {
        val p = _uiState.value.project ?: return
        val target = index + delta
        if (index !in p.layers.indices || target !in p.layers.indices) return
        commitMutation(recordUndo = true) { proj ->
            val updated = proj.layers.toMutableList()
            val item = updated.removeAt(index)
            updated.add(target, item)
            proj.copy(layers = updated)
        }
        _uiState.update { it.copy(activeLayerIndex = target) }
    }

    fun toggleLayerAlphaLock(index: Int) {
        commitMutation(recordUndo = false) { p ->
            val updated = p.layers.toMutableList()
            val layer = updated.getOrNull(index) ?: return@commitMutation p
            updated[index] = layer.copy(alphaLock = !layer.alphaLock)
            p.copy(layers = updated)
        }
        val locked = _uiState.value.project?.layers?.getOrNull(index)?.alphaLock == true
        showStatus(if (locked) "Alpha-Lock ON (new strokes clip inside layer)" else "Alpha-Lock OFF")
    }

    fun duplicateLayer(index: Int) {
        val p = _uiState.value.project ?: return
        val src = p.layers.getOrNull(index) ?: return
        val copy = src.copy(
            id = UUID.randomUUID().toString(),
            name = "${src.name} Copy",
            frames = src.frames.map { f ->
                f.copy(
                    id = UUID.randomUUID().toString(),
                    elements = f.elements.map { it.copy(id = UUID.randomUUID().toString()) },
                )
            },
        )
        commitMutation(recordUndo = true) { proj ->
            val updated = proj.layers.toMutableList()
            updated.add((index + 1).coerceAtMost(updated.size), copy)
            proj.copy(layers = updated)
        }
        _uiState.update { it.copy(activeLayerIndex = (index + 1).coerceAtMost((it.project?.layers?.size ?: 1) - 1)) }
        showStatus("Duplicated \"${src.name}\"")
    }

    fun mergeLayerDown(index: Int) {
        val p = _uiState.value.project ?: return
        if (index <= 0 || index !in p.layers.indices) {
            showStatus("No layer below to merge into")
            return
        }
        val upper = p.layers[index]
        val lower = p.layers[index - 1]
        commitMutation(recordUndo = true) { proj ->
            val mergedFrames = List(proj.frameCount) { fIdx ->
                val lFrame = lower.frames.getOrNull(fIdx) ?: FrameData()
                val uFrame = upper.frames.getOrNull(fIdx) ?: FrameData()
                lFrame.copy(
                    elements = lFrame.elements + uFrame.elements.map { it.copy(opacity = (it.opacity * upper.opacity).coerceIn(0.05f, 1f)) },
                    backgroundImagePath = lFrame.backgroundImagePath ?: uFrame.backgroundImagePath,
                )
            }
            val updated = proj.layers.toMutableList()
            updated[index - 1] = lower.copy(frames = mergedFrames)
            updated.removeAt(index)
            proj.copy(layers = updated)
        }
        _uiState.update { it.copy(activeLayerIndex = index - 1, selectedElementId = null, selectedElementIds = emptySet()) }
        showStatus("Merged \"${upper.name}\" into \"${lower.name}\"")
    }

    fun importRotoscopeVideo(uri: Uri) {
        val project = _uiState.value.project ?: return
        if (_uiState.value.isBusy) return
        stopPlayback()
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            val rotoLayer = RotoscopeEngine.importVideoAsLayer(
                context = getApplication(),
                videoUri = uri,
                frameCount = project.frameCount,
                mediaDir = repository.mediaDir,
            )
            _uiState.update { it.copy(isBusy = false) }
            if (rotoLayer != null) {
                commitMutation(recordUndo = true) { p ->
                    p.copy(layers = listOf(rotoLayer) + p.layers)
                }
                _uiState.update { it.copy(activeLayerIndex = (_uiState.value.activeLayerIndex + 1).coerceAtMost((it.project?.layers?.size ?: 1) - 1)) }
                showStatus("Added Rotoscope video layer (${project.frameCount} frames)")
            } else {
                showStatus("Could not extract frames from video")
            }
        }
    }

    // Stylus-only palm rejection mode
    fun setStylusOnlyMode(enabled: Boolean) {
        repository.setStylusOnlyMode(enabled)
        _uiState.update { it.copy(stylusOnlyMode = enabled) }
        showStatus(if (enabled) "Stylus-only draw mode ON" else "Finger + stylus draw enabled")
    }

    // CineCam virtual camera keyframes
    fun toggleCameraPreview() = _uiState.update { it.copy(applyCameraPreview = !it.applyCameraPreview) }

    fun updateCurrentCameraKeyframe(transform: (CameraKeyframe) -> CameraKeyframe) {
        val frameIdx = _uiState.value.currentFrameIndex
        commitMutation(recordUndo = false) { p ->
            val existing = p.cameraKeyframes.firstOrNull { it.frameIndex == frameIdx } ?: p.evaluateCamera(frameIdx)
            val updatedKf = transform(existing).copy(frameIndex = frameIdx)
            val list = p.cameraKeyframes.filterNot { it.frameIndex == frameIdx } + updatedKf
            p.copy(cameraKeyframes = list.sortedBy { it.frameIndex })
        }
    }

    fun removeCurrentCameraKeyframe() {
        val frameIdx = _uiState.value.currentFrameIndex
        commitMutation(recordUndo = true) { p ->
            p.copy(cameraKeyframes = p.cameraKeyframes.filterNot { it.frameIndex == frameIdx })
        }
        showStatus("Removed camera keyframe on F${frameIdx + 1}")
    }

    fun resetCameraKeyframes() {
        commitMutation(recordUndo = true) { p -> p.copy(cameraKeyframes = emptyList()) }
        showStatus("Camera reset")
    }

    // Editable .weanim backup export
    fun exportProjectBackup(onReady: (File) -> Unit) {
        val project = _uiState.value.project ?: return
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) {
                runCatching { ProjectBackupManager.exportProjectBackup(project, repository.backupsDir) }.getOrNull()
            }
            _uiState.update { it.copy(isBusy = false) }
            if (file != null) {
                onReady(file)
            } else {
                showStatus("Backup failed")
            }
        }
    }

    fun importBackgroundImage(uri: Uri) {
        val project = _uiState.value.project ?: return
        viewModelScope.launch {
            val savedPath = repository.copyPickedImageToMedia(uri, project.id)
            if (savedPath == null) {
                showStatus("Could not import image")
                return@launch
            }
            commitMutation(recordUndo = true) { p ->
                val bgLayer = LayerData(
                    name = "Photo BG",
                    frames = List(p.frameCount) { FrameData() },
                    staticImagePath = savedPath,
                )
                p.copy(layers = listOf(bgLayer) + p.layers)
            }
            showStatus("Imported image layer")
        }
    }

    // Wave 4: Guides (Ruler, Ellipse, 1-Pt / 2-Pt Perspective)
    fun updateGuideConfig(transform: (GuideConfig) -> GuideConfig) {
        commitMutation(recordUndo = false) { p -> p.copy(guideConfig = transform(p.guideConfig)) }
    }

    fun resetGuideConfig() {
        commitMutation(recordUndo = false) { p -> p.copy(guideConfig = GuideConfig(mode = p.guideConfig.mode)) }
        showStatus("Guide reset")
    }

    // Wave 4: Loop In/Out Range Markers
    fun setLoopInFrame(frameIndex: Int = _uiState.value.currentFrameIndex) {
        commitMutation(recordUndo = false) { p ->
            val safe = frameIndex.coerceIn(0, (p.frameCount - 1).coerceAtLeast(0))
            val out = p.loopOutFrame?.coerceAtLeast(safe)
            p.copy(loopInFrame = safe, loopOutFrame = out)
        }
        showStatus("Loop In set at F${frameIndex + 1}")
    }

    fun setLoopOutFrame(frameIndex: Int = _uiState.value.currentFrameIndex) {
        commitMutation(recordUndo = false) { p ->
            val safe = frameIndex.coerceIn(0, (p.frameCount - 1).coerceAtLeast(0))
            val inp = p.loopInFrame?.coerceAtMost(safe)
            p.copy(loopInFrame = inp, loopOutFrame = safe)
        }
        showStatus("Loop Out set at F${frameIndex + 1}")
    }

    fun clearLoopRange() {
        commitMutation(recordUndo = false) { p -> p.copy(loopInFrame = null, loopOutFrame = null) }
        showStatus("Cleared loop range")
    }

    // Wave 4: Frame Tags (Key / Breakdown / In-Between) & Labels for Exposure Sheet
    fun setFrameTag(frameIndex: Int, tag: FrameTag) {
        val layerIdx = _uiState.value.activeLayerIndex
        commitMutation(recordUndo = false) { p ->
            val updated = p.layers.toMutableList()
            val layer = updated.getOrNull(layerIdx) ?: return@commitMutation p
            val frames = ensureFrameListSize(layer.frames, p.frameCount)
            frames[frameIndex] = frames[frameIndex].copy(tag = tag)
            updated[layerIdx] = layer.copy(frames = frames)
            p.copy(layers = updated)
        }
    }

    fun cycleFrameTag(frameIndex: Int = _uiState.value.currentFrameIndex) {
        val p = _uiState.value.project ?: return
        val cur = p.layers.getOrNull(_uiState.value.activeLayerIndex)?.frames?.getOrNull(frameIndex)?.tag ?: FrameTag.NONE
        val entries = FrameTag.entries
        val next = entries[(entries.indexOf(cur) + 1) % entries.size]
        setFrameTag(frameIndex, next)
        showStatus(if (next == FrameTag.NONE) "F${frameIndex + 1} tag cleared" else "F${frameIndex + 1} tagged ${next.label}")
    }

    fun setFrameLabel(frameIndex: Int, label: String) {
        val layerIdx = _uiState.value.activeLayerIndex
        commitMutation(recordUndo = false) { p ->
            val updated = p.layers.toMutableList()
            val layer = updated.getOrNull(layerIdx) ?: return@commitMutation p
            val frames = ensureFrameListSize(layer.frames, p.frameCount)
            frames[frameIndex] = frames[frameIndex].copy(label = label.take(24))
            updated[layerIdx] = layer.copy(frames = frames)
            p.copy(layers = updated)
        }
    }

    // Wave 4: Named Scene Markers
    fun addOrUpdateSceneMarker(frameIndex: Int, name: String, colorArgb: Long = 0xFFFFD166) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            removeSceneMarker(frameIndex)
            return
        }
        commitMutation(recordUndo = false) { p ->
            val others = p.sceneMarkers.filterNot { it.frameIndex == frameIndex }
            p.copy(sceneMarkers = (others + SceneMarker(frameIndex, trimmed.take(20), colorArgb)).sortedBy { it.frameIndex })
        }
        _uiState.update { it.copy(showMarkerDialog = false) }
        showStatus("Marker \"$trimmed\" at F${frameIndex + 1}")
    }

    fun removeSceneMarker(frameIndex: Int) {
        commitMutation(recordUndo = false) { p ->
            p.copy(sceneMarkers = p.sceneMarkers.filterNot { it.frameIndex == frameIndex })
        }
        _uiState.update { it.copy(showMarkerDialog = false) }
    }

    // Wave 4: Floating Reference Image Window
    fun importReferenceImage(uri: Uri) {
        val project = _uiState.value.project ?: return
        viewModelScope.launch {
            val savedPath = repository.copyPickedImageToMedia(uri, project.id)
            if (savedPath == null) {
                showStatus("Could not load reference image")
                return@launch
            }
            commitMutation(recordUndo = false) { it.copy(referenceImagePath = savedPath) }
            _uiState.update { it.copy(showReferenceOverlay = true) }
            showStatus("Reference window opened")
        }
    }

    fun toggleReferenceOverlay() {
        val hasRef = _uiState.value.project?.referenceImagePath != null
        if (hasRef) {
            _uiState.update { it.copy(showReferenceOverlay = !it.showReferenceOverlay) }
        }
    }

    fun removeReferenceImage() {
        commitMutation(recordUndo = false) { it.copy(referenceImagePath = null) }
        _uiState.update { it.copy(showReferenceOverlay = false) }
    }

    fun setReferenceOpacity(opacity: Float) = _uiState.update { it.copy(referenceOpacity = opacity.coerceIn(0.25f, 1f)) }
    fun setReferenceScale(scale: Float) = _uiState.update { it.copy(referenceScale = scale.coerceIn(0.65f, 1.85f)) }

    // Wave 5: Layer Effects & Color Grading
    fun updateLayerEffects(index: Int, transform: (LayerEffectConfig) -> LayerEffectConfig) {
        commitMutation(recordUndo = false) { p ->
            val updated = p.layers.toMutableList()
            val layer = updated.getOrNull(index) ?: return@commitMutation p
            updated[index] = layer.copy(effects = transform(layer.effects))
            p.copy(layers = updated)
        }
    }

    fun resetLayerEffects(index: Int) {
        updateLayerEffects(index) { LayerEffectConfig() }
        showStatus("Reset layer FX")
    }

    // Wave 5: Frame-Anchored SFX Clips & Audio Scrub
    fun importSfxClip(uri: Uri) {
        val state = _uiState.value
        val frameIdx = state.currentFrameIndex
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            val track = AudioEngine.importAudioTrack(getApplication(), uri, repository.audioDir)
            _uiState.update { it.copy(isBusy = false) }
            if (track != null) {
                val clip = SfxClip(
                    filePath = track.filePath,
                    displayName = track.displayName,
                    frameIndex = frameIdx,
                    volume = 1f,
                    isMuted = false,
                )
                commitMutation(recordUndo = true) { p ->
                    p.copy(sfxClips = (p.sfxClips + clip).sortedBy { it.frameIndex })
                }
                showStatus("Anchored SFX \"${clip.displayName}\" at F${frameIdx + 1}")
            } else {
                showStatus("Could not import SFX clip")
            }
        }
    }

    fun toggleSfxMute(clipId: String) {
        commitMutation(recordUndo = false) { p ->
            p.copy(sfxClips = p.sfxClips.map { if (it.id == clipId) it.copy(isMuted = !it.isMuted) else it })
        }
    }

    fun setSfxVolume(clipId: String, volume: Float) {
        commitMutation(recordUndo = false) { p ->
            p.copy(sfxClips = p.sfxClips.map { if (it.id == clipId) it.copy(volume = volume.coerceIn(0f, 1f)) else it })
        }
    }

    fun removeSfxClip(clipId: String) {
        commitMutation(recordUndo = true) { p ->
            p.copy(sfxClips = p.sfxClips.filterNot { it.id == clipId })
        }
    }

    private fun playSfxAtFrame(project: ProjectData, frameIndex: Int) {
        val clips = project.sfxClips.filter { !it.isMuted && it.frameIndex == frameIndex }
        if (clips.isEmpty()) return
        for (clip in clips) {
            val f = File(clip.filePath)
            if (!f.exists()) continue
            runCatching {
                val mp = MediaPlayer().apply {
                    setDataSource(f.absolutePath)
                    setVolume(clip.volume, clip.volume)
                    setOnCompletionListener { player ->
                        runCatching { player.release() }
                        activeSfxPlayers.remove(player)
                    }
                    setOnErrorListener { player, _, _ ->
                        runCatching { player.release() }
                        activeSfxPlayers.remove(player)
                        true
                    }
                    prepare()
                    start()
                }
                activeSfxPlayers.add(mp)
            }
        }
    }

    private fun stopAllSfx() {
        val copy = activeSfxPlayers.toList()
        activeSfxPlayers.clear()
        for (mp in copy) {
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
    }

    private fun playScrubTick() {
        runCatching {
            val tg = scrubTone ?: ToneGenerator(AudioManager.STREAM_MUSIC, 30).also { scrubTone = it }
            tg.startTone(ToneGenerator.TONE_PROP_BEEP, 18)
        }
    }

    fun setAudioScrubEnabled(enabled: Boolean) {
        repository.setAudioScrubEnabled(enabled)
        _uiState.update { it.copy(audioScrubEnabled = enabled) }
        showStatus(if (enabled) "Audio scrub click ON" else "Audio scrub click OFF")
    }

    fun setPressureCurve(curve: Float) {
        val clamped = curve.coerceIn(0.5f, 2.0f)
        repository.setPressureCurve(clamped)
        _uiState.update { it.copy(pressureCurve = clamped) }
    }

    // Wave 5: Reusable Pose & Prop Symbol Library
    fun saveSelectionAsSymbol(name: String) {
        val state = _uiState.value
        val project = state.project ?: return
        val frame = project.layers.getOrNull(state.activeLayerIndex)?.frames?.getOrNull(state.currentFrameIndex) ?: return
        val selIds = currentSelectionIds(state)
        val sourceEls = if (selIds.isNotEmpty()) {
            frame.elements.filter { it.id in selIds }
        } else {
            frame.elements.filter { !it.isEraser && it.fillBitmapPath == null && it.fillColorArgb == null }
        }
        if (sourceEls.isEmpty()) {
            showStatus("Draw or select strokes first")
            return
        }
        val sym = SymbolItem(
            name = name.trim().ifBlank { "Pose ${_uiState.value.symbols.size + 1}" }.take(24),
            elements = sourceEls.map { it.copy(id = UUID.randomUUID().toString()) },
        )
        val updated = listOf(sym) + state.symbols
        repository.saveSymbols(updated)
        _uiState.update { it.copy(symbols = updated) }
        showStatus("Saved symbol \"${sym.name}\"")
    }

    fun insertSymbol(symbol: SymbolItem) {
        val state = _uiState.value
        val project = state.project ?: return
        val layer = project.layers.getOrNull(state.activeLayerIndex) ?: return
        if (layer.isLocked) {
            showStatus("Layer \"${layer.name}\" is locked")
            return
        }
        val stamped = symbol.elements.map { it.copy(id = UUID.randomUUID().toString()) }
        commitMutation(recordUndo = true) { p ->
            val updated = p.layers.toMutableList()
            val target = updated[state.activeLayerIndex]
            val frames = ensureFrameListSize(target.frames, p.frameCount)
            val frame = frames[state.currentFrameIndex]
            frames[state.currentFrameIndex] = frame.copy(elements = frame.elements + stamped)
            updated[state.activeLayerIndex] = target.copy(frames = frames)
            p.copy(layers = updated)
        }
        _uiState.update {
            it.copy(
                activeTool = DrawingTool.SELECT,
                selectedElementId = null,
                selectedElementIds = stamped.map { el -> el.id }.toSet(),
                showSymbolDialog = false,
            )
        }
        showStatus("Inserted \"${symbol.name}\"")
    }

    fun deleteSymbol(symbolId: String) {
        val updated = _uiState.value.symbols.filterNot { it.id == symbolId }
        repository.saveSymbols(updated)
        _uiState.update { it.copy(symbols = updated) }
    }

    // Wave 5: Storyboard Frame Reorder / Duplicate / Delete at Index
    fun reorderFrame(fromIndex: Int, toIndex: Int) {
        val p = _uiState.value.project ?: return
        if (fromIndex !in 0 until p.frameCount || toIndex !in 0 until p.frameCount || fromIndex == toIndex) return
        stopPlayback()
        commitMutation(recordUndo = true) { proj ->
            val updatedLayers = proj.layers.map { layer ->
                val frames = ensureFrameListSize(layer.frames, proj.frameCount)
                val moved = frames.removeAt(fromIndex)
                frames.add(toIndex, moved)
                layer.copy(frames = frames)
            }
            val updatedSfx = proj.sfxClips.map { sfx ->
                when (sfx.frameIndex) {
                    fromIndex -> sfx.copy(frameIndex = toIndex)
                    in (minOf(fromIndex, toIndex)..maxOf(fromIndex, toIndex)) -> {
                        val shift = if (fromIndex < toIndex) -1 else 1
                        sfx.copy(frameIndex = sfx.frameIndex + shift)
                    }
                    else -> sfx
                }
            }
            proj.copy(layers = updatedLayers, sfxClips = updatedSfx.sortedBy { it.frameIndex })
        }
        _uiState.update { it.copy(currentFrameIndex = toIndex) }
    }

    fun duplicateFrameAt(srcIdx: Int) {
        val p = _uiState.value.project ?: return
        if (srcIdx !in 0 until p.frameCount) return
        stopPlayback()
        commitMutation(recordUndo = true) { proj ->
            val updatedLayers = proj.layers.map { layer ->
                val frames = ensureFrameListSize(layer.frames, proj.frameCount)
                val copy = frames[srcIdx].copy(id = UUID.randomUUID().toString())
                frames.add((srcIdx + 1).coerceAtMost(frames.size), copy)
                layer.copy(frames = frames)
            }
            proj.copy(frameCount = proj.frameCount + 1, layers = updatedLayers)
        }
        _uiState.update { it.copy(currentFrameIndex = srcIdx + 1) }
    }

    fun deleteFrameAt(delIdx: Int) {
        val p = _uiState.value.project ?: return
        if (delIdx !in 0 until p.frameCount) return
        if (p.frameCount <= 1) {
            clearActiveLayerOnCurrentFrame()
            return
        }
        stopPlayback()
        commitMutation(recordUndo = true) { proj ->
            val updatedLayers = proj.layers.map { layer ->
                val frames = ensureFrameListSize(layer.frames, proj.frameCount)
                if (delIdx in frames.indices) frames.removeAt(delIdx)
                layer.copy(frames = frames)
            }
            val updatedSfx = proj.sfxClips.filterNot { it.frameIndex == delIdx }.map { sfx ->
                if (sfx.frameIndex > delIdx) sfx.copy(frameIndex = sfx.frameIndex - 1) else sfx
            }
            proj.copy(frameCount = proj.frameCount - 1, layers = updatedLayers, sfxClips = updatedSfx)
        }
        _uiState.update { it.copy(selectedElementId = null) }
    }

    // Wave 6: Layer Clipping Mask Toggle (mask to layer directly below)
    fun toggleLayerClipMask(index: Int) {
        commitMutation(recordUndo = true, historyLabel = "Toggle Clip Mask") { p ->
            val updated = p.layers.toMutableList()
            val layer = updated.getOrNull(index) ?: return@commitMutation p
            updated[index] = layer.copy(clipToLayerBelow = !layer.clipToLayerBelow)
            p.copy(layers = updated)
        }
        val clipped = _uiState.value.project?.layers?.getOrNull(index)?.clipToLayerBelow == true
        showStatus(if (clipped) "Clipping Mask ON (masked to layer below)" else "Clipping Mask OFF")
    }

    // Wave 6: Motion Paths & Speed Graph
    fun applyMotionPath(
        preset: MotionPathPreset,
        startFrame: Int,
        endFrame: Int,
        easeIn: Float,
        easeOut: Float,
        applyToCamera: Boolean,
        rotateAlongPath: Boolean,
    ) {
        val state = _uiState.value
        val project = state.project ?: return
        if (applyToCamera) {
            val kfs = MotionPathEngine.generateCameraKeyframes(startFrame, endFrame, preset, easeIn, easeOut)
            commitMutation(recordUndo = true, historyLabel = "Camera Path (${preset.label})") { p ->
                val kept = p.cameraKeyframes.filterNot { it.frameIndex in startFrame..endFrame }
                p.copy(cameraKeyframes = (kept + kfs).sortedBy { it.frameIndex })
            }
            _uiState.update { it.copy(showMotionPathDialog = false) }
            showStatus("Applied ${preset.label} camera path (F${startFrame + 1}–F${endFrame + 1})")
            return
        }

        val layer = project.layers.getOrNull(state.activeLayerIndex) ?: return
        val srcFrame = layer.frames.getOrNull(state.currentFrameIndex) ?: return
        val selIds = currentSelectionIds(state)
        val sourceEls = if (selIds.isNotEmpty()) {
            srcFrame.elements.filter { it.id in selIds }
        } else {
            srcFrame.elements.filter { !it.isEraser && it.fillBitmapPath == null && it.fillColorArgb == null }
        }
        if (sourceEls.isEmpty()) {
            showStatus("Draw or select strokes first")
            return
        }
        commitMutation(recordUndo = true, historyLabel = "Motion Path (${preset.label})") { p ->
            val updated = p.layers.toMutableList()
            val target = updated.getOrNull(state.activeLayerIndex) ?: return@commitMutation p
            val frames = ensureFrameListSize(target.frames, p.frameCount)
            MotionPathEngine.applyPathToElements(
                sourceElements = sourceEls,
                frames = frames,
                startFrame = startFrame,
                endFrame = endFrame,
                preset = preset,
                easeIn = easeIn,
                easeOut = easeOut,
                rotateAlongPath = rotateAlongPath,
            )
            updated[state.activeLayerIndex] = target.copy(frames = frames)
            p.copy(layers = updated)
        }
        _uiState.update { it.copy(showMotionPathDialog = false) }
        showStatus("Baked ${preset.label} across F${startFrame + 1}–F${endFrame + 1}")
    }

    // Wave 6: Lip-Sync Viseme Stamps
    fun stampVisemeOnCurrentFrame(shape: VisemeShape, scale: Float = 1f) {
        val state = _uiState.value
        val els = LipSyncEngine.createMouthElements(
            shape = shape,
            scale = scale,
            outlineColorArgb = state.brushColorArgb,
        )
        commitMutation(recordUndo = true, historyLabel = "Stamp Mouth (${shape.code})") { p ->
            val updated = p.layers.toMutableList()
            val target = updated.getOrNull(state.activeLayerIndex) ?: return@commitMutation p
            val frames = ensureFrameListSize(target.frames, p.frameCount)
            val f = frames[state.currentFrameIndex]
            frames[state.currentFrameIndex] = f.copy(elements = f.elements + els)
            updated[state.activeLayerIndex] = target.copy(frames = frames)
            p.copy(layers = updated)
        }
        showStatus("Stamped ${shape.label} on F${state.currentFrameIndex + 1}")
    }

    fun autoStampLipSyncTrack(scale: Float = 1f) {
        val state = _uiState.value
        val project = state.project ?: return
        val visemes = LipSyncEngine.suggestVisemesForProject(project)
        commitMutation(recordUndo = true, historyLabel = "Auto Lip-Sync Track") { p ->
            val newFrames = visemes.map { shape ->
                FrameData(
                    elements = LipSyncEngine.createMouthElements(
                        shape = shape,
                        scale = scale,
                        outlineColorArgb = state.brushColorArgb,
                    )
                )
            }
            val existingIdx = p.layers.indexOfFirst { it.name == "Lip-Sync" }
            val layers = if (existingIdx >= 0) {
                p.layers.toMutableList().apply {
                    this[existingIdx] = this[existingIdx].copy(frames = newFrames, isVisible = true)
                }
            } else {
                p.layers + LayerData(name = "Lip-Sync", frames = newFrames)
            }
            p.copy(layers = layers)
        }
        _uiState.update {
            val lipIdx = (it.project?.layers?.indexOfFirst { l -> l.name == "Lip-Sync" } ?: it.activeLayerIndex).coerceAtLeast(0)
            it.copy(showLipSyncDialog = false, activeLayerIndex = lipIdx)
        }
        showStatus("Generated Lip-Sync mouth track across ${visemes.size} frames!")
    }

    // Dialog toggles
    fun setShowTextDialog(show: Boolean) = _uiState.update { it.copy(showTextDialog = show) }
    fun setShowSettingsDialog(show: Boolean) = _uiState.update { it.copy(showSettingsDialog = show) }
    fun setShowColorPicker(show: Boolean) = _uiState.update { it.copy(showColorPicker = show) }
    fun setShowTweenDialog(show: Boolean) = _uiState.update { it.copy(showTweenDialog = show) }
    fun setShowXSheetDialog(show: Boolean) = _uiState.update { it.copy(showXSheetDialog = show) }
    fun setShowMarkerDialog(show: Boolean) = _uiState.update { it.copy(showMarkerDialog = show) }
    fun setShowSymbolDialog(show: Boolean) = _uiState.update { it.copy(showSymbolDialog = show) }
    fun setShowStoryboardDialog(show: Boolean) = _uiState.update { it.copy(showStoryboardDialog = show) }
    fun setShowMotionPathDialog(show: Boolean) = _uiState.update { it.copy(showMotionPathDialog = show) }
    fun setShowLipSyncDialog(show: Boolean) = _uiState.update { it.copy(showLipSyncDialog = show) }
    fun setShowHistoryDialog(show: Boolean) = _uiState.update { it.copy(showHistoryDialog = show) }
    fun toggleMiniPreview() = _uiState.update { it.copy(showMiniPreview = !it.showMiniPreview) }
    fun toggleRadialMenu() = _uiState.update { it.copy(showRadialMenu = !it.showRadialMenu) }
    fun setShowRadialMenu(show: Boolean) = _uiState.update { it.copy(showRadialMenu = show) }
    fun setShowLayerFxMode(enabled: Boolean) = _uiState.update { it.copy(showLayerFxMode = enabled) }
    fun setShowSfxMode(enabled: Boolean) = _uiState.update { it.copy(showSfxMode = enabled) }
    fun setWatermarkText(text: String) = _uiState.update { it.copy(watermarkText = text.take(28)) }
    fun setShowExportDialog(show: Boolean) = _uiState.update {
        it.copy(showExportDialog = show, exportState = if (!show) ExportUiState.Idle else it.exportState)
    }

    fun clearStatusMessage() = _uiState.update { it.copy(statusMessage = null) }
    private fun showStatus(msg: String) = _uiState.update { it.copy(statusMessage = msg) }

    // Real GIF, MP4, and Sprite Sheet PNG Export (honors frame holds, CineCam, blend modes & audio muxing!)
    fun exportAnimation(
        format: ExportFormat,
        resolution: ExportResolution,
        fps: Int,
        loopCount: Int,
        spriteLayout: SpriteSheetLayout = SpriteSheetLayout.GRID,
        transparentSpriteBg: Boolean = false,
        watermarkText: String = "",
        aspectOverride: Float? = null,
    ) {
        val project = _uiState.value.project ?: return
        stopPlayback()
        _uiState.update { it.copy(exportState = ExportUiState.Rendering(format, 0.02f)) }

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val shortEdge = resolution.shortEdge
                    val targetAspect = (aspectOverride ?: project.aspectRatio).coerceIn(0.4f, 2.5f)
                    val (rawW, rawH) = if (targetAspect >= 1f) {
                        (shortEdge * targetAspect).toInt() to shortEdge
                    } else {
                        shortEdge to (shortEdge / targetAspect).toInt()
                    }
                    val maxEdge = when (format) {
                        ExportFormat.GIF -> 640
                        ExportFormat.SPRITE_SHEET -> 512
                        ExportFormat.MP4, ExportFormat.TIMELAPSE -> 1920
                    }
                    val scale = if (maxOf(rawW, rawH) > maxEdge) maxEdge.toFloat() / maxOf(rawW, rawH) else 1f
                    var outW = ((rawW * scale).toInt() / 2) * 2
                    var outH = ((rawH * scale).toInt() / 2) * 2

                    val safeTitle = project.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24).ifBlank { "animation" }
                    val prefix = if (format == ExportFormat.TIMELAPSE) "${safeTitle}_timelapse" else safeTitle
                    val fileName = "${prefix}_${System.currentTimeMillis()}.${format.extension}"
                    val outFile = File(repository.exportsDir, fileName)

                    val rangeStart = project.effectiveLoopStart
                    val rangeEnd = project.effectiveLoopEnd
                    val rangeFrames = (rangeStart..rangeEnd).toList()

                    val frameProvider: (Int) -> Bitmap = { idx ->
                        val bmp = CanvasRenderer.renderProjectFrameToBitmap(
                            project = project,
                            frameIndex = idx,
                            width = outW,
                            height = outH,
                            includeOnionSkin = false,
                            includeGrid = false,
                            applyCamera = true,
                        )
                        if (watermarkText.isNotBlank() && format != ExportFormat.SPRITE_SHEET) {
                            CanvasRenderer.drawWatermark(bmp, watermarkText)
                        }
                        bmp
                    }

                    val expandedIndices = buildList {
                        for (i in rangeFrames) {
                            repeat(project.effectiveHoldForFrame(i)) { add(i) }
                        }
                    }

                    var exportedFrameCount = expandedIndices.size

                    when (format) {
                        ExportFormat.GIF -> {
                            val baseDelay = (100.0 / fps.coerceIn(1, 50)).roundToInt().coerceAtLeast(2)
                            val delays = rangeFrames.map { idx ->
                                (baseDelay * project.effectiveHoldForFrame(idx)).coerceAtLeast(2)
                            }
                            GifEncoder.encode(
                                outputFile = outFile,
                                width = outW,
                                height = outH,
                                fps = fps,
                                loopForever = true,
                                frameCount = rangeFrames.size,
                                frameProvider = { localIdx -> frameProvider(rangeFrames[localIdx]) },
                                frameDelaysCentis = delays,
                                onProgress = { prog ->
                                    _uiState.update { it.copy(exportState = ExportUiState.Rendering(format, prog)) }
                                },
                            )
                            exportedFrameCount = rangeFrames.size
                        }
                        ExportFormat.MP4 -> {
                            val audioPath = project.audioTrack?.takeIf { !it.isMuted }?.filePath
                            Mp4Exporter.encode(
                                outputFile = outFile,
                                width = outW,
                                height = outH,
                                fps = fps,
                                loopCount = loopCount,
                                frameCount = project.frameCount,
                                frameProvider = frameProvider,
                                expandedFrameIndices = expandedIndices,
                                audioFilePath = audioPath,
                                onProgress = { prog ->
                                    _uiState.update { it.copy(exportState = ExportUiState.Rendering(format, prog)) }
                                },
                            )
                            exportedFrameCount = expandedIndices.size * loopCount
                        }
                        ExportFormat.TIMELAPSE -> {
                            val totalSteps = TimelapseEngine.totalStepCount(project, rangeStart, rangeEnd)
                            Mp4Exporter.encode(
                                outputFile = outFile,
                                width = outW,
                                height = outH,
                                fps = fps.coerceIn(6, 24),
                                loopCount = 1,
                                frameCount = totalSteps,
                                frameProvider = { stepIdx ->
                                    TimelapseEngine.renderStep(project, stepIdx, outW, outH, rangeStart, rangeEnd)
                                },
                                onProgress = { prog ->
                                    _uiState.update { it.copy(exportState = ExportUiState.Rendering(format, prog)) }
                                },
                            )
                            exportedFrameCount = totalSteps
                        }
                        ExportFormat.SPRITE_SHEET -> {
                            val slicedProject = if (project.hasLoopRange) {
                                project.copy(
                                    frameCount = rangeFrames.size,
                                    layers = project.layers.map { l ->
                                        l.copy(frames = rangeFrames.map { idx -> l.frames.getOrNull(idx) ?: FrameData() })
                                    },
                                )
                            } else project
                            val (sheetW, sheetH) = SpriteSheetExporter.encode(
                                outputFile = outFile,
                                project = slicedProject,
                                cellWidth = outW,
                                cellHeight = outH,
                                layout = spriteLayout,
                                transparentBg = transparentSpriteBg,
                                onProgress = { prog ->
                                    _uiState.update { it.copy(exportState = ExportUiState.Rendering(format, prog)) }
                                },
                            )
                            outW = sheetW
                            outH = sheetH
                            exportedFrameCount = slicedProject.frameCount
                        }
                    }

                    val thumbFile = File(repository.exportsDir, "thumb_${System.currentTimeMillis()}.png")
                    val thumbBmp = CanvasRenderer.renderProjectFrameToBitmap(
                        project = project,
                        frameIndex = ((rangeStart + rangeEnd) / 2).coerceIn(0, (project.frameCount - 1).coerceAtLeast(0)),
                        width = 360,
                        height = (360f / project.aspectRatio).toInt().coerceIn(200, 640),
                        includeOnionSkin = false,
                        includeGrid = false,
                        applyCamera = true,
                    )
                    FileOutputStream(thumbFile).use { out ->
                        thumbBmp.compress(Bitmap.CompressFormat.PNG, 90, out)
                    }
                    thumbBmp.recycle()

                    val movie = ExportedMovie(
                        projectId = project.id,
                        title = if (format == ExportFormat.TIMELAPSE) "${project.title} (Timelapse)" else project.title,
                        format = format,
                        filePath = outFile.absolutePath,
                        thumbnailPath = thumbFile.absolutePath,
                        width = outW,
                        height = outH,
                        fps = fps,
                        frameCount = exportedFrameCount,
                        fileSizeBytes = outFile.length(),
                    )
                    repository.recordExportedMovie(movie)
                    movie
                }
            }

            result.fold(
                onSuccess = { movie -> _uiState.update { it.copy(exportState = ExportUiState.Completed(movie)) } },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(exportState = ExportUiState.Error(error.message ?: "Export failed. Try a lower resolution."))
                    }
                },
            )
        }
    }

    private fun ensureFrameListSize(frames: List<FrameData>, targetSize: Int): MutableList<FrameData> {
        val list = frames.toMutableList()
        while (list.size < targetSize) list.add(FrameData())
        return list
    }

    override fun onCleared() {
        stopPlayback()
        stopAllSfx()
        runCatching { scrubTone?.release() }
        scrubTone = null
        recordingTimerJob?.cancel()
        voiceRecorder.cancel()
        audioPlayer.release()
        autoSaveJob?.cancel()
        super.onCleared()
    }
}
