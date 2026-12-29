package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.isMaxTokenStop
import com.example.data.model.BrushStyle
import com.example.data.model.BrushTrackerTag
import com.example.data.model.BrushTuning
import com.example.data.model.CameraKeyframe
import com.example.data.model.CustomBrushPreset
import com.example.data.model.DrawingTool
import com.example.data.model.EnhancePreset
import com.example.data.model.ExportFormat
import com.example.data.model.ExportResolution
import com.example.data.model.ExportedMovie
import com.example.data.model.FillMode
import com.example.data.model.FrameData
import com.example.data.model.FrameTag
import com.example.data.model.GradientStyle
import com.example.data.model.GuideConfig
import com.example.data.model.GuideMode
import com.example.data.model.KeyframeEasing
import com.example.data.model.LassoSelectionOp
import com.example.cloud.CloudMediaInspector
import com.example.data.local.EditorUiPrefs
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
import com.example.data.model.SavedFxPreset
import com.example.data.model.SceneMarker
import com.example.data.model.SceneTransition
import com.example.data.model.SelectMode
import com.example.data.model.SfxClip
import com.example.data.model.ShapeKind
import com.example.data.model.SpriteSheetLayout
import com.example.ai.AiTextFxAgent
import com.example.data.model.StrokeElement
import com.example.data.model.SymbolItem
import com.example.data.model.SymmetryMode
import com.example.data.model.TextAnimationKind
import com.example.data.model.TextEffectKind
import com.example.data.model.TextFontFamily
import com.example.data.model.TextStylePreset
import com.example.data.model.TweenEasing
import com.example.data.model.VisemeShape
import com.example.data.repository.AnimationRepository
import com.example.engine.AssetPackageEngine
import com.example.engine.AudioEngine
import com.example.engine.AudioMixerEngine
import com.example.engine.CanvasRenderer
import com.example.engine.CreativeEffectsEngine
import com.example.engine.TextStudioEngine
import com.example.ui.components.TextSubTab
import com.example.engine.FloodFillEngine
import com.example.engine.GifEncoder
import com.example.engine.LipSyncEngine
import com.example.engine.MotionPathEngine
import com.example.engine.Mp4Exporter
import com.example.engine.ProjectBackupManager
import com.example.engine.RotoscopeEngine
import com.example.engine.SceneSequenceEngine
import com.example.engine.SpriteSheetExporter
import com.example.engine.TimelapseEngine
import com.example.engine.TimelineAudioPlayer
import com.example.engine.TimelineCellEngine
import com.example.engine.TimelineCellRef
import com.example.engine.TweenEngine
import com.example.data.model.LayerRigConfig
import com.example.data.model.PaletteSet
import com.example.data.model.ParticlePreset
import com.example.engine.BeatSyncEngine
import com.example.engine.ColorHarmonyEngine
import com.example.engine.ParticleFxEngine
import com.example.data.model.ActionBurstPreset
import com.example.data.model.ModelSheetPreset
import com.example.data.model.ScreenOverlayConfig
import com.example.engine.ActionBurstEngine
import com.example.engine.ContactSheetExporter
import com.example.engine.LayerCleanupEngine
import com.example.engine.LoopCheckerEngine
import com.example.engine.RigEngine
import com.example.engine.VoiceRecorderEngine
import com.example.data.model.CelShadeMode
import com.example.data.model.CyclePreset
import com.example.data.model.LetterboxPreset
import com.example.data.model.SafeZoneMode
import com.example.data.model.SquashStretchPreset
import com.example.data.model.TransitionPreset
import com.example.engine.CelShadeEngine
import com.example.engine.CycleGuideEngine
import com.example.engine.SquashStretchEngine
import com.example.engine.StrokeCleanupEngine
import com.example.engine.TransitionEngine
import android.util.Log
import com.example.ai.AiAnimationAgent
import com.example.ai.AiAnimationAssistant
import com.example.ai.AiChatMessage
import com.example.ai.AiChatRole
import com.example.ai.AiPaletteResult
import com.example.ai.AiStoryboardResult
import com.example.ai.AiToolExecutionBadge
import com.example.ai.AiToolExecutor
import com.example.ai.AiToolKind
import com.example.ui.components.AiStudioUiState
import com.example.ui.components.WideInspectorTab
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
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
    val blurStrength: Float = 0.65f,
    val brushStyle: BrushStyle = BrushStyle.PEN,
    val brushStabilizer: Float = 0.25f,
    val shapeKind: ShapeKind = ShapeKind.OVAL,
    val shapeFilled: Boolean = false,
    val fillMode: FillMode = FillMode.BUCKET,
    val fillTolerance: Int = 46,
    val selectMode: SelectMode = SelectMode.STROKE,
    val selectedElementId: String? = null,
    val selectedElementIds: Set<String> = emptySet(),
    val selectedLassoPolygon: List<NormalizedPoint> = emptyList(),
    val selectionMoveOnly: Boolean = false,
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
    val showCameraTrackOnTimeline: Boolean = false,
    val viewDrawingsLayerIndex: Int? = null,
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
    val lastLinkedAssetId: String? = null,
    val lastLinkedSelectionIds: Set<String> = emptySet(),
    val lastSavedNewAssetId: String? = null,
    val pendingAssetUndoSnapshot: List<SymbolItem>? = null,
    val pendingAssetUndoLabel: String? = null,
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
    val showLiveMirror: Boolean = false,
    val showRadialMenu: Boolean = false,
    val undoLabels: List<String> = emptyList(),
    val redoLabels: List<String> = emptyList(),
    // Wave 7 fields
    val showParticleDialog: Boolean = false,
    val showRigDialog: Boolean = false,
    val showBeatSyncDialog: Boolean = false,
    val showPaletteSetsDialog: Boolean = false,
    val showStatsDialog: Boolean = false,
    val showMotionHeatmap: Boolean = false,
    val showRigOverlay: Boolean = false,
    val paletteSets: List<PaletteSet> = emptyList(),
    // Wave 8 fields
    val showFinishingDialog: Boolean = false,
    val showActionBurstDialog: Boolean = false,
    val showLoopCheckerDialog: Boolean = false,
    val showLayerCleanupDialog: Boolean = false,
    val showModelSheetGuide: Boolean = false,
    // Wave 9 fields
    val showSquashDialog: Boolean = false,
    val showCycleGuideDialog: Boolean = false,
    val showCelShadeDialog: Boolean = false,
    val showStrokeCleanupDialog: Boolean = false,
    val showTransitionsDialog: Boolean = false,
    // AI Studio fields
    val showAiStudioDialog: Boolean = false,
    val aiChatMinimized: Boolean = false,
    val aiState: AiStudioUiState = AiStudioUiState.Idle,
    val aiChatMessages: List<AiChatMessage> = emptyList(),
    val aiIsThinking: Boolean = false,
    val aiThinkingLabel: String = "",
    val aiChatMode: com.example.ai.AiChatMode = com.example.ai.AiChatMode.DRAW,
    val selectedAiModel: com.example.ai.AiStudioModelOption = com.example.ai.AiStudioModelOption.DEFAULT,
    val selectedAiImageModel: com.example.ai.AiImageModelOption = com.example.ai.AiImageModelOption.DEFAULT,
    val aiMemory: com.example.ai.AiLongTermMemory = com.example.ai.AiLongTermMemory(),
    val aiArtistState: com.example.ai.artist.AiArtistUiState = com.example.ai.artist.AiArtistUiState(),
    val showAiProviderSettings: Boolean = false,
    val aiProviderRegistry: com.example.ai.AiProviderRegistryState = com.example.ai.AiProviderRegistryState(),
    val aiProviderTestResult: com.example.ai.AiProviderConnectionResult? = null,
    val aiProviderTesting: Boolean = false,
    val aiProviderFetchingModels: Boolean = false,
    val aiProviderFetchMessage: String? = null,
    // Scene Management & Keyframe dialogs
    val showSceneManagerDialog: Boolean = false,
    val showKeyframeDialog: Boolean = false,
    val playAllScenes: Boolean = true,
    // Wave 11: live transitions, cross-scene onion skin & wide-screen workspace
    val liveTransitionFromBitmap: Bitmap? = null,
    val liveTransitionType: SceneTransition = SceneTransition.CUT,
    val liveTransitionProgress: Float = 0f,
    val showCrossSceneOnion: Boolean = true,
    val showMotionArc: Boolean = true,
    val wideInspectorTab: WideInspectorTab = WideInspectorTab.TOOLS,
    val wideSidebarOpen: Boolean = true,
    // Per-layer multi-select timeline cells & cross-layer move dialog
    val selectedTimelineCells: Set<TimelineCellRef> = emptySet(),
    val showMoveCellsDialog: Boolean = false,
    // Deep Frame Contents Inspector (z-index, hide/unhide, properties per drawing in a frame)
    val showFrameContentsSheet: Boolean = false,
    val frameContentsLayerIndex: Int? = null,
    val frameContentsFrameIndex: Int? = null,
    val frameContentsBadgeHighlighted: Boolean = false,
    // Independent per-layer trim by default; enable to sync trim across all layers
    val linkTrimAllLayers: Boolean = false,
    // Text Studio fields
    val activeTextSubTab: TextSubTab = TextSubTab.FONTS,
    val textFont: TextFontFamily = TextFontFamily.SANS,
    val textStyle: TextStylePreset = TextStylePreset.BOLD,
    val textEffect: TextEffectKind = TextEffectKind.NONE,
    val textEffectColorArgb: Long = 0xFF00D4FFL,
    val textSizeNorm: Float = 0.09f,
    val textLetterSpacing: Float = 0f,
    val textRotationDeg: Float = 0f,
    val showTextAnimDialog: Boolean = false,
    val showTextToAudioDialog: Boolean = false,
    val showAiTextFxDialog: Boolean = false,
    val isGeneratingAiTextFx: Boolean = false,
    val isSynthesizingTts: Boolean = false,
    val editingTextElementId: String? = null,
    val openTextCategoryNonce: Int = 0,
    // Brush Library fields
    val showBrushesSheet: Boolean = false,
    val favoriteBrushes: List<BrushStyle> = com.example.engine.BrushEngine.defaultFavoriteBrushes,
    val recentBrushes: List<BrushStyle> = com.example.engine.BrushEngine.defaultRecentBrushes,
    val brushTuning: BrushTuning = BrushTuning(),
    val customBrushPresets: List<CustomBrushPreset> = emptyList(),
    // Asset Library & AI Asset Generator fields
    val showAssetLibrarySheet: Boolean = false,
    val assetSheetInitialTab: com.example.ui.components.AssetSheetTab = com.example.ui.components.AssetSheetTab.LIBRARY,
    val showAiAssetDialog: Boolean = false,
    val aiAssetUiState: com.example.ui.components.AiAssetUiState = com.example.ui.components.AiAssetUiState.Idle,
    // Pro Lasso & Cloud Sync status fields
    val lassoSelectionOp: LassoSelectionOp = LassoSelectionOp.REPLACE,
    val missingMediaCount: Int = 0,
    val lastCloudSyncMs: Long? = null,
    val isCloudSyncing: Boolean = false,
    val cloudSyncError: Boolean = false,
    val showCloudBackupSheet: Boolean = false,
    // Adjust & FX Studio keyframes, clipboard & presets
    val copiedLayerEffects: LayerEffectConfig? = null,
    val savedFxPresets: List<SavedFxPreset> = emptyList(),
    // Invisible brush/paint tracker tag stamped onto new strokes & fills
    val activeBrushTagId: String? = null,
)

class EditorViewModel(application: Application) : AndroidViewModel(application) {
    internal val repository = AnimationRepository(application)
    private val audioPlayer = TimelineAudioPlayer()
    private val voiceoverPlayer = TimelineAudioPlayer()
    private val voiceRecorder = VoiceRecorderEngine()
    private var recordingTimerJob: Job? = null
    private var aiChatJob: Job? = null
    private var activeLiveAiMsgId: String? = null
    private val pendingAiSteeringNotes = java.util.Collections.synchronizedList(mutableListOf<String>())
    private val aiRequestPacer = com.example.ai.AiRequestPacer()
    private var scrubTone: ToneGenerator? = null
    private val activeSfxPlayers = mutableListOf<MediaPlayer>()

