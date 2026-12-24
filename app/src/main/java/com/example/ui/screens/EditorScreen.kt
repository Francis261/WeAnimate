package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Square
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AudioTrackData
import com.example.data.model.BrushStyle
import com.example.data.model.DrawingTool
import com.example.data.model.FillMode
import com.example.data.model.FrameTag
import com.example.data.model.GradientStyle
import com.example.data.model.GuideMode
import com.example.data.model.LayerBlendMode
import com.example.data.model.ProjectData
import com.example.data.model.SelectMode
import com.example.data.model.ShapeKind
import com.example.data.model.SymmetryMode
import com.example.data.model.TweenEasing
import com.example.engine.ProjectBackupManager
import kotlinx.coroutines.launch
import com.example.ui.components.AddTextElementDialog
import com.example.ui.components.ColorPickerDialog
import com.example.ui.components.ExportAnimationDialog
import com.example.ui.components.ExposureSheetDialog
import com.example.ui.components.FrameThumbnailCanvas
import com.example.ui.components.GradientStyleRow
import com.example.ui.components.GuidesInspectorContent
import com.example.ui.components.InteractiveAnimationCanvas
import androidx.compose.material.icons.rounded.History
import com.example.ui.components.LayerEffectsInspectorContent
import com.example.ui.components.LipSyncDialog
import com.example.ui.components.MiniPreviewOverlay
import com.example.ui.components.MotionPathDialog
import com.example.ui.components.OnionSkinProInspectorContent
import com.example.ui.components.ProjectSettingsDialog
import com.example.ui.components.QuickRadialMenuOverlay
import com.example.ui.components.ReferenceOverlayWindow
import com.example.ui.components.SceneMarkerDialog
import com.example.ui.components.SfxInspectorContent
import com.example.ui.components.StoryboardDialog
import com.example.ui.components.StudioBottomBar
import com.example.ui.components.SymbolLibraryDialog
import com.example.ui.components.UndoHistoryDialog
import com.example.ui.theme.BrandPink
import com.example.ui.theme.BrandPinkContainer
import com.example.ui.theme.BrandPinkSoft
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioBlack
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.StudioSurfaceHighest
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.viewmodel.EditorUiState
import com.example.viewmodel.EditorViewModel
import kotlin.math.roundToInt

@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    var canvasZoom by remember { mutableFloatStateOf(1f) }
    var canvasPan by remember { mutableStateOf(Offset.Zero) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) viewModel.importBackgroundImage(uri)
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importAudio(uri)
    }

    val sfxPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importSfxClip(uri)
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) viewModel.importRotoscopeVideo(uri)
    }

    val referencePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) viewModel.importReferenceImage(uri)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.startVoiceRecording()
        } else {
            // Inform user gracefully without crashing
            viewModel.cancelVoiceRecording()
        }
    }

    BackHandler {
        if (state.isFullscreenPreview) {
            viewModel.toggleFullscreenPreview()
        } else {
            viewModel.closeProjectAndSave(onBack)
        }
    }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val project = state.project

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBlack)
            .statusBarsPadding(),
    ) {
        if (state.isLoading || project == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = BrandPink)
            }
            return@Box
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Studio Top Bar
            EditorTopBar(
                canUndo = state.canUndo,
                canRedo = state.canRedo,
                onionEnabled = project.onionSkin.enabled,
                gridEnabled = project.showGrid,
                flipHorizontal = state.flipHorizontal,
                onBack = { viewModel.closeProjectAndSave(onBack) },
                onUndo = viewModel::undo,
                onRedo = viewModel::redo,
                onOpenHistory = { viewModel.setShowHistoryDialog(true) },
                onResetZoom = { canvasZoom = 1f; canvasPan = Offset.Zero },
                onToggleFlipH = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.toggleFlipHorizontal()
                },
                onToggleOnion = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.toggleOnionSkinQuick()
                },
                onToggleGrid = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.toggleGrid()
                },
                onExportClick = { viewModel.setShowExportDialog(true) },
            )

            // 2. Main Workspace: Floating Vertical Tool Rail + Paper Canvas Stage
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!state.isFullscreenPreview) {
                    VerticalToolRail(
                        activeTool = state.activeTool,
                        activeShape = state.shapeKind,
                        onSelectTool = { tool ->
                            when (tool) {
                                DrawingTool.MEDIA -> photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                                else -> viewModel.selectTool(tool)
                            }
                        },
                        onQuickShape = { shape ->
                            viewModel.setShapeKind(shape)
                            viewModel.selectTool(DrawingTool.SHAPES)
                        },
                        onClearFrame = viewModel::clearActiveLayerOnCurrentFrame,
                    )
                    Spacer(Modifier.width(4.dp))
                }

                InteractiveAnimationCanvas(
                    project = project,
                    currentFrameIndex = state.currentFrameIndex,
                    activeLayerIndex = state.activeLayerIndex,
                    activeTool = state.activeTool,
                    brushColorArgb = state.brushColorArgb,
                    brushSizeNorm = state.brushSizeNorm,
                    brushOpacity = state.brushOpacity,
                    brushStyle = state.brushStyle,
                    brushStabilizer = state.brushStabilizer,
                    shapeKind = state.shapeKind,
                    shapeFilled = state.shapeFilled,
                    gradientStyle = state.gradientStyle,
                    gradientEndColorArgb = state.gradientEndColorArgb,
                    selectMode = state.selectMode,
                    selectedElementId = state.selectedElementId,
                    selectedElementIds = state.selectedElementIds,
                    isPlaying = state.isPlaying,
                    isFullscreen = state.isFullscreenPreview,
                    revision = state.revision,
                    zoom = canvasZoom,
                    panOffset = canvasPan,
                    flipHorizontal = state.flipHorizontal,
                    flipVertical = state.flipVertical,
                    stylusOnlyMode = state.stylusOnlyMode,
                    pressureCurve = state.pressureCurve,
                    applyCamera = state.isPlaying || (state.applyCameraPreview && state.activeTool != DrawingTool.CAMERA),
                    showCameraViewfinder = !state.isPlaying && state.activeTool == DrawingTool.CAMERA,
                    showGuides = !state.isPlaying && project.guideConfig.mode != GuideMode.OFF,
                    onZoomPanChange = { z, p -> canvasZoom = z; canvasPan = p },
                    onStrokeCommit = viewModel::addStroke,
                    onFillTap = viewModel::handleFillTap,
                    onEyedropperTap = viewModel::pickColorFromCanvas,
                    onSelectTap = viewModel::selectStrokeAt,
                    onSmudgeStart = viewModel::sampleColorForSmudge,
                    onLassoCommit = { poly ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.selectElementsInLasso(poly)
                    },
                    onTwoFingerUndo = {
                        if (state.canUndo) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.undo()
                        }
                    },
                    onThreeFingerRedo = {
                        if (state.canRedo) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.redo()
                        }
                    },
                    onSelectDrag = { dx, dy ->
                        val hasElementSel = state.selectedElementId != null || state.selectedElementIds.isNotEmpty()
                        if (state.selectMode != SelectMode.LAYER && hasElementSel) {
                            viewModel.moveSelectedStroke(dx, dy)
                        } else if (state.selectMode == SelectMode.LAYER) {
                            viewModel.updateCurrentFrameTransform { t ->
                                t.copy(
                                    offsetX = (t.offsetX + dx).coerceIn(-0.9f, 0.9f),
                                    offsetY = (t.offsetY + dy).coerceIn(-0.9f, 0.9f),
                                )
                            }
                        }
                    },
                    onToggleFullscreen = viewModel::toggleFullscreenPreview,
                    modifier = Modifier.weight(1f),
                )
            }

            if (!state.isFullscreenPreview) {
                // 3. Collapsible Contextual Studio Inspector Card
                InspectorPanel(
                    state = state,
                    project = project,
                    viewModel = viewModel,
                    onPickMedia = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onPickVideo = {
                        videoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    onPickAudio = {
                        audioPickerLauncher.launch(arrayOf("audio/*"))
                    },
                    onPickSfx = {
                        sfxPickerLauncher.launch(arrayOf("audio/*"))
                    },
                    onToggleRecordVoice = {
                        if (state.isRecordingVoice) {
                            viewModel.stopVoiceRecording()
                        } else {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO,
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                viewModel.startVoiceRecording()
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    },
                )

                // 4. Playback Transport Bar + Quick-Scrub Slider
                PlaybackTransportBar(
                    project = project,
                    currentFrameIndex = state.currentFrameIndex,
                    isPlaying = state.isPlaying,
                    isLooping = state.isLooping,
                    onScrubFrame = { idx ->
                        if (idx != state.currentFrameIndex) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.selectFrame(idx)
                        }
                    },
                    onPrev = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.stepFrame(-1)
                    },
                    onNext = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.stepFrame(1)
                    },
                    onTogglePlay = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.togglePlayback()
                    },
                    onToggleLoop = viewModel::toggleLooping,
                )

                // 5. Multi-Layer Frame Timeline + Audio Waveform Strip + Hold/Copy/Paste/Tween Controls
                MultiLayerTimeline(
                    project = project,
                    currentFrameIndex = state.currentFrameIndex,
                    activeLayerIndex = state.activeLayerIndex,
                    hasCopiedFrame = state.hasCopiedFrame,
                    revision = state.revision,
                    onSelectFrame = { idx ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.selectFrame(idx)
                    },
                    onSelectLayer = viewModel::selectLayer,
                    onToggleLayerVisibility = viewModel::toggleLayerVisibility,
                    onCopyFrame = viewModel::copyCurrentFrame,
                    onPasteFrame = viewModel::pasteFrame,
                    onAdjustHold = viewModel::adjustCurrentFrameHold,
                    onOpenTween = { viewModel.setShowTweenDialog(true) },
                    onAddBlankFrame = viewModel::addBlankFrameAfterCurrent,
                    onDuplicateFrame = viewModel::duplicateCurrentFrame,
                    onDeleteFrame = viewModel::deleteCurrentFrame,
                    onCycleTag = { viewModel.cycleFrameTag() },
                    onSetLoopIn = { viewModel.setLoopInFrame() },
                    onSetLoopOut = { viewModel.setLoopOutFrame() },
                    onClearLoopRange = viewModel::clearLoopRange,
                    onOpenMarker = { viewModel.setShowMarkerDialog(true) },
                    onOpenXSheet = { viewModel.setShowXSheetDialog(true) },
                    onToggleReference = {
                        if (project.referenceImagePath == null) {
                            referencePickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        } else {
                            viewModel.toggleReferenceOverlay()
                        }
                    },
                    referenceVisible = state.showReferenceOverlay && project.referenceImagePath != null,
                    onTapAudioTrack = { viewModel.selectTool(DrawingTool.AUDIO) },
                )

                // 6. Hierarchical Slidable Bottom Tool Bar (with back-arrow sub-menus)
                StudioBottomBar(
                    activeTool = state.activeTool,
                    brushStyle = state.brushStyle,
                    brushColorArgb = state.brushColorArgb,
                    shapeKind = state.shapeKind,
                    shapeFilled = state.shapeFilled,
                    gradientStyle = state.gradientStyle,
                    selectMode = state.selectMode,
                    showLayerFxMode = state.showLayerFxMode,
                    showSfxMode = state.showSfxMode,
                    hasReferenceImage = project.referenceImagePath != null,
                    showReferenceOverlay = state.showReferenceOverlay,
                    onSelectTool = { tool ->
                        if (tool == DrawingTool.LAYERS) viewModel.setShowLayerFxMode(false)
                        if (tool == DrawingTool.AUDIO) viewModel.setShowSfxMode(false)
                        viewModel.selectTool(tool)
                    },
                    onSelectBrushStyle = viewModel::setBrushStyle,
                    onOpenColorPicker = { viewModel.setShowColorPicker(true) },
                    onSelectShapeKind = viewModel::setShapeKind,
                    onToggleShapeFilled = { viewModel.setShapeFilled(!state.shapeFilled) },
                    onCycleGradient = {
                        val all = GradientStyle.entries
                        val next = all[(all.indexOf(state.gradientStyle) + 1) % all.size]
                        viewModel.setGradientStyle(next)
                    },
                    onSelectMode = viewModel::setSelectMode,
                    onOpenSymbols = { viewModel.setShowSymbolDialog(true) },
                    onOpenText = { viewModel.setShowTextDialog(true) },
                    onOpenLayerFx = {
                        viewModel.setShowLayerFxMode(true)
                        viewModel.selectTool(DrawingTool.LAYERS)
                    },
                    onOpenLayers = {
                        viewModel.setShowLayerFxMode(false)
                        viewModel.selectTool(DrawingTool.LAYERS)
                    },
                    onOpenXSheet = { viewModel.setShowXSheetDialog(true) },
                    onOpenStoryboard = { viewModel.setShowStoryboardDialog(true) },
                    onOpenMarker = { viewModel.setShowMarkerDialog(true) },
                    onOpenTween = { viewModel.setShowTweenDialog(true) },
                    onOpenReference = {
                        if (project.referenceImagePath == null) {
                            referencePickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        } else {
                            viewModel.toggleReferenceOverlay()
                        }
                    },
                    onOpenAudio = {
                        viewModel.setShowSfxMode(false)
                        viewModel.selectTool(DrawingTool.AUDIO)
                    },
                    onOpenSfx = {
                        viewModel.setShowSfxMode(true)
                        viewModel.selectTool(DrawingTool.AUDIO)
                    },
                    onPickPhotoBg = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onPickVideoTrace = {
                        videoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    onOpenMotionPath = { viewModel.setShowMotionPathDialog(true) },
                    onOpenLipSync = { viewModel.setShowLipSyncDialog(true) },
                    onToggleMiniPreview = viewModel::toggleMiniPreview,
                    miniPreviewVisible = state.showMiniPreview,
                    onOpenHistory = { viewModel.setShowHistoryDialog(true) },
                    onToggleRadialMenu = viewModel::toggleRadialMenu,
                )
            } else {
                PlaybackTransportBar(
                    project = project,
                    currentFrameIndex = state.currentFrameIndex,
                    isPlaying = state.isPlaying,
                    isLooping = state.isLooping,
                    onScrubFrame = { idx ->
                        if (idx != state.currentFrameIndex) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.selectFrame(idx)
                        }
                    },
                    onPrev = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.stepFrame(-1)
                    },
                    onNext = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.stepFrame(1)
                    },
                    onTogglePlay = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.togglePlayback()
                    },
                    onToggleLoop = viewModel::toggleLooping,
                    modifier = Modifier.navigationBarsPadding(),
                )
            }
        }

        if (state.isBusy) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xDD15151C),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(16.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(color = BrandPink, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Processing…", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                }
            }
        }

        if (state.showReferenceOverlay && project.referenceImagePath != null && !state.isFullscreenPreview) {
            ReferenceOverlayWindow(
                imagePath = project.referenceImagePath,
                opacity = state.referenceOpacity,
                scale = state.referenceScale,
                onOpacityChange = viewModel::setReferenceOpacity,
                onScaleChange = viewModel::setReferenceScale,
                onReplaceImage = {
                    referencePickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onHide = viewModel::toggleReferenceOverlay,
                onRemove = viewModel::removeReferenceImage,
            )
        }

        if (state.showMiniPreview && !state.isFullscreenPreview) {
            MiniPreviewOverlay(
                project = project,
                loopStartFrame = project.loopInFrame,
                loopEndFrame = project.loopOutFrame,
                onClose = viewModel::toggleMiniPreview,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 64.dp, end = 12.dp),
            )
        }

        if (state.showRadialMenu) {
            QuickRadialMenuOverlay(
                activeTool = state.activeTool,
                onionEnabled = project.onionSkin.enabled,
                miniPreviewVisible = state.showMiniPreview,
                onSelectTool = { tool ->
                    if (tool == DrawingTool.LAYERS) viewModel.setShowLayerFxMode(false)
                    if (tool == DrawingTool.AUDIO) viewModel.setShowSfxMode(false)
                    viewModel.selectTool(tool)
                },
                onUndo = viewModel::undo,
                onToggleOnion = viewModel::toggleOnionSkinQuick,
                onToggleMiniPreview = viewModel::toggleMiniPreview,
                onDismiss = { viewModel.setShowRadialMenu(false) },
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 60.dp),
        )
    }

    if (state.showTextDialog) {
        AddTextElementDialog(
            onDismiss = { viewModel.setShowTextDialog(false) },
            onAdd = viewModel::addTextElement,
        )
    }
    if (state.showColorPicker && project != null) {
        ColorPickerDialog(
            initialColorArgb = state.brushColorArgb,
            savedPalette = state.savedPalette,
            onDismiss = { viewModel.setShowColorPicker(false) },
            onColorSelected = { color ->
                if (state.activeTool == DrawingTool.SELECT && state.selectedElementId != null) {
                    viewModel.recolorSelectedStroke(color)
                }
                viewModel.setBrushColor(color)
            },
            onSaveToPalette = viewModel::saveColorToPalette,
            onRemoveFromPalette = viewModel::removeColorFromPalette,
        )
    }
    if (state.showTweenDialog && project != null) {
        TweenGeneratorDialog(
            currentFrameIndex = state.currentFrameIndex,
            frameCount = project.frameCount,
            onDismiss = { viewModel.setShowTweenDialog(false) },
            onGenerate = viewModel::generateInBetweens,
        )
    }
    if (state.showSettingsDialog && project != null) {
        ProjectSettingsDialog(
            project = project,
            stylusOnlyMode = state.stylusOnlyMode,
            onStylusOnlyChange = viewModel::setStylusOnlyMode,
            pressureCurve = state.pressureCurve,
            onPressureCurveChange = viewModel::setPressureCurve,
            audioScrubEnabled = state.audioScrubEnabled,
            onAudioScrubChange = viewModel::setAudioScrubEnabled,
            onExportBackup = {
                viewModel.setShowSettingsDialog(false)
                viewModel.exportProjectBackup { file ->
                    ProjectBackupManager.shareBackupFile(context, file, project.title)
                }
            },
            onDismiss = { viewModel.setShowSettingsDialog(false) },
            onSave = { title, fps, bg, grid ->
                viewModel.updateProjectSettings(title, fps, bg, grid)
                viewModel.setShowSettingsDialog(false)
            },
        )
    }
    if (state.showExportDialog && project != null) {
        ExportAnimationDialog(
            project = project,
            exportState = state.exportState,
            initialWatermark = state.watermarkText,
            onWatermarkChange = viewModel::setWatermarkText,
            onDismiss = { viewModel.setShowExportDialog(false) },
            onStartExport = viewModel::exportAnimation,
            onGallerySaved = {},
        )
    }
    if (state.showSymbolDialog && project != null) {
        SymbolLibraryDialog(
            symbols = state.symbols,
            hasSelection = state.selectedElementId != null || state.selectedElementIds.isNotEmpty(),
            onSaveSymbol = viewModel::saveSelectionAsSymbol,
            onInsertSymbol = viewModel::insertSymbol,
            onDeleteSymbol = viewModel::deleteSymbol,
            onDismiss = { viewModel.setShowSymbolDialog(false) },
        )
    }
    if (state.showStoryboardDialog && project != null) {
        StoryboardDialog(
            project = project,
            currentFrameIndex = state.currentFrameIndex,
            activeLayerIndex = state.activeLayerIndex,
            onJumpToFrame = viewModel::selectFrame,
            onMoveFrame = viewModel::reorderFrame,
            onDuplicateFrame = viewModel::duplicateFrameAt,
            onDeleteFrame = viewModel::deleteFrameAt,
            onAddFrame = viewModel::addBlankFrameAfterCurrent,
            onDismiss = { viewModel.setShowStoryboardDialog(false) },
        )
    }
    if (state.showXSheetDialog && project != null) {
        ExposureSheetDialog(
            project = project,
            activeLayerIndex = state.activeLayerIndex,
            currentFrameIndex = state.currentFrameIndex,
            onJumpToFrame = viewModel::selectFrame,
            onCycleTag = viewModel::cycleFrameTag,
            onSetLoopIn = viewModel::setLoopInFrame,
            onSetLoopOut = viewModel::setLoopOutFrame,
            onClearLoop = viewModel::clearLoopRange,
            onOpenMarkerForFrame = { idx ->
                viewModel.selectFrame(idx)
                viewModel.setShowXSheetDialog(false)
                viewModel.setShowMarkerDialog(true)
            },
            onDismiss = { viewModel.setShowXSheetDialog(false) },
        )
    }
    if (state.showMarkerDialog && project != null) {
        val existing = project.sceneMarkers.firstOrNull { it.frameIndex == state.currentFrameIndex }
        SceneMarkerDialog(
            frameIndex = state.currentFrameIndex,
            initialName = existing?.name.orEmpty(),
            initialColorArgb = existing?.colorArgb ?: 0xFFFFD166L,
            onSave = { name, col -> viewModel.addOrUpdateSceneMarker(state.currentFrameIndex, name, col) },
            onRemove = { viewModel.removeSceneMarker(state.currentFrameIndex) },
            onDismiss = { viewModel.setShowMarkerDialog(false) },
        )
    }
    if (state.showMotionPathDialog && project != null) {
        MotionPathDialog(
            frameCount = project.frameCount,
            currentFrameIndex = state.currentFrameIndex,
            onApply = viewModel::applyMotionPath,
            onDismiss = { viewModel.setShowMotionPathDialog(false) },
        )
    }
    if (state.showLipSyncDialog && project != null) {
        LipSyncDialog(
            project = project,
            currentFrameIndex = state.currentFrameIndex,
            onStampViseme = viewModel::stampVisemeOnCurrentFrame,
            onAutoStampTrack = viewModel::autoStampLipSyncTrack,
            onDismiss = { viewModel.setShowLipSyncDialog(false) },
        )
    }
    if (state.showHistoryDialog) {
        UndoHistoryDialog(
            undoLabels = state.undoLabels,
            redoLabels = state.redoLabels,
            onJumpUndo = viewModel::jumpToUndoSteps,
            onJumpRedo = viewModel::jumpToRedoSteps,
            onDismiss = { viewModel.setShowHistoryDialog(false) },
        )
    }
}