    internal val _uiState = MutableStateFlow(
        EditorUiState(
            savedPalette = repository.getCustomPalette(),
            stylusOnlyMode = repository.isStylusOnlyMode(),
            pressureCurve = repository.getPressureCurve(),
            audioScrubEnabled = repository.isAudioScrubEnabled(),
            symbols = repository.loadSymbols(),
            paletteSets = ColorHarmonyEngine.builtInPalettes + repository.loadPaletteSets(),
            favoriteBrushes = repository.getFavoriteBrushes(),
            recentBrushes = repository.getRecentBrushes(),
            customBrushPresets = repository.getCustomBrushPresets(),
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

    private val fxPrefs = EditorUiPrefs(application)
    private var copiedLayerFx: LayerEffectConfig? = null

    fun openProject(projectId: String) {
        if (currentProjectId == projectId && _uiState.value.project != null) return
        stopPlayback()
        currentProjectId = projectId
        undoStack.clear()
        redoStack.clear()
        _uiState.value = EditorUiState(
            isLoading = true,
            savedPalette = repository.getCustomPalette(),
            favoriteBrushes = repository.getFavoriteBrushes(),
            recentBrushes = repository.getRecentBrushes(),
            hasCopiedFrame = copiedFrame != null,
            copiedLayerEffects = copiedLayerFx,
            savedFxPresets = fxPrefs.loadFxPresets(),
        )

        viewModelScope.launch {
            val loaded = repository.loadProject(projectId)
            if (loaded != null) {
                val topLayerIdx = (loaded.layers.size - 1).coerceAtLeast(0)
                val uiPrefs = EditorUiPrefs(getApplication())
                val audit = CloudMediaInspector.inspect(loaded)
                audioPlayer.prepare(loaded.audioTrack)
                voiceoverPlayer.prepare(loaded.voiceoverTrack)
                val memDir = File(getApplication<Application>().filesDir, "ai_chat_memory")
                val loadedMemory = com.example.ai.AiStudioMemoryManager.load(memDir, loaded.id)
                val savedModel = com.example.ai.AiStudioModelOption.fromId(uiPrefs.loadAiModelId())
                val savedImgModel = com.example.ai.AiImageModelOption.fromId(uiPrefs.loadAiImageModelId())
                val savedMode = runCatching { com.example.ai.AiChatMode.valueOf(uiPrefs.loadAiChatMode()) }
                    .getOrDefault(com.example.ai.AiChatMode.DRAW)
                val loadedProviderRegistry = com.example.ai.AiProviderStore(getApplication()).loadRegistry()
                val effectiveGeminiModel = if (loadedProviderRegistry.activeProvider.protocol == com.example.ai.AiProviderProtocol.FIREBASE_GEMINI) {
                    com.example.ai.AiStudioModelOption.fromId(loadedProviderRegistry.activeModelId)
                } else {
                    savedModel
                }
                com.example.ai.AiImageStudioEngine.preferredModelOption = savedImgModel
                AiArtistRuntime.provider = com.example.ai.artist.FirebaseAiArtistProvider(selectedModelOption = effectiveGeminiModel)
                _uiState.value = EditorUiState(
                    isLoading = false,
                    project = loaded,
                    showCameraTrackOnTimeline = loaded.cameraKeyframes.isNotEmpty(),
                    showReferenceOverlay = loaded.referenceImagePath != null,
                    currentFrameIndex = 0,
                    activeLayerIndex = topLayerIdx,
                    savedPalette = repository.getCustomPalette(),
                    stylusOnlyMode = repository.isStylusOnlyMode(),
                    pressureCurve = repository.getPressureCurve(),
                    audioScrubEnabled = repository.isAudioScrubEnabled(),
                    symbols = repository.loadSymbols(),
                    favoriteBrushes = repository.getFavoriteBrushes(),
                    recentBrushes = repository.getRecentBrushes(),
                    hasCopiedFrame = copiedFrame != null,
                    missingMediaCount = audit.missingPaths.size,
                    lastCloudSyncMs = uiPrefs.loadLastCloudSyncMs(loaded.id),
                    aiChatMode = savedMode,
                    selectedAiModel = effectiveGeminiModel,
                    selectedAiImageModel = savedImgModel,
                    aiMemory = loadedMemory,
                    aiProviderRegistry = loadedProviderRegistry,
                )
            } else {
                _uiState.value = EditorUiState(
                    isLoading = false,
                    statusMessage = "Could not open project",
                    savedPalette = repository.getCustomPalette(),
                    favoriteBrushes = repository.getFavoriteBrushes(),
                    recentBrushes = repository.getRecentBrushes(),
                )
            }
        }
    }

    fun closeProjectAndSave(onSaved: () -> Unit = {}) {
        stopPlayback()
        audioPlayer.release()
        voiceoverPlayer.release()
        autoSaveJob?.cancel()
        val project = _uiState.value.project
        if (project == null) {
            onSaved()
            return
        }
        viewModelScope.launch {
            val snapshot = if (project.scenes.isEmpty()) project else project.copy(scenes = project.normalizedScenes())
            repository.saveProject(snapshot, generateThumbnail = true)
            currentProjectId = null
            onSaved()
        }
    }

    internal fun commitMutation(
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
                selectedElementIds = emptySet(),
                selectedLassoPolygon = emptyList(),
                selectionMoveOnly = false,
                selectedTimelineCells = emptySet(),
                showMoveCellsDialog = false,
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
                selectedElementIds = emptySet(),
                selectedLassoPolygon = emptyList(),
                selectionMoveOnly = false,
                selectedTimelineCells = emptySet(),
                showMoveCellsDialog = false,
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
        val state = _uiState.value
        val activeFrame = state.project?.layers?.getOrNull(state.activeLayerIndex)
            ?.frames?.getOrNull(state.currentFrameIndex)
        val existingSelectedText = if (tool == DrawingTool.TEXT && state.selectedElementId != null) {
            activeFrame?.elements?.firstOrNull { it.id == state.selectedElementId && it.textContent != null }
        } else null

        _uiState.update {
            it.copy(
                activeTool = tool,
                inspectorExpanded = true,
                selectedElementId = when (tool) {
                    DrawingTool.SELECT -> it.selectedElementId
                    DrawingTool.TEXT -> existingSelectedText?.id
                    else -> null
                },
                selectedElementIds = when (tool) {
                    DrawingTool.SELECT -> it.selectedElementIds
                    else -> emptySet()
                },
                selectedLassoPolygon = when (tool) {
                    DrawingTool.SELECT -> it.selectedLassoPolygon
                    else -> emptyList()
                },
                selectionMoveOnly = when (tool) {
                    DrawingTool.SELECT -> it.selectionMoveOnly
                    else -> false
                },
                brushColorArgb = existingSelectedText?.colorArgb ?: it.brushColorArgb,
                brushOpacity = existingSelectedText?.opacity ?: it.brushOpacity,
                textFont = existingSelectedText?.textFont ?: it.textFont,
                textStyle = existingSelectedText?.textStyle ?: it.textStyle,
                textEffect = existingSelectedText?.textEffect ?: it.textEffect,
                textEffectColorArgb = existingSelectedText?.textEffectColorArgb ?: it.textEffectColorArgb,
                textSizeNorm = existingSelectedText?.textSizeNorm ?: it.textSizeNorm,
                textLetterSpacing = existingSelectedText?.textLetterSpacing ?: it.textLetterSpacing,
                textRotationDeg = existingSelectedText?.textRotationDeg ?: it.textRotationDeg,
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
    fun setBlurStrength(strength: Float) = _uiState.update { it.copy(blurStrength = strength.coerceIn(0.1f, 1f)) }
    fun setBrushStyle(style: BrushStyle) {
        val nextRecent = (listOf(style) + _uiState.value.recentBrushes).distinct().take(16)
        repository.saveRecentBrushes(nextRecent)
        _uiState.update { it.copy(brushStyle = style, recentBrushes = nextRecent) }
    }

    fun setShowBrushesSheet(show: Boolean) = _uiState.update { it.copy(showBrushesSheet = show) }

    fun toggleFavoriteBrush(style: BrushStyle) {
        val current = _uiState.value.favoriteBrushes
        val next = if (style in current) current.filterNot { it == style } else (listOf(style) + current).distinct()
        repository.saveFavoriteBrushes(next)
        _uiState.update { it.copy(favoriteBrushes = next) }
        showStatus(if (style in next) "Added ${style.label} to Favourites" else "Removed ${style.label} from Favourites")
    }

    fun setBrushTuning(tuning: BrushTuning) {
        _uiState.update { it.copy(brushTuning = tuning.clamped()) }
    }

    fun saveCustomBrushPreset(name: String, baseStyle: BrushStyle, tuning: BrushTuning) {
        val preset = CustomBrushPreset(
            name = name.trim().ifBlank { "${baseStyle.label} Custom" }.take(28),
            baseStyle = baseStyle,
            tuning = tuning.clamped(),
        )
        val updated = (listOf(preset) + _uiState.value.customBrushPresets).take(48)
        repository.saveCustomBrushPresets(updated)
        val nextFavs = (listOf(baseStyle) + _uiState.value.favoriteBrushes).distinct()
        repository.saveFavoriteBrushes(nextFavs)
        _uiState.update {
            it.copy(
                customBrushPresets = updated,
                favoriteBrushes = nextFavs,
                brushStyle = baseStyle,
                brushTuning = preset.tuning,
            )
        }
        showStatus("Saved custom brush \"${preset.name}\"")
    }

    fun applyCustomBrushPreset(preset: CustomBrushPreset) {
        val nextRecent = (listOf(preset.baseStyle) + _uiState.value.recentBrushes).distinct().take(16)
        repository.saveRecentBrushes(nextRecent)
        _uiState.update {
            it.copy(
                activeTool = DrawingTool.DRAW,
                brushStyle = preset.baseStyle,
                brushTuning = preset.tuning.clamped(),
                recentBrushes = nextRecent,
            )
        }
        showStatus("Using \"${preset.name}\"")
    }

    fun deleteCustomBrushPreset(presetId: String) {
        val updated = _uiState.value.customBrushPresets.filterNot { it.id == presetId }
        repository.saveCustomBrushPresets(updated)
        _uiState.update { it.copy(customBrushPresets = updated) }
    }
    fun setShapeKind(kind: ShapeKind) = _uiState.update { it.copy(shapeKind = kind) }
    fun setShapeFilled(filled: Boolean) = _uiState.update { it.copy(shapeFilled = filled) }
    fun setGradientStyle(style: GradientStyle) = _uiState.update { it.copy(gradientStyle = style) }
    fun setGradientEndColor(colorArgb: Long) = _uiState.update { it.copy(gradientEndColorArgb = colorArgb) }
    fun setFillMode(mode: FillMode) = _uiState.update { it.copy(fillMode = mode) }
    fun setFillTolerance(tol: Int) = _uiState.update { it.copy(fillTolerance = tol.coerceIn(10, 120)) }
    fun setSelectMode(mode: SelectMode) = _uiState.update {
        it.copy(
            selectMode = mode,
            selectedElementId = if (mode == SelectMode.LAYER) null else it.selectedElementId,
            selectedLassoPolygon = if (mode == SelectMode.LASSO) it.selectedLassoPolygon else emptyList(),
            selectionMoveOnly = if (mode == SelectMode.LAYER) false else it.selectionMoveOnly,
        )
    }

    fun toggleSelectionMoveOnly() = _uiState.update {
        it.copy(selectionMoveOnly = !it.selectionMoveOnly)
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
        val stampTag = if (!element.isEraser) (element.trackerTagId ?: state.activeBrushTagId) else null
        val prepared = element.copy(
            alphaClipped = if (clipAlpha) true else element.alphaClipped,
            trackerTagId = stampTag,
        )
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
                    trackerTagId = state.activeBrushTagId,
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
            trackerTagId = state.activeBrushTagId,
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
            _uiState.update { it.copy(showTextDialog = false, editingTextElementId = null) }
            return
        }
        val state = _uiState.value
        val editingId = state.editingTextElementId
        if (editingId != null) {
            commitMutation(recordUndo = true, historyLabel = "Edit text") { proj ->
                val layers = proj.layers.toMutableList()
                val layer = layers.getOrNull(state.activeLayerIndex) ?: return@commitMutation proj
                val frames = ensureFrameListSize(layer.frames, proj.frameCount)
                val frame = frames.getOrNull(state.currentFrameIndex) ?: return@commitMutation proj
                frames[state.currentFrameIndex] = frame.copy(
                    elements = frame.elements.map { el ->
                        if (el.id == editingId && el.textContent != null) el.copy(textContent = trimmed) else el
                    },
                )
                layers[state.activeLayerIndex] = layer.copy(frames = frames)
                proj.copy(layers = layers)
            }
            _uiState.update {
                it.copy(
                    showTextDialog = false,
                    editingTextElementId = null,
                    activeTool = DrawingTool.TEXT,
                    selectedElementId = editingId,
                    selectedElementIds = emptySet(),
                    inspectorExpanded = true,
                )
            }
            return
        }
        val el = StrokeElement(
            points = listOf(NormalizedPoint(0.5f, 0.5f)),
            colorArgb = state.brushColorArgb,
            opacity = state.brushOpacity,
            textContent = trimmed,
            textSizeNorm = state.textSizeNorm.coerceIn(0.03f, 0.24f),
            textFont = state.textFont,
            textStyle = state.textStyle,
            textEffect = state.textEffect,
            textEffectColorArgb = if (state.textEffect != TextEffectKind.NONE || state.textStyle == TextStylePreset.BOXED) state.textEffectColorArgb else null,
            textLetterSpacing = state.textLetterSpacing,
            textRotationDeg = state.textRotationDeg,
            trackerTagId = state.activeBrushTagId,
        )
        _uiState.update {
            it.copy(
                showTextDialog = false,
                editingTextElementId = null,
                activeTool = DrawingTool.TEXT,
                selectedElementId = el.id,
                selectedElementIds = emptySet(),
                inspectorExpanded = true,
            )
        }
        addStroke(el)
    }

    // ---- Text Studio Actions ----
    fun openAddTextDialog() = _uiState.update {
        it.copy(showTextDialog = true, editingTextElementId = null, activeTool = DrawingTool.TEXT, inspectorExpanded = true)
    }

    fun openEditSelectedTextDialog() {
        val selected = getSelectedTextElement() ?: return
        _uiState.update {
            it.copy(showTextDialog = true, editingTextElementId = selected.id, activeTool = DrawingTool.TEXT, inspectorExpanded = true)
        }
    }

    fun setTextSubTab(tab: TextSubTab) = _uiState.update {
        it.copy(activeTextSubTab = tab, activeTool = DrawingTool.TEXT, inspectorExpanded = true)
    }

    fun setShowTextAnimDialog(show: Boolean) = _uiState.update { it.copy(showTextAnimDialog = show) }
    fun setShowTextToAudioDialog(show: Boolean) = _uiState.update { it.copy(showTextToAudioDialog = show) }
    fun setShowAiTextFxDialog(show: Boolean) = _uiState.update { it.copy(showAiTextFxDialog = show) }

    fun getSelectedTextElement(): StrokeElement? {
        val state = _uiState.value
        val proj = state.project ?: return null
        val frame = proj.layers.getOrNull(state.activeLayerIndex)?.frames?.getOrNull(state.currentFrameIndex) ?: return null
        val selId = state.selectedElementId ?: return null
        return frame.elements.firstOrNull { it.id == selId && it.textContent != null }
    }

    private fun updateActiveTextElement(
        recordUndo: Boolean = true,
        transform: (StrokeElement) -> StrokeElement,
    ) {
        val target = getSelectedTextElement() ?: return
        val state = _uiState.value
        commitMutation(recordUndo = recordUndo) { proj ->
            val layers = proj.layers.toMutableList()
            val layer = layers.getOrNull(state.activeLayerIndex) ?: return@commitMutation proj
            val frames = layer.frames.toMutableList()
            val frame = frames.getOrNull(state.currentFrameIndex) ?: return@commitMutation proj
            val updatedEls = frame.elements.map { el -> if (el.id == target.id) transform(el) else el }
            frames[state.currentFrameIndex] = frame.copy(elements = updatedEls)
            layers[state.activeLayerIndex] = layer.copy(frames = frames)
            proj.copy(layers = layers)
        }
    }

    fun setTextFont(font: TextFontFamily) {
        _uiState.update { it.copy(textFont = font) }
        updateActiveTextElement { it.copy(textFont = font) }
    }

    fun setTextStyle(style: TextStylePreset) {
        _uiState.update { it.copy(textStyle = style) }
        updateActiveTextElement { it.copy(textStyle = style) }
    }

    fun setTextEffect(effect: TextEffectKind) {
        val fxColor = _uiState.value.textEffectColorArgb
        _uiState.update { it.copy(textEffect = effect) }
        updateActiveTextElement {
            it.copy(
                textEffect = effect,
                textEffectColorArgb = if (effect == TextEffectKind.NONE) null else (it.textEffectColorArgb ?: fxColor),
            )
        }
    }

    fun setTextEffectColor(colorArgb: Long) {
        _uiState.update { it.copy(textEffectColorArgb = colorArgb) }
        updateActiveTextElement { it.copy(textEffectColorArgb = colorArgb) }
    }

    fun setTextPrimaryColor(colorArgb: Long) {
        _uiState.update { it.copy(brushColorArgb = colorArgb) }
        updateActiveTextElement { it.copy(colorArgb = colorArgb) }
    }

    fun setTextSizeNorm(size: Float) {
        val clamped = size.coerceIn(0.03f, 0.24f)
        _uiState.update { it.copy(textSizeNorm = clamped) }
        updateActiveTextElement(recordUndo = false) { it.copy(textSizeNorm = clamped) }
    }

    fun setTextOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0.1f, 1f)
        _uiState.update { it.copy(brushOpacity = clamped) }
        updateActiveTextElement(recordUndo = false) { it.copy(opacity = clamped) }
    }

    fun setTextLetterSpacing(spacing: Float) {
        val clamped = spacing.coerceIn(-0.04f, 0.28f)
        _uiState.update { it.copy(textLetterSpacing = clamped) }
        updateActiveTextElement(recordUndo = false) { it.copy(textLetterSpacing = clamped) }
    }

    fun setTextRotationDeg(deg: Float) {
        val clamped = deg.coerceIn(-45f, 45f)
        _uiState.update { it.copy(textRotationDeg = clamped) }
        updateActiveTextElement(recordUndo = false) { it.copy(textRotationDeg = clamped) }
    }

    fun rotateSelectedTextBy(deltaDeg: Float) {
        val target = getSelectedTextElement()
        val base = target?.textRotationDeg ?: _uiState.value.textRotationDeg
        val next = ((base + deltaDeg + 180f) % 360f) - 180f
        val clamped = if (next > 45f || next < -45f) 0f else next
        _uiState.update { it.copy(textRotationDeg = clamped) }
        if (target != null) {
            updateActiveTextElement { it.copy(textRotationDeg = clamped) }
            showStatus("Rotated text to ${clamped.toInt()}°")
        } else {
            showStatus("Add text first to rotate")
        }
    }

    fun duplicateSelectedText() {
        val target = getSelectedTextElement()
        if (target == null) {
            showStatus("Add or select text first to duplicate")
            return
        }
        val pt = target.points.firstOrNull() ?: NormalizedPoint(0.5f, 0.5f)
        val copyEl = target.copy(
            id = java.util.UUID.randomUUID().toString(),
            points = listOf(NormalizedPoint((pt.x + 0.04f).coerceIn(0.08f, 0.92f), (pt.y + 0.06f).coerceIn(0.08f, 0.92f))),
        )
        _uiState.update { it.copy(selectedElementId = copyEl.id, selectedElementIds = setOf(copyEl.id)) }
        addStroke(copyEl)
        showStatus("Duplicated text")
    }

    fun applyTextAnimation(animation: TextAnimationKind, durationFrames: Int, customText: String) {
        val state = _uiState.value
        val existing = getSelectedTextElement()
        val baseEl = (existing ?: StrokeElement(
            points = listOf(NormalizedPoint(0.5f, 0.5f)),
            colorArgb = state.brushColorArgb,
            opacity = state.brushOpacity,
            textContent = customText,
            textSizeNorm = state.textSizeNorm,
            textFont = state.textFont,
            textStyle = state.textStyle,
            textEffect = state.textEffect,
            textEffectColorArgb = if (state.textEffect != TextEffectKind.NONE) state.textEffectColorArgb else null,
            textLetterSpacing = state.textLetterSpacing,
            textRotationDeg = state.textRotationDeg,
        )).copy(textContent = customText, textAnimation = animation)

        val steps = durationFrames.coerceIn(3, 24)
        val startFrame = state.currentFrameIndex
        commitMutation(recordUndo = true) { proj ->
            val targetCount = maxOf(proj.frameCount, startFrame + steps)
            val updatedLayers = proj.layers.mapIndexed { lIdx, layer ->
                val frames = ensureFrameListSize(layer.frames, targetCount)
                if (lIdx == state.activeLayerIndex) {
                    for (i in 0 until steps) {
                        val fIdx = startFrame + i
                        val animatedEl = TextStudioEngine.computeAnimatedTextFrameElement(baseEl, animation, i, steps)
                        val oldEls = frames[fIdx].elements.filterNot { existing != null && it.id == existing.id && i == 0 }
                        frames[fIdx] = frames[fIdx].copy(elements = oldEls + animatedEl)
                    }
                }
                layer.copy(frames = frames)
            }
            proj.copy(layers = updatedLayers)
        }
        _uiState.update { it.copy(showTextAnimDialog = false, activeTool = DrawingTool.TEXT) }
        showStatus("Animated \"${customText.take(16)}\" (${animation.label}, ${steps}f)")
    }

    fun generateTextToAudio(text: String, pitch: Float, speechRate: Float, anchorAsSfx: Boolean) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val frameIdx = _uiState.value.currentFrameIndex
        _uiState.update { it.copy(isSynthesizingTts = true) }
        viewModelScope.launch {
            val track = TextStudioEngine.synthesizeTextToAudio(
                context = getApplication(),
                text = clean,
                outputDir = repository.audioDir,
                pitch = pitch,
                speechRate = speechRate,
            )
            _uiState.update { it.copy(isSynthesizingTts = false, showTextToAudioDialog = false) }
            if (track != null) {
                if (anchorAsSfx) {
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
                    showStatus("Added voice SFX at F${frameIdx + 1}")
                } else {
                    commitMutation(recordUndo = false) { p -> p.copy(audioTrack = track) }
                    audioPlayer.prepare(track)
                    showStatus("Set TTS narration as main audio track")
                }
            } else {
                showStatus("Text-to-Speech unavailable on this device")
            }
        }
    }

    fun generateAiTextFx(prompt: String, textOverride: String?) {
        val state = _uiState.value
        val existing = getSelectedTextElement()
        val seedText = textOverride?.trim()?.takeIf { it.isNotEmpty() } ?: existing?.textContent
        _uiState.update { it.copy(isGeneratingAiTextFx = true) }
        viewModelScope.launch {
            val result = AiTextFxAgent.generateTextFx(prompt = prompt, currentText = seedText)
            result.fold(
                onSuccess = { fx ->
                    val sized = (state.textSizeNorm * fx.sizeScale).coerceIn(0.04f, 0.22f)
                    _uiState.update {
                        it.copy(
                            isGeneratingAiTextFx = false,
                            showAiTextFxDialog = false,
                            activeTool = DrawingTool.TEXT,
                            inspectorExpanded = true,
                            brushColorArgb = fx.textColorArgb,
                            textFont = fx.font,
                            textStyle = fx.style,
                            textEffect = fx.effect,
                            textEffectColorArgb = fx.effectColorArgb,
                            textLetterSpacing = fx.letterSpacing,
                            textRotationDeg = fx.rotationDeg,
                            textSizeNorm = sized,
                        )
                    }
                    if (existing != null) {
                        updateActiveTextElement { el ->
                            el.copy(
                                textContent = fx.displayText,
                                colorArgb = fx.textColorArgb,
                                textFont = fx.font,
                                textStyle = fx.style,
                                textEffect = fx.effect,
                                textEffectColorArgb = fx.effectColorArgb,
                                textAnimation = fx.animation,
                                textLetterSpacing = fx.letterSpacing,
                                textRotationDeg = fx.rotationDeg,
                                textSizeNorm = sized,
                            )
                        }
                    } else {
                        val el = StrokeElement(
                            points = listOf(NormalizedPoint(0.5f, 0.5f)),
                            colorArgb = fx.textColorArgb,
                            opacity = state.brushOpacity,
                            textContent = fx.displayText,
                            textSizeNorm = sized,
                            textFont = fx.font,
                            textStyle = fx.style,
                            textEffect = fx.effect,
                            textEffectColorArgb = fx.effectColorArgb,
                            textAnimation = fx.animation,
                            textLetterSpacing = fx.letterSpacing,
                            textRotationDeg = fx.rotationDeg,
                        )
                        _uiState.update { it.copy(selectedElementId = el.id, selectedElementIds = setOf(el.id)) }
                        addStroke(el)
                    }
                    showStatus("AI Text FX: ${fx.tip}")
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isGeneratingAiTextFx = false) }
                    showStatus(err.message ?: "AI Text FX failed. Please try again.")
                },
            )
        }
    }

    // Individual Stroke & Lasso Multi-Selection Manipulation
    internal fun currentSelectionIds(state: EditorUiState): Set<String> {
        return buildSet {
            state.selectedElementId?.let { add(it) }
            addAll(state.selectedElementIds)
        }
    }

    private fun syncUiFromTextElement(state: EditorUiState, el: StrokeElement): EditorUiState = state.copy(
        brushColorArgb = el.colorArgb,
        brushOpacity = el.opacity,
        textFont = el.textFont,
        textStyle = el.textStyle,
        textEffect = el.textEffect,
        textEffectColorArgb = el.textEffectColorArgb ?: state.textEffectColorArgb,
        textSizeNorm = el.textSizeNorm,
        textLetterSpacing = el.textLetterSpacing,
        textRotationDeg = el.textRotationDeg,
    )

    fun selectTextElementAt(
        normX: Float,
        normY: Float,
        switchToTextTool: Boolean = true,
        openTextSubBar: Boolean = false,
    ): Boolean {
        val state = _uiState.value
        val project = state.project ?: return false
        val activeLayer = project.layers.getOrNull(state.activeLayerIndex)
        val activeFrame = activeLayer?.frames?.getOrNull(state.currentFrameIndex)
        val activeHit = if (activeLayer != null && activeLayer.isVisible && !activeLayer.isLocked && activeFrame != null) {
            CanvasRenderer.findTextElementAt(activeFrame, normX, normY)
        } else null

        val match: Pair<Int, StrokeElement>? = if (activeHit != null) {
            state.activeLayerIndex to activeHit
        } else {
            var found: Pair<Int, StrokeElement>? = null
            for (lIdx in project.layers.indices.reversed()) {
                if (lIdx == state.activeLayerIndex) continue
                val layer = project.layers[lIdx]
                if (!layer.isVisible || layer.isLocked) continue
                val frame = layer.frames.getOrNull(state.currentFrameIndex) ?: continue
                val hit = CanvasRenderer.findTextElementAt(frame, normX, normY)
                if (hit != null) {
                    found = lIdx to hit
                    break
                }
            }
            found
        }

        if (match == null) return false
        val (targetLayerIdx, hit) = match
        _uiState.update { cur ->
            val synced = syncUiFromTextElement(cur, hit)
            synced.copy(
                activeLayerIndex = targetLayerIdx,
                selectedElementId = hit.id,
                selectedElementIds = emptySet(),
                activeTool = if (switchToTextTool) DrawingTool.TEXT else synced.activeTool,
                inspectorExpanded = if (switchToTextTool) true else synced.inspectorExpanded,
                openTextCategoryNonce = if (openTextSubBar) synced.openTextCategoryNonce + 1 else synced.openTextCategoryNonce,
            )
        }
        return true
    }

    private fun expandToGroupIds(frame: FrameData, ids: Set<String>): Set<String> {
        if (ids.isEmpty()) return emptySet()
        val groupIds = frame.elements.asSequence()
            .filter { it.id in ids && !it.groupId.isNullOrBlank() }
            .mapNotNull { it.groupId }
            .toSet()
        if (groupIds.isEmpty()) return ids
        return buildSet {
            addAll(ids)
            for (el in frame.elements) {
                if (el.groupId in groupIds) add(el.id)
            }
        }
    }

    internal fun isLayerSelectable(
        state: EditorUiState,
        layerIdx: Int,
        layer: LayerData,
        frameCount: Int,
    ): Boolean = layer.isVisible &&
        !layer.isLocked &&
        layer.isFrameInTrimRange(state.currentFrameIndex, frameCount) &&
        (state.viewDrawingsLayerIndex == null || state.viewDrawingsLayerIndex == layerIdx)

    internal fun expandIdsForState(state: EditorUiState, frame: FrameData, ids: Set<String>): Set<String> =
        if (state.selectedLassoPolygon.isNotEmpty()) ids else expandToGroupIds(frame, ids)

    private fun isSelectionLocked(state: EditorUiState): Boolean {
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) return false
        val project = state.project ?: return false
        return project.layers.any { layer ->
            layer.isVisible &&
                layer.frames.getOrNull(state.currentFrameIndex)?.elements?.any { it.id in selIds && it.isLocked } == true
        }
    }

    fun groupSelectedElements() {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.size < 2) {
            showStatus("Select 2 or more items to group")
            return
        }
        val project = state.project ?: return
        val layer = project.layers.getOrNull(state.activeLayerIndex) ?: return
        if (layer.isLocked) {
            showStatus("Layer \"${layer.name}\" is locked")
            return
        }
        if (isSelectionLocked(state)) {
            showStatus("Unlock items before grouping")
            return
        }
        val newGroupId = "grp_${UUID.randomUUID().toString().take(8)}"
        commitMutation(recordUndo = true, historyLabel = "Group") { p ->
            val updatedLayers = p.layers.toMutableList()
            val target = updatedLayers.getOrNull(state.activeLayerIndex) ?: return@commitMutation p
            val frames = ensureFrameListSize(target.frames, p.frameCount)
            val frame = frames[state.currentFrameIndex]
            frames[state.currentFrameIndex] = frame.copy(
                elements = frame.elements.map { el ->
                    if (el.id in selIds) el.copy(groupId = newGroupId) else el
                }
            )
            updatedLayers[state.activeLayerIndex] = target.copy(frames = frames)
            p.copy(layers = updatedLayers)
        }
        _uiState.update { it.copy(selectedElementId = null, selectedElementIds = selIds) }
        showStatus("Grouped ${selIds.size} items")
    }

    fun ungroupSelectedElements() {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) return
        val project = state.project ?: return
        val layer = project.layers.getOrNull(state.activeLayerIndex) ?: return
        if (layer.isLocked) {
            showStatus("Layer \"${layer.name}\" is locked")
            return
        }
        if (isSelectionLocked(state)) {
            showStatus("Unlock group before ungrouping")
            return
        }
        commitMutation(recordUndo = true, historyLabel = "Ungroup") { p ->
            val updatedLayers = p.layers.toMutableList()
            val target = updatedLayers.getOrNull(state.activeLayerIndex) ?: return@commitMutation p
            val frames = ensureFrameListSize(target.frames, p.frameCount)
            val frame = frames[state.currentFrameIndex]
            val expanded = expandToGroupIds(frame, selIds)
            frames[state.currentFrameIndex] = frame.copy(
                elements = frame.elements.map { el ->
                    if (el.id in expanded) el.copy(groupId = null) else el
                }
            )
            updatedLayers[state.activeLayerIndex] = target.copy(frames = frames)
            p.copy(layers = updatedLayers)
        }
        showStatus("Ungrouped items")
    }

    fun toggleLockSelectedElements() {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) return
        val project = state.project ?: return
        val layer = project.layers.getOrNull(state.activeLayerIndex) ?: return
        if (layer.isLocked) {
            showStatus("Layer \"${layer.name}\" is locked")
            return
        }
        val frameNow = layer.frames.getOrNull(state.currentFrameIndex) ?: return
        val expanded = expandToGroupIds(frameNow, selIds)
        val shouldLock = frameNow.elements.filter { it.id in expanded }.any { !it.isLocked }
        commitMutation(recordUndo = true, historyLabel = if (shouldLock) "Lock" else "Unlock") { p ->
            val updatedLayers = p.layers.toMutableList()
            val target = updatedLayers.getOrNull(state.activeLayerIndex) ?: return@commitMutation p
            val frames = ensureFrameListSize(target.frames, p.frameCount)
            val frame = frames[state.currentFrameIndex]
            frames[state.currentFrameIndex] = frame.copy(
                elements = frame.elements.map { el ->
                    if (el.id in expanded) el.copy(isLocked = shouldLock) else el
                }
            )
            updatedLayers[state.activeLayerIndex] = target.copy(frames = frames)
            p.copy(layers = updatedLayers)
        }
        showStatus(
            if (shouldLock) {
                if (expanded.size > 1) "Locked group (${expanded.size} items)" else "Locked item"
            } else {
                if (expanded.size > 1) "Unlocked group" else "Unlocked item"
            }
        )
    }

    fun selectStrokeAt(normX: Float, normY: Float) {
        val state = _uiState.value
        val project = state.project ?: return
        val frameIdx = state.currentFrameIndex
        var hitLayerIndex = state.activeLayerIndex
        var hit: StrokeElement? = null
        val activeLayer = project.layers.getOrNull(state.activeLayerIndex)
        if (activeLayer != null && isLayerSelectable(state, state.activeLayerIndex, activeLayer, project.frameCount)) {
            val activeFrame = activeLayer.frames.getOrNull(frameIdx)
            if (activeFrame != null) {
                val activeT = SceneSequenceEngine.resolveHierarchyTransform(project.layers, state.activeLayerIndex, frameIdx)
                hit = CanvasRenderer.findElementAt(activeFrame, normX, normY, overrideTransform = activeT)
            }
        }
        if (hit == null) {
            for (idx in project.layers.indices.reversed()) {
                if (idx == state.activeLayerIndex) continue
                val layer = project.layers[idx]
                if (!isLayerSelectable(state, idx, layer, project.frameCount)) continue
                val frame = layer.frames.getOrNull(frameIdx) ?: continue
                val resolvedT = SceneSequenceEngine.resolveHierarchyTransform(project.layers, idx, frameIdx)
                val candidate = CanvasRenderer.findElementAt(frame, normX, normY, overrideTransform = resolvedT)
                if (candidate != null) {
                    hitLayerIndex = idx
                    hit = candidate
                    break
                }
            }
        }
        val frame = project.layers.getOrNull(hitLayerIndex)?.frames?.getOrNull(frameIdx)
        val expanded = if (hit != null && frame != null) expandToGroupIds(frame, setOf(hit.id)) else emptySet()
        _uiState.update { cur ->
            val base = if (expanded.size > 1) {
                cur.copy(
                    activeLayerIndex = if (hit != null) hitLayerIndex else cur.activeLayerIndex,
                    selectedElementId = null,
                    selectedElementIds = expanded,
                    selectedLassoPolygon = emptyList(),
                )
            } else {
                cur.copy(
                    activeLayerIndex = if (hit != null) hitLayerIndex else cur.activeLayerIndex,
                    selectedElementId = hit?.id,
                    selectedElementIds = emptySet(),
                    selectedLassoPolygon = emptyList(),
                    selectionMoveOnly = if (hit == null) false else cur.selectionMoveOnly,
                )
            }
            if (hit?.textContent != null && expanded.size <= 1) syncUiFromTextElement(base, hit) else base
        }
        if (hit != null && frame != null) {
            when {
                frame.elements.any { it.id in expanded && it.isLocked } ->
                    showStatus("Locked — tap Unlock to move or edit")
                expanded.size > 1 ->
                    showStatus("Selected group (${expanded.size} items)")
            }
        }
    }

    fun setLassoSelectionOp(op: LassoSelectionOp) {
        _uiState.update { it.copy(lassoSelectionOp = op) }
    }

    fun selectElementsInLasso(polygon: List<NormalizedPoint>) {
        val state = _uiState.value
        val project = state.project ?: return
        val frameIdx = state.currentFrameIndex
        val op = state.lassoSelectionOp
        val existingIds = currentSelectionIds(state)
        val hitIds = mutableSetOf<String>()
        val updatedLayerElements = mutableMapOf<Int, List<StrokeElement>>()
        var anySplit = false
        var touchedLayerCount = 0

        project.layers.forEachIndexed { idx, layer ->
            if (!isLayerSelectable(state, idx, layer, project.frameCount)) return@forEachIndexed
            val frame = layer.frames.getOrNull(frameIdx) ?: return@forEachIndexed
            val resolvedT = SceneSequenceEngine.resolveHierarchyTransform(project.layers, idx, frameIdx)
            val result = com.example.engine.FxIsolationEngine.splitAndCombineFrameSelection(
                frame = frame,
                polygon = polygon,
                existingSelectedIds = existingIds,
                op = op,
                overrideTransform = resolvedT,
                rasterCutoutDir = repository.fillsDir,
            )
            if (result.didSplit) {
                anySplit = true
                updatedLayerElements[idx] = result.updatedElements
            }
            if (result.selectedIds.isNotEmpty()) {
                touchedLayerCount++
                hitIds.addAll(result.selectedIds)
            }
        }

        // Preserve IDs from layers that were not touched by the split operation
        val combinedIds = hitIds

        if (anySplit) {
            commitMutation(recordUndo = true, historyLabel = "Lasso Cutout") { p ->
                val updatedLayers = p.layers.toMutableList()
                updatedLayerElements.forEach { (idx, els) ->
                    val curLayer = updatedLayers.getOrNull(idx) ?: return@forEach
                    val frames = ensureFrameListSize(curLayer.frames, p.frameCount)
                    val curFrame = frames[frameIdx]
                    frames[frameIdx] = curFrame.copy(elements = els)
                    updatedLayers[idx] = curLayer.copy(frames = frames)
                }
                p.copy(layers = updatedLayers)
            }
        }
        val nextPolygon = when (op) {
            LassoSelectionOp.REPLACE -> if (combinedIds.isNotEmpty()) polygon else emptyList()
            LassoSelectionOp.ADD -> if (hitIds.isNotEmpty()) polygon else state.selectedLassoPolygon
            LassoSelectionOp.SUBTRACT -> if (combinedIds.isNotEmpty()) state.selectedLassoPolygon else emptyList()
        }
        _uiState.update {
            it.copy(
                selectedElementId = null,
                selectedElementIds = combinedIds,
                selectedLassoPolygon = nextPolygon,
            )
        }
        if (combinedIds.isNotEmpty()) {
            val count = combinedIds.size
            val prefix = when (op) {
                LassoSelectionOp.ADD -> "Added —"
                LassoSelectionOp.SUBTRACT -> "Subtracted —"
                LassoSelectionOp.REPLACE -> if (anySplit) "Cut out" else "Selected"
            }
            val layerSuffix = if (touchedLayerCount > 1) " across $touchedLayerCount layers" else ""
            showStatus("$prefix $count part${if (count == 1) "" else "s"}$layerSuffix")
        } else {
            showStatus(if (op == LassoSelectionOp.SUBTRACT) "Selection cleared" else "Nothing inside lasso")
        }
    }

    fun extractSelectionToNewLayer() {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) return
        if (isSelectionLocked(state)) {
            showStatus("Locked — tap Unlock to extract")
            return
        }
        var extractedIds: Set<String> = emptySet()
        var newLayerIdx = state.activeLayerIndex
        var multiSourceLayers = false
        commitMutation(recordUndo = true, historyLabel = "Extract to Layer") { p ->
            val updatedLayers = p.layers.toMutableList()
            val collected = mutableListOf<StrokeElement>()
            val sourceLayerIndices = mutableListOf<Int>()
            val frameIdx = state.currentFrameIndex
            p.layers.forEachIndexed { idx, layer ->
                if (!isLayerSelectable(state, idx, layer, p.frameCount)) return@forEachIndexed
                val srcFrames = ensureFrameListSize(layer.frames, p.frameCount)
                val srcFrame = srcFrames[frameIdx]
                val expanded = expandIdsForState(state, srcFrame, selIds)
                val moving = srcFrame.elements.filter { it.id in expanded && !it.isLocked }
                if (moving.isEmpty()) return@forEachIndexed
                sourceLayerIndices.add(idx)
                collected.addAll(moving)
                val movingIdSet = moving.map { it.id }.toSet()
                srcFrames[frameIdx] = srcFrame.copy(elements = srcFrame.elements.filterNot { it.id in movingIdSet })
                updatedLayers[idx] = layer.copy(frames = srcFrames)
            }
            if (collected.isEmpty()) return@commitMutation p
            multiSourceLayers = sourceLayerIndices.size > 1
            val (newTransform, finalMoving) = if (sourceLayerIndices.size == 1) {
                val srcIdx = sourceLayerIndices.first()
                SceneSequenceEngine.resolveHierarchyTransform(p.layers, srcIdx, frameIdx) to collected
            } else {
                // Bake each element into canvas space when merging cutouts from multiple layers
                val baked = mutableListOf<StrokeElement>()
                p.layers.forEachIndexed { idx, layer ->
                    if (!isLayerSelectable(state, idx, layer, p.frameCount)) return@forEachIndexed
                    val f = layer.frames.getOrNull(frameIdx) ?: return@forEachIndexed
                    val expanded = expandIdsForState(state, f, selIds)
                    val t = SceneSequenceEngine.resolveHierarchyTransform(p.layers, idx, frameIdx)
                    f.elements.filter { it.id in expanded && !it.isLocked }.forEach { el ->
                        val bakedPts = el.points.map { com.example.engine.LassoEngine.transformPointToCanvas(it, t) }
                        baked.add(el.copy(points = bakedPts))
                    }
                }
                LayerTransform() to baked
            }
            extractedIds = finalMoving.map { it.id }.toSet()
            val newFrames = MutableList(p.frameCount) { FrameData() }
            newFrames[frameIdx] = FrameData(elements = finalMoving, transform = newTransform)
            val extractCount = p.layers.count { it.name.startsWith("Extract", ignoreCase = true) }
            val newName = if (extractCount == 0) "Extracted" else "Extracted ${extractCount + 1}"
            val insertIdx = (sourceLayerIndices.maxOrNull()?.plus(1) ?: (state.activeLayerIndex + 1)).coerceAtMost(updatedLayers.size)
            updatedLayers.add(insertIdx, LayerData(name = newName, frames = newFrames))
            newLayerIdx = insertIdx
            p.copy(layers = updatedLayers)
        }
        if (extractedIds.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    activeLayerIndex = newLayerIdx,
                    selectedElementId = null,
                    selectedElementIds = extractedIds,
                    selectedLassoPolygon = if (multiSourceLayers) it.selectedLassoPolygon else it.selectedLassoPolygon,
                )
            }
            showStatus("Moved ${extractedIds.size} item${if (extractedIds.size == 1) "" else "s"} to new layer")
        }
    }

    fun cycleSelectionOpacity() {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) return
        if (isSelectionLocked(state)) {
            showStatus("Locked — tap Unlock to adjust opacity")
            return
        }
        val steps = listOf(1f, 0.75f, 0.5f, 0.25f)
        var nextAlpha = 1f
        commitMutation(recordUndo = true, historyLabel = "Selection Opacity") { p ->
            val frameIdx = state.currentFrameIndex
            var sampleAlpha: Float? = null
            for ((idx, layer) in p.layers.withIndex()) {
                if (!isLayerSelectable(state, idx, layer, p.frameCount)) continue
                val frame = layer.frames.getOrNull(frameIdx) ?: continue
                val expanded = expandIdsForState(state, frame, selIds)
                val found = frame.elements.firstOrNull { it.id in expanded }?.opacity
                if (found != null) {
                    sampleAlpha = found
                    break
                }
            }
            val baseAlpha = sampleAlpha ?: 1f
            val stepIdx = steps.indexOfFirst { kotlin.math.abs(it - baseAlpha) < 0.08f }
            nextAlpha = steps[(stepIdx + 1) % steps.size]
            val updatedLayers = p.layers.mapIndexed { idx, layer ->
                if (!isLayerSelectable(state, idx, layer, p.frameCount)) return@mapIndexed layer
                val frames = ensureFrameListSize(layer.frames, p.frameCount)
                val frame = frames[frameIdx]
                val expanded = expandIdsForState(state, frame, selIds)
                if (frame.elements.none { it.id in expanded && !it.isLocked }) return@mapIndexed layer
                frames[frameIdx] = frame.copy(
                    elements = frame.elements.map { el ->
                        if (el.id in expanded && !el.isLocked) el.copy(opacity = nextAlpha) else el
                    }
                )
                layer.copy(frames = frames)
            }
            p.copy(layers = updatedLayers)
        }
        showStatus("Selection opacity ${(nextAlpha * 100).toInt()}%")
    }

    fun clearSelection() {
        _uiState.update {
            it.copy(
                selectedElementId = null,
                selectedElementIds = emptySet(),
                selectedLassoPolygon = emptyList(),
                selectionMoveOnly = false,
            )
        }
    }

    fun copySelectedElements() {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) return
        val project = state.project ?: return
        val frameIdx = state.currentFrameIndex
        val groupRemap = mutableMapOf<String, String>()
        val gathered = mutableListOf<StrokeElement>()
        project.layers.forEachIndexed { idx, layer ->
            if (!isLayerSelectable(state, idx, layer, project.frameCount)) return@forEachIndexed
            val frame = layer.frames.getOrNull(frameIdx) ?: return@forEachIndexed
            val expanded = expandIdsForState(state, frame, selIds)
            val resolvedT = SceneSequenceEngine.resolveHierarchyTransform(project.layers, idx, frameIdx)
            frame.elements.filter { it.id in expanded }.forEach { el ->
                val remappedGroup = el.groupId?.let { old -> groupRemap.getOrPut(old) { "grp_${UUID.randomUUID().toString().take(8)}" } }
                val bakedPts = if (project.layers.count { l -> l.frames.getOrNull(frameIdx)?.elements?.any { it.id in selIds } == true } > 1) {
                    el.points.map { com.example.engine.LassoEngine.transformPointToCanvas(it, resolvedT) }
                } else el.points
                gathered.add(el.copy(id = UUID.randomUUID().toString(), groupId = remappedGroup, isLocked = false, points = bakedPts))
            }
        }
        copiedElements = gathered
        _uiState.update { it.copy(hasCopiedElements = copiedElements.isNotEmpty()) }
        showStatus("Copied ${copiedElements.size} item${if (copiedElements.size == 1) "" else "s"}")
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
        val groupRemap = mutableMapOf<String, String>()
        val pasted = copiedElements.map { el ->
            val remappedGroup = el.groupId?.let { old -> groupRemap.getOrPut(old) { "grp_${UUID.randomUUID().toString().take(8)}" } }
            el.copy(
                id = UUID.randomUUID().toString(),
                groupId = remappedGroup,
                isLocked = false,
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
        _uiState.update { it.copy(selectedElementId = null, selectedElementIds = pasted.map { e -> e.id }.toSet(), selectedLassoPolygon = emptyList()) }
        showStatus("Pasted ${pasted.size} item${if (pasted.size == 1) "" else "s"}")
    }

    fun copyOrMoveSelectionTo(
        targetLayerIndex: Int,
        targetFrameIndex: Int,
        move: Boolean,
    ) {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) {
            showStatus("Select strokes first")
            return
        }
        val project = state.project ?: return
        val dstLayer = project.layers.getOrNull(targetLayerIndex) ?: return
        if (dstLayer.isLocked) {
            showStatus("Target layer \"${dstLayer.name}\" is locked")
            return
        }
        if (move && isSelectionLocked(state)) {
            showStatus("Unlock items before moving")
            return
        }
        val frameIdx = state.currentFrameIndex
        val safeDstFrame = targetFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))

        val groupRemap = mutableMapOf<String, String>()
        val sourceRemovals = mutableMapOf<Int, Set<String>>()
        val selectedWithTransforms = mutableListOf<Pair<StrokeElement, LayerTransform>>()
        project.layers.forEachIndexed { idx, layer ->
            if (!isLayerSelectable(state, idx, layer, project.frameCount)) return@forEachIndexed
            val sf = layer.frames.getOrNull(frameIdx) ?: return@forEachIndexed
            val expanded = expandIdsForState(state, sf, selIds)
            val matching = sf.elements.filter { it.id in expanded && (!move || !it.isLocked) }
            if (matching.isNotEmpty()) {
                val resolvedT = SceneSequenceEngine.resolveHierarchyTransform(project.layers, idx, frameIdx)
                matching.forEach { selectedWithTransforms.add(it to resolvedT) }
                sourceRemovals[idx] = matching.map { it.id }.toSet()
            }
        }
        if (selectedWithTransforms.isEmpty()) return
        if (move && sourceRemovals.size == 1 && sourceRemovals.containsKey(targetLayerIndex) && safeDstFrame == frameIdx) {
            showStatus("Pick a different layer or frame to move to")
            return
        }

        val multiLayer = sourceRemovals.size > 1
        val stamped = selectedWithTransforms.map { (el, srcT) ->
            val remappedGroup = el.groupId?.let { old -> groupRemap.getOrPut(old) { "grp_${UUID.randomUUID().toString().take(8)}" } }
            val pts = if (multiLayer) {
                el.points.map { com.example.engine.LassoEngine.transformPointToCanvas(it, srcT) }
            } else el.points
            el.copy(
                id = UUID.randomUUID().toString(),
                groupId = remappedGroup,
                isLocked = false,
                points = pts,
            )
        }

        commitMutation(
            recordUndo = true,
            historyLabel = if (move) "Move Selection" else "Copy Selection",
        ) { p ->
            val updatedLayers = p.layers.toMutableList()
            if (move) {
                sourceRemovals.forEach { (srcIdx, removingIds) ->
                    val sl = updatedLayers.getOrNull(srcIdx) ?: return@forEach
                    val sFrames = ensureFrameListSize(sl.frames, p.frameCount)
                    val sf = sFrames[frameIdx]
                    sFrames[frameIdx] = sf.copy(elements = sf.elements.filterNot { it.id in removingIds })
                    updatedLayers[srcIdx] = sl.copy(frames = sFrames)
                }
            }
            val dl = updatedLayers[targetLayerIndex]
            val dFrames = ensureFrameListSize(dl.frames, p.frameCount)
            val df = dFrames[safeDstFrame]
            dFrames[safeDstFrame] = df.copy(elements = df.elements + stamped)
            updatedLayers[targetLayerIndex] = dl.copy(frames = dFrames)
            p.copy(layers = updatedLayers)
        }

        _uiState.update {
            it.copy(
                activeLayerIndex = targetLayerIndex,
                currentFrameIndex = safeDstFrame,
                selectedElementId = null,
                selectedElementIds = stamped.map { e -> e.id }.toSet(),
                selectedLassoPolygon = emptyList(),
            )
        }
        val verb = if (move) "Moved" else "Copied"
        showStatus("$verb ${stamped.size} item${if (stamped.size == 1) "" else "s"} to ${dstLayer.name} · F${safeDstFrame + 1}")
    }

    fun recordUndoCheckpoint(label: String = "Move element") {
        val current = _uiState.value.project ?: return
        undoStack.addLast(current)
        undoLabelStack.addLast(label)
        if (undoStack.size > 35) {
            undoStack.removeFirst()
            undoLabelStack.removeFirstOrNull()
        }
        redoStack.clear()
        redoLabelStack.clear()
        _uiState.update {
            it.copy(
                canUndo = undoStack.isNotEmpty(),
                canRedo = false,
                undoLabels = undoLabelStack.toList(),
                redoLabels = emptyList(),
            )
        }
    }

    fun moveSelectedStroke(dxNorm: Float, dyNorm: Float) {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty() || isSelectionLocked(state)) return
        commitMutation(recordUndo = false) { p ->
            val frameIdx = state.currentFrameIndex
            val updatedLayers = p.layers.mapIndexed { idx, layer ->
                if (!isLayerSelectable(state, idx, layer, p.frameCount)) return@mapIndexed layer
                val frames = ensureFrameListSize(layer.frames, p.frameCount)
                val frame = frames[frameIdx]
                val expanded = expandIdsForState(state, frame, selIds)
                if (frame.elements.none { it.id in expanded && !it.isLocked }) return@mapIndexed layer
                val resolvedT = SceneSequenceEngine.resolveHierarchyTransform(p.layers, idx, frameIdx)
                val (ldx, ldy) = com.example.engine.LassoEngine.transformDeltaToLayerLocal(dxNorm, dyNorm, resolvedT)
                val newEls = frame.elements.map { el ->
                    if (el.id in expanded && !el.isLocked) {
                        el.copy(
                            points = el.points.map { pt ->
                                val nx = if (el.textContent != null) (pt.x + ldx).coerceIn(0.0f, 1.0f) else pt.x + ldx
                                val ny = if (el.textContent != null) (pt.y + ldy).coerceIn(0.0f, 1.0f) else pt.y + ldy
                                NormalizedPoint(nx, ny, pt.pressure)
                            },
                        )
                    } else el
                }
                frames[frameIdx] = frame.copy(elements = newEls)
                layer.copy(frames = frames)
            }
            p.copy(layers = updatedLayers)
        }
        if (state.selectedLassoPolygon.isNotEmpty()) {
            _uiState.update { cur ->
                cur.copy(
                    selectedLassoPolygon = cur.selectedLassoPolygon.map { pt ->
                        NormalizedPoint(pt.x + dxNorm, pt.y + dyNorm, pt.pressure)
                    }
                )
            }
        }
    }

    fun dragCanvasSelection(dxNorm: Float, dyNorm: Float) {
        val state = _uiState.value
        val hasElementSel = state.selectedElementId != null || state.selectedElementIds.isNotEmpty()
        if ((state.activeTool == DrawingTool.TEXT || state.selectMode != SelectMode.LAYER) && hasElementSel) {
            moveSelectedStroke(dxNorm, dyNorm)
        } else if (state.activeTool == DrawingTool.SELECT && state.selectMode == SelectMode.LAYER) {
            updateCurrentFrameTransform { t ->
                t.copy(
                    offsetX = (t.offsetX + dxNorm).coerceIn(-0.9f, 0.9f),
                    offsetY = (t.offsetY + dyNorm).coerceIn(-0.9f, 0.9f),
                )
            }
        }
    }

    fun transformSelectionAroundPivot(
        scaleFactor: Float,
        rotateDeg: Float,
        pivotX: Float,
        pivotY: Float,
        recordUndo: Boolean = false,
    ) {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty() || isSelectionLocked(state)) return
        val radCanvas = Math.toRadians(rotateDeg.toDouble())
        val cosC = cos(radCanvas).toFloat()
        val sinC = sin(radCanvas).toFloat()
        val safeScale = scaleFactor.coerceIn(0.5f, 2.0f)
        commitMutation(recordUndo = recordUndo, historyLabel = "Transform") { p ->
            val frameIdx = state.currentFrameIndex
            val updatedLayers = p.layers.mapIndexed { idx, layer ->
                if (!isLayerSelectable(state, idx, layer, p.frameCount)) return@mapIndexed layer
                val frames = ensureFrameListSize(layer.frames, p.frameCount)
                val frame = frames[frameIdx]
                val expanded = expandIdsForState(state, frame, selIds)
                if (frame.elements.none { it.id in expanded && !it.isLocked && it.points.isNotEmpty() }) return@mapIndexed layer
                val resolvedT = SceneSequenceEngine.resolveHierarchyTransform(p.layers, idx, frameIdx)
                val localPivot = com.example.engine.LassoEngine.transformPointToLayerLocal(
                    NormalizedPoint(pivotX, pivotY),
                    resolvedT,
                )
                val isMirrored = (resolvedT.scale * resolvedT.scaleX) * (resolvedT.scale * resolvedT.scaleY) < 0f
                val effRotDeg = if (isMirrored) -rotateDeg else rotateDeg
                val rad = Math.toRadians(effRotDeg.toDouble())
                val cosA = cos(rad).toFloat()
                val sinA = sin(rad).toFloat()
                val newEls = frame.elements.map { el ->
                    if (el.id in expanded && !el.isLocked && el.points.isNotEmpty()) {
                        val transformedPts = if (el.fillBitmapPath != null && el.points.size >= 2) {
                            val minX = minOf(el.points.first().x, el.points.last().x)
                            val maxX = maxOf(el.points.first().x, el.points.last().x)
                            val minY = minOf(el.points.first().y, el.points.last().y)
                            val maxY = maxOf(el.points.first().y, el.points.last().y)
                            val cx = (minX + maxX) * 0.5f
                            val cy = (minY + maxY) * 0.5f
                            val halfW = (maxX - minX) * 0.5f * safeScale
                            val halfH = (maxY - minY) * 0.5f * safeScale
                            val dx = (cx - localPivot.x) * safeScale
                            val dy = (cy - localPivot.y) * safeScale
                            val ncx = localPivot.x + dx * cosA - dy * sinA
                            val ncy = localPivot.y + dx * sinA + dy * cosA
                            listOf(
                                NormalizedPoint(ncx - halfW, ncy - halfH, 1f),
                                NormalizedPoint(ncx + halfW, ncy + halfH, 1f),
                            )
                        } else {
                            el.points.map { pt ->
                                val dx = (pt.x - localPivot.x) * safeScale
                                val dy = (pt.y - localPivot.y) * safeScale
                                NormalizedPoint(
                                    x = localPivot.x + dx * cosA - dy * sinA,
                                    y = localPivot.y + dx * sinA + dy * cosA,
                                    pressure = pt.pressure,
                                )
                            }
                        }
                        el.copy(
                            points = transformedPts,
                            strokeWidthNorm = (el.strokeWidthNorm * safeScale).coerceIn(0.004f, 0.08f),
                            textSizeNorm = if (el.textContent != null) (el.textSizeNorm * safeScale).coerceIn(0.02f, 0.35f) else el.textSizeNorm,
                            textRotationDeg = if (el.textContent != null) el.textRotationDeg + effRotDeg else el.textRotationDeg,
                        )
                    } else el
                }
                frames[frameIdx] = frame.copy(elements = newEls)
                layer.copy(frames = frames)
            }
            p.copy(layers = updatedLayers)
        }
        if (state.selectedLassoPolygon.isNotEmpty()) {
            _uiState.update { cur ->
                cur.copy(
                    selectedLassoPolygon = cur.selectedLassoPolygon.map { pt ->
                        val dx = (pt.x - pivotX) * safeScale
                        val dy = (pt.y - pivotY) * safeScale
                        NormalizedPoint(
                            x = pivotX + dx * cosC - dy * sinC,
                            y = pivotY + dx * sinC + dy * cosC,
                            pressure = pt.pressure,
                        )
                    }
                )
            }
        }
    }

    fun transformSelectedStroke(scaleFactor: Float = 1f, rotateDeg: Float = 0f) {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) return
        if (isSelectionLocked(state)) {
            showStatus("Locked — tap Unlock to transform")
            return
        }
        val project = state.project ?: return
        val bounds = CanvasRenderer.computeProjectSelectionBounds(
            project = project,
            frameIndex = state.currentFrameIndex,
            selectedIds = selIds,
            soloLayerIndex = state.viewDrawingsLayerIndex,
        ) ?: return
        transformSelectionAroundPivot(scaleFactor, rotateDeg, bounds.centerX(), bounds.centerY(), recordUndo = true)
    }

    fun bringSelectedForward() {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) return
        if (isSelectionLocked(state)) {
            showStatus("Locked — tap Unlock to reorder")
            return
        }
        commitMutation(recordUndo = true, historyLabel = "Bring Forward") { p ->
            val updatedLayers = p.layers.toMutableList()
            val layer = updatedLayers.getOrNull(state.activeLayerIndex) ?: return@commitMutation p
            val frames = ensureFrameListSize(layer.frames, p.frameCount)
            val frame = frames[state.currentFrameIndex]
            val expanded = expandToGroupIds(frame, selIds)
            val list = frame.elements.toMutableList()
            for (i in list.size - 2 downTo 0) {
                if (list[i].id in expanded && list[i + 1].id !in expanded) {
                    val tmp = list[i]
                    list[i] = list[i + 1]
                    list[i + 1] = tmp
                }
            }
            frames[state.currentFrameIndex] = frame.copy(elements = list)
            updatedLayers[state.activeLayerIndex] = layer.copy(frames = frames)
            p.copy(layers = updatedLayers)
        }
        showStatus("Brought forward")
    }

    fun sendSelectedBackward() {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) return
        if (isSelectionLocked(state)) {
            showStatus("Locked — tap Unlock to reorder")
            return
        }
        commitMutation(recordUndo = true, historyLabel = "Send Backward") { p ->
            val updatedLayers = p.layers.toMutableList()
            val layer = updatedLayers.getOrNull(state.activeLayerIndex) ?: return@commitMutation p
            val frames = ensureFrameListSize(layer.frames, p.frameCount)
            val frame = frames[state.currentFrameIndex]
            val expanded = expandToGroupIds(frame, selIds)
            val list = frame.elements.toMutableList()
            for (i in 1 until list.size) {
                if (list[i].id in expanded && list[i - 1].id !in expanded) {
                    val tmp = list[i]
                    list[i] = list[i - 1]
                    list[i - 1] = tmp
                }
            }
            frames[state.currentFrameIndex] = frame.copy(elements = list)
            updatedLayers[state.activeLayerIndex] = layer.copy(frames = frames)
            p.copy(layers = updatedLayers)
        }
        showStatus("Sent backward")
    }

    fun alignSelectedToCenter(horizontal: Boolean, vertical: Boolean) {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) return
        if (isSelectionLocked(state)) {
            showStatus("Locked — tap Unlock to align")
            return
        }
        var shiftDx = 0f
        var shiftDy = 0f
        commitMutation(recordUndo = true, historyLabel = "Align") { p ->
            val bounds = CanvasRenderer.computeProjectSelectionBounds(p, state.currentFrameIndex, selIds, state.viewDrawingsLayerIndex)
                ?: return@commitMutation p
            shiftDx = if (horizontal) 0.5f - bounds.centerX() else 0f
            shiftDy = if (vertical) 0.5f - bounds.centerY() else 0f
            val frameIdx = state.currentFrameIndex
            val updatedLayers = p.layers.mapIndexed { idx, layer ->
                if (!isLayerSelectable(state, idx, layer, p.frameCount)) return@mapIndexed layer
                val frames = ensureFrameListSize(layer.frames, p.frameCount)
                val frame = frames[frameIdx]
                val expanded = expandIdsForState(state, frame, selIds)
                if (frame.elements.none { it.id in expanded && !it.isLocked }) return@mapIndexed layer
                val resolvedT = SceneSequenceEngine.resolveHierarchyTransform(p.layers, idx, frameIdx)
                val (ldx, ldy) = com.example.engine.LassoEngine.transformDeltaToLayerLocal(shiftDx, shiftDy, resolvedT)
                val newEls = frame.elements.map { el ->
                    if (el.id in expanded && !el.isLocked) {
                        el.copy(points = el.points.map { pt -> NormalizedPoint(pt.x + ldx, pt.y + ldy, pt.pressure) })
                    } else el
                }
                frames[frameIdx] = frame.copy(elements = newEls)
                layer.copy(frames = frames)
            }
            p.copy(layers = updatedLayers)
        }
        if (state.selectedLassoPolygon.isNotEmpty() && (shiftDx != 0f || shiftDy != 0f)) {
            _uiState.update { cur ->
                cur.copy(selectedLassoPolygon = cur.selectedLassoPolygon.map { NormalizedPoint(it.x + shiftDx, it.y + shiftDy, it.pressure) })
            }
        }
        showStatus(
            when {
                horizontal && vertical -> "Centered on canvas"
                horizontal -> "Centered horizontally"
                else -> "Centered vertically"
            }
        )
    }

    private fun flipBitmapFile(srcPath: String, horizontal: Boolean): String? = runCatching {
        val src = BitmapFactory.decodeFile(srcPath) ?: return null
        val m = Matrix().apply {
            if (horizontal) preScale(-1f, 1f) else preScale(1f, -1f)
        }
        val flipped = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        if (flipped !== src) src.recycle()
        repository.fillsDir.mkdirs()
        val outFile = File(repository.fillsDir, "lasso_flip_${UUID.randomUUID().toString().take(8)}.png")
        FileOutputStream(outFile).use { flipped.compress(Bitmap.CompressFormat.PNG, 100, it) }
        flipped.recycle()
        outFile.absolutePath
    }.getOrNull()

    fun flipSelectedElements(horizontal: Boolean) {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) return
        if (isSelectionLocked(state)) {
            showStatus("Locked — tap Unlock to flip")
            return
        }
        var flipCx = 0.5f
        var flipCy = 0.5f
        var didFlip = false
        commitMutation(recordUndo = true, historyLabel = if (horizontal) "Flip H" else "Flip V") { p ->
            val bounds = CanvasRenderer.computeProjectSelectionBounds(p, state.currentFrameIndex, selIds, state.viewDrawingsLayerIndex)
                ?: return@commitMutation p
            flipCx = bounds.centerX()
            flipCy = bounds.centerY()
            didFlip = true
            val frameIdx = state.currentFrameIndex
            val updatedLayers = p.layers.mapIndexed { idx, layer ->
                if (!isLayerSelectable(state, idx, layer, p.frameCount)) return@mapIndexed layer
                val frames = ensureFrameListSize(layer.frames, p.frameCount)
                val frame = frames[frameIdx]
                val expanded = expandIdsForState(state, frame, selIds)
                if (frame.elements.none { it.id in expanded && !it.isLocked }) return@mapIndexed layer
                val resolvedT = SceneSequenceEngine.resolveHierarchyTransform(p.layers, idx, frameIdx)
                val localCenter = com.example.engine.LassoEngine.transformPointToLayerLocal(
                    NormalizedPoint(flipCx, flipCy),
                    resolvedT,
                )
                val newEls = frame.elements.map { el ->
                    if (el.id in expanded && !el.isLocked) {
                        val flippedPts = el.points.map { pt ->
                            NormalizedPoint(
                                x = if (horizontal) (2f * localCenter.x - pt.x) else pt.x,
                                y = if (!horizontal) (2f * localCenter.y - pt.y) else pt.y,
                                pressure = pt.pressure,
                            )
                        }
                        val nextBmpPath = if (el.fillBitmapPath != null && el.points.size >= 2) {
                            flipBitmapFile(el.fillBitmapPath, horizontal) ?: el.fillBitmapPath
                        } else el.fillBitmapPath
                        el.copy(points = flippedPts, fillBitmapPath = nextBmpPath)
                    } else el
                }
                frames[frameIdx] = frame.copy(elements = newEls)
                layer.copy(frames = frames)
            }
            p.copy(layers = updatedLayers)
        }
        if (didFlip && state.selectedLassoPolygon.isNotEmpty()) {
            _uiState.update { cur ->
                cur.copy(
                    selectedLassoPolygon = cur.selectedLassoPolygon.map { pt ->
                        NormalizedPoint(
                            x = if (horizontal) (2f * flipCx - pt.x) else pt.x,
                            y = if (!horizontal) (2f * flipCy - pt.y) else pt.y,
                            pressure = pt.pressure,
                        )
                    }
                )
            }
        }
        showStatus(if (horizontal) "Flipped horizontally" else "Flipped vertically")
    }

    fun tweenSelectedGroupAcrossFrames() {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) {
            showStatus("Select a group or asset first")
            return
        }
        val project = state.project ?: return
        val layer = project.layers.getOrNull(state.activeLayerIndex) ?: return
        if (layer.isLocked) {
            showStatus("Layer \"${layer.name}\" is locked")
            return
        }
        if (isSelectionLocked(state)) {
            showStatus("Unlock group before tweening")
            return
        }
        val frames = ensureFrameListSize(layer.frames, project.frameCount)
        val curIdx = state.currentFrameIndex
        val curFrame = frames[curIdx]
        val expanded = expandToGroupIds(curFrame, selIds)
        val curEls = curFrame.elements.filter { it.id in expanded }
        if (curEls.isEmpty()) return

        // Ensure groupId exists so the keyframe can be matched on another frame
        val groupId = curEls.firstOrNull { !it.groupId.isNullOrBlank() }?.groupId
            ?: "grp_${UUID.randomUUID().toString().take(8)}"

        val otherFramesWithGroup = frames.indices.filter { idx ->
            idx != curIdx && frames[idx].elements.any { it.groupId == groupId }
        }

        if (otherFramesWithGroup.isEmpty()) {
            // First tap: stamp a matching end keyframe a few frames ahead (or previous if at end)
            val targetIdx = when {
                curIdx + 4 < project.frameCount -> curIdx + 4
                curIdx + 1 < project.frameCount -> curIdx + 1
                curIdx > 0 -> curIdx - 1
                else -> {
                    showStatus("Add another frame to tween this group")
                    return
                }
            }
            val copied = curEls.map {
                it.copy(
                    id = UUID.randomUUID().toString(),
                    groupId = groupId,
                    isLocked = false,
                )
            }
            val assignedIds = copied.map { it.id }.toSet()
            commitMutation(recordUndo = true, historyLabel = "Group Keyframe") { p ->
                val updatedLayers = p.layers.toMutableList()
                val l = updatedLayers[state.activeLayerIndex]
                val fs = ensureFrameListSize(l.frames, p.frameCount)
                fs[curIdx] = fs[curIdx].copy(
                    elements = fs[curIdx].elements.map { if (it.id in expanded) it.copy(groupId = groupId) else it }
                )
                fs[targetIdx] = fs[targetIdx].copy(
                    elements = fs[targetIdx].elements + copied
                )
                updatedLayers[state.activeLayerIndex] = l.copy(frames = fs)
                p.copy(layers = updatedLayers)
            }
            _uiState.update {
                it.copy(
                    currentFrameIndex = targetIdx,
                    selectedElementId = null,
                    selectedElementIds = assignedIds,
                )
            }
            showStatus("Keyframe added on F${targetIdx + 1} — move it & tap Tween again")
            return
        }

        // Second tap: find nearest forward keyframe (else nearest backward keyframe) and tween in-betweens
        val partnerIdx = otherFramesWithGroup.filter { it > curIdx }.minOrNull()
            ?: otherFramesWithGroup.filter { it < curIdx }.maxOrNull()
            ?: return
        val startIdx = minOf(curIdx, partnerIdx)
        val endIdx = maxOf(curIdx, partnerIdx)
        val span = endIdx - startIdx
        if (span < 2) {
            showStatus("Leave at least 1 frame between keyframes to tween")
            return
        }

        val startEls = frames[startIdx].elements.filter { it.groupId == groupId }
        val endEls = frames[endIdx].elements.filter { it.groupId == groupId }
        if (startEls.isEmpty() || endEls.isEmpty()) return

        val startBounds = CanvasRenderer.computeSelectionBounds(frames[startIdx], startEls.map { it.id }.toSet())
        val endBounds = CanvasRenderer.computeSelectionBounds(frames[endIdx], endEls.map { it.id }.toSet())

        commitMutation(recordUndo = true, historyLabel = "Tween Group") { p ->
            val updatedLayers = p.layers.toMutableList()
            val l = updatedLayers[state.activeLayerIndex]
            val fs = ensureFrameListSize(l.frames, p.frameCount)
            for (fIdx in (startIdx + 1) until endIdx) {
                val rawT = (fIdx - startIdx).toFloat() / span.toFloat()
                val t = rawT * rawT * (3f - 2f * rawT) // smooth ease-in-out
                val interpolated = if (startEls.size == endEls.size) {
                    startEls.zip(endEls).map { (a, b) ->
                        val pts = if (a.points.size == b.points.size) {
                            a.points.zip(b.points).map { (pa, pb) ->
                                NormalizedPoint(
                                    x = pa.x + (pb.x - pa.x) * t,
                                    y = pa.y + (pb.y - pa.y) * t,
                                    pressure = pa.pressure + (pb.pressure - pa.pressure) * t,
                                )
                            }
                        } else {
                            val ax = a.points.firstOrNull()?.x ?: 0.5f
                            val ay = a.points.firstOrNull()?.y ?: 0.5f
                            val bx = b.points.firstOrNull()?.x ?: ax
                            val by = b.points.firstOrNull()?.y ?: ay
                            val dx = (bx - ax) * t
                            val dy = (by - ay) * t
                            a.points.map { NormalizedPoint(it.x + dx, it.y + dy, it.pressure) }
                        }
                        a.copy(
                            id = UUID.randomUUID().toString(),
                            points = pts,
                            strokeWidthNorm = a.strokeWidthNorm + (b.strokeWidthNorm - a.strokeWidthNorm) * t,
                            opacity = a.opacity + (b.opacity - a.opacity) * t,
                            textSizeNorm = a.textSizeNorm + (b.textSizeNorm - a.textSizeNorm) * t,
                            textRotationDeg = a.textRotationDeg + (b.textRotationDeg - a.textRotationDeg) * t,
                            groupId = groupId,
                            isLocked = false,
                        )
                    }
                } else {
                    // Fallback: translate & uniformly scale start group towards end group bounds
                    val sCx = startBounds?.centerX() ?: 0.5f
                    val sCy = startBounds?.centerY() ?: 0.5f
                    val eCx = endBounds?.centerX() ?: sCx
                    val eCy = endBounds?.centerY() ?: sCy
                    val sW = (startBounds?.width() ?: 0.2f).coerceAtLeast(0.01f)
                    val eW = (endBounds?.width() ?: sW).coerceAtLeast(0.01f)
                    val scale = 1f + ((eW / sW) - 1f) * t
                    val cx = sCx + (eCx - sCx) * t
                    val cy = sCy + (eCy - sCy) * t
                    startEls.map { a ->
                        a.copy(
                            id = UUID.randomUUID().toString(),
                            points = a.points.map { pt ->
                                NormalizedPoint(cx + (pt.x - sCx) * scale, cy + (pt.y - sCy) * scale, pt.pressure)
                            },
                            groupId = groupId,
                            isLocked = false,
                        )
                    }
                }
                val kept = fs[fIdx].elements.filterNot { it.groupId == groupId }
                fs[fIdx] = fs[fIdx].copy(elements = kept + interpolated)
            }
            updatedLayers[state.activeLayerIndex] = l.copy(frames = fs)
            p.copy(layers = updatedLayers)
        }
        showStatus("Tweened group across ${span - 1} frame${if (span - 1 == 1) "" else "s"}!")
    }

    fun recolorSelectedStroke(colorArgb: Long) {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) return
        if (isSelectionLocked(state)) {
            showStatus("Locked — tap Unlock to recolor")
            return
        }
        commitMutation(recordUndo = true) { p ->
            val frameIdx = state.currentFrameIndex
            val updatedLayers = p.layers.mapIndexed { idx, layer ->
                if (!isLayerSelectable(state, idx, layer, p.frameCount)) return@mapIndexed layer
                val frames = ensureFrameListSize(layer.frames, p.frameCount)
                val frame = frames[frameIdx]
                val expanded = expandIdsForState(state, frame, selIds)
                if (frame.elements.none { it.id in expanded && !it.isLocked }) return@mapIndexed layer
                frames[frameIdx] = frame.copy(
                    elements = frame.elements.map { el ->
                        if (el.id in expanded && !el.isLocked) {
                            el.copy(
                                colorArgb = colorArgb,
                                fillColorArgb = if (el.fillColorArgb != null) colorArgb else null,
                            )
                        } else el
                    }
                )
                layer.copy(frames = frames)
            }
            p.copy(layers = updatedLayers)
        }
    }

    fun duplicateSelectedStroke() {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) return
        val newIds = mutableSetOf<String>()
        commitMutation(recordUndo = true) { p ->
            val frameIdx = state.currentFrameIndex
            val groupRemap = mutableMapOf<String, String>()
            val updatedLayers = p.layers.mapIndexed { idx, layer ->
                if (!isLayerSelectable(state, idx, layer, p.frameCount)) return@mapIndexed layer
                val frames = ensureFrameListSize(layer.frames, p.frameCount)
                val frame = frames[frameIdx]
                val expanded = expandIdsForState(state, frame, selIds)
                val targets = frame.elements.filter { it.id in expanded }
                if (targets.isEmpty()) return@mapIndexed layer
                val resolvedT = SceneSequenceEngine.resolveHierarchyTransform(p.layers, idx, frameIdx)
                val (ldx, ldy) = com.example.engine.LassoEngine.transformDeltaToLayerLocal(0.04f, 0.04f, resolvedT)
                val copies = targets.map { target ->
                    val remappedGroup = target.groupId?.let { old -> groupRemap.getOrPut(old) { "grp_${UUID.randomUUID().toString().take(8)}" } }
                    target.copy(
                        id = UUID.randomUUID().toString(),
                        groupId = remappedGroup,
                        isLocked = false,
                        points = target.points.map { NormalizedPoint(it.x + ldx, it.y + ldy, it.pressure) },
                    )
                }
                newIds.addAll(copies.map { it.id })
                frames[frameIdx] = frame.copy(elements = frame.elements + copies)
                layer.copy(frames = frames)
            }
            p.copy(layers = updatedLayers)
        }
        _uiState.update { cur ->
            cur.copy(
                selectedElementId = null,
                selectedElementIds = newIds,
                selectedLassoPolygon = if (cur.selectedLassoPolygon.isNotEmpty()) {
                    cur.selectedLassoPolygon.map { NormalizedPoint(it.x + 0.04f, it.y + 0.04f, it.pressure) }
                } else emptyList(),
            )
        }
    }

    fun deleteSelectedStroke() {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) return
        if (isSelectionLocked(state)) {
            showStatus("Locked — tap Unlock to delete")
            return
        }
        commitMutation(recordUndo = true) { p ->
            val frameIdx = state.currentFrameIndex
            val updatedLayers = p.layers.mapIndexed { idx, layer ->
                if (!isLayerSelectable(state, idx, layer, p.frameCount)) return@mapIndexed layer
                val frames = ensureFrameListSize(layer.frames, p.frameCount)
                val frame = frames[frameIdx]
                val expanded = expandIdsForState(state, frame, selIds)
                if (frame.elements.none { it.id in expanded && !it.isLocked }) return@mapIndexed layer
                frames[frameIdx] = frame.copy(elements = frame.elements.filterNot { it.id in expanded && !it.isLocked })
                layer.copy(frames = frames)
            }
            p.copy(layers = updatedLayers)
        }
        _uiState.update {
            it.copy(
                selectedElementId = null,
                selectedElementIds = emptySet(),
                selectedLassoPolygon = emptyList(),
                selectionMoveOnly = false,
            )
        }
    }

    // Wave 11: Vector Control-Point Editing & Post-Draw Restyling
    fun updateSelectedStrokePoint(elementId: String, pointIndex: Int, newX: Float, newY: Float) {
        val state = _uiState.value
        val clampedX = newX.coerceIn(0f, 1f)
        val clampedY = newY.coerceIn(0f, 1f)
        commitMutation(recordUndo = false) { p ->
            val updatedLayers = p.layers.toMutableList()
            val layer = updatedLayers.getOrNull(state.activeLayerIndex) ?: return@commitMutation p
            val frames = ensureFrameListSize(layer.frames, p.frameCount)
            val frame = frames[state.currentFrameIndex]
            val newEls = frame.elements.map { el ->
                if (el.id == elementId && !el.isLocked && el.groupId == null && pointIndex in el.points.indices) {
                    val pts = el.points.toMutableList()
                    val old = pts[pointIndex]
                    pts[pointIndex] = old.copy(x = clampedX, y = clampedY)
                    el.copy(points = pts)
                } else el
            }
            frames[state.currentFrameIndex] = frame.copy(elements = newEls)
            updatedLayers[state.activeLayerIndex] = layer.copy(frames = frames)
            p.copy(layers = updatedLayers)
        }
    }

    fun setSelectedStrokeWidth(widthNorm: Float) {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty() || isSelectionLocked(state)) return
        val clamped = widthNorm.coerceIn(0.004f, 0.08f)
        commitMutation(recordUndo = false) { p ->
            val frameIdx = state.currentFrameIndex
            val updatedLayers = p.layers.mapIndexed { idx, layer ->
                if (!isLayerSelectable(state, idx, layer, p.frameCount)) return@mapIndexed layer
                val frames = ensureFrameListSize(layer.frames, p.frameCount)
                val frame = frames[frameIdx]
                val expanded = expandIdsForState(state, frame, selIds)
                if (frame.elements.none { it.id in expanded && !it.isLocked }) return@mapIndexed layer
                frames[frameIdx] = frame.copy(
                    elements = frame.elements.map { if (it.id in expanded && !it.isLocked) it.copy(strokeWidthNorm = clamped) else it }
                )
                layer.copy(frames = frames)
            }
            p.copy(layers = updatedLayers)
        }
    }

    fun setSelectedStrokeOpacity(opacity: Float) {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty() || isSelectionLocked(state)) return
        val clamped = opacity.coerceIn(0.1f, 1f)
        commitMutation(recordUndo = false) { p ->
            val frameIdx = state.currentFrameIndex
            val updatedLayers = p.layers.mapIndexed { idx, layer ->
                if (!isLayerSelectable(state, idx, layer, p.frameCount)) return@mapIndexed layer
                val frames = ensureFrameListSize(layer.frames, p.frameCount)
                val frame = frames[frameIdx]
                val expanded = expandIdsForState(state, frame, selIds)
                if (frame.elements.none { it.id in expanded && !it.isLocked }) return@mapIndexed layer
                frames[frameIdx] = frame.copy(
                    elements = frame.elements.map { if (it.id in expanded && !it.isLocked) it.copy(opacity = clamped) else it }
                )
                layer.copy(frames = frames)
            }
            p.copy(layers = updatedLayers)
        }
    }

    fun toggleSelectedShapeFilled() {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty() || isSelectionLocked(state)) return
        commitMutation(recordUndo = true, historyLabel = "Toggle Fill") { p ->
            val updatedLayers = p.layers.toMutableList()
            val layer = updatedLayers.getOrNull(state.activeLayerIndex) ?: return@commitMutation p
            val frames = ensureFrameListSize(layer.frames, p.frameCount)
            val frame = frames[state.currentFrameIndex]
            val expanded = expandToGroupIds(frame, selIds)
            frames[state.currentFrameIndex] = frame.copy(
                elements = frame.elements.map { el ->
                    if (el.id in expanded && !el.isLocked && el.shapeKind != null) el.copy(shapeFilled = !el.shapeFilled) else el
                }
            )
            updatedLayers[state.activeLayerIndex] = layer.copy(frames = frames)
            p.copy(layers = updatedLayers)
        }
    }

    fun nudgeActiveLayerTransform(dxNorm: Float, dyNorm: Float) {
        updateCurrentFrameTransform { t ->
            t.copy(
                offsetX = (t.offsetX + dxNorm).coerceIn(-0.8f, 0.8f),
                offsetY = (t.offsetY + dyNorm).coerceIn(-0.8f, 0.8f),
            )
        }
    }

    fun toggleCrossSceneOnion() {
        _uiState.update { it.copy(showCrossSceneOnion = !it.showCrossSceneOnion) }
        showStatus(if (_uiState.value.showCrossSceneOnion) "Cross-Scene Onion Skin ON" else "Cross-Scene Onion Skin OFF")
    }

    fun toggleMotionArc() {
        _uiState.update { it.copy(showMotionArc = !it.showMotionArc) }
    }

    fun setWideInspectorTab(tab: WideInspectorTab) {
        _uiState.update { it.copy(wideInspectorTab = tab, wideSidebarOpen = true) }
    }

    fun toggleWideSidebar() {
        _uiState.update { it.copy(wideSidebarOpen = !it.wideSidebarOpen) }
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

    fun setAudioTrimRange(trimStartMs: Long, trimEndMs: Long?) {
        val cur = _uiState.value.project?.audioTrack ?: return
        val maxMs = cur.durationMs.coerceAtLeast(100L)
        val safeStart = trimStartMs.coerceIn(0L, maxMs - 50L)
        val safeEnd = (trimEndMs ?: maxMs).coerceIn(safeStart + 50L, maxMs)
        val isFull = safeStart == 0L && safeEnd >= maxMs
        val updated = cur.copy(
            trimStartMs = if (isFull) 0L else safeStart,
            trimEndMs = if (isFull) null else safeEnd,
        )
        commitMutation(recordUndo = true, historyLabel = "Trim Audio") { it.copy(audioTrack = updated) }
        audioPlayer.prepare(updated)
        val startSec = String.format(java.util.Locale.US, "%.2fs", updated.effectiveTrimStartMs / 1000f)
        val endSec = String.format(java.util.Locale.US, "%.2fs", updated.effectiveTrimEndMs / 1000f)
        showStatus(if (isFull) "Audio full length" else "Audio trimmed $startSec–$endSec")
    }

    fun clearAudioTrim() = setAudioTrimRange(0L, null)

    fun setAudioStartFrameOffset(offsetFrames: Int) {
        val cur = _uiState.value.project?.audioTrack ?: return
        val safeOffset = offsetFrames.coerceAtLeast(0)
        val updated = cur.copy(startFrameOffset = safeOffset)
        commitMutation(recordUndo = true, historyLabel = "Move Audio Track") { it.copy(audioTrack = updated) }
        showStatus(if (safeOffset == 0) "Audio starts at F1" else "Audio shifted to F${safeOffset + 1} (+${safeOffset}f)")
    }

    fun setActiveAudioFade(fadeInMs: Long, fadeOutMs: Long) {
        val p = _uiState.value.project ?: return
        val safeIn = fadeInMs.coerceIn(0L, 4000L)
        val safeOut = fadeOutMs.coerceIn(0L, 4000L)
        commitMutation(recordUndo = false) { proj ->
            proj.copy(audioFadeInMs = safeIn, audioFadeOutMs = safeOut)
        }
        val inSec = String.format(java.util.Locale.US, "%.1fs", safeIn / 1000f)
        val outSec = String.format(java.util.Locale.US, "%.1fs", safeOut / 1000f)
        showStatus("Audio fade In $inSec · Out $outSec")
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
                commitMutation(recordUndo = true, historyLabel = "Add Voiceover") { it.copy(voiceoverTrack = track) }
                voiceoverPlayer.prepare(track)
                showStatus("Attached voiceover track (${"%.1f".format(track.durationMs / 1000f)}s)")
            } else {
                showStatus("Could not process voiceover")
            }
        }
    }

    fun toggleVoiceoverMute() {
        val cur = _uiState.value.project?.voiceoverTrack ?: return
        val updated = cur.copy(isMuted = !cur.isMuted)
        commitMutation(recordUndo = false) { it.copy(voiceoverTrack = updated) }
        voiceoverPlayer.prepare(updated)
        if (updated.isMuted) voiceoverPlayer.pause()
    }

    fun setVoiceoverVolume(volume: Float) {
        val cur = _uiState.value.project?.voiceoverTrack ?: return
        val updated = cur.copy(volume = volume.coerceIn(0f, 1f))
        commitMutation(recordUndo = false) { it.copy(voiceoverTrack = updated) }
        voiceoverPlayer.prepare(updated)
    }

    fun setVoiceoverTrimRange(trimStartMs: Long, trimEndMs: Long?) {
        val cur = _uiState.value.project?.voiceoverTrack ?: return
        val maxMs = cur.durationMs.coerceAtLeast(100L)
        val safeStart = trimStartMs.coerceIn(0L, maxMs - 50L)
        val safeEnd = (trimEndMs ?: maxMs).coerceIn(safeStart + 50L, maxMs)
        val isFull = safeStart == 0L && safeEnd >= maxMs
        val updated = cur.copy(
            trimStartMs = if (isFull) 0L else safeStart,
            trimEndMs = if (isFull) null else safeEnd,
        )
        commitMutation(recordUndo = true, historyLabel = "Trim Voiceover") { it.copy(voiceoverTrack = updated) }
        voiceoverPlayer.prepare(updated)
        val startSec = String.format(java.util.Locale.US, "%.2fs", updated.effectiveTrimStartMs / 1000f)
        val endSec = String.format(java.util.Locale.US, "%.2fs", updated.effectiveTrimEndMs / 1000f)
        showStatus(if (isFull) "Voiceover full length" else "Voiceover trimmed $startSec–$endSec")
    }

    fun setVoiceoverStartFrameOffset(offsetFrames: Int) {
        val cur = _uiState.value.project?.voiceoverTrack ?: return
        val safeOffset = offsetFrames.coerceAtLeast(0)
        val updated = cur.copy(startFrameOffset = safeOffset)
        commitMutation(recordUndo = true, historyLabel = "Move Voiceover") { it.copy(voiceoverTrack = updated) }
        showStatus(if (safeOffset == 0) "Voiceover starts at F1" else "Voiceover shifted to F${safeOffset + 1} (+${safeOffset}f)")
    }

    fun removeVoiceoverTrack() {
        voiceoverPlayer.release()
        commitMutation(recordUndo = true, historyLabel = "Remove Voiceover") { it.copy(voiceoverTrack = null) }
        showStatus("Removed voiceover track")
    }

    fun setShowCloudBackupSheet(show: Boolean) {
        if (show) refreshCloudMediaAudit()
        _uiState.update { it.copy(showCloudBackupSheet = show) }
    }

    fun refreshCloudMediaAudit() {
        val project = _uiState.value.project ?: return
        val audit = CloudMediaInspector.inspect(project)
        _uiState.update { it.copy(missingMediaCount = audit.missingPaths.size) }
    }

    fun recordCloudSyncTimestamp(timestampMs: Long) {
        val projectId = _uiState.value.project?.id ?: return
        EditorUiPrefs(getApplication()).saveLastCloudSyncMs(projectId, timestampMs)
        _uiState.update { it.copy(lastCloudSyncMs = timestampMs, isCloudSyncing = false, cloudSyncError = false) }
    }

    fun enableCameraTrackOnTimeline() {
        _uiState.update { it.copy(showCameraTrackOnTimeline = true) }
    }

    fun cancelVoiceRecording(reason: String? = null) {
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        voiceRecorder.cancel()
        _uiState.update {
            it.copy(
                isRecordingVoice = false,
                recordingElapsedMs = 0L,
                statusMessage = reason ?: it.statusMessage,
            )
        }
    }

    // Playback & timeline (respects frame holdCount + synced audio + SFX + scrub tick!)
    fun selectFrame(index: Int) {
        val p = _uiState.value.project ?: return
        val safe = index.coerceIn(0, (p.frameCount - 1).coerceAtLeast(0))
        val changed = safe != _uiState.value.currentFrameIndex
        _uiState.update { it.copy(currentFrameIndex = safe, selectedElementId = null, selectedElementIds = emptySet(), selectedLassoPolygon = emptyList()) }
        if (changed && _uiState.value.audioScrubEnabled) {
            playScrubTick()
        }
    }

    fun stepFrame(delta: Int) {
        val p = _uiState.value.project ?: return
        if (p.frameCount <= 0) return
        stopPlayback()
        val next = (_uiState.value.currentFrameIndex + delta + p.frameCount) % p.frameCount
        _uiState.update { it.copy(currentFrameIndex = next, selectedElementId = null, selectedElementIds = emptySet(), selectedLassoPolygon = emptyList()) }
        if (_uiState.value.audioScrubEnabled) playScrubTick()
    }

    fun togglePlayback() {
        if (_uiState.value.isPlaying) stopPlayback() else startPlayback()
    }

    fun toggleLooping() = _uiState.update { it.copy(isLooping = !it.isLooping) }

    fun togglePlayAllScenes() {
        _uiState.update { it.copy(playAllScenes = !it.playAllScenes) }
        val enabled = _uiState.value.playAllScenes
        showStatus(if (enabled) "Continuous Play All Scenes ON" else "Playback loops active scene only")
    }

    private fun computeAudioFadeMultiplier(proj: ProjectData, frameIndex: Int): Float {
        val elapsedMs = (proj.startExpandedIndexOf(frameIndex) * 1000L) / proj.fps.coerceIn(1, 60)
        val totalMs = (proj.totalExpandedFrames * 1000L) / proj.fps.coerceIn(1, 60)
        val fadeIn = proj.audioFadeInMs.coerceAtLeast(0L)
        val fadeOut = proj.audioFadeOutMs.coerceAtLeast(0L)
        var gain = 1f
        if (fadeIn > 0L && elapsedMs < fadeIn) {
            gain = minOf(gain, (elapsedMs.toFloat() / fadeIn.toFloat()).coerceIn(0f, 1f))
        }
        if (fadeOut > 0L) {
            val remaining = (totalMs - elapsedMs).coerceAtLeast(0L)
            if (remaining < fadeOut) {
                gain = minOf(gain, (remaining.toFloat() / fadeOut.toFloat()).coerceIn(0f, 1f))
            }
        }
        return gain
    }

    private fun startPlayback() {
        val p = _uiState.value.project ?: return
        val loopStart = p.effectiveLoopStart
        val loopEnd = p.effectiveLoopEnd
        val canSpanScenes = _uiState.value.playAllScenes && p.totalSceneCount > 1
        if (!canSpanScenes && (p.frameCount <= 1 || loopEnd <= loopStart)) return
        playbackJob?.cancel()
        val initialIdx = _uiState.value.currentFrameIndex.coerceIn(loopStart, loopEnd)
        _uiState.update { it.copy(isPlaying = true, currentFrameIndex = initialIdx, selectedElementId = null, selectedElementIds = emptySet(), selectedLassoPolygon = emptyList()) }

        val startExpanded = p.startExpandedIndexOf(initialIdx)
        val startMs = (startExpanded * 1000L) / p.fps.coerceIn(1, 60)
        val audioTrimStart = p.audioTrack?.effectiveTrimStartMs ?: 0L
        audioPlayer.startFrom(audioTrimStart + startMs, p.audioTrack)
        audioPlayer.setGain(computeAudioFadeMultiplier(p, initialIdx), p.audioTrack)
        val voTrimStart = p.voiceoverTrack?.effectiveTrimStartMs ?: 0L
        voiceoverPlayer.startFrom(voTrimStart + startMs, p.voiceoverTrack)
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
                val spanning = curState.playAllScenes && proj.totalSceneCount > 1
                if (nextIdx > rEnd) {
                    if (spanning) {
                        val sceneCount = proj.totalSceneCount
                        val nextSceneIdx = proj.activeSceneIndex + 1
                        if (nextSceneIdx < sceneCount) {
                            val outgoingScene = proj.snapshotActiveScene()
                            val outgoingTransition = outgoingScene.transitionOut
                            val trFrames = outgoingScene.transitionFrames.coerceIn(2, 10)
                            val fromBmp = if (outgoingTransition != SceneTransition.CUT) {
                                withContext(Dispatchers.Default) {
                                    runCatching {
                                        val tw = 640
                                        val th = (tw / proj.aspectRatio.coerceIn(0.45f, 2.2f)).toInt().coerceIn(240, 960)
                                        CanvasRenderer.renderProjectFrameToBitmap(
                                            project = proj,
                                            frameIndex = curState.currentFrameIndex,
                                            width = tw,
                                            height = th,
                                            includeOnionSkin = false,
                                            includeGrid = false,
                                            applyCamera = true,
                                        )
                                    }.getOrNull()
                                }
                            } else null
                            val nextProj = proj.switchToScene(nextSceneIdx)
                            _uiState.update {
                                it.copy(
                                    project = nextProj,
                                    currentFrameIndex = 0,
                                    activeLayerIndex = (nextProj.layers.size - 1).coerceAtLeast(0),
                                    liveTransitionFromBitmap = fromBmp,
                                    liveTransitionType = if (fromBmp != null) outgoingTransition else SceneTransition.CUT,
                                    liveTransitionProgress = if (fromBmp != null) 0.05f else 0f,
                                )
                            }
                            audioPlayer.startFrom(0L, nextProj.audioTrack)
                            audioPlayer.setGain(computeAudioFadeMultiplier(nextProj, 0), nextProj.audioTrack)
                            voiceoverPlayer.startFrom(nextProj.voiceoverTrack?.effectiveTrimStartMs ?: 0L, nextProj.voiceoverTrack)
                            playSfxAtFrame(nextProj, 0)
                            if (fromBmp != null) {
                                val stepDelayMs = (1000L / proj.fps.coerceIn(1, 60)).coerceAtLeast(24L)
                                for (step in 1..trFrames) {
                                    delay(stepDelayMs)
                                    val prog = step.toFloat() / trFrames.toFloat()
                                    _uiState.update { it.copy(liveTransitionProgress = prog) }
                                }
                                _uiState.update {
                                    it.copy(
                                        liveTransitionFromBitmap = null,
                                        liveTransitionType = SceneTransition.CUT,
                                        liveTransitionProgress = 0f,
                                    )
                                }
                                fromBmp.recycle()
                            }
                        } else if (curState.isLooping) {
                            val firstProj = proj.switchToScene(0)
                            _uiState.update {
                                it.copy(
                                    project = firstProj,
                                    currentFrameIndex = 0,
                                    activeLayerIndex = (firstProj.layers.size - 1).coerceAtLeast(0),
                                    liveTransitionFromBitmap = null,
                                    liveTransitionType = SceneTransition.CUT,
                                    liveTransitionProgress = 0f,
                                )
                            }
                            audioPlayer.startFrom(0L, firstProj.audioTrack)
                            audioPlayer.setGain(computeAudioFadeMultiplier(firstProj, 0), firstProj.audioTrack)
                            voiceoverPlayer.startFrom(firstProj.voiceoverTrack?.effectiveTrimStartMs ?: 0L, firstProj.voiceoverTrack)
                            playSfxAtFrame(firstProj, 0)
                        } else {
                            _uiState.update {
                                it.copy(
                                    isPlaying = false,
                                    currentFrameIndex = rStart,
                                    liveTransitionFromBitmap = null,
                                    liveTransitionType = SceneTransition.CUT,
                                    liveTransitionProgress = 0f,
                                )
                            }
                            audioPlayer.pause()
                            voiceoverPlayer.pause()
                            stopAllSfx()
                            break
                        }
                    } else if (curState.isLooping) {
                        _uiState.update { it.copy(currentFrameIndex = rStart) }
                        val loopMs = (proj.startExpandedIndexOf(rStart) * 1000L) / proj.fps.coerceIn(1, 60)
                        val audioTrimStart = proj.audioTrack?.effectiveTrimStartMs ?: 0L
                        audioPlayer.startFrom(audioTrimStart + loopMs, proj.audioTrack)
                        audioPlayer.setGain(computeAudioFadeMultiplier(proj, rStart), proj.audioTrack)
                        val voTrimStart = proj.voiceoverTrack?.effectiveTrimStartMs ?: 0L
                        voiceoverPlayer.startFrom(voTrimStart + loopMs, proj.voiceoverTrack)
                        playSfxAtFrame(proj, rStart)
                    } else {
                        _uiState.update { it.copy(isPlaying = false, currentFrameIndex = rStart) }
                        audioPlayer.pause()
                        voiceoverPlayer.pause()
                        stopAllSfx()
                        break
                    }
                } else {
                    _uiState.update { it.copy(currentFrameIndex = nextIdx) }
                    val elapsedMs = (proj.startExpandedIndexOf(nextIdx) * 1000L) / proj.fps.coerceIn(1, 60)
                    val trimmedAudioDur = proj.audioTrack?.takeIf { it.hasTrim }?.trimmedDurationMs
                    if (trimmedAudioDur != null && elapsedMs >= trimmedAudioDur) {
                        audioPlayer.pause()
                    } else {
                        audioPlayer.setGain(computeAudioFadeMultiplier(proj, nextIdx), proj.audioTrack)
                    }
                    val trimmedVoDur = proj.voiceoverTrack?.takeIf { it.hasTrim }?.trimmedDurationMs
                    if (trimmedVoDur != null && elapsedMs >= trimmedVoDur) {
                        voiceoverPlayer.pause()
                    }
                    playSfxAtFrame(proj, nextIdx)
                }
            }
        }
    }

    internal fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        audioPlayer.pause()
        voiceoverPlayer.pause()
        stopAllSfx()
        _uiState.update {
            it.copy(
                isPlaying = false,
                liveTransitionFromBitmap = null,
                liveTransitionType = SceneTransition.CUT,
                liveTransitionProgress = 0f,
            )
        }
    }

    fun addBlankFrameAfterCurrent() {
        stopPlayback()
        val state = _uiState.value
        val activeLayerName = state.project?.layers?.getOrNull(state.activeLayerIndex)?.name ?: "layer"
        var targetFrame = state.currentFrameIndex + 1
        commitMutation(recordUndo = true, historyLabel = "Add Frame ($activeLayerName)") { p ->
            val (updated, idx) = TimelineCellEngine.addBlankFrameOnLayer(p, state.activeLayerIndex, state.currentFrameIndex)
            targetFrame = idx
            updated
        }
        _uiState.update { it.copy(currentFrameIndex = targetFrame, selectedElementId = null, selectedElementIds = emptySet(), selectedLassoPolygon = emptyList()) }
        showStatus("Added frame ${targetFrame + 1} on $activeLayerName")
    }

    fun addBlankFrameAtEndOnLayer(layerIndex: Int) {
        stopPlayback()
        val state = _uiState.value
        val p0 = state.project ?: return
        if (layerIndex !in p0.layers.indices) return
        val layerName = p0.layers[layerIndex].name
        var targetFrame = p0.frameCount
        commitMutation(recordUndo = true, historyLabel = "Add Frame ($layerName)") { p ->
            val (updated, idx) = TimelineCellEngine.addBlankFrameOnLayer(p, layerIndex, p.frameCount - 1)
            targetFrame = idx
            updated
        }
        _uiState.update {
            it.copy(
                activeLayerIndex = layerIndex,
                currentFrameIndex = targetFrame,
                selectedElementId = null,
                selectedElementIds = emptySet(),
                selectedLassoPolygon = emptyList(),
            )
        }
        showStatus("Added frame ${targetFrame + 1} on $layerName")
    }

    fun duplicateCurrentFrame() {
        stopPlayback()
        val state = _uiState.value
        val activeLayerName = state.project?.layers?.getOrNull(state.activeLayerIndex)?.name ?: "layer"
        var targetFrame = state.currentFrameIndex + 1
        commitMutation(recordUndo = true, historyLabel = "Duplicate Frame ($activeLayerName)") { p ->
            val (updated, idx) = TimelineCellEngine.duplicateFrameOnLayer(p, state.activeLayerIndex, state.currentFrameIndex)
            targetFrame = idx
            updated
        }
        _uiState.update { it.copy(currentFrameIndex = targetFrame, selectedElementId = null, selectedElementIds = emptySet(), selectedLassoPolygon = emptyList()) }
        showStatus("Duplicated frame ${state.currentFrameIndex + 1} on $activeLayerName")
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
        val state = _uiState.value
        val p = state.project ?: return
        if (p.frameCount <= 1) {
            clearActiveLayerOnCurrentFrame()
            return
        }
        stopPlayback()
        val activeLayerName = p.layers.getOrNull(state.activeLayerIndex)?.name ?: "layer"
        val delIdx = state.currentFrameIndex
        var nextFrame = delIdx
        commitMutation(recordUndo = true, historyLabel = "Delete Frame ($activeLayerName)") { proj ->
            val (updated, idx) = TimelineCellEngine.deleteFrameOnLayer(proj, state.activeLayerIndex, delIdx)
            nextFrame = idx
            updated
        }
        _uiState.update {
            it.copy(
                currentFrameIndex = nextFrame,
                selectedElementId = null,
                selectedTimelineCells = emptySet(),
            )
        }
        showStatus("Removed frame ${delIdx + 1} on $activeLayerName")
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

    fun addNamedLayer(prefix: String) {
        val cleanPrefix = prefix.trim().ifBlank { "Layer" }.take(16)
        commitMutation(recordUndo = true, historyLabel = "Add $cleanPrefix Layer") { p ->
            val count = p.layers.count { it.name.startsWith(cleanPrefix, ignoreCase = true) }
            val name = if (count == 0) cleanPrefix else "$cleanPrefix ${count + 1}"
            val newLayer = LayerData(name = name, frames = List(p.frameCount) { FrameData() })
            p.copy(layers = p.layers + newLayer)
        }
        _uiState.update { it.copy(activeLayerIndex = ((it.project?.layers?.size ?: 1) - 1).coerceAtLeast(0)) }
        showStatus("Added $cleanPrefix layer")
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

    fun renameLayer(index: Int, newName: String) {
        val cleaned = newName.trim().take(32)
        if (cleaned.isEmpty()) return
        commitMutation(recordUndo = true, historyLabel = "Rename Layer") { p ->
            val updated = p.layers.toMutableList()
            val layer = updated.getOrNull(index) ?: return@commitMutation p
            updated[index] = layer.copy(name = cleaned)
            p.copy(layers = updated)
        }
        showStatus("Renamed layer to \"$cleaned\"")
    }

    fun toggleViewDrawingsLayer(index: Int) {
        val p = _uiState.value.project ?: return
        val layer = p.layers.getOrNull(index) ?: return
        val cur = _uiState.value.viewDrawingsLayerIndex
        if (cur == index) {
            _uiState.update { it.copy(viewDrawingsLayerIndex = null) }
            showStatus("Showing all layers")
        } else {
            _uiState.update {
                it.copy(
                    viewDrawingsLayerIndex = index,
                    activeLayerIndex = index,
                )
            }
            showStatus("Viewing \"${layer.name}\" (other layers onioned)")
        }
    }

    fun clearViewDrawingsMode() {
        if (_uiState.value.viewDrawingsLayerIndex != null) {
            _uiState.update { it.copy(viewDrawingsLayerIndex = null) }
            showStatus("Showing all layers")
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
        val nextLayer = _uiState.value.activeLayerIndex
            .coerceIn(0, ((_uiState.value.project?.layers?.size ?: 1) - 1).coerceAtLeast(0))
        val prevSolo = _uiState.value.viewDrawingsLayerIndex
        val nextSolo = when {
            prevSolo == null -> null
            prevSolo == index -> null
            prevSolo > index -> prevSolo - 1
            else -> prevSolo
        }
        _uiState.update {
            it.copy(
                activeLayerIndex = nextLayer,
                viewDrawingsLayerIndex = nextSolo,
                selectedElementId = null,
                selectedElementIds = emptySet(),
                selectedLassoPolygon = emptyList(),
                selectedTimelineCells = emptySet(),
                showMoveCellsDialog = false,
            )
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
        val prevSolo = _uiState.value.viewDrawingsLayerIndex
        val nextSolo = when {
            prevSolo == null -> null
            prevSolo == index -> target
            index < target && prevSolo in (index + 1)..target -> prevSolo - 1
            target < index && prevSolo in target until index -> prevSolo + 1
            else -> prevSolo
        }
        _uiState.update {
            it.copy(
                activeLayerIndex = target,
                viewDrawingsLayerIndex = nextSolo,
                selectedTimelineCells = emptySet(),
                showMoveCellsDialog = false,
            )
        }
    }

    fun moveLayerTo(fromIndex: Int, toIndex: Int) {
        val p = _uiState.value.project ?: return
        if (fromIndex !in p.layers.indices || toIndex !in p.layers.indices || fromIndex == toIndex) return
        commitMutation(recordUndo = true, historyLabel = "Reorder Layer") { proj ->
            val updated = proj.layers.toMutableList()
            val item = updated.removeAt(fromIndex)
            updated.add(toIndex, item)
            proj.copy(layers = updated)
        }
        val prevSolo = _uiState.value.viewDrawingsLayerIndex
        val nextSolo = when {
            prevSolo == null -> null
            prevSolo == fromIndex -> toIndex
            fromIndex < toIndex && prevSolo in (fromIndex + 1)..toIndex -> prevSolo - 1
            toIndex < fromIndex && prevSolo in toIndex until fromIndex -> prevSolo + 1
            else -> prevSolo
        }
        _uiState.update {
            it.copy(
                activeLayerIndex = toIndex,
                viewDrawingsLayerIndex = nextSolo,
                selectedTimelineCells = emptySet(),
                showMoveCellsDialog = false,
            )
        }
    }

    fun setLayerParent(layerIdx: Int, parentLayerId: String?) {
        val p = _uiState.value.project ?: return
        val child = p.layers.getOrNull(layerIdx) ?: return
        if (SceneSequenceEngine.wouldCreateCycle(p.layers, child.id, parentLayerId)) {
            showStatus("Cannot link: would create a circular rig loop")
            return
        }
        commitMutation(recordUndo = true, historyLabel = "Rig Parent") { proj ->
            val updated = proj.layers.toMutableList()
            val target = updated.getOrNull(layerIdx) ?: return@commitMutation proj
            updated[layerIdx] = target.copy(parentLayerId = parentLayerId?.takeIf { it.isNotBlank() })
            proj.copy(layers = updated)
        }
        val parentName = p.layers.firstOrNull { it.id == parentLayerId }?.name
        showStatus(if (parentName != null) "Parented \"${child.name}\" → \"$parentName\"" else "Unlinked \"${child.name}\"")
    }

    fun moveCurrentFrame(delta: Int) {
        val state = _uiState.value
        val p = state.project ?: return
        val cur = state.currentFrameIndex
        val target = cur + delta
        if (cur !in 0 until p.frameCount || target !in 0 until p.frameCount) return
        val activeLayerName = p.layers.getOrNull(state.activeLayerIndex)?.name ?: "layer"
        stopPlayback()
        commitMutation(recordUndo = true, historyLabel = "Move Frame ($activeLayerName)") { proj ->
            TimelineCellEngine.moveSingleCell(proj, state.activeLayerIndex, cur, state.activeLayerIndex, target)
        }
        _uiState.update { it.copy(currentFrameIndex = target, selectedElementId = null, selectedElementIds = emptySet(), selectedLassoPolygon = emptyList()) }
        showStatus("Moved $activeLayerName F${cur + 1} → F${target + 1}")
    }

    fun toggleTimelineCellSelection(layerIdx: Int, frameIdx: Int) {
        val p = _uiState.value.project ?: return
        if (layerIdx !in p.layers.indices || frameIdx !in 0 until p.frameCount) return
        val ref = TimelineCellRef(layerIdx, frameIdx)
        _uiState.update { st ->
            val next = if (ref in st.selectedTimelineCells) {
                st.selectedTimelineCells - ref
            } else {
                st.selectedTimelineCells + ref
            }
            st.copy(selectedTimelineCells = next)
        }
    }

    fun clearTimelineCellSelection() {
        _uiState.update { it.copy(selectedTimelineCells = emptySet(), showMoveCellsDialog = false) }
    }

    fun setShowMoveCellsDialog(show: Boolean) {
        _uiState.update { it.copy(showMoveCellsDialog = show) }
    }

    fun moveSingleTimelineCell(fromLayer: Int, fromFrame: Int, toLayer: Int, toFrame: Int) {
        val p = _uiState.value.project ?: return
        if (fromLayer == toLayer && fromFrame == toFrame) return
        if (fromLayer !in p.layers.indices || toLayer !in p.layers.indices) return
        if (fromFrame !in 0 until p.frameCount || toFrame < 0) return
        val srcName = p.layers[fromLayer].name
        val dstName = p.layers[toLayer].name
        stopPlayback()
        commitMutation(recordUndo = true, historyLabel = "Drag Frame") { proj ->
            TimelineCellEngine.moveSingleCell(proj, fromLayer, fromFrame, toLayer, toFrame)
        }
        val maxFrame = (_uiState.value.project?.frameCount ?: 1) - 1
        _uiState.update {
            it.copy(
                activeLayerIndex = toLayer.coerceIn(0, (it.project?.layers?.size ?: 1) - 1),
                currentFrameIndex = toFrame.coerceIn(0, maxFrame.coerceAtLeast(0)),
                selectedElementId = null,
            )
        }
        showStatus(
            if (fromLayer == toLayer) "Moved $srcName F${fromFrame + 1} → F${toFrame + 1}"
            else "Moved $srcName F${fromFrame + 1} → $dstName F${toFrame + 1}"
        )
    }

    fun moveOrCopySelectedTimelineCells(
        targetLayer: Int,
        startFrame: Int,
        packContiguously: Boolean,
        copyMode: Boolean,
    ) {
        val state = _uiState.value
        val cells = state.selectedTimelineCells
        val p = state.project ?: return
        if (cells.isEmpty() || targetLayer !in p.layers.indices) return
        val dstName = p.layers[targetLayer].name
        stopPlayback()
        commitMutation(
            recordUndo = true,
            historyLabel = if (copyMode) "Copy Frames" else "Move Frames",
        ) { proj ->
            TimelineCellEngine.moveOrCopySelectedCells(
                project = proj,
                cells = cells,
                targetLayer = targetLayer,
                startFrame = startFrame,
                packContiguously = packContiguously,
                copyMode = copyMode,
            )
        }
        val safeTargetFrame = if (packContiguously) {
            startFrame.coerceIn(0, ((_uiState.value.project?.frameCount ?: 1) - 1).coerceAtLeast(0))
        } else {
            cells.minOf { it.frameIndex }.coerceIn(0, ((_uiState.value.project?.frameCount ?: 1) - 1).coerceAtLeast(0))
        }
        _uiState.update {
            it.copy(
                activeLayerIndex = targetLayer,
                currentFrameIndex = safeTargetFrame,
                selectedTimelineCells = emptySet(),
                showMoveCellsDialog = false,
                selectedElementId = null,
            )
        }
        showStatus("${if (copyMode) "Copied" else "Moved"} ${cells.size} frame${if (cells.size == 1) "" else "s"} → $dstName")
    }

    fun deleteSelectedTimelineCells() {
        val state = _uiState.value
        val cells = state.selectedTimelineCells
        if (cells.isEmpty()) return
        stopPlayback()
        commitMutation(recordUndo = true, historyLabel = "Clear Selected Frames") { proj ->
            TimelineCellEngine.clearSelectedCells(proj, cells)
        }
        _uiState.update {
            it.copy(
                selectedTimelineCells = emptySet(),
                showMoveCellsDialog = false,
                selectedElementId = null,
            )
        }
        showStatus("Cleared ${cells.size} selected frame${if (cells.size == 1) "" else "s"}")
    }

    fun setHoldForLoopRange(hold: Int) {
        val clamped = hold.coerceIn(1, 6)
        commitMutation(recordUndo = true, historyLabel = "Batch Hold") { p ->
            val rStart = p.effectiveLoopStart
            val rEnd = p.effectiveLoopEnd
            val updatedLayers = p.layers.map { layer ->
                val frames = ensureFrameListSize(layer.frames, p.frameCount)
                for (i in rStart..rEnd) {
                    if (i in frames.indices) frames[i] = frames[i].copy(holdCount = clamped)
                }
                layer.copy(frames = frames)
            }
            p.copy(layers = updatedLayers)
        }
        showStatus("Set hold ${clamped}× for active range")
    }

    fun deleteFramesInLoopRange() {
        val p = _uiState.value.project ?: return
        val rStart = p.effectiveLoopStart
        val rEnd = p.effectiveLoopEnd
        val countToRemove = (rEnd - rStart + 1)
        if (p.frameCount - countToRemove < 1) {
            showStatus("Keep at least 1 frame in the scene")
            return
        }
        stopPlayback()
        commitMutation(recordUndo = true, historyLabel = "Delete Range") { proj ->
            val updatedLayers = proj.layers.map { layer ->
                val frames = ensureFrameListSize(layer.frames, proj.frameCount)
                val kept = frames.filterIndexed { idx, _ -> idx !in rStart..rEnd }
                layer.copy(frames = kept)
            }
            val newCount = (proj.frameCount - countToRemove).coerceAtLeast(1)
            val keptMarkers = proj.sceneMarkers
                .filterNot { it.frameIndex in rStart..rEnd }
                .map { if (it.frameIndex > rEnd) it.copy(frameIndex = it.frameIndex - countToRemove) else it }
            val keptCam = proj.cameraKeyframes
                .filterNot { it.frameIndex in rStart..rEnd }
                .map { if (it.frameIndex > rEnd) it.copy(frameIndex = it.frameIndex - countToRemove) else it }
            proj.copy(
                frameCount = newCount,
                layers = updatedLayers,
                sceneMarkers = keptMarkers,
                cameraKeyframes = keptCam,
                loopInFrame = null,
                loopOutFrame = null,
            )
        }
        _uiState.update {
            val nextMax = ((it.project?.frameCount ?: 1) - 1).coerceAtLeast(0)
            it.copy(currentFrameIndex = rStart.coerceIn(0, nextMax), selectedElementId = null)
        }
        showStatus("Removed frames F${rStart + 1}–F${rEnd + 1}")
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
        val prevSolo = _uiState.value.viewDrawingsLayerIndex
        val insertIdx = (index + 1).coerceAtMost((_uiState.value.project?.layers?.size ?: 1) - 1)
        val nextSolo = when {
            prevSolo == null -> null
            prevSolo > index -> prevSolo + 1
            else -> prevSolo
        }
        _uiState.update { it.copy(activeLayerIndex = insertIdx, viewDrawingsLayerIndex = nextSolo) }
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
        _uiState.update { it.copy(activeLayerIndex = index - 1, selectedElementId = null, selectedElementIds = emptySet(), selectedLassoPolygon = emptyList()) }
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
            commitMutation(recordUndo = true, historyLabel = "Add Image Layer") { p ->
                val bgLayer = LayerData(
                    name = "Photo BG",
                    frames = List(p.frameCount) { FrameData() },
                    staticImagePath = savedPath,
                )
                p.copy(layers = listOf(bgLayer) + p.layers)
            }
            _uiState.update { it.copy(activeLayerIndex = 0) }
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

    fun toggleRuler() {
        val current = _uiState.value.project ?: return
        val turningOn = current.guideConfig.mode != GuideMode.RULER
        commitMutation(recordUndo = false) { p ->
            p.copy(
                guideConfig = if (turningOn) {
                    p.guideConfig.copy(mode = GuideMode.RULER, snapEnabled = true)
                } else {
                    p.guideConfig.copy(mode = GuideMode.OFF)
                }
            )
        }
        if (turningOn) {
            val active = _uiState.value.activeTool
            if (active != DrawingTool.DRAW && active != DrawingTool.ERASER && active != DrawingTool.SHAPES) {
                _uiState.update { it.copy(activeTool = DrawingTool.DRAW, inspectorExpanded = true) }
            }
            showStatus("Ruler ON — draw along the guide")
        } else {
            showStatus("Ruler OFF")
        }
    }

    fun selectBlurBrush() {
        setBrushStyle(BrushStyle.BLUR_BRUSH)
        _uiState.update { it.copy(activeTool = DrawingTool.DRAW) }
        showStatus("Blur Brush selected")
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

    fun toggleLinkTrimAllLayers() {
        val next = !_uiState.value.linkTrimAllLayers
        _uiState.update { it.copy(linkTrimAllLayers = next) }
        showStatus(
            if (next) "Trim linked to ALL layers"
            else "Trim isolated to active layer only",
        )
    }

    fun setTrimRange(startFrame: Int, endFrame: Int) {
        val stateNow = _uiState.value
        val current = stateNow.project ?: return
        val last = (current.frameCount - 1).coerceAtLeast(0)
        val safeStart = startFrame.coerceIn(0, last)
        val safeEnd = endFrame.coerceIn(safeStart, last)
        val isFullRange = safeStart == 0 && safeEnd == last
        val linkAll = stateNow.linkTrimAllLayers
        val activeIdx = stateNow.activeLayerIndex.coerceIn(0, (current.layers.size - 1).coerceAtLeast(0))

        if (linkAll) {
            commitMutation(recordUndo = true, historyLabel = "Trim All Layers") { p ->
                p.copy(
                    loopInFrame = if (isFullRange) null else safeStart,
                    loopOutFrame = if (isFullRange) null else safeEnd,
                )
            }
            val clampedFrame = stateNow.currentFrameIndex.coerceIn(safeStart, safeEnd)
            if (clampedFrame != stateNow.currentFrameIndex) {
                _uiState.update { it.copy(currentFrameIndex = clampedFrame) }
            }
        } else {
            commitMutation(recordUndo = true, historyLabel = "Trim Layer") { p ->
                val updatedLayers = p.layers.toMutableList()
                val layer = updatedLayers.getOrNull(activeIdx) ?: return@commitMutation p
                updatedLayers[activeIdx] = layer.copy(
                    trimStartFrame = if (isFullRange) null else safeStart,
                    trimEndFrame = if (isFullRange) null else safeEnd,
                )
                p.copy(layers = updatedLayers)
            }
        }

        val updated = _uiState.value.project ?: current
        val expandedFrames = (safeStart..safeEnd).sumOf { updated.effectiveHoldForFrame(it).coerceAtLeast(1) }
        val durSec = expandedFrames.toFloat() / updated.fps.coerceAtLeast(1).toFloat()
        val durLabel = String.format(java.util.Locale.US, "%.2fs", durSec)
        val scopeName = if (linkAll) "All layers" else (updated.layers.getOrNull(activeIdx)?.name ?: "Layer")
        showStatus(
            if (isFullRange) "$scopeName full clip (F1–F${last + 1} · $durLabel)"
            else "$scopeName trimmed F${safeStart + 1}–F${safeEnd + 1} ($durLabel)",
        )
    }

    fun clearActiveTrim() {
        val stateNow = _uiState.value
        val current = stateNow.project ?: return
        if (stateNow.linkTrimAllLayers) {
            clearLoopRange()
            return
        }
        val activeIdx = stateNow.activeLayerIndex.coerceIn(0, (current.layers.size - 1).coerceAtLeast(0))
        commitMutation(recordUndo = true, historyLabel = "Reset Layer Trim") { p ->
            val updatedLayers = p.layers.toMutableList()
            val layer = updatedLayers.getOrNull(activeIdx) ?: return@commitMutation p
            updatedLayers[activeIdx] = layer.copy(trimStartFrame = null, trimEndFrame = null)
            p.copy(layers = updatedLayers)
        }
        showStatus("Reset trim for active layer")
    }

    fun splitClipAtPlayhead() {
        val stateNow = _uiState.value
        val current = stateNow.project ?: return
        val splitIdx = stateNow.currentFrameIndex.coerceIn(0, (current.frameCount - 1).coerceAtLeast(0))
        val activeIdx = stateNow.activeLayerIndex.coerceIn(0, (current.layers.size - 1).coerceAtLeast(0))
        val activeLayer = current.layers.getOrNull(activeIdx) ?: return
        val tStart = if (stateNow.linkTrimAllLayers) current.effectiveLoopStart else activeLayer.effectiveTrimStart(current.frameCount)
        val tEnd = if (stateNow.linkTrimAllLayers) current.effectiveLoopEnd else activeLayer.effectiveTrimEnd(current.frameCount)

        if (splitIdx <= tStart || splitIdx > tEnd) {
            showStatus("Move playhead inside the clip (F${tStart + 2}–F${tEnd + 1}) to split")
            return
        }

        stopPlayback()
        commitMutation(recordUndo = true, historyLabel = "Split Clip") { p ->
            val updatedLayers = p.layers.toMutableList()
            if (stateNow.linkTrimAllLayers) {
                val result = mutableListOf<LayerData>()
                updatedLayers.forEach { layer ->
                    val frames = ensureFrameListSize(layer.frames, p.frameCount)
                    val lStart = layer.effectiveTrimStart(p.frameCount)
                    val lEnd = layer.effectiveTrimEnd(p.frameCount)
                    if (splitIdx in (lStart + 1)..lEnd) {
                        val firstHalf = layer.copy(
                            frames = frames,
                            trimStartFrame = lStart.takeIf { it > 0 },
                            trimEndFrame = (splitIdx - 1),
                        )
                        val secondHalf = layer.copy(
                            id = java.util.UUID.randomUUID().toString(),
                            name = "${layer.name} 2".take(24),
                            frames = frames.map { it.copy(id = java.util.UUID.randomUUID().toString()) },
                            trimStartFrame = splitIdx,
                            trimEndFrame = lEnd.takeIf { it < p.frameCount - 1 },
                        )
                        result.add(firstHalf)
                        result.add(secondHalf)
                    } else {
                        result.add(layer)
                    }
                }
                p.copy(layers = result)
            } else {
                val frames = ensureFrameListSize(activeLayer.frames, p.frameCount)
                val firstHalf = activeLayer.copy(
                    frames = frames,
                    trimStartFrame = tStart.takeIf { it > 0 },
                    trimEndFrame = splitIdx - 1,
                )
                val secondHalf = activeLayer.copy(
                    id = java.util.UUID.randomUUID().toString(),
                    name = "${activeLayer.name} 2".take(24),
                    frames = frames.map { it.copy(id = java.util.UUID.randomUUID().toString()) },
                    trimStartFrame = splitIdx,
                    trimEndFrame = tEnd.takeIf { it < p.frameCount - 1 },
                )
                updatedLayers[activeIdx] = firstHalf
                updatedLayers.add(activeIdx + 1, secondHalf)
                p.copy(layers = updatedLayers)
            }
        }
        val nextActive = if (stateNow.linkTrimAllLayers) {
            (_uiState.value.project?.layers?.lastIndex ?: activeIdx)
        } else {
            (activeIdx + 1).coerceAtMost((_uiState.value.project?.layers?.lastIndex ?: activeIdx))
        }
        _uiState.update { it.copy(activeLayerIndex = nextActive) }
        showStatus("Split at F${splitIdx + 1}")
    }

    fun applyTrimRange() {
        val stateNow = _uiState.value
        val current = stateNow.project ?: return
        val activeIdx = stateNow.activeLayerIndex.coerceIn(0, (current.layers.size - 1).coerceAtLeast(0))

        if (stateNow.linkTrimAllLayers) {
            val rStart = current.effectiveLoopStart
            val rEnd = current.effectiveLoopEnd
            if (!current.hasLoopRange && rStart == 0 && rEnd == current.frameCount - 1) {
                showStatus("Drag trim handles to pick a range first")
                return
            }
            stopPlayback()
            commitMutation(recordUndo = true, historyLabel = "Apply Trim (All)") { proj ->
                val newCount = (rEnd - rStart + 1).coerceAtLeast(1)
                val croppedLayers = proj.layers.map { layer ->
                    val padded = ensureFrameListSize(layer.frames, proj.frameCount)
                    val croppedFrames = padded.subList(rStart, (rEnd + 1).coerceAtMost(padded.size)).toList()
                    val shiftedStart = layer.trimStartFrame?.let { (it - rStart).coerceIn(0, newCount - 1) }?.takeIf { it > 0 }
                    val shiftedEnd = layer.trimEndFrame?.let { (it - rStart).coerceIn(0, newCount - 1) }?.takeIf { it < newCount - 1 }
                    layer.copy(frames = croppedFrames, trimStartFrame = shiftedStart, trimEndFrame = shiftedEnd)
                }
                val keptMarkers = proj.sceneMarkers
                    .filter { it.frameIndex in rStart..rEnd }
                    .map { it.copy(frameIndex = it.frameIndex - rStart) }
                val keptCam = proj.cameraKeyframes
                    .filter { it.frameIndex in rStart..rEnd }
                    .map { it.copy(frameIndex = it.frameIndex - rStart) }
                val keptSfx = proj.sfxClips
                    .filter { it.frameIndex in rStart..rEnd }
                    .map { it.copy(frameIndex = it.frameIndex - rStart) }
                proj.copy(
                    frameCount = newCount,
                    layers = croppedLayers,
                    sceneMarkers = keptMarkers,
                    cameraKeyframes = keptCam,
                    sfxClips = keptSfx,
                    loopInFrame = null,
                    loopOutFrame = null,
                )
            }
            _uiState.update { it.copy(currentFrameIndex = 0, selectedElementId = null, selectedElementIds = emptySet(), selectedLassoPolygon = emptyList()) }
            showStatus("Cropped all layers to F${rStart + 1}–F${rEnd + 1}")
        } else {
            val layer = current.layers.getOrNull(activeIdx) ?: return
            if (!layer.hasTrimRange) {
                showStatus("Drag trim handles on ${layer.name} first")
                return
            }
            val tStart = layer.effectiveTrimStart(current.frameCount)
            val tEnd = layer.effectiveTrimEnd(current.frameCount)
            stopPlayback()
            commitMutation(recordUndo = true, historyLabel = "Apply Layer Trim") { proj ->
                val updatedLayers = proj.layers.toMutableList()
                val target = updatedLayers.getOrNull(activeIdx) ?: return@commitMutation proj
                val padded = ensureFrameListSize(target.frames, proj.frameCount).mapIndexed { idx, frame ->
                    if (idx in tStart..tEnd) frame else FrameData()
                }
                updatedLayers[activeIdx] = target.copy(
                    frames = padded,
                    trimStartFrame = null,
                    trimEndFrame = null,
                )
                proj.copy(layers = updatedLayers)
            }
            showStatus("Applied trim to ${layer.name} (other layers unchanged)")
        }
    }

    // --- Scene Management (Multi-Scene Film Sequence) ---
    fun setShowSceneManagerDialog(show: Boolean) {
        _uiState.update { it.copy(showSceneManagerDialog = show) }
    }

    fun setShowKeyframeDialog(show: Boolean) {
        _uiState.update { it.copy(showKeyframeDialog = show) }
    }

    fun switchScene(index: Int) {
        val current = _uiState.value.project ?: return
        val scenes = current.normalizedScenes()
        val safeIdx = index.coerceIn(0, scenes.lastIndex)
        if (safeIdx == current.activeSceneIndex.coerceIn(0, scenes.lastIndex) && current.scenes.isNotEmpty()) return
        stopPlayback()
        commitMutation(recordUndo = false) { p -> p.switchToScene(safeIdx) }
        val updated = _uiState.value.project ?: return
        audioPlayer.prepare(updated.audioTrack)
        voiceoverPlayer.prepare(updated.voiceoverTrack)
        val topLayer = (updated.layers.size - 1).coerceAtLeast(0)
        _uiState.update {
            it.copy(
                currentFrameIndex = 0,
                activeLayerIndex = topLayer,
                viewDrawingsLayerIndex = null,
                selectedElementId = null,
                selectedElementIds = emptySet(),
                selectedLassoPolygon = emptyList(),
                selectedTimelineCells = emptySet(),
                showMoveCellsDialog = false,
            )
        }
        showStatus("Switched to \"${updated.activeSceneName}\"")
    }

    fun addScene(
        name: String,
        frameCount: Int = 8,
        fps: Int = _uiState.value.project?.fps ?: 12,
        bgColorArgb: Long = _uiState.value.project?.backgroundColorArgb ?: 0xFFFFFFFFL,
        copyBackgroundLayers: Boolean = false,
    ) {
        stopPlayback()
        commitMutation(recordUndo = true, historyLabel = "Add Scene") { p ->
            p.addScene(
                name = name,
                newFrameCount = frameCount,
                newFps = fps,
                newBackgroundColorArgb = bgColorArgb,
                copyBackgroundLayers = copyBackgroundLayers,
            )
        }
        val updated = _uiState.value.project ?: return
        audioPlayer.prepare(updated.audioTrack)
        voiceoverPlayer.prepare(updated.voiceoverTrack)
        val topLayer = (updated.layers.size - 1).coerceAtLeast(0)
        _uiState.update {
            it.copy(
                currentFrameIndex = 0,
                activeLayerIndex = topLayer,
                selectedElementId = null,
                selectedElementIds = emptySet(),
                selectedLassoPolygon = emptyList(),
                selectedTimelineCells = emptySet(),
                showMoveCellsDialog = false,
            )
        }
        showStatus("Created \"${updated.activeSceneName}\" (${updated.frameCount} frames)")
    }

    fun duplicateScene(index: Int) {
        stopPlayback()
        commitMutation(recordUndo = true, historyLabel = "Duplicate Scene") { p ->
            p.duplicateScene(index)
        }
        val updated = _uiState.value.project ?: return
        audioPlayer.prepare(updated.audioTrack)
        voiceoverPlayer.prepare(updated.voiceoverTrack)
        _uiState.update {
            it.copy(
                currentFrameIndex = 0,
                activeLayerIndex = (updated.layers.size - 1).coerceAtLeast(0),
                selectedElementId = null,
                selectedElementIds = emptySet(),
                selectedLassoPolygon = emptyList(),
                selectedTimelineCells = emptySet(),
                showMoveCellsDialog = false,
            )
        }
        showStatus("Duplicated into \"${updated.activeSceneName}\"")
    }

    fun renameScene(index: Int, newName: String) {
        val trimmed = newName.trim().take(28)
        if (trimmed.isEmpty()) return
        commitMutation(recordUndo = true, historyLabel = "Rename Scene") { p ->
            p.renameScene(index, trimmed)
        }
        showStatus("Renamed scene to \"$trimmed\"")
    }

    fun updateSceneBackground(index: Int, bgColorArgb: Long) {
        commitMutation(recordUndo = true, historyLabel = "Scene BG Color") { p ->
            p.updateSceneBackground(index, bgColorArgb)
        }
    }

    fun moveScene(fromIndex: Int, toIndex: Int) {
        commitMutation(recordUndo = true, historyLabel = "Reorder Scenes") { p ->
            p.moveScene(fromIndex, toIndex)
        }
    }

    fun deleteScene(index: Int) {
        val current = _uiState.value.project ?: return
        if (current.totalSceneCount <= 1) {
            showStatus("At least one scene is required")
            return
        }
        stopPlayback()
        val deletedName = current.normalizedScenes().getOrNull(index)?.name ?: "Scene"
        commitMutation(recordUndo = true, historyLabel = "Delete Scene") { p ->
            p.deleteScene(index)
        }
        val updated = _uiState.value.project ?: return
        audioPlayer.prepare(updated.audioTrack)
        voiceoverPlayer.prepare(updated.voiceoverTrack)
        _uiState.update {
            it.copy(
                currentFrameIndex = 0,
                activeLayerIndex = (updated.layers.size - 1).coerceAtLeast(0),
                selectedElementId = null,
                selectedElementIds = emptySet(),
                selectedLassoPolygon = emptyList(),
                selectedTimelineCells = emptySet(),
                showMoveCellsDialog = false,
            )
        }
        showStatus("Deleted \"$deletedName\"")
    }

    fun updateSceneTransition(index: Int, transition: SceneTransition, durationFrames: Int) {
        commitMutation(recordUndo = true, historyLabel = "Scene Transition") { p ->
            p.updateSceneTransition(index, transition, durationFrames)
        }
        showStatus("Transition: ${transition.label} (${durationFrames.coerceIn(2, 12)}f)")
    }

    fun updateSceneAudioMix(index: Int, fadeInMs: Long, fadeOutMs: Long, sfxMasterVolume: Float) {
        commitMutation(recordUndo = false) { p ->
            p.updateSceneAudioMix(index, fadeInMs, fadeOutMs, sfxMasterVolume)
        }
    }

    // --- Explicit Pose & Property Keyframe Actions ---
    fun saveKeyframeOnCurrentFrame(
        offsetX: Float,
        offsetY: Float,
        scaleX: Float,
        scaleY: Float,
        rotationDeg: Float,
        cameraZoom: Float,
        label: String,
        easing: KeyframeEasing = KeyframeEasing.SMOOTH,
    ) {
        val state = _uiState.value
        val frameIdx = state.currentFrameIndex
        val layerIdx = state.activeLayerIndex
        commitMutation(recordUndo = true, historyLabel = "Set Keyframe") { p ->
            val layers = p.layers.toMutableList()
            val layer = layers.getOrNull(layerIdx) ?: return@commitMutation p
            val frames = ensureFrameListSize(layer.frames, p.frameCount)
            val safeF = frameIdx.coerceIn(0, (frames.size - 1).coerceAtLeast(0))
            val prevFrame = frames[safeF]
            frames[safeF] = prevFrame.copy(
                tag = FrameTag.KEY,
                label = label.trim().take(24),
                keyframeEasing = easing,
                transform = prevFrame.transform.copy(
                    offsetX = offsetX.coerceIn(-0.9f, 0.9f),
                    offsetY = offsetY.coerceIn(-0.9f, 0.9f),
                    scaleX = scaleX.coerceIn(0.4f, 2.0f),
                    scaleY = scaleY.coerceIn(0.4f, 2.0f),
                    rotationDeg = rotationDeg.coerceIn(-180f, 180f),
                ),
            )
            layers[layerIdx] = layer.copy(frames = frames)

            val existingCam = p.cameraKeyframes.firstOrNull { it.frameIndex == safeF }
            val nextCamera = if (kotlin.math.abs(cameraZoom - 1f) > 0.02f || existingCam != null) {
                val base = existingCam ?: CameraKeyframe(frameIndex = safeF)
                val updatedCam = base.copy(zoom = cameraZoom.coerceIn(1f, 3f))
                (p.cameraKeyframes.filterNot { it.frameIndex == safeF } + updatedCam).sortedBy { it.frameIndex }
            } else {
                p.cameraKeyframes
            }
            p.copy(layers = layers, cameraKeyframes = nextCamera)
        }
        showStatus("Keyframe set on F${frameIdx + 1} (${easing.label})")
    }

    fun setCurrentFrameEasing(easing: KeyframeEasing) {
        val state = _uiState.value
        val frameIdx = state.currentFrameIndex
        val layerIdx = state.activeLayerIndex
        commitMutation(recordUndo = true, historyLabel = "Keyframe Easing") { p ->
            val layers = p.layers.toMutableList()
            val layer = layers.getOrNull(layerIdx) ?: return@commitMutation p
            val frames = ensureFrameListSize(layer.frames, p.frameCount)
            val safeF = frameIdx.coerceIn(0, (frames.size - 1).coerceAtLeast(0))
            frames[safeF] = frames[safeF].copy(keyframeEasing = easing)
            layers[layerIdx] = layer.copy(frames = frames)
            p.copy(layers = layers)
        }
        showStatus("Easing: ${easing.label}")
    }

    fun bakeKeyframeInterpolation(easing: KeyframeEasing = KeyframeEasing.SMOOTH) {
        val state = _uiState.value
        val layerIdx = state.activeLayerIndex
        var interpolatedCount = 0
        commitMutation(recordUndo = true, historyLabel = "Interpolate Keys") { p ->
            val layers = p.layers.toMutableList()
            val layer = layers.getOrNull(layerIdx) ?: return@commitMutation p
            val frames = ensureFrameListSize(layer.frames, p.frameCount)
            val (baked, count) = SceneSequenceEngine.interpolateBetweenKeyframes(frames, easing)
            interpolatedCount = count
            if (count == 0) return@commitMutation p
            layers[layerIdx] = layer.copy(frames = baked)
            p.copy(layers = layers)
        }
        if (interpolatedCount > 0) {
            showStatus("Auto-interpolated $interpolatedCount frame(s) (${easing.label})")
        } else {
            showStatus("Add at least 2 Keyframes (with a gap) to interpolate")
        }
    }

    fun removeKeyframeOnCurrentFrame() {
        val state = _uiState.value
        val frameIdx = state.currentFrameIndex
        val layerIdx = state.activeLayerIndex
        commitMutation(recordUndo = true, historyLabel = "Clear Keyframe") { p ->
            val layers = p.layers.toMutableList()
            val layer = layers.getOrNull(layerIdx) ?: return@commitMutation p
            val frames = ensureFrameListSize(layer.frames, p.frameCount)
            val safeF = frameIdx.coerceIn(0, (frames.size - 1).coerceAtLeast(0))
            val prevFrame = frames[safeF]
            frames[safeF] = prevFrame.copy(
                tag = FrameTag.NONE,
                label = "",
                transform = LayerTransform(),
            )
            layers[layerIdx] = layer.copy(frames = frames)
            val nextCam = p.cameraKeyframes.filterNot { it.frameIndex == safeF }
            p.copy(layers = layers, cameraKeyframes = nextCam)
        }
        showStatus("Cleared keyframe on F${frameIdx + 1}")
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

    // Wave 5: Layer Effects & Color Grading (syncs with FX keyframe when active on current frame)
    fun updateLayerEffects(index: Int, transform: (LayerEffectConfig) -> LayerEffectConfig) {
        val frameIdx = _uiState.value.currentFrameIndex
        commitMutation(recordUndo = false) { p ->
            val updated = p.layers.toMutableList()
            val layer = updated.getOrNull(index) ?: return@commitMutation p
            val baseFx = if (layer.effectKeyframes.isNotEmpty()) {
                CreativeEffectsEngine.resolveLayerEffectsAtFrame(layer, frameIdx)
            } else {
                layer.effects
            }
            val nextFx = transform(baseFx)
            val nextKeys = if (layer.effectKeyframes.any { it.frameIndex == frameIdx }) {
                val existingEasing = layer.effectKeyframes.first { it.frameIndex == frameIdx }.easing
                CreativeEffectsEngine.upsertFxKeyframe(layer.effectKeyframes, frameIdx, nextFx, existingEasing)
            } else if (layer.effectKeyframes.isNotEmpty()) {
                CreativeEffectsEngine.upsertFxKeyframe(layer.effectKeyframes, frameIdx, nextFx)
            } else {
                layer.effectKeyframes
            }
            updated[index] = layer.copy(effects = nextFx, effectKeyframes = nextKeys)
            p.copy(layers = updated)
        }
    }

    fun resetLayerEffects(index: Int) {
        val frameIdx = _uiState.value.currentFrameIndex
        commitMutation(recordUndo = true, historyLabel = "Reset FX") { p ->
            val updated = p.layers.toMutableList()
            val layer = updated.getOrNull(index) ?: return@commitMutation p
            val nextKeys = if (layer.effectKeyframes.any { it.frameIndex == frameIdx }) {
                CreativeEffectsEngine.upsertFxKeyframe(layer.effectKeyframes, frameIdx, LayerEffectConfig())
            } else {
                layer.effectKeyframes
            }
            updated[index] = layer.copy(effects = LayerEffectConfig(), effectKeyframes = nextKeys)
            p.copy(layers = updated)
        }
        showStatus("Reset layer FX")
    }

    fun copyLayerEffects(index: Int) {
        val state = _uiState.value
        val layer = state.project?.layers?.getOrNull(index) ?: return
        val activeFx = CreativeEffectsEngine.resolveLayerEffectsAtFrame(layer, state.currentFrameIndex)
        copiedLayerFx = activeFx
        _uiState.update { it.copy(copiedLayerEffects = activeFx) }
        showStatus("Copied FX from \"${layer.name}\"")
    }

    fun pasteLayerEffects(index: Int) {
        val copied = copiedLayerFx ?: _uiState.value.copiedLayerEffects ?: run {
            showStatus("Copy FX from a layer first")
            return
        }
        updateLayerEffects(index) { copied }
        showStatus("Pasted FX style")
    }

    fun applyLayerEffectsToAll(sourceIndex: Int) {
        val state = _uiState.value
        val srcLayer = state.project?.layers?.getOrNull(sourceIndex) ?: return
        val fx = CreativeEffectsEngine.resolveLayerEffectsAtFrame(srcLayer, state.currentFrameIndex)
        commitMutation(recordUndo = true, historyLabel = "Apply FX to All") { p ->
            p.copy(layers = p.layers.map { it.copy(effects = fx) })
        }
        showStatus("Applied FX to all ${state.project.layers.size} layers")
    }

    fun saveFxPreset(name: String, fx: LayerEffectConfig) {
        val clean = name.trim().take(28)
        if (clean.isEmpty()) return
        val current = _uiState.value.savedFxPresets
        val preset = SavedFxPreset(name = clean, effects = fx)
        val updated = (listOf(preset) + current.filterNot { it.name.equals(clean, ignoreCase = true) }).take(50)
        fxPrefs.saveFxPresets(updated)
        _uiState.update { it.copy(savedFxPresets = updated) }
        showStatus("Saved FX preset \"$clean\"")
    }

    fun saveFxLookToAssets(name: String, fx: LayerEffectConfig, defaultTagName: String? = null) {
        val clean = name.trim().take(28)
        if (clean.isEmpty()) return
        val current = _uiState.value.savedFxPresets
        val preset = SavedFxPreset(
            name = clean,
            effects = fx,
            defaultTagName = defaultTagName?.trim()?.take(24)?.ifBlank { null },
            savedToAssets = true,
        )
        val updated = (listOf(preset) + current.filterNot { it.name.equals(clean, ignoreCase = true) }).take(50)
        fxPrefs.saveFxPresets(updated)
        _uiState.update { it.copy(savedFxPresets = updated) }
        showStatus("Saved FX Look \"$clean\" to Assets")
    }

    fun applyFxLookFromAssets(preset: SavedFxPreset) {
        val state = _uiState.value
        val project = state.project ?: return
        val layerIdx = state.activeLayerIndex
        val frameIdx = state.currentFrameIndex
        val layer = project.layers.getOrNull(layerIdx) ?: return

        // If user has a tagged selection or active brush tag matching the look's tag, apply non-destructively to that tag!
        val frame = layer.frames.getOrNull(frameIdx) ?: FrameData()
        val targetTagId = com.example.engine.FxIsolationEngine.detectCommonTrackerTagId(frame, state.selectedElementIds)
            ?: state.activeBrushTagId?.takeIf { tid -> frame.elements.any { it.trackerTagId == tid } }
        if (targetTagId != null) {
            val tagName = project.trackerTags.firstOrNull { it.id == targetTagId }?.name ?: "Tag"
            commitMutation(recordUndo = true, historyLabel = "Apply FX Look") { p ->
                val updatedLayers = p.layers.toMutableList()
                val cur = updatedLayers.getOrNull(layerIdx) ?: return@commitMutation p
                val nextRules = com.example.engine.FxIsolationEngine.upsertTagEffectRules(
                    cur.tagEffectRules,
                    targetTagId,
                    listOf(frameIdx),
                    preset.effects,
                )
                updatedLayers[layerIdx] = cur.copy(tagEffectRules = nextRules)
                p.copy(layers = updatedLayers)
            }
            showStatus("Applied \"${preset.name}\" to tag $tagName")
        } else {
            applyFxPresetToLayer(layerIdx, preset)
        }
    }

    // ---- Tag Tracker (delegated to EditorViewModelTagOps.kt) ----
    fun setActiveBrushTag(tagId: String?) = setActiveBrushTagImpl(tagId)
    fun generateUniqueTrackerTagName(prefix: String = "Tag"): String = generateUniqueTrackerTagNameImpl(prefix)
    fun createTrackerTag(name: String, badgeColorArgb: Long? = null): String? = createTrackerTagImpl(name, badgeColorArgb)
    fun renameTrackerTag(tagId: String, newName: String): Boolean = renameTrackerTagImpl(tagId, newName)
    fun updateTrackerTagColor(tagId: String, badgeColorArgb: Long) = updateTrackerTagColorImpl(tagId, badgeColorArgb)
    fun assignFrameElementTag(layerIndex: Int, frameIndex: Int, elementId: String, tagId: String?) = assignFrameElementTagImpl(layerIndex, frameIndex, elementId, tagId)
    fun assignTagToUsage(entry: com.example.engine.TagUsageEntry, newTagId: String?) = assignTagToUsageImpl(entry, newTagId)
    fun jumpToTagUsage(entry: com.example.engine.TagUsageEntry) = jumpToTagUsageImpl(entry)
    fun deleteTrackerTag(tagId: String) = deleteTrackerTagImpl(tagId)
    fun selectElementsByTrackerTag(tagId: String) = selectElementsByTrackerTagImpl(tagId)
    fun assignLayerTrackerTag(layerIndex: Int, tagId: String?) = assignLayerTrackerTagImpl(layerIndex, tagId)
    fun assignAudioTrackerTag(tagId: String?) = assignAudioTrackerTagImpl(tagId)
    fun assignVoiceoverTrackerTag(tagId: String?) = assignVoiceoverTrackerTagImpl(tagId)
    fun assignReferenceTrackerTag(tagId: String?) = assignReferenceTrackerTagImpl(tagId)
    fun toggleTrackerTagSkipOnExport(tagId: String) = toggleTrackerTagSkipOnExportImpl(tagId)
    fun recolorAllByTrackerTag(tagId: String, colorArgb: Long) = recolorAllByTrackerTagImpl(tagId, colorArgb)
    fun setHiddenAllByTrackerTag(tagId: String, hidden: Boolean) = setHiddenAllByTrackerTagImpl(tagId, hidden)
    fun setMutedAllByTrackerTag(tagId: String, muted: Boolean) = setMutedAllByTrackerTagImpl(tagId, muted)
    fun prepareSelectionForTagFxStudio(tagId: String): Boolean = prepareSelectionForTagFxStudioImpl(tagId)

    fun deleteFxPreset(presetId: String) {
        val updated = _uiState.value.savedFxPresets.filterNot { it.id == presetId }
        fxPrefs.saveFxPresets(updated)
        _uiState.update { it.copy(savedFxPresets = updated) }
        showStatus("Removed FX preset")
    }

    fun applyFxPresetToLayer(index: Int, preset: SavedFxPreset) {
        updateLayerEffects(index) { preset.effects }
        showStatus("Applied \"${preset.name}\"")
    }

    fun setLayerFxKeyframe(
        index: Int,
        frameIndex: Int,
        fx: LayerEffectConfig,
        easing: KeyframeEasing = KeyframeEasing.SMOOTH,
    ) {
        commitMutation(recordUndo = true, historyLabel = "FX Keyframe") { p ->
            val updated = p.layers.toMutableList()
            val layer = updated.getOrNull(index) ?: return@commitMutation p
            val nextKeys = CreativeEffectsEngine.upsertFxKeyframe(layer.effectKeyframes, frameIndex, fx, easing)
            updated[index] = layer.copy(effects = fx, effectKeyframes = nextKeys)
            p.copy(layers = updated)
        }
        showStatus("Keyed FX at F${frameIndex + 1}")
    }

    fun removeLayerFxKeyframe(index: Int, frameIndex: Int) {
        commitMutation(recordUndo = true, historyLabel = "Remove FX Key") { p ->
            val updated = p.layers.toMutableList()
            val layer = updated.getOrNull(index) ?: return@commitMutation p
            val nextKeys = CreativeEffectsEngine.removeFxKeyframe(layer.effectKeyframes, frameIndex)
            updated[index] = layer.copy(effectKeyframes = nextKeys)
            p.copy(layers = updated)
        }
        showStatus("Removed FX key at F${frameIndex + 1}")
    }

    fun clearLayerFxKeyframes(index: Int) {
        commitMutation(recordUndo = true, historyLabel = "Clear FX Keys") { p ->
            val updated = p.layers.toMutableList()
            val layer = updated.getOrNull(index) ?: return@commitMutation p
            updated[index] = layer.copy(effectKeyframes = emptyList())
            p.copy(layers = updated)
        }
        showStatus("Cleared all FX keyframes")
    }

    /**
     * Splits a *working* FX Studio frame copy by a lasso/marquee polygon without mutating
     * the live project until the user explicitly taps Apply/Commit.
     */
    fun splitFrameForFxSession(
        frame: FrameData,
        polygon: List<NormalizedPoint>,
        existingSelectedIds: Set<String>,
        op: LassoSelectionOp,
        resolvedTransform: LayerTransform,
    ): com.example.engine.LassoSplitResult =
        com.example.engine.FxIsolationEngine.splitAndCombineFrameSelection(
            frame = frame,
            polygon = polygon,
            existingSelectedIds = existingSelectedIds,
            op = op,
            overrideTransform = resolvedTransform,
            rasterCutoutDir = repository.fillsDir,
        )

    /**
     * Atomically commits an FX Studio editing session in a single undoable operation.
     * - When [isolatedMode] is true with an active selection, bakes ONLY the selected region
     *   (plus any in-session painted/erased edits and FX) into an aligned high-resolution PNG
     *   element while protecting every unselected element verbatim.
     * - When [isolatedMode] is false (or no selection exists), applies [workingFx] non-destructively
     *   to the layer (syncing any keyframe at [frameIndex]) and appends any painted/erased strokes.
     */
    fun commitFxStudioSession(
        layerIndex: Int,
        frameIndex: Int,
        workingFrame: FrameData,
        workingFx: LayerEffectConfig,
        selectedIds: Set<String>,
        selectionMaskPolygons: List<List<NormalizedPoint>>,
        isolatedPaintStrokes: List<StrokeElement>,
        isolatedMode: Boolean,
        resolvedTransform: LayerTransform,
        didModifySelectionOrElements: Boolean,
        maskSettings: com.example.engine.FxMaskSettings = com.example.engine.FxMaskSettings(),
        keepBackupLayer: Boolean = false,
        crossLayerEnabled: Boolean = false,
        batchFrameRange: IntRange? = null,
        trackByTagId: String? = null,
        onComplete: () -> Unit = {},
    ) {
        val state = _uiState.value
        val project = state.project ?: return
        val layer = project.layers.getOrNull(layerIndex) ?: return
        val hasSelection = selectedIds.isNotEmpty() || selectionMaskPolygons.any { it.size >= 3 }
        val safeMaxFrame = (project.frameCount - 1).coerceAtLeast(0)
        val clampedRange = batchFrameRange?.let {
            it.first.coerceIn(0, safeMaxFrame)..it.last.coerceIn(0, safeMaxFrame)
        }?.takeIf { it.first <= it.last }
        val targetFrames = clampedRange?.toList() ?: listOf(frameIndex)

        // Live Non-Destructive Track-by-Tag commit: updates TagEffectRule on every matching frame (zero quality loss!)
        if (!trackByTagId.isNullOrBlank() && isolatedPaintStrokes.isEmpty() && !didModifySelectionOrElements && maskSettings.isDefault) {
            val tagName = project.trackerTags.firstOrNull { it.id == trackByTagId }?.name ?: "Tag"
            val participatingLayers = if (crossLayerEnabled) {
                project.layers.mapIndexedNotNull { idx, l ->
                    if (!l.isVisible || l.isLocked) return@mapIndexedNotNull null
                    val hasTag = targetFrames.any { f -> l.frames.getOrNull(f)?.elements?.any { it.trackerTagId == trackByTagId } == true }
                    if (hasTag || idx == layerIndex) idx else null
                }.ifEmpty { listOf(layerIndex) }
            } else {
                listOf(layerIndex)
            }
            var touchedFrameCount = 0
            commitMutation(recordUndo = true, historyLabel = "Tag FX ($tagName)") { p ->
                val updatedLayers = p.layers.toMutableList()
                val frameHits = mutableSetOf<Int>()
                for (lIdx in participatingLayers) {
                    val cur = updatedLayers.getOrNull(lIdx) ?: continue
                    val matchingFrames = targetFrames.filter { f ->
                        cur.frames.getOrNull(f)?.elements?.any { it.trackerTagId == trackByTagId } == true
                    }.ifEmpty { if (lIdx == layerIndex) listOf(frameIndex) else emptyList() }
                    if (matchingFrames.isEmpty()) continue
                    frameHits.addAll(matchingFrames)
                    val nextRules = com.example.engine.FxIsolationEngine.upsertTagEffectRules(
                        existing = cur.tagEffectRules,
                        tagId = trackByTagId,
                        frameIndices = matchingFrames,
                        effects = workingFx,
                    )
                    updatedLayers[lIdx] = cur.copy(tagEffectRules = nextRules)
                }
                touchedFrameCount = frameHits.size
                p.copy(layers = updatedLayers)
            }
            _uiState.update {
                it.copy(
                    activeTool = DrawingTool.SELECT,
                    selectMode = SelectMode.LASSO,
                    selectedElementId = null,
                    selectedElementIds = selectedIds,
                )
            }
            showStatus(
                if (workingFx.isDefault) "Cleared FX on \"$tagName\" ($touchedFrameCount frame${if (touchedFrameCount == 1) "" else "s"})"
                else "Synced live FX on \"$tagName\" across $touchedFrameCount frame${if (touchedFrameCount == 1) "" else "s"}"
            )
            onComplete()
            return
        }

        if (isolatedMode && hasSelection) {
            val hasChanges = !workingFx.isDefault || isolatedPaintStrokes.isNotEmpty() || didModifySelectionOrElements || !maskSettings.isDefault
            if (!hasChanges) {
                // Just preserve the selection back on the main canvas
                _uiState.update {
                    it.copy(
                        activeTool = DrawingTool.SELECT,
                        selectMode = SelectMode.LASSO,
                        selectedElementId = null,
                        selectedElementIds = selectedIds,
                        selectedLassoPolygon = selectionMaskPolygons.lastOrNull().orEmpty(),
                    )
                }
                onComplete()
                return
            }

            // If user only changed selection (no FX and no paint/erase), update frame cutouts + selection cleanly
            if (workingFx.isDefault && isolatedPaintStrokes.isEmpty() && clampedRange == null) {
                commitMutation(recordUndo = true, historyLabel = "FX Selection") { p ->
                    val updatedLayers = p.layers.toMutableList()
                    val curLayer = updatedLayers.getOrNull(layerIndex) ?: return@commitMutation p
                    val frames = ensureFrameListSize(curLayer.frames, p.frameCount)
                    frames[frameIndex] = workingFrame
                    updatedLayers[layerIndex] = curLayer.copy(frames = frames)
                    p.copy(layers = updatedLayers)
                }
                _uiState.update {
                    it.copy(
                        activeTool = DrawingTool.SELECT,
                        selectMode = SelectMode.LASSO,
                        selectedElementId = null,
                        selectedElementIds = selectedIds,
                        selectedLassoPolygon = selectionMaskPolygons.lastOrNull().orEmpty(),
                    )
                }
                showStatus("Updated selection (${selectedIds.size} item${if (selectedIds.size == 1) "" else "s"})")
                onComplete()
                return
            }

            // Identify participating layers (cross-layer mode includes all visible unlocked layers with selected IDs)
            val participatingLayerIndices = if (crossLayerEnabled && selectedIds.isNotEmpty()) {
                val found = project.layers.mapIndexedNotNull { idx, l ->
                    if (!l.isVisible || l.isLocked) return@mapIndexedNotNull null
                    val hasMatch = targetFrames.any { f ->
                        val fr = if (idx == layerIndex && f == frameIndex) workingFrame else l.frames.getOrNull(f)
                        fr?.elements?.any { it.id in selectedIds } == true
                    }
                    if (hasMatch || idx == layerIndex) idx else null
                }
                found.ifEmpty { listOf(layerIndex) }
            } else {
                listOf(layerIndex)
            }

            // Full isolated FX / Paint / Erase bake on background thread -> atomic undoable commit
            viewModelScope.launch {
                val bakedUpdates = mutableMapOf<Pair<Int, Int>, FrameData>()
                val resultingSelectionIds = linkedSetOf<String>()

                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    for (lIdx in participatingLayerIndices) {
                        val targetLayer = project.layers.getOrNull(lIdx) ?: continue
                        for (fIdx in targetFrames) {
                            val sourceFrame = if (lIdx == layerIndex && fIdx == frameIndex) {
                                workingFrame
                            } else {
                                targetLayer.frames.getOrNull(fIdx) ?: continue
                            }
                            val frameSelIds = if (!trackByTagId.isNullOrBlank()) {
                                sourceFrame.elements.filter { !it.isHidden && !it.isLocked && it.trackerTagId == trackByTagId }.mapTo(linkedSetOf()) { it.id }
                            } else if (selectedIds.isNotEmpty()) {
                                sourceFrame.elements.filter { it.id in selectedIds }.mapTo(linkedSetOf()) { it.id }
                            } else {
                                emptySet()
                            }
                            val paintForThis = if (lIdx == layerIndex && fIdx == frameIndex) isolatedPaintStrokes else emptyList()
                            if (frameSelIds.isEmpty() && paintForThis.isEmpty() && (!trackByTagId.isNullOrBlank() || selectionMaskPolygons.isEmpty())) continue
                            // For batch frames without explicit matching IDs on secondary frames, skip empty frames
                            if (fIdx != frameIndex && frameSelIds.isEmpty() && selectionMaskPolygons.isNotEmpty()) {
                                if (sourceFrame.elements.isEmpty()) continue
                            }
                            val effectiveSelIds = if (frameSelIds.isNotEmpty()) {
                                frameSelIds
                            } else if (fIdx != frameIndex && trackByTagId.isNullOrBlank() && selectionMaskPolygons.any { it.size >= 3 }) {
                                sourceFrame.elements.filter { !it.isHidden && !it.isLocked }.mapTo(linkedSetOf()) { it.id }
                            } else {
                                selectedIds
                            }
                            if (effectiveSelIds.isEmpty() && paintForThis.isEmpty()) continue

                            val t = if (lIdx == layerIndex && fIdx == frameIndex) {
                                resolvedTransform
                            } else {
                                com.example.engine.SceneSequenceEngine.resolveHierarchyTransform(project.layers, lIdx, fIdx)
                            }
                            val res = com.example.engine.FxIsolationEngine.bakeIsolatedSelectionToElement(
                                layer = targetLayer,
                                workingFrame = sourceFrame,
                                frameIndex = fIdx,
                                resolvedTransform = t,
                                selectedIds = effectiveSelIds,
                                selectionMaskPolygons = if (!trackByTagId.isNullOrBlank() && fIdx != frameIndex) emptyList() else selectionMaskPolygons,
                                isolatedPaintStrokes = paintForThis,
                                activeFx = workingFx,
                                outputDir = repository.fillsDir,
                                bakeWidth = 960,
                                canvasAspectRatio = project.aspectRatio,
                                maskSettings = maskSettings,
                                preserveTrackerTagId = trackByTagId,
                            )
                            if (res != null) {
                                bakedUpdates[lIdx to fIdx] = sourceFrame.copy(elements = res.updatedElements)
                                if (fIdx == frameIndex) {
                                    resultingSelectionIds.addAll(res.resultingSelectedIds)
                                }
                            }
                        }
                    }
                }

                if (bakedUpdates.isNotEmpty()) {
                    var nextActiveIdx = layerIndex
                    commitMutation(recordUndo = true, historyLabel = if (clampedRange != null) "Batch Isolated FX" else "Isolated FX") { p ->
                        val updatedLayers = p.layers.toMutableList()
                        val backupInsertions = mutableListOf<Pair<Int, LayerData>>()

                        val touchedLayers = bakedUpdates.keys.map { it.first }.distinct().sorted()
                        for (lIdx in touchedLayers) {
                            val origLayer = updatedLayers.getOrNull(lIdx) ?: continue
                            if (keepBackupLayer) {
                                val backup = origLayer.copy(
                                    id = java.util.UUID.randomUUID().toString(),
                                    name = "${origLayer.name} (Backup)",
                                    isVisible = false,
                                    isLocked = true,
                                    frames = origLayer.frames.map { it.copy(elements = it.elements.toList()) },
                                )
                                backupInsertions.add(lIdx to backup)
                            }
                            val frames = ensureFrameListSize(origLayer.frames, p.frameCount)
                            bakedUpdates.forEach { (key, newFrame) ->
                                if (key.first == lIdx && key.second in frames.indices) {
                                    frames[key.second] = newFrame
                                }
                            }
                            updatedLayers[lIdx] = origLayer.copy(frames = frames)
                        }

                        // Insert hidden backups immediately below their respective layers (descending keeps indices valid)
                        backupInsertions.sortedByDescending { it.first }.forEach { (insertAt, backupLayer) ->
                            val safeIdx = insertAt.coerceIn(0, updatedLayers.size)
                            updatedLayers.add(safeIdx, backupLayer)
                            if (safeIdx <= nextActiveIdx) nextActiveIdx++
                        }
                        p.copy(layers = updatedLayers)
                    }
                    _uiState.update {
                        it.copy(
                            activeLayerIndex = nextActiveIdx.coerceIn(0, (it.project?.layers?.lastIndex ?: 0)),
                            activeTool = DrawingTool.SELECT,
                            selectMode = SelectMode.LASSO,
                            selectedElementId = null,
                            selectedElementIds = resultingSelectionIds.ifEmpty { selectedIds },
                            selectedLassoPolygon = selectionMaskPolygons.lastOrNull().orEmpty(),
                        )
                    }
                    val scopeLabel = buildString {
                        append("Applied FX")
                        if (participatingLayerIndices.size > 1) append(" across ${participatingLayerIndices.size} layers")
                        if (clampedRange != null) append(" (F${clampedRange.first + 1}–F${clampedRange.last + 1})")
                        if (keepBackupLayer) append(" · Backup saved")
                    }
                    showStatus(scopeLabel)
                } else {
                    showStatus("No matching artwork in selection to apply FX")
                }
                onComplete()
            }
            return
        }

        // Non-isolated full-layer commit (non-destructive LayerEffectConfig + optional batch keyframes + backup layer)
        var nextActiveIdx = layerIndex
        commitMutation(recordUndo = true, historyLabel = if (clampedRange != null) "Batch Layer FX" else "Apply FX") { p ->
            val updatedLayers = p.layers.toMutableList()
            val curLayer = updatedLayers.getOrNull(layerIndex) ?: return@commitMutation p
            val backupLayer = if (keepBackupLayer) {
                curLayer.copy(
                    id = java.util.UUID.randomUUID().toString(),
                    name = "${curLayer.name} (Backup)",
                    isVisible = false,
                    isLocked = true,
                    frames = curLayer.frames.map { it.copy(elements = it.elements.toList()) },
                )
            } else null

            val frames = ensureFrameListSize(curLayer.frames, p.frameCount)
            val baseEls = if (didModifySelectionOrElements) workingFrame.elements else frames[frameIndex].elements
            val nextEls = if (isolatedPaintStrokes.isNotEmpty()) baseEls + isolatedPaintStrokes else baseEls
            frames[frameIndex] = frames[frameIndex].copy(elements = nextEls)

            val nextKeys = if (clampedRange != null) {
                val kept = curLayer.effectKeyframes.filterNot { it.frameIndex in clampedRange }.toMutableList()
                for (f in clampedRange) {
                    kept.add(com.example.data.model.LayerEffectKeyframe(frameIndex = f, effects = workingFx, easing = KeyframeEasing.SMOOTH))
                }
                kept.sortedBy { it.frameIndex }
            } else if (curLayer.effectKeyframes.any { it.frameIndex == frameIndex }) {
                curLayer.effectKeyframes.map { kf ->
                    if (kf.frameIndex == frameIndex) kf.copy(effects = workingFx) else kf
                }
            } else {
                curLayer.effectKeyframes
            }
            updatedLayers[layerIndex] = curLayer.copy(
                frames = frames,
                effects = workingFx,
                effectKeyframes = nextKeys,
            )
            if (backupLayer != null) {
                updatedLayers.add(layerIndex.coerceIn(0, updatedLayers.size), backupLayer)
                nextActiveIdx = layerIndex + 1
            }
            p.copy(layers = updatedLayers)
        }
        _uiState.update {
            it.copy(
                activeLayerIndex = nextActiveIdx.coerceIn(0, (it.project?.layers?.lastIndex ?: 0)),
                selectedElementId = null,
                selectedElementIds = selectedIds,
                selectedLassoPolygon = if (selectedIds.isNotEmpty()) selectionMaskPolygons.lastOrNull().orEmpty() else emptyList(),
            )
        }
        val statusMsg = buildString {
            append("Applied FX to ${layer.name}")
            if (clampedRange != null) append(" (F${clampedRange.first + 1}–F${clampedRange.last + 1})")
            if (keepBackupLayer) append(" · Backup saved")
        }
        showStatus(statusMsg)
        onComplete()
    }

    fun applyCornerPerspectiveToSelection(cornersNorm: List<NormalizedPoint>) {
        if (cornersNorm.size < 4) return
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) {
            showStatus("Select strokes first to distort corners")
            return
        }
        if (isSelectionLocked(state)) {
            showStatus("Locked — unlock selection first")
            return
        }
        var warpedCount = 0
        commitMutation(recordUndo = true, historyLabel = "4-Corner Distort") { p ->
            val bounds = CanvasRenderer.computeProjectSelectionBounds(
                p, state.currentFrameIndex, selIds, state.viewDrawingsLayerIndex
            ) ?: return@commitMutation p
            val frameIdx = state.currentFrameIndex
            val updatedLayers = p.layers.mapIndexed { idx, layer ->
                if (!isLayerSelectable(state, idx, layer, p.frameCount)) return@mapIndexed layer
                val frames = ensureFrameListSize(layer.frames, p.frameCount)
                val frame = frames[frameIdx]
                val expanded = expandIdsForState(state, frame, selIds)
                if (frame.elements.none { it.id in expanded && !it.isLocked }) return@mapIndexed layer
                val newEls = frame.elements.map { el ->
                    if (el.id in expanded && !el.isLocked && el.points.isNotEmpty()) {
                        warpedCount++
                        el.copy(
                            points = CreativeEffectsEngine.warpPointsFromCorners(
                                points = el.points,
                                boundsLeft = bounds.left,
                                boundsTop = bounds.top,
                                boundsRight = bounds.right,
                                boundsBottom = bounds.bottom,
                                cornersNorm = cornersNorm,
                            )
                        )
                    } else el
                }
                frames[frameIdx] = frame.copy(elements = newEls)
                layer.copy(frames = frames)
            }
            p.copy(layers = updatedLayers)
        }
        if (warpedCount > 0) {
            updateLayerEffects(state.activeLayerIndex) {
                it.copy(perspectiveTiltX = 0f, perspectiveTiltY = 0f, skewXDeg = 0f, skewYDeg = 0f)
            }
            showStatus("4-corner distorted $warpedCount item(s)")
        }
    }

    fun applyEnhancePresetToLayer(index: Int, preset: EnhancePreset, strength: Float = 1f) {
        updateLayerEffects(index) { it.copy(enhancePreset = preset, enhanceStrength = strength.coerceIn(0f, 1f)) }
        showStatus("Enhance: ${preset.label}")
    }

    fun applyPerspectiveToSelection(tiltX: Float, tiltY: Float, skewXDeg: Float, skewYDeg: Float) {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) {
            showStatus("Select strokes first to bake Perspective")
            return
        }
        if (isSelectionLocked(state)) {
            showStatus("Locked — unlock selection first")
            return
        }
        var warpedCount = 0
        commitMutation(recordUndo = true, historyLabel = "Perspective Warp") { p ->
            val bounds = CanvasRenderer.computeProjectSelectionBounds(
                p, state.currentFrameIndex, selIds, state.viewDrawingsLayerIndex
            ) ?: return@commitMutation p
            val frameIdx = state.currentFrameIndex
            val updatedLayers = p.layers.mapIndexed { idx, layer ->
                if (!isLayerSelectable(state, idx, layer, p.frameCount)) return@mapIndexed layer
                val frames = ensureFrameListSize(layer.frames, p.frameCount)
                val frame = frames[frameIdx]
                val expanded = expandIdsForState(state, frame, selIds)
                if (frame.elements.none { it.id in expanded && !it.isLocked }) return@mapIndexed layer
                val newEls = frame.elements.map { el ->
                    if (el.id in expanded && !el.isLocked && el.points.isNotEmpty()) {
                        warpedCount++
                        el.copy(
                            points = CreativeEffectsEngine.warpPointsPerspective(
                                points = el.points,
                                boundsLeft = bounds.left,
                                boundsTop = bounds.top,
                                boundsRight = bounds.right,
                                boundsBottom = bounds.bottom,
                                tiltX = tiltX,
                                tiltY = tiltY,
                                skewXDeg = skewXDeg,
                                skewYDeg = skewYDeg,
                            )
                        )
                    } else el
                }
                frames[frameIdx] = frame.copy(elements = newEls)
                layer.copy(frames = frames)
            }
            p.copy(layers = updatedLayers)
        }
        if (warpedCount > 0) {
            // Clear non-destructive perspective on the active layer so warp isn't doubled
            updateLayerEffects(state.activeLayerIndex) {
                it.copy(perspectiveTiltX = 0f, perspectiveTiltY = 0f, skewXDeg = 0f, skewYDeg = 0f)
            }
            showStatus("Perspective warped $warpedCount item(s)")
        }
    }

    fun bakeDispersionOnSelection(fx: LayerEffectConfig) {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) {
            showStatus("Select strokes first to bake Dispersion")
            return
        }
        val activeIdx = state.activeLayerIndex
        var bakedCount = 0
        commitMutation(recordUndo = true, historyLabel = "Bake Dispersion") { p ->
            val frameIdx = state.currentFrameIndex
            val selectedEls = mutableListOf<StrokeElement>()
            p.layers.forEachIndexed { idx, layer ->
                if (!isLayerSelectable(state, idx, layer, p.frameCount)) return@forEachIndexed
                val frame = layer.frames.getOrNull(frameIdx) ?: return@forEachIndexed
                val expanded = expandIdsForState(state, frame, selIds)
                selectedEls.addAll(frame.elements.filter { it.id in expanded && !it.isHidden && !it.isEraser })
            }
            if (selectedEls.isEmpty()) return@commitMutation p
            val shards = CreativeEffectsEngine.bakeDispersionElements(
                elements = selectedEls,
                fx = fx.copy(dispersionAmount = fx.dispersionAmount.coerceAtLeast(0.35f)),
            )
            if (shards.isEmpty()) return@commitMutation p
            bakedCount = shards.size
            val updatedLayers = p.layers.toMutableList()
            val targetLayer = updatedLayers.getOrNull(activeIdx) ?: return@commitMutation p
            val frames = ensureFrameListSize(targetLayer.frames, p.frameCount)
            val targetFrame = frames[frameIdx]
            frames[frameIdx] = targetFrame.copy(elements = targetFrame.elements + shards)
            updatedLayers[activeIdx] = targetLayer.copy(frames = frames)
            p.copy(layers = updatedLayers)
        }
        if (bakedCount > 0) {
            updateLayerEffects(activeIdx) { it.copy(dispersionAmount = 0f) }
            showStatus("Baked $bakedCount dispersion particles")
        }
    }

    fun bakeReflectionOnSelection(fx: LayerEffectConfig) {
        val state = _uiState.value
        val selIds = currentSelectionIds(state)
        if (selIds.isEmpty()) {
            showStatus("Select strokes first to bake Reflection")
            return
        }
        val activeIdx = state.activeLayerIndex
        var bakedCount = 0
        commitMutation(recordUndo = true, historyLabel = "Bake Reflection") { p ->
            val bounds = CanvasRenderer.computeProjectSelectionBounds(
                p, state.currentFrameIndex, selIds, state.viewDrawingsLayerIndex
            ) ?: return@commitMutation p
            val frameIdx = state.currentFrameIndex
            val selectedEls = mutableListOf<StrokeElement>()
            p.layers.forEachIndexed { idx, layer ->
                if (!isLayerSelectable(state, idx, layer, p.frameCount)) return@forEachIndexed
                val frame = layer.frames.getOrNull(frameIdx) ?: return@forEachIndexed
                val expanded = expandIdsForState(state, frame, selIds)
                selectedEls.addAll(frame.elements.filter { it.id in expanded && !it.isHidden && !it.isEraser })
            }
            if (selectedEls.isEmpty()) return@commitMutation p
            val mirrored = CreativeEffectsEngine.bakeReflectionElements(
                elements = selectedEls,
                boundsLeft = bounds.left,
                boundsTop = bounds.top,
                boundsRight = bounds.right,
                boundsBottom = bounds.bottom,
                fx = fx.copy(reflectionOpacity = if (fx.reflectionOpacity < 0.1f) 0.5f else fx.reflectionOpacity),
            )
            if (mirrored.isEmpty()) return@commitMutation p
            bakedCount = mirrored.size
            val updatedLayers = p.layers.toMutableList()
            val targetLayer = updatedLayers.getOrNull(activeIdx) ?: return@commitMutation p
            val frames = ensureFrameListSize(targetLayer.frames, p.frameCount)
            val targetFrame = frames[frameIdx]
            // Insert reflection behind the existing elements so the original stays crisp on top
            frames[frameIdx] = targetFrame.copy(elements = mirrored + targetFrame.elements)
            updatedLayers[activeIdx] = targetLayer.copy(frames = frames)
            p.copy(layers = updatedLayers)
        }
        if (bakedCount > 0) {
            updateLayerEffects(activeIdx) { it.copy(reflectionMode = com.example.data.model.ReflectionMode.OFF) }
            showStatus("Baked mirror copy ($bakedCount items)")
        }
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

    fun moveSfxClip(clipId: String, newFrameIndex: Int) {
        val p = _uiState.value.project ?: return
        val lastIdx = (p.frameCount - 1).coerceAtLeast(0)
        val targetFrame = newFrameIndex.coerceIn(0, lastIdx)
        val clip = p.sfxClips.firstOrNull { it.id == clipId } ?: return
        if (clip.frameIndex == targetFrame) return
        commitMutation(recordUndo = true, historyLabel = "Move SFX") { proj ->
            proj.copy(
                sfxClips = proj.sfxClips
                    .map { if (it.id == clipId) it.copy(frameIndex = targetFrame) else it }
                    .sortedBy { it.frameIndex },
            )
        }
        showStatus("Moved SFX \"${clip.displayName.substringBeforeLast('.')}\" to F${targetFrame + 1}")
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
                    val mixedVol = (clip.volume * project.sfxMasterVolume).coerceIn(0f, 1f)
                    setVolume(mixedVol, mixedVol)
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

    fun scrubAudioAtFrame(frameIndex: Int) {
        val state = _uiState.value
        if (!state.audioScrubEnabled || state.isPlaying) return
        val p = state.project ?: return
        val track = p.audioTrack ?: return
        if (track.isMuted) return
        val safe = frameIndex.coerceIn(0, (p.frameCount - 1).coerceAtLeast(0))
        val startMs = (p.startExpandedIndexOf(safe) * 1000L) / p.fps.coerceIn(1, 60)
        audioPlayer.scrubSnippet(track.effectiveTrimStartMs + startMs, track, durationMs = 120L)
    }

    fun setAudioScrubEnabled(enabled: Boolean) {
        repository.setAudioScrubEnabled(enabled)
        _uiState.update { it.copy(audioScrubEnabled = enabled) }
        showStatus(if (enabled) "Audio scrub preview ON" else "Audio scrub preview OFF")
    }

    fun setPressureCurve(curve: Float) {
        val clamped = curve.coerceIn(0.5f, 2.0f)
        repository.setPressureCurve(clamped)
        _uiState.update { it.copy(pressureCurve = clamped) }
    }

    // Wave 5: Reusable Pose & Prop Symbol Library (delegated to EditorViewModelAssetOps.kt)
    fun saveSelectionAsSymbol(name: String) = saveSelectionAsSymbolImpl(name)
    fun saveSelectedDrawingToMyAssets() = saveSelectedDrawingToMyAssetsImpl()
    fun clearLastSavedNewAssetId() = clearLastSavedNewAssetIdImpl()
    fun renameAndMoveSymbol(symbolId: String, newName: String, folder: String) = renameAndMoveSymbolImpl(symbolId, newName, folder)
    fun updateSymbolElementsFromSelection(symbolId: String) = updateSymbolElementsFromSelectionImpl(symbolId)
    fun reorderElementInSymbol(symbolId: String, fromIndex: Int, toIndex: Int) = reorderElementInSymbolImpl(symbolId, fromIndex, toIndex)
    fun removeElementFromSymbol(symbolId: String, elementIndex: Int) = removeElementFromSymbolImpl(symbolId, elementIndex)
    fun extractElementAsNewSymbol(symbolId: String, elementIndex: Int) = extractElementAsNewSymbolImpl(symbolId, elementIndex)
    fun insertSymbol(symbol: SymbolItem) = insertSymbolImpl(symbol)
    fun saveAnimationOrCellsAsAsset(
        name: String,
        removeBackground: Boolean,
        selectedCellsOnly: Boolean,
        exportFile: Boolean,
        onExportedFile: (java.io.File) -> Unit = {},
    ) = saveAnimationOrCellsAsAssetImpl(name, removeBackground, selectedCellsOnly, exportFile, onExportedFile)
    fun exportSymbolAsPackage(symbol: SymbolItem, onExportedFile: (java.io.File) -> Unit) = exportSymbolAsPackageImpl(symbol, onExportedFile)
    fun importAssetPackageFromUri(uri: Uri) = importAssetPackageFromUriImpl(uri)
    fun insertElementsToCanvas(
        elements: List<StrokeElement>,
        label: String,
        closeSheets: Boolean = true,
        sourceSymbolId: String? = null,
    ) = insertElementsToCanvasImpl(elements, label, closeSheets, sourceSymbolId)
    fun deleteSymbol(symbolId: String) = deleteSymbolImpl(symbolId)
    fun undoLastAssetMutation() = undoLastAssetMutationImpl()
    fun clearPendingAssetUndo() = clearPendingAssetUndoImpl()
    fun togglePinSymbol(symbolId: String) = togglePinSymbolImpl(symbolId)
    fun mergeSelectedSymbols(symbolIds: Set<String>, name: String, folder: String = "") = mergeSelectedSymbolsImpl(symbolIds, name, folder)
    fun renameSymbol(symbolId: String, newName: String) = renameSymbolImpl(symbolId, newName)
    fun updateSymbolFolder(symbolId: String, folder: String) = updateSymbolFolderImpl(symbolId, folder)
    fun updateSymbolTrackerTag(symbolId: String, tagId: String?) = updateSymbolTrackerTagImpl(symbolId, tagId)
    fun duplicateSymbol(symbol: SymbolItem) = duplicateSymbolImpl(symbol)
    fun exportSymbolAsPng(symbol: SymbolItem) = exportSymbolAsPngImpl(symbol)

    fun importStickerImage(uri: Uri) {
        val project = _uiState.value.project ?: return
        viewModelScope.launch {
            val savedPath = repository.copyPickedImageToMedia(uri, "sticker_${project.id}")
            if (savedPath == null) {
                showStatus("Could not import photo")
                return@launch
            }
            commitMutation(recordUndo = true) { p ->
                val stickerLayer = LayerData(
                    name = "Sticker",
                    frames = List(p.frameCount) { FrameData() },
                    staticImagePath = savedPath,
                )
                p.copy(layers = p.layers + stickerLayer)
            }
            _uiState.update {
                it.copy(
                    activeLayerIndex = (_uiState.value.project?.layers?.lastIndex ?: 0).coerceAtLeast(0),
                    showAssetLibrarySheet = false,
                )
            }
            showStatus("Imported photo sticker layer")
        }
    }

    fun importEditedPhoto(
        bitmap: android.graphics.Bitmap,
        destination: com.example.engine.MediaImportDestination,
    ) {
        val project = _uiState.value.project ?: return
        viewModelScope.launch {
            val savedPath = repository.saveBitmapAsMediaPng(bitmap, "edited_${project.id}")
            if (savedPath == null) {
                showStatus("Could not save edited photo")
                return@launch
            }
            when (destination) {
                com.example.engine.MediaImportDestination.REFERENCE_WINDOW -> {
                    commitMutation(recordUndo = false) { it.copy(referenceImagePath = savedPath) }
                    _uiState.update { it.copy(showReferenceOverlay = true) }
                    showStatus("Edited photo loaded as reference")
                }
                com.example.engine.MediaImportDestination.MY_ASSETS -> {
                    val count = _uiState.value.symbols.count { !it.imagePath.isNullOrBlank() } + 1
                    val assetName = "Photo Asset #$count"
                    val sym = SymbolItem(
                        name = assetName,
                        elements = emptyList(),
                        folder = "Photos",
                        imagePath = savedPath,
                    )
                    val updated = listOf(sym) + _uiState.value.symbols
                    repository.saveSymbols(updated)
                    _uiState.update { it.copy(symbols = updated, showAssetLibrarySheet = false) }
                    showStatus("Saved \"$assetName\" to My Assets")
                }
                com.example.engine.MediaImportDestination.CANVAS_STICKER -> {
                    commitMutation(recordUndo = true, historyLabel = "Add Edited Sticker") { p ->
                        val stickerLayer = LayerData(
                            name = "Sticker",
                            frames = List(p.frameCount) { FrameData() },
                            staticImagePath = savedPath,
                        )
                        p.copy(layers = p.layers + stickerLayer)
                    }
                    _uiState.update {
                        it.copy(
                            activeLayerIndex = (_uiState.value.project?.layers?.lastIndex ?: 0).coerceAtLeast(0),
                            showAssetLibrarySheet = false,
                        )
                    }
                    showStatus("Added edited sticker to canvas")
                }
                com.example.engine.MediaImportDestination.CANVAS_LAYER -> {
                    commitMutation(recordUndo = true, historyLabel = "Add Edited Photo") { p ->
                        val bgLayer = LayerData(
                            name = "Photo BG",
                            frames = List(p.frameCount) { FrameData() },
                            staticImagePath = savedPath,
                        )
                        p.copy(layers = listOf(bgLayer) + p.layers)
                    }
                    _uiState.update { it.copy(activeLayerIndex = 0) }
                    showStatus("Added edited photo layer")
                }
                com.example.engine.MediaImportDestination.BOTH_CANVAS_AND_ASSET -> {
                    val count = _uiState.value.symbols.count { !it.imagePath.isNullOrBlank() } + 1
                    val assetName = "Photo Asset #$count"
                    val sym = SymbolItem(
                        name = assetName,
                        elements = emptyList(),
                        folder = "Photos",
                        imagePath = savedPath,
                    )
                    val updated = listOf(sym) + _uiState.value.symbols
                    repository.saveSymbols(updated)
                    commitMutation(recordUndo = true, historyLabel = "Add Photo & Asset") { p ->
                        val photoLayer = LayerData(
                            name = assetName,
                            frames = List(p.frameCount) { FrameData() },
                            staticImagePath = savedPath,
                        )
                        p.copy(layers = p.layers + photoLayer)
                    }
                    _uiState.update {
                        it.copy(
                            symbols = updated,
                            activeLayerIndex = (_uiState.value.project?.layers?.lastIndex ?: 0).coerceAtLeast(0),
                            showAssetLibrarySheet = false,
                        )
                    }
                    showStatus("Added to canvas & My Assets")
                }
            }
        }
    }

    // Asset Library & AI Asset Generator actions
    fun openAssetSheet(tab: com.example.ui.components.AssetSheetTab) {
        _uiState.update { it.copy(showAssetLibrarySheet = true, assetSheetInitialTab = tab) }
    }

    fun closeAssetSheet() {
        _uiState.update { it.copy(showAssetLibrarySheet = false) }
    }

    fun openAiAssetDialog() {
        _uiState.update {
            it.copy(
                showAssetLibrarySheet = false,
                showAiAssetDialog = true,
                aiAssetUiState = com.example.ui.components.AiAssetUiState.Idle,
            )
        }
    }

    fun closeAiAssetDialog() {
        _uiState.update { it.copy(showAiAssetDialog = false) }
    }

    fun insertLibraryAsset(asset: com.example.engine.LibraryAssetItem) {
        val state = _uiState.value
        val project = state.project ?: return
        val layer = project.layers.getOrNull(state.activeLayerIndex) ?: return
        if (layer.isLocked) {
            showStatus("Layer \"${layer.name}\" is locked")
            return
        }
        val assetGroupId = if (asset.elements.size > 1) "grp_${UUID.randomUUID().toString().take(8)}" else null
        val stamped = asset.elements.map {
            it.copy(
                id = UUID.randomUUID().toString(),
                groupId = assetGroupId,
                isLocked = false,
            )
        }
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
                selectMode = if (it.selectMode == SelectMode.LAYER) SelectMode.STROKE else it.selectMode,
                selectedElementId = if (stamped.size == 1) stamped.first().id else null,
                selectedElementIds = if (stamped.size > 1) stamped.map { el -> el.id }.toSet() else emptySet(),
                showAssetLibrarySheet = false,
                showAiAssetDialog = false,
            )
        }
        showStatus(
            if (stamped.size > 1) "Added \"${asset.name}\" (grouped — drag to move)"
            else "Added \"${asset.name}\""
        )
    }

    fun saveLibraryAssetToMyAssets(asset: com.example.engine.LibraryAssetItem) {
        val sym = SymbolItem(
            name = asset.name.take(24),
            elements = asset.elements.map { it.copy(id = UUID.randomUUID().toString()) },
        )
        val updated = listOf(sym) + _uiState.value.symbols
        repository.saveSymbols(updated)
        _uiState.update { it.copy(symbols = updated) }
        showStatus("Saved \"${sym.name}\" to My Assets")
    }

    fun generateAiAsset(prompt: String, category: com.example.engine.AssetCategory) {
        if (prompt.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(aiAssetUiState = com.example.ui.components.AiAssetUiState.Loading("Crafting cel-shaded vector asset…")) }
            try {
                val asset = com.example.ai.AiAssetAgent.generateAsset(prompt, category)
                _uiState.update { it.copy(aiAssetUiState = com.example.ui.components.AiAssetUiState.Success(asset)) }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                android.util.Log.e("EditorViewModel", "AI asset generation timed out", e)
                _uiState.update {
                    it.copy(
                        aiAssetUiState = com.example.ui.components.AiAssetUiState.Error(
                            "AI asset generation timed out. Please try again."
                        )
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("EditorViewModel", "AI asset generation failed", e)
                _uiState.update {
                    it.copy(
                        aiAssetUiState = com.example.ui.components.AiAssetUiState.Error(
                            e.localizedMessage ?: "Failed to generate asset."
                        )
                    )
                }
            }
        }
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
    fun setShowTextDialog(show: Boolean) = _uiState.update {
        it.copy(showTextDialog = show, editingTextElementId = if (show) it.editingTextElementId else null)
    }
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
    fun setShowParticleDialog(show: Boolean) = _uiState.update { it.copy(showParticleDialog = show) }
    fun setShowRigDialog(show: Boolean) = _uiState.update { it.copy(showRigDialog = show) }
    fun setShowBeatSyncDialog(show: Boolean) = _uiState.update { it.copy(showBeatSyncDialog = show) }
    fun setShowPaletteSetsDialog(show: Boolean) = _uiState.update { it.copy(showPaletteSetsDialog = show) }
    fun setShowStatsDialog(show: Boolean) = _uiState.update { it.copy(showStatsDialog = show) }
    fun toggleMotionHeatmap() = _uiState.update { it.copy(showMotionHeatmap = !it.showMotionHeatmap) }
    fun toggleRigOverlay() = _uiState.update { it.copy(showRigOverlay = !it.showRigOverlay) }
    fun toggleMiniPreview() = _uiState.update { it.copy(showMiniPreview = !it.showMiniPreview) }
    fun toggleLiveMirror() = _uiState.update { it.copy(showLiveMirror = !it.showLiveMirror) }
    fun toggleRadialMenu() = _uiState.update { it.copy(showRadialMenu = !it.showRadialMenu) }
    fun setShowRadialMenu(show: Boolean) = _uiState.update { it.copy(showRadialMenu = show) }
    fun setShowLayerFxMode(enabled: Boolean) = _uiState.update { it.copy(showLayerFxMode = enabled) }
    fun setShowSfxMode(enabled: Boolean) = _uiState.update { it.copy(showSfxMode = enabled) }
    fun setWatermarkText(text: String) = _uiState.update { it.copy(watermarkText = text.take(28)) }
    fun setShowExportDialog(show: Boolean) = _uiState.update {
        it.copy(showExportDialog = show, exportState = if (!show) ExportUiState.Idle else it.exportState)
    }

    // Wave 7: Particle & Weather FX Layer Generator
    fun bakeParticleFxLayer(
        preset: ParticlePreset,
        density: Int,
        wind: Float,
        speed: Float,
        startFrame: Int,
        endFrame: Int,
        primaryColorArgb: Long,
        secondaryColorArgb: Long,
    ) {
        val state = _uiState.value
        val project = state.project ?: return
        val sIdx = startFrame.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
        val eIdx = endFrame.coerceIn(sIdx, (project.frameCount - 1).coerceAtLeast(0))
        val spanCount = (eIdx - sIdx + 1).coerceAtLeast(1)
        val generated = ParticleFxEngine.generateParticleFrames(
            preset = preset,
            frameCount = spanCount,
            density = density,
            wind = wind,
            speed = speed,
            primaryColorArgb = primaryColorArgb,
            secondaryColorArgb = secondaryColorArgb,
            seed = (System.currentTimeMillis() and 0xFFFF).toInt(),
        )
        commitMutation(recordUndo = true, historyLabel = "Bake ${preset.label} FX") { p ->
            val fullFrames = MutableList(p.frameCount) { fIdx ->
                if (fIdx in sIdx..eIdx) generated[fIdx - sIdx] else FrameData()
            }
            val newLayer = LayerData(name = "${preset.label} FX", frames = fullFrames)
            p.copy(layers = p.layers + newLayer)
        }
        _uiState.update {
            it.copy(
                showParticleDialog = false,
                activeLayerIndex = ((it.project?.layers?.size ?: 1) - 1).coerceAtLeast(0),
            )
        }
        showStatus("Baked ${preset.label} FX layer (F${sIdx + 1}–F${eIdx + 1})")
    }

    // Wave 7: Parallax Multi-Plane Depth
    fun updateLayerParallaxDepth(index: Int, depth: Float) {
        val clamped = depth.coerceIn(0.2f, 2.0f)
        commitMutation(recordUndo = false) { p ->
            val updated = p.layers.toMutableList()
            val layer = updated.getOrNull(index) ?: return@commitMutation p
            updated[index] = layer.copy(parallaxDepth = clamped)
            p.copy(layers = updated)
        }
    }

    // Wave 7: 2D Pivot & Joint Rigging
    fun updateLayerRig(index: Int, rig: LayerRigConfig) {
        commitMutation(recordUndo = false) { p ->
            val updated = p.layers.toMutableList()
            val layer = updated.getOrNull(index) ?: return@commitMutation p
            updated[index] = layer.copy(rigConfig = rig)
            p.copy(layers = updated)
        }
        _uiState.update { it.copy(showRigOverlay = rig.enabled) }
    }

    fun bakeRigSwing(
        rig: LayerRigConfig,
        startFrame: Int,
        endFrame: Int,
        easeInOut: Boolean,
        pingPong: Boolean,
    ) {
        val idx = _uiState.value.activeLayerIndex
        commitMutation(recordUndo = true, historyLabel = "Bake Rig Swing") { p ->
            val updated = p.layers.toMutableList()
            val target = updated.getOrNull(idx) ?: return@commitMutation p
            val frames = ensureFrameListSize(target.frames, p.frameCount)
            RigEngine.bakeSwingAnimation(
                frames = frames,
                rig = rig.copy(enabled = true),
                startFrame = startFrame,
                endFrame = endFrame,
                easeInOut = easeInOut,
                pingPong = pingPong,
            )
            updated[idx] = target.copy(rigConfig = rig.copy(enabled = true), frames = frames)
            p.copy(layers = updated)
        }
        _uiState.update { it.copy(showRigDialog = false, showRigOverlay = true) }
        showStatus("Baked pivoted rig swing (F${startFrame + 1}–F${endFrame + 1})")
    }

    // Wave 7: BPM Beat Markers
    fun stampBeatMarkers(bpm: Int, replaceExisting: Boolean) {
        val project = _uiState.value.project ?: return
        val beats = BeatSyncEngine.generateBeatMarkers(
            frameCount = project.frameCount,
            fps = project.fps,
            bpm = bpm,
        )
        commitMutation(recordUndo = true, historyLabel = "Stamp $bpm BPM Beats") { p ->
            val base = if (replaceExisting) emptyList() else p.sceneMarkers
            val merged = (base.filterNot { m -> beats.any { b -> b.frameIndex == m.frameIndex } } + beats)
                .sortedBy { it.frameIndex }
            p.copy(sceneMarkers = merged)
        }
        _uiState.update { it.copy(showBeatSyncDialog = false) }
        showStatus("Stamped ${beats.size} beat markers at $bpm BPM")
    }

    // Wave 7: Named Palette Sets & Global Recolor
    fun savePaletteSet(name: String, colors: List<Long>) {
        val trimmed = name.trim().take(20)
        if (trimmed.isEmpty() || colors.isEmpty()) return
        val custom = repository.loadPaletteSets() + PaletteSet(name = trimmed, colors = colors.distinct().take(12), isBuiltIn = false)
        repository.savePaletteSets(custom)
        _uiState.update { it.copy(paletteSets = ColorHarmonyEngine.builtInPalettes + custom) }
        showStatus("Saved palette \"$trimmed\"")
    }

    fun deletePaletteSet(id: String) {
        val custom = repository.loadPaletteSets().filterNot { it.id == id }
        repository.savePaletteSets(custom)
        _uiState.update { it.copy(paletteSets = ColorHarmonyEngine.builtInPalettes + custom) }
    }

    fun applyPaletteSet(colors: List<Long>) {
        val next = (colors + _uiState.value.savedPalette).distinct().take(24)
        repository.saveCustomPalette(next)
        _uiState.update { it.copy(savedPalette = next, brushColorArgb = colors.firstOrNull() ?: it.brushColorArgb) }
        showStatus("Loaded palette swatches")
    }

    fun applyGlobalRecolor(fromArgb: Long, toArgb: Long, entireProject: Boolean) {
        val state = _uiState.value
        var replaced = 0
        commitMutation(recordUndo = true, historyLabel = if (entireProject) "Recolor Project" else "Recolor Layer") { p ->
            if (entireProject) {
                val (nextP, count) = ColorHarmonyEngine.recolorProject(p, fromArgb, toArgb)
                replaced = count
                nextP
            } else {
                val updated = p.layers.toMutableList()
                val layer = updated.getOrNull(state.activeLayerIndex) ?: return@commitMutation p
                val (nextL, count) = ColorHarmonyEngine.recolorLayer(layer, fromArgb, toArgb)
                replaced = count
                updated[state.activeLayerIndex] = nextL
                p.copy(layers = updated)
            }
        }
        showStatus(if (replaced > 0) "Recolored $replaced elements!" else "No matching colors found")
    }

    // Wave 8 dialog toggles & actions
    fun setShowFinishingDialog(show: Boolean) = _uiState.update { it.copy(showFinishingDialog = show) }
    fun setShowActionBurstDialog(show: Boolean) = _uiState.update { it.copy(showActionBurstDialog = show) }
    fun setShowLoopCheckerDialog(show: Boolean) = _uiState.update { it.copy(showLoopCheckerDialog = show) }
    fun setShowLayerCleanupDialog(show: Boolean) = _uiState.update { it.copy(showLayerCleanupDialog = show) }

    fun updateScreenOverlay(config: ScreenOverlayConfig) {
        commitMutation(recordUndo = false) { p -> p.copy(screenOverlay = config) }
    }

    fun updateModelSheetPreset(preset: ModelSheetPreset) {
        commitMutation(recordUndo = false) { p -> p.copy(modelSheetPreset = preset) }
        _uiState.update { it.copy(showModelSheetGuide = preset != ModelSheetPreset.OFF) }
        showStatus(if (preset == ModelSheetPreset.OFF) "Model sheet guide off" else "Model sheet: ${preset.label}")
    }

    fun bakeActionBurstLayer(
        preset: ActionBurstPreset,
        burstFrames: Int,
        intensity: Float,
        colorArgb: Long,
        accentColorArgb: Long,
    ) {
        val state = _uiState.value
        val project = state.project ?: return
        val startIdx = state.currentFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
        val generated = ActionBurstEngine.generateBurstFrames(
            preset = preset,
            frameCount = burstFrames,
            intensity = intensity,
            colorArgb = colorArgb,
            accentColorArgb = accentColorArgb,
            seed = (System.currentTimeMillis() and 0xFFFF).toInt(),
        )
        commitMutation(recordUndo = true, historyLabel = "Add ${preset.label}") { p ->
            val fullFrames = MutableList(p.frameCount) { fIdx ->
                val rel = fIdx - startIdx
                if (rel in generated.indices) generated[rel] else FrameData()
            }
            p.copy(layers = p.layers + LayerData(name = preset.label, frames = fullFrames))
        }
        _uiState.update {
            it.copy(
                showActionBurstDialog = false,
                activeLayerIndex = ((it.project?.layers?.size ?: 1) - 1).coerceAtLeast(0),
            )
        }
        showStatus("Added ${preset.label} on F${startIdx + 1}–F${(startIdx + burstFrames).coerceAtMost(project.frameCount)}")
    }

    fun bridgeLoopFrames(bridgeCount: Int) {
        commitMutation(recordUndo = true, historyLabel = "Bridge Loop (+${bridgeCount}f)") { p ->
            LoopCheckerEngine.bridgeLoop(p, bridgeCount)
        }
        _uiState.update { it.copy(showLoopCheckerDialog = false) }
        showStatus("Added $bridgeCount smooth bridge frames to close loop!")
    }

    fun mergeActiveLayerDown() {
        val idx = _uiState.value.activeLayerIndex
        if (idx <= 0) {
            showStatus("No layer below to merge into")
            return
        }
        commitMutation(recordUndo = true, historyLabel = "Merge Layer Down") { p ->
            LayerCleanupEngine.mergeLayerDown(p, idx)
        }
        _uiState.update { it.copy(activeLayerIndex = (idx - 1).coerceAtLeast(0)) }
        showStatus("Merged layer down")
    }

    fun flattenVisibleLayers() {
        commitMutation(recordUndo = true, historyLabel = "Flatten Visible Layers") { p ->
            LayerCleanupEngine.flattenVisibleLayers(p)
        }
        _uiState.update { it.copy(activeLayerIndex = ((it.project?.layers?.size ?: 1) - 1).coerceAtLeast(0)) }
        showStatus("Flattened visible layers")
    }

    fun spreadCurrentFrameToAll() {
        val state = _uiState.value
        commitMutation(recordUndo = true, historyLabel = "Spread Frame to All") { p ->
            val updated = p.layers.toMutableList()
            val layer = updated.getOrNull(state.activeLayerIndex) ?: return@commitMutation p
            updated[state.activeLayerIndex] = LayerCleanupEngine.spreadFrameToAll(layer, p.frameCount, state.currentFrameIndex)
            p.copy(layers = updated)
        }
        showStatus("Copied F${state.currentFrameIndex + 1} across all frames on layer")
    }

    fun trimBlankTailFrames() {
        var removed = 0
        commitMutation(recordUndo = true, historyLabel = "Trim Blank Tail") { p ->
            val (next, r) = LayerCleanupEngine.trimBlankTailFrames(p)
            removed = r
            next
        }
        _uiState.update {
            val maxIdx = ((it.project?.frameCount ?: 1) - 1).coerceAtLeast(0)
            it.copy(currentFrameIndex = it.currentFrameIndex.coerceAtMost(maxIdx))
        }
        showStatus(if (removed > 0) "Trimmed $removed empty tail frame(s)" else "No empty tail frames found")
    }

    // Export helpers (delegated to EditorViewModelExportOps.kt)
    fun exportContactSheetPng(exportTrimmedOnly: Boolean = false) = exportContactSheetPngImpl(exportTrimmedOnly)
    fun runQuickBatchExport() = runQuickBatchExportImpl()

    // --- Wave 9 actions ---
    fun setShowSquashDialog(show: Boolean) = _uiState.update { it.copy(showSquashDialog = show) }
    fun setShowCycleGuideDialog(show: Boolean) = _uiState.update { it.copy(showCycleGuideDialog = show) }
    fun setShowCelShadeDialog(show: Boolean) = _uiState.update { it.copy(showCelShadeDialog = show) }
    fun setShowStrokeCleanupDialog(show: Boolean) = _uiState.update { it.copy(showStrokeCleanupDialog = show) }
    fun setShowTransitionsDialog(show: Boolean) = _uiState.update { it.copy(showTransitionsDialog = show) }

    fun updateSafeZoneMode(mode: SafeZoneMode) {
        commitMutation(recordUndo = false) { p -> p.copy(safeZoneMode = mode) }
        showStatus(if (mode == SafeZoneMode.OFF) "Safe-zone guide off" else "Safe zone: ${mode.label}")
    }

    fun updateLetterboxPreset(preset: LetterboxPreset) {
        commitMutation(recordUndo = false) { p -> p.copy(letterboxPreset = preset) }
        showStatus(if (preset == LetterboxPreset.OFF) "Letterbox off" else "Framing: ${preset.label}")
    }

    fun applySquashStretch(
        preset: SquashStretchPreset,
        startFrame: Int,
        endFrame: Int,
        intensity: Float,
        directionDeg: Float,
    ) {
        val layerIdx = _uiState.value.activeLayerIndex
        commitMutation(recordUndo = true, historyLabel = preset.label) { p ->
            val layers = p.layers.toMutableList()
            val layer = layers.getOrNull(layerIdx) ?: return@commitMutation p
            val nextFrames = SquashStretchEngine.applyPresetToFrames(
                frames = layer.frames,
                startFrame = startFrame,
                endFrame = endFrame,
                preset = preset,
                intensity = intensity,
                directionDeg = directionDeg,
            )
            layers[layerIdx] = layer.copy(frames = nextFrames)
            p.copy(layers = layers)
        }
        _uiState.update { it.copy(showSquashDialog = false) }
        showStatus("Applied ${preset.label} to F${startFrame + 1}–F${endFrame + 1}")
    }

    fun resetLayerTransformsInRange(startFrame: Int, endFrame: Int) {
        val layerIdx = _uiState.value.activeLayerIndex
        commitMutation(recordUndo = true, historyLabel = "Reset Transforms") { p ->
            val layers = p.layers.toMutableList()
            val layer = layers.getOrNull(layerIdx) ?: return@commitMutation p
            layers[layerIdx] = layer.copy(
                frames = SquashStretchEngine.resetTransformsInRange(layer.frames, startFrame, endFrame)
            )
            p.copy(layers = layers)
        }
        _uiState.update { it.copy(showSquashDialog = false) }
        showStatus("Reset transforms on F${startFrame + 1}–F${endFrame + 1}")
    }

    fun bakeCycleGuideLayer(
        preset: CyclePreset,
        stride: Float,
        bounce: Float,
        colorArgb: Long,
    ) {
        commitMutation(recordUndo = true, historyLabel = "${preset.label} Guide") { p ->
            val guideFrames = CycleGuideEngine.generateCycleFrames(
                preset = preset,
                frameCount = p.frameCount,
                stride = stride,
                bounce = bounce,
                colorArgb = colorArgb,
            )
            val newLayer = LayerData(
                name = "Guide: ${preset.label}",
                frames = guideFrames,
                opacity = 0.65f,
            )
            // Place guide below existing layers so users can draw right on top
            p.copy(layers = listOf(newLayer) + p.layers)
        }
        _uiState.update { it.copy(showCycleGuideDialog = false, activeLayerIndex = (_uiState.value.activeLayerIndex + 1).coerceAtLeast(1)) }
        showStatus("Added ${preset.label} cycle guide layer underneath")
    }

    fun bakeCelShadeLayer(
        mode: CelShadeMode,
        lightAngleDeg: Float,
        offsetNorm: Float,
        shadowColorArgb: Long,
        rimColorArgb: Long,
        opacity: Float,
    ) {
        val layerIdx = _uiState.value.activeLayerIndex
        commitMutation(recordUndo = true, historyLabel = mode.label) { p ->
            val src = p.layers.getOrNull(layerIdx) ?: return@commitMutation p
            val celLayer = CelShadeEngine.generateCelPassLayer(
                sourceLayer = src,
                mode = mode,
                lightAngleDeg = lightAngleDeg,
                offsetNorm = offsetNorm,
                shadowColorArgb = shadowColorArgb,
                rimColorArgb = rimColorArgb,
                passOpacity = opacity,
            )
            val updated = p.layers.toMutableList()
            updated.add((layerIdx + 1).coerceAtMost(updated.size), celLayer)
            p.copy(layers = updated)
        }
        _uiState.update { it.copy(showCelShadeDialog = false) }
        showStatus("Created clipped ${mode.label} layer!")
    }

    fun applyStrokeCleanup(
        entireLayer: Boolean,
        smoothPasses: Int,
        simplifyTolerance: Float,
        widthMultiplier: Float,
        taperOverride: Boolean?,
    ) {
        val state = _uiState.value
        val layerIdx = state.activeLayerIndex
        var count = 0
        commitMutation(recordUndo = true, historyLabel = "Stroke Cleanup") { p ->
            val layers = p.layers.toMutableList()
            val layer = layers.getOrNull(layerIdx) ?: return@commitMutation p
            val (next, stat) = StrokeCleanupEngine.cleanupLayer(
                layer = layer,
                onlyFrameIndex = if (entireLayer) null else state.currentFrameIndex,
                smoothPasses = smoothPasses,
                simplifyTolerance = simplifyTolerance,
                widthMultiplier = widthMultiplier,
                taperOverride = taperOverride,
            )
            count = stat
            layers[layerIdx] = next
            p.copy(layers = layers)
        }
        _uiState.update { it.copy(showStrokeCleanupDialog = false) }
        val scopeLabel = if (entireLayer) "layer" else "F${state.currentFrameIndex + 1}"
        showStatus(
            if (simplifyTolerance > 0f) "Cleaned $scopeLabel ($count redundant points removed)"
            else "Polished $count stroke(s) on $scopeLabel"
        )
    }

    fun applyTransitionOrShake(
        preset: TransitionPreset,
        startFrame: Int,
        durationFrames: Int,
        colorArgb: Long,
        intensity: Float,
    ) {
        if (preset == TransitionPreset.IMPACT_SHAKE) {
            commitMutation(recordUndo = true, historyLabel = "Impact Shake") { p ->
                val nextCam = TransitionEngine.generateImpactShakeKeyframes(
                    existing = p.cameraKeyframes,
                    totalFrameCount = p.frameCount,
                    startFrame = startFrame,
                    durationFrames = durationFrames,
                    intensity = intensity,
                )
                p.copy(cameraKeyframes = nextCam)
            }
            _uiState.update { it.copy(showTransitionsDialog = false, applyCameraPreview = true) }
            showStatus("Added camera hit shake at F${startFrame + 1}")
        } else {
            commitMutation(recordUndo = true, historyLabel = preset.label) { p ->
                val fxLayer = TransitionEngine.generateTransitionLayer(
                    preset = preset,
                    totalFrameCount = p.frameCount,
                    startFrame = startFrame,
                    durationFrames = durationFrames,
                    colorArgb = colorArgb,
                )
                p.copy(layers = p.layers + fxLayer)
            }
            _uiState.update { it.copy(showTransitionsDialog = false) }
            showStatus("Added ${preset.label} transition layer!")
        }
    }

    // --- AI Studio (Firebase AI Logic / Gemini) ---
    fun setShowAiStudioDialog(show: Boolean) {
        _uiState.update {
            it.copy(
                showAiStudioDialog = show,
                aiChatMinimized = if (show) false else it.aiChatMinimized,
                aiState = if (!show) AiStudioUiState.Idle else it.aiState,
            )
        }
    }

    fun minimizeAiChat() {
        _uiState.update {
            it.copy(
                showAiStudioDialog = false,
                aiChatMinimized = true,
            )
        }
    }

    fun restoreAiChatFromMinimized() {
        _uiState.update {
            it.copy(
                showAiStudioDialog = true,
                aiChatMinimized = false,
            )
        }
    }

    fun dismissMinimizedAiChat() {
        _uiState.update { it.copy(aiChatMinimized = false) }
    }

    fun stopAiChatTurn() {
        val job = aiChatJob
        aiChatJob = null
        val targetMsgId = activeLiveAiMsgId
        activeLiveAiMsgId = null
        pendingAiSteeringNotes.clear()
        job?.cancel()
        if (_uiState.value.aiArtistState.isRunning) {
            stopAiArtist()
        }
        _uiState.update { st ->
            val updatedMessages = if (targetMsgId != null) {
                st.aiChatMessages.map { msg ->
                    if (msg.id == targetMsgId) {
                        val stoppedBlocks = msg.toolBlocks.map { blk ->
                            if (blk.status == com.example.ai.AiToolCallStatus.RUNNING) {
                                blk.copy(
                                    status = com.example.ai.AiToolCallStatus.SKIPPED,
                                    summary = "Stopped by user",
                                )
                            } else blk
                        }
                        msg.copy(
                            text = "Generation stopped.",
                            toolBlocks = stoppedBlocks,
                            canRetry = true,
                        )
                    } else msg
                }
            } else st.aiChatMessages
            st.copy(
                aiChatMessages = updatedMessages,
                aiIsThinking = false,
                aiThinkingLabel = "",
            )
        }
        showStatus("Stopped AI generation")
    }

    fun setAiChatMode(mode: com.example.ai.AiChatMode) {
        EditorUiPrefs(getApplication()).saveAiChatMode(mode.name)
        _uiState.update { it.copy(aiChatMode = mode) }
    }

    fun setAiModel(option: com.example.ai.AiStudioModelOption) {
        val store = com.example.ai.AiProviderStore(getApplication())
        val updatedRegistry = store.selectActive(com.example.ai.AiDefaultProviders.GEMINI_ID, option.modelId)
        EditorUiPrefs(getApplication()).saveAiModelId(option.modelId)
        AiArtistRuntime.provider = com.example.ai.artist.FirebaseAiArtistProvider(selectedModelOption = option)
        _uiState.update {
            it.copy(
                selectedAiModel = option,
                aiProviderRegistry = updatedRegistry,
                aiArtistState = it.aiArtistState.copy(
                    capabilities = AiArtistRuntime.provider.capabilities,
                ),
            )
        }
        showStatus("AI model: ${option.displayName}")
    }

    fun setAiImageModel(option: com.example.ai.AiImageModelOption) {
        EditorUiPrefs(getApplication()).saveAiImageModelId(option.modelId)
        com.example.ai.AiImageStudioEngine.preferredModelOption = option
        _uiState.update { it.copy(selectedAiImageModel = option) }
        showStatus("Image model: ${option.displayName}")
    }

    fun setShowAiProviderSettings(show: Boolean) {
        val refreshed = if (show) {
            com.example.ai.AiProviderStore(getApplication()).loadRegistry()
        } else {
            _uiState.value.aiProviderRegistry
        }
        _uiState.update {
            it.copy(
                showAiProviderSettings = show,
                aiProviderRegistry = refreshed,
                aiProviderTestResult = if (!show) null else it.aiProviderTestResult,
                aiProviderFetchMessage = if (!show) null else it.aiProviderFetchMessage,
            )
        }
    }

    fun selectActiveAiProviderModel(providerId: String, modelId: String) {
        val store = com.example.ai.AiProviderStore(getApplication())
        val updated = store.selectActive(providerId, modelId)
        val activeProvider = updated.activeProvider
        val activeModel = updated.activeModel
        if (activeProvider.protocol == com.example.ai.AiProviderProtocol.FIREBASE_GEMINI) {
            val geminiOpt = com.example.ai.AiStudioModelOption.fromId(activeModel.id)
            EditorUiPrefs(getApplication()).saveAiModelId(geminiOpt.modelId)
            AiArtistRuntime.provider = com.example.ai.artist.FirebaseAiArtistProvider(selectedModelOption = geminiOpt)
            _uiState.update {
                it.copy(
                    aiProviderRegistry = updated,
                    selectedAiModel = geminiOpt,
                    aiArtistState = it.aiArtistState.copy(
                        capabilities = AiArtistRuntime.provider.capabilities,
                    ),
                )
            }
        } else {
            _uiState.update { it.copy(aiProviderRegistry = updated) }
        }
        showStatus("Active AI: ${activeProvider.name} · ${activeModel.displayName}")
    }

    fun saveAiProviderConfig(config: com.example.ai.AiProviderConfig, newApiKey: String?) {
        val store = com.example.ai.AiProviderStore(getApplication())
        if (config.protocol != com.example.ai.AiProviderProtocol.FIREBASE_GEMINI) {
            val urlCheck = com.example.ai.validateProviderBaseUrl(config.baseUrl)
            if (urlCheck.isFailure) {
                showStatus(urlCheck.exceptionOrNull()?.message ?: "Invalid provider URL")
                return
            }
        }
        if (!newApiKey.isNullOrBlank()) {
            store.saveApiKey(config.id, newApiKey)
        }
        val updated = store.upsertProvider(config)
        _uiState.update {
            it.copy(
                aiProviderRegistry = updated,
                aiProviderTestResult = null,
                aiProviderFetchMessage = null,
            )
        }
        showStatus("Saved ${config.name} settings")
    }

    fun clearAiProviderApiKey(providerId: String) {
        val store = com.example.ai.AiProviderStore(getApplication())
        store.clearApiKey(providerId)
        val updated = store.loadRegistry()
        _uiState.update { it.copy(aiProviderRegistry = updated, aiProviderTestResult = null) }
        showStatus("Removed API key")
    }

    fun resetBuiltInAiProvider(providerId: String) {
        val store = com.example.ai.AiProviderStore(getApplication())
        val updated = store.resetBuiltInProvider(providerId)
        _uiState.update {
            it.copy(
                aiProviderRegistry = updated,
                aiProviderTestResult = null,
                aiProviderFetchMessage = null,
            )
        }
        showStatus("Reset provider defaults")
    }

    fun deleteCustomAiProvider(providerId: String) {
        val store = com.example.ai.AiProviderStore(getApplication())
        val updated = store.deleteCustomProvider(providerId)
        _uiState.update {
            it.copy(
                aiProviderRegistry = updated,
                aiProviderTestResult = null,
                aiProviderFetchMessage = null,
            )
        }
        showStatus("Deleted custom provider")
    }

    fun setAiModelRoleAssignment(role: com.example.ai.AiModelRole, ref: com.example.ai.AiModelRoleRef?) {
        val store = com.example.ai.AiProviderStore(getApplication())
        val updated = store.saveRoleAssignment(role, ref)
        _uiState.update { it.copy(aiProviderRegistry = updated) }
        val resolved = updated.resolveForRole(role)
        showStatus("${role.shortLabel}: ${resolved.provider.name} · ${resolved.model.shortDisplayLabel}")
    }

    fun setAiImageGenMode(mode: com.example.ai.AiImageGenMode) {
        val store = com.example.ai.AiProviderStore(getApplication())
        val updated = store.saveImageGenMode(mode)
        _uiState.update { it.copy(aiProviderRegistry = updated) }
        showStatus(
            if (mode == com.example.ai.AiImageGenMode.AUTO) "Photo engine: Built-in Auto"
            else "Photo engine off — using Vision + Drawing"
        )
    }

    fun answerAiQuestionCard(message: AiChatMessage, selectedOption: String) {
        val answer = selectedOption.trim()
        if (answer.isEmpty()) return
        val card = message.questionCard ?: return
        if (card.isAnswered) return
        _uiState.update { st ->
            st.copy(
                aiChatMessages = st.aiChatMessages.map { m ->
                    if (m.id == message.id && m.questionCard != null) {
                        m.copy(
                            questionCard = m.questionCard.copy(
                                selectedOption = answer,
                                isAnswered = true,
                            )
                        )
                    } else m
                }
            )
        }
        sendAiChatMessage(
            prompt = "${card.title}: $answer",
            attachFrame = false,
        )
    }

    fun testAiProviderConnection(
        config: com.example.ai.AiProviderConfig,
        draftApiKey: String?,
        modelId: String,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(aiProviderTesting = true, aiProviderTestResult = null) }
            val store = com.example.ai.AiProviderStore(getApplication())
            val keyToUse = draftApiKey?.trim()?.takeIf { it.isNotEmpty() } ?: store.getApiKey(config.id)
            val result = com.example.ai.ExternalAiChatClient.testConnection(
                provider = config,
                apiKey = keyToUse,
                modelId = modelId,
            )
            _uiState.update { it.copy(aiProviderTesting = false, aiProviderTestResult = result) }
        }
    }

    fun fetchAiProviderModels(
        config: com.example.ai.AiProviderConfig,
        draftApiKey: String?,
        onFetched: (List<com.example.ai.AiProviderModelEntry>) -> Unit,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(aiProviderFetchingModels = true, aiProviderFetchMessage = null) }
            val store = com.example.ai.AiProviderStore(getApplication())
            val keyToUse = draftApiKey?.trim()?.takeIf { it.isNotEmpty() } ?: store.getApiKey(config.id)
            val result = com.example.ai.ExternalAiChatClient.fetchModels(
                provider = config,
                apiKey = keyToUse,
            )
            result.onSuccess { list ->
                onFetched(list)
                _uiState.update {
                    it.copy(
                        aiProviderFetchingModels = false,
                        aiProviderFetchMessage = "Fetched ${list.size} models from ${config.name}.",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        aiProviderFetchingModels = false,
                        aiProviderFetchMessage = err.localizedMessage?.take(120) ?: "Failed to fetch models.",
                    )
                }
            }
        }
    }

    fun clearAiProviderTransientStatus() {
        _uiState.update { it.copy(aiProviderTestResult = null, aiProviderFetchMessage = null) }
    }

    fun compactAiMemoryNow(silentIfNothing: Boolean = false) {
        val state = _uiState.value
        val projectId = state.project?.id ?: state.aiMemory.projectId.ifBlank { "default" }
        val result = com.example.ai.AiStudioMemoryManager.compactLocally(
            messages = state.aiChatMessages,
            currentMemory = state.aiMemory.copy(projectId = projectId),
            keepRecent = com.example.ai.AiStudioMemoryManager.KEEP_RECENT_MESSAGES,
        )
        if (result.compactedMessageCount == 0) {
            if (!silentIfNothing) showStatus("Chat is already compact!")
            return
        }
        val memDir = File(getApplication<Application>().filesDir, "ai_chat_memory")
        com.example.ai.AiStudioMemoryManager.save(memDir, result.updatedMemory)
        val divider = AiChatMessage(
            role = AiChatRole.ASSISTANT,
            text = "Compacted ${result.compactedMessageCount} turns into memory (saved ~${result.savedEstimatedTokens} tokens)",
            wasCompacted = true,
        )
        _uiState.update {
            it.copy(
                aiMemory = result.updatedMemory,
                aiChatMessages = listOf(divider) + result.keptRecentMessages,
            )
        }
        if (!silentIfNothing) showStatus("Compacted ${result.compactedMessageCount} messages into Memory")
    }

    fun clearAiMemory() {
        val projectId = _uiState.value.project?.id ?: _uiState.value.aiMemory.projectId.ifBlank { "default" }
        val memDir = File(getApplication<Application>().filesDir, "ai_chat_memory")
        com.example.ai.AiStudioMemoryManager.clear(memDir, projectId)
        _uiState.update {
            it.copy(aiMemory = com.example.ai.AiLongTermMemory(projectId = projectId))
        }
        showStatus("Cleared AI Studio memory")
    }

    fun executeAiPlanCard(plan: com.example.ai.AiPlanCardData) {
        // Mark the plan card as executed in chat history, switch to Draw mode, and launch autonomously.
        setAiChatMode(com.example.ai.AiChatMode.DRAW)
        _uiState.update { st ->
            st.copy(
                aiChatMessages = st.aiChatMessages.map { msg ->
                    if (msg.planCard?.objective == plan.objective && !msg.planCard.isPreFlightForDraw) {
                        msg.copy(planCard = msg.planCard.copy(isExecuted = true))
                    } else msg
                },
            )
        }
        val prompt = buildString {
            append("Execute this plan step by step on the canvas (inspect existing layers first and complete the work using tools): ")
            append(plan.objective)
            if (plan.steps.isNotEmpty()) {
                val pending = plan.steps.filter { !it.alreadyExists }
                if (pending.isNotEmpty()) {
                    append(". Stages: ")
                    append(pending.joinToString("; ") { "${it.index}) ${it.title} on ${it.targetLayer.ifBlank { "appropriate layer" }}" })
                }
            }
        }
        sendAiChatMessage(prompt, attachFrame = false)
    }

    fun retryAiChatMessage(message: AiChatMessage, compactFirst: Boolean) {
        val prompt = message.retryPrompt ?: return
        if (compactFirst) {
            compactAiMemoryNow(silentIfNothing = true)
        }
        sendAiChatMessage(prompt, message.retryAttachFrame)
    }

    fun clearAiChat() {
        aiChatJob?.cancel()
        aiChatJob = null
        activeLiveAiMsgId = null
        pendingAiSteeringNotes.clear()
        _uiState.update {
            it.copy(
                aiChatMessages = emptyList(),
                aiIsThinking = false,
                aiThinkingLabel = "",
            )
        }
    }

    fun sendAiChatMessage(prompt: String, attachFrame: Boolean) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return

        // Single unified input box: typing while the agent is running steers the active loop cleanly.
        if (_uiState.value.aiIsThinking) {
            pendingAiSteeringNotes.add(trimmed)
            val steeringMsg = AiChatMessage(
                role = AiChatRole.USER,
                text = trimmed,
                mode = _uiState.value.aiChatMode,
            )
            _uiState.update {
                it.copy(
                    aiChatMessages = it.aiChatMessages + steeringMsg,
                    aiThinkingLabel = "Steering queued · adapting next step…",
                )
            }
            return
        }

        val stateInitial = _uiState.value
        val project = stateInitial.project ?: return
        val chatMode = stateInitial.aiChatMode
        val activeProvider = stateInitial.aiProviderRegistry.activeProvider
        val activeProviderModel = stateInitial.aiProviderRegistry.activeModel
        val selectedModel = if (activeProvider.protocol == com.example.ai.AiProviderProtocol.FIREBASE_GEMINI) {
            com.example.ai.AiStudioModelOption.fromId(activeProviderModel.id)
        } else {
            stateInitial.selectedAiModel
        }
        val activeModelDisplayLabel = if (activeProvider.protocol == com.example.ai.AiProviderProtocol.FIREBASE_GEMINI) {
            selectedModel.shortName
        } else {
            "${activeProvider.name} · ${activeProviderModel.shortDisplayLabel}"
        }

        // Auto-compact older chat turns into persistent memory BEFORE hitting token limits.
        var autoCompacted = false
        if (com.example.ai.AiStudioMemoryManager.needsCompaction(stateInitial.aiChatMessages, stateInitial.aiMemory)) {
            compactAiMemoryNow(silentIfNothing = true)
            autoCompacted = true
        }

        val stateBefore = _uiState.value
        val initialFrameIdx = stateBefore.currentFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
        val recentHistory = stateBefore.aiChatMessages
        val activeMemory = stateBefore.aiMemory.copy(projectId = project.id)
        pendingAiSteeringNotes.clear()

        val userMessage = AiChatMessage(
            role = AiChatRole.USER,
            text = trimmed,
            mode = chatMode,
            attachedFrameLabel = if (attachFrame) "Frame F${initialFrameIdx + 1}" else null,
        )
        val liveMsgId = java.util.UUID.randomUUID().toString()
        val livePlaceholder = AiChatMessage(
            id = liveMsgId,
            role = AiChatRole.ASSISTANT,
            text = if (chatMode == com.example.ai.AiChatMode.PLAN) "Checking project & drafting plan…" else "Thinking…",
            mode = chatMode,
            toolBlocks = if (autoCompacted) {
                listOf(
                    com.example.ai.AiToolCallBlockItem(
                        toolName = "AUTO_COMPACT",
                        displayTitle = "Auto-Compact Memory",
                        category = "Memory",
                        status = com.example.ai.AiToolCallStatus.DONE,
                        summary = "Saved older turns into studio memory",
                    )
                )
            } else emptyList(),
            modelLabel = activeModelDisplayLabel,
        )

        _uiState.update {
            it.copy(
                aiChatMessages = it.aiChatMessages + userMessage + livePlaceholder,
                aiIsThinking = true,
                aiThinkingLabel = if (chatMode == com.example.ai.AiChatMode.PLAN) "Checking project & drafting plan…" else "Thinking…",
            )
        }

        fun updateLiveMessage(
            text: String? = null,
            thought: String? = null,
            blocks: List<com.example.ai.AiToolCallBlockItem>? = null,
            modelLabel: String? = null,
            planCard: com.example.ai.AiPlanCardData? = null,
            questionCard: com.example.ai.AiQuestionCardData? = null,
            visionPreviewPath: String? = null,
            thinkingLabel: String? = null,
        ) {
            _uiState.update { st ->
                st.copy(
                    aiChatMessages = st.aiChatMessages.map { msg ->
                        if (msg.id == liveMsgId) {
                            msg.copy(
                                text = text ?: msg.text,
                                thought = thought ?: msg.thought,
                                toolBlocks = blocks ?: msg.toolBlocks,
                                modelLabel = modelLabel ?: msg.modelLabel,
                                planCard = planCard ?: msg.planCard,
                                questionCard = questionCard ?: msg.questionCard,
                                visionPreviewPath = visionPreviewPath ?: msg.visionPreviewPath,
                            )
                        } else msg
                    },
                    aiThinkingLabel = thinkingLabel ?: st.aiThinkingLabel,
                )
            }
        }

        activeLiveAiMsgId = liveMsgId
        aiChatJob?.cancel()
        aiChatJob = viewModelScope.launch {
            var attachedBmp: Bitmap? = null
            var liveCanvasBmp: Bitmap? = null
            try {
                if (attachFrame) {
                    attachedBmp = withContext(Dispatchers.Default) {
                        val w = 512
                        val h = (w / project.aspectRatio.coerceIn(0.5f, 2f)).toInt().coerceIn(256, 768)
                        CanvasRenderer.renderProjectFrameToBitmap(
                            project = project,
                            frameIndex = initialFrameIdx,
                            width = w,
                            height = h,
                            includeOnionSkin = false,
                            includeGrid = false,
                            applyCamera = true,
                        )
                    }
                }

                val registryNow = stateInitial.aiProviderRegistry
                val storeForKeys = com.example.ai.AiProviderStore(getApplication())
                val hasImageGen = registryNow.hasReadyImageGenerator()
                val visionRoleTarget = registryNow.resolveForRole(com.example.ai.AiModelRole.VISION)
                val reasoningRoleTarget = registryNow.resolveForRole(com.example.ai.AiModelRole.REASONING)
                val drawingRoleTarget = registryNow.resolveForRole(com.example.ai.AiModelRole.DRAWING)
                val hasLiveVisionCapable = visionRoleTarget.provider.supportsVision && visionRoleTarget.model.supportsVision && registryNow.isReady(visionRoleTarget.provider)
                val attachInitialLiveCanvas = com.example.ai.AiAgentQualityPolicy.shouldAttachInitialCanvas(
                    project = project,
                    hasUserAttachment = attachedBmp != null,
                    hasVisionCapable = hasLiveVisionCapable,
                )
                if (attachInitialLiveCanvas) {
                    liveCanvasBmp = withContext(Dispatchers.Default) {
                        runCatching {
                            val w = 512
                            val h = (w / project.aspectRatio.coerceIn(0.5f, 2f)).toInt().coerceIn(256, 768)
                            CanvasRenderer.renderProjectFrameToBitmap(
                                project = project,
                                frameIndex = initialFrameIdx,
                                width = w,
                                height = h,
                                includeOnionSkin = false,
                                includeGrid = false,
                                applyCamera = true,
                            )
                        }.getOrNull()
                    }
                }

                val allToolBlocks = mutableListOf<com.example.ai.AiToolCallBlockItem>()
                val allBadges = mutableListOf<com.example.ai.AiToolExecutionBadge>()
                val stepObservations = mutableListOf<String>()
                val collectedThoughts = mutableListOf<String>()
                val collectedAchieved = mutableListOf<String>()
                val collectedNextSteps = mutableListOf<String>()
                val extraErrorTexts = mutableListOf<String>()
                var latestPlanCard: com.example.ai.AiPlanCardData? = null
                var latestQuestionCard: com.example.ai.AiQuestionCardData? = null
                var latestVisionPreviewPath: String? = null
                var finalReply = ""
                var usedLabel = activeModelDisplayLabel
                var nudgedToExecutePlan = false
                var consecutiveNoProgressSteps = 0
                var generatedImagePath: String? = null
                var generatedFramePaths: List<String> = emptyList()
                var generatedIsCutout = false
                var generatedTitle = ""
                var generatedFps = project.fps
                var requestedExportFormat: String? = null
                var createdArtwork = false
                var imageGenFailedThisRun = false
                var forcedMediaFallbackContinues = 0
                var pendingReviewVideoBytes: ByteArray? = null
                var pendingReviewContactBmp: Bitmap? = null
                var reviewCyclesDone = 0
                var forcedQualityRetries = 0
                var forceVisionNextStep = false

                if (autoCompacted) {
                    allToolBlocks.add(
                        com.example.ai.AiToolCallBlockItem(
                            toolName = "AUTO_COMPACT",
                            displayTitle = "Auto-Compact Memory",
                            category = "Memory",
                            status = com.example.ai.AiToolCallStatus.DONE,
                            summary = "Compacted older turns into studio memory",
                            detailLines = listOf("Compactions: ${activeMemory.compactionCount}"),
                        )
                    )
                }

                // Open-ended autonomous loop in DRAW mode: keeps working until task is verified complete,
                // the agent asks the user a question, the user taps Stop, or 4 straight steps stall with zero mutations.
                var step = 0
                while (true) {
                    step++
                    val effectiveHasImageGen = hasImageGen && !imageGenFailedThisRun
                    val curProject = _uiState.value.project ?: project
                    val curFrameIdx = _uiState.value.currentFrameIndex.coerceIn(0, (curProject.frameCount - 1).coerceAtLeast(0))
                    val curLayerIdx = _uiState.value.activeLayerIndex.coerceIn(0, (curProject.layers.size - 1).coerceAtLeast(0))
                    val curActiveLayerName = curProject.layers.getOrNull(curLayerIdx)?.name ?: "Layer 1"
                    val stInv = _uiState.value
                    val activeHex = "#%06X".format(stInv.brushColorArgb and 0xFFFFFFL)
                    val endHex = "#%06X".format(stInv.gradientEndColorArgb and 0xFFFFFFL)
                    val liveToolSummary = "ACTIVE_DESK: tool=${stInv.activeTool.name}, brush=${stInv.brushStyle.name} " +
                        "(size=${"%.3f".format(stInv.brushSizeNorm)}, alpha=${(stInv.brushOpacity * 100).toInt()}%, " +
                        "stab=${"%.2f".format(stInv.brushStabilizer)}, sym=${curProject.symmetryMode.name}, " +
                        "tuning=sp:${"%.2f".format(stInv.brushTuning.spacing)}/jit:${"%.2f".format(stInv.brushTuning.jitter)}/" +
                        "tap:${"%.2f".format(stInv.brushTuning.taper)}/pr:${"%.2f".format(stInv.brushTuning.pressureResponse)}/" +
                        "fl:${"%.2f".format(stInv.brushTuning.flow)}), color=$activeHex, " +
                        "grad=${stInv.gradientStyle.name}($endHex), fill=${stInv.fillMode.name}, " +
                        "selected=${currentSelectionIds(stInv).size}, clipboard=${copiedElements.size}, " +
                        "playing=${stInv.isPlaying}, loop=${stInv.isLooping}."
                    val canvasInventory = com.example.ai.AiStudioMemoryManager.buildCompactCanvasInventory(
                        project = curProject,
                        currentFrameIndex = curFrameIdx,
                        activeLayerIndex = curLayerIdx,
                        symbols = stInv.symbols,
                    ) + "\n" + liveToolSummary
                    val memoryContext = com.example.ai.AiStudioMemoryManager.buildPromptMemoryBlock(activeMemory, trimmed)
                    val projectSummary = "title=\"${curProject.title}\", frames=${curProject.frameCount}, fps=${curProject.fps}, " +
                        "layers=${curProject.layers.size} (active=\"$curActiveLayerName\"), currentFrame=F${curFrameIdx + 1}, " +
                        "aspect=${"%.2f".format(curProject.aspectRatio)}"

                    val stepSteering = synchronized(pendingAiSteeringNotes) {
                        if (pendingAiSteeringNotes.isEmpty()) emptyList()
                        else pendingAiSteeringNotes.toList().also { pendingAiSteeringNotes.clear() }
                    }

                    // Route each step to the configured specialized role model (Reasoning, Vision, Drawing)
                    val hasPendingReviewMedia = pendingReviewVideoBytes != null || pendingReviewContactBmp != null
                    val stepTarget = when {
                        hasPendingReviewMedia || (forceVisionNextStep && hasLiveVisionCapable && liveCanvasBmp != null) -> visionRoleTarget
                        chatMode == com.example.ai.AiChatMode.PLAN || step == 1 -> reasoningRoleTarget
                        liveCanvasBmp != null && hasLiveVisionCapable && step % 2 == 0 -> visionRoleTarget
                        else -> drawingRoleTarget
                    }
                    val stepProvider = stepTarget.provider
                    val stepModel = stepTarget.model
                    val stepGeminiOpt = if (stepProvider.protocol == com.example.ai.AiProviderProtocol.FIREBASE_GEMINI) {
                        com.example.ai.AiStudioModelOption.fromId(stepModel.id)
                    } else selectedModel
                    val stepExternalKey = if (stepProvider.protocol != com.example.ai.AiProviderProtocol.FIREBASE_GEMINI) {
                        storeForKeys.getApiKey(stepProvider.id)
                    } else ""
                    val stepVideoToAttach = if (stepProvider.protocol == com.example.ai.AiProviderProtocol.FIREBASE_GEMINI) {
                        pendingReviewVideoBytes
                    } else null
                    val stepImageToAttach = when {
                        stepVideoToAttach != null -> null
                        pendingReviewContactBmp != null && stepProvider.supportsVision && stepModel.supportsVision -> pendingReviewContactBmp
                        step == 1 -> attachedBmp ?: if (stepProvider.supportsVision && stepModel.supportsVision) liveCanvasBmp else null
                        hasLiveVisionCapable && stepProvider.supportsVision && stepModel.supportsVision -> liveCanvasBmp
                        else -> null
                    }
                    val isLiveCanvasCheck = (step > 1 && stepImageToAttach != null) ||
                        (step == 1 && attachedBmp == null && stepImageToAttach != null) ||
                        stepVideoToAttach != null
                    forceVisionNextStep = false

                    val roleBadge = when {
                        isLiveCanvasCheck -> "Vision"
                        step == 1 -> "Reasoning"
                        else -> "Drawing"
                    }
                    updateLiveMessage(
                        text = if (step == 1) {
                            if (chatMode == com.example.ai.AiChatMode.PLAN) "Checking canvas & drafting plan…" else "Thinking through your request…"
                        } else if (isLiveCanvasCheck) {
                            "Step $step ($roleBadge): inspecting live canvas & refining…"
                        } else {
                            "Step $step ($roleBadge): building scene…"
                        },
                        thinkingLabel = if (step == 1) "Thinking…" else "Step $step · $roleBadge…",
                    )

                    var stepRetryCount = 0
                    var lastRetryReason = ""
                    val retryBlockTag = "RETRY_BACKOFF_STEP_$step"
                    val turn = com.example.ai.AiRetryPolicy.executeWithPacingAndRetry(
                        pacer = aiRequestPacer,
                        maxRetries = com.example.ai.AiRetryPolicy.MAX_TRANSIENT_RETRIES,
                        onPacing = { waitMs ->
                            val waitSec = ((waitMs + 999L) / 1000L).coerceAtLeast(1L)
                            updateLiveMessage(
                                text = if (step == 1) "Spacing request (${waitSec}s)…" else "Step $step: spacing next request (${waitSec}s)…",
                                thinkingLabel = "Spacing requests (${waitSec}s)…",
                            )
                        },
                        onRetry = { ev ->
                            stepRetryCount = ev.attempt
                            lastRetryReason = ev.reason
                            val totalSec = ((ev.delayMs + 999L) / 1000L).coerceAtLeast(1L)
                            val retryItem = com.example.ai.AiToolCallBlockItem(
                                toolName = retryBlockTag,
                                displayTitle = "Auto-Retry ${ev.attempt}/${ev.maxRetries}",
                                category = "Recovery",
                                status = com.example.ai.AiToolCallStatus.RUNNING,
                                summary = "Waiting ${totalSec}s · ${ev.reason.take(90)}",
                                detailLines = listOf(
                                    "Attempt ${ev.attempt} of ${ev.maxRetries} (${if (ev.isRateLimit) "rate limit" else "transient error"})",
                                    ev.reason,
                                ),
                            )
                            val existingIdx = allToolBlocks.indexOfFirst { it.toolName == retryBlockTag }
                            if (existingIdx >= 0) allToolBlocks[existingIdx] = retryItem else allToolBlocks.add(retryItem)
                            updateLiveMessage(
                                text = "Temporary error: ${ev.reason}\nRetrying in ${totalSec}s (${ev.attempt}/${ev.maxRetries})…",
                                blocks = allToolBlocks.toList(),
                                thinkingLabel = "Retrying ${ev.attempt}/${ev.maxRetries} in ${totalSec}s…",
                            )
                        },
                        sleeper = { totalWaitMs ->
                            var remainingMs = totalWaitMs
                            while (remainingMs > 0L) {
                                val chunkMs = remainingMs.coerceAtMost(1_000L)
                                kotlinx.coroutines.delay(chunkMs)
                                remainingMs -= chunkMs
                                if (remainingMs > 0L && stepRetryCount > 0) {
                                    val secLeft = ((remainingMs + 999L) / 1000L).coerceAtLeast(1L)
                                    val existingIdx = allToolBlocks.indexOfFirst { it.toolName == retryBlockTag }
                                    if (existingIdx >= 0) {
                                        allToolBlocks[existingIdx] = allToolBlocks[existingIdx].copy(
                                            summary = "Waiting ${secLeft}s · ${lastRetryReason.take(90)}",
                                        )
                                    }
                                    updateLiveMessage(
                                        text = "Temporary error: $lastRetryReason\nRetrying in ${secLeft}s ($stepRetryCount/${com.example.ai.AiRetryPolicy.MAX_TRANSIENT_RETRIES})…",
                                        blocks = allToolBlocks.toList(),
                                        thinkingLabel = "Retrying $stepRetryCount/${com.example.ai.AiRetryPolicy.MAX_TRANSIENT_RETRIES} in ${secLeft}s…",
                                    )
                                }
                            }
                        },
                    ) { attemptIdx ->
                        if (attemptIdx > 0) {
                            updateLiveMessage(
                                text = "Step $step: sending retry $attemptIdx/${com.example.ai.AiRetryPolicy.MAX_TRANSIENT_RETRIES}…",
                                thinkingLabel = "Retrying $attemptIdx/${com.example.ai.AiRetryPolicy.MAX_TRANSIENT_RETRIES}…",
                            )
                        }
                        if (stepProvider.protocol == com.example.ai.AiProviderProtocol.FIREBASE_GEMINI) {
                            AiAnimationAgent.runDirectorTurn(
                                userMessage = trimmed,
                                recentHistory = recentHistory,
                                projectSummary = projectSummary,
                                attachedFrameBitmap = stepImageToAttach,
                                selectedModel = stepGeminiOpt,
                                chatMode = chatMode,
                                memoryContext = memoryContext,
                                canvasInventory = canvasInventory,
                                stepObservations = stepObservations,
                                userSteeringNotes = stepSteering,
                                stepIndex = step,
                                hasImageGen = effectiveHasImageGen,
                                isLiveVisionAttachment = isLiveCanvasCheck,
                                attachedVideoBytes = stepVideoToAttach,
                                attachedVideoMime = "video/mp4",
                            )
                        } else {
                            com.example.ai.ExternalAiChatClient.runDirectorTurn(
                                provider = stepProvider,
                                model = stepModel,
                                apiKey = stepExternalKey,
                                userMessage = trimmed,
                                recentHistory = recentHistory,
                                canvasInventory = canvasInventory,
                                memoryContext = memoryContext,
                                chatMode = chatMode,
                                attachedFrameBitmap = stepImageToAttach,
                                stepObservations = stepObservations,
                                userSteeringNotes = stepSteering,
                                stepIndex = step,
                                hasImageGen = effectiveHasImageGen,
                                isLiveVisionAttachment = isLiveCanvasCheck,
                            )
                        }
                    }

                    // Consume pending review media once sent to the vision model.
                    if (pendingReviewVideoBytes != null || pendingReviewContactBmp != null) {
                        pendingReviewVideoBytes = null
                        pendingReviewContactBmp?.recycle()
                        pendingReviewContactBmp = null
                    }

                    if (stepRetryCount > 0) {
                        val existingIdx = allToolBlocks.indexOfFirst { it.toolName == retryBlockTag }
                        if (existingIdx >= 0) {
                            allToolBlocks[existingIdx] = allToolBlocks[existingIdx].copy(
                                displayTitle = "Recovered (retry $stepRetryCount/${com.example.ai.AiRetryPolicy.MAX_TRANSIENT_RETRIES})",
                                status = com.example.ai.AiToolCallStatus.DONE,
                                summary = "Succeeded after $stepRetryCount retr${if (stepRetryCount == 1) "y" else "ies"}",
                            )
                            updateLiveMessage(blocks = allToolBlocks.toList())
                        }
                    }

                    usedLabel = turn.modelLabel.ifBlank { activeModelDisplayLabel }
                    if (turn.thought.isNotBlank()) {
                        collectedThoughts.add(
                            if (step == 1 && turn.isDone && turn.toolCalls.isEmpty()) turn.thought
                            else if (chatMode == com.example.ai.AiChatMode.DRAW && (step > 1 || !turn.isDone)) "Step $step ($roleBadge): ${turn.thought}"
                            else turn.thought
                        )
                    }
                    if (turn.reply.isNotBlank()) {
                        finalReply = turn.reply
                    }
                    collectedAchieved.addAll(turn.achievedSummary)
                    collectedNextSteps.addAll(turn.nextStepsSummary)
                    if (turn.planCard != null && (chatMode == com.example.ai.AiChatMode.PLAN || turn.intent != "CHAT")) {
                        latestPlanCard = turn.planCard
                    }
                    if (turn.questionCard != null) {
                        latestQuestionCard = turn.questionCard
                        break
                    }

                    // Casual chat / Q&A: finish cleanly without noisy fake tool cards.
                    if (step == 1 && turn.intent == "CHAT" && turn.toolCalls.isEmpty() && turn.planCard == null) {
                        break
                    }

                    // Read-only Plan mode always finishes after step 1.
                    if (chatMode == com.example.ai.AiChatMode.PLAN) {
                        break
                    }

                    // Guard against models that output a plan card in Draw mode and stop without calling tools.
                    if (turn.toolCalls.isEmpty()) {
                        consecutiveNoProgressSteps++
                        if (turn.planCard != null && !nudgedToExecutePlan) {
                            nudgedToExecutePlan = true
                            stepObservations.add(
                                "You outlined a plan (${turn.planCard.objective}) but emitted tools=[]. " +
                                    "You are in MODE=DRAW. Execute step 1 right now using concrete JSON tool objects in tools[], " +
                                    "or set intent=\"DONE\" and done=true if no canvas change is needed."
                            )
                            updateLiveMessage(
                                thought = collectedThoughts.joinToString("\n"),
                                text = "Starting execution of planned steps…",
                                planCard = latestPlanCard,
                                modelLabel = usedLabel,
                            )
                            continue
                        }
                        break
                    }

                    // Execute live tool batch and show progress blocks immediately.
                    updateLiveMessage(
                        text = "Running ${turn.toolCalls.size} action${if (turn.toolCalls.size == 1) "" else "s"}…",
                        thought = collectedThoughts.joinToString("\n"),
                        blocks = allToolBlocks + turn.toolCalls.map { call ->
                            com.example.ai.AiToolCallBlockItem(
                                toolName = call.tool.name,
                                displayTitle = call.layerName.ifBlank { call.assetName.ifBlank { call.tool.label } },
                                category = "Tool",
                                status = com.example.ai.AiToolCallStatus.RUNNING,
                                summary = "Running ${call.tool.label}…",
                            )
                        },
                        modelLabel = usedLabel,
                        planCard = latestPlanCard,
                        thinkingLabel = "Applying step $step tools…",
                    )

                    val stBeforeExec = _uiState.value
                    val liveSamplerBmp = liveCanvasBmp
                    val eyedropperSampler: (Float, Float) -> Long? = { nx, ny ->
                        runCatching {
                            val bmp = liveSamplerBmp ?: CanvasRenderer.renderProjectFrameToBitmap(
                                project = curProject,
                                frameIndex = curFrameIdx,
                                width = 256,
                                height = (256 / curProject.aspectRatio.coerceIn(0.5f, 2f)).toInt().coerceIn(128, 384),
                                includeOnionSkin = false,
                                includeGrid = false,
                                applyCamera = true,
                            )
                            val px = (nx * (bmp.width - 1)).toInt().coerceIn(0, bmp.width - 1)
                            val py = (ny * (bmp.height - 1)).toInt().coerceIn(0, bmp.height - 1)
                            val c = bmp.getPixel(px, py).toLong() and 0xFFFFFFFFL
                            if (liveSamplerBmp == null) bmp.recycle()
                            c
                        }.getOrNull()
                    }
                    val execCtx = com.example.ai.AiToolEditorContext(
                        selectedElementIds = currentSelectionIds(stBeforeExec),
                        clipboardElements = copiedElements,
                        activeBrushStyle = stBeforeExec.brushStyle,
                        activeBrushColorArgb = stBeforeExec.brushColorArgb,
                        activeBrushSizeNorm = stBeforeExec.brushSizeNorm,
                        activeBrushOpacity = stBeforeExec.brushOpacity,
                        activeBrushTuning = stBeforeExec.brushTuning,
                        activeStabilizer = stBeforeExec.brushStabilizer,
                        activeSymmetry = curProject.symmetryMode,
                        activeTool = stBeforeExec.activeTool,
                        activeGradientStyle = stBeforeExec.gradientStyle,
                        activeGradientEndColorArgb = stBeforeExec.gradientEndColorArgb,
                        activeFillMode = stBeforeExec.fillMode,
                        rasterCutoutDir = repository.fillsDir,
                        eyedropperColorSampler = eyedropperSampler,
                        availableSymbols = stBeforeExec.symbols,
                    )
                    val execStartMs = System.currentTimeMillis()
                    val outcome = withContext(Dispatchers.Default) {
                        AiToolExecutor.executeBatch(
                            initialProject = curProject,
                            currentFrameIndex = curFrameIdx,
                            activeLayerIndex = curLayerIdx,
                            calls = turn.toolCalls,
                            editorContext = execCtx,
                        )
                    }
                    val execDurMs = (System.currentTimeMillis() - execStartMs).coerceAtLeast(1L)

                    val projectMutated = outcome.updatedProject != curProject
                    if (projectMutated) {
                        commitMutation(recordUndo = true, historyLabel = "AI Agent Step $step") { outcome.updatedProject }
                        _uiState.update { st ->
                            val nextFrameCount = outcome.updatedProject.frameCount.coerceAtLeast(1)
                            val nextLayerCount = outcome.updatedProject.layers.size.coerceAtLeast(1)
                            st.copy(
                                currentFrameIndex = (outcome.shouldJumpToFrame ?: st.currentFrameIndex).coerceIn(0, nextFrameCount - 1),
                                activeLayerIndex = (outcome.activeLayerHint ?: st.activeLayerIndex).coerceIn(0, nextLayerCount - 1),
                            )
                        }
                    } else if (outcome.activeLayerHint != null || outcome.shouldJumpToFrame != null) {
                        val count = curProject.layers.size.coerceAtLeast(1)
                        val fCount = curProject.frameCount.coerceAtLeast(1)
                        _uiState.update { st ->
                            st.copy(
                                activeLayerIndex = (outcome.activeLayerHint ?: st.activeLayerIndex).coerceIn(0, count - 1),
                                currentFrameIndex = (outcome.shouldJumpToFrame ?: st.currentFrameIndex).coerceIn(0, fCount - 1),
                            )
                        }
                    }

                    // Sync real human-parity interactive state (selection, lasso marquee, clipboard, brush/tuning, colors)
                    if (outcome.selectedElementIds != null) {
                        val sel = outcome.selectedElementIds
                        _uiState.update { st ->
                            st.copy(
                                selectedElementId = if (sel.size == 1) sel.first() else null,
                                selectedElementIds = if (sel.size > 1) sel else emptySet(),
                                selectedLassoPolygon = outcome.selectedLassoPolygon ?: if (sel.isEmpty()) emptyList() else st.selectedLassoPolygon,
                            )
                        }
                    }
                    if (outcome.copiedElements != null) {
                        copiedElements = outcome.copiedElements
                        _uiState.update { it.copy(hasCopiedElements = copiedElements.isNotEmpty()) }
                    }
                    outcome.brushUpdate?.let { bu ->
                        _uiState.update { st ->
                            st.copy(
                                activeTool = bu.activeTool ?: st.activeTool,
                                brushStyle = bu.brushStyle ?: st.brushStyle,
                                brushSizeNorm = bu.brushSizeNorm ?: st.brushSizeNorm,
                                brushOpacity = bu.brushOpacity ?: st.brushOpacity,
                                brushColorArgb = bu.brushColorArgb ?: st.brushColorArgb,
                                brushStabilizer = bu.brushStabilizer ?: st.brushStabilizer,
                                fillMode = bu.fillMode ?: st.fillMode,
                                brushTuning = bu.brushTuning ?: st.brushTuning,
                                gradientStyle = bu.gradientStyle ?: st.gradientStyle,
                                gradientEndColorArgb = bu.gradientEndColorArgb ?: st.gradientEndColorArgb,
                            )
                        }
                        bu.symmetryMode?.let { nextSym ->
                            commitMutation(recordUndo = false) { p -> p.copy(symmetryMode = nextSym) }
                        }
                    }
                    outcome.colorUpdate?.let { cu ->
                        _uiState.update { st ->
                            st.copy(
                                brushColorArgb = cu.brushColorArgb ?: st.brushColorArgb,
                                gradientEndColorArgb = cu.gradientEndColorArgb ?: st.gradientEndColorArgb,
                                gradientStyle = cu.gradientStyle ?: st.gradientStyle,
                            )
                        }
                    }
                    outcome.playbackCommand?.let { cmd ->
                        when (cmd.action) {
                            "PLAY" -> if (!_uiState.value.isPlaying) startPlayback()
                            "PAUSE", "STOP" -> stopPlayback()
                            "JUMP_FRAME" -> cmd.frameIndex?.let { selectFrame(it) }
                            "TOGGLE_LOOP" -> _uiState.update { it.copy(isLooping = cmd.enabled ?: !it.isLooping) }
                            "TOGGLE_ONION" -> commitMutation(recordUndo = false) { p ->
                                p.copy(onionSkin = p.onionSkin.copy(enabled = cmd.enabled ?: !p.onionSkin.enabled))
                            }
                            "TOGGLE_CAMERA_PREVIEW" -> _uiState.update { it.copy(applyCameraPreview = cmd.enabled ?: !it.applyCameraPreview) }
                        }
                    }

                    if (outcome.newSymbols.isNotEmpty()) {
                        val updatedSymbols = _uiState.value.symbols + outcome.newSymbols
                        repository.saveSymbols(updatedSymbols)
                        _uiState.update { it.copy(symbols = updatedSymbols) }
                    }

                    outcome.newPalettes.forEach { (paletteName, paletteColors) ->
                        savePaletteSet(paletteName, paletteColors)
                        applyPaletteSet(paletteColors)
                    }

                    if (turn.toolCalls.any { it.tool == AiToolKind.CREATE_PRODUCTION || it.tool == AiToolKind.DRAW_ARTWORK }) {
                        createdArtwork = true
                    }
                    if (!outcome.requestedExportFormat.isNullOrBlank()) {
                        requestedExportFormat = outcome.requestedExportFormat
                    }

                    allBadges.addAll(outcome.badges)
                    val perToolDurMs = if (outcome.badges.isNotEmpty()) (execDurMs / outcome.badges.size).coerceAtLeast(1L) else 0L
                    allToolBlocks.addAll(outcome.badges.map { it.toToolCallBlock().copy(durationMs = perToolDurMs) })

                    var mediaFailedThisStep = false
                    var generatedAnyMediaThisStep = false
                    var fallbackMutatedThisStep = false
                    var mediaFallbackObs = ""

                    if (effectiveHasImageGen && outcome.mediaRequestsToGenerate.isNotEmpty()) {
                        updateLiveMessage(
                            text = "Rendering AI artwork (${outcome.mediaRequestsToGenerate.size})…",
                            thought = collectedThoughts.joinToString("\n"),
                            blocks = allToolBlocks + com.example.ai.AiToolCallBlockItem(
                                toolName = "GENERATE_IMAGE_ASSET",
                                displayTitle = "Render AI Media",
                                category = "Media",
                                status = com.example.ai.AiToolCallStatus.RUNNING,
                                summary = "Generating via ${_uiState.value.selectedAiImageModel.shortName}…",
                            ),
                            modelLabel = usedLabel,
                            planCard = latestPlanCard,
                        )
                        val mediaStartMs = System.currentTimeMillis()
                        val mediaResult = executeAiMediaRequests(
                            requests = outcome.mediaRequestsToGenerate,
                            projectAspectRatio = outcome.updatedProject.aspectRatio,
                            attachedFrameBitmap = attachedBmp,
                        )
                        val mediaDurMs = (System.currentTimeMillis() - mediaStartMs).coerceAtLeast(1L)
                        generatedAnyMediaThisStep = mediaResult.primaryImagePath != null || mediaResult.framePaths.isNotEmpty()
                        if (generatedAnyMediaThisStep) {
                            generatedImagePath = mediaResult.primaryImagePath
                            generatedFramePaths = mediaResult.framePaths
                            generatedIsCutout = mediaResult.isCutout
                            generatedTitle = mediaResult.title
                            generatedFps = mediaResult.fps
                        }
                        allBadges.addAll(mediaResult.badges)
                        val perMediaDur = if (mediaResult.badges.isNotEmpty()) (mediaDurMs / mediaResult.badges.size).coerceAtLeast(1L) else mediaDurMs
                        allToolBlocks.addAll(mediaResult.badges.map { it.toToolCallBlock().copy(durationMs = perMediaDur) })

                        if (mediaResult.errors.isNotEmpty() || !generatedAnyMediaThisStep) {
                            mediaFailedThisStep = true
                            imageGenFailedThisRun = true
                            val fb = applyAiMediaDrawingFallback(
                                currentProject = _uiState.value.project ?: outcome.updatedProject,
                                currentFrameIndex = curFrameIdx,
                                activeLayerIndex = curLayerIdx,
                                failedRequests = outcome.mediaRequestsToGenerate,
                                editorContext = execCtx,
                                errorReasons = mediaResult.errors,
                                disabledMode = false,
                            )
                            if (fb.mutatedProject) {
                                fallbackMutatedThisStep = true
                                createdArtwork = true
                                allBadges.addAll(fb.badges)
                                allToolBlocks.addAll(fb.badges.map { it.toToolCallBlock() })
                            }
                            allToolBlocks.add(fb.block)
                            mediaFallbackObs = fb.observation
                        }
                    } else if (!effectiveHasImageGen && outcome.mediaRequestsToGenerate.isNotEmpty()) {
                        mediaFailedThisStep = true
                        val fb = applyAiMediaDrawingFallback(
                            currentProject = _uiState.value.project ?: outcome.updatedProject,
                            currentFrameIndex = curFrameIdx,
                            activeLayerIndex = curLayerIdx,
                            failedRequests = outcome.mediaRequestsToGenerate,
                            editorContext = execCtx,
                            errorReasons = listOf("Image generation is disabled or failed earlier in this run"),
                            disabledMode = true,
                        )
                        if (fb.mutatedProject) {
                            fallbackMutatedThisStep = true
                            createdArtwork = true
                            allBadges.addAll(fb.badges)
                            allToolBlocks.addAll(fb.badges.map { it.toToolCallBlock() })
                        }
                        allToolBlocks.add(fb.block)
                        mediaFallbackObs = fb.observation
                    }

                    val interactiveChanged = outcome.selectedElementIds != null ||
                        outcome.copiedElements != null ||
                        outcome.brushUpdate != null ||
                        outcome.colorUpdate != null ||
                        outcome.playbackCommand != null
                    if (projectMutated || interactiveChanged || generatedAnyMediaThisStep || fallbackMutatedThisStep) {
                        consecutiveNoProgressSteps = 0
                    } else {
                        consecutiveNoProgressSteps++
                    }

                    // Render live canvas snapshot after mutations so BOTH the user and the Vision model see what was drawn!
                    val updatedProjectNow = _uiState.value.project ?: outcome.updatedProject
                    if (projectMutated || fallbackMutatedThisStep) {
                        val previewFrameIdx = _uiState.value.currentFrameIndex.coerceIn(0, (updatedProjectNow.frameCount - 1).coerceAtLeast(0))
                        val renderedPair = withContext(Dispatchers.Default) {
                            runCatching {
                                val w = 512
                                val h = (w / updatedProjectNow.aspectRatio.coerceIn(0.5f, 2f)).toInt().coerceIn(256, 768)
                                val bmp = CanvasRenderer.renderProjectFrameToBitmap(
                                    project = updatedProjectNow,
                                    frameIndex = previewFrameIdx,
                                    width = w,
                                    height = h,
                                    includeOnionSkin = false,
                                    includeGrid = false,
                                    applyCamera = true,
                                )
                                val previewFile = File(getApplication<Application>().cacheDir, "ai_live_preview_${liveMsgId.take(8)}.jpg")
                                previewFile.outputStream().use { out ->
                                    bmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
                                }
                                bmp to previewFile.absolutePath
                            }.getOrNull()
                        }
                        if (renderedPair != null) {
                            liveCanvasBmp?.recycle()
                            liveCanvasBmp = renderedPair.first
                            latestVisionPreviewPath = renderedPair.second
                        }
                    }

                    // Build concise observation for the next step so the agent verifies its own work.
                    val badgeSummary = outcome.badges.joinToString("; ") { b ->
                        val okTag = if (b.succeeded) "OK" else "FAIL"
                        "[$okTag] ${b.title}: ${b.detail}"
                    }.ifBlank { "No tool mutations occurred." }
                    val sparseDrawWarnings = com.example.ai.AiAgentQualityPolicy.buildSparseDrawWarnings(
                        com.example.ai.AiAgentQualityPolicy.detectSparseDrawCalls(turn.toolCalls)
                    )
                    val imageFallbackNote = mediaFallbackObs
                    val bgHexNow = "#%06X".format(updatedProjectNow.backgroundColorArgb and 0xFFFFFFL)
                    val layerListNow = updatedProjectNow.layers.joinToString(",") { layer ->
                        "${layer.name}(${layer.blendMode.name.lowercase()},${(layer.opacity * 100).toInt()}%)"
                    }
                    val visionNote = if (hasLiveVisionCapable && liveCanvasBmp != null) {
                        "Live rendered canvas preview is attached on next Vision step."
                    } else ""
                    val stNow = _uiState.value
                    val selCountNow = currentSelectionIds(stNow).size
                    val colorHexNow = "#%06X".format(stNow.brushColorArgb and 0xFFFFFFL)
                    val sampledNote = outcome.colorUpdate?.sampledColorHex?.let { " | Eyedropper picked $it" }.orEmpty()
                    // Handle AI self-review test video export (RANGE / SCENE / ALL)
                    var reviewObs = ""
                    var forceContinueForReview = false
                    val reviewReq = outcome.requestedReviewVideo
                    if (reviewReq != null && reviewCyclesDone < 2) {
                        reviewCyclesDone++
                        updateLiveMessage(
                            text = "Exporting test review video (${reviewReq.scope.name})…",
                            thought = collectedThoughts.joinToString("\n"),
                            blocks = allToolBlocks.toList(),
                            modelLabel = usedLabel,
                            planCard = latestPlanCard,
                            thinkingLabel = "Rendering review video & filmstrip…",
                        )
                        val rv = runAiVideoReviewExport(
                            project = updatedProjectNow,
                            request = reviewReq,
                            supportsVideoUnderstanding = visionRoleTarget.provider.protocol == com.example.ai.AiProviderProtocol.FIREBASE_GEMINI,
                        )
                        reviewObs = rv.observation
                        rv.contactSheetPath?.let { latestVisionPreviewPath = it }
                        pendingReviewVideoBytes = rv.videoBytesForAi
                        pendingReviewContactBmp?.recycle()
                        pendingReviewContactBmp = rv.contactSheetBitmap
                        allToolBlocks.add(rv.block)
                        forceContinueForReview = latestQuestionCard == null
                    }

                    val obsLine = buildString {
                        append("Step $step executed -> $badgeSummary | Now: ${updatedProjectNow.layers.size} layers [$layerListNow], ${updatedProjectNow.frameCount}F @ ${updatedProjectNow.fps}fps, Cam: ${updatedProjectNow.cameraKeyframes.size}kf, BG $bgHexNow, Brush: ${stNow.brushStyle.name} $colorHexNow, Sel: $selCountNow, Clipboard: ${copiedElements.size}.$sampledNote")
                        if (sparseDrawWarnings.isNotEmpty()) {
                            append(" ")
                            append(sparseDrawWarnings.joinToString(" "))
                        }
                        if (imageFallbackNote.isNotEmpty()) {
                            append(" ")
                            append(imageFallbackNote)
                        }
                        if (reviewObs.isNotEmpty()) {
                            append(" ")
                            append(reviewObs)
                        }
                        if (visionNote.isNotEmpty()) {
                            append(" ")
                            append(visionNote)
                        }
                    }
                    stepObservations.add(obsLine)

                    updateLiveMessage(
                        thought = collectedThoughts.joinToString("\n"),
                        blocks = allToolBlocks.toList(),
                        modelLabel = usedLabel,
                        planCard = latestPlanCard,
                        visionPreviewPath = latestVisionPreviewPath,
                    )

                    val hasMoreSteering = pendingAiSteeringNotes.isNotEmpty()
                    val forceContinueAfterMediaFail = com.example.ai.AiMediaFallbackPolicy.shouldForceContinue(
                        mediaFailed = mediaFailedThisStep,
                        generatedAnyImage = generatedAnyMediaThisStep,
                        forcedContinuesSoFar = forcedMediaFallbackContinues,
                        hasUserQuestion = latestQuestionCard != null,
                    )
                    if (forceContinueForReview) {
                        updateLiveMessage(
                            text = "Watching exported animation to inspect quality…",
                            thought = collectedThoughts.joinToString("\n"),
                            blocks = allToolBlocks.toList(),
                            modelLabel = usedLabel,
                            planCard = latestPlanCard,
                            visionPreviewPath = latestVisionPreviewPath,
                            thinkingLabel = "Reviewing exported video…",
                        )
                        continue
                    }
                    if (forceContinueAfterMediaFail) {
                        forcedMediaFallbackContinues++
                        updateLiveMessage(
                            text = "Image gen failed — continuing with layered drawing…",
                            thought = collectedThoughts.joinToString("\n"),
                            blocks = allToolBlocks.toList(),
                            modelLabel = usedLabel,
                            planCard = latestPlanCard,
                            visionPreviewPath = latestVisionPreviewPath,
                            thinkingLabel = "Switching to drawing fallback…",
                        )
                        continue
                    }
                    val forceContinueForQuality = com.example.ai.AiAgentQualityPolicy.shouldForceContinueForQuality(
                        sparseWarnings = sparseDrawWarnings,
                        forcedRetriesSoFar = forcedQualityRetries,
                        hasUserQuestion = latestQuestionCard != null,
                        chatMode = chatMode,
                    )
                    if (forceContinueForQuality) {
                        forcedQualityRetries++
                        forceVisionNextStep = true
                        updateLiveMessage(
                            text = "Checking canvas — upgrading simple stroke into a full multi-part object…",
                            thought = collectedThoughts.joinToString("\n"),
                            blocks = allToolBlocks.toList(),
                            modelLabel = usedLabel,
                            planCard = latestPlanCard,
                            visionPreviewPath = latestVisionPreviewPath,
                            thinkingLabel = "Quality check: upgrading drawing…",
                        )
                        continue
                    }
                    if ((turn.isDone && !hasMoreSteering) || consecutiveNoProgressSteps >= 4) {
                        if (consecutiveNoProgressSteps >= 4 && finalReply.isBlank()) {
                            finalReply = "Paused after several steps without further canvas changes. Tell me how you'd like to continue!"
                        }
                        break
                    }
                }

                val assistantMessage = AiChatMessage(
                    id = liveMsgId,
                    role = AiChatRole.ASSISTANT,
                    text = finalReply.ifBlank {
                        when {
                            latestQuestionCard != null -> latestQuestionCard.question
                            chatMode == com.example.ai.AiChatMode.PLAN -> "Here is a step-by-step plan based on your current canvas."
                            allBadges.isNotEmpty() -> "Done! Applied ${allBadges.size} studio action${if (allBadges.size == 1) "" else "s"}."
                            else -> "Done."
                        }
                    },
                    mode = chatMode,
                    toolBadges = allBadges,
                    toolBlocks = allToolBlocks,
                    planCard = latestPlanCard?.let { if (allBadges.isNotEmpty() && chatMode == com.example.ai.AiChatMode.DRAW) it.copy(isExecuted = true) else it },
                    questionCard = latestQuestionCard,
                    visionPreviewPath = latestVisionPreviewPath,
                    generatedImagePath = generatedImagePath,
                    generatedFramePaths = generatedFramePaths,
                    generatedIsCutout = generatedIsCutout,
                    generatedTitle = generatedTitle,
                    generatedFps = generatedFps,
                    modelLabel = usedLabel,
                    thought = collectedThoughts.joinToString("\n"),
                    hasExportAction = generatedFramePaths.size > 1 || createdArtwork,
                )

                val memDir = File(getApplication<Application>().filesDir, "ai_chat_memory")
                val updatedMessages = _uiState.value.aiChatMessages.map { if (it.id == liveMsgId) assistantMessage else it }
                val updatedMemory = com.example.ai.AiStudioMemoryManager.recordTurnOutcome(
                    memory = activeMemory,
                    userPrompt = trimmed,
                    assistantReply = assistantMessage.text,
                    toolBlocks = allToolBlocks,
                    planCard = assistantMessage.planCard,
                    extraAchieved = collectedAchieved,
                    extraNextSteps = collectedNextSteps,
                    extraIssues = extraErrorTexts,
                    currentMessages = updatedMessages,
                )
                com.example.ai.AiStudioMemoryManager.save(memDir, updatedMemory)

                _uiState.update { st ->
                    val replaced = st.aiChatMessages.map { if (it.id == liveMsgId) assistantMessage else it }.toMutableList()
                    extraErrorTexts.forEach { errMsg ->
                        replaced.add(
                            AiChatMessage(
                                role = AiChatRole.ASSISTANT,
                                text = errMsg,
                                mode = chatMode,
                                isError = true,
                                canRetry = true,
                                retryPrompt = trimmed,
                                retryAttachFrame = attachFrame,
                            )
                        )
                    }
                    st.copy(
                        aiChatMessages = replaced,
                        aiMemory = updatedMemory,
                        aiIsThinking = false,
                        aiThinkingLabel = "",
                    )
                }

                when (requestedExportFormat?.uppercase()) {
                    "MP4" -> exportVideoFromAiChat()
                    "GIF" -> {
                        val active = _uiState.value.project ?: return@launch
                        _uiState.update { it.copy(showAiStudioDialog = false) }
                        exportAnimation(ExportFormat.GIF, ExportResolution.HD_720, active.fps, 0)
                    }
                    "SPRITE_SHEET" -> {
                        val active = _uiState.value.project ?: return@launch
                        _uiState.update { it.copy(showAiStudioDialog = false) }
                        exportAnimation(ExportFormat.SPRITE_SHEET, ExportResolution.HD_720, active.fps, 0)
                    }
                    "CONTACT_SHEET" -> {
                        _uiState.update { it.copy(showAiStudioDialog = false) }
                        exportContactSheetPng()
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("EditorViewModel", "AI Director turn timed out", e)
                val errMsg = AiChatMessage(
                    id = liveMsgId,
                    role = AiChatRole.ASSISTANT,
                    text = "The model took too long to respond. Try a faster model or retry.",
                    mode = chatMode,
                    isError = true,
                    canRetry = true,
                    retryPrompt = trimmed,
                    retryAttachFrame = attachFrame,
                )
                _uiState.update {
                    it.copy(
                        aiChatMessages = it.aiChatMessages.map { m -> if (m.id == liveMsgId) errMsg else m },
                        aiIsThinking = false,
                        aiThinkingLabel = "",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("EditorViewModel", "AI Director turn failed", e)
                val isMaxTok = e.isMaxTokenStop()
                if (isMaxTok) {
                    compactAiMemoryNow(silentIfNothing = true)
                }
                val friendly = com.example.ai.formatFriendlyAiError(e)
                val errMsg = AiChatMessage(
                    id = liveMsgId,
                    role = AiChatRole.ASSISTANT,
                    text = friendly,
                    mode = chatMode,
                    isError = true,
                    isMaxTokenError = isMaxTok,
                    canRetry = true,
                    retryPrompt = trimmed,
                    retryAttachFrame = attachFrame,
                )
                _uiState.update {
                    it.copy(
                        aiChatMessages = it.aiChatMessages.map { m -> if (m.id == liveMsgId) errMsg else m },
                        aiIsThinking = false,
                        aiThinkingLabel = "",
                    )
                }
            } finally {
                attachedBmp?.recycle()
                liveCanvasBmp?.recycle()
                pendingAiSteeringNotes.clear()
                if (activeLiveAiMsgId == liveMsgId) {
                    activeLiveAiMsgId = null
                    aiChatJob = null
                }
            }
        }
    }

    fun setAiImageAsBgLayer(filePath: String) {
        if (filePath.isBlank()) return
        val file = File(filePath)
        if (!file.exists()) {
            showStatus("Generated image file not found")
            return
        }
        commitMutation(recordUndo = true, historyLabel = "AI BG Image") { p ->
            val bgLayer = LayerData(
                name = "AI BG Image",
                frames = List(p.frameCount) { FrameData() },
                staticImagePath = filePath,
            )
            p.copy(layers = listOf(bgLayer) + p.layers)
        }
        _uiState.update { it.copy(showAiStudioDialog = false) }
        showStatus("Added AI image as background layer!")
    }

    fun exportVideoFromAiChat() {
        val project = _uiState.value.project ?: return
        _uiState.update { it.copy(showAiStudioDialog = false) }
        exportAnimation(
            format = ExportFormat.MP4,
            resolution = ExportResolution.HD_720,
            fps = project.fps,
            loopCount = 0,
        )
    }

    fun previewLoopFromAiChat() {
        val state = _uiState.value
        _uiState.update { it.copy(showAiStudioDialog = false) }
        if (!state.isPlaying) {
            togglePlayback()
        }
    }

    // Wave 11: AI Script-to-Multi-Scene Animatic builder
    fun generateAiAnimatic(premise: String, sceneCount: Int = 3, generateBgs: Boolean = true) {
        val trimmed = premise.trim()
        if (trimmed.isEmpty() || _uiState.value.aiIsThinking) return
        val project = _uiState.value.project ?: return

        val userMsg = AiChatMessage(
            role = AiChatRole.USER,
            text = "Build a $sceneCount-scene animatic: $trimmed${if (generateBgs) " (with AI backgrounds)" else ""}",
        )
        _uiState.update {
            it.copy(
                aiChatMessages = it.aiChatMessages + userMsg,
                aiIsThinking = true,
                aiThinkingLabel = "Planning $sceneCount-scene animatic script...",
            )
        }

        viewModelScope.launch {
            try {
                val plan = AiAnimationAgent.generateAnimaticPlan(trimmed, sceneCount)
                if (plan.scenes.isEmpty()) {
                    throw IllegalStateException("Animatic planner returned no scenes.")
                }

                var createdCount = 0
                var generatedBgCount = 0
                val badges = mutableListOf<AiToolExecutionBadge>()
                var working = _uiState.value.project ?: project

                for ((idx, spec) in plan.scenes.withIndex()) {
                    val bgColor = runCatching { android.graphics.Color.parseColor(spec.bgHex).toLong() and 0xFFFFFFFFL }
                        .getOrDefault(0xFF181C2EL)
                    val transition = runCatching { SceneTransition.valueOf(spec.transitionOut) }
                        .getOrDefault(SceneTransition.CROSSFADE)

                    var bgFilePath: String? = null
                    if (generateBgs && spec.bgImagePrompt.isNotBlank()) {
                        _uiState.update {
                            it.copy(aiThinkingLabel = "Painting BG ${idx + 1}/${plan.scenes.size}: ${spec.name}...")
                        }
                        var bmp: Bitmap? = null
                        try {
                            bmp = com.example.ai.AiImageStudioEngine.generateBackgroundPlate(
                                userPrompt = spec.bgImagePrompt,
                                projectAspectRatio = working.aspectRatio,
                                style = com.example.ai.AiArtStylePreset.ANIME_CEL,
                                quality = com.example.ai.AiImageQuality.FAST,
                            )
                            bgFilePath = withContext(Dispatchers.IO) {
                                val dir = File(getApplication<Application>().filesDir, "ai_assets")
                                dir.mkdirs()
                                val outFile = File(dir, "animatic_${System.currentTimeMillis()}_${idx}.png")
                                FileOutputStream(outFile).use { fos ->
                                    bmp.compress(Bitmap.CompressFormat.PNG, 92, fos)
                                }
                                outFile.absolutePath
                            }
                            generatedBgCount++
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w("EditorViewModel", "Animatic BG ${idx + 1} failed: ${e.message}")
                        } finally {
                            bmp?.recycle()
                        }
                    }

                    working = working.addScene(
                        name = spec.name,
                        newFrameCount = spec.frameCount,
                        newFps = spec.fps,
                        newBackgroundColorArgb = bgColor,
                        copyBackgroundLayers = false,
                    )
                    val newSceneIdx = working.activeSceneIndex
                    working = working.updateSceneTransition(newSceneIdx, transition, durationFrames = 5)

                    // Tag Frame 1 as KEY cue + attach generated background if available
                    val topLayerIdx = (working.layers.size - 1).coerceAtLeast(0)
                    val updatedLayers = working.layers.toMutableList()
                    val topLayer = updatedLayers[topLayerIdx]
                    val topFrames = ensureFrameListSize(topLayer.frames, working.frameCount)
                    topFrames[0] = topFrames[0].copy(
                        tag = FrameTag.KEY,
                        label = spec.keyframeCue.ifBlank { "Key Pose" },
                    )
                    updatedLayers[topLayerIdx] = topLayer.copy(frames = topFrames)
                    val withBg = if (bgFilePath != null) {
                        val bgLayer = LayerData(
                            name = "AI BG",
                            frames = List(working.frameCount) { FrameData() },
                            staticImagePath = bgFilePath,
                        )
                        listOf(bgLayer) + updatedLayers
                    } else updatedLayers
                    val marker = SceneMarker(
                        frameIndex = 0,
                        name = spec.narration.take(28).ifBlank { spec.name },
                        colorArgb = 0xFF00D4FFL,
                    )
                    working = working.copy(
                        layers = withBg,
                        sceneMarkers = listOf(marker),
                    )
                    createdCount++
                    badges.add(
                        AiToolExecutionBadge(
                            kind = AiToolKind.ADD_SCENE,
                            title = spec.name,
                            detail = "${spec.frameCount}f · ${transition.label}",
                            succeeded = true,
                        )
                    )
                }

                // Jump to the first newly added scene
                val firstNewSceneIdx = (working.totalSceneCount - createdCount).coerceAtLeast(0)
                val finalProject = working.switchToScene(firstNewSceneIdx)
                commitMutation(recordUndo = true, historyLabel = "AI Animatic") { finalProject }
                audioPlayer.prepare(finalProject.audioTrack)
                voiceoverPlayer.prepare(finalProject.voiceoverTrack)

                val summary = buildString {
                    append("Built \"${plan.title}\" with $createdCount scenes")
                    if (generatedBgCount > 0) append(" and $generatedBgCount AI backgrounds")
                    append("!")
                    if (plan.logline.isNotBlank()) append("\n${plan.logline}")
                }
                _uiState.update { st ->
                    st.copy(
                        currentFrameIndex = 0,
                        activeLayerIndex = (finalProject.layers.size - 1).coerceAtLeast(0),
                        playAllScenes = true,
                        aiChatMessages = st.aiChatMessages + AiChatMessage(
                            role = AiChatRole.ASSISTANT,
                            text = summary,
                            toolBadges = badges,
                            hasExportAction = true,
                        ),
                        aiIsThinking = false,
                        aiThinkingLabel = "",
                    )
                }
                showStatus("Animatic ready ($createdCount scenes)!")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("EditorViewModel", "Animatic generation failed", e)
                _uiState.update {
                    it.copy(
                        aiChatMessages = it.aiChatMessages + AiChatMessage(
                            role = AiChatRole.ASSISTANT,
                            text = e.localizedMessage?.ifBlank { null } ?: "Failed to build animatic.",
                            isError = true,
                        ),
                        aiIsThinking = false,
                        aiThinkingLabel = "",
                    )
                }
            }
        }
    }

    fun clearAiState() = _uiState.update { it.copy(aiState = AiStudioUiState.Idle) }

    fun generateAiStoryboard(idea: String) {
        val project = _uiState.value.project ?: return
        _uiState.update { it.copy(aiState = AiStudioUiState.Loading) }
        viewModelScope.launch {
            try {
                val result = AiAnimationAssistant.generateStoryboard(
                    idea = idea,
                    frameCount = project.frameCount,
                    fps = project.fps,
                )
                _uiState.update { it.copy(aiState = AiStudioUiState.StoryboardReady(result)) }
            } catch (e: TimeoutCancellationException) {
                Log.e("EditorViewModel", "AI storyboard timed out", e)
                _uiState.update { it.copy(aiState = AiStudioUiState.Error("Request timed out. Please try again.")) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("EditorViewModel", "AI storyboard failed", e)
                _uiState.update { it.copy(aiState = AiStudioUiState.Error(e.localizedMessage ?: "Failed to generate storyboard.")) }
            }
        }
    }

    fun applyAiStoryboardMarkers(result: AiStoryboardResult) {
        val markerColors = listOf(0xFFFF1F71L, 0xFF00D4FFL, 0xFFFFD166L, 0xFF4ADE80L)
        commitMutation(recordUndo = true, historyLabel = "AI Markers") { p ->
            val incoming = result.beats.mapIndexed { idx, beat ->
                SceneMarker(
                    frameIndex = (beat.frameNumber - 1).coerceIn(0, (p.frameCount - 1).coerceAtLeast(0)),
                    name = beat.label,
                    colorArgb = markerColors[idx % markerColors.size],
                )
            }
            val replaced = incoming.map { it.frameIndex }.toSet()
            p.copy(sceneMarkers = (p.sceneMarkers.filterNot { it.frameIndex in replaced } + incoming).sortedBy { it.frameIndex })
        }
        _uiState.update { it.copy(showAiStudioDialog = false, aiState = AiStudioUiState.Idle) }
        showStatus("Added ${result.beats.size} AI scene markers to timeline!")
    }

    fun critiqueCurrentFrameWithAi(question: String) {
        val state = _uiState.value
        val project = state.project ?: return
        val frameIdx = state.currentFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
        _uiState.update { it.copy(aiState = AiStudioUiState.Loading) }
        viewModelScope.launch {
            var bmp: android.graphics.Bitmap? = null
            try {
                bmp = withContext(Dispatchers.Default) {
                    val w = 512
                    val h = (w / project.aspectRatio.coerceIn(0.5f, 2f)).toInt().coerceIn(256, 768)
                    CanvasRenderer.renderProjectFrameToBitmap(
                        project = project,
                        frameIndex = frameIdx,
                        width = w,
                        height = h,
                        includeOnionSkin = false,
                        includeGrid = false,
                        applyCamera = true,
                    )
                }
                val finalText = AiAnimationAssistant.critiqueFrameStream(
                    frameBitmap = bmp,
                    frameNumber = frameIdx + 1,
                    totalFrames = project.frameCount,
                    fps = project.fps,
                    question = question,
                    onChunk = { partial ->
                        _uiState.update { it.copy(aiState = AiStudioUiState.Streaming(partial)) }
                    },
                )
                if (finalText.isNotBlank()) {
                    _uiState.update { it.copy(aiState = AiStudioUiState.CritiqueReady(finalText)) }
                } else {
                    _uiState.update { it.copy(aiState = AiStudioUiState.Error("AI returned an empty critique.")) }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("EditorViewModel", "AI critique timed out", e)
                _uiState.update { it.copy(aiState = AiStudioUiState.Error("Critique timed out. Please try again.")) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("EditorViewModel", "AI critique failed", e)
                _uiState.update { it.copy(aiState = AiStudioUiState.Error(e.localizedMessage ?: "Failed to analyze frame.")) }
            } finally {
                bmp?.recycle()
            }
        }
    }

    fun generateAiPalette(mood: String) {
        _uiState.update { it.copy(aiState = AiStudioUiState.Loading) }
        viewModelScope.launch {
            try {
                val result = AiAnimationAssistant.generatePalette(mood)
                _uiState.update { it.copy(aiState = AiStudioUiState.PaletteReady(result)) }
            } catch (e: TimeoutCancellationException) {
                Log.e("EditorViewModel", "AI palette timed out", e)
                _uiState.update { it.copy(aiState = AiStudioUiState.Error("Palette generation timed out. Please try again.")) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("EditorViewModel", "AI palette failed", e)
                _uiState.update { it.copy(aiState = AiStudioUiState.Error(e.localizedMessage ?: "Failed to generate palette.")) }
            }
        }
    }

    fun applyAiPalette(result: AiPaletteResult) {
        savePaletteSet(result.name, result.colorsArgb)
        applyPaletteSet(result.colorsArgb)
        _uiState.update { it.copy(showAiStudioDialog = false, aiState = AiStudioUiState.Idle) }
        showStatus("Saved & applied \"${result.name}\" palette!")
    }

    fun clearStatusMessage() = _uiState.update { it.copy(statusMessage = null) }
    fun notifyStatus(msg: String) = showStatus(msg)
    internal fun showStatus(msg: String) = _uiState.update { it.copy(statusMessage = msg) }

    // Real GIF, MP4, and Sprite Sheet PNG Export (delegated to EditorViewModelExportOps.kt)
    fun exportAnimation(
        format: ExportFormat,
        resolution: ExportResolution,
        fps: Int,
        loopCount: Int,
        spriteLayout: SpriteSheetLayout = SpriteSheetLayout.GRID,
        transparentSpriteBg: Boolean = false,
        watermarkText: String = "",
        aspectOverride: Float? = null,
        exportAllScenes: Boolean = true,
        exportTrimmedOnly: Boolean = false,
    ) = exportAnimationImpl(
        format = format,
        resolution = resolution,
        fps = fps,
        loopCount = loopCount,
        spriteLayout = spriteLayout,
        transparentSpriteBg = transparentSpriteBg,
        watermarkText = watermarkText,
        aspectOverride = aspectOverride,
        exportAllScenes = exportAllScenes,
        exportTrimmedOnly = exportTrimmedOnly,
    )

    // Frame Contents Inspector (deep z-index & per-drawing management)
    fun openFrameContentsSheet(layerIdx: Int? = null, frameIdx: Int? = null) {
        val st = _uiState.value
        val p = st.project ?: return
        val targetLayer = (layerIdx ?: st.activeLayerIndex).coerceIn(0, (p.layers.size - 1).coerceAtLeast(0))
        val targetFrame = (frameIdx ?: st.currentFrameIndex).coerceIn(0, (p.frameCount - 1).coerceAtLeast(0))
        stopPlayback()
        _uiState.update {
            it.copy(
                activeLayerIndex = targetLayer,
                currentFrameIndex = targetFrame,
                showFrameContentsSheet = true,
                frameContentsLayerIndex = targetLayer,
                frameContentsFrameIndex = targetFrame,
                frameContentsBadgeHighlighted = false,
            )
        }
    }

    fun closeFrameContentsSheet() {
        _uiState.update { it.copy(showFrameContentsSheet = false) }
    }

    fun clearFrameContentsHighlight() {
        _uiState.update { it.copy(frameContentsBadgeHighlighted = false) }
    }

    fun reorderFrameElement(layerIdx: Int, frameIdx: Int, elementId: String, toBackingIndex: Int) {
        commitMutation(recordUndo = true, historyLabel = "Reorder Z-Index") { p ->
            mutateFrameElements(p, layerIdx, frameIdx) { list ->
                val from = list.indexOfFirst { it.id == elementId }
                if (from < 0) return@mutateFrameElements list
                val clampedTo = toBackingIndex.coerceIn(0, list.lastIndex)
                if (from == clampedTo) return@mutateFrameElements list
                val next = list.toMutableList()
                val item = next.removeAt(from)
                next.add(clampedTo, item)
                next
            }
        }
    }

    fun moveFrameElementStep(layerIdx: Int, frameIdx: Int, elementId: String, delta: Int) {
        val p = _uiState.value.project ?: return
        val els = p.layers.getOrNull(layerIdx)?.frames?.getOrNull(frameIdx)?.elements ?: return
        val cur = els.indexOfFirst { it.id == elementId }
        if (cur < 0) return
        reorderFrameElement(layerIdx, frameIdx, elementId, cur + delta)
    }

    fun moveFrameElementToExtreme(layerIdx: Int, frameIdx: Int, elementId: String, toFront: Boolean) {
        val p = _uiState.value.project ?: return
        val els = p.layers.getOrNull(layerIdx)?.frames?.getOrNull(frameIdx)?.elements ?: return
        if (els.isEmpty()) return
        reorderFrameElement(layerIdx, frameIdx, elementId, if (toFront) els.lastIndex else 0)
    }

    fun toggleFrameElementHidden(layerIdx: Int, frameIdx: Int, elementId: String) {
        commitMutation(recordUndo = true, historyLabel = "Toggle Drawing Visibility") { p ->
            mutateFrameElements(p, layerIdx, frameIdx) { list ->
                list.map { if (it.id == elementId) it.copy(isHidden = !it.isHidden) else it }
            }
        }
    }

    fun soloFrameElement(layerIdx: Int, frameIdx: Int, elementId: String) {
        commitMutation(recordUndo = true, historyLabel = "Solo Drawing") { p ->
            mutateFrameElements(p, layerIdx, frameIdx) { list ->
                val alreadySolo = list.all { (it.id == elementId && !it.isHidden) || (it.id != elementId && it.isHidden) }
                if (alreadySolo) {
                    list.map { it.copy(isHidden = false) }
                } else {
                    list.map { it.copy(isHidden = it.id != elementId) }
                }
            }
        }
    }

    fun showAllFrameElements(layerIdx: Int, frameIdx: Int) {
        commitMutation(recordUndo = true, historyLabel = "Show All Drawings") { p ->
            mutateFrameElements(p, layerIdx, frameIdx) { list ->
                list.map { if (it.isHidden) it.copy(isHidden = false) else it }
            }
        }
    }

    fun toggleFrameElementLocked(layerIdx: Int, frameIdx: Int, elementId: String) {
        commitMutation(recordUndo = true, historyLabel = "Toggle Drawing Lock") { p ->
            mutateFrameElements(p, layerIdx, frameIdx) { list ->
                list.map { if (it.id == elementId) it.copy(isLocked = !it.isLocked) else it }
            }
        }
    }

    fun setFrameElementOpacity(layerIdx: Int, frameIdx: Int, elementId: String, opacity: Float) {
        val clamped = opacity.coerceIn(0.05f, 1f)
        commitMutation(recordUndo = false) { p ->
            mutateFrameElements(p, layerIdx, frameIdx) { list ->
                list.map { if (it.id == elementId) it.copy(opacity = clamped) else it }
            }
        }
    }

    fun recolorFrameElement(layerIdx: Int, frameIdx: Int, elementId: String, colorArgb: Long) {
        commitMutation(recordUndo = true, historyLabel = "Recolor Drawing") { p ->
            mutateFrameElements(p, layerIdx, frameIdx) { list ->
                list.map { el ->
                    if (el.id != elementId) el
                    else if (el.fillColorArgb != null) el.copy(fillColorArgb = colorArgb, colorArgb = colorArgb)
                    else el.copy(colorArgb = colorArgb)
                }
            }
        }
    }

    fun toggleFrameElementAlphaClip(layerIdx: Int, frameIdx: Int, elementId: String) {
        commitMutation(recordUndo = true, historyLabel = "Toggle Alpha Clip") { p ->
            mutateFrameElements(p, layerIdx, frameIdx) { list ->
                list.map { if (it.id == elementId) it.copy(alphaClipped = !it.alphaClipped) else it }
            }
        }
    }

    fun renameFrameElement(layerIdx: Int, frameIdx: Int, elementId: String, newLabel: String) {
        val cleaned = newLabel.trim().take(36).ifBlank { null }
        commitMutation(recordUndo = true, historyLabel = "Rename Drawing") { p ->
            mutateFrameElements(p, layerIdx, frameIdx) { list ->
                list.map { if (it.id == elementId) it.copy(label = cleaned) else it }
            }
        }
    }

    fun duplicateFrameElement(layerIdx: Int, frameIdx: Int, elementId: String) {
        commitMutation(recordUndo = true, historyLabel = "Duplicate Drawing") { p ->
            mutateFrameElements(p, layerIdx, frameIdx) { list ->
                val idx = list.indexOfFirst { it.id == elementId }
                if (idx < 0) return@mutateFrameElements list
                val src = list[idx]
                val copy = src.copy(
                    id = java.util.UUID.randomUUID().toString(),
                    points = src.points.map { NormalizedPoint(it.x + 0.025f, it.y + 0.025f, it.pressure) },
                    label = src.label?.let { "$it copy" },
                    isHidden = false,
                )
                list.toMutableList().apply { add(idx + 1, copy) }
            }
        }
    }

    fun extractFrameElementToNewLayer(layerIdx: Int, frameIdx: Int, elementId: String) {
        val p = _uiState.value.project ?: return
        val srcLayer = p.layers.getOrNull(layerIdx) ?: return
        val srcFrame = srcLayer.frames.getOrNull(frameIdx) ?: return
        val el = srcFrame.elements.firstOrNull { it.id == elementId } ?: return
        val newName = el.label?.takeIf { it.isNotBlank() } ?: "${srcLayer.name} Extract"
        commitMutation(recordUndo = true, historyLabel = "Extract Drawing to Layer") { proj ->
            val layers = proj.layers.toMutableList()
            val sLayer = layers.getOrNull(layerIdx) ?: return@commitMutation proj
            val sFrames = ensureFrameListSize(sLayer.frames, proj.frameCount)
            sFrames[frameIdx] = sFrames[frameIdx].copy(elements = sFrames[frameIdx].elements.filterNot { it.id == elementId })
            layers[layerIdx] = sLayer.copy(frames = sFrames)
            val newFrames = MutableList(proj.frameCount) { FrameData() }
            newFrames[frameIdx] = FrameData(elements = listOf(el.copy(isHidden = false)))
            val insertIdx = (layerIdx + 1).coerceIn(0, layers.size)
            layers.add(insertIdx, LayerData(name = newName, frames = newFrames))
            proj.copy(layers = layers)
        }
        val nextLayerIdx = (layerIdx + 1).coerceAtMost((_uiState.value.project?.layers?.lastIndex ?: layerIdx))
        _uiState.update { it.copy(frameContentsLayerIndex = layerIdx, statusMessage = "Extracted to \"$newName\"") }
    }

    fun selectFrameElementOnCanvas(layerIdx: Int, frameIdx: Int, elementId: String) {
        _uiState.update {
            it.copy(
                activeLayerIndex = layerIdx,
                currentFrameIndex = frameIdx,
                activeTool = DrawingTool.SELECT,
                selectMode = SelectMode.STROKE,
                selectedElementId = elementId,
                selectedElementIds = emptySet(),
                selectedLassoPolygon = emptyList(),
                showFrameContentsSheet = false,
            )
        }
    }

    fun deleteFrameElement(layerIdx: Int, frameIdx: Int, elementId: String) {
        commitMutation(recordUndo = true, historyLabel = "Delete Drawing") { p ->
            mutateFrameElements(p, layerIdx, frameIdx) { list ->
                list.filterNot { it.id == elementId }
            }
        }
        _uiState.update { st ->
            st.copy(
                selectedElementId = if (st.selectedElementId == elementId) null else st.selectedElementId,
                selectedElementIds = st.selectedElementIds - elementId,
            )
        }
    }

    private fun mutateFrameElements(
        project: ProjectData,
        layerIdx: Int,
        frameIdx: Int,
        transform: (List<StrokeElement>) -> List<StrokeElement>,
    ): ProjectData {
        val srcLayer = project.layers.getOrNull(layerIdx) ?: return project
        if (frameIdx !in 0 until project.frameCount) return project
        val frames = ensureFrameListSize(srcLayer.frames, project.frameCount)
        val curFrame = frames[frameIdx]
        val nextElements = transform(curFrame.elements)
        frames[frameIdx] = curFrame.copy(elements = nextElements)
        val layers = project.layers.toMutableList()
        layers[layerIdx] = srcLayer.copy(frames = frames)
        return project.copy(layers = layers)
    }

    internal fun ensureFrameListSize(frames: List<FrameData>, targetSize: Int): MutableList<FrameData> {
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
        voiceoverPlayer.release()
        autoSaveJob?.cancel()
        super.onCleared()
    }
}