@Composable
private fun EditorTopBar(
    canUndo: Boolean,
    canRedo: Boolean,
    onionEnabled: Boolean,
    gridEnabled: Boolean,
    flipHorizontal: Boolean,
    onBack: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onOpenHistory: () -> Unit,
    onResetZoom: () -> Unit,
    onToggleFlipH: () -> Unit,
    onToggleOnion: () -> Unit,
    onToggleGrid: () -> Unit,
    onExportClick: () -> Unit,
) {
    Surface(
        color = StudioSurface,
        border = BorderStroke(0.5.dp, StudioOutlineSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("editor_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
            IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.testTag("editor_undo_button")) {
                Icon(
                    Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = "Undo",
                    tint = if (canUndo) TextPrimary else TextTertiary,
                    modifier = Modifier.size(21.dp),
                )
            }
            IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.testTag("editor_redo_button")) {
                Icon(
                    Icons.AutoMirrored.Rounded.Redo,
                    contentDescription = "Redo",
                    tint = if (canRedo) TextPrimary else TextTertiary,
                    modifier = Modifier.size(21.dp),
                )
            }
            IconButton(onClick = onOpenHistory, modifier = Modifier.testTag("editor_history_button")) {
                Icon(
                    Icons.Rounded.History,
                    contentDescription = "Action History",
                    tint = if (canUndo || canRedo) TextSecondary else TextTertiary,
                    modifier = Modifier.size(19.dp),
                )
            }

            Spacer(Modifier.weight(1f))

            IconButton(onClick = onToggleFlipH, modifier = Modifier.testTag("editor_flip_h_toggle")) {
                Icon(
                    Icons.Rounded.Flip,
                    contentDescription = "Flip Canvas Horizontally",
                    tint = if (flipHorizontal) BrandPink else TextSecondary,
                    modifier = Modifier.size(19.dp),
                )
            }

            IconButton(onClick = onToggleOnion, modifier = Modifier.testTag("editor_onion_quick_toggle")) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (onionEnabled) OnionPrevBlue.copy(alpha = 0.2f) else Color.Transparent)
                        .border(if (onionEnabled) 1.dp else 0.dp, if (onionEnabled) OnionPrevBlue else Color.Transparent, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.FilterNone,
                        contentDescription = "Toggle Onion Skin",
                        tint = if (onionEnabled) OnionPrevBlue else TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            IconButton(onClick = onToggleGrid, modifier = Modifier.testTag("editor_grid_toggle")) {
                Icon(Icons.Rounded.GridOn, contentDescription = "Toggle Grid", tint = if (gridEnabled) BrandPinkSoft else TextSecondary, modifier = Modifier.size(19.dp))
            }
            IconButton(onClick = onResetZoom) {
                Icon(Icons.Rounded.FitScreen, contentDescription = "Fit Canvas", tint = TextSecondary, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(4.dp))
            Button(
                onClick = onExportClick,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(36.dp)
                    .padding(end = 6.dp)
                    .testTag("editor_export_button"),
            ) {
                Icon(Icons.Rounded.Upload, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Export", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

@Composable
private fun VerticalToolRail(
    activeTool: DrawingTool,
    activeShape: ShapeKind,
    onSelectTool: (DrawingTool) -> Unit,
    onQuickShape: (ShapeKind) -> Unit,
    onClearFrame: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioOutlineSubtle),
        modifier = Modifier.width(48.dp),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            RailIconButton(Icons.Rounded.Edit, "Draw", activeTool == DrawingTool.DRAW, { onSelectTool(DrawingTool.DRAW) }, "rail_draw")
            RailIconButton(Icons.Rounded.NearMe, "Select", activeTool == DrawingTool.SELECT, { onSelectTool(DrawingTool.SELECT) }, "rail_select")
            RailIconButton(Icons.Outlined.Circle, "Circle", activeTool == DrawingTool.SHAPES && activeShape == ShapeKind.OVAL, { onQuickShape(ShapeKind.OVAL) }, "rail_circle")
            RailIconButton(Icons.Outlined.Square, "Square", activeTool == DrawingTool.SHAPES && activeShape == ShapeKind.RECT, { onQuickShape(ShapeKind.RECT) }, "rail_rect")
            RailIconButton(Icons.Rounded.Colorize, "Eyedropper", activeTool == DrawingTool.EYEDROPPER, { onSelectTool(DrawingTool.EYEDROPPER) }, "rail_eyedropper")
            RailIconButton(Icons.Outlined.Delete, "Clear Frame", false, onClearFrame, "rail_clear_frame")
        }
    }
}

@Composable
private fun RailIconButton(icon: ImageVector, contentDesc: String, active: Boolean, onClick: () -> Unit, testTag: String) {
    IconButton(onClick = onClick, modifier = Modifier.testTag(testTag)) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (active) BrandPink else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = contentDesc, tint = if (active) Color.White else TextSecondary, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun InspectorPanel(
    state: EditorUiState,
    project: ProjectData,
    viewModel: EditorViewModel,
    onPickMedia: () -> Unit,
    onPickVideo: () -> Unit,
    onPickAudio: () -> Unit,
    onPickSfx: () -> Unit,
    onToggleRecordVoice: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp),
        shape = RoundedCornerShape(14.dp),
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioOutlineSubtle),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .clickable { viewModel.toggleInspector() }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (state.inspectorExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                    contentDescription = "Toggle Inspector",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = when (state.activeTool) {
                        DrawingTool.DRAW -> "Brush & Symmetry"
                        DrawingTool.ERASER -> "Eraser"
                        DrawingTool.SHAPES -> "Shapes"
                        DrawingTool.FILL -> "Paint Bucket"
                        DrawingTool.EYEDROPPER -> "Eyedropper"
                        DrawingTool.SELECT -> "Select & Transform"
                        DrawingTool.ONION -> "Onion Skin"
                        DrawingTool.LAYERS -> if (state.showLayerFxMode) "Layer FX & Grading" else "Layers (${project.layers.size})"
                        DrawingTool.CAMERA -> "CineCam Camera"
                        DrawingTool.GUIDES -> "Ruler & Perspective"
                        DrawingTool.AUDIO -> if (state.showSfxMode) "Frame SFX & Scrub" else "Audio & Lip-Sync"
                        else -> "Inspector"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                val activeLayer = project.layers.getOrNull(state.activeLayerIndex)
                if (activeLayer != null) {
                    Text(
                        text = "${activeLayer.name} · ${project.fps} fps",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        color = BrandPinkSoft,
                        modifier = Modifier.padding(end = 6.dp),
                    )
                }
                IconButton(onClick = { viewModel.setShowSettingsDialog(true) }, modifier = Modifier.testTag("inspector_settings_button")) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Canvas Settings", tint = TextSecondary, modifier = Modifier.size(18.dp))
                }
            }

            AnimatedVisibility(visible = state.inspectorExpanded, enter = expandVertically(), exit = shrinkVertically()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    when (state.activeTool) {
                        DrawingTool.DRAW, DrawingTool.ERASER -> BrushInspectorContent(state, project, viewModel)
                        DrawingTool.SHAPES -> ShapesInspectorContent(state, viewModel)
                        DrawingTool.FILL -> FillInspectorContent(state, viewModel)
                        DrawingTool.EYEDROPPER -> EyedropperInspectorContent(state)
                        DrawingTool.SELECT -> TransformInspectorContent(state, project, viewModel)
                        DrawingTool.ONION -> OnionSkinProInspectorContent(project.onionSkin, viewModel::updateOnionSkin)
                        DrawingTool.LAYERS -> if (state.showLayerFxMode) {
                            val activeLayer = project.layers.getOrNull(state.activeLayerIndex)
                            if (activeLayer != null) {
                                LayerEffectsInspectorContent(
                                    layerName = activeLayer.name,
                                    effects = activeLayer.effects,
                                    onUpdateEffects = { transform ->
                                        viewModel.updateLayerEffects(state.activeLayerIndex, transform)
                                    },
                                    onReset = { viewModel.resetLayerEffects(state.activeLayerIndex) },
                                    clipToLayerBelow = activeLayer.clipToLayerBelow,
                                    canClipBelow = state.activeLayerIndex > 0,
                                    onToggleClipMask = { viewModel.toggleLayerClipMask(state.activeLayerIndex) },
                                )
                            }
                        } else {
                            LayersInspectorContent(project, state.activeLayerIndex, viewModel, onPickMedia, onPickVideo)
                        }
                        DrawingTool.CAMERA -> CameraInspectorContent(project, state.currentFrameIndex, state.applyCameraPreview, viewModel)
                        DrawingTool.GUIDES -> GuidesInspectorContent(
                            guide = project.guideConfig,
                            onUpdateGuide = viewModel::updateGuideConfig,
                            onResetGuide = viewModel::resetGuideConfig,
                        )
                        DrawingTool.AUDIO -> if (state.showSfxMode) {
                            SfxInspectorContent(
                                currentFrameIndex = state.currentFrameIndex,
                                sfxClips = project.sfxClips,
                                audioScrubEnabled = state.audioScrubEnabled,
                                onAddSfx = onPickSfx,
                                onToggleScrub = viewModel::setAudioScrubEnabled,
                                onToggleMute = viewModel::toggleSfxMute,
                                onJumpToFrame = viewModel::selectFrame,
                                onRemoveSfx = viewModel::removeSfxClip,
                            )
                        } else {
                            AudioInspectorContent(
                                audio = project.audioTrack,
                                isRecording = state.isRecordingVoice,
                                recordingElapsedMs = state.recordingElapsedMs,
                                viewModel = viewModel,
                                onPickAudio = onPickAudio,
                                onToggleRecord = onToggleRecordVoice,
                            )
                        }
                        else -> BrushInspectorContent(state, project, viewModel)
                    }
                }
            }
        }
    }
}

@Composable
private fun BrushInspectorContent(state: EditorUiState, project: ProjectData, viewModel: EditorViewModel) {
    if (state.activeTool == DrawingTool.DRAW) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BrushStyle.entries.forEach { style ->
                val active = state.brushStyle == style
                CompactPill(
                    label = style.label,
                    active = active,
                    onClick = { viewModel.setBrushStyle(style) },
                )
            }
            Spacer(Modifier.width(4.dp))
            // Mirror Symmetry Quick Pills
            SymmetryMode.entries.forEach { sym ->
                val active = project.symmetryMode == sym
                CompactPill(
                    label = if (sym == SymmetryMode.OFF) "Sym Off" else sym.label,
                    active = active,
                    accent = OnionPrevBlue,
                    onClick = { viewModel.setSymmetryMode(sym) },
                )
            }
        }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Size", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text("${(state.brushSizeNorm * 1000).roundToInt()}px", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = TextPrimary)
            }
            Slider(
                value = state.brushSizeNorm,
                onValueChange = viewModel::setBrushSize,
                valueRange = 0.005f..0.065f,
                modifier = Modifier.height(22.dp),
                colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink, inactiveTrackColor = StudioSurfaceHighest),
            )
        }
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Opacity", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text("${(state.brushOpacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = TextPrimary)
            }
            Slider(
                value = state.brushOpacity,
                onValueChange = viewModel::setBrushOpacity,
                valueRange = 0.1f..1f,
                modifier = Modifier.height(22.dp),
                colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink, inactiveTrackColor = StudioSurfaceHighest),
            )
        }
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Smooth", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text("${(state.brushStabilizer * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = OnionPrevBlue)
            }
            Slider(
                value = state.brushStabilizer,
                onValueChange = viewModel::setBrushStabilizer,
                valueRange = 0f..0.85f,
                modifier = Modifier.height(22.dp),
                colors = SliderDefaults.colors(thumbColor = OnionPrevBlue, activeTrackColor = OnionPrevBlue, inactiveTrackColor = StudioSurfaceHighest),
            )
        }
    }

    if (state.activeTool == DrawingTool.DRAW) {
        PaletteSwatchRow(
            palette = state.savedPalette,
            selectedColorArgb = state.brushColorArgb,
            onSelectColor = viewModel::setBrushColor,
            onOpenColorPicker = { viewModel.setShowColorPicker(true) },
        )
    }
}

@Composable
private fun ShapesInspectorContent(state: EditorUiState, viewModel: EditorViewModel) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ShapeKind.entries.forEach { kind ->
            CompactPill(kind.label, state.shapeKind == kind, { viewModel.setShapeKind(kind) })
        }
        CompactPill(
            label = if (state.shapeFilled) "Filled" else "Outline",
            active = state.shapeFilled,
            onClick = { viewModel.setShapeFilled(!state.shapeFilled) },
        )
    }
    if (state.shapeFilled) {
        GradientStyleRow(
            style = state.gradientStyle,
            startColorArgb = state.brushColorArgb,
            endColorArgb = state.gradientEndColorArgb,
            onSelectStyle = viewModel::setGradientStyle,
            onPickEndColor = viewModel::setGradientEndColor,
        )
    }
    PaletteSwatchRow(state.savedPalette, state.brushColorArgb, viewModel::setBrushColor) {
        viewModel.setShowColorPicker(true)
    }
}

@Composable
private fun FillInspectorContent(state: EditorUiState, viewModel: EditorViewModel) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FillMode.entries.forEach { mode ->
            CompactPill(mode.label, state.fillMode == mode, { viewModel.setFillMode(mode) })
        }
        Spacer(Modifier.weight(1f))
        if (state.fillMode == FillMode.BUCKET) {
            Text("Tol ${state.fillTolerance}", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = TextSecondary)
            Slider(
                value = state.fillTolerance.toFloat(),
                onValueChange = { viewModel.setFillTolerance(it.roundToInt()) },
                valueRange = 12f..110f,
                modifier = Modifier
                    .width(96.dp)
                    .height(22.dp),
                colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
            )
        }
    }
    if (state.fillMode == FillMode.LAYER) {
        GradientStyleRow(
            style = state.gradientStyle,
            startColorArgb = state.brushColorArgb,
            endColorArgb = state.gradientEndColorArgb,
            onSelectStyle = viewModel::setGradientStyle,
            onPickEndColor = viewModel::setGradientEndColor,
        )
    }
    PaletteSwatchRow(state.savedPalette, state.brushColorArgb, viewModel::setBrushColor) {
        viewModel.setShowColorPicker(true)
    }
}

@Composable
private fun EyedropperInspectorContent(state: EditorUiState) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color(state.brushColorArgb))
                .border(2.dp, Color.White, CircleShape),
        )
        Text(
            text = "Tap any pixel on the canvas to sample its exact color (#${"%06X".format(state.brushColorArgb.toInt() and 0xFFFFFF)}).",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
        )
    }
}

@Composable
private fun TransformInspectorContent(state: EditorUiState, project: ProjectData, viewModel: EditorViewModel) {
    val selCount = (if (state.selectedElementId != null) 1 else 0) + state.selectedElementIds.size
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SelectMode.entries.forEach { mode ->
            CompactPill(mode.label, state.selectMode == mode, { viewModel.setSelectMode(mode) })
        }
        CompactPill("Flip H", state.flipHorizontal, viewModel::toggleFlipHorizontal, accent = OnionPrevBlue)
        CompactPill("Flip V", state.flipVertical, viewModel::toggleFlipVertical, accent = OnionPrevBlue)
        CompactPill(
            label = "Auto Tween",
            active = false,
            accent = BrandPink,
            onClick = { viewModel.setShowTweenDialog(true) },
        )
    }

    if (state.selectMode == SelectMode.STROKE || state.selectMode == SelectMode.LASSO) {
        if (selCount == 0) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (state.selectMode == SelectMode.LASSO) {
                        "Draw a loop around strokes to multi-select."
                    } else {
                        "Tap any stroke, shape, or text to select."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                if (state.hasCopiedElements) {
                    CompactPill("Paste", true, viewModel::pasteSelectedElements, accent = BrandPink)
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "$selCount sel",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = MonoFontFamily,
                    color = BrandPinkSoft,
                    modifier = Modifier.padding(end = 4.dp),
                )
                IconButton(onClick = { viewModel.transformSelectedStroke(scaleFactor = 1.15f) }) {
                    Icon(Icons.Rounded.ZoomIn, contentDescription = "Scale Up", tint = TextPrimary, modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = { viewModel.transformSelectedStroke(scaleFactor = 0.87f) }) {
                    Icon(Icons.Rounded.ZoomOut, contentDescription = "Scale Down", tint = TextPrimary, modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = { viewModel.transformSelectedStroke(rotateDeg = 15f) }) {
                    Icon(Icons.Rounded.RotateRight, contentDescription = "Rotate 15°", tint = TextPrimary, modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = viewModel::copySelectedElements) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Selected", tint = OnionPrevBlue, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = viewModel::duplicateSelectedStroke) {
                    Icon(Icons.Rounded.FilterNone, contentDescription = "Duplicate Selected", tint = TextPrimary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { viewModel.setShowColorPicker(true) }) {
                    Icon(Icons.Rounded.ColorLens, contentDescription = "Recolor Stroke", tint = BrandPink)
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = viewModel::deleteSelectedStroke) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Stroke", tint = StudioError)
                }
            }
        }
    } else {
        val activeLayer = project.layers.getOrNull(state.activeLayerIndex)
        val t = activeLayer?.frames?.getOrNull(state.currentFrameIndex)?.transform ?: return
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, StudioOutline, RoundedCornerShape(10.dp)),
            ) {
                FrameThumbnailCanvas(project, state.activeLayerIndex, state.currentFrameIndex, state.revision, Modifier.fillMaxSize())
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Scale", style = MaterialTheme.typography.labelSmall, color = TextSecondary, modifier = Modifier.width(42.dp))
                    Slider(
                        value = t.scale,
                        onValueChange = { v -> viewModel.updateCurrentFrameTransform { it.copy(scale = v) } },
                        valueRange = 0.3f..2.2f,
                        modifier = Modifier.weight(1f).height(20.dp),
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                    )
                    Text("${(t.scale * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = TextPrimary, modifier = Modifier.width(36.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Rot", style = MaterialTheme.typography.labelSmall, color = TextSecondary, modifier = Modifier.width(42.dp))
                    Slider(
                        value = t.rotationDeg,
                        onValueChange = { v -> viewModel.updateCurrentFrameTransform { it.copy(rotationDeg = v) } },
                        valueRange = -180f..180f,
                        modifier = Modifier.weight(1f).height(20.dp),
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                    )
                    Text("${t.rotationDeg.roundToInt()}°", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = TextPrimary, modifier = Modifier.width(36.dp))
                }
            }
            IconButton(onClick = viewModel::resetCurrentFrameTransform) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset Transform", tint = TextSecondary)
            }
        }
    }
}

@Composable
private fun OnionSkinInspectorContent(project: ProjectData, viewModel: EditorViewModel) {
    val onion = project.onionSkin
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(Color(onion.prevColorArgb)))
            Text("Prev ${onion.prevFrames}", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = TextPrimary)
            Box(Modifier.size(10.dp).clip(CircleShape).background(Color(onion.nextColorArgb)))
            Text("Next ${onion.nextFrames}", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = TextPrimary)
        }
        Switch(
            checked = onion.enabled,
            onCheckedChange = { enabled -> viewModel.updateOnionSkin { it.copy(enabled = enabled) } },
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = OnionPrevBlue),
        )
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Text("Prev", style = MaterialTheme.typography.labelSmall, color = Color(onion.prevColorArgb))
            Slider(value = onion.prevFrames.toFloat(), onValueChange = { v -> viewModel.updateOnionSkin { it.copy(prevFrames = v.roundToInt()) } }, valueRange = 0f..4f, steps = 3, modifier = Modifier.height(22.dp), colors = SliderDefaults.colors(thumbColor = Color(onion.prevColorArgb), activeTrackColor = Color(onion.prevColorArgb)))
        }
        Column(Modifier.weight(1f)) {
            Text("Next", style = MaterialTheme.typography.labelSmall, color = Color(onion.nextColorArgb))
            Slider(value = onion.nextFrames.toFloat(), onValueChange = { v -> viewModel.updateOnionSkin { it.copy(nextFrames = v.roundToInt()) } }, valueRange = 0f..4f, steps = 3, modifier = Modifier.height(22.dp), colors = SliderDefaults.colors(thumbColor = Color(onion.nextColorArgb), activeTrackColor = Color(onion.nextColorArgb)))
        }
        Column(Modifier.weight(1f)) {
            Text("Alpha ${(onion.opacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Slider(value = onion.opacity, onValueChange = { v -> viewModel.updateOnionSkin { it.copy(opacity = v) } }, valueRange = 0.08f..0.75f, modifier = Modifier.height(22.dp), colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink))
        }
    }
}

@Composable
private fun LayersInspectorContent(
    project: ProjectData,
    activeLayerIndex: Int,
    viewModel: EditorViewModel,
    onPickMedia: () -> Unit,
    onPickVideo: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(onClick = viewModel::addLayer, colors = ButtonDefaults.buttonColors(containerColor = BrandPink), shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp), modifier = Modifier.weight(1f).height(34.dp)) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color.White)
            Spacer(Modifier.width(3.dp))
            Text("Layer", style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1)
        }
        Surface(onClick = onPickMedia, shape = RoundedCornerShape(10.dp), color = StudioSurfaceHigh, border = BorderStroke(1.dp, StudioOutline), modifier = Modifier.weight(1f).height(34.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(15.dp), tint = TextPrimary)
                Spacer(Modifier.width(3.dp))
                Text("Photo BG", style = MaterialTheme.typography.labelSmall, color = TextPrimary, maxLines = 1)
            }
        }
        Surface(onClick = onPickVideo, shape = RoundedCornerShape(10.dp), color = StudioSurfaceHigh, border = BorderStroke(1.dp, OnionPrevBlue.copy(alpha = 0.6f)), modifier = Modifier.weight(1f).height(34.dp).testTag("import_rotoscope_video")) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Icon(Icons.Rounded.VideoLibrary, contentDescription = null, modifier = Modifier.size(15.dp), tint = OnionPrevBlue)
                Spacer(Modifier.width(3.dp))
                Text("Trace Vid", style = MaterialTheme.typography.labelSmall, color = OnionPrevBlue, maxLines = 1)
            }
        }
    }

    // Active Layer Opacity, Alpha-Lock, Duplicate, Merge Down & Blend Mode Controls
    project.layers.getOrNull(activeLayerIndex)?.let { active ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                "α ${(active.opacity * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFontFamily,
                color = TextSecondary,
                modifier = Modifier.width(44.dp),
            )
            Slider(
                value = active.opacity,
                onValueChange = { viewModel.setLayerOpacity(activeLayerIndex, it) },
                valueRange = 0.05f..1f,
                modifier = Modifier.weight(1f).height(20.dp),
                colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink, inactiveTrackColor = StudioSurfaceHighest),
            )
            CompactPill(
                label = "α-Lock",
                active = active.alphaLock,
                accent = BrandPink,
                onClick = { viewModel.toggleLayerAlphaLock(activeLayerIndex) },
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompactPill("Dup", false, { viewModel.duplicateLayer(activeLayerIndex) }, accent = TextSecondary)
            if (activeLayerIndex > 0) {
                CompactPill("Merge ↓", false, { viewModel.mergeLayerDown(activeLayerIndex) }, accent = OnionPrevBlue)
            }
            Spacer(Modifier.width(2.dp))
            LayerBlendMode.entries.forEach { mode ->
                CompactPill(
                    label = mode.label,
                    active = active.blendMode == mode,
                    accent = OnionPrevBlue,
                    onClick = { viewModel.setLayerBlendMode(activeLayerIndex, mode) },
                )
            }
        }
    }

    LazyColumn(modifier = Modifier.fillMaxWidth().height(84.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val reversed = project.layers.indices.reversed().toList()
        itemsIndexed(reversed) { _, layerIdx ->
            val layer = project.layers[layerIdx]
            val selected = layerIdx == activeLayerIndex
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (selected) BrandPinkContainer else StudioSurfaceHigh,
                border = BorderStroke(1.dp, if (selected) BrandPink else StudioOutlineSubtle),
                modifier = Modifier.fillMaxWidth().clickable { viewModel.selectLayer(layerIdx) },
            ) {
                Row(Modifier.padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { viewModel.toggleLayerVisibility(layerIdx) }) {
                        Icon(if (layer.isVisible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, contentDescription = "Toggle Visibility", tint = if (layer.isVisible) TextPrimary else TextTertiary, modifier = Modifier.size(18.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(layer.name, style = MaterialTheme.typography.labelMedium, color = if (selected) Color.White else TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (layer.blendMode != LayerBlendMode.NORMAL || layer.opacity < 0.99f || layer.alphaLock) {
                            Text(
                                buildString {
                                    append(layer.blendMode.label)
                                    append(" · ${(layer.opacity * 100).roundToInt()}%")
                                    if (layer.alphaLock) append(" · α-Lock")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                color = OnionPrevBlue,
                                fontSize = 9.sp,
                            )
                        }
                    }
                    IconButton(
                        onClick = { viewModel.moveLayer(layerIdx, 1) },
                        enabled = layerIdx < project.layers.size - 1,
                    ) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move Layer Up", tint = if (layerIdx < project.layers.size - 1) TextSecondary else TextTertiary.copy(alpha = 0.35f), modifier = Modifier.size(16.dp))
                    }
                    IconButton(
                        onClick = { viewModel.moveLayer(layerIdx, -1) },
                        enabled = layerIdx > 0,
                    ) {
                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move Layer Down", tint = if (layerIdx > 0) TextSecondary else TextTertiary.copy(alpha = 0.35f), modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = { viewModel.toggleLayerLock(layerIdx) }) {
                        Icon(if (layer.isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen, contentDescription = "Toggle Lock", tint = if (layer.isLocked) BrandPink else TextTertiary, modifier = Modifier.size(16.dp))
                    }
                    if (project.layers.size > 1) {
                        IconButton(onClick = { viewModel.deleteLayer(layerIdx) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Layer", tint = StudioError, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraInspectorContent(
    project: ProjectData,
    currentFrameIndex: Int,
    applyCameraPreview: Boolean,
    viewModel: EditorViewModel,
) {
    val cam = project.evaluateCamera(currentFrameIndex)
    val hasKfHere = project.cameraKeyframes.any { it.frameIndex == currentFrameIndex }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = if (hasKfHere) "Keyframe F${currentFrameIndex + 1}" else "Interpolated F${currentFrameIndex + 1}",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = MonoFontFamily,
            color = if (hasKfHere) OnionPrevBlue else TextSecondary,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.weight(1f))
        Text("Preview", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Switch(
            checked = applyCameraPreview,
            onCheckedChange = { viewModel.toggleCameraPreview() },
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = OnionPrevBlue),
        )
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Text("Zoom ${"%.2f".format(cam.zoom)}x", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = TextPrimary)
            Slider(
                value = cam.zoom,
                onValueChange = { z -> viewModel.updateCurrentCameraKeyframe { it.copy(zoom = z) } },
                valueRange = 1f..3f,
                modifier = Modifier.height(20.dp),
                colors = SliderDefaults.colors(thumbColor = OnionPrevBlue, activeTrackColor = OnionPrevBlue, inactiveTrackColor = StudioSurfaceHighest),
            )
        }
        Column(Modifier.weight(1f)) {
            Text("Tilt ${cam.rotationDeg.roundToInt()}°", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = TextPrimary)
            Slider(
                value = cam.rotationDeg,
                onValueChange = { r -> viewModel.updateCurrentCameraKeyframe { it.copy(rotationDeg = r) } },
                valueRange = -45f..45f,
                modifier = Modifier.height(20.dp),
                colors = SliderDefaults.colors(thumbColor = OnionPrevBlue, activeTrackColor = OnionPrevBlue, inactiveTrackColor = StudioSurfaceHighest),
            )
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Text("Pan X ${(cam.centerX * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = TextSecondary)
            Slider(
                value = cam.centerX,
                onValueChange = { x -> viewModel.updateCurrentCameraKeyframe { it.copy(centerX = x) } },
                valueRange = 0.15f..0.85f,
                modifier = Modifier.height(20.dp),
                colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink, inactiveTrackColor = StudioSurfaceHighest),
            )
        }
        Column(Modifier.weight(1f)) {
            Text("Pan Y ${(cam.centerY * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = TextSecondary)
            Slider(
                value = cam.centerY,
                onValueChange = { y -> viewModel.updateCurrentCameraKeyframe { it.copy(centerY = y) } },
                valueRange = 0.15f..0.85f,
                modifier = Modifier.height(20.dp),
                colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink, inactiveTrackColor = StudioSurfaceHighest),
            )
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CompactPill(
            label = if (hasKfHere) "Update KF" else "+ Set KF",
            active = hasKfHere,
            accent = OnionPrevBlue,
            onClick = { viewModel.updateCurrentCameraKeyframe { it } },
        )
        if (hasKfHere) {
            CompactPill(
                label = "Delete KF",
                active = false,
                accent = StudioError,
                onClick = viewModel::removeCurrentCameraKeyframe,
            )
        }
        Spacer(Modifier.weight(1f))
        if (project.hasAnimatedCamera) {
            CompactPill(
                label = "Reset Cam",
                active = false,
                accent = TextSecondary,
                onClick = viewModel::resetCameraKeyframes,
            )
        }
    }
}

@Composable
private fun AudioInspectorContent(
    audio: AudioTrackData?,
    isRecording: Boolean,
    recordingElapsedMs: Long,
    viewModel: EditorViewModel,
    onPickAudio: () -> Unit,
    onToggleRecord: () -> Unit,
) {
    val secsLabel = "${"%.1f".format(recordingElapsedMs / 1000f)}s"
    if (isRecording) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(StudioError.copy(alpha = 0.16f))
                .border(1.dp, StudioError, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(StudioError))
            Text("Recording Voiceover · $secsLabel", style = MaterialTheme.typography.labelMedium, fontFamily = MonoFontFamily, color = Color.White, modifier = Modifier.weight(1f))
            Button(
                onClick = onToggleRecord,
                colors = ButtonDefaults.buttonColors(containerColor = StudioError),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.height(34.dp),
            ) {
                Icon(Icons.Rounded.Stop, contentDescription = "Stop Recording", tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Stop", style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
        }
        return
    }

    if (audio == null) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onToggleRecord,
                colors = ButtonDefaults.buttonColors(containerColor = StudioError),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .testTag("record_voiceover_button"),
            ) {
                Icon(Icons.Rounded.Mic, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Record Voice", style = MaterialTheme.typography.labelMedium, color = Color.White)
            }
            Button(
                onClick = onPickAudio,
                colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .testTag("import_audio_button"),
            ) {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import Audio", style = MaterialTheme.typography.labelMedium, color = Color.White)
            }
        }
    } else {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(onClick = viewModel::toggleAudioMute) {
                Icon(
                    imageVector = if (audio.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = "Mute Audio",
                    tint = if (audio.isMuted) TextTertiary else BrandPink,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(audio.displayName, style = MaterialTheme.typography.labelMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${"%.1f".format(audio.durationMs / 1000f)}s · Syncs to MP4 export (AAC)", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = TextSecondary)
            }
            IconButton(onClick = onToggleRecord) {
                Icon(Icons.Rounded.Mic, contentDescription = "Re-record Voiceover", tint = StudioError, modifier = Modifier.size(19.dp))
            }
            IconButton(onClick = viewModel::removeAudioTrack) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove Audio", tint = StudioError)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Vol", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Slider(
                value = audio.volume,
                onValueChange = viewModel::setAudioVolume,
                valueRange = 0f..1f,
                modifier = Modifier.weight(1f).height(22.dp),
                colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
            )
            Surface(
                onClick = onPickAudio,
                shape = RoundedCornerShape(8.dp),
                color = StudioSurfaceHigh,
                border = BorderStroke(1.dp, StudioOutline),
            ) {
                Text("Replace", style = MaterialTheme.typography.labelSmall, color = TextPrimary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
            }
        }
    }
}

@Composable
private fun CompactPill(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    accent: Color = BrandPink,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (active) accent.copy(alpha = 0.22f) else StudioSurfaceHigh,
        border = BorderStroke(1.dp, if (active) accent else StudioOutlineSubtle),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 9.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) Color.White else TextSecondary,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PaletteSwatchRow(
    palette: List<Long>,
    selectedColorArgb: Long,
    onSelectColor: (Long) -> Unit,
    onOpenColorPicker: () -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(vertical = 2.dp),
    ) {
        item {
            // Rainbow HSV Color Studio trigger button
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red))
                    )
                    .border(1.5.dp, Color.White, CircleShape)
                    .clickable(onClick = onOpenColorPicker)
                    .testTag("open_color_picker"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.ColorLens, contentDescription = "Color Wheel", tint = Color.White, modifier = Modifier.size(16.dp))
            }
        }
        itemsIndexed(palette) { _, colorHex ->
            val selected = selectedColorArgb == colorHex
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(28.dp)
                    .clip(CircleShape)
                    .border(if (selected) 2.5.dp else 1.dp, if (selected) BrandPink else StudioOutline, CircleShape)
                    .padding(if (selected) 3.dp else 0.dp)
                    .clip(CircleShape)
                    .background(Color(colorHex))
                    .clickable { onSelectColor(colorHex) },
            )
        }
    }
}

@Composable
private fun PlaybackTransportBar(
    project: ProjectData,
    currentFrameIndex: Int,
    isPlaying: Boolean,
    isLooping: Boolean,
    onScrubFrame: (Int) -> Unit = {},
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onTogglePlay: () -> Unit,
    onToggleLoop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val expandedPos = project.startExpandedIndexOf(currentFrameIndex)
    val curSecs = if (project.fps > 0) (expandedPos.toFloat() / project.fps) else 0f
    val totalSecs = project.durationSeconds

    Surface(color = StudioBlack, modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (project.frameCount > 1) {
                Slider(
                    value = currentFrameIndex.toFloat().coerceIn(0f, (project.frameCount - 1).toFloat()),
                    onValueChange = { onScrubFrame(it.roundToInt().coerceIn(0, project.frameCount - 1)) },
                    valueRange = 0f..(project.frameCount - 1).toFloat(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .padding(horizontal = 12.dp)
                        .testTag("timeline_quick_scrub_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = BrandPink,
                        activeTrackColor = BrandPink,
                        inactiveTrackColor = StudioSurfaceHighest,
                    ),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onToggleLoop) {
                    Icon(Icons.Rounded.Repeat, contentDescription = "Loop", tint = if (isLooping) BrandPink else TextTertiary, modifier = Modifier.size(19.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(onClick = onPrev, modifier = Modifier.testTag("transport_prev_frame")) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous Frame", tint = TextPrimary)
                    }
                    Surface(
                        onClick = onTogglePlay,
                        shape = CircleShape,
                        color = if (isPlaying) BrandPink else StudioSurfaceHigh,
                        border = BorderStroke(1.dp, if (isPlaying) BrandPink else StudioOutline),
                        modifier = Modifier.size(48.dp).testTag("transport_play_pause"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (isPlaying) "Pause" else "Play", tint = Color.White, modifier = Modifier.size(26.dp))
                        }
                    }
                    IconButton(onClick = onNext, modifier = Modifier.testTag("transport_next_frame")) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next Frame", tint = TextPrimary)
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("F${currentFrameIndex + 1}/${project.frameCount}", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = BrandPinkSoft, fontWeight = FontWeight.SemiBold)
                    Text("${"%.1f".format(curSecs)}s / ${"%.1f".format(totalSecs)}s", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = TextSecondary, fontSize = 9.sp)
                }
            }
        }
    }
}

@Composable
private fun MultiLayerTimeline(
    project: ProjectData,
    currentFrameIndex: Int,
    activeLayerIndex: Int,
    hasCopiedFrame: Boolean,
    revision: Int,
    onSelectFrame: (Int) -> Unit,
    onSelectLayer: (Int) -> Unit,
    onToggleLayerVisibility: (Int) -> Unit,
    onCopyFrame: () -> Unit,
    onPasteFrame: () -> Unit,
    onAdjustHold: (Int) -> Unit,
    onOpenTween: () -> Unit,
    onAddBlankFrame: () -> Unit,
    onDuplicateFrame: () -> Unit,
    onDeleteFrame: () -> Unit,
    onCycleTag: () -> Unit,
    onSetLoopIn: () -> Unit,
    onSetLoopOut: () -> Unit,
    onClearLoopRange: () -> Unit,
    onOpenMarker: () -> Unit,
    onOpenXSheet: () -> Unit,
    onToggleReference: () -> Unit,
    referenceVisible: Boolean,
    onTapAudioTrack: () -> Unit,
) {
    val curHold = project.effectiveHoldForFrame(currentFrameIndex)
    val timelineHeight = if (project.audioTrack != null) 168.dp else 142.dp

    Surface(
        color = StudioSurface,
        border = BorderStroke(0.5.dp, StudioOutlineSubtle),
        modifier = Modifier.fillMaxWidth().height(timelineHeight),
    ) {
        Column(Modifier.fillMaxSize()) {
            // Action header bar: Hold ±, Copy, Paste, Tween, Dup, Del, + Frame
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .background(StudioSurfaceHigh)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                // Hold duration stepper pill
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = StudioSurface,
                    border = BorderStroke(1.dp, StudioOutline),
                    modifier = Modifier.height(26.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = " − ",
                            color = TextSecondary,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { onAdjustHold(-1) }.padding(horizontal = 4.dp),
                        )
                        Text(
                            text = "×$curHold",
                            color = if (curHold > 1) OnionPrevBlue else TextPrimary,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = " + ",
                            color = TextSecondary,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { onAdjustHold(1) }.padding(horizontal = 4.dp),
                        )
                    }
                }
                IconButton(onClick = onCopyFrame) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Frame", tint = TextPrimary, modifier = Modifier.size(15.dp))
                }
                IconButton(onClick = onPasteFrame, enabled = hasCopiedFrame) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste Frame", tint = if (hasCopiedFrame) BrandPinkSoft else TextTertiary, modifier = Modifier.size(15.dp))
                }
                Surface(
                    onClick = onOpenTween,
                    shape = RoundedCornerShape(7.dp),
                    color = BrandPinkContainer,
                    border = BorderStroke(1.dp, BrandPink),
                    modifier = Modifier.height(26.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 7.dp)) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = "Auto Tween", tint = BrandPinkSoft, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Tween", style = MaterialTheme.typography.labelSmall, color = BrandPinkSoft, fontWeight = FontWeight.Bold)
                    }
                }
                IconButton(onClick = onDuplicateFrame) {
                    Icon(Icons.Rounded.FilterNone, contentDescription = "Duplicate Frame", tint = TextSecondary, modifier = Modifier.size(15.dp))
                }
                IconButton(onClick = onDeleteFrame) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Frame", tint = TextSecondary, modifier = Modifier.size(16.dp))
                }
                Surface(
                    onClick = onAddBlankFrame,
                    shape = RoundedCornerShape(7.dp),
                    color = BrandPink,
                    modifier = Modifier.height(26.dp).testTag("timeline_add_frame"),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 7.dp)) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add Frame", tint = Color.White, modifier = Modifier.size(13.dp))
                        Text("Frame", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.width(4.dp))
                val curTag = project.layers.getOrNull(activeLayerIndex)?.frames?.getOrNull(currentFrameIndex)?.tag ?: FrameTag.NONE
                CompactPill(
                    label = if (curTag == FrameTag.NONE) "Tag" else curTag.shortLabel,
                    active = curTag != FrameTag.NONE,
                    accent = if (curTag == FrameTag.NONE) TextSecondary else Color(curTag.colorArgb),
                    onClick = onCycleTag,
                )
                CompactPill("In", project.loopInFrame == currentFrameIndex, onSetLoopIn, accent = BrandPink)
                CompactPill("Out", project.loopOutFrame == currentFrameIndex, onSetLoopOut, accent = OnionPrevBlue)
                if (project.hasLoopRange) {
                    CompactPill("All", false, onClearLoopRange, accent = TextSecondary)
                }
                IconButton(onClick = onOpenMarker, modifier = Modifier.testTag("timeline_marker_button")) {
                    val hasMarker = project.sceneMarkers.any { it.frameIndex == currentFrameIndex }
                    Icon(Icons.Rounded.Flag, contentDescription = "Scene Marker", tint = if (hasMarker) Color(0xFFFFD166) else TextSecondary, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = onOpenXSheet, modifier = Modifier.testTag("timeline_xsheet_button")) {
                    Icon(Icons.Rounded.TableChart, contentDescription = "Exposure Sheet", tint = TextPrimary, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = onToggleReference, modifier = Modifier.testTag("timeline_reference_button")) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Reference Window", tint = if (referenceVisible) BrandPink else TextSecondary, modifier = Modifier.size(16.dp))
                }
            }

            val hScroll = rememberScrollState()
            val layersTopDown = project.layers.indices.reversed().toList()

            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 3.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                layersTopDown.take(3).forEach { layerIdx ->
                    val layer = project.layers[layerIdx]
                    val isActiveLayer = layerIdx == activeLayerIndex
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isActiveLayer) BrandPinkContainer else StudioSurfaceHigh,
                            border = BorderStroke(if (isActiveLayer) 1.dp else 0.5.dp, if (isActiveLayer) BrandPink else StudioOutlineSubtle),
                            modifier = Modifier.width(92.dp).fillMaxHeight().clickable { onSelectLayer(layerIdx) },
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 4.dp)) {
                                IconButton(onClick = { onToggleLayerVisibility(layerIdx) }) {
                                    Icon(
                                        if (layer.isVisible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                        contentDescription = "Layer Visibility",
                                        tint = if (layer.isVisible) TextPrimary else TextTertiary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                                Text(layer.name, style = MaterialTheme.typography.labelSmall, color = if (isActiveLayer) Color.White else TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Spacer(Modifier.width(5.dp))
                        Row(
                            modifier = Modifier.weight(1f).fillMaxHeight().horizontalScroll(hScroll),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            for (fIdx in 0 until project.frameCount) {
                                val isCurrent = fIdx == currentFrameIndex
                                val hold = project.effectiveHoldForFrame(fIdx)
                                val cellFrame = layer.frames.getOrNull(fIdx)
                                val tag = cellFrame?.tag ?: FrameTag.NONE
                                val marker = project.sceneMarkers.firstOrNull { it.frameIndex == fIdx }
                                val inRange = fIdx in project.effectiveLoopStart..project.effectiveLoopEnd
                                val cellWidth = (46 + (hold - 1) * 18).coerceAtMost(118).dp
                                Box(
                                    modifier = Modifier
                                        .width(cellWidth)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(7.dp))
                                        .border(
                                            width = if (isCurrent) 2.dp else 1.dp,
                                            color = when {
                                                isCurrent -> BrandPink
                                                tag != FrameTag.NONE -> Color(tag.colorArgb).copy(alpha = 0.8f)
                                                else -> StudioOutline
                                            },
                                            shape = RoundedCornerShape(7.dp),
                                        )
                                        .clickable { onSelectLayer(layerIdx); onSelectFrame(fIdx) },
                                ) {
                                    FrameThumbnailCanvas(project, layerIdx, fIdx, revision, Modifier.fillMaxSize())
                                    if (project.hasLoopRange && !inRange) {
                                        Box(Modifier.fillMaxSize().background(Color(0x990D0D12)))
                                    }
                                    if (hold > 1) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(2.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(OnionPrevBlue)
                                                .padding(horizontal = 3.dp, vertical = 1.dp),
                                        ) {
                                            Text("×$hold", color = Color.White, fontSize = 8.sp, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    if (tag != FrameTag.NONE) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(2.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(Color(tag.colorArgb))
                                                .padding(horizontal = 3.dp, vertical = 1.dp),
                                        ) {
                                            Text(tag.shortLabel, color = Color.White, fontSize = 7.sp, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    if (marker != null) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopCenter)
                                                .padding(top = 1.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(Color(marker.colorArgb))
                                                .padding(horizontal = 3.dp),
                                        ) {
                                            Text(marker.name.take(5), color = Color(0xFF0D0D12), fontSize = 6.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                        }
                                    }
                                    if (project.cameraKeyframes.any { it.frameIndex == fIdx }) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(2.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(Color(0xDD00A6FF))
                                                .padding(horizontal = 3.dp, vertical = 1.dp),
                                        ) {
                                            Text("KF", color = Color.White, fontSize = 7.sp, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(2.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(if (isCurrent) BrandPink else Color(0xAA0D0D12))
                                            .padding(horizontal = 3.dp, vertical = 1.dp),
                                    ) {
                                        Text("${fIdx + 1}", color = Color.White, fontSize = 8.sp, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                // Live Audio Waveform Strip when audio track is imported
                project.audioTrack?.let { audio ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .padding(horizontal = 6.dp)
                            .clickable(onClick = onTapAudioTrack),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = StudioSurfaceHigh,
                            border = BorderStroke(0.5.dp, BrandPink.copy(alpha = 0.5f)),
                            modifier = Modifier.width(92.dp).fillMaxHeight(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 6.dp),
                            ) {
                                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = if (audio.isMuted) TextTertiary else BrandPink, modifier = Modifier.size(13.dp))
                                Text("Audio", style = MaterialTheme.typography.labelSmall, color = if (audio.isMuted) TextTertiary else BrandPinkSoft, maxLines = 1)
                            }
                        }
                        Spacer(Modifier.width(5.dp))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (audio.isMuted) StudioSurfaceHigh else BrandPinkContainer.copy(alpha = 0.45f))
                                .border(0.5.dp, BrandPink.copy(alpha = 0.35f), RoundedCornerShape(6.dp)),
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 3.dp)) {
                                val peaks = audio.waveformPeaks
                                if (peaks.isNotEmpty()) {
                                    val barW = size.width / peaks.size
                                    val color = if (audio.isMuted) TextTertiary else BrandPink
                                    peaks.forEachIndexed { idx, amp ->
                                        val h = (amp * size.height).coerceAtLeast(3f)
                                        val y = (size.height - h) / 2f
                                        drawRoundRect(
                                            color = color,
                                            topLeft = Offset(idx * barW, y),
                                            size = Size((barW * 0.65f).coerceAtLeast(1.5f), h),
                                            cornerRadius = CornerRadius(2f, 2f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BottomToolStrip(
    activeTool: DrawingTool,
    onionEnabled: Boolean,
    hasAudio: Boolean,
    hasCameraKeyframes: Boolean,
    hasGuides: Boolean,
    onSelectTool: (DrawingTool) -> Unit,
) {
    val tools = listOf(
        Triple(DrawingTool.DRAW, Icons.Rounded.Edit, "Draw"),
        Triple(DrawingTool.SELECT, Icons.Rounded.NearMe, "Select"),
        Triple(DrawingTool.SHAPES, Icons.Rounded.CropSquare, "Shapes"),
        Triple(DrawingTool.TEXT, Icons.Rounded.Title, "Text"),
        Triple(DrawingTool.FILL, Icons.Rounded.FormatColorFill, "Fill"),
        Triple(DrawingTool.EYEDROPPER, Icons.Rounded.Colorize, "Pick"),
        Triple(DrawingTool.ERASER, Icons.Rounded.AutoFixNormal, "Eraser"),
        Triple(DrawingTool.LAYERS, Icons.Rounded.Layers, "Layers"),
        Triple(DrawingTool.ONION, Icons.Rounded.FilterNone, "Onion"),
        Triple(DrawingTool.GUIDES, Icons.Rounded.Straighten, "Guides"),
        Triple(DrawingTool.CAMERA, Icons.Rounded.Videocam, "Camera"),
        Triple(DrawingTool.AUDIO, Icons.Rounded.MusicNote, "Audio"),
        Triple(DrawingTool.MEDIA, Icons.Rounded.Image, "Media"),
    )

    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()
    val canScrollLeft = scrollState.value > 0
    val canScrollRight = scrollState.value < scrollState.maxValue

    Surface(
        color = StudioBlack,
        border = BorderStroke(0.5.dp, StudioOutlineSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .horizontalScroll(scrollState)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("bottom_tool_strip_scroll"),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tools.forEach { (tool, icon, label) ->
                    val isSelected = activeTool == tool
                    val tint = when {
                        isSelected -> BrandPink
                        tool == DrawingTool.ONION && onionEnabled -> OnionPrevBlue
                        tool == DrawingTool.GUIDES && hasGuides -> OnionPrevBlue
                        tool == DrawingTool.CAMERA && hasCameraKeyframes -> OnionPrevBlue
                        tool == DrawingTool.AUDIO && hasAudio -> BrandPinkSoft
                        else -> TextSecondary
                    }
                    Column(
                        modifier = Modifier
                            .width(56.dp)
                            .height(50.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) BrandPinkContainer.copy(alpha = 0.55f) else Color.Transparent)
                            .clickable { onSelectTool(tool) }
                            .testTag("bottom_tool_${tool.name.lowercase()}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.height(2.dp))
                        Text(label, style = MaterialTheme.typography.labelSmall, color = tint, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                    }
                }
            }

            // Left edge fade + chevron hint when tools are scrolled off-screen to the left
            if (canScrollLeft) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxHeight()
                        .width(34.dp)
                        .background(
                            Brush.horizontalGradient(listOf(StudioBlack, StudioBlack.copy(alpha = 0.8f), Color.Transparent))
                        )
                        .clickable {
                            coroutineScope.launch {
                                scrollState.animateScrollTo((scrollState.value - 180).coerceAtLeast(0))
                            }
                        },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = "Scroll Tools Left",
                        tint = BrandPinkSoft,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Right edge fade + chevron hint when more tools sit off-screen to the right
            if (canScrollRight) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .width(34.dp)
                        .background(
                            Brush.horizontalGradient(listOf(Color.Transparent, StudioBlack.copy(alpha = 0.8f), StudioBlack))
                        )
                        .clickable {
                            coroutineScope.launch {
                                scrollState.animateScrollTo((scrollState.value + 180).coerceAtMost(scrollState.maxValue))
                            }
                        },
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "Scroll Tools Right",
                        tint = BrandPinkSoft,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TweenGeneratorDialog(
    currentFrameIndex: Int,
    frameCount: Int,
    onDismiss: () -> Unit,
    onGenerate: (count: Int, easing: TweenEasing) -> Unit,
) {
    var count by remember { mutableIntStateOf(3) }
    var easing by remember { mutableStateOf(TweenEasing.EASE_IN_OUT) }
    val canTween = currentFrameIndex < frameCount - 1

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Auto Motion Tween", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                Text(
                    if (canTween) {
                        "Interpolates transforms and matching strokes smoothly from Frame ${currentFrameIndex + 1} to Frame ${currentFrameIndex + 2}."
                    } else {
                        "Move to any frame before the last frame (and add a destination pose on the next frame) to generate in-betweens."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )

                if (canTween) {
                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("In-Between Frames", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("$count frames", fontFamily = MonoFontFamily, color = BrandPink, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = count.toFloat(),
                            onValueChange = { count = it.roundToInt() },
                            valueRange = 1f..8f,
                            steps = 6,
                            colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                        )
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TweenEasing.entries.forEach { e ->
                            val active = easing == e
                            FilterChip(
                                selected = active,
                                onClick = { easing = e },
                                label = { Text(e.label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BrandPinkContainer,
                                    selectedLabelColor = BrandPinkSoft,
                                    containerColor = StudioSurfaceHigh,
                                    labelColor = TextSecondary,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
                    if (canTween) {
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { onGenerate(count, easing) },
                            colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                            Spacer(Modifier.width(6.dp))
                            Text("Generate", color = Color.White)
                        }
                    }
                }
            }
        }
    }
}
