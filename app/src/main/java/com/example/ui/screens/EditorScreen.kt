package com.example.ui.screens

import android.Manifest
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Square
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AlignHorizontalCenter
import androidx.compose.material.icons.rounded.AlignVerticalCenter
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ControlPointDuplicate
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.ViewModule
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.offset
import com.example.R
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
import com.example.data.model.LayerTransform
import com.example.data.model.ModelSheetPreset
import com.example.data.model.ProjectData
import com.example.data.model.SafeZoneMode
import com.example.data.model.SelectMode
import com.example.data.model.ShapeKind
import com.example.data.model.SymmetryMode
import com.example.data.model.TweenEasing
import com.example.engine.ProjectBackupManager
import kotlinx.coroutines.launch
import com.example.ui.components.AddTextElementDialog
import com.example.ui.components.ColorPickerDialog
import com.example.ui.components.CreativeFxStudioDialog
import com.example.ui.components.CreativeFxTab
import com.example.ui.components.ExportAnimationDialog
import com.example.ui.components.ExposureSheetDialog
import com.example.ui.components.FrameThumbnailCanvas
import com.example.ui.components.GradientStyleRow
import com.example.ui.components.GuidesInspectorContent
import com.example.ui.components.InteractiveAnimationCanvas
import androidx.compose.material.icons.rounded.History
import com.example.ui.components.LayerEffectsInspectorContent
import com.example.ui.components.LipSyncDialog
import com.example.engine.MediaImportDestination
import com.example.ui.components.LiveMirrorOverlay
import com.example.ui.components.MediaEditorDialog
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
import com.example.ui.components.ActionBurstDialog
import com.example.ui.components.AiStudioChatDialog
import com.example.ui.components.BeatSyncDialog
import com.example.ui.components.CelShadeDialog
import com.example.ui.components.CycleGuideDialog
import com.example.ui.components.KeyframeEditorDialog
import com.example.ui.components.MoveSelectedCellsDialog
import com.example.ui.components.SceneManagerDialog
import com.example.engine.TimelineCellRef
import com.example.ui.components.FinishingAndModelSheetDialog
import com.example.ui.components.LayerCleanupDialog
import com.example.ui.components.LoopCheckerDialog
import com.example.ui.components.PaletteSetsDialog
import com.example.ui.components.ParticleFxDialog
import com.example.cloud.CloudMediaInspector
import com.example.cloud.CloudSyncStatus
import com.example.data.local.EditorUiPrefs
import com.example.data.model.ProjectSummary
import com.example.ui.components.CloudBackupSheet
import com.example.ui.components.CloudSyncBadge
import com.example.ui.components.CopyMoveSelectionDialog
import com.example.ui.components.SaveFramesAsAssetDialog
import com.example.ui.components.FrameContentsSheet
import com.example.ui.components.SelectionActionStrip
import com.example.ui.components.ProjectStatsDialog
import com.example.ui.components.StudioHubAction
import com.example.ui.components.StudioHubSection
import com.example.ui.components.WideStudioHubPanel
import com.example.ui.components.RigAndParallaxDialog
import com.example.ui.components.SquashStretchDialog
import com.example.ui.components.StrokeCleanupDialog
import com.example.ui.components.AudioTrimFeedbackBadge
import com.example.ui.components.AudioTrimWaveformStrip
import com.example.ui.components.ClipTrimHandlesOverlay
import com.example.ui.components.ScrubFeedbackBadge
import com.example.ui.components.TIMELINE_MAX_ZOOM
import com.example.ui.components.TIMELINE_MIN_ZOOM
import com.example.ui.components.TIMELINE_TRIM_SIDE_PAD_DP
import com.example.ui.components.TimelinePlayheadLine
import com.example.ui.components.TrimAccentAmber
import com.example.ui.components.CameraTimelineTrackRow
import com.example.ui.components.ReferenceTimelineTrackRow
import com.example.ui.components.SfxClipTimelineLane
import com.example.ui.components.SfxDragFeedbackBadge
import com.example.ui.components.SfxLaneAccent
import com.example.ui.components.SnapGuideColor
import com.example.ui.components.TimelineSnapGuideLine
import com.example.ui.components.TrimDragSide
import com.example.ui.components.TrimFeedbackBadge
import com.example.ui.components.VoiceoverTimelineTrackRow
import com.example.ui.components.collectSnapTargets
import com.example.ui.components.computeFrameSpans
import com.example.ui.components.computeRulerTimecodeLabel
import com.example.ui.components.detectLayerTypeBadge
import com.example.ui.components.resolvePlayheadFrame
import com.example.ui.components.resolveTrimEndFrame
import com.example.ui.components.resolveTrimStartFrame
import com.example.ui.components.snapFrameToTargets
import com.example.ui.components.CANVAS_MAX_ZOOM
import com.example.ui.components.CANVAS_MIN_ZOOM
import com.example.ui.components.computeCanvasPanBounds
import com.example.ui.components.computeTimelineEdgeScrollDelta
import androidx.compose.ui.zIndex
import com.example.ui.components.timelineCellWidthDp
import com.example.ui.components.timelineGapDp
import com.example.ui.components.TransitionsDialog
import com.example.ui.components.UndoHistoryDialog
import com.example.ui.components.AiTextFxDialog
import com.example.ui.components.DockSnapPreviewOverlay
import com.example.ui.components.DraggableQuickToolRail
import com.example.ui.components.FullscreenCanvasHudAndSheet
import com.example.ui.components.QuickToolDockEdge
import com.example.ui.components.BottomBarCategory
import com.example.ui.components.TOOL_SEARCH_HIGHLIGHT_DURATION_MS
import com.example.ui.components.TextAnimationDialog
import com.example.ui.components.TextInspectorContent
import com.example.ui.components.TextSubTab
import com.example.ui.components.TextToAudioDialog
import com.example.ui.components.ToolSearchDialog
import com.example.ui.components.ToolSearchEntry
import com.example.ui.components.WideInspectorTab
import com.example.ui.components.WideLeftToolSidebar
import com.example.ui.components.WideRightInspectorSidebar
import com.example.ui.components.classifyFormFactor
import com.example.ui.components.findActivity
import com.example.ui.components.loadQuickToolDockEdge
import com.example.ui.components.saveQuickToolDockEdge
import com.example.data.model.KeyframeEasing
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
import com.example.ui.theme.StudioWarning
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.data.model.ControllerType
import com.example.engine.DrawingControllerManager
import com.example.engine.DrawingInputDispatcher
import com.example.ui.components.AddLayerTypeDialog
import com.example.ui.components.LayerMoreOptionsButton
import com.example.ui.components.OrganizeLayerDialog
import com.example.ui.components.TimelineHiddenRestorePill
import com.example.ui.components.TimelineMinimizedBar
import com.example.ui.components.TimelineSheetMode
import com.example.ui.components.ViewDrawingsBanner
import com.example.ui.components.vdc.DirectionalSettingsSheet
import com.example.ui.components.vdc.HybridSettingsSheet
import com.example.ui.components.vdc.JoystickSettingsSheet
import com.example.ui.components.vdc.MouseSettingsSheet
import com.example.ui.components.vdc.PrecisionSettingsSheet
import com.example.ui.components.vdc.TouchpadSettingsSheet
import com.example.ui.components.vdc.VirtualControllerOverlayHost
import com.example.ui.components.vdc.VirtualControllerSelectorSheet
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
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current

    var canvasZoom by remember { mutableFloatStateOf(1f) }
    var canvasPan by remember { mutableStateOf(Offset.Zero) }
    var canvasPanMode by remember { mutableStateOf(false) }
    var liveMirrorStroke by remember { mutableStateOf<com.example.data.model.StrokeElement?>(null) }
    var pendingMediaEdit by remember { mutableStateOf<Pair<android.net.Uri, MediaImportDestination>?>(null) }
    var quickToolDockEdge by remember(context) { mutableStateOf(loadQuickToolDockEdge(context)) }
    var quickToolHoverEdge by remember { mutableStateOf<QuickToolDockEdge?>(null) }
    var compactStageWpx by remember { mutableFloatStateOf(1f) }
    var compactStageHpx by remember { mutableFloatStateOf(1f) }
    var showFullscreenToolsSheet by remember { mutableStateOf(false) }
    var fullscreenLandscapeRequested by remember { mutableStateOf(false) }
    var wideLeftRailOnRight by remember { mutableStateOf(false) }
    var isWideLayout by remember { mutableStateOf(false) }
    val editorUiPrefs = remember(context) { EditorUiPrefs(context) }
    var timelineZoom by remember { mutableFloatStateOf(editorUiPrefs.loadTimelineZoom(1f)) }
    var showToolSearchDialog by remember { mutableStateOf(false) }
    var highlightedToolId by remember { mutableStateOf<String?>(null) }
    var highlightNonce by remember { mutableIntStateOf(0) }
    var forcedBottomCategory by remember { mutableStateOf<BottomBarCategory?>(null) }
    var forcedCategoryNonce by remember { mutableIntStateOf(0) }
    var quickRenameTargetId by remember { mutableStateOf<String?>(null) }
    var quickRenameDraft by remember { mutableStateOf("") }
    var quickRenameFolderDraft by remember { mutableStateOf("") }
    var showAddLayerDialog by remember { mutableStateOf(false) }
    var timelineSheetMode by remember { mutableStateOf(editorUiPrefs.loadTimelineSheetMode(TimelineSheetMode.NORMAL)) }
    var organizeLayerIndex by remember { mutableStateOf<Int?>(null) }
    var showFramesToAssetDialog by remember { mutableStateOf(false) }
    var framesToAssetSelectedOnly by remember { mutableStateOf(false) }
    var showCopyMoveDialog by remember { mutableStateOf(false) }
    var copyMoveInitialMove by remember { mutableStateOf(false) }
    var showCreativeFxDialog by remember { mutableStateOf(false) }
    var creativeFxInitialTab by remember { mutableStateOf(CreativeFxTab.ADJUST) }

    val vdcManager = remember(context) { DrawingControllerManager(context) }
    val vdcStore by vdcManager.store.collectAsStateWithLifecycle()

    LaunchedEffect(highlightNonce) {
        if (highlightNonce > 0) {
            kotlinx.coroutines.delay(TOOL_SEARCH_HIGHLIGHT_DURATION_MS)
            highlightedToolId = null
        }
    }
    LaunchedEffect(state.currentFrameIndex, state.activeLayerIndex, state.project?.id) {
        vdcManager.cancelActiveStroke()
    }
    LaunchedEffect(state.isFullscreenPreview, fullscreenLandscapeRequested) {
        val activity = findActivity(context)
        if (!state.isFullscreenPreview) {
            showFullscreenToolsSheet = false
            fullscreenLandscapeRequested = false
        }
        if (activity != null) {
            val controller = WindowCompat.getInsetsController(activity.window, view)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (state.isFullscreenPreview) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
            activity.requestedOrientation = if (state.isFullscreenPreview && fullscreenLandscapeRequested) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val lp = activity.window.attributes
                lp.layoutInDisplayCutoutMode = if (state.isFullscreenPreview) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                }
                activity.window.attributes = lp
            }
        }
    }
    DisposableEffect(vdcManager, context, view) {
        onDispose {
            vdcManager.cancelActiveStroke()
            findActivity(context)?.let { activity ->
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val lp = activity.window.attributes
                    lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                    activity.window.attributes = lp
                }
                WindowCompat.getInsetsController(activity.window, view)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) pendingMediaEdit = uri to MediaImportDestination.CANVAS_LAYER
    }

    val stickerPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) pendingMediaEdit = uri to MediaImportDestination.CANVAS_STICKER
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importAudio(uri)
    }

    val assetPackagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importAssetPackageFromUri(uri)
    }

    val shareExportedAsset: (java.io.File) -> Unit = { file ->
        runCatching {
            val uri = androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(android.content.Intent.createChooser(sendIntent, "Export Animation Asset"))
        }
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
        if (uri != null) pendingMediaEdit = uri to MediaImportDestination.REFERENCE_WINDOW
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
        when {
            state.isFullscreenPreview && showFullscreenToolsSheet -> showFullscreenToolsSheet = false
            state.isFullscreenPreview -> {
                fullscreenLandscapeRequested = false
                viewModel.toggleFullscreenPreview()
            }
            else -> viewModel.closeProjectAndSave(onBack)
        }
    }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { msg ->
            val pendingUndo = state.pendingAssetUndoSnapshot != null && !state.showAssetLibrarySheet
            val savedAssetId = state.lastSavedNewAssetId
            when {
                pendingUndo -> {
                    val res = snackbarHostState.showSnackbar(
                        message = msg,
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Long,
                    )
                    if (res == SnackbarResult.ActionPerformed) {
                        viewModel.undoLastAssetMutation()
                    } else {
                        viewModel.clearPendingAssetUndo()
                    }
                }
                savedAssetId != null -> {
                    val res = snackbarHostState.showSnackbar(
                        message = msg,
                        actionLabel = "Rename",
                        duration = SnackbarDuration.Long,
                    )
                    if (res == SnackbarResult.ActionPerformed) {
                        val asset = state.symbols.firstOrNull { it.id == savedAssetId }
                        if (asset != null) {
                            quickRenameTargetId = asset.id
                            quickRenameDraft = asset.name
                            quickRenameFolderDraft = asset.folder
                        }
                    } else {
                        viewModel.clearLastSavedNewAssetId()
                    }
                }
                else -> {
                    snackbarHostState.showSnackbar(msg)
                }
            }
            viewModel.clearStatusMessage()
        }
    }

    val project = state.project

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBlack)
            .then(if (state.isFullscreenPreview) Modifier else Modifier.statusBarsPadding())
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown || project == null) return@onPreviewKeyEvent false
                when {
                    ev.isCtrlPressed && ev.isShiftPressed && ev.key == Key.Z -> {
                        viewModel.redo(); true
                    }
                    ev.isCtrlPressed && ev.key == Key.Z -> {
                        viewModel.undo(); true
                    }
                    ev.isCtrlPressed && ev.key == Key.Y -> {
                        viewModel.redo(); true
                    }
                    ev.key == Key.Spacebar -> {
                        viewModel.togglePlayback(); true
                    }
                    ev.key == Key.DirectionLeft -> {
                        viewModel.stepFrame(-1); true
                    }
                    ev.key == Key.DirectionRight -> {
                        viewModel.stepFrame(1); true
                    }
                    ev.key == Key.O -> {
                        viewModel.toggleOnionSkinQuick(); true
                    }
                    ev.key == Key.G -> {
                        viewModel.toggleGrid(); true
                    }
                    ev.key == Key.K -> {
                        viewModel.setShowKeyframeDialog(true); true
                    }
                    ev.key == Key.F -> {
                        viewModel.toggleFullscreenPreview(); true
                    }
                    ev.key == Key.LeftBracket -> {
                        val layer = project.layers.getOrNull(state.activeLayerIndex)
                        val curEnd = if (state.linkTrimAllLayers) project.effectiveLoopEnd else (layer?.effectiveTrimEnd(project.frameCount) ?: (project.frameCount - 1))
                        viewModel.setTrimRange(state.currentFrameIndex.coerceAtMost(curEnd), curEnd); true
                    }
                    ev.key == Key.RightBracket -> {
                        val layer = project.layers.getOrNull(state.activeLayerIndex)
                        val curStart = if (state.linkTrimAllLayers) project.effectiveLoopStart else (layer?.effectiveTrimStart(project.frameCount) ?: 0)
                        viewModel.setTrimRange(curStart, state.currentFrameIndex.coerceAtLeast(curStart)); true
                    }
                    !ev.isCtrlPressed && ev.key == Key.S -> {
                        viewModel.splitClipAtPlayhead(); true
                    }
                    ev.key == Key.Equals || ev.key == Key.Plus || ev.key == Key.NumPadAdd -> {
                        timelineZoom = (timelineZoom + 0.2f).coerceAtMost(TIMELINE_MAX_ZOOM); true
                    }
                    ev.key == Key.Minus || ev.key == Key.NumPadSubtract -> {
                        timelineZoom = (timelineZoom - 0.2f).coerceAtLeast(TIMELINE_MIN_ZOOM); true
                    }
                    !ev.isCtrlPressed && ev.key == Key.Zero -> {
                        timelineZoom = 1f; true
                    }
                    else -> false
                }
            },
    ) {
        val formFactor = classifyFormFactor(maxWidth)
        val isWide = formFactor.isWideScreen
        SideEffect {
            if (isWideLayout != isWide) isWideLayout = isWide
        }

        if (state.isLoading || project == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = BrandPink)
            }
            return@BoxWithConstraints
        }

        val onToggleRecordVoiceAction: () -> Unit = {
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
        }

        val canvasContent: @Composable (Modifier) -> Unit = { canvasMod ->
            Box(modifier = canvasMod) {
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
                brushTuning = state.brushTuning,
                blurStrength = state.blurStrength,
                shapeKind = state.shapeKind,
                shapeFilled = state.shapeFilled,
                gradientStyle = state.gradientStyle,
                gradientEndColorArgb = state.gradientEndColorArgb,
                selectMode = state.selectMode,
                selectedElementId = state.selectedElementId,
                selectedElementIds = state.selectedElementIds,
                selectedLassoPolygon = state.selectedLassoPolygon,
                selectionMoveOnly = state.selectionMoveOnly,
                isPlaying = state.isPlaying,
                isFullscreen = state.isFullscreenPreview,
                revision = state.revision,
                zoom = canvasZoom,
                panOffset = canvasPan,
                panModeEnabled = canvasPanMode,
                flipHorizontal = state.flipHorizontal,
                flipVertical = state.flipVertical,
                stylusOnlyMode = state.stylusOnlyMode,
                pressureCurve = state.pressureCurve,
                applyCamera = state.isPlaying || (state.applyCameraPreview && state.activeTool != DrawingTool.CAMERA),
                showCameraViewfinder = !state.isPlaying && state.activeTool == DrawingTool.CAMERA,
                showGuides = !state.isPlaying && (project.guideConfig.mode != GuideMode.OFF || project.modelSheetPreset != ModelSheetPreset.OFF || project.safeZoneMode != SafeZoneMode.OFF),
                showMotionHeatmap = state.showMotionHeatmap,
                showRigOverlay = state.showRigOverlay,
                showCrossSceneOnion = state.showCrossSceneOnion,
                showMotionArc = state.showMotionArc,
                soloLayerIndex = state.viewDrawingsLayerIndex,
                liveTransitionFromBitmap = state.liveTransitionFromBitmap,
                liveTransitionType = state.liveTransitionType,
                liveTransitionProgress = state.liveTransitionProgress,
                onZoomPanChange = { z, p -> canvasZoom = z; canvasPan = p },
                onStrokeCommit = viewModel::addStroke,
                onFillTap = viewModel::handleFillTap,
                onEyedropperTap = viewModel::pickColorFromCanvas,
                onSelectTap = viewModel::selectStrokeAt,
                onTextTap = { x, y ->
                    val hit = viewModel.selectTextElementAt(x, y, switchToTextTool = true, openTextSubBar = false)
                    if (hit) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    hit
                },
                onTextDoubleTap = { x, y ->
                    val hit = viewModel.selectTextElementAt(x, y, switchToTextTool = true, openTextSubBar = true)
                    if (hit) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    hit
                },
                onDragStart = { viewModel.recordUndoCheckpoint(if (state.activeTool == DrawingTool.TEXT) "Move text" else "Move element") },
                onRulerGesture = { cx, cy, angle ->
                    viewModel.updateGuideConfig { it.copy(centerX = cx, centerY = cy, angleDeg = angle) }
                },
                onGuideGesture = { nextGuide ->
                    viewModel.updateGuideConfig { nextGuide }
                },
                onClearSelection = viewModel::clearSelection,
                onSmudgeStart = viewModel::sampleColorForSmudge,
                onLassoCommit = { poly ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.selectElementsInLasso(poly)
                },
                onEditStrokeNode = viewModel::updateSelectedStrokePoint,
                onTransformSelectionDelta = { scale, rot, px, py ->
                    viewModel.transformSelectionAroundPivot(scale, rot, px, py, recordUndo = false)
                },
                onRigPoseDrag = viewModel::nudgeActiveLayerTransform,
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
                onSelectDrag = viewModel::dragCanvasSelection,
                onToggleFullscreen = viewModel::toggleFullscreenPreview,
                onActiveStrokeChange = { liveMirrorStroke = it },
                virtualControllerManager = vdcManager,
                virtualControllerStore = vdcStore,
                modifier = Modifier.fillMaxSize(),
            )
            val soloIdx = state.viewDrawingsLayerIndex
            val soloLayer = if (soloIdx != null) project.layers.getOrNull(soloIdx) else null
            if (soloLayer != null && !state.isPlaying) {
                ViewDrawingsBanner(
                    layerName = soloLayer.name,
                    onExit = viewModel::clearViewDrawingsMode,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp),
                )
            }
            val selCount = if (state.selectedElementIds.isNotEmpty()) state.selectedElementIds.size else if (state.selectedElementId != null) 1 else 0
            val isLassoMode = state.activeTool == DrawingTool.SELECT && state.selectMode == SelectMode.LASSO
            if (!state.isPlaying && state.activeTool == DrawingTool.SELECT && selCount > 0) {
                SelectionActionStrip(
                    selectedCount = selCount,
                    isLassoMode = isLassoMode,
                    lassoOp = state.lassoSelectionOp,
                    onLassoOpChange = viewModel::setLassoSelectionOp,
                    onExtractToNewLayer = viewModel::extractSelectionToNewLayer,
                    onCopyToClipboard = viewModel::copySelectedElements,
                    onOpenCopyTo = {
                        copyMoveInitialMove = false
                        showCopyMoveDialog = true
                    },
                    onOpenMoveTo = {
                        copyMoveInitialMove = true
                        showCopyMoveDialog = true
                    },
                    onSaveAsAsset = { viewModel.saveSelectionAsSymbol("") },
                    onRecolor = viewModel::recolorSelectedStroke,
                    onCycleOpacity = viewModel::cycleSelectionOpacity,
                    onFlipHorizontal = { viewModel.flipSelectedElements(horizontal = true) },
                    onDuplicate = viewModel::duplicateSelectedStroke,
                    onDelete = viewModel::deleteSelectedStroke,
                    onClearSelection = viewModel::clearSelection,
                    moveOnlyActive = state.selectionMoveOnly,
                    onToggleMoveOnly = viewModel::toggleSelectionMoveOnly,
                    onOpenCreativeFx = {
                        creativeFxInitialTab = CreativeFxTab.ADJUST
                        showCreativeFxDialog = true
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Studio Top Bar (hidden in Full Screen for unobstructed canvas)
            if (!state.isFullscreenPreview) {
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
                    onOpenToolSearch = { showToolSearchDialog = true },
                    highlightedToolId = highlightedToolId,
                    onExportClick = { viewModel.setShowExportDialog(true) },
                    sceneTitle = if (isWide) "${project.title}  ·  ${project.activeSceneName}" else null,
                    onToggleWideSidebar = if (isWide) viewModel::toggleWideSidebar else null,
                    wideSidebarOpen = state.wideSidebarOpen,
                    onOpenSettings = if (isWide) { { viewModel.setShowSettingsDialog(true) } } else null,
                    drawingControllerActive = vdcStore.enabled,
                    onOpenDrawingController = { vdcManager.showSelectorSheet = true },
                    cloudSyncStatus = CloudMediaInspector.resolveTopBarStatus(
                        isSyncing = state.isCloudSyncing,
                        hasError = state.cloudSyncError,
                        lastSyncedMs = state.lastCloudSyncMs,
                        missingMediaCount = state.missingMediaCount,
                    ),
                    missingMediaCount = state.missingMediaCount,
                    onCloudSyncClick = { viewModel.setShowCloudBackupSheet(true) },
                )
            }

            if (isWide) {
                // Wide-screen Tablet / Desktop / TV dual-sidebar studio workspace
                val wideToolSidebar: @Composable () -> Unit = {
                    WideLeftToolSidebar(
                        formFactor = formFactor,
                        activeTool = state.activeTool,
                        activeShape = state.shapeKind,
                        activeColorArgb = state.brushColorArgb,
                        onionEnabled = project.onionSkin.enabled,
                        guidesActive = project.guideConfig.mode != GuideMode.OFF,
                        showRigOverlay = state.showRigOverlay,
                        showCrossSceneOnion = state.showCrossSceneOnion,
                        rulerActive = project.guideConfig.mode == GuideMode.RULER,
                        blurActive = state.activeTool == DrawingTool.DRAW && state.brushStyle == BrushStyle.BLUR_BRUSH,
                        drawingControllerActive = vdcStore.enabled,
                        isFullscreen = state.isFullscreenPreview,
                        panModeEnabled = canvasPanMode,
                        dockedOnRight = wideLeftRailOnRight,
                        onSelectTool = { tool ->
                            canvasPanMode = false
                            when (tool) {
                                DrawingTool.MEDIA -> photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                                else -> {
                                    viewModel.selectTool(tool)
                                    if (!state.wideSidebarOpen) viewModel.toggleWideSidebar()
                                    if (tool == DrawingTool.LAYERS) {
                                        viewModel.setWideInspectorTab(WideInspectorTab.LAYERS)
                                    } else {
                                        viewModel.setWideInspectorTab(WideInspectorTab.TOOLS)
                                    }
                                }
                            }
                        },
                        onOpenColorPicker = { viewModel.setShowColorPicker(true) },
                        onOpenBrushes = { viewModel.setShowBrushesSheet(true) },
                        onOpenAssets = { viewModel.openAssetSheet(com.example.ui.components.AssetSheetTab.LIBRARY) },
                        onToggleRuler = viewModel::toggleRuler,
                        onSelectBlur = viewModel::selectBlurBrush,
                        onQuickShape = { shape ->
                            viewModel.setShapeKind(shape)
                            viewModel.selectTool(DrawingTool.SHAPES)
                            if (!state.wideSidebarOpen) viewModel.toggleWideSidebar()
                            viewModel.setWideInspectorTab(WideInspectorTab.TOOLS)
                        },
                        onToggleRig = viewModel::toggleRigOverlay,
                        onToggleCrossSceneOnion = viewModel::toggleCrossSceneOnion,
                        onOpenDrawingController = { vdcManager.showSelectorSheet = true },
                        onToggleFullscreen = viewModel::toggleFullscreenPreview,
                        onTogglePanMode = { canvasPanMode = !canvasPanMode },
                        onToggleDockSide = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            wideLeftRailOnRight = !wideLeftRailOnRight
                        },
                        onOpenAiStudio = { viewModel.setWideInspectorTab(WideInspectorTab.AI) },
                        onOpenExport = { viewModel.setShowExportDialog(true) },
                        onClearFrame = viewModel::clearActiveLayerOnCurrentFrame,
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(
                            horizontal = if (state.isFullscreenPreview) 0.dp else 4.dp,
                            vertical = if (state.isFullscreenPreview) 0.dp else 4.dp,
                        ),
                    horizontalArrangement = Arrangement.spacedBy(if (state.isFullscreenPreview) 0.dp else 6.dp),
                ) {
                    if (!state.isFullscreenPreview && !wideLeftRailOnRight) {
                        wideToolSidebar()
                    }

                    // Center stage: Canvas + Transport + Multi-Layer Timeline
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(if (state.isFullscreenPreview) 0.dp else 4.dp),
                    ) {
                        canvasContent(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )

                        if (!state.isFullscreenPreview) {
                            PlaybackTransportBar(
                            project = project,
                            currentFrameIndex = state.currentFrameIndex,
                            isPlaying = state.isPlaying,
                            isLooping = state.isLooping,
                            playAllScenes = state.playAllScenes,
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
                            onTogglePlayAllScenes = viewModel::togglePlayAllScenes,
                        )
                        }

                        if (!state.isFullscreenPreview) {
                            EditorTimelineDock(
                                project = project,
                                state = state,
                                viewModel = viewModel,
                                haptic = haptic,
                                timelineZoom = timelineZoom,
                                onTimelineZoomChange = { next ->
                                    val clamped = next.coerceIn(TIMELINE_MIN_ZOOM, TIMELINE_MAX_ZOOM)
                                    timelineZoom = clamped
                                    editorUiPrefs.saveTimelineZoom(clamped)
                                },
                                timelineSheetMode = timelineSheetMode,
                                onTimelineSheetModeChange = { mode ->
                                    timelineSheetMode = mode
                                    editorUiPrefs.saveTimelineSheetMode(mode)
                                },
                                isWide = true,
                                highlightedToolId = highlightedToolId,
                                onAddLayer = { showAddLayerDialog = true },
                                onOrganizeLayer = { idx -> organizeLayerIndex = idx },
                                onPickSfx = { sfxPickerLauncher.launch(arrayOf("audio/*")) },
                                onPickReference = {
                                    referencePickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onTapAudioTrack = {
                                    viewModel.selectTool(DrawingTool.AUDIO)
                                    viewModel.setWideInspectorTab(WideInspectorTab.TOOLS)
                                },
                                onTurnSelectedCellsToAsset = {
                                    framesToAssetSelectedOnly = true
                                    showFramesToAssetDialog = true
                                },
                            )
                        }
                    }

                    // Right docked tabbed Inspector (Tools / Layers / Scenes + Curves / Live AI Director)
                    if (!state.isFullscreenPreview && state.wideSidebarOpen) {
                        WideRightInspectorSidebar(
                            width = formFactor.rightInspectorWidth,
                            activeTab = state.wideInspectorTab,
                            onSelectTab = viewModel::setWideInspectorTab,
                            onCollapse = viewModel::toggleWideSidebar,
                            project = project,
                            currentFrameIndex = state.currentFrameIndex,
                            activeLayerIndex = state.activeLayerIndex,
                            showRigOverlay = state.showRigOverlay,
                            showMotionArc = state.showMotionArc,
                            showCrossSceneOnion = state.showCrossSceneOnion,
                            showLayerFxMode = state.showLayerFxMode,
                            onSetLayerFxMode = { fx ->
                                viewModel.setShowLayerFxMode(fx)
                                viewModel.selectTool(DrawingTool.LAYERS)
                            },
                            onToggleRigOverlay = viewModel::toggleRigOverlay,
                            onToggleMotionArc = viewModel::toggleMotionArc,
                            onToggleCrossSceneOnion = viewModel::toggleCrossSceneOnion,
                            onSwitchScene = viewModel::switchScene,
                            onUpdateSceneTransition = viewModel::updateSceneTransition,
                            onOpenSceneManager = { viewModel.setShowSceneManagerDialog(true) },
                            onOpenKeyframeEditor = { viewModel.setShowKeyframeDialog(true) },
                            onSelectKeyframeEasing = viewModel::setCurrentFrameEasing,
                            onAutoInterpolateKeyframes = { viewModel.bakeKeyframeInterpolation() },
                            aiMessages = state.aiChatMessages,
                            aiIsThinking = state.aiIsThinking,
                            aiThinkingLabel = state.aiThinkingLabel,
                            onSendAiMessage = viewModel::sendAiChatMessage,
                            onGenerateAnimatic = viewModel::generateAiAnimatic,
                            onSetAiImageAsBg = viewModel::setAiImageAsBgLayer,
                            onExportVideoNow = viewModel::exportVideoFromAiChat,
                            onPreviewLoopNow = viewModel::previewLoopFromAiChat,
                            onClearAiChat = viewModel::clearAiChat,
                            toolsContent = {
                                val activeLayer = project.layers.getOrNull(state.activeLayerIndex)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = when (state.activeTool) {
                                            DrawingTool.DRAW -> "Brush & Symmetry"
                                            DrawingTool.ERASER -> "Eraser"
                                            DrawingTool.SHAPES -> "Shapes"
                                            DrawingTool.FILL -> "Paint Bucket"
                                            DrawingTool.EYEDROPPER -> "Eyedropper"
                                            DrawingTool.SELECT -> "Select & Transform"
                                            DrawingTool.TEXT -> "Text Studio"
                                            DrawingTool.ONION -> "Onion Skin"
                                            DrawingTool.LAYERS -> if (state.showLayerFxMode) "Layer FX & Grading" else "Layers (${project.layers.size})"
                                            DrawingTool.CAMERA -> "CineCam Camera"
                                            DrawingTool.GUIDES -> "Ruler & Perspective"
                                            DrawingTool.AUDIO -> if (state.showSfxMode) "Frame SFX & Scrub" else "Audio & Lip-Sync"
                                            else -> "Tool Controls"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (activeLayer != null) {
                                        Text(
                                            text = "${activeLayer.name} · ${project.fps}f",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = MonoFontFamily,
                                            color = BrandPinkSoft,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                InspectorBodyContent(
                                    state = state,
                                    project = project,
                                    viewModel = viewModel,
                                    embeddedInWideSidebar = true,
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
                                    onPickAudio = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                                    onPickSfx = { sfxPickerLauncher.launch(arrayOf("audio/*")) },
                                    onToggleRecordVoice = onToggleRecordVoiceAction,
                                    onOpenFullFxStudio = {
                                        creativeFxInitialTab = CreativeFxTab.ADJUST
                                        showCreativeFxDialog = true
                                    },
                                )
                            },
                            layersContent = {
                                val activeLayer = project.layers.getOrNull(state.activeLayerIndex)
                                if (state.showLayerFxMode && activeLayer != null) {
                                    LayerEffectsInspectorContent(
                                        layerName = activeLayer.name,
                                        effects = com.example.engine.CreativeEffectsEngine.resolveLayerEffectsAtFrame(activeLayer, state.currentFrameIndex),
                                        onUpdateEffects = { transform ->
                                            viewModel.updateLayerEffects(state.activeLayerIndex, transform)
                                        },
                                        onReset = { viewModel.resetLayerEffects(state.activeLayerIndex) },
                                        clipToLayerBelow = activeLayer.clipToLayerBelow,
                                        canClipBelow = state.activeLayerIndex > 0,
                                        onToggleClipMask = { viewModel.toggleLayerClipMask(state.activeLayerIndex) },
                                        parallaxDepth = activeLayer.parallaxDepth,
                                        onUpdateParallax = { d -> viewModel.updateLayerParallaxDepth(state.activeLayerIndex, d) },
                                        onOpenFullFxStudio = {
                                            creativeFxInitialTab = CreativeFxTab.ADJUST
                                            showCreativeFxDialog = true
                                        },
                                        keyframeCount = activeLayer.effectKeyframes.size,
                                        hasCopiedFx = state.copiedLayerEffects != null,
                                        onCopyFx = { viewModel.copyLayerEffects(state.activeLayerIndex) },
                                        onPasteFx = { viewModel.pasteLayerEffects(state.activeLayerIndex) },
                                    )
                                } else {
                                    LayersInspectorContent(
                                        project = project,
                                        activeLayerIndex = state.activeLayerIndex,
                                        viewModel = viewModel,
                                        embeddedInWideSidebar = true,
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
                                    )
                                }
                            },
                            studioContent = {
                                WideStudioHubPanel(
                                    sections = listOf(
                                        StudioHubSection(
                                            title = "Assets & Color",
                                            actions = listOf(
                                                StudioHubAction("Brushes", Icons.Rounded.Brush, BrandPink, testTag = "hub_brushes") { viewModel.setShowBrushesSheet(true) },
                                                StudioHubAction("Assets", Icons.Rounded.Widgets, OnionPrevBlue, testTag = "hub_assets") { viewModel.openAssetSheet(com.example.ui.components.AssetSheetTab.LIBRARY) },
                                                StudioHubAction("Symbols", Icons.Rounded.ViewModule, OnionPrevBlue, testTag = "hub_symbols") { viewModel.setShowSymbolDialog(true) },
                                                StudioHubAction("Color", Icons.Rounded.ColorLens, BrandPink, testTag = "hub_color") { viewModel.setShowColorPicker(true) },
                                                StudioHubAction("Palettes", Icons.Rounded.Palette, Color(0xFFFFD166), testTag = "hub_palettes") { viewModel.setShowPaletteSetsDialog(true) },
                                                StudioHubAction("AI Asset", Icons.Rounded.AutoAwesome, BrandPink, testTag = "hub_ai_asset") { viewModel.openAiAssetDialog() },
                                            ),
                                        ),
                                        StudioHubSection(
                                            title = "Timeline & Scenes",
                                            actions = listOf(
                                                StudioHubAction("Storyboard", Icons.Rounded.GridOn, OnionPrevBlue, testTag = "hub_storyboard") { viewModel.setShowStoryboardDialog(true) },
                                                StudioHubAction("X-Sheet", Icons.Rounded.TableChart, BrandPink, testTag = "hub_xsheet") { viewModel.setShowXSheetDialog(true) },
                                                StudioHubAction("Scenes", Icons.Rounded.Movie, OnionPrevBlue, testTag = "hub_scenes") { viewModel.setShowSceneManagerDialog(true) },
                                                StudioHubAction("Marker", Icons.Rounded.Flag, Color(0xFFFFD166), testTag = "hub_marker") { viewModel.setShowMarkerDialog(true) },
                                                StudioHubAction("Beat Sync", Icons.Rounded.GraphicEq, OnionPrevBlue, testTag = "hub_beats") { viewModel.setShowBeatSyncDialog(true) },
                                                StudioHubAction("Motion Path", Icons.Rounded.Route, BrandPink, testTag = "hub_motion_path") { viewModel.setShowMotionPathDialog(true) },
                                                StudioHubAction("Key Pose", Icons.Rounded.Diamond, Color(0xFFFFD166), testTag = "hub_keyframe") { viewModel.setShowKeyframeDialog(true) },
                                                StudioHubAction("History", Icons.Rounded.History, TextSecondary, testTag = "hub_history") { viewModel.setShowHistoryDialog(true) },
                                            ),
                                        ),
                                        StudioHubSection(
                                            title = "FX & Cleanup",
                                            actions = listOf(
                                                StudioHubAction("Particles", Icons.Rounded.LocalFireDepartment, BrandPink, testTag = "hub_particles") { viewModel.setShowParticleDialog(true) },
                                                StudioHubAction("Rig/Parallax", Icons.Rounded.AccountTree, OnionPrevBlue, testTag = "hub_rig") { viewModel.setShowRigDialog(true) },
                                                StudioHubAction("Cycle Guide", Icons.Rounded.DirectionsRun, OnionPrevBlue, testTag = "hub_cycle") { viewModel.setShowCycleGuideDialog(true) },
                                                StudioHubAction("Squash", Icons.Rounded.Animation, BrandPink, testTag = "hub_squash") { viewModel.setShowSquashDialog(true) },
                                                StudioHubAction("Burst FX", Icons.Rounded.Bolt, Color(0xFFFFD166), testTag = "hub_burst") { viewModel.setShowActionBurstDialog(true) },
                                                StudioHubAction("Cel Shade", Icons.Rounded.WbSunny, Color(0xFFFFD166), testTag = "hub_cel") { viewModel.setShowCelShadeDialog(true) },
                                                StudioHubAction("Look/Finish", Icons.Rounded.AutoFixHigh, BrandPink, testTag = "hub_finishing") { viewModel.setShowFinishingDialog(true) },
                                                StudioHubAction("Layer Clean", Icons.Rounded.CleaningServices, TextSecondary, testTag = "hub_layer_cleanup") { viewModel.setShowLayerCleanupDialog(true) },
                                                StudioHubAction("Stroke Clean", Icons.Rounded.AutoFixNormal, BrandPink, testTag = "hub_stroke_cleanup") { viewModel.setShowStrokeCleanupDialog(true) },
                                                StudioHubAction("Loop Check", Icons.Rounded.Repeat, OnionPrevBlue, testTag = "hub_loop") { viewModel.setShowLoopCheckerDialog(true) },
                                                StudioHubAction("Transitions", Icons.Rounded.MovieFilter, BrandPink, testTag = "hub_transitions") { viewModel.setShowTransitionsDialog(true) },
                                            ),
                                        ),
                                        StudioHubSection(
                                            title = "Audio & Text",
                                            actions = listOf(
                                                StudioHubAction("Voice/Audio", Icons.Rounded.MusicNote, BrandPink, active = state.activeTool == DrawingTool.AUDIO && !state.showSfxMode, testTag = "hub_audio") {
                                                    viewModel.setShowSfxMode(false)
                                                    viewModel.selectTool(DrawingTool.AUDIO)
                                                    viewModel.setWideInspectorTab(WideInspectorTab.TOOLS)
                                                },
                                                StudioHubAction("Frame SFX", Icons.Rounded.SurroundSound, OnionPrevBlue, active = state.activeTool == DrawingTool.AUDIO && state.showSfxMode, testTag = "hub_sfx") {
                                                    viewModel.setShowSfxMode(true)
                                                    viewModel.selectTool(DrawingTool.AUDIO)
                                                    viewModel.setWideInspectorTab(WideInspectorTab.TOOLS)
                                                },
                                                StudioHubAction("Lip-Sync", Icons.Rounded.RecordVoiceOver, BrandPink, testTag = "hub_lipsync") { viewModel.setShowLipSyncDialog(true) },
                                                StudioHubAction("Text Anim", Icons.Rounded.Title, OnionPrevBlue, testTag = "hub_text_anim") { viewModel.setShowTextAnimDialog(true) },
                                                StudioHubAction("Text to Audio", Icons.Rounded.Mic, BrandPink, testTag = "hub_tts") { viewModel.setShowTextToAudioDialog(true) },
                                                StudioHubAction("AI Text FX", Icons.Rounded.AutoAwesome, Color(0xFFFFD166), testTag = "hub_ai_text_fx") { viewModel.setShowAiTextFxDialog(true) },
                                            ),
                                        ),
                                        StudioHubSection(
                                            title = "Overlays & Project",
                                            actions = listOf(
                                                StudioHubAction("Ref Window", Icons.Rounded.PhotoLibrary, BrandPink, active = state.showReferenceOverlay && project.referenceImagePath != null, testTag = "hub_reference") {
                                                    if (project.referenceImagePath == null) {
                                                        referencePickerLauncher.launch(
                                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                        )
                                                    } else {
                                                        viewModel.toggleReferenceOverlay()
                                                    }
                                                },
                                                StudioHubAction("Mini View", Icons.Rounded.PictureInPictureAlt, OnionPrevBlue, active = state.showMiniPreview, testTag = "hub_mini_preview") { viewModel.toggleMiniPreview() },
                                                StudioHubAction("Live Mirror", Icons.Rounded.Flip, Color(0xFF00E5A3), active = state.showLiveMirror, testTag = "hub_live_mirror") { viewModel.toggleLiveMirror() },
                                                StudioHubAction("Heatmap", Icons.Rounded.Radar, Color(0xFFFFD166), active = state.showMotionHeatmap, testTag = "hub_heatmap") { viewModel.toggleMotionHeatmap() },
                                                StudioHubAction("Radial Wheel", Icons.Rounded.Timeline, BrandPink, active = state.showRadialMenu, testTag = "hub_radial") { viewModel.toggleRadialMenu() },
                                                StudioHubAction("Stats", Icons.Rounded.Analytics, OnionPrevBlue, testTag = "hub_stats") { viewModel.setShowStatsDialog(true) },
                                                StudioHubAction("Settings", Icons.Rounded.Settings, TextSecondary, testTag = "hub_settings") { viewModel.setShowSettingsDialog(true) },
                                            ),
                                        ),
                                    ),
                                )
                            },
                        )
                    }
                    if (!state.isFullscreenPreview && wideLeftRailOnRight) {
                        wideToolSidebar()
                    }
                }
            } else {
            // 2. Compact Phone Layout: 4-Edge Draggable Quick Tools Rail + Full Canvas Stage
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onSizeChanged { sz ->
                        compactStageWpx = sz.width.coerceAtLeast(1).toFloat()
                        compactStageHpx = sz.height.coerceAtLeast(1).toFloat()
                    }
                    .padding(
                        horizontal = if (state.isFullscreenPreview) 0.dp else 2.dp,
                        vertical = if (state.isFullscreenPreview) 0.dp else 2.dp,
                    ),
            ) {
                if (state.isFullscreenPreview) {
                    canvasContent(Modifier.fillMaxSize())
                } else {
                    val quickRailComposable: @Composable () -> Unit = {
                        DraggableQuickToolRail(
                            dockEdge = quickToolDockEdge,
                            stageWidthPx = compactStageWpx,
                            stageHeightPx = compactStageHpx,
                            activeTool = state.activeTool,
                            drawingControllerActive = vdcStore.enabled,
                            isFullscreen = state.isFullscreenPreview,
                            panModeEnabled = canvasPanMode,
                            rulerActive = project.guideConfig.mode == GuideMode.RULER,
                            blurActive = state.activeTool == DrawingTool.DRAW && state.brushStyle == BrushStyle.BLUR_BRUSH,
                            highlightedToolId = highlightedToolId,
                            onSelectTool = { tool ->
                                canvasPanMode = false
                                when (tool) {
                                    DrawingTool.MEDIA -> photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                    else -> viewModel.selectTool(tool)
                                }
                            },
                            onToggleRuler = viewModel::toggleRuler,
                            onSelectBlur = viewModel::selectBlurBrush,
                            onOpenDrawingController = { vdcManager.showSelectorSheet = true },
                            onToggleFullscreen = viewModel::toggleFullscreenPreview,
                            onTogglePanMode = { canvasPanMode = !canvasPanMode },
                            onClearFrame = viewModel::clearActiveLayerOnCurrentFrame,
                            onDragHoverEdgeChanged = { quickToolHoverEdge = it },
                            onDockEdgeChange = { newEdge ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                quickToolDockEdge = newEdge
                                saveQuickToolDockEdge(context, newEdge)
                            },
                        )
                    }

                    when (quickToolDockEdge) {
                        QuickToolDockEdge.TOP -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                quickRailComposable()
                                canvasContent(
                                    Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                )
                            }
                        }
                        QuickToolDockEdge.BOTTOM -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                canvasContent(
                                    Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                )
                                quickRailComposable()
                            }
                        }
                        QuickToolDockEdge.LEFT -> {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                quickRailComposable()
                                canvasContent(
                                    Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                            }
                        }
                        QuickToolDockEdge.RIGHT -> {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                canvasContent(
                                    Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                                quickRailComposable()
                            }
                        }
                    }

                    DockSnapPreviewOverlay(hoveredEdge = quickToolHoverEdge)
                }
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
                    onToggleRecordVoice = onToggleRecordVoiceAction,
                    onOpenFullFxStudio = {
                        creativeFxInitialTab = CreativeFxTab.ADJUST
                        showCreativeFxDialog = true
                    },
                )

                // 4. Playback Transport Bar + Quick-Scrub Slider
                PlaybackTransportBar(
                    project = project,
                    currentFrameIndex = state.currentFrameIndex,
                    isPlaying = state.isPlaying,
                    isLooping = state.isLooping,
                    playAllScenes = state.playAllScenes,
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
                    onTogglePlayAllScenes = viewModel::togglePlayAllScenes,
                )

                // 5. Multi-Layer Frame Timeline + Audio Waveform Strip + Hold/Copy/Paste/Tween Controls
                EditorTimelineDock(
                    project = project,
                    state = state,
                    viewModel = viewModel,
                    haptic = haptic,
                    timelineZoom = timelineZoom,
                    onTimelineZoomChange = { next ->
                        val clamped = next.coerceIn(TIMELINE_MIN_ZOOM, TIMELINE_MAX_ZOOM)
                        timelineZoom = clamped
                        editorUiPrefs.saveTimelineZoom(clamped)
                    },
                    timelineSheetMode = timelineSheetMode,
                    onTimelineSheetModeChange = { mode ->
                        timelineSheetMode = mode
                        editorUiPrefs.saveTimelineSheetMode(mode)
                    },
                    isWide = false,
                    highlightedToolId = highlightedToolId,
                    onAddLayer = { showAddLayerDialog = true },
                    onOrganizeLayer = { idx -> organizeLayerIndex = idx },
                    onPickSfx = { sfxPickerLauncher.launch(arrayOf("audio/*")) },
                    onPickReference = {
                        referencePickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onTapAudioTrack = { viewModel.selectTool(DrawingTool.AUDIO) },
                    onTurnSelectedCellsToAsset = {
                        framesToAssetSelectedOnly = true
                        showFramesToAssetDialog = true
                    },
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
                    onOpenBrushes = { viewModel.setShowBrushesSheet(true) },
                    quickBrushes = (state.recentBrushes + state.favoriteBrushes).distinct().take(8),
                    rulerActive = project.guideConfig.mode == GuideMode.RULER,
                    onToggleRuler = viewModel::toggleRuler,
                    onSelectBlur = viewModel::selectBlurBrush,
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
                    onOpenMyAssets = { viewModel.openAssetSheet(com.example.ui.components.AssetSheetTab.MY_ASSETS) },
                    onOpenAssetLibrary = { viewModel.openAssetSheet(com.example.ui.components.AssetSheetTab.LIBRARY) },
                    onOpenAiAssetGenerator = viewModel::openAiAssetDialog,
                    onOpenText = viewModel::openAddTextDialog,
                    onOpenLayerFx = {
                        viewModel.setShowLayerFxMode(true)
                        viewModel.selectTool(DrawingTool.LAYERS)
                    },
                    onOpenFxAdjust = {
                        creativeFxInitialTab = CreativeFxTab.ADJUST
                        showCreativeFxDialog = true
                    },
                    onOpenFxEnhance = {
                        creativeFxInitialTab = CreativeFxTab.ENHANCE
                        showCreativeFxDialog = true
                    },
                    onOpenFxPerspective = {
                        creativeFxInitialTab = CreativeFxTab.PERSPECTIVE
                        showCreativeFxDialog = true
                    },
                    onOpenFxDispersion = {
                        creativeFxInitialTab = CreativeFxTab.DISPERSION
                        showCreativeFxDialog = true
                    },
                    onOpenFxReflection = {
                        creativeFxInitialTab = CreativeFxTab.REFLECTION
                        showCreativeFxDialog = true
                    },
                    onOpenFxOptics = {
                        creativeFxInitialTab = CreativeFxTab.MORE
                        showCreativeFxDialog = true
                    },
                    activeEffects = project.layers.getOrNull(state.activeLayerIndex)?.let { activeLayer ->
                        com.example.engine.CreativeEffectsEngine.resolveLayerEffectsAtFrame(activeLayer, state.currentFrameIndex)
                    } ?: com.example.data.model.LayerEffectConfig(),
                    hasFxKeyframes = project.layers.getOrNull(state.activeLayerIndex)?.effectKeyframes?.isNotEmpty() == true,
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
                    onOpenParticles = { viewModel.setShowParticleDialog(true) },
                    onOpenRig = { viewModel.setShowRigDialog(true) },
                    onOpenBeats = { viewModel.setShowBeatSyncDialog(true) },
                    onOpenPalettes = { viewModel.setShowPaletteSetsDialog(true) },
                    onOpenStats = { viewModel.setShowStatsDialog(true) },
                    onToggleHeatmap = viewModel::toggleMotionHeatmap,
                    heatmapVisible = state.showMotionHeatmap,
                    onOpenFinishing = { viewModel.setShowFinishingDialog(true) },
                    onOpenActionBurst = { viewModel.setShowActionBurstDialog(true) },
                    onOpenLoopChecker = { viewModel.setShowLoopCheckerDialog(true) },
                    onOpenLayerCleanup = { viewModel.setShowLayerCleanupDialog(true) },
                    onOpenStrokeCleanup = { viewModel.setShowStrokeCleanupDialog(true) },
                    onOpenCelShade = { viewModel.setShowCelShadeDialog(true) },
                    onOpenCycleGuide = { viewModel.setShowCycleGuideDialog(true) },
                    onOpenSquash = { viewModel.setShowSquashDialog(true) },
                    onOpenTransitions = { viewModel.setShowTransitionsDialog(true) },
                    onOpenAiStudio = { viewModel.setShowAiStudioDialog(true) },
                    onOpenScenes = { viewModel.setShowSceneManagerDialog(true) },
                    activeTextSubTab = state.activeTextSubTab,
                    openTextCategoryNonce = state.openTextCategoryNonce,
                    onOpenTextFonts = { viewModel.setTextSubTab(TextSubTab.FONTS) },
                    onOpenTextStyles = { viewModel.setTextSubTab(TextSubTab.STYLES) },
                    onOpenTextEffects = { viewModel.setTextSubTab(TextSubTab.EFFECTS) },
                    onOpenTextMotion = { viewModel.setTextSubTab(TextSubTab.MOTION) },
                    onOpenTextAnimation = { viewModel.setShowTextAnimDialog(true) },
                    onOpenTextToAudio = { viewModel.setShowTextToAudioDialog(true) },
                    onOpenAiTextFx = { viewModel.setShowAiTextFxDialog(true) },
                    onRotateSelectedText = { viewModel.rotateSelectedTextBy(15f) },
                    onDuplicateSelectedText = viewModel::duplicateSelectedText,
                    highlightedToolId = highlightedToolId,
                    forceCategory = forcedBottomCategory,
                    forceCategoryNonce = forcedCategoryNonce,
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

        if (state.showLiveMirror) {
            LiveMirrorOverlay(
                project = project,
                currentFrameIndex = state.currentFrameIndex,
                activeLayerIndex = state.activeLayerIndex,
                activeStroke = liveMirrorStroke,
                revision = state.revision,
                onClose = viewModel::toggleLiveMirror,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = if (state.isFullscreenPreview) 56.dp else 64.dp, start = 12.dp),
            )
        }

        pendingMediaEdit?.let { (uri, dest) ->
            MediaEditorDialog(
                sourceUri = uri,
                initialDestination = dest,
                onDismiss = { pendingMediaEdit = null },
                onConfirm = { editedBitmap, chosenDest ->
                    pendingMediaEdit = null
                    viewModel.importEditedPhoto(editedBitmap, chosenDest)
                },
            )
        }

        if (state.isFullscreenPreview) {
            FullscreenCanvasHudAndSheet(
                showToolsSheet = showFullscreenToolsSheet,
                isLandscapeRequested = fullscreenLandscapeRequested,
                activeTool = state.activeTool,
                activeLayerName = project.layers.getOrNull(state.activeLayerIndex)?.name ?: "Layer",
                fps = project.fps,
                canUndo = state.canUndo,
                canRedo = state.canRedo,
                onionEnabled = project.onionSkin.enabled,
                gridEnabled = project.showGrid,
                flipHorizontal = state.flipHorizontal,
                drawingControllerActive = vdcStore.enabled,
                rulerActive = project.guideConfig.mode == GuideMode.RULER,
                blurActive = state.activeTool == DrawingTool.DRAW && state.brushStyle == BrushStyle.BLUR_BRUSH,
                onToggleToolsSheet = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showFullscreenToolsSheet = !showFullscreenToolsSheet
                },
                onCloseToolsSheet = { showFullscreenToolsSheet = false },
                onToggleOrientation = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    fullscreenLandscapeRequested = !fullscreenLandscapeRequested
                },
                onExitFullscreen = {
                    fullscreenLandscapeRequested = false
                    showFullscreenToolsSheet = false
                    viewModel.toggleFullscreenPreview()
                },
                onSelectTool = { tool ->
                    if (tool == DrawingTool.LAYERS) viewModel.setShowLayerFxMode(false)
                    if (tool == DrawingTool.AUDIO) viewModel.setShowSfxMode(false)
                    viewModel.selectTool(tool)
                },
                onToggleRuler = viewModel::toggleRuler,
                onSelectBlur = viewModel::selectBlurBrush,
                onUndo = viewModel::undo,
                onRedo = viewModel::redo,
                onToggleOnion = viewModel::toggleOnionSkinQuick,
                onToggleGrid = viewModel::toggleGrid,
                onToggleFlipH = viewModel::toggleFlipHorizontal,
                onResetZoom = { canvasZoom = 1f; canvasPan = Offset.Zero },
                onOpenDrawingController = { vdcManager.showSelectorSheet = true },
                onClearFrame = viewModel::clearActiveLayerOnCurrentFrame,
                subToolsContent = {
                    InspectorBodyContent(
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
                        onPickAudio = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                        onPickSfx = { sfxPickerLauncher.launch(arrayOf("audio/*")) },
                        onToggleRecordVoice = onToggleRecordVoiceAction,
                        onOpenFullFxStudio = {
                            creativeFxInitialTab = CreativeFxTab.ADJUST
                            showCreativeFxDialog = true
                        },
                    )
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (project != null && vdcStore.enabled) {
            val brushSnapshotProvider: () -> DrawingInputDispatcher.BrushSnapshot = {
                DrawingInputDispatcher.BrushSnapshot(
                    tool = state.activeTool,
                    colorArgb = state.brushColorArgb,
                    sizeNorm = state.brushSizeNorm,
                    opacity = state.brushOpacity,
                    style = state.brushStyle,
                    shapeKind = state.shapeKind,
                    shapeFilled = state.shapeFilled,
                    gradientStyle = state.gradientStyle,
                    gradientEndColorArgb = state.gradientEndColorArgb,
                    guideConfig = project.guideConfig,
                    blurStrength = state.blurStrength,
                )
            }
            VirtualControllerOverlayHost(
                manager = vdcManager,
                store = vdcStore,
                isPlaying = state.isPlaying,
                brushSnapshot = brushSnapshotProvider,
                onStrokeCommit = { stroke ->
                    if (vdcStore.universal.hapticFeedback) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    viewModel.addStroke(stroke)
                },
                onFillTap = viewModel::handleFillTap,
                onEyedropperTap = viewModel::pickColorFromCanvas,
                onSelectTap = viewModel::selectStrokeAt,
                activeTool = state.activeTool,
                activeSelectMode = state.selectMode,
                onLassoCommit = { poly ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.selectElementsInLasso(poly)
                },
                onSelectDrag = viewModel::dragCanvasSelection,
                onSelectDragStart = {
                    viewModel.recordUndoCheckpoint(if (state.activeTool == DrawingTool.TEXT) "Move text" else "Move element")
                },
                onTextTap = { x, y ->
                    val hit = viewModel.selectTextElementAt(x, y, switchToTextTool = true, openTextSubBar = true)
                    if (!hit) {
                        viewModel.setShowTextDialog(true)
                    } else {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                },
                hasSelectedElement = { state.selectedElementId != null || state.selectedElementIds.isNotEmpty() },
                selectedCount = if (state.selectedElementIds.isNotEmpty()) state.selectedElementIds.size else if (state.selectedElementId != null) 1 else 0,
                onSelectionAction = { id ->
                    when (id) {
                        "extract" -> viewModel.extractSelectionToNewLayer()
                        "flip" -> viewModel.flipSelectedElements(horizontal = true)
                        "dup" -> viewModel.duplicateSelectedStroke()
                        "del" -> viewModel.deleteSelectedStroke()
                    }
                },
                onUndo = viewModel::undo,
                onZoomPanDelta = { zFactor, panDelta ->
                    val nextZoom = (canvasZoom * zFactor).coerceIn(CANVAS_MIN_ZOOM, CANVAS_MAX_ZOOM)
                    val (maxPanX, maxPanY) = computeCanvasPanBounds(
                        canvasW = compactStageWpx.coerceAtLeast(300f),
                        canvasH = compactStageHpx.coerceAtLeast(300f),
                        containerW = compactStageWpx.coerceAtLeast(300f),
                        containerH = compactStageHpx.coerceAtLeast(300f),
                        zoom = nextZoom,
                    )
                    canvasZoom = nextZoom
                    canvasPan = Offset(
                        (canvasPan.x + panDelta.x).coerceIn(-maxPanX, maxPanX),
                        (canvasPan.y + panDelta.y).coerceIn(-maxPanY, maxPanY),
                    )
                },
                onSmudgeStart = viewModel::sampleColorForSmudge,
                onUniversalAction = { action ->
                    if (vdcStore.universal.hapticFeedback) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    vdcManager.executeAction(
                        action = action,
                        onUndo = viewModel::undo,
                        onRedo = viewModel::redo,
                        onAdjustBrushSize = { delta ->
                            viewModel.setBrushSize((state.brushSizeNorm + delta).coerceIn(0.004f, 0.065f))
                        },
                        onAdjustBrushOpacity = { delta ->
                            viewModel.setBrushOpacity((state.brushOpacity + delta).coerceIn(0.1f, 1f))
                        },
                        onOpenColorPicker = { viewModel.setShowColorPicker(true) },
                        onZoomDelta = { factor -> canvasZoom = (canvasZoom * factor).coerceIn(CANVAS_MIN_ZOOM, CANVAS_MAX_ZOOM) },
                        onResetZoomPan = { canvasZoom = 1f; canvasPan = Offset.Zero },
                        onFlipH = viewModel::toggleFlipHorizontal,
                        onSelectDrawTool = { viewModel.selectTool(DrawingTool.DRAW) },
                        onSelectEraserTool = { viewModel.selectTool(DrawingTool.ERASER) },
                    )
                },
                modifier = Modifier.fillMaxSize(),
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
        val editingText = state.editingTextElementId?.let { editId ->
            project?.layers?.getOrNull(state.activeLayerIndex)
                ?.frames?.getOrNull(state.currentFrameIndex)
                ?.elements?.firstOrNull { it.id == editId }
                ?.textContent
        } ?: ""
        AddTextElementDialog(
            initialText = editingText,
            isEditing = state.editingTextElementId != null,
            onDismiss = { viewModel.setShowTextDialog(false) },
            onAdd = viewModel::addTextElement,
        )
    }
    if (state.showTextAnimDialog && project != null) {
        val selTxt = viewModel.getSelectedTextElement()
        TextAnimationDialog(
            selectedTextPreview = selTxt?.textContent,
            font = selTxt?.textFont ?: state.textFont,
            style = selTxt?.textStyle ?: state.textStyle,
            effect = selTxt?.textEffect ?: state.textEffect,
            colorArgb = selTxt?.colorArgb ?: state.brushColorArgb,
            effectColorArgb = selTxt?.textEffectColorArgb ?: state.textEffectColorArgb,
            onDismiss = { viewModel.setShowTextAnimDialog(false) },
            onApply = viewModel::applyTextAnimation,
        )
    }
    if (state.showTextToAudioDialog && project != null) {
        TextToAudioDialog(
            initialText = viewModel.getSelectedTextElement()?.textContent,
            isBusy = state.isSynthesizingTts,
            onDismiss = { viewModel.setShowTextToAudioDialog(false) },
            onGenerate = viewModel::generateTextToAudio,
        )
    }
    if (state.showAiTextFxDialog && project != null) {
        AiTextFxDialog(
            initialText = viewModel.getSelectedTextElement()?.textContent,
            isBusy = state.isGeneratingAiTextFx,
            onDismiss = { viewModel.setShowAiTextFxDialog(false) },
            onGenerate = viewModel::generateAiTextFx,
        )
    }
    if (state.showBrushesSheet && project != null) {
        com.example.ui.components.BrushesBottomSheet(
            activeBrush = state.brushStyle,
            activeTuning = state.brushTuning,
            favoriteBrushes = state.favoriteBrushes,
            recentBrushes = state.recentBrushes,
            customPresets = state.customBrushPresets,
            onSelectBrush = { style ->
                viewModel.selectTool(DrawingTool.DRAW)
                viewModel.setBrushStyle(style)
            },
            onToggleFavorite = viewModel::toggleFavoriteBrush,
            onApplyTuning = viewModel::setBrushTuning,
            onSaveCustomPreset = viewModel::saveCustomBrushPreset,
            onApplyCustomPreset = viewModel::applyCustomBrushPreset,
            onDeleteCustomPreset = viewModel::deleteCustomBrushPreset,
            onDismiss = { viewModel.setShowBrushesSheet(false) },
        )
    }
    if (state.showAssetLibrarySheet && project != null) {
        com.example.ui.components.AssetLibraryBottomSheet(
            initialTab = state.assetSheetInitialTab,
            myAssets = state.symbols,
            hasSelection = state.selectedElementId != null || state.selectedElementIds.isNotEmpty(),
            onInsertLibraryAsset = viewModel::insertLibraryAsset,
            onSaveLibraryAssetToMine = viewModel::saveLibraryAssetToMyAssets,
            onSaveSelectionToMyAssets = viewModel::saveSelectionAsSymbol,
            onInsertMyAsset = { sym ->
                viewModel.insertSymbol(sym)
                viewModel.closeAssetSheet()
            },
            onInsertMyAssetElement = { el, label ->
                viewModel.insertElementsToCanvas(listOf(el), label, closeSheets = true)
            },
            onReorderMyAssetElement = viewModel::reorderElementInSymbol,
            onRemoveMyAssetElement = viewModel::removeElementFromSymbol,
            onExtractMyAssetElement = viewModel::extractElementAsNewSymbol,
            onDeleteMyAsset = viewModel::deleteSymbol,
            onRenameMyAsset = viewModel::renameSymbol,
            onSetMyAssetFolder = viewModel::updateSymbolFolder,
            onTogglePinMyAsset = viewModel::togglePinSymbol,
            onMergeMyAssets = viewModel::mergeSelectedSymbols,
            pendingUndoLabel = state.pendingAssetUndoLabel,
            onUndoAssetMutation = viewModel::undoLastAssetMutation,
            onDismissUndo = viewModel::clearPendingAssetUndo,
            onDuplicateMyAsset = viewModel::duplicateSymbol,
            onExportMyAssetPng = viewModel::exportSymbolAsPng,
            onExportMyAssetPackage = { sym ->
                viewModel.exportSymbolAsPackage(sym, shareExportedAsset)
            },
            onExportAnimationAsAsset = {
                framesToAssetSelectedOnly = false
                showFramesToAssetDialog = true
            },
            onImportAssetPackage = {
                assetPackagePickerLauncher.launch(arrayOf("application/json", "application/octet-stream", "*/*"))
            },
            onImportPhotoSticker = {
                stickerPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onOpenAiGenerator = viewModel::openAiAssetDialog,
            savedFxLooks = state.savedFxPresets,
            onApplyFxLook = { look ->
                viewModel.applyFxLookFromAssets(look)
                viewModel.closeAssetSheet()
            },
            onDeleteFxLook = viewModel::deleteFxPreset,
            onDismiss = viewModel::closeAssetSheet,
        )
    }
    val orgIdx = organizeLayerIndex
    val orgLayer = if (orgIdx != null && project != null) project.layers.getOrNull(orgIdx) else null
    if (orgIdx != null && orgLayer != null && project != null) {
        OrganizeLayerDialog(
            layerIndex = orgIdx,
            layer = orgLayer,
            totalLayers = project.layers.size,
            isViewingDrawings = state.viewDrawingsLayerIndex == orgIdx,
            onDismiss = { organizeLayerIndex = null },
            onRename = { newName -> viewModel.renameLayer(orgIdx, newName) },
            onMoveUp = {
                if (orgIdx < project.layers.lastIndex) {
                    viewModel.moveLayer(orgIdx, +1)
                    organizeLayerIndex = orgIdx + 1
                }
            },
            onMoveDown = {
                if (orgIdx > 0) {
                    viewModel.moveLayer(orgIdx, -1)
                    organizeLayerIndex = orgIdx - 1
                }
            },
            onToggleVisibility = { viewModel.toggleLayerVisibility(orgIdx) },
            onToggleViewDrawings = { viewModel.toggleViewDrawingsLayer(orgIdx) },
        )
    }

    if (showAddLayerDialog && project != null) {
        AddLayerTypeDialog(
            hasAudioTrack = project.audioTrack != null,
            hasReference = project.referenceImagePath != null,
            hasVideoTrace = project.layers.any {
                it.name.contains("Video", ignoreCase = true) || it.name.contains("Roto", ignoreCase = true)
            },
            sfxCount = project.sfxClips.size,
            onDismiss = { showAddLayerDialog = false },
            onSelectDrawingLayer = {
                showAddLayerDialog = false
                viewModel.addLayer()
            },
            onSelectTextLayer = {
                showAddLayerDialog = false
                viewModel.addNamedLayer("Text")
                viewModel.selectTool(DrawingTool.TEXT)
            },
            onSelectAudioLayer = {
                showAddLayerDialog = false
                audioPickerLauncher.launch(arrayOf("audio/*"))
            },
            onSelectVoiceover = {
                showAddLayerDialog = false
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
            onSelectSfx = {
                showAddLayerDialog = false
                sfxPickerLauncher.launch(arrayOf("audio/*"))
            },
            onSelectImageLayer = {
                showAddLayerDialog = false
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onSelectReferenceLayer = {
                showAddLayerDialog = false
                referencePickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onSelectVideoTrace = {
                showAddLayerDialog = false
                videoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                )
            },
            onSelectCameraTrack = {
                showAddLayerDialog = false
                viewModel.enableCameraTrackOnTimeline()
                viewModel.setShowKeyframeDialog(true)
            },
        )
    }
    quickRenameTargetId?.let { targetId ->
        AlertDialog(
            onDismissRequest = {
                quickRenameTargetId = null
                viewModel.clearLastSavedNewAssetId()
            },
            containerColor = StudioSurfaceHigh,
            title = { Text("Organize Saved Asset", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = quickRenameDraft,
                        onValueChange = { quickRenameDraft = it.take(28) },
                        singleLine = true,
                        label = { Text("Asset name") },
                        modifier = Modifier.fillMaxWidth().testTag("quick_rename_asset_input"),
                    )
                    OutlinedTextField(
                        value = quickRenameFolderDraft,
                        onValueChange = { quickRenameFolderDraft = it.take(24) },
                        singleLine = true,
                        label = { Text("Folder (optional)") },
                        placeholder = { Text("e.g. Characters, Props, FX") },
                        modifier = Modifier.fillMaxWidth().testTag("quick_folder_asset_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.renameAndMoveSymbol(targetId, quickRenameDraft, quickRenameFolderDraft)
                        quickRenameTargetId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                    modifier = Modifier.testTag("quick_rename_asset_save"),
                ) {
                    Text("Save", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    quickRenameTargetId = null
                    viewModel.clearLastSavedNewAssetId()
                }) {
                    Text("Skip", color = TextSecondary)
                }
            },
        )
    }
    if (state.showAiAssetDialog && project != null) {
        com.example.ui.components.AiAssetGeneratorDialog(
            uiState = state.aiAssetUiState,
            onGenerate = viewModel::generateAiAsset,
            onAddToCanvas = viewModel::insertLibraryAsset,
            onSaveToMyAssets = viewModel::saveLibraryAssetToMyAssets,
            onDismiss = viewModel::closeAiAssetDialog,
        )
    }
    if (state.showColorPicker && project != null) {
        ColorPickerDialog(
            initialColorArgb = state.brushColorArgb,
            savedPalette = state.savedPalette,
            onDismiss = { viewModel.setShowColorPicker(false) },
            onColorSelected = { color ->
                if (state.activeTool == DrawingTool.TEXT) {
                    viewModel.setTextPrimaryColor(color)
                } else if (state.activeTool == DrawingTool.SELECT && state.selectedElementId != null) {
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
            activeLayerIndex = state.activeLayerIndex,
            linkTrimAllLayers = state.linkTrimAllLayers,
            onWatermarkChange = viewModel::setWatermarkText,
            onDismiss = { viewModel.setShowExportDialog(false) },
            onStartExport = viewModel::exportAnimation,
            onGallerySaved = viewModel::notifyStatus,
        )
    }
    if (state.showSymbolDialog && project != null) {
        SymbolLibraryDialog(
            symbols = state.symbols,
            hasSelection = state.selectedElementId != null || state.selectedElementIds.isNotEmpty(),
            onSaveSymbol = viewModel::saveSelectionAsSymbol,
            onInsertSymbol = viewModel::insertSymbol,
            onInsertSingleElement = { el, label ->
                viewModel.insertElementsToCanvas(listOf(el), label, closeSheets = true)
            },
            onReorderSymbolElement = viewModel::reorderElementInSymbol,
            onRemoveSymbolElement = viewModel::removeElementFromSymbol,
            onExtractSymbolElement = viewModel::extractElementAsNewSymbol,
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
    if (state.showParticleDialog && project != null) {
        ParticleFxDialog(
            frameCount = project.frameCount,
            fps = project.fps,
            onBake = viewModel::bakeParticleFxLayer,
            onDismiss = { viewModel.setShowParticleDialog(false) },
        )
    }
    if (state.showRigDialog && project != null) {
        val activeLayer = project.layers.getOrNull(state.activeLayerIndex)
        if (activeLayer != null) {
            RigAndParallaxDialog(
                layer = activeLayer,
                frameCount = project.frameCount,
                currentFrameIndex = state.currentFrameIndex,
                onUpdateParallax = { d -> viewModel.updateLayerParallaxDepth(state.activeLayerIndex, d) },
                onUpdateRigOverlay = { rig -> viewModel.updateLayerRig(state.activeLayerIndex, rig) },
                onBakeSwing = viewModel::bakeRigSwing,
                onDismiss = { viewModel.setShowRigDialog(false) },
            )
        }
    }
    if (state.showBeatSyncDialog && project != null) {
        BeatSyncDialog(
            frameCount = project.frameCount,
            fps = project.fps,
            onStampBeats = viewModel::stampBeatMarkers,
            onDismiss = { viewModel.setShowBeatSyncDialog(false) },
        )
    }
    if (state.showPaletteSetsDialog && project != null) {
        PaletteSetsDialog(
            project = project,
            activeColorArgb = state.brushColorArgb,
            savedPalette = state.savedPalette,
            paletteSets = state.paletteSets,
            onApplyPalette = viewModel::applyPaletteSet,
            onSavePaletteSet = viewModel::savePaletteSet,
            onDeletePaletteSet = viewModel::deletePaletteSet,
            onGlobalRecolor = viewModel::applyGlobalRecolor,
            onDismiss = { viewModel.setShowPaletteSetsDialog(false) },
        )
    }
    if (state.showStatsDialog && project != null) {
        ProjectStatsDialog(
            project = project,
            heatmapEnabled = state.showMotionHeatmap,
            onToggleHeatmap = viewModel::toggleMotionHeatmap,
            onJumpToFrame = viewModel::selectFrame,
            onDismiss = { viewModel.setShowStatsDialog(false) },
        )
    }
    if (state.showFinishingDialog && project != null) {
        FinishingAndModelSheetDialog(
            project = project,
            currentFrameIndex = state.currentFrameIndex,
            onUpdateOverlay = viewModel::updateScreenOverlay,
            onUpdateModelSheet = viewModel::updateModelSheetPreset,
            onUpdateSafeZone = viewModel::updateSafeZoneMode,
            onUpdateLetterbox = viewModel::updateLetterboxPreset,
            onDismiss = { viewModel.setShowFinishingDialog(false) },
        )
    }
    if (state.showActionBurstDialog && project != null) {
        ActionBurstDialog(
            currentFrameIndex = state.currentFrameIndex,
            onBakeBurst = viewModel::bakeActionBurstLayer,
            onDismiss = { viewModel.setShowActionBurstDialog(false) },
        )
    }
    if (state.showLoopCheckerDialog && project != null) {
        LoopCheckerDialog(
            project = project,
            onBridgeLoop = viewModel::bridgeLoopFrames,
            onDismiss = { viewModel.setShowLoopCheckerDialog(false) },
        )
    }
    if (state.showLayerCleanupDialog && project != null) {
        val activeLayerName = project.layers.getOrNull(state.activeLayerIndex)?.name ?: "Layer"
        val canMergeDown = state.activeLayerIndex > 0 && project.layers.size > 1
        val visibleLayerCount = project.layers.count { it.isVisible }
        LayerCleanupDialog(
            activeLayerName = activeLayerName,
            canMergeDown = canMergeDown,
            visibleLayerCount = visibleLayerCount,
            currentFrameIndex = state.currentFrameIndex,
            onMergeDown = viewModel::mergeActiveLayerDown,
            onFlattenVisible = viewModel::flattenVisibleLayers,
            onSpreadFrameToAll = viewModel::spreadCurrentFrameToAll,
            onTrimBlankTail = viewModel::trimBlankTailFrames,
            onExportContactSheet = viewModel::exportContactSheetPng,
            onBatchExport = viewModel::runQuickBatchExport,
            onDismiss = { viewModel.setShowLayerCleanupDialog(false) },
        )
    }
    if (state.showSquashDialog && project != null) {
        val activeLayerName = project.layers.getOrNull(state.activeLayerIndex)?.name ?: "Layer"
        SquashStretchDialog(
            frameCount = project.frameCount,
            currentFrameIndex = state.currentFrameIndex,
            activeLayerName = activeLayerName,
            onApply = viewModel::applySquashStretch,
            onResetRange = viewModel::resetLayerTransformsInRange,
            onDismiss = { viewModel.setShowSquashDialog(false) },
        )
    }
    if (state.showCycleGuideDialog && project != null) {
        CycleGuideDialog(
            frameCount = project.frameCount,
            onBakeGuide = viewModel::bakeCycleGuideLayer,
            onDismiss = { viewModel.setShowCycleGuideDialog(false) },
        )
    }
    if (state.showCelShadeDialog && project != null) {
        val activeLayerName = project.layers.getOrNull(state.activeLayerIndex)?.name ?: "Layer"
        CelShadeDialog(
            activeLayerName = activeLayerName,
            onBakeCelPass = viewModel::bakeCelShadeLayer,
            onDismiss = { viewModel.setShowCelShadeDialog(false) },
        )
    }
    if (state.showStrokeCleanupDialog && project != null) {
        val activeLayerName = project.layers.getOrNull(state.activeLayerIndex)?.name ?: "Layer"
        StrokeCleanupDialog(
            activeLayerName = activeLayerName,
            currentFrameIndex = state.currentFrameIndex,
            onApply = viewModel::applyStrokeCleanup,
            onDismiss = { viewModel.setShowStrokeCleanupDialog(false) },
        )
    }
    if (state.showTransitionsDialog && project != null) {
        TransitionsDialog(
            frameCount = project.frameCount,
            currentFrameIndex = state.currentFrameIndex,
            onApply = viewModel::applyTransitionOrShake,
            onDismiss = { viewModel.setShowTransitionsDialog(false) },
        )
    }
    if (state.showAiStudioDialog && project != null) {
        AiStudioChatDialog(
            projectTitle = project.title,
            frameCount = project.frameCount,
            currentFrameIndex = state.currentFrameIndex,
            layerCount = project.layers.size,
            fps = project.fps,
            messages = state.aiChatMessages,
            isThinking = state.aiIsThinking,
            thinkingLabel = state.aiThinkingLabel,
            onSendMessage = viewModel::sendAiChatMessage,
            onGenerateAnimatic = viewModel::generateAiAnimatic,
            onSetImageAsBgLayer = viewModel::setAiImageAsBgLayer,
            onExportVideoNow = viewModel::exportVideoFromAiChat,
            onPreviewLoopNow = viewModel::previewLoopFromAiChat,
            onClearChat = viewModel::clearAiChat,
            onDismiss = { viewModel.setShowAiStudioDialog(false) },
        )
    }
    if (state.showSceneManagerDialog && project != null) {
        SceneManagerDialog(
            project = project,
            onSelectScene = viewModel::switchScene,
            onAddScene = viewModel::addScene,
            onDuplicateScene = viewModel::duplicateScene,
            onRenameScene = viewModel::renameScene,
            onUpdateSceneBg = viewModel::updateSceneBackground,
            onMoveScene = viewModel::moveScene,
            onDeleteScene = viewModel::deleteScene,
            onUpdateSceneTransition = viewModel::updateSceneTransition,
            onUpdateSceneAudioMix = viewModel::updateSceneAudioMix,
            onDismiss = { viewModel.setShowSceneManagerDialog(false) },
        )
    }
    if (state.showCloudBackupSheet && project != null) {
        val audit = remember(project, state.revision) { CloudMediaInspector.inspect(project) }
        val warningText = when {
            audit.missingPaths.isNotEmpty() ->
                "${audit.missingPaths.size} missing media file(s) detected: ${audit.missingPaths.take(3).joinToString(", ")}. Cloud backups save vector frames, layers, and metadata; local files stay on this device."
            audit.localOnlyLabels.isNotEmpty() ->
                "${audit.localOnlyLabels.size} local media attachment(s) stay on this device (audio/images aren't uploaded in JSON backups)."
            else -> null
        }
        val activeSummary = ProjectSummary(
            id = project.id,
            title = project.title,
            fps = project.fps,
            frameCount = project.frameCount,
            aspectRatio = project.aspectRatio,
            backgroundColorArgb = project.backgroundColorArgb,
            thumbnailPath = null,
            updatedAt = project.updatedAt,
            createdAt = project.createdAt,
        )
        CloudBackupSheet(
            localProjects = listOf(activeSummary),
            activeProjectMediaWarning = warningText,
            onCloudSynced = viewModel::recordCloudSyncTimestamp,
            onRestoredProject = { _ -> viewModel.setShowCloudBackupSheet(false) },
            onDismiss = { viewModel.setShowCloudBackupSheet(false) },
        )
    }
    if (state.showKeyframeDialog && project != null) {
        val activeLayer = project.layers.getOrNull(state.activeLayerIndex)
        val safeF = state.currentFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
        val curFrame = activeLayer?.frames?.getOrNull(safeF)
        val curCam = project.cameraKeyframes.firstOrNull { it.frameIndex == safeF }
        KeyframeEditorDialog(
            sceneName = project.activeSceneName,
            frameIndex = safeF,
            layerName = activeLayer?.name ?: "Layer 1",
            currentTag = curFrame?.tag ?: FrameTag.NONE,
            currentLabel = curFrame?.label ?: "",
            currentEasing = curFrame?.keyframeEasing ?: com.example.data.model.KeyframeEasing.SMOOTH,
            currentTransform = curFrame?.transform ?: LayerTransform(),
            currentCamera = curCam,
            onSaveKeyframe = viewModel::saveKeyframeOnCurrentFrame,
            onAutoInterpolate = viewModel::bakeKeyframeInterpolation,
            onRemoveKeyframe = viewModel::removeKeyframeOnCurrentFrame,
            onDismiss = { viewModel.setShowKeyframeDialog(false) },
        )
    }
    if (state.showFrameContentsSheet && project != null) {
        val fcLayerIdx = (state.frameContentsLayerIndex ?: state.activeLayerIndex).coerceIn(0, project.layers.lastIndex)
        val fcFrameIdx = (state.frameContentsFrameIndex ?: state.currentFrameIndex).coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
        val fcLayer = project.layers.getOrNull(fcLayerIdx)
        val fcFrame = fcLayer?.frames?.getOrNull(fcFrameIdx) ?: com.example.data.model.FrameData()
        if (fcLayer != null) {
            FrameContentsSheet(
                layer = fcLayer,
                layerIndex = fcLayerIdx,
                frameIndex = fcFrameIdx,
                frame = fcFrame,
                revision = state.revision,
                onDismiss = viewModel::closeFrameContentsSheet,
                onReorderElement = { id, toIdx -> viewModel.reorderFrameElement(fcLayerIdx, fcFrameIdx, id, toIdx) },
                onMoveElementStep = { id, delta -> viewModel.moveFrameElementStep(fcLayerIdx, fcFrameIdx, id, delta) },
                onMoveElementToExtreme = { id, toFront -> viewModel.moveFrameElementToExtreme(fcLayerIdx, fcFrameIdx, id, toFront) },
                onToggleElementHidden = { id -> viewModel.toggleFrameElementHidden(fcLayerIdx, fcFrameIdx, id) },
                onSoloElement = { id -> viewModel.soloFrameElement(fcLayerIdx, fcFrameIdx, id) },
                onShowAllElements = { viewModel.showAllFrameElements(fcLayerIdx, fcFrameIdx) },
                onToggleElementLocked = { id -> viewModel.toggleFrameElementLocked(fcLayerIdx, fcFrameIdx, id) },
                onSetElementOpacity = { id, op -> viewModel.setFrameElementOpacity(fcLayerIdx, fcFrameIdx, id, op) },
                onRecolorElement = { id, argb -> viewModel.recolorFrameElement(fcLayerIdx, fcFrameIdx, id, argb) },
                onToggleElementAlphaClip = { id -> viewModel.toggleFrameElementAlphaClip(fcLayerIdx, fcFrameIdx, id) },
                onRenameElement = { id, lbl -> viewModel.renameFrameElement(fcLayerIdx, fcFrameIdx, id, lbl) },
                onDuplicateElement = { id -> viewModel.duplicateFrameElement(fcLayerIdx, fcFrameIdx, id) },
                onExtractElementToNewLayer = { id -> viewModel.extractFrameElementToNewLayer(fcLayerIdx, fcFrameIdx, id) },
                onSelectElementOnCanvas = { id -> viewModel.selectFrameElementOnCanvas(fcLayerIdx, fcFrameIdx, id) },
                onDeleteElement = { id -> viewModel.deleteFrameElement(fcLayerIdx, fcFrameIdx, id) },
            )
        }
    }

    if (state.showMoveCellsDialog && project != null && state.selectedTimelineCells.isNotEmpty()) {
        MoveSelectedCellsDialog(
            project = project,
            selectedCells = state.selectedTimelineCells,
            initialTargetLayer = state.activeLayerIndex,
            onConfirm = viewModel::moveOrCopySelectedTimelineCells,
            onClearCells = viewModel::deleteSelectedTimelineCells,
            onDismiss = { viewModel.setShowMoveCellsDialog(false) },
        )
    }

    if (vdcManager.showSelectorSheet) {
        VirtualControllerSelectorSheet(
            manager = vdcManager,
            store = vdcStore,
            onDismiss = { vdcManager.showSelectorSheet = false },
        )
    }

    if (showFramesToAssetDialog && project != null) {
        val selCountCells = state.selectedTimelineCells.size
        val useCells = framesToAssetSelectedOnly && selCountCells > 0
        val distinctFrameCount = if (useCells) state.selectedTimelineCells.map { it.frameIndex }.distinct().size else project.frameCount
        SaveFramesAsAssetDialog(
            title = if (useCells) "Save Frames as Asset" else "Export Animation as Asset",
            subtitle = if (useCells) "$selCountCells selected cell${if (selCountCells == 1) "" else "s"} → ${distinctFrameCount}f asset"
            else "${project.title} · ${project.frameCount} frame${if (project.frameCount == 1) "" else "s"}",
            defaultName = if (useCells) "${project.title.take(16)} Clip" else "${project.title.take(20)} Anim",
            initialRemoveBg = true,
            onDismiss = { showFramesToAssetDialog = false },
            onSaveAsset = { assetName, removeBg, alsoExport ->
                showFramesToAssetDialog = false
                viewModel.saveAnimationOrCellsAsAsset(
                    name = assetName,
                    removeBackground = removeBg,
                    selectedCellsOnly = useCells,
                    exportFile = alsoExport,
                    onExportedFile = shareExportedAsset,
                )
            },
        )
    }

    if (showCopyMoveDialog && project != null) {
        val selCount = if (state.selectedElementIds.isNotEmpty()) state.selectedElementIds.size else if (state.selectedElementId != null) 1 else 0
        if (selCount > 0) {
            CopyMoveSelectionDialog(
                project = project,
                selectedCount = selCount,
                initialLayerIndex = state.activeLayerIndex,
                initialFrameIndex = state.currentFrameIndex,
                initialMoveMode = copyMoveInitialMove,
                onDismiss = { showCopyMoveDialog = false },
                onConfirm = { targetLayerIdx, targetFrameIdx, move ->
                    showCopyMoveDialog = false
                    viewModel.copyOrMoveSelectionTo(targetLayerIdx, targetFrameIdx, move)
                },
            )
        }
    }

    when (vdcManager.activeSettingsSheetType) {
        ControllerType.JOYSTICK -> JoystickSettingsSheet(
            config = vdcStore.joystick,
            universal = vdcStore.universal,
            onChange = vdcManager::updateJoystick,
            onUpdateUniversal = vdcManager::updateUniversal,
            onReset = { vdcManager.resetController(ControllerType.JOYSTICK) },
            onDismiss = { vdcManager.activeSettingsSheetType = null },
        )
        ControllerType.MOUSE -> MouseSettingsSheet(
            config = vdcStore.mouse,
            universal = vdcStore.universal,
            onChange = vdcManager::updateMouse,
            onUpdateUniversal = vdcManager::updateUniversal,
            onReset = { vdcManager.resetController(ControllerType.MOUSE) },
            onDismiss = { vdcManager.activeSettingsSheetType = null },
        )
        ControllerType.TOUCHPAD -> TouchpadSettingsSheet(
            config = vdcStore.touchpad,
            universal = vdcStore.universal,
            onChange = vdcManager::updateTouchpad,
            onUpdateUniversal = vdcManager::updateUniversal,
            onReset = { vdcManager.resetController(ControllerType.TOUCHPAD) },
            onDismiss = { vdcManager.activeSettingsSheetType = null },
        )
        ControllerType.DIRECTIONAL -> DirectionalSettingsSheet(
            config = vdcStore.directional,
            universal = vdcStore.universal,
            onChange = vdcManager::updateDirectional,
            onUpdateUniversal = vdcManager::updateUniversal,
            onReset = { vdcManager.resetController(ControllerType.DIRECTIONAL) },
            onDismiss = { vdcManager.activeSettingsSheetType = null },
        )
        ControllerType.PRECISION -> PrecisionSettingsSheet(
            config = vdcStore.precision,
            universal = vdcStore.universal,
            onChange = vdcManager::updatePrecision,
            onUpdateUniversal = vdcManager::updateUniversal,
            onReset = { vdcManager.resetController(ControllerType.PRECISION) },
            onDismiss = { vdcManager.activeSettingsSheetType = null },
        )
        ControllerType.HYBRID -> HybridSettingsSheet(
            config = vdcStore.hybrid,
            universal = vdcStore.universal,
            onChange = vdcManager::updateHybrid,
            onUpdateUniversal = vdcManager::updateUniversal,
            onReset = { vdcManager.resetController(ControllerType.HYBRID) },
            onDismiss = { vdcManager.activeSettingsSheetType = null },
        )
        null -> Unit
    }

    if (showCreativeFxDialog && project != null) {
        val activeLayer = project.layers.getOrNull(state.activeLayerIndex)
        if (activeLayer != null) {
            val allSelectedIds = remember(state.selectedElementIds, state.selectedElementId) {
                buildSet {
                    addAll(state.selectedElementIds)
                    state.selectedElementId?.let { add(it) }
                }
            }
            val resolvedTransform = remember(project.layers, state.activeLayerIndex, state.currentFrameIndex) {
                com.example.engine.SceneSequenceEngine.resolveHierarchyTransform(
                    project.layers,
                    state.activeLayerIndex,
                    state.currentFrameIndex,
                )
            }
            CreativeFxStudioDialog(
                layer = activeLayer,
                frameIndex = state.currentFrameIndex,
                frameCount = project.frameCount,
                canvasBackgroundArgb = project.backgroundColorArgb,
                canvasAspectRatio = project.aspectRatio,
                selectedCount = allSelectedIds.size,
                hasCopiedFx = state.copiedLayerEffects != null,
                copiedFx = state.copiedLayerEffects,
                savedPresets = state.savedFxPresets,
                initialTab = creativeFxInitialTab,
                allLayers = project.layers,
                activeLayerIndex = state.activeLayerIndex,
                initialSelectedIds = allSelectedIds,
                initialLassoPolygon = state.selectedLassoPolygon,
                initialLassoOp = state.lassoSelectionOp,
                resolvedTransform = resolvedTransform,
                resolvedLayerTransformProvider = { lIdx, fIdx ->
                    com.example.engine.SceneSequenceEngine.resolveHierarchyTransform(project.layers, lIdx, fIdx)
                },
                initialBrushColorArgb = state.brushColorArgb,
                initialBrushSizeNorm = state.brushSizeNorm,
                initialBrushStyle = state.brushStyle,
                initialBrushOpacity = state.brushOpacity,
                initialBrushStabilizer = state.brushStabilizer,
                quickBrushes = (state.recentBrushes + state.favoriteBrushes).distinct().take(8),
                trackerTags = project.trackerTags,
                onSplitLassoInSession = { frame, poly, existingIds, op, t ->
                    viewModel.splitFrameForFxSession(frame, poly, existingIds, op, t)
                },
                onCommitSession = { workingFrame, workingFx, selIds, polys, paintStrokes, isolated, didModify, maskSettings, keepBackup, crossLayer, batchRange, trackByTagId, onDone ->
                    viewModel.commitFxStudioSession(
                        layerIndex = state.activeLayerIndex,
                        frameIndex = state.currentFrameIndex,
                        workingFrame = workingFrame,
                        workingFx = workingFx,
                        selectedIds = selIds,
                        selectionMaskPolygons = polys,
                        isolatedPaintStrokes = paintStrokes,
                        isolatedMode = isolated,
                        resolvedTransform = resolvedTransform,
                        didModifySelectionOrElements = didModify,
                        maskSettings = maskSettings,
                        keepBackupLayer = keepBackup,
                        crossLayerEnabled = crossLayer,
                        batchFrameRange = batchRange,
                        trackByTagId = trackByTagId,
                        onComplete = onDone,
                    )
                },
                onSaveLookToAssets = { name, fx, tagName ->
                    viewModel.saveFxLookToAssets(name, fx, tagName)
                },
                onUpdateEffects = { transform ->
                    viewModel.updateLayerEffects(state.activeLayerIndex, transform)
                },
                onResetEffects = { viewModel.resetLayerEffects(state.activeLayerIndex) },
                onCopyFx = { viewModel.copyLayerEffects(state.activeLayerIndex) },
                onPasteFx = { viewModel.pasteLayerEffects(state.activeLayerIndex) },
                onApplyFxToAllLayers = { viewModel.applyLayerEffectsToAll(state.activeLayerIndex) },
                onSavePreset = { name, fx -> viewModel.saveFxPreset(name, fx) },
                onDeletePreset = { id -> viewModel.deleteFxPreset(id) },
                onApplyPreset = { preset -> viewModel.applyFxPresetToLayer(state.activeLayerIndex, preset) },
                onJumpToFrame = { idx -> viewModel.selectFrame(idx) },
                onSetKeyframe = { idx, fx, easing -> viewModel.setLayerFxKeyframe(state.activeLayerIndex, idx, fx, easing) },
                onRemoveKeyframe = { idx -> viewModel.removeLayerFxKeyframe(state.activeLayerIndex, idx) },
                onClearKeyframes = { viewModel.clearLayerFxKeyframes(state.activeLayerIndex) },
                onBakePerspectiveSelection = { tx, ty, sx, sy ->
                    viewModel.applyPerspectiveToSelection(tx, ty, sx, sy)
                },
                onBakeCornerPerspectiveSelection = { corners ->
                    viewModel.applyCornerPerspectiveToSelection(corners)
                },
                onBakeDispersionSelection = { fx ->
                    viewModel.bakeDispersionOnSelection(fx)
                },
                onBakeReflectionSelection = { fx ->
                    viewModel.bakeReflectionOnSelection(fx)
                },
                onDismiss = { showCreativeFxDialog = false },
            )
        }
    }

    if (showToolSearchDialog) {
        val currentProject = project
        ToolSearchDialog(
            onDismiss = { showToolSearchDialog = false },
            onSelectTool = { entry: ToolSearchEntry ->
                showToolSearchDialog = false
                highlightedToolId = entry.id
                highlightNonce += 1
                entry.bottomCategory?.let { cat ->
                    forcedBottomCategory = cat
                    forcedCategoryNonce += 1
                }
                when (entry.id) {
                    "draw_brush" -> viewModel.selectTool(DrawingTool.DRAW)
                    "draw_brushes" -> viewModel.setShowBrushesSheet(true)
                    "draw_eraser" -> viewModel.selectTool(DrawingTool.ERASER)
                    "draw_ruler" -> viewModel.toggleRuler()
                    "draw_blur" -> viewModel.selectBlurBrush()
                    "draw_smudge" -> {
                        viewModel.setBrushStyle(BrushStyle.SMUDGE)
                        viewModel.selectTool(DrawingTool.DRAW)
                    }
                    "draw_cleanup" -> viewModel.setShowStrokeCleanupDialog(true)
                    "draw_radial" -> viewModel.toggleRadialMenu()
                    "cat_shapes" -> viewModel.selectTool(DrawingTool.SHAPES)
                    "shape_oval" -> { viewModel.setShapeKind(ShapeKind.OVAL); viewModel.selectTool(DrawingTool.SHAPES) }
                    "shape_rect" -> { viewModel.setShapeKind(ShapeKind.RECT); viewModel.selectTool(DrawingTool.SHAPES) }
                    "shape_line" -> { viewModel.setShapeKind(ShapeKind.LINE); viewModel.selectTool(DrawingTool.SHAPES) }
                    "shape_tri" -> { viewModel.setShapeKind(ShapeKind.TRIANGLE); viewModel.selectTool(DrawingTool.SHAPES) }
                    "shape_star" -> { viewModel.setShapeKind(ShapeKind.STAR); viewModel.selectTool(DrawingTool.SHAPES) }
                    "shape_arrow" -> { viewModel.setShapeKind(ShapeKind.ARROW); viewModel.selectTool(DrawingTool.SHAPES) }
                    "shape_fill" -> {
                        viewModel.setShapeFilled(!state.shapeFilled)
                        viewModel.selectTool(DrawingTool.SHAPES)
                    }
                    "shape_grad" -> {
                        val all = GradientStyle.entries
                        viewModel.setGradientStyle(all[(all.indexOf(state.gradientStyle) + 1) % all.size])
                        viewModel.selectTool(DrawingTool.SHAPES)
                    }
                    "sel_stroke" -> { viewModel.setSelectMode(SelectMode.STROKE); viewModel.selectTool(DrawingTool.SELECT) }
                    "sel_lasso" -> { viewModel.setSelectMode(SelectMode.LASSO); viewModel.selectTool(DrawingTool.SELECT) }
                    "sel_layer" -> { viewModel.setSelectMode(SelectMode.LAYER); viewModel.selectTool(DrawingTool.SELECT) }
                    "sel_symbols" -> viewModel.setShowSymbolDialog(true)
                    "txt_add" -> viewModel.openAddTextDialog()
                    "txt_fonts" -> { viewModel.selectTool(DrawingTool.TEXT); viewModel.setTextSubTab(TextSubTab.FONTS) }
                    "txt_styles" -> { viewModel.selectTool(DrawingTool.TEXT); viewModel.setTextSubTab(TextSubTab.STYLES) }
                    "txt_effects" -> { viewModel.selectTool(DrawingTool.TEXT); viewModel.setTextSubTab(TextSubTab.EFFECTS) }
                    "txt_motion" -> { viewModel.selectTool(DrawingTool.TEXT); viewModel.setTextSubTab(TextSubTab.MOTION) }
                    "txt_anim" -> viewModel.setShowTextAnimDialog(true)
                    "txt_tts" -> viewModel.setShowTextToAudioDialog(true)
                    "txt_ai_fx" -> viewModel.setShowAiTextFxDialog(true)
                    "txt_dup" -> viewModel.duplicateSelectedText()
                    "col_fill" -> viewModel.selectTool(DrawingTool.FILL)
                    "col_pick" -> viewModel.selectTool(DrawingTool.EYEDROPPER)
                    "col_wheel" -> viewModel.setShowColorPicker(true)
                    "col_palettes" -> viewModel.setShowPaletteSetsDialog(true)
                    "asset_mine" -> viewModel.openAssetSheet(com.example.ui.components.AssetSheetTab.MY_ASSETS)
                    "asset_library" -> viewModel.openAssetSheet(com.example.ui.components.AssetSheetTab.LIBRARY)
                    "asset_ai" -> viewModel.openAiAssetDialog()
                    "stg_onion" -> viewModel.selectTool(DrawingTool.ONION)
                    "stg_layers" -> {
                        viewModel.setShowLayerFxMode(false)
                        viewModel.selectTool(DrawingTool.LAYERS)
                    }
                    "stg_fx" -> {
                        viewModel.setShowLayerFxMode(true)
                        viewModel.selectTool(DrawingTool.LAYERS)
                    }
                    "cat_fx" -> Unit
                    "fx_adjust" -> {
                        creativeFxInitialTab = CreativeFxTab.ADJUST
                        showCreativeFxDialog = true
                    }
                    "fx_enhance" -> {
                        creativeFxInitialTab = CreativeFxTab.ENHANCE
                        showCreativeFxDialog = true
                    }
                    "fx_perspective" -> {
                        creativeFxInitialTab = CreativeFxTab.PERSPECTIVE
                        showCreativeFxDialog = true
                    }
                    "fx_dispersion" -> {
                        creativeFxInitialTab = CreativeFxTab.DISPERSION
                        showCreativeFxDialog = true
                    }
                    "fx_reflection" -> {
                        creativeFxInitialTab = CreativeFxTab.REFLECTION
                        showCreativeFxDialog = true
                    }
                    "fx_optics" -> {
                        creativeFxInitialTab = CreativeFxTab.MORE
                        showCreativeFxDialog = true
                    }
                    "stg_guides" -> viewModel.selectTool(DrawingTool.GUIDES)
                    "stg_cam" -> viewModel.selectTool(DrawingTool.CAMERA)
                    "stg_rig" -> viewModel.setShowRigDialog(true)
                    "stg_particles" -> viewModel.setShowParticleDialog(true)
                    "stg_heatmap" -> viewModel.toggleMotionHeatmap()
                    "stg_mini" -> viewModel.toggleMiniPreview()
                    "stg_look" -> viewModel.setShowFinishingDialog(true)
                    "stg_burst" -> viewModel.setShowActionBurstDialog(true)
                    "stg_cel" -> viewModel.setShowCelShadeDialog(true)
                    "stg_cycle" -> viewModel.setShowCycleGuideDialog(true)
                    "stg_cleanup" -> viewModel.setShowLayerCleanupDialog(true)
                    "tl_clone_frame" -> { /* Just highlight the Clone/Duplicate Frame button so user clicks it when ready */ }
                    "tl_scenes" -> viewModel.setShowSceneManagerDialog(true)
                    "tl_xsheet" -> viewModel.setShowXSheetDialog(true)
                    "tl_story" -> viewModel.setShowStoryboardDialog(true)
                    "tl_marker" -> viewModel.setShowMarkerDialog(true)
                    "tl_beats" -> viewModel.setShowBeatSyncDialog(true)
                    "tl_tween" -> viewModel.setShowTweenDialog(true)
                    "tl_squash" -> viewModel.setShowSquashDialog(true)
                    "tl_transitions" -> viewModel.setShowTransitionsDialog(true)
                    "tl_motion" -> viewModel.setShowMotionPathDialog(true)
                    "tl_loop" -> viewModel.setShowLoopCheckerDialog(true)
                    "tl_stats" -> viewModel.setShowStatsDialog(true)
                    "tl_history" -> viewModel.setShowHistoryDialog(true)
                    "tl_ref" -> {
                        if (currentProject?.referenceImagePath == null) {
                            referencePickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        } else {
                            viewModel.toggleReferenceOverlay()
                        }
                    }
                    "med_audio" -> {
                        viewModel.setShowSfxMode(false)
                        viewModel.selectTool(DrawingTool.AUDIO)
                    }
                    "med_sfx" -> {
                        viewModel.setShowSfxMode(true)
                        viewModel.selectTool(DrawingTool.AUDIO)
                    }
                    "med_lipsync" -> viewModel.setShowLipSyncDialog(true)
                    "med_photo" -> photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                    "med_trace" -> videoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                    )
                    "rail_drawing_controller" -> vdcManager.showSelectorSheet = true
                    "cat_ai" -> viewModel.setShowAiStudioDialog(true)
                    "top_grid" -> viewModel.toggleGrid()
                    "top_flip" -> viewModel.toggleFlipHorizontal()
                    "rail_fullscreen" -> viewModel.toggleFullscreenPreview()
                    "editor_export_button" -> viewModel.setShowExportDialog(true)
                }
                if (isWideLayout) {
                    val targetTab = when (entry.id) {
                        "stg_layers", "stg_fx" -> WideInspectorTab.LAYERS
                        "cat_ai" -> WideInspectorTab.AI
                        "draw_brush", "draw_eraser", "draw_smudge", "draw_blur",
                        "cat_shapes", "shape_oval", "shape_rect", "shape_line", "shape_tri", "shape_star", "shape_arrow", "shape_fill", "shape_grad",
                        "sel_stroke", "sel_lasso", "sel_layer",
                        "txt_fonts", "txt_styles", "txt_effects", "txt_motion",
                        "col_fill", "col_pick", "stg_onion", "stg_guides", "stg_cam", "med_audio", "med_sfx" -> WideInspectorTab.TOOLS
                        else -> null
                    }
                    if (targetTab != null && targetTab != WideInspectorTab.AI) {
                        viewModel.setWideInspectorTab(targetTab)
                        if (!state.wideSidebarOpen) viewModel.toggleWideSidebar()
                    }
                }
            },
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
    onOpenToolSearch: () -> Unit = {},
    highlightedToolId: String? = null,
    onExportClick: () -> Unit,
    sceneTitle: String? = null,
    onToggleWideSidebar: (() -> Unit)? = null,
    wideSidebarOpen: Boolean = true,
    onOpenSettings: (() -> Unit)? = null,
    drawingControllerActive: Boolean = false,
    onOpenDrawingController: () -> Unit = {},
    cloudSyncStatus: CloudSyncStatus = CloudSyncStatus.LOCAL_ONLY,
    missingMediaCount: Int = 0,
    onCloudSyncClick: () -> Unit = {},
) {
    val isWide = sceneTitle != null
    var moreExpanded by remember { mutableStateOf(false) }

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
            if (isWide) {
                IconButton(onClick = onOpenHistory, modifier = Modifier.testTag("editor_history_button")) {
                    Icon(
                        Icons.Rounded.History,
                        contentDescription = "Action History",
                        tint = if (canUndo || canRedo) TextSecondary else TextTertiary,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = sceneTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }

            Spacer(Modifier.weight(1f))

            if (onOpenSettings != null) {
                IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("editor_wide_settings_button")) {
                    Icon(
                        Icons.Rounded.Settings,
                        contentDescription = "Canvas Settings",
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            if (onToggleWideSidebar != null) {
                IconButton(onClick = onToggleWideSidebar, modifier = Modifier.testTag("editor_toggle_inspector_sidebar")) {
                    Icon(
                        if (wideSidebarOpen) Icons.Rounded.ChevronRight else Icons.Rounded.ChevronLeft,
                        contentDescription = if (wideSidebarOpen) "Collapse Inspector" else "Expand Inspector",
                        tint = if (wideSidebarOpen) BrandPinkSoft else TextSecondary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            CloudSyncBadge(
                status = cloudSyncStatus,
                missingMediaCount = missingMediaCount,
                onClick = onCloudSyncClick,
                modifier = Modifier.padding(end = 2.dp),
            )

            IconButton(
                onClick = onOpenToolSearch,
                modifier = Modifier.testTag("editor_tool_search_button"),
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(OnionPrevBlue.copy(alpha = 0.14f))
                        .border(1.dp, OnionPrevBlue.copy(alpha = 0.55f), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search Tools",
                        tint = OnionPrevBlue,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (isWide) {
                val flipHl = highlightedToolId == "top_flip"
                IconButton(onClick = onToggleFlipH, modifier = Modifier.testTag("editor_flip_h_toggle")) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(if (flipHl) 2.dp else 0.dp, if (flipHl) OnionPrevBlue else Color.Transparent, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Flip,
                            contentDescription = "Flip Canvas Horizontally",
                            tint = if (flipHorizontal || flipHl) BrandPink else TextSecondary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                val gridHl = highlightedToolId == "top_grid"
                IconButton(onClick = onToggleGrid, modifier = Modifier.testTag("editor_grid_toggle")) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(if (gridHl) 2.dp else 0.dp, if (gridHl) OnionPrevBlue else Color.Transparent, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.GridOn, contentDescription = "Toggle Grid", tint = if (gridEnabled || gridHl) BrandPinkSoft else TextSecondary, modifier = Modifier.size(19.dp))
                    }
                }
                IconButton(onClick = onResetZoom) {
                    Icon(Icons.Rounded.FitScreen, contentDescription = "Fit Canvas", tint = TextSecondary, modifier = Modifier.size(20.dp))
                }
                val dcHl = highlightedToolId == "rail_drawing_controller"
                IconButton(
                    onClick = onOpenDrawingController,
                    modifier = Modifier.testTag("editor_drawing_controller_button"),
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(if (dcHl) 2.dp else 0.dp, if (dcHl) OnionPrevBlue else Color.Transparent, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Gamepad,
                            contentDescription = "Drawing Controller",
                            tint = if (drawingControllerActive || dcHl) BrandPink else TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            } else {
                val moreHl = highlightedToolId == "top_grid" || highlightedToolId == "top_flip" || highlightedToolId == "stg_onion"
                Box {
                    IconButton(onClick = { moreExpanded = true }, modifier = Modifier.testTag("editor_top_more_button")) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(if (moreHl) 2.dp else 0.dp, if (moreHl) OnionPrevBlue else Color.Transparent, RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "More Tools", tint = if (moreHl) OnionPrevBlue else TextSecondary)
                        }
                    }
                    DropdownMenu(
                        expanded = moreExpanded,
                        onDismissRequest = { moreExpanded = false },
                        containerColor = StudioSurfaceHigh,
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (onionEnabled) "Hide Onion Skin" else "Show Onion Skin", color = if (onionEnabled) OnionPrevBlue else TextPrimary) },
                            leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_onion_skin), contentDescription = null, tint = if (onionEnabled) OnionPrevBlue else TextSecondary) },
                            onClick = { onToggleOnion(); moreExpanded = false },
                        )
                        DropdownMenuItem(
                            text = { Text(if (gridEnabled) "Hide Grid" else "Show Grid", color = if (gridEnabled) BrandPink else TextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.GridOn, contentDescription = null, tint = if (gridEnabled) BrandPink else TextSecondary) },
                            onClick = { onToggleGrid(); moreExpanded = false },
                        )
                        DropdownMenuItem(
                            text = { Text(if (flipHorizontal) "Unflip Canvas" else "Flip Horizontally", color = if (flipHorizontal) BrandPink else TextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.Flip, contentDescription = null, tint = if (flipHorizontal) BrandPink else TextSecondary) },
                            onClick = { onToggleFlipH(); moreExpanded = false },
                        )
                        DropdownMenuItem(
                            text = { Text("Fit Canvas", color = TextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.FitScreen, contentDescription = null, tint = TextSecondary) },
                            onClick = { onResetZoom(); moreExpanded = false },
                        )
                        DropdownMenuItem(
                            text = { Text("Action History", color = TextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.History, contentDescription = null, tint = TextSecondary) },
                            onClick = { onOpenHistory(); moreExpanded = false },
                        )
                        DropdownMenuItem(
                            text = { Text(if (drawingControllerActive) "Drawing Controller (On)" else "Drawing Controller", color = if (drawingControllerActive) BrandPink else TextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.Gamepad, contentDescription = null, tint = if (drawingControllerActive) BrandPink else TextSecondary) },
                            onClick = { onOpenDrawingController(); moreExpanded = false },
                        )
                    }
                }
            }
            Spacer(Modifier.width(2.dp))
            Button(
                onClick = onExportClick,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                border = if (highlightedToolId == "editor_export_button") BorderStroke(2.dp, OnionPrevBlue) else null,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(36.dp)
                    .padding(end = 4.dp)
                    .testTag("editor_export_button"),
            ) {
                Icon(Icons.Rounded.Upload, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Export", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
            }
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
    onOpenFullFxStudio: () -> Unit = {},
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
                        DrawingTool.TEXT -> "Text Studio"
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
                    InspectorBodyContent(
                        state = state,
                        project = project,
                        viewModel = viewModel,
                        onPickMedia = onPickMedia,
                        onPickVideo = onPickVideo,
                        onPickAudio = onPickAudio,
                        onPickSfx = onPickSfx,
                        onToggleRecordVoice = onToggleRecordVoice,
                        onOpenFullFxStudio = onOpenFullFxStudio,
                    )
                }
            }
        }
    }
}

@Composable
private fun InspectorBodyContent(
    state: EditorUiState,
    project: ProjectData,
    viewModel: EditorViewModel,
    embeddedInWideSidebar: Boolean = false,
    onPickMedia: () -> Unit,
    onPickVideo: () -> Unit,
    onPickAudio: () -> Unit,
    onPickSfx: () -> Unit,
    onToggleRecordVoice: () -> Unit,
    onOpenFullFxStudio: () -> Unit = {},
) {
    when (state.activeTool) {
        DrawingTool.DRAW, DrawingTool.ERASER -> BrushInspectorContent(state, project, viewModel)
        DrawingTool.SHAPES -> ShapesInspectorContent(state, viewModel)
        DrawingTool.FILL -> FillInspectorContent(state, viewModel)
        DrawingTool.EYEDROPPER -> EyedropperInspectorContent(state)
        DrawingTool.SELECT -> TransformInspectorContent(state, project, viewModel)
        DrawingTool.TEXT -> {
            val activeTxt = state.selectedElementId?.let { selId ->
                project.layers.getOrNull(state.activeLayerIndex)
                    ?.frames?.getOrNull(state.currentFrameIndex)
                    ?.elements
                    ?.firstOrNull { it.id == selId && it.textContent != null }
            }
            TextInspectorContent(
                selectedText = activeTxt?.textContent,
                activeSubTab = state.activeTextSubTab,
                font = activeTxt?.textFont ?: state.textFont,
                style = activeTxt?.textStyle ?: state.textStyle,
                effect = activeTxt?.textEffect ?: state.textEffect,
                colorArgb = activeTxt?.colorArgb ?: state.brushColorArgb,
                effectColorArgb = activeTxt?.textEffectColorArgb ?: state.textEffectColorArgb,
                sizeNorm = activeTxt?.textSizeNorm ?: state.textSizeNorm,
                opacity = activeTxt?.opacity ?: state.brushOpacity,
                letterSpacing = activeTxt?.textLetterSpacing ?: state.textLetterSpacing,
                rotationDeg = activeTxt?.textRotationDeg ?: state.textRotationDeg,
                onSelectFont = viewModel::setTextFont,
                onSelectStyle = viewModel::setTextStyle,
                onSelectEffect = viewModel::setTextEffect,
                onSelectColor = viewModel::setTextPrimaryColor,
                onSelectEffectColor = viewModel::setTextEffectColor,
                onSizeChange = viewModel::setTextSizeNorm,
                onOpacityChange = viewModel::setTextOpacity,
                onSpacingChange = viewModel::setTextLetterSpacing,
                onRotationChange = viewModel::setTextRotationDeg,
                onOpenColorPicker = { viewModel.setShowColorPicker(true) },
                onEditSelectedText = viewModel::openEditSelectedTextDialog,
                onClearSelection = viewModel::clearSelection,
            )
        }
        DrawingTool.ONION -> OnionSkinProInspectorContent(project.onionSkin, viewModel::updateOnionSkin)
        DrawingTool.LAYERS -> if (state.showLayerFxMode) {
            val activeLayer = project.layers.getOrNull(state.activeLayerIndex)
            if (activeLayer != null) {
                LayerEffectsInspectorContent(
                    layerName = activeLayer.name,
                    effects = com.example.engine.CreativeEffectsEngine.resolveLayerEffectsAtFrame(activeLayer, state.currentFrameIndex),
                    onUpdateEffects = { transform ->
                        viewModel.updateLayerEffects(state.activeLayerIndex, transform)
                    },
                    onReset = { viewModel.resetLayerEffects(state.activeLayerIndex) },
                    clipToLayerBelow = activeLayer.clipToLayerBelow,
                    canClipBelow = state.activeLayerIndex > 0,
                    onToggleClipMask = { viewModel.toggleLayerClipMask(state.activeLayerIndex) },
                    parallaxDepth = activeLayer.parallaxDepth,
                    onUpdateParallax = { d -> viewModel.updateLayerParallaxDepth(state.activeLayerIndex, d) },
                    onOpenFullFxStudio = onOpenFullFxStudio,
                    keyframeCount = activeLayer.effectKeyframes.size,
                    hasCopiedFx = state.copiedLayerEffects != null,
                    onCopyFx = { viewModel.copyLayerEffects(state.activeLayerIndex) },
                    onPasteFx = { viewModel.pasteLayerEffects(state.activeLayerIndex) },
                )
            }
        } else {
            LayersInspectorContent(project, state.activeLayerIndex, viewModel, onPickMedia, onPickVideo, embeddedInWideSidebar = embeddedInWideSidebar)
        }
        DrawingTool.CAMERA -> CameraInspectorContent(project, state.currentFrameIndex, state.applyCameraPreview, viewModel)
        DrawingTool.GUIDES -> GuidesInspectorContent(
            guide = project.guideConfig,
            onUpdateGuide = viewModel::updateGuideConfig,
            onResetGuide = viewModel::resetGuideConfig,
            liveMirrorActive = state.showLiveMirror,
            onToggleLiveMirror = viewModel::toggleLiveMirror,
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
            val quickBrushList = (listOf(state.brushStyle) + state.recentBrushes + state.favoriteBrushes).distinct()
            CompactPill(
                label = "Brushes",
                active = false,
                accent = BrandPink,
                onClick = { viewModel.setShowBrushesSheet(true) },
            )
            quickBrushList.forEach { style ->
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

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Size", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text("${(state.brushSizeNorm * 1000).roundToInt()}px", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = TextPrimary)
            }
            StudioSlimSlider(
                value = state.brushSizeNorm,
                valueRange = 0.005f..0.065f,
                accentColor = BrandPink,
                onValueChange = viewModel::setBrushSize,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Opacity", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text("${(state.brushOpacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = TextPrimary)
            }
            StudioSlimSlider(
                value = state.brushOpacity,
                valueRange = 0.1f..1f,
                accentColor = BrandPink,
                onValueChange = viewModel::setBrushOpacity,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Smooth", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text("${(state.brushStabilizer * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = OnionPrevBlue)
            }
            StudioSlimSlider(
                value = state.brushStabilizer,
                valueRange = 0f..0.85f,
                accentColor = OnionPrevBlue,
                onValueChange = viewModel::setBrushStabilizer,
            )
        }
    }

    if (state.activeTool == DrawingTool.DRAW && state.brushStyle == BrushStyle.BLUR_BRUSH) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BlurOn,
                        contentDescription = "Blur Strength",
                        tint = OnionPrevBlue,
                        modifier = Modifier.size(15.dp),
                    )
                    Text("Blur Strength", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = OnionPrevBlue)
                }
                Text(
                    "${(state.blurStrength * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = MonoFontFamily,
                    color = TextPrimary,
                )
            }
            StudioSlimSlider(
                value = state.blurStrength,
                valueRange = 0.1f..1f,
                accentColor = OnionPrevBlue,
                onValueChange = viewModel::setBlurStrength,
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
        com.example.ui.components.BrushTrackerTagChip(
            tags = project.trackerTags,
            activeTagId = state.activeBrushTagId,
            onSelectTag = viewModel::setActiveBrushTag,
            onCreateTag = { name -> viewModel.createTrackerTag(name) },
            onDeleteTag = viewModel::deleteTrackerTag,
            onSelectElementsByTag = viewModel::selectElementsByTrackerTag,
            modifier = Modifier.padding(top = 4.dp),
        )
    }

    if (project.guideConfig.mode == GuideMode.RULER) {
        val guide = project.guideConfig
        Spacer(Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Straighten,
                contentDescription = "Ruler active",
                tint = OnionPrevBlue,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "Ruler",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = OnionPrevBlue,
            )
            CompactPill(
                label = if (guide.snapEnabled) "Snap ON" else "Snap OFF",
                active = guide.snapEnabled,
                accent = BrandPink,
                onClick = { viewModel.updateGuideConfig { it.copy(snapEnabled = !it.snapEnabled) } },
            )
            CompactPill(
                label = "Guides",
                active = false,
                accent = OnionPrevBlue,
                onClick = { viewModel.selectTool(DrawingTool.GUIDES) },
            )
            CompactPill(
                label = if (state.showLiveMirror) "Mirror ON" else "Mirror",
                active = state.showLiveMirror,
                accent = Color(0xFF00E5A3),
                onClick = viewModel::toggleLiveMirror,
            )
            Spacer(Modifier.weight(1f))
            CompactPill(
                label = "Off",
                active = false,
                accent = TextSecondary,
                onClick = { viewModel.updateGuideConfig { it.copy(mode = GuideMode.OFF) } },
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Angle", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text("${guide.angleDeg.roundToInt()}°", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = OnionPrevBlue)
                }
                StudioSlimSlider(
                    value = guide.angleDeg,
                    valueRange = -90f..90f,
                    accentColor = OnionPrevBlue,
                    onValueChange = { v -> viewModel.updateGuideConfig { it.copy(angleDeg = v) } },
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("X", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text("${(guide.centerX * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = TextPrimary)
                }
                StudioSlimSlider(
                    value = guide.centerX,
                    valueRange = 0.05f..0.95f,
                    accentColor = BrandPink,
                    onValueChange = { v -> viewModel.updateGuideConfig { it.copy(centerX = v) } },
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Y", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text("${(guide.centerY * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = TextPrimary)
                }
                StudioSlimSlider(
                    value = guide.centerY,
                    valueRange = 0.05f..0.95f,
                    accentColor = BrandPink,
                    onValueChange = { v -> viewModel.updateGuideConfig { it.copy(centerY = v) } },
                )
            }
        }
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
            val activeFrame = project.layers.getOrNull(state.activeLayerIndex)
                ?.frames?.getOrNull(state.currentFrameIndex)
            val selectedEls = activeFrame?.elements?.filter {
                it.id == state.selectedElementId || it.id in state.selectedElementIds
            }.orEmpty()
            val selectedEl = selectedEls.firstOrNull()
            val isLocked = selectedEls.any { it.isLocked }
            val hasAnyGroup = selectedEls.any { !it.groupId.isNullOrBlank() }
            val distinctGroups = selectedEls.mapNotNull { it.groupId }.distinct()
            val isSingleGroup = selectedEls.size > 1 && distinctGroups.size == 1 && selectedEls.all { it.groupId == distinctGroups.first() }
            val canShowSaveToAssets = selectedEls.size == 1 || isSingleGroup
            val isAlreadySavedAsset = remember(selectedEls, state.symbols) {
                canShowSaveToAssets && com.example.engine.AssetSignature.isAlreadySaved(
                    elements = selectedEls,
                    savedElementsList = state.symbols.map { it.elements },
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    when {
                        isLocked -> "Locked"
                        isSingleGroup -> "Group (${selectedEls.size})"
                        else -> "$selCount sel"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = MonoFontFamily,
                    color = when {
                        isLocked -> StudioWarning
                        isSingleGroup -> OnionPrevBlue
                        else -> BrandPinkSoft
                    },
                    modifier = Modifier.padding(end = 4.dp),
                )
                IconButton(
                    onClick = viewModel::toggleLockSelectedElements,
                    modifier = Modifier.testTag("select_lock_toggle_button"),
                ) {
                    Icon(
                        if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = if (isLocked) "Unlock Selection" else "Lock Selection",
                        tint = if (isLocked) StudioWarning else TextPrimary,
                        modifier = Modifier.size(19.dp),
                    )
                }
                if (isSingleGroup || (hasAnyGroup && selectedEls.size >= 1)) {
                    IconButton(
                        onClick = viewModel::ungroupSelectedElements,
                        enabled = !isLocked,
                        modifier = Modifier.testTag("select_ungroup_button"),
                    ) {
                        Icon(
                            Icons.Rounded.LinkOff,
                            contentDescription = "Ungroup Selection",
                            tint = if (isLocked) TextTertiary else OnionPrevBlue,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                if (selectedEls.size >= 2 && !isSingleGroup) {
                    IconButton(
                        onClick = viewModel::groupSelectedElements,
                        enabled = !isLocked,
                        modifier = Modifier.testTag("select_group_button"),
                    ) {
                        Icon(
                            Icons.Rounded.Link,
                            contentDescription = "Group Selection",
                            tint = if (isLocked) TextTertiary else OnionPrevBlue,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                if (canShowSaveToAssets) {
                    var showSaveChoiceDialog by remember { mutableStateOf(false) }
                    val linkedExistingAsset = remember(selectedEls, state.symbols, state.lastLinkedAssetId, state.lastLinkedSelectionIds) {
                        val linkedId = state.lastLinkedAssetId ?: return@remember null
                        if (selectedEls.none { it.id in state.lastLinkedSelectionIds }) return@remember null
                        state.symbols.firstOrNull { it.id == linkedId }
                    }
                    IconButton(
                        onClick = {
                            if (linkedExistingAsset != null) {
                                showSaveChoiceDialog = true
                            } else {
                                viewModel.saveSelectedDrawingToMyAssets()
                            }
                        },
                        enabled = !isAlreadySavedAsset,
                        modifier = Modifier.testTag("select_save_to_assets_button"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isAlreadySavedAsset) Color.Transparent else BrandPink.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Save,
                                contentDescription = if (isAlreadySavedAsset) "Already saved to My Assets" else "Save to My Assets",
                                tint = if (isAlreadySavedAsset) TextTertiary.copy(alpha = 0.45f) else BrandPink,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    if (showSaveChoiceDialog && linkedExistingAsset != null) {
                        AlertDialog(
                            onDismissRequest = { showSaveChoiceDialog = false },
                            containerColor = StudioSurfaceHigh,
                            title = {
                                Text(
                                    text = "Save Changes to Asset",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                )
                            },
                            text = {
                                Text(
                                    text = "You edited a copy of \"${linkedExistingAsset.name}\". Would you like to update it or save a brand-new asset?",
                                    color = TextSecondary,
                                )
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        showSaveChoiceDialog = false
                                        viewModel.updateSymbolElementsFromSelection(linkedExistingAsset.id)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                                    modifier = Modifier.testTag("save_asset_update_existing_btn"),
                                ) {
                                    Text("Update Existing", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            },
                            dismissButton = {
                                TextButton(
                                    onClick = {
                                        showSaveChoiceDialog = false
                                        viewModel.saveSelectedDrawingToMyAssets()
                                    },
                                    modifier = Modifier.testTag("save_asset_as_new_btn"),
                                ) {
                                    Text("Save as New", color = OnionPrevBlue, fontWeight = FontWeight.SemiBold)
                                }
                            },
                        )
                    }
                }
                IconButton(onClick = { viewModel.transformSelectedStroke(scaleFactor = 1.15f) }, enabled = !isLocked) {
                    Icon(Icons.Rounded.ZoomIn, contentDescription = "Scale Up", tint = if (isLocked) TextTertiary else TextPrimary, modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = { viewModel.transformSelectedStroke(scaleFactor = 0.87f) }, enabled = !isLocked) {
                    Icon(Icons.Rounded.ZoomOut, contentDescription = "Scale Down", tint = if (isLocked) TextTertiary else TextPrimary, modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = { viewModel.transformSelectedStroke(rotateDeg = 15f) }, enabled = !isLocked) {
                    Icon(Icons.Rounded.RotateRight, contentDescription = "Rotate 15°", tint = if (isLocked) TextTertiary else TextPrimary, modifier = Modifier.size(19.dp))
                }
                IconButton(
                    onClick = viewModel::tweenSelectedGroupAcrossFrames,
                    enabled = !isLocked,
                    modifier = Modifier.testTag("select_tween_group_button"),
                ) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = "Tween Group Across Frames",
                        tint = if (isLocked) TextTertiary else BrandPink,
                        modifier = Modifier.size(19.dp),
                    )
                }
                IconButton(
                    onClick = viewModel::bringSelectedForward,
                    enabled = !isLocked,
                    modifier = Modifier.testTag("select_bring_forward_button"),
                ) {
                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Bring Forward", tint = if (isLocked) TextTertiary else TextPrimary, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = viewModel::sendSelectedBackward,
                    enabled = !isLocked,
                    modifier = Modifier.testTag("select_send_backward_button"),
                ) {
                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Send Backward", tint = if (isLocked) TextTertiary else TextPrimary, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = { viewModel.alignSelectedToCenter(horizontal = true, vertical = false) },
                    enabled = !isLocked,
                    modifier = Modifier.testTag("select_center_h_button"),
                ) {
                    Icon(Icons.Rounded.AlignHorizontalCenter, contentDescription = "Center Horizontally", tint = if (isLocked) TextTertiary else OnionPrevBlue, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = { viewModel.alignSelectedToCenter(horizontal = false, vertical = true) },
                    enabled = !isLocked,
                    modifier = Modifier.testTag("select_center_v_button"),
                ) {
                    Icon(Icons.Rounded.AlignVerticalCenter, contentDescription = "Center Vertically", tint = if (isLocked) TextTertiary else OnionPrevBlue, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = { viewModel.flipSelectedElements(horizontal = true) },
                    enabled = !isLocked,
                    modifier = Modifier.testTag("select_flip_h_button"),
                ) {
                    Icon(Icons.Rounded.Flip, contentDescription = "Flip Horizontally", tint = if (isLocked) TextTertiary else TextPrimary, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = { viewModel.flipSelectedElements(horizontal = false) },
                    enabled = !isLocked,
                    modifier = Modifier.testTag("select_flip_v_button"),
                ) {
                    Icon(
                        Icons.Rounded.Flip,
                        contentDescription = "Flip Vertically",
                        tint = if (isLocked) TextTertiary else TextPrimary,
                        modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = 90f },
                    )
                }
                IconButton(onClick = viewModel::copySelectedElements) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Selected", tint = OnionPrevBlue, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = viewModel::duplicateSelectedStroke) {
                    Icon(Icons.Rounded.ControlPointDuplicate, contentDescription = "Duplicate Selected", tint = TextPrimary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { viewModel.setShowColorPicker(true) }, enabled = !isLocked) {
                    Icon(Icons.Rounded.ColorLens, contentDescription = "Recolor Stroke", tint = if (isLocked) TextTertiary else BrandPink)
                }
                IconButton(onClick = viewModel::deleteSelectedStroke, enabled = !isLocked) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Stroke", tint = if (isLocked) TextTertiary else StudioError)
                }
            }
            if (isLocked) {
                Text(
                    "Selection is locked. Tap the lock icon to unlock and move or edit.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            } else if (selectedEl != null) {
                // Wave 11: Post-draw restyle sliders for selected stroke/shape
                Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Width", style = MaterialTheme.typography.labelSmall, color = TextSecondary, modifier = Modifier.width(46.dp))
                        Slider(
                            value = selectedEl.strokeWidthNorm,
                            onValueChange = viewModel::setSelectedStrokeWidth,
                            valueRange = 0.004f..0.08f,
                            modifier = Modifier.weight(1f).height(20.dp),
                            colors = SliderDefaults.colors(thumbColor = OnionPrevBlue, activeTrackColor = OnionPrevBlue),
                        )
                        if (selectedEl.shapeKind != null && selectedEls.size == 1) {
                            Spacer(Modifier.width(6.dp))
                            CompactPill(
                                label = if (selectedEl.shapeFilled) "Filled" else "Outline",
                                active = selectedEl.shapeFilled,
                                accent = BrandPink,
                                onClick = viewModel::toggleSelectedShapeFilled,
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Alpha", style = MaterialTheme.typography.labelSmall, color = TextSecondary, modifier = Modifier.width(46.dp))
                        Slider(
                            value = selectedEl.opacity,
                            onValueChange = viewModel::setSelectedStrokeOpacity,
                            valueRange = 0.1f..1f,
                            modifier = Modifier.weight(1f).height(20.dp),
                            colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                        )
                        Text("${(selectedEl.opacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = TextPrimary, modifier = Modifier.width(36.dp))
                    }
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
    embeddedInWideSidebar: Boolean = false,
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

    val reversed = project.layers.indices.reversed().toList()
    val renderLayerCard: @Composable (Int) -> Unit = { layerIdx ->
        val layer = project.layers[layerIdx]
        val selected = layerIdx == activeLayerIndex
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (selected) BrandPinkContainer else StudioSurfaceHigh,
            border = BorderStroke(1.dp, if (selected) BrandPink else StudioOutlineSubtle),
            modifier = Modifier.fillMaxWidth().clickable { viewModel.selectLayer(layerIdx) },
        ) {
            if (embeddedInWideSidebar) {
                // Two-row card prevents layer name from being crushed in 284–328dp sidebars
                Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { viewModel.toggleLayerVisibility(layerIdx) }) {
                            Icon(
                                if (layer.isVisible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                contentDescription = "Toggle Visibility",
                                tint = if (layer.isVisible) TextPrimary else TextTertiary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                layer.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) Color.White else TextSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val parentName = project.layers.firstOrNull { it.id == layer.parentLayerId }?.name
                            if (layer.blendMode != LayerBlendMode.NORMAL || layer.opacity < 0.99f || layer.alphaLock || parentName != null) {
                                Text(
                                    buildString {
                                        if (parentName != null) append("↳ $parentName")
                                        if (layer.blendMode != LayerBlendMode.NORMAL || layer.opacity < 0.99f) {
                                            if (isNotEmpty()) append(" · ")
                                            append(layer.blendMode.label)
                                            append(" · ${(layer.opacity * 100).roundToInt()}%")
                                        }
                                        if (layer.alphaLock) append(" · α-Lock")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = MonoFontFamily,
                                    color = OnionPrevBlue,
                                    fontSize = 9.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (project.layers.size > 1) {
                            IconButton(
                                onClick = {
                                    val candidates = listOf<String?>(null) + project.layers.filter { it.id != layer.id }.map { it.id }
                                    val curIdx = candidates.indexOf(layer.parentLayerId).coerceAtLeast(0)
                                    val nextParent = candidates[(curIdx + 1) % candidates.size]
                                    viewModel.setLayerParent(layerIdx, nextParent)
                                },
                            ) {
                                Icon(
                                    Icons.Rounded.Link,
                                    contentDescription = "Link Parent Layer",
                                    tint = if (!layer.parentLayerId.isNullOrBlank()) OnionPrevBlue else TextTertiary,
                                    modifier = Modifier.size(16.dp),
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
            } else {
                Row(Modifier.padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { viewModel.toggleLayerVisibility(layerIdx) }) {
                        Icon(if (layer.isVisible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, contentDescription = "Toggle Visibility", tint = if (layer.isVisible) TextPrimary else TextTertiary, modifier = Modifier.size(18.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(layer.name, style = MaterialTheme.typography.labelMedium, color = if (selected) Color.White else TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val parentName = project.layers.firstOrNull { it.id == layer.parentLayerId }?.name
                        if (layer.blendMode != LayerBlendMode.NORMAL || layer.opacity < 0.99f || layer.alphaLock || parentName != null) {
                            Text(
                                buildString {
                                    if (parentName != null) append("↳ $parentName")
                                    if (layer.blendMode != LayerBlendMode.NORMAL || layer.opacity < 0.99f) {
                                        if (isNotEmpty()) append(" · ")
                                        append(layer.blendMode.label)
                                        append(" · ${(layer.opacity * 100).roundToInt()}%")
                                    }
                                    if (layer.alphaLock) append(" · α-Lock")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                color = OnionPrevBlue,
                                fontSize = 9.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (project.layers.size > 1) {
                        IconButton(
                            onClick = {
                                val candidates = listOf<String?>(null) + project.layers.filter { it.id != layer.id }.map { it.id }
                                val curIdx = candidates.indexOf(layer.parentLayerId).coerceAtLeast(0)
                                val nextParent = candidates[(curIdx + 1) % candidates.size]
                                viewModel.setLayerParent(layerIdx, nextParent)
                            },
                        ) {
                            Icon(
                                Icons.Rounded.Link,
                                contentDescription = "Link Parent Layer",
                                tint = if (!layer.parentLayerId.isNullOrBlank()) OnionPrevBlue else TextTertiary,
                                modifier = Modifier.size(16.dp),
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

    if (embeddedInWideSidebar) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            reversed.forEach { layerIdx -> renderLayerCard(layerIdx) }
        }
    } else {
        LazyColumn(modifier = Modifier.fillMaxWidth().height(120.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            itemsIndexed(reversed) { _, layerIdx -> renderLayerCard(layerIdx) }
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
private fun StudioSlimSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestRange by rememberUpdatedState(valueRange)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val t = (offset.x / w).coerceIn(0f, 1f)
                    latestOnChange(latestRange.start + t * (latestRange.endInclusive - latestRange.start))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val t = (change.position.x / w).coerceIn(0f, 1f)
                    latestOnChange(latestRange.start + t * (latestRange.endInclusive - latestRange.start))
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val trackH = 4.dp.toPx()
            val cy = size.height / 2f
            val pad = 7.dp.toPx()
            val usableW = (size.width - pad * 2f).coerceAtLeast(1f)
            val thumbX = pad + fraction * usableW

            drawRoundRect(
                color = StudioSurfaceHigh,
                topLeft = Offset(pad, cy - trackH / 2f),
                size = Size(usableW, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
            )
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(pad, cy - trackH / 2f),
                size = Size((thumbX - pad).coerceAtLeast(0f), trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
            )
            drawCircle(
                color = Color(0xFF0D0D12),
                radius = 7.5.dp.toPx(),
                center = Offset(thumbX, cy),
            )
            drawCircle(
                color = accentColor,
                radius = 6.dp.toPx(),
                center = Offset(thumbX, cy),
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
    playAllScenes: Boolean = true,
    onScrubFrame: (Int) -> Unit = {},
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onTogglePlay: () -> Unit,
    onToggleLoop: () -> Unit,
    onTogglePlayAllScenes: () -> Unit = {},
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onToggleLoop) {
                        Icon(Icons.Rounded.Repeat, contentDescription = "Loop", tint = if (isLooping) BrandPink else TextTertiary, modifier = Modifier.size(19.dp))
                    }
                    if (project.totalSceneCount > 1) {
                        Surface(
                            onClick = onTogglePlayAllScenes,
                            shape = RoundedCornerShape(8.dp),
                            color = if (playAllScenes) OnionPrevBlue.copy(alpha = 0.2f) else StudioSurfaceHigh,
                            border = BorderStroke(1.dp, if (playAllScenes) OnionPrevBlue else StudioOutline),
                            modifier = Modifier.testTag("transport_play_all_scenes"),
                        ) {
                            Text(
                                text = if (playAllScenes) "All" else "1S",
                                color = if (playAllScenes) OnionPrevBlue else TextSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = MonoFontFamily,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                            )
                        }
                    }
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
private fun EditorTimelineDock(
    project: ProjectData,
    state: EditorUiState,
    viewModel: EditorViewModel,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
    timelineZoom: Float,
    onTimelineZoomChange: (Float) -> Unit,
    timelineSheetMode: TimelineSheetMode,
    onTimelineSheetModeChange: (TimelineSheetMode) -> Unit,
    isWide: Boolean,
    highlightedToolId: String?,
    onAddLayer: () -> Unit,
    onOrganizeLayer: (Int) -> Unit,
    onPickSfx: () -> Unit,
    onPickReference: () -> Unit,
    onTapAudioTrack: () -> Unit,
    onTurnSelectedCellsToAsset: () -> Unit = {},
) {
    when (timelineSheetMode) {
        TimelineSheetMode.HIDDEN -> {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                TimelineHiddenRestorePill(
                    currentFrameIndex = state.currentFrameIndex,
                    frameCount = project.frameCount,
                    onShowTimeline = { onTimelineSheetModeChange(TimelineSheetMode.NORMAL) },
                )
            }
        }
        TimelineSheetMode.MINIMIZED -> {
            TimelineMinimizedBar(
                sceneName = project.activeSceneName,
                currentFrameIndex = state.currentFrameIndex,
                frameCount = project.frameCount,
                activeLayerName = project.layers.getOrNull(state.activeLayerIndex)?.name ?: "Layer",
                isPlaying = state.isPlaying,
                onTogglePlay = viewModel::togglePlayback,
                onExpand = { onTimelineSheetModeChange(TimelineSheetMode.NORMAL) },
                onMaximize = { onTimelineSheetModeChange(TimelineSheetMode.MAXIMIZED) },
                onHide = { onTimelineSheetModeChange(TimelineSheetMode.HIDDEN) },
            )
        }
        TimelineSheetMode.NORMAL, TimelineSheetMode.MAXIMIZED -> {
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
                onDuplicateLayer = viewModel::duplicateLayer,
                onToggleViewDrawingsLayer = viewModel::toggleViewDrawingsLayer,
                onOrganizeLayer = onOrganizeLayer,
                onDeleteLayer = viewModel::deleteLayer,
                onMoveLayerTo = { from, to ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.moveLayerTo(from, to)
                },
                viewDrawingsLayerIndex = state.viewDrawingsLayerIndex,
                sheetMode = timelineSheetMode,
                onSheetModeChange = onTimelineSheetModeChange,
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
                onSetTrimRange = viewModel::setTrimRange,
                onClearLoopRange = viewModel::clearActiveTrim,
                linkTrimAllLayers = state.linkTrimAllLayers,
                onToggleLinkTrimAllLayers = viewModel::toggleLinkTrimAllLayers,
                onSplitAtPlayhead = viewModel::splitClipAtPlayhead,
                onApplyTrim = viewModel::applyTrimRange,
                onAudioTrimChange = viewModel::setAudioTrimRange,
                onAudioStartFrameOffsetChange = viewModel::setAudioStartFrameOffset,
                onSetAudioFade = viewModel::setActiveAudioFade,
                timelineZoom = timelineZoom,
                onTimelineZoomChange = onTimelineZoomChange,
                isWide = isWide,
                audioScrubEnabled = state.audioScrubEnabled,
                onToggleAudioScrub = viewModel::setAudioScrubEnabled,
                onScrubAudioAtFrame = viewModel::scrubAudioAtFrame,
                onMoveSfxClip = viewModel::moveSfxClip,
                onAddSfxClip = onPickSfx,
                showCameraTrack = state.showCameraTrackOnTimeline || project.cameraKeyframes.isNotEmpty(),
                applyCameraPreview = state.applyCameraPreview,
                onToggleCameraPreview = viewModel::toggleCameraPreview,
                isRecordingVoice = state.isRecordingVoice,
                recordingElapsedMs = state.recordingElapsedMs,
                onStopVoiceRecording = viewModel::stopVoiceRecording,
                onToggleVoiceoverMute = viewModel::toggleVoiceoverMute,
                onVoiceoverTrimChange = viewModel::setVoiceoverTrimRange,
                onVoiceoverStartFrameOffsetChange = viewModel::setVoiceoverStartFrameOffset,
                onRemoveVoiceover = viewModel::removeVoiceoverTrack,
                onReplaceReference = onPickReference,
                onRemoveReference = viewModel::removeReferenceImage,
                onOpenMarker = { viewModel.setShowMarkerDialog(true) },
                onOpenXSheet = { viewModel.setShowXSheetDialog(true) },
                onToggleReference = {
                    if (project.referenceImagePath == null) onPickReference() else viewModel.toggleReferenceOverlay()
                },
                referenceVisible = state.showReferenceOverlay && project.referenceImagePath != null,
                onTapAudioTrack = onTapAudioTrack,
                onSwitchScene = viewModel::switchScene,
                onOpenSceneManager = { viewModel.setShowSceneManagerDialog(true) },
                onOpenKeyframeEditor = { viewModel.setShowKeyframeDialog(true) },
                onMoveFrame = viewModel::moveCurrentFrame,
                onBatchHold = viewModel::setHoldForLoopRange,
                onDeleteRange = viewModel::deleteFramesInLoopRange,
                selectedCells = state.selectedTimelineCells,
                onToggleCellSelected = { l, f ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.selectLayer(l)
                    viewModel.selectFrame(f)
                    viewModel.toggleTimelineCellSelection(l, f)
                },
                onOpenFrameContents = { l, f ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.openFrameContentsSheet(l, f)
                },
                onClearSelectedCells = viewModel::clearTimelineCellSelection,
                onOpenMoveSelectedCells = { viewModel.setShowMoveCellsDialog(true) },
                onTurnSelectedCellsToAsset = onTurnSelectedCellsToAsset,
                onAddLayer = onAddLayer,
                onAddBlankFrameAtEndOnLayer = { layerIdx ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.addBlankFrameAtEndOnLayer(layerIdx)
                },
                onMoveSingleCell = { fl, ff, tl, tf ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.moveSingleTimelineCell(fl, ff, tl, tf)
                },
                highlightedToolId = highlightedToolId,
            )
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
    onDuplicateLayer: (Int) -> Unit = {},
    onToggleViewDrawingsLayer: (Int) -> Unit = {},
    onOrganizeLayer: (Int) -> Unit = {},
    onDeleteLayer: (Int) -> Unit = {},
    onMoveLayerTo: (Int, Int) -> Unit = { _, _ -> },
    viewDrawingsLayerIndex: Int? = null,
    sheetMode: TimelineSheetMode = TimelineSheetMode.NORMAL,
    onSheetModeChange: (TimelineSheetMode) -> Unit = {},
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
    onSetTrimRange: (Int, Int) -> Unit = { _, _ -> },
    onClearLoopRange: () -> Unit,
    linkTrimAllLayers: Boolean = false,
    onToggleLinkTrimAllLayers: () -> Unit = {},
    onSplitAtPlayhead: () -> Unit = {},
    onApplyTrim: () -> Unit = {},
    onAudioTrimChange: (Long, Long?) -> Unit = { _, _ -> },
    onAudioStartFrameOffsetChange: (Int) -> Unit = {},
    onSetAudioFade: (Long, Long) -> Unit = { _, _ -> },
    timelineZoom: Float = 1f,
    onTimelineZoomChange: (Float) -> Unit = {},
    isWide: Boolean = false,
    audioScrubEnabled: Boolean = false,
    onToggleAudioScrub: (Boolean) -> Unit = {},
    onScrubAudioAtFrame: (Int) -> Unit = {},
    onMoveSfxClip: (String, Int) -> Unit = { _, _ -> },
    onAddSfxClip: () -> Unit = {},
    showCameraTrack: Boolean = false,
    applyCameraPreview: Boolean = true,
    onToggleCameraPreview: () -> Unit = {},
    isRecordingVoice: Boolean = false,
    recordingElapsedMs: Long = 0L,
    onStopVoiceRecording: () -> Unit = {},
    onToggleVoiceoverMute: () -> Unit = {},
    onVoiceoverTrimChange: (Long, Long?) -> Unit = { _, _ -> },
    onVoiceoverStartFrameOffsetChange: (Int) -> Unit = {},
    onRemoveVoiceover: () -> Unit = {},
    onReplaceReference: () -> Unit = {},
    onRemoveReference: () -> Unit = {},
    onOpenMarker: () -> Unit,
    onOpenXSheet: () -> Unit,
    onToggleReference: () -> Unit,
    referenceVisible: Boolean,
    onTapAudioTrack: () -> Unit,
    onSwitchScene: (Int) -> Unit,
    onOpenSceneManager: () -> Unit,
    onOpenKeyframeEditor: () -> Unit,
    onMoveFrame: (Int) -> Unit = {},
    onBatchHold: (Int) -> Unit = {},
    onDeleteRange: () -> Unit = {},
    selectedCells: Set<TimelineCellRef> = emptySet(),
    onToggleCellSelected: (Int, Int) -> Unit = { _, _ -> },
    onOpenFrameContents: (Int, Int) -> Unit = { _, _ -> },
    onClearSelectedCells: () -> Unit = {},
    onOpenMoveSelectedCells: () -> Unit = {},
    onTurnSelectedCellsToAsset: () -> Unit = {},
    onMoveSingleCell: (Int, Int, Int, Int) -> Unit = { _, _, _, _ -> },
    onAddLayer: () -> Unit = {},
    onAddBlankFrameAtEndOnLayer: (Int) -> Unit = {},
    highlightedToolId: String? = null,
) {
    val curHold = project.effectiveHoldForFrame(currentFrameIndex)
    val scenes = remember(project, project.scenes, project.activeSceneIndex, project.frameCount, project.backgroundColorArgb, project.layers) {
        project.normalizedScenes()
    }
    val activeSceneIdx = project.activeSceneIndex.coerceIn(0, scenes.lastIndex)
    var snapEnabled by remember { mutableStateOf(true) }
    val isMaximized = sheetMode == TimelineSheetMode.MAXIMIZED
    val showCameraRow = showCameraTrack || project.cameraKeyframes.isNotEmpty()
    val showReferenceRow = project.referenceImagePath != null
    val showVoiceoverRow = isRecordingVoice || project.voiceoverTrack != null
    val baseHeight = if (isMaximized) 326.dp else 206.dp
    val cameraExtra = if (showCameraRow) 29.dp else 0.dp
    val refExtra = if (showReferenceRow) 29.dp else 0.dp
    val audioExtra = if (project.audioTrack != null) 31.dp else 0.dp
    val voExtra = if (showVoiceoverRow) 31.dp else 0.dp
    val sfxExtra = if (project.sfxClips.isNotEmpty()) 29.dp else 0.dp
    val extraTracks = (cameraExtra + refExtra + audioExtra + voExtra + sfxExtra).coerceAtMost(160.dp)
    val timelineHeight = baseHeight + extraTracks

    Surface(
        color = StudioSurface,
        border = BorderStroke(0.5.dp, StudioOutlineSubtle),
        modifier = Modifier.fillMaxWidth().height(timelineHeight),
    ) {
        Column(Modifier.fillMaxSize()) {
            // Scene switcher bar: clearly separates Scenes from Frames & Keyframes, with pinned Zoom pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
                    .background(Color(0xFF13141D))
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(Icons.Rounded.Movie, contentDescription = "Scenes", tint = OnionPrevBlue, modifier = Modifier.size(13.dp))
                    scenes.forEachIndexed { sIdx, scene ->
                        val isActiveScene = sIdx == activeSceneIdx
                        Surface(
                            onClick = { onSwitchScene(sIdx) },
                            shape = RoundedCornerShape(6.dp),
                            color = if (isActiveScene) OnionPrevBlue.copy(alpha = 0.22f) else StudioSurfaceHigh,
                            border = BorderStroke(
                                width = if (isActiveScene) 1.dp else 0.5.dp,
                                color = if (isActiveScene) OnionPrevBlue else StudioOutlineSubtle,
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(22.dp)
                                .testTag("scene_tab_$sIdx"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 7.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(Color(scene.backgroundColorArgb))
                                        .border(0.5.dp, Color.White.copy(alpha = 0.5f), CircleShape),
                                )
                                Text(
                                    text = "${scene.name} · ${scene.frameCount}f",
                                    color = if (isActiveScene) Color.White else TextSecondary,
                                    fontSize = 9.5.sp,
                                    fontWeight = if (isActiveScene) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Surface(
                        onClick = onOpenSceneManager,
                        shape = RoundedCornerShape(6.dp),
                        color = OnionPrevBlue,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(22.dp)
                            .testTag("timeline_add_scene"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(horizontal = 7.dp),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add Scene", tint = Color(0xFF06131C), modifier = Modifier.size(12.dp))
                            Text("Scene", color = Color(0xFF06131C), fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                // Compact pinned timeline zoom slider (wide screens) + buttons + tall timeline toggle
                if (isWide) {
                    Slider(
                        value = timelineZoom,
                        onValueChange = onTimelineZoomChange,
                        valueRange = TIMELINE_MIN_ZOOM..TIMELINE_MAX_ZOOM,
                        colors = SliderDefaults.colors(
                            thumbColor = TrimAccentAmber,
                            activeTrackColor = TrimAccentAmber,
                            inactiveTrackColor = StudioOutlineSubtle,
                        ),
                        modifier = Modifier
                            .width(96.dp)
                            .height(22.dp)
                            .testTag("timeline_zoom_slider"),
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(0.5.dp, StudioOutlineSubtle),
                    modifier = Modifier.height(22.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = " − ",
                            color = TextSecondary,
                            fontSize = 10.sp,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onTimelineZoomChange(timelineZoom - 0.2f) }
                                .padding(horizontal = 3.dp)
                                .testTag("timeline_zoom_out"),
                        )
                        Text(
                            text = "${(timelineZoom * 100f).toInt()}%",
                            color = if (kotlin.math.abs(timelineZoom - 1f) > 0.01f) TrimAccentAmber else TextPrimary,
                            fontSize = 9.sp,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onTimelineZoomChange(1f) }
                                .padding(horizontal = 2.dp)
                                .testTag("timeline_zoom_reset"),
                        )
                        Text(
                            text = " + ",
                            color = TextSecondary,
                            fontSize = 10.sp,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onTimelineZoomChange(timelineZoom + 0.2f) }
                                .padding(horizontal = 3.dp)
                                .testTag("timeline_zoom_in"),
                        )
                    }
                }
                Surface(
                    onClick = {
                        val nextMode = if (sheetMode == TimelineSheetMode.MAXIMIZED) {
                            TimelineSheetMode.NORMAL
                        } else {
                            TimelineSheetMode.MINIMIZED
                        }
                        onSheetModeChange(nextMode)
                    },
                    shape = RoundedCornerShape(6.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(0.5.dp, StudioOutlineSubtle),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(22.dp)
                        .testTag("timeline_minimize_btn"),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Minimize timeline",
                            tint = TextSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }

            // Action header bar: Move Selected (when multi-selected), Hold ±, Copy, Paste, Tween, Dup, Del, + Frame, + Key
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
                if (selectedCells.isNotEmpty()) {
                    Surface(
                        onClick = onOpenMoveSelectedCells,
                        shape = RoundedCornerShape(7.dp),
                        color = Color(0xFFFFD166),
                        modifier = Modifier.minimumInteractiveComponentSize().height(26.dp).testTag("timeline_move_selected_btn"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 7.dp),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.DriveFileMove,
                                contentDescription = "Move Selected Frames",
                                tint = Color(0xFF1A1405),
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "Move (${selectedCells.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF1A1405),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Surface(
                        onClick = onTurnSelectedCellsToAsset,
                        shape = RoundedCornerShape(7.dp),
                        color = Color(0xFF00E5A3),
                        modifier = Modifier.minimumInteractiveComponentSize().height(26.dp).testTag("timeline_cells_to_asset_btn"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 7.dp),
                        ) {
                            Icon(
                                Icons.Rounded.LibraryAdd,
                                contentDescription = "Turn Selected Frames into Asset",
                                tint = Color(0xFF081410),
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "To Asset",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF081410),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Surface(
                        onClick = onClearSelectedCells,
                        shape = RoundedCornerShape(7.dp),
                        color = StudioSurface,
                        border = BorderStroke(1.dp, StudioOutline),
                        modifier = Modifier.minimumInteractiveComponentSize().height(26.dp).testTag("timeline_clear_selected_btn"),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Clear Selection",
                                tint = TextSecondary,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }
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
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onAdjustHold(-1) }
                                .padding(horizontal = 4.dp),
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
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onAdjustHold(1) }
                                .padding(horizontal = 4.dp),
                        )
                    }
                }
                IconButton(onClick = onCopyFrame) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Frame", tint = TextPrimary, modifier = Modifier.size(15.dp))
                }
                IconButton(onClick = onPasteFrame, enabled = hasCopiedFrame) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste Frame", tint = if (hasCopiedFrame) BrandPinkSoft else TextTertiary, modifier = Modifier.size(15.dp))
                }
                val activeFrameElementCount = project.layers.getOrNull(activeLayerIndex)?.frames?.getOrNull(currentFrameIndex)?.elements?.size ?: 0
                val emphasizeContents = selectedCells.isNotEmpty()
                Surface(
                    onClick = { onOpenFrameContents(activeLayerIndex, currentFrameIndex) },
                    shape = RoundedCornerShape(7.dp),
                    color = if (emphasizeContents) Color(0xFF00E5A3).copy(alpha = 0.24f) else StudioSurface,
                    border = BorderStroke(if (emphasizeContents) 1.2.dp else 1.dp, if (emphasizeContents) Color(0xFF00E5A3) else StudioOutline),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(26.dp)
                        .testTag("timeline_frame_contents_btn"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 7.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Layers,
                            contentDescription = "Frame contents & Z-order",
                            tint = if (emphasizeContents) Color(0xFF00E5A3) else OnionPrevBlue,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = if (activeFrameElementCount > 0) "Items ($activeFrameElementCount)" else "Items",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (emphasizeContents) Color(0xFF00E5A3) else TextPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Surface(
                    onClick = onOpenTween,
                    shape = RoundedCornerShape(7.dp),
                    color = BrandPinkContainer,
                    border = BorderStroke(1.dp, BrandPink),
                    modifier = Modifier.minimumInteractiveComponentSize().height(26.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 7.dp)) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = "Auto Tween", tint = BrandPinkSoft, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Tween", style = MaterialTheme.typography.labelSmall, color = BrandPinkSoft, fontWeight = FontWeight.Bold)
                    }
                }
                val dupFrameHighlighted = highlightedToolId == "tl_clone_frame"
                IconButton(onClick = onDuplicateFrame, modifier = Modifier.testTag("timeline_duplicate_frame_btn")) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (dupFrameHighlighted) OnionPrevBlue.copy(alpha = 0.18f) else Color.Transparent)
                            .border(
                                width = if (dupFrameHighlighted) 2.dp else 0.dp,
                                color = if (dupFrameHighlighted) OnionPrevBlue else Color.Transparent,
                                shape = RoundedCornerShape(7.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.ControlPointDuplicate,
                            contentDescription = "Duplicate Frame",
                            tint = if (dupFrameHighlighted) OnionPrevBlue else TextSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
                IconButton(
                    onClick = { onMoveFrame(-1) },
                    enabled = currentFrameIndex > 0,
                ) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Move Frame Left", tint = if (currentFrameIndex > 0) TextSecondary else TextTertiary.copy(alpha = 0.35f), modifier = Modifier.size(16.dp))
                }
                IconButton(
                    onClick = { onMoveFrame(1) },
                    enabled = currentFrameIndex < project.frameCount - 1,
                ) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Move Frame Right", tint = if (currentFrameIndex < project.frameCount - 1) TextSecondary else TextTertiary.copy(alpha = 0.35f), modifier = Modifier.size(16.dp))
                }
                if (project.hasLoopRange) {
                    Surface(
                        onClick = { onBatchHold(2) },
                        shape = RoundedCornerShape(7.dp),
                        color = StudioSurface,
                        border = BorderStroke(1.dp, OnionPrevBlue.copy(alpha = 0.7f)),
                        modifier = Modifier.height(26.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                            Text("Range 2×", color = OnionPrevBlue, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Surface(
                        onClick = onDeleteRange,
                        shape = RoundedCornerShape(7.dp),
                        color = StudioSurface,
                        border = BorderStroke(1.dp, StudioError.copy(alpha = 0.7f)),
                        modifier = Modifier.height(26.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                            Text("Del Rng", color = StudioError, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                IconButton(onClick = onDeleteFrame) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Frame", tint = TextSecondary, modifier = Modifier.size(16.dp))
                }
                var showFrameMoreMenu by remember { mutableStateOf(false) }
                Box {
                    IconButton(
                        onClick = { showFrameMoreMenu = true },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("timeline_frame_more_btn"),
                    ) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "More frame options", tint = TextSecondary, modifier = Modifier.size(16.dp))
                    }
                    DropdownMenu(
                        expanded = showFrameMoreMenu,
                        onDismissRequest = { showFrameMoreMenu = false },
                        containerColor = StudioSurfaceHigh,
                    ) {
                        DropdownMenuItem(
                            text = { Text("Duplicate Frame", color = TextPrimary, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.ControlPointDuplicate, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(18.dp)) },
                            onClick = { showFrameMoreMenu = false; onDuplicateFrame() },
                        )
                        DropdownMenuItem(
                            text = { Text("View Layer Drawings", color = TextPrimary, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Layers, contentDescription = null, tint = SnapGuideColor, modifier = Modifier.size(18.dp)) },
                            onClick = { showFrameMoreMenu = false; onToggleViewDrawingsLayer(activeLayerIndex) },
                        )
                        DropdownMenuItem(
                            text = { Text("Organize Layer", color = TextPrimary, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp)) },
                            onClick = { showFrameMoreMenu = false; onOrganizeLayer(activeLayerIndex) },
                        )
                        DropdownMenuItem(
                            text = { Text("Cycle Frame Tag", color = TextPrimary, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Diamond, contentDescription = null, tint = TrimAccentAmber, modifier = Modifier.size(18.dp)) },
                            onClick = { showFrameMoreMenu = false; onCycleTag() },
                        )
                        DropdownMenuItem(
                            text = { Text(if (project.layers.getOrNull(activeLayerIndex)?.isVisible == true) "Hide Layer" else "Unhide Layer", color = TextPrimary, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp)) },
                            onClick = { showFrameMoreMenu = false; onToggleLayerVisibility(activeLayerIndex) },
                        )
                        DropdownMenuItem(
                            text = { Text("Delete Frame", color = StudioError, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = StudioError, modifier = Modifier.size(18.dp)) },
                            onClick = { showFrameMoreMenu = false; onDeleteFrame() },
                        )
                    }
                }
                Surface(
                    onClick = onAddBlankFrame,
                    shape = RoundedCornerShape(7.dp),
                    color = BrandPink,
                    modifier = Modifier.minimumInteractiveComponentSize().height(26.dp).testTag("timeline_add_frame"),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 7.dp)) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add Frame", tint = Color.White, modifier = Modifier.size(13.dp))
                        Text("Frame", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
                Surface(
                    onClick = onAddLayer,
                    shape = RoundedCornerShape(7.dp),
                    color = StudioSurface,
                    border = BorderStroke(1.dp, OnionPrevBlue),
                    modifier = Modifier.minimumInteractiveComponentSize().height(26.dp).testTag("timeline_add_layer_top"),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 7.dp)) {
                        Icon(Icons.Rounded.Layers, contentDescription = "Add Layer or Track", tint = OnionPrevBlue, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("+ Layer", style = MaterialTheme.typography.labelSmall, color = OnionPrevBlue, fontWeight = FontWeight.Bold)
                    }
                }
                val isKeyframeHere = (project.layers.getOrNull(activeLayerIndex)?.frames?.getOrNull(currentFrameIndex)?.tag == FrameTag.KEY) ||
                    project.cameraKeyframes.any { it.frameIndex == currentFrameIndex }
                Surface(
                    onClick = onOpenKeyframeEditor,
                    shape = RoundedCornerShape(7.dp),
                    color = if (isKeyframeHere) Color(0xFFFFD166) else Color(0xFF332910),
                    border = BorderStroke(1.dp, Color(0xFFFFD166)),
                    modifier = Modifier.minimumInteractiveComponentSize().height(26.dp).testTag("timeline_add_keyframe"),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp)) {
                        Icon(
                            Icons.Rounded.Diamond,
                            contentDescription = "Add Keyframe",
                            tint = if (isKeyframeHere) Color(0xFF1A1405) else Color(0xFFFFD166),
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(
                            text = if (isKeyframeHere) "Key" else "+Key",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isKeyframeHere) Color(0xFF1A1405) else Color(0xFFFFD166),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Spacer(Modifier.width(2.dp))
                val curTag = project.layers.getOrNull(activeLayerIndex)?.frames?.getOrNull(currentFrameIndex)?.tag ?: FrameTag.NONE
                CompactPill(
                    label = if (curTag == FrameTag.NONE) "Tag" else curTag.shortLabel,
                    active = curTag != FrameTag.NONE,
                    accent = if (curTag == FrameTag.NONE) TextSecondary else Color(curTag.colorArgb),
                    onClick = onCycleTag,
                )
                val activeLayerObj = project.layers.getOrNull(activeLayerIndex)
                val activeHasTrim = if (linkTrimAllLayers) project.hasLoopRange else (activeLayerObj?.hasTrimRange == true)
                CompactPill("In", project.loopInFrame == currentFrameIndex, onSetLoopIn, accent = BrandPink)
                CompactPill("Out", project.loopOutFrame == currentFrameIndex, onSetLoopOut, accent = OnionPrevBlue)
                CompactPill(
                    label = if (linkTrimAllLayers) "Sync All" else "1 Layer",
                    active = linkTrimAllLayers,
                    accent = if (linkTrimAllLayers) TrimAccentAmber else TextSecondary,
                    onClick = onToggleLinkTrimAllLayers,
                )
                Surface(
                    onClick = { snapEnabled = !snapEnabled },
                    shape = RoundedCornerShape(7.dp),
                    color = if (snapEnabled) SnapGuideColor.copy(alpha = 0.18f) else StudioSurface,
                    border = BorderStroke(1.dp, if (snapEnabled) SnapGuideColor else StudioOutline),
                    modifier = Modifier.minimumInteractiveComponentSize().height(26.dp).testTag("timeline_snap_toggle"),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp)) {
                        Text(
                            text = "Snap",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (snapEnabled) SnapGuideColor else TextSecondary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Surface(
                    onClick = onSplitAtPlayhead,
                    shape = RoundedCornerShape(7.dp),
                    color = StudioSurface,
                    border = BorderStroke(1.dp, TrimAccentAmber.copy(alpha = 0.75f)),
                    modifier = Modifier.minimumInteractiveComponentSize().height(26.dp).testTag("timeline_split_btn"),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp)) {
                        Icon(Icons.Rounded.ContentCut, contentDescription = "Split at Playhead", tint = TrimAccentAmber, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("Split", style = MaterialTheme.typography.labelSmall, color = TrimAccentAmber, fontWeight = FontWeight.Bold)
                    }
                }
                if (activeHasTrim) {
                    Surface(
                        onClick = onApplyTrim,
                        shape = RoundedCornerShape(7.dp),
                        color = TrimAccentAmber.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, TrimAccentAmber),
                        modifier = Modifier.minimumInteractiveComponentSize().height(26.dp).testTag("timeline_apply_trim_btn"),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp)) {
                            Icon(Icons.Rounded.Crop, contentDescription = "Apply Trim", tint = TrimAccentAmber, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("Apply", style = MaterialTheme.typography.labelSmall, color = TrimAccentAmber, fontWeight = FontWeight.Bold)
                        }
                    }
                    CompactPill("Reset", false, onClearLoopRange, accent = TextSecondary)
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
            val vScroll = rememberScrollState()
            val density = LocalDensity.current
            val timelineHaptic = LocalHapticFeedback.current
            var viewportWidthPx by remember { mutableIntStateOf(0) }
            val layersTopDown = project.layers.indices.reversed().toList()
            val rowHeight = if (layersTopDown.size <= 2) 46.dp else 36.dp
            var prevLayerCount by remember { mutableIntStateOf(project.layers.size) }

            // Frame layout geometry shared by trim handles, playhead, and cell drag-and-drop
            val scaledGapDp = timelineGapDp(timelineZoom)
            val frameSpans = remember(project, project.frameCount, timelineZoom) {
                computeFrameSpans(
                    frameCount = project.frameCount,
                    holdForFrame = { project.effectiveHoldForFrame(it) },
                    zoomScale = timelineZoom,
                )
            }
            val spansPx = remember(frameSpans, density) {
                with(density) {
                    frameSpans.map { it.startDp.dp.toPx() to it.endDp.dp.toPx() }
                }
            }
            val totalStripWidthPx = spansPx.lastOrNull()?.second ?: 0f

            // Current trim scope: isolated to active layer unless user enables "Sync All"
            val activeLayerForTrim = project.layers.getOrNull(activeLayerIndex)
            val scopeTrimStart = if (linkTrimAllLayers) {
                project.effectiveLoopStart
            } else {
                activeLayerForTrim?.effectiveTrimStart(project.frameCount) ?: 0
            }
            val scopeTrimEnd = if (linkTrimAllLayers) {
                project.effectiveLoopEnd
            } else {
                activeLayerForTrim?.effectiveTrimEnd(project.frameCount) ?: (project.frameCount - 1).coerceAtLeast(0)
            }

            // Interactive amber-gold clip trim state
            var trimDragSide by remember { mutableStateOf(TrimDragSide.NONE) }
            var liveTrimStart by remember(project.id, project.frameCount, activeLayerIndex, linkTrimAllLayers, scopeTrimStart) {
                mutableIntStateOf(scopeTrimStart)
            }
            var liveTrimEnd by remember(project.id, project.frameCount, activeLayerIndex, linkTrimAllLayers, scopeTrimEnd) {
                mutableIntStateOf(scopeTrimEnd)
            }
            var liveLeftEdgePx by remember { mutableFloatStateOf(0f) }
            var liveRightEdgePx by remember { mutableFloatStateOf(totalStripWidthPx) }

            // Playhead scrub state
            var isScrubbingPlayhead by remember { mutableStateOf(false) }
            var livePlayheadPx by remember { mutableFloatStateOf(0f) }

            // Audio trim live feedback state
            var audioTrimDragSide by remember { mutableStateOf(TrimDragSide.NONE) }
            var audioLiveStartMs by remember { mutableStateOf(0L) }
            var audioLiveEndMs by remember { mutableStateOf(0L) }

            // Magnetic snap targets & active snap guide line state
            val snapThresholdPx = with(density) { 11.dp.toPx() }
            val snapTargets = remember(project, project.frameCount, project.sceneMarkers, project.cameraKeyframes, project.sfxClips, project.layers, activeLayerIndex, linkTrimAllLayers) {
                collectSnapTargets(project, activeLayerIndex, linkTrimAllLayers)
            }
            var activeSnapEdgePx by remember { mutableStateOf<Float?>(null) }
            var activeSnapLabel by remember { mutableStateOf<String?>(null) }

            // Draggable SFX lane state
            var draggingSfxId by remember { mutableStateOf<String?>(null) }
            var draggingSfxName by remember { mutableStateOf("") }
            var liveSfxXPx by remember { mutableFloatStateOf(0f) }
            var liveSfxFrame by remember { mutableIntStateOf(0) }

            val activeTrimStart = if (trimDragSide != TrimDragSide.NONE) {
                liveTrimStart.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
            } else {
                scopeTrimStart
            }
            val activeTrimEnd = if (trimDragSide != TrimDragSide.NONE) {
                liveTrimEnd.coerceIn(activeTrimStart, (project.frameCount - 1).coerceAtLeast(0))
            } else {
                scopeTrimEnd
            }
            val displayLeftEdgePx = if (trimDragSide == TrimDragSide.LEFT) {
                liveLeftEdgePx
            } else {
                spansPx.getOrNull(activeTrimStart)?.first ?: 0f
            }
            val displayRightEdgePx = if (trimDragSide == TrimDragSide.RIGHT) {
                liveRightEdgePx
            } else {
                spansPx.getOrNull(activeTrimEnd)?.second ?: totalStripWidthPx
            }
            val snappedPlayheadXPx = spansPx.getOrNull(currentFrameIndex.coerceIn(0, (spansPx.size - 1).coerceAtLeast(0)))?.first ?: 0f
            val playheadXPx = if (isScrubbingPlayhead) livePlayheadPx else snappedPlayheadXPx
            val activeRowIdx = layersTopDown.indexOf(activeLayerIndex)
            val lockTimelineScroll = trimDragSide != TrimDragSide.NONE || isScrubbingPlayhead || audioTrimDragSide != TrimDragSide.NONE || draggingSfxId != null

            // Auto-scroll to show the newly added layer (bottom for BG/Video at index 0, top otherwise)
            LaunchedEffect(project.layers.size) {
                if (project.layers.size > prevLayerCount) {
                    val newest = project.layers.firstOrNull()
                    val addedAtBottom = activeLayerIndex == 0 ||
                        (newest != null && (newest.staticImagePath != null || newest.name.contains("Video", ignoreCase = true) || newest.name.contains("Roto", ignoreCase = true)))
                    if (addedAtBottom) {
                        vScroll.animateScrollTo(vScroll.maxValue)
                    } else {
                        vScroll.animateScrollTo(0)
                    }
                }
                prevLayerCount = project.layers.size
            }

            // Continuous edge auto-scroll when dragging the white playhead stick or amber trim handles near/past viewport edges
            val sidePadPx = with(density) { TIMELINE_TRIM_SIDE_PAD_DP.dp.toPx() }
            val edgeScrollZonePx = with(density) { 46.dp.toPx() }
            val maxEdgeScrollSpeedPx = with(density) { 10.dp.toPx() }
            val latestSpansPx by rememberUpdatedState(spansPx)
            val latestTotalStripW by rememberUpdatedState(totalStripWidthPx)
            val latestCurrentFrame by rememberUpdatedState(currentFrameIndex)
            val latestAudioScrub by rememberUpdatedState(audioScrubEnabled)
            val latestOnSelectFrame by rememberUpdatedState(onSelectFrame)
            val latestOnScrubAudio by rememberUpdatedState(onScrubAudioAtFrame)

            LaunchedEffect(isScrubbingPlayhead, trimDragSide, viewportWidthPx) {
                if ((!isScrubbingPlayhead && trimDragSide == TrimDragSide.NONE) || viewportWidthPx <= 0) return@LaunchedEffect
                while (true) {
                    val curWorldX = when {
                        isScrubbingPlayhead -> livePlayheadPx
                        trimDragSide == TrimDragSide.LEFT -> liveLeftEdgePx
                        trimDragSide == TrimDragSide.RIGHT -> liveRightEdgePx
                        else -> break
                    }
                    val localX = (curWorldX + sidePadPx) - hScroll.value
                    val desiredDelta = computeTimelineEdgeScrollDelta(
                        localXInViewport = localX,
                        viewportWidthPx = viewportWidthPx.toFloat(),
                        currentScrollPx = hScroll.value,
                        maxScrollPx = hScroll.maxValue,
                        edgeZonePx = edgeScrollZonePx,
                        maxSpeedPxPerTick = maxEdgeScrollSpeedPx,
                    )
                    if (desiredDelta != 0f) {
                        val targetScroll = (hScroll.value + desiredDelta.roundToInt()).coerceIn(0, hScroll.maxValue)
                        val actualDelta = (targetScroll - hScroll.value).toFloat()
                        if (actualDelta != 0f) {
                            hScroll.scrollTo(targetScroll)
                            val sp = latestSpansPx
                            val stripW = latestTotalStripW
                            when {
                                isScrubbingPlayhead -> {
                                    val nextX = (livePlayheadPx + actualDelta).coerceIn(0f, stripW)
                                    livePlayheadPx = nextX
                                    activeSnapEdgePx = null
                                    activeSnapLabel = null
                                    if (sp.isNotEmpty()) {
                                        val nextFrame = resolvePlayheadFrame(nextX, sp).coerceIn(0, sp.lastIndex)
                                        if (nextFrame != latestCurrentFrame) {
                                            latestOnSelectFrame(nextFrame)
                                            if (latestAudioScrub) latestOnScrubAudio(nextFrame)
                                            timelineHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                }
                                trimDragSide == TrimDragSide.LEFT -> {
                                    val maxLeftPx = sp.getOrNull(liveTrimEnd)?.first ?: 0f
                                    val nextLeft = (liveLeftEdgePx + actualDelta).coerceIn(0f, maxLeftPx)
                                    liveLeftEdgePx = nextLeft
                                    activeSnapEdgePx = null
                                    activeSnapLabel = null
                                    if (sp.isNotEmpty()) {
                                        val nextStart = resolveTrimStartFrame(nextLeft, sp, maxEndFrame = liveTrimEnd).coerceIn(0, liveTrimEnd)
                                        if (nextStart != liveTrimStart) {
                                            liveTrimStart = nextStart
                                            timelineHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                }
                                trimDragSide == TrimDragSide.RIGHT -> {
                                    val minRightPx = sp.getOrNull(liveTrimStart)?.second ?: stripW
                                    val nextRight = (liveRightEdgePx + actualDelta).coerceIn(minRightPx, stripW)
                                    liveRightEdgePx = nextRight
                                    activeSnapEdgePx = null
                                    activeSnapLabel = null
                                    if (sp.isNotEmpty()) {
                                        val nextEnd = resolveTrimEndFrame(nextRight, sp, minStartFrame = liveTrimStart).coerceIn(liveTrimStart, sp.lastIndex)
                                        if (nextEnd != liveTrimEnd) {
                                            liveTrimEnd = nextEnd
                                            timelineHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    kotlinx.coroutines.delay(16L)
                }
            }

            // Keep newly added or selected frames smoothly visible when off-screen
            LaunchedEffect(currentFrameIndex, project.frameCount, viewportWidthPx, timelineZoom) {
                if (viewportWidthPx <= 0 || project.frameCount <= 0 || lockTimelineScroll) return@LaunchedEffect
                val safeIdx = currentFrameIndex.coerceIn(0, project.frameCount - 1)
                val span = frameSpans.getOrNull(safeIdx) ?: return@LaunchedEffect
                val startDp = span.startDp + TIMELINE_TRIM_SIDE_PAD_DP
                val activeWidthDp = span.widthDp
                val startPx = with(density) { startDp.dp.toPx() }
                val endPx = with(density) { (startDp + activeWidthDp).dp.toPx() }
                val padPx = with(density) { 18.dp.toPx() }
                when {
                    startPx - padPx < hScroll.value -> {
                        hScroll.animateScrollTo((startPx - padPx).toInt().coerceAtLeast(0))
                    }
                    endPx + padPx > hScroll.value + viewportWidthPx -> {
                        val target = (endPx + padPx - viewportWidthPx).toInt().coerceAtLeast(0)
                        hScroll.animateScrollTo(target)
                    }
                }
            }

            // Drag-and-drop state for holding & dragging any frame cell to any row/column
            var gridOriginInRoot by remember { mutableStateOf(Offset.Zero) }
            var draggingRef by remember { mutableStateOf<TimelineCellRef?>(null) }
            var dragPointerInRoot by remember { mutableStateOf(Offset.Zero) }
            var hoverDropRef by remember { mutableStateOf<TimelineCellRef?>(null) }

            val latestProject by rememberUpdatedState(project)
            val latestResolveDropTarget: (Offset) -> TimelineCellRef? = { pointerInRoot ->
                val curProj = latestProject
                val curLayers = curProj.layers.indices.reversed().toList()
                val relX = pointerInRoot.x - gridOriginInRoot.x
                val relY = pointerInRoot.y - gridOriginInRoot.y
                if (curLayers.isEmpty() || curProj.frameCount <= 0) null
                else {
                    val rowPitchPx = with(density) { (rowHeight + 3.dp).toPx() }
                    val rowIdx = (relY / rowPitchPx).toInt().coerceIn(0, curLayers.lastIndex)
                    val targetLayer = curLayers[rowIdx]
                    var cumPx = 0f
                    var targetFrame = curProj.frameCount - 1
                    for (fIdx in 0 until curProj.frameCount) {
                        val h = curProj.effectiveHoldForFrame(fIdx)
                        val wPx = with(density) { (timelineCellWidthDp(h, timelineZoom) + scaledGapDp).dp.toPx() }
                        cumPx += wPx
                        if (relX <= cumPx) {
                            targetFrame = fIdx
                            break
                        }
                    }
                    TimelineCellRef(targetLayer, targetFrame.coerceIn(0, (curProj.frameCount - 1).coerceAtLeast(0)))
                }
            }
            val resolveDropTarget by rememberUpdatedState(latestResolveDropTarget)

            // Vertically scrollable grid for ALL layers with a single shared horizontal scroll
            // wrapping every layer's frame row so columns stay aligned and swipe smoothly.
            // Hoisted long-press drag-to-reorder state shared by both left headers and right frame rows
            var draggingLayerIdx by remember { mutableStateOf<Int?>(null) }
            var dragLayerOffsetY by remember { mutableFloatStateOf(0f) }
            var hoverLayerRowIdx by remember { mutableStateOf<Int?>(null) }
            val rowStepPx = with(density) { (rowHeight + 3.dp).toPx() }.coerceAtLeast(24f)
            val draggedLayerStartRow = draggingLayerIdx?.let { layersTopDown.indexOf(it) }?.takeIf { it >= 0 }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(vertical = 3.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(vScroll, enabled = !lockTimelineScroll && draggingLayerIdx == null)
                        .padding(horizontal = 6.dp)
                        .testTag("timeline_layer_vscroll"),
                    verticalAlignment = Alignment.Top,
                ) {
                    // Fixed left layer header column
                    Column(
                        modifier = Modifier.width(122.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        // Prominent + Layer button placed at the TOP above all layer rows
                        Surface(
                            onClick = onAddLayer,
                            shape = RoundedCornerShape(8.dp),
                            color = OnionPrevBlue.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, OnionPrevBlue.copy(alpha = 0.78f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(28.dp)
                                .testTag("timeline_add_layer_btn"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 6.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Add,
                                    contentDescription = "Add Layer or Track",
                                    tint = OnionPrevBlue,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = "Add Layer",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OnionPrevBlue,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                            }
                        }
                        Box(modifier = Modifier.fillMaxWidth()) {
                            // Subtle glowing drop-slot outline drawn at the opened gap while dragging
                            val dropSlotRow = hoverLayerRowIdx
                            if (draggingLayerIdx != null && dropSlotRow != null) {
                                val slotOffsetY by animateFloatAsState(
                                    targetValue = dropSlotRow * rowStepPx,
                                    animationSpec = spring(stiffness = 520f, dampingRatio = 0.85f),
                                    label = "layer_drop_slot_left",
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(rowHeight)
                                        .graphicsLayer { translationY = slotOffsetY }
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(SnapGuideColor.copy(alpha = 0.12f))
                                        .border(1.25.dp, SnapGuideColor.copy(alpha = 0.72f), RoundedCornerShape(8.dp)),
                                )
                            }
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                        layersTopDown.forEachIndexed { rowIdx, layerIdx ->
                            val layer = project.layers[layerIdx]
                            val isActiveLayer = layerIdx == activeLayerIndex
                            val isViewingThisLayer = viewDrawingsLayerIndex == layerIdx
                            val isHoverRow = hoverDropRef?.layerIndex == layerIdx && draggingRef != null
                            val isDraggingThisLayer = draggingLayerIdx == layerIdx
                            val curHoverRow = hoverLayerRowIdx
                            val targetShiftPx = when {
                                draggedLayerStartRow == null || curHoverRow == null || isDraggingThisLayer -> 0f
                                curHoverRow > draggedLayerStartRow && rowIdx in (draggedLayerStartRow + 1)..curHoverRow -> -rowStepPx
                                curHoverRow < draggedLayerStartRow && rowIdx in curHoverRow until draggedLayerStartRow -> rowStepPx
                                else -> 0f
                            }
                            val animatedShiftY by animateFloatAsState(
                                targetValue = targetShiftPx,
                                animationSpec = spring(stiffness = 520f, dampingRatio = 0.82f),
                                label = "layer_header_shift_$layerIdx",
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = when {
                                    isDraggingThisLayer -> BrandPinkContainer
                                    isHoverRow -> OnionPrevBlue.copy(alpha = 0.25f)
                                    isViewingThisLayer -> SnapGuideColor.copy(alpha = 0.20f)
                                    isActiveLayer -> BrandPinkContainer
                                    else -> StudioSurfaceHigh
                                },
                                border = BorderStroke(
                                    width = if (isDraggingThisLayer || isActiveLayer || isHoverRow || isViewingThisLayer) 1.25.dp else 0.5.dp,
                                    color = when {
                                        isDraggingThisLayer -> SnapGuideColor
                                        isHoverRow -> OnionPrevBlue
                                        isViewingThisLayer -> SnapGuideColor
                                        isActiveLayer -> BrandPink
                                        else -> StudioOutlineSubtle
                                    },
                                ),
                                shadowElevation = if (isDraggingThisLayer) 10.dp else 0.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(rowHeight)
                                    .zIndex(if (isDraggingThisLayer) 10f else 0f)
                                    .graphicsLayer {
                                        translationY = if (isDraggingThisLayer) dragLayerOffsetY else animatedShiftY
                                        if (isDraggingThisLayer) {
                                            scaleX = 1.04f
                                            scaleY = 1.04f
                                            alpha = 0.94f
                                        }
                                    }
                                    .pointerInput(layerIdx, layersTopDown.size, rowStepPx) {
                                        if (layersTopDown.size <= 1) return@pointerInput
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = {
                                                timelineHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onSelectLayer(layerIdx)
                                                draggingLayerIdx = layerIdx
                                                dragLayerOffsetY = 0f
                                                hoverLayerRowIdx = rowIdx
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragLayerOffsetY += dragAmount.y
                                                val targetRow = (rowIdx + (dragLayerOffsetY / rowStepPx).roundToInt())
                                                    .coerceIn(0, layersTopDown.lastIndex)
                                                if (targetRow != hoverLayerRowIdx) {
                                                    hoverLayerRowIdx = targetRow
                                                    timelineHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                            },
                                            onDragEnd = {
                                                val fromIdx = draggingLayerIdx
                                                val destRow = hoverLayerRowIdx
                                                draggingLayerIdx = null
                                                dragLayerOffsetY = 0f
                                                hoverLayerRowIdx = null
                                                if (fromIdx != null && destRow != null && destRow in layersTopDown.indices) {
                                                    val toLayerIdx = layersTopDown[destRow]
                                                    if (toLayerIdx != fromIdx) {
                                                        onMoveLayerTo(fromIdx, toLayerIdx)
                                                    }
                                                }
                                            },
                                            onDragCancel = {
                                                draggingLayerIdx = null
                                                dragLayerOffsetY = 0f
                                                hoverLayerRowIdx = null
                                            },
                                        )
                                    }
                                    .clickable { onSelectLayer(layerIdx) }
                                    .testTag("timeline_layer_header_$layerIdx"),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { onToggleLayerVisibility(layerIdx) },
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Icon(
                                            if (layer.isVisible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                            contentDescription = "Layer Visibility",
                                            tint = if (layer.isVisible) TextPrimary else TextTertiary,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                    val layerBadge = detectLayerTypeBadge(layer)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            layer.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isActiveLayer || isViewingThisLayer) Color.White else TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (isViewingThisLayer) {
                                            Text(
                                                text = "SOLO",
                                                fontSize = 7.sp,
                                                lineHeight = 8.sp,
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                color = SnapGuideColor,
                                                maxLines = 1,
                                            )
                                        } else if (layerBadge != null) {
                                            Text(
                                                text = layerBadge.first,
                                                fontSize = 7.sp,
                                                lineHeight = 8.sp,
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                color = layerBadge.second,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                    LayerMoreOptionsButton(
                                        layerIndex = layerIdx,
                                        layer = layer,
                                        isViewingDrawings = isViewingThisLayer,
                                        canDelete = project.layers.size > 1,
                                        onDuplicate = { onDuplicateLayer(layerIdx) },
                                        onToggleViewDrawings = { onToggleViewDrawingsLayer(layerIdx) },
                                        onOpenOrganize = { onOrganizeLayer(layerIdx) },
                                        onToggleVisibility = { onToggleLayerVisibility(layerIdx) },
                                        onDelete = { onDeleteLayer(layerIdx) },
                                    )
                                }
                            }
                            }
                        }
                    }
                    }

                    Spacer(Modifier.width(5.dp))

                    // Single horizontally scrollable frame grid across all layers
                    val latestZoom by rememberUpdatedState(timelineZoom)
                    val latestOnZoomChange by rememberUpdatedState(onTimelineZoomChange)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .onSizeChanged { viewportWidthPx = it.width }
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        if (ev.changes.count { it.pressed } >= 2) {
                                            val zoomDelta = ev.calculateZoom()
                                            if (kotlin.math.abs(zoomDelta - 1f) > 0.015f) {
                                                latestOnZoomChange((latestZoom * zoomDelta).coerceIn(TIMELINE_MIN_ZOOM, TIMELINE_MAX_ZOOM))
                                                ev.changes.forEach { it.consume() }
                                            }
                                        }
                                        if (ev.changes.none { it.pressed }) break
                                    }
                                }
                            }
                            .horizontalScroll(hScroll, enabled = !lockTimelineScroll)
                            .testTag("timeline_frame_scroll"),
                    ) {
                        Box(
                            modifier = Modifier.padding(
                                start = TIMELINE_TRIM_SIDE_PAD_DP.dp,
                                end = TIMELINE_TRIM_SIDE_PAD_DP.dp,
                                bottom = 6.dp,
                            ),
                        ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            // Aligned frame number ruler matching the 28.dp + Layer button on the left
                            Row(
                                modifier = Modifier.height(28.dp),
                                horizontalArrangement = Arrangement.spacedBy(scaledGapDp.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                for (fIdx in 0 until project.frameCount) {
                                    val hold = project.effectiveHoldForFrame(fIdx)
                                    val cellWidth = timelineCellWidthDp(hold, timelineZoom).dp
                                    val isCurrent = fIdx == currentFrameIndex
                                    Surface(
                                        onClick = { onSelectFrame(fIdx) },
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (isCurrent) BrandPink.copy(alpha = 0.24f) else StudioSurfaceHigh.copy(alpha = 0.6f),
                                        border = BorderStroke(
                                            width = if (isCurrent) 1.dp else 0.5.dp,
                                            color = if (isCurrent) BrandPink else StudioOutlineSubtle,
                                        ),
                                        modifier = Modifier.width(cellWidth).fillMaxHeight(),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            val tcLabel = computeRulerTimecodeLabel(
                                                frameIndex = fIdx,
                                                fps = project.fps,
                                                holdForFrame = { project.effectiveHoldForFrame(it) },
                                                zoomScale = timelineZoom,
                                            )
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(
                                                    text = "F${fIdx + 1}",
                                                    fontSize = 8.5.sp,
                                                    lineHeight = 9.5.sp,
                                                    fontFamily = MonoFontFamily,
                                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (isCurrent) BrandPinkSoft else TextSecondary,
                                                )
                                                if (tcLabel != null) {
                                                    Text(
                                                        text = tcLabel,
                                                        fontSize = 6.8.sp,
                                                        lineHeight = 7.5.sp,
                                                        fontFamily = MonoFontFamily,
                                                        fontWeight = FontWeight.Medium,
                                                        color = if (isCurrent) SnapGuideColor else TextTertiary,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                Box(
                                    modifier = Modifier.width(44.dp).fillMaxHeight(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "+ New",
                                        fontSize = 8.5.sp,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = TextTertiary,
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier.onGloballyPositioned { gridOriginInRoot = it.positionInRoot() },
                            ) {
                                val rightDropSlotRow = hoverLayerRowIdx
                                if (draggingLayerIdx != null && rightDropSlotRow != null) {
                                    val slotOffsetY by animateFloatAsState(
                                        targetValue = rightDropSlotRow * rowStepPx,
                                        animationSpec = spring(stiffness = 520f, dampingRatio = 0.85f),
                                        label = "layer_drop_slot_right",
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(rowHeight)
                                            .graphicsLayer { translationY = slotOffsetY }
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(SnapGuideColor.copy(alpha = 0.08f))
                                            .border(1.dp, SnapGuideColor.copy(alpha = 0.55f), RoundedCornerShape(8.dp)),
                                    )
                                }
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                            layersTopDown.forEachIndexed { rowIdx, layerIdx ->
                                val layer = project.layers[layerIdx]
                                val isDraggingThisRow = draggingLayerIdx == layerIdx
                                val curHoverRow = hoverLayerRowIdx
                                val targetRowShiftPx = when {
                                    draggedLayerStartRow == null || curHoverRow == null || isDraggingThisRow -> 0f
                                    curHoverRow > draggedLayerStartRow && rowIdx in (draggedLayerStartRow + 1)..curHoverRow -> -rowStepPx
                                    curHoverRow < draggedLayerStartRow && rowIdx in curHoverRow until draggedLayerStartRow -> rowStepPx
                                    else -> 0f
                                }
                                val animatedRowShiftY by animateFloatAsState(
                                    targetValue = targetRowShiftPx,
                                    animationSpec = spring(stiffness = 520f, dampingRatio = 0.82f),
                                    label = "layer_track_shift_$layerIdx",
                                )
                                Row(
                                    modifier = Modifier
                                        .height(rowHeight)
                                        .zIndex(if (isDraggingThisRow) 10f else 0f)
                                        .graphicsLayer {
                                            translationY = if (isDraggingThisRow) dragLayerOffsetY else animatedRowShiftY
                                            if (isDraggingThisRow) alpha = 0.88f
                                        },
                                    horizontalArrangement = Arrangement.spacedBy(scaledGapDp.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    for (fIdx in 0 until project.frameCount) {
                                        val cellRef = TimelineCellRef(layerIdx, fIdx)
                                        val isActiveCell = layerIdx == activeLayerIndex && fIdx == currentFrameIndex
                                        val isPlayheadCol = fIdx == currentFrameIndex && layerIdx != activeLayerIndex
                                        val isMultiSelected = cellRef in selectedCells
                                        val isDraggingThis = draggingRef == cellRef
                                        val isDropTarget = hoverDropRef == cellRef && draggingRef != null && !isDraggingThis
                                        val hold = project.effectiveHoldForFrame(fIdx)
                                        val cellFrame = layer.frames.getOrNull(fIdx)
                                        val tag = cellFrame?.tag ?: FrameTag.NONE
                                        val marker = project.sceneMarkers.firstOrNull { it.frameIndex == fIdx }
                                        val isTrimmedOut = if (linkTrimAllLayers) {
                                            (project.hasLoopRange || trimDragSide != TrimDragSide.NONE) && fIdx !in activeTrimStart..activeTrimEnd
                                        } else {
                                            val rowStart = if (layerIdx == activeLayerIndex && trimDragSide != TrimDragSide.NONE) activeTrimStart else layer.effectiveTrimStart(project.frameCount)
                                            val rowEnd = if (layerIdx == activeLayerIndex && trimDragSide != TrimDragSide.NONE) activeTrimEnd else layer.effectiveTrimEnd(project.frameCount)
                                            (layer.hasTrimRange || (layerIdx == activeLayerIndex && trimDragSide != TrimDragSide.NONE)) && fIdx !in rowStart..rowEnd
                                        }
                                        val cellWidth = timelineCellWidthDp(hold, timelineZoom).dp
                                        var cellOriginInRoot by remember { mutableStateOf(Offset.Zero) }
                                        Box(
                                            modifier = Modifier
                                                .width(cellWidth)
                                                .fillMaxHeight()
                                                .onGloballyPositioned { cellOriginInRoot = it.positionInRoot() }
                                                .clip(RoundedCornerShape(7.dp))
                                                .border(
                                                    width = when {
                                                        isDropTarget || isMultiSelected || isActiveCell -> 2.dp
                                                        isPlayheadCol -> 1.dp
                                                        else -> 1.dp
                                                    },
                                                    color = when {
                                                        isDropTarget -> OnionPrevBlue
                                                        isMultiSelected -> Color(0xFFFFD166)
                                                        isActiveCell -> BrandPink
                                                        isPlayheadCol -> Color.White.copy(alpha = 0.28f)
                                                        tag != FrameTag.NONE -> Color(tag.colorArgb).copy(alpha = 0.8f)
                                                        else -> StudioOutline
                                                    },
                                                    shape = RoundedCornerShape(7.dp),
                                                )
                                                .pointerInput(layerIdx, fIdx) {
                                                    detectTapGestures(
                                                        onTap = {
                                                            onSelectLayer(layerIdx)
                                                            onSelectFrame(fIdx)
                                                        },
                                                        onDoubleTap = {
                                                            onToggleCellSelected(layerIdx, fIdx)
                                                        },
                                                    )
                                                }
                                                .pointerInput(layerIdx, fIdx, layersTopDown.size, project.frameCount) {
                                                    detectDragGesturesAfterLongPress(
                                                        onDragStart = { startOffset ->
                                                            draggingRef = cellRef
                                                            dragPointerInRoot = cellOriginInRoot + startOffset
                                                            hoverDropRef = resolveDropTarget(dragPointerInRoot)
                                                        },
                                                        onDrag = { change, dragAmount ->
                                                            change.consume()
                                                            dragPointerInRoot += dragAmount
                                                            hoverDropRef = resolveDropTarget(dragPointerInRoot)
                                                        },
                                                        onDragEnd = {
                                                            val src = draggingRef
                                                            val dst = hoverDropRef
                                                            if (src != null && dst != null && src != dst) {
                                                                onMoveSingleCell(src.layerIndex, src.frameIndex, dst.layerIndex, dst.frameIndex)
                                                            }
                                                            draggingRef = null
                                                            hoverDropRef = null
                                                        },
                                                        onDragCancel = {
                                                            draggingRef = null
                                                            hoverDropRef = null
                                                        },
                                                    )
                                                }
                                                .testTag("timeline_cell_${layerIdx}_$fIdx"),
                                        ) {
                                            FrameThumbnailCanvas(project, layerIdx, fIdx, revision, Modifier.fillMaxSize())
                                            if (isMultiSelected) {
                                                Box(Modifier.fillMaxSize().background(Color(0x33FFD166)))
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopStart)
                                                        .padding(2.dp)
                                                        .size(14.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(0xFFFFD166)),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Check,
                                                        contentDescription = "Selected",
                                                        tint = Color(0xFF1A1405),
                                                        modifier = Modifier.size(10.dp),
                                                    )
                                                }
                                            }
                                            if (isDraggingThis) {
                                                Box(Modifier.fillMaxSize().background(Color(0x880D0D12)))
                                            }
                                            if (isDropTarget) {
                                                Box(Modifier.fillMaxSize().background(OnionPrevBlue.copy(alpha = 0.25f)))
                                            }
                                            if (isTrimmedOut) {
                                                Box(Modifier.fillMaxSize().background(Color(0x990D0D12)))
                                            }
                                            if (hold > 1 && !isMultiSelected) {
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
                                                    .background(
                                                        when {
                                                            isActiveCell -> BrandPink
                                                            isMultiSelected -> Color(0xFFFFD166)
                                                            else -> Color(0xAA0D0D12)
                                                        }
                                                    )
                                                    .padding(horizontal = 3.dp, vertical = 1.dp),
                                            ) {
                                                Text(
                                                    text = "${fIdx + 1}",
                                                    color = if (isMultiSelected && !isActiveCell) Color(0xFF1A1405) else Color.White,
                                                    fontSize = 8.sp,
                                                    fontFamily = MonoFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            }
                                        }
                                    }
                                    // End-of-row Add Frame button placed right after the last frame in this layer
                                    Surface(
                                        onClick = { onAddBlankFrameAtEndOnLayer(layerIdx) },
                                        shape = RoundedCornerShape(7.dp),
                                        color = if (layerIdx == activeLayerIndex) BrandPink.copy(alpha = 0.16f) else StudioSurfaceHigh,
                                        border = BorderStroke(
                                            width = 1.dp,
                                            color = if (layerIdx == activeLayerIndex) BrandPink.copy(alpha = 0.78f) else StudioOutline,
                                        ),
                                        modifier = Modifier
                                            .width(44.dp)
                                            .fillMaxHeight()
                                            .testTag("timeline_row_add_frame_$layerIdx"),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Rounded.Add,
                                                contentDescription = "Add frame to ${layer.name}",
                                                tint = if (layerIdx == activeLayerIndex) BrandPinkSoft else TextSecondary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                                }
                            }
                        }

                        // Slim amber per-layer trim range bars across every trimmed layer row
                        if (spansPx.isNotEmpty()) {
                            layersTopDown.forEachIndexed { rowIdx, layerIdx ->
                                val layer = project.layers[layerIdx]
                                if (layer.hasTrimRange && rowIdx != activeRowIdx) {
                                    val ls = layer.effectiveTrimStart(project.frameCount)
                                    val le = layer.effectiveTrimEnd(project.frameCount)
                                    val lPx = spansPx.getOrNull(ls)?.first ?: 0f
                                    val rPx = spansPx.getOrNull(le)?.second ?: totalStripWidthPx
                                    val rowTopDp = 28.dp + 3.dp + (rowHeight + 3.dp) * rowIdx
                                    Box(
                                        modifier = Modifier
                                            .offset {
                                                androidx.compose.ui.unit.IntOffset(
                                                    x = lPx.roundToInt(),
                                                    y = with(density) { (rowTopDp + rowHeight - 3.dp).toPx() }.roundToInt(),
                                                )
                                            }
                                            .width(with(density) { (rPx - lPx).coerceAtLeast(4f).toDp() })
                                            .height(2.5.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(TrimAccentAmber.copy(alpha = 0.85f)),
                                    )
                                }
                            }
                        }

                        // Amber-Gold clip trim handles on the active (selected) layer row
                        if (activeRowIdx >= 0 && spansPx.isNotEmpty()) {
                            ClipTrimHandlesOverlay(
                                rowTopOffset = 28.dp + 3.dp + (rowHeight + 3.dp) * activeRowIdx,
                                rowHeight = rowHeight,
                                totalStripWidthPx = totalStripWidthPx,
                                leftEdgePx = displayLeftEdgePx,
                                rightEdgePx = displayRightEdgePx,
                                activeDragSide = trimDragSide,
                                accentColor = TrimAccentAmber,
                                onDragStart = { side ->
                                    liveTrimStart = scopeTrimStart
                                    liveTrimEnd = scopeTrimEnd
                                    liveLeftEdgePx = spansPx.getOrNull(liveTrimStart)?.first ?: 0f
                                    liveRightEdgePx = spansPx.getOrNull(liveTrimEnd)?.second ?: totalStripWidthPx
                                    activeSnapEdgePx = null
                                    activeSnapLabel = null
                                    trimDragSide = side
                                    timelineHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDragDelta = { side, dx ->
                                    when (side) {
                                        TrimDragSide.LEFT -> {
                                            val maxLeftPx = spansPx.getOrNull(liveTrimEnd)?.first ?: 0f
                                            val rawLeft = (liveLeftEdgePx + dx).coerceIn(0f, maxLeftPx)
                                            val baseFrame = resolveTrimStartFrame(rawLeft, spansPx, maxEndFrame = liveTrimEnd)
                                            val snapRes = if (snapEnabled) {
                                                snapFrameToTargets(rawLeft, baseFrame, spansPx, snapTargets, snapThresholdPx, useEndEdge = false)
                                            } else {
                                                com.example.ui.components.SnapResult(baseFrame, null, null)
                                            }
                                            val targetFrame = snapRes.frameIndex.coerceIn(0, liveTrimEnd)
                                            if (snapRes.snapEdgePx != null && targetFrame == snapRes.frameIndex) {
                                                if (activeSnapLabel != snapRes.label || activeSnapEdgePx != snapRes.snapEdgePx) {
                                                    timelineHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                activeSnapEdgePx = snapRes.snapEdgePx
                                                activeSnapLabel = snapRes.label
                                                liveLeftEdgePx = snapRes.snapEdgePx.coerceIn(0f, maxLeftPx)
                                            } else {
                                                activeSnapEdgePx = null
                                                activeSnapLabel = null
                                                liveLeftEdgePx = rawLeft
                                            }
                                            if (targetFrame != liveTrimStart) {
                                                liveTrimStart = targetFrame
                                                timelineHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                        TrimDragSide.RIGHT -> {
                                            val minRightPx = spansPx.getOrNull(liveTrimStart)?.second ?: totalStripWidthPx
                                            val rawRight = (liveRightEdgePx + dx).coerceIn(minRightPx, totalStripWidthPx)
                                            val baseFrame = resolveTrimEndFrame(rawRight, spansPx, minStartFrame = liveTrimStart)
                                            val snapRes = if (snapEnabled) {
                                                snapFrameToTargets(rawRight, baseFrame, spansPx, snapTargets, snapThresholdPx, useEndEdge = true)
                                            } else {
                                                com.example.ui.components.SnapResult(baseFrame, null, null)
                                            }
                                            val targetFrame = snapRes.frameIndex.coerceIn(liveTrimStart, (spansPx.lastIndex).coerceAtLeast(0))
                                            if (snapRes.snapEdgePx != null && targetFrame == snapRes.frameIndex) {
                                                if (activeSnapLabel != snapRes.label || activeSnapEdgePx != snapRes.snapEdgePx) {
                                                    timelineHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                activeSnapEdgePx = snapRes.snapEdgePx
                                                activeSnapLabel = snapRes.label
                                                liveRightEdgePx = snapRes.snapEdgePx.coerceIn(minRightPx, totalStripWidthPx)
                                            } else {
                                                activeSnapEdgePx = null
                                                activeSnapLabel = null
                                                liveRightEdgePx = rawRight
                                            }
                                            if (targetFrame != liveTrimEnd) {
                                                liveTrimEnd = targetFrame
                                                timelineHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                        TrimDragSide.NONE -> Unit
                                    }
                                },
                                onDragEnd = { side ->
                                    if (side != TrimDragSide.NONE) {
                                        val finalStart = liveTrimStart
                                        val finalEnd = liveTrimEnd
                                        trimDragSide = TrimDragSide.NONE
                                        activeSnapEdgePx = null
                                        activeSnapLabel = null
                                        onSetTrimRange(finalStart, finalEnd)
                                    }
                                },
                                modifier = Modifier.matchParentSize(),
                            )
                        }

                        // Vertical mint snap guide line while snapping trim or playhead
                        activeSnapEdgePx?.let { snapX ->
                            Box(modifier = Modifier.matchParentSize()) {
                                TimelineSnapGuideLine(snapXPx = snapX)
                            }
                        }

                        // Draggable thin crisp white vertical playhead line intersecting ruler & all tracks
                        if (spansPx.isNotEmpty()) {
                            Box(modifier = Modifier.matchParentSize()) {
                                TimelinePlayheadLine(
                                    playheadXPx = playheadXPx,
                                    isScrubbing = isScrubbingPlayhead,
                                    onScrubStart = {
                                        livePlayheadPx = snappedPlayheadXPx
                                        activeSnapEdgePx = null
                                        activeSnapLabel = null
                                        isScrubbingPlayhead = true
                                        timelineHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    },
                                    onScrubDelta = { dx ->
                                        val rawX = (livePlayheadPx + dx).coerceIn(0f, totalStripWidthPx)
                                        val baseFrame = resolvePlayheadFrame(rawX, spansPx)
                                        val snapRes = if (snapEnabled) {
                                            snapFrameToTargets(rawX, baseFrame, spansPx, snapTargets, snapThresholdPx, useEndEdge = false)
                                        } else {
                                            com.example.ui.components.SnapResult(baseFrame, null, null)
                                        }
                                        val snappedFrame = snapRes.frameIndex.coerceIn(0, (spansPx.lastIndex).coerceAtLeast(0))
                                        if (snapRes.snapEdgePx != null) {
                                            if (activeSnapLabel != snapRes.label || activeSnapEdgePx != snapRes.snapEdgePx) {
                                                timelineHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            activeSnapEdgePx = snapRes.snapEdgePx
                                            activeSnapLabel = snapRes.label
                                            livePlayheadPx = snapRes.snapEdgePx.coerceIn(0f, totalStripWidthPx)
                                        } else {
                                            activeSnapEdgePx = null
                                            activeSnapLabel = null
                                            livePlayheadPx = rawX
                                        }
                                        if (snappedFrame != currentFrameIndex) {
                                            onSelectFrame(snappedFrame)
                                            if (audioScrubEnabled) onScrubAudioAtFrame(snappedFrame)
                                            timelineHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    },
                                    onScrubEnd = {
                                        isScrubbingPlayhead = false
                                        activeSnapEdgePx = null
                                        activeSnapLabel = null
                                    },
                                )
                            }
                        }
                        }
                    }
                }

                // Dedicated Camera Keyframe Track row (when camera track added or keyframes exist)
                if (showCameraRow) {
                    CameraTimelineTrackRow(
                        frameCount = project.frameCount,
                        currentFrameIndex = currentFrameIndex,
                        cameraKeyframes = project.cameraKeyframes,
                        applyCameraPreview = applyCameraPreview,
                        timelineZoom = timelineZoom,
                        holdForFrame = { project.effectiveHoldForFrame(it) },
                        hScroll = hScroll,
                        scrollEnabled = !lockTimelineScroll,
                        onToggleCameraPreview = onToggleCameraPreview,
                        onSelectFrameAndEdit = { fIdx ->
                            onSelectFrame(fIdx)
                            onOpenKeyframeEditor()
                        },
                    )
                }

                // Dedicated Reference Layer Track row (when reference image is attached)
                project.referenceImagePath?.let { refPath ->
                    ReferenceTimelineTrackRow(
                        referenceImagePath = refPath,
                        referenceVisible = referenceVisible,
                        onToggleVisible = onToggleReference,
                        onReplaceReference = onReplaceReference,
                        onRemoveReference = onRemoveReference,
                    )
                }

                // Live Audio Waveform Strip with interactive amber-gold trim handles, scrub preview toggle & fade pill
                project.audioTrack?.let { audio ->
                    val fadeOptions = listOf(0L, 500L, 1000L, 2000L)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            onClick = onTapAudioTrack,
                            shape = RoundedCornerShape(6.dp),
                            color = StudioSurfaceHigh,
                            border = BorderStroke(0.5.dp, BrandPink.copy(alpha = 0.5f)),
                            modifier = Modifier.width(44.dp).fillMaxHeight(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 2.dp),
                            ) {
                                Icon(Icons.Rounded.MusicNote, contentDescription = "Audio Track", tint = if (audio.isMuted) TextTertiary else BrandPink, modifier = Modifier.size(11.dp))
                                Text("Aud", style = MaterialTheme.typography.labelSmall, color = if (audio.isMuted) TextTertiary else BrandPinkSoft, fontSize = 8.sp, maxLines = 1)
                            }
                        }
                        Spacer(Modifier.width(2.dp))
                        // 1-tap audio scrub snippet preview toggle
                        Surface(
                            onClick = { onToggleAudioScrub(!audioScrubEnabled) },
                            shape = RoundedCornerShape(6.dp),
                            color = if (audioScrubEnabled) SnapGuideColor.copy(alpha = 0.2f) else StudioSurfaceHigh,
                            border = BorderStroke(0.5.dp, if (audioScrubEnabled) SnapGuideColor else StudioOutlineSubtle),
                            modifier = Modifier.minimumInteractiveComponentSize().width(24.dp).fillMaxHeight().testTag("audio_scrub_toggle_btn"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = if (audioScrubEnabled) "Disable audio scrub preview" else "Enable audio scrub preview",
                                    tint = if (audioScrubEnabled) SnapGuideColor else TextSecondary,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(2.dp))
                        // 1-tap audio fade cycle chip (0s -> 0.5s -> 1.0s -> 2.0s)
                        Surface(
                            onClick = {
                                val nextIdx = (fadeOptions.indexOfFirst { it >= project.audioFadeInMs } + 1) % fadeOptions.size
                                val nextMs = fadeOptions[nextIdx]
                                onSetAudioFade(nextMs, nextMs)
                            },
                            shape = RoundedCornerShape(6.dp),
                            color = if (project.audioFadeInMs > 0L || project.audioFadeOutMs > 0L) TrimAccentAmber.copy(alpha = 0.18f) else StudioSurfaceHigh,
                            border = BorderStroke(0.5.dp, if (project.audioFadeInMs > 0L || project.audioFadeOutMs > 0L) TrimAccentAmber else StudioOutlineSubtle),
                            modifier = Modifier.width(26.dp).fillMaxHeight().testTag("audio_fade_cycle_btn"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                val label = if (project.audioFadeInMs == 0L) "F" else "${String.format(java.util.Locale.US, "%.1f", project.audioFadeInMs / 1000f)}"
                                Text(label, fontSize = 8.sp, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, color = if (project.audioFadeInMs > 0L) TrimAccentAmber else TextSecondary)
                            }
                        }
                        Spacer(Modifier.width(4.dp))
                        AudioTrimWaveformStrip(
                            audio = audio,
                            accentColor = TrimAccentAmber,
                            onTrimCommit = onAudioTrimChange,
                            onLiveTrimChange = { side, sMs, eMs ->
                                audioTrimDragSide = side
                                audioLiveStartMs = sMs
                                audioLiveEndMs = eMs
                            },
                            maxFrameOffset = (project.frameCount - 1).coerceAtLeast(1),
                            onStartFrameOffsetCommit = onAudioStartFrameOffsetChange,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }

                // Dedicated Voiceover (Mic) Track row (shows live while recording & waveform + trim after)
                if (showVoiceoverRow) {
                    VoiceoverTimelineTrackRow(
                        voiceover = project.voiceoverTrack,
                        isRecording = isRecordingVoice,
                        recordingElapsedMs = recordingElapsedMs,
                        onStopRecording = onStopVoiceRecording,
                        onToggleMute = onToggleVoiceoverMute,
                        onTrimCommit = onVoiceoverTrimChange,
                        onLiveTrimChange = { side, sMs, eMs ->
                            audioTrimDragSide = side
                            audioLiveStartMs = sMs
                            audioLiveEndMs = eMs
                        },
                        onRemove = onRemoveVoiceover,
                        maxFrameOffset = (project.frameCount - 1).coerceAtLeast(1),
                        onStartFrameOffsetCommit = onVoiceoverStartFrameOffsetChange,
                    )
                }

                // Dedicated Draggable SFX Clip Lane aligned to main timeline scroll & zoom
                if (project.sfxClips.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .padding(horizontal = 6.dp)
                            .testTag("timeline_sfx_track"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            onClick = onTapAudioTrack,
                            shape = RoundedCornerShape(6.dp),
                            color = StudioSurfaceHigh,
                            border = BorderStroke(0.5.dp, SfxLaneAccent.copy(alpha = 0.6f)),
                            modifier = Modifier.width(92.dp).fillMaxHeight(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            ) {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = "SFX Lane", tint = SfxLaneAccent, modifier = Modifier.size(11.dp))
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = "SFX ${project.sfxClips.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SfxLaneAccent,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f),
                                )
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(20.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable(onClick = onAddSfxClip)
                                        .testTag("sfx_track_add_btn"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "Add SFX clip",
                                        tint = SfxLaneAccent,
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(5.dp))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .horizontalScroll(hScroll, enabled = !lockTimelineScroll)
                                .testTag("timeline_sfx_lane_scroll"),
                        ) {
                            SfxClipTimelineLane(
                                sfxClips = project.sfxClips,
                                spansPx = spansPx,
                                totalStripWidthPx = totalStripWidthPx,
                                activeDragClipId = draggingSfxId,
                                liveDragXPx = liveSfxXPx,
                                onDragStart = { clip, startX ->
                                    draggingSfxId = clip.id
                                    draggingSfxName = clip.displayName
                                    liveSfxXPx = startX
                                    liveSfxFrame = clip.frameIndex
                                    timelineHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDragDelta = { _, dx ->
                                    val nextX = (liveSfxXPx + dx).coerceIn(0f, totalStripWidthPx)
                                    liveSfxXPx = nextX
                                    val snappedFrame = resolvePlayheadFrame(nextX, spansPx)
                                    if (snappedFrame != liveSfxFrame) {
                                        liveSfxFrame = snappedFrame
                                        timelineHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                },
                                onDragEnd = { clip ->
                                    val targetFrame = liveSfxFrame
                                    draggingSfxId = null
                                    onMoveSfxClip(clip.id, targetFrame)
                                },
                            )
                        }
                    }
                }
            }

            // Floating drag preview badge while long-press dragging a frame cell
            val dragSrc = draggingRef
            val dragDst = hoverDropRef
            if (dragSrc != null && dragDst != null) {
                val srcName = project.layers.getOrNull(dragSrc.layerIndex)?.name ?: "Layer"
                val dstName = project.layers.getOrNull(dragDst.layerIndex)?.name ?: "Layer"
                val label = if (dragSrc == dragDst) {
                    "Dragging $srcName F${dragSrc.frameIndex + 1}…"
                } else {
                    "Move $srcName F${dragSrc.frameIndex + 1} → $dstName F${dragDst.frameIndex + 1}"
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xEE121622),
                    border = BorderStroke(1.dp, OnionPrevBlue),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 4.dp)
                        .testTag("timeline_drag_preview"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.DriveFileMove,
                            contentDescription = null,
                            tint = OnionPrevBlue,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }

            // Floating live trim, playhead scrub, SFX drag, or audio trim feedback badge
            when {
                trimDragSide != TrimDragSide.NONE -> TrimFeedbackBadge(
                    side = trimDragSide,
                    startFrame = activeTrimStart,
                    endFrame = activeTrimEnd,
                    fps = project.fps,
                    holdForFrame = { project.effectiveHoldForFrame(it) },
                    isLayerScoped = !linkTrimAllLayers,
                    snapLabel = activeSnapLabel,
                    accentColor = TrimAccentAmber,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 4.dp),
                )
                isScrubbingPlayhead -> ScrubFeedbackBadge(
                    frameIndex = currentFrameIndex,
                    fps = project.fps,
                    holdForFrame = { project.effectiveHoldForFrame(it) },
                    snapLabel = activeSnapLabel,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 4.dp),
                )
                draggingSfxId != null -> SfxDragFeedbackBadge(
                    clipName = draggingSfxName,
                    frameIndex = liveSfxFrame,
                    fps = project.fps,
                    holdForFrame = { project.effectiveHoldForFrame(it) },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 4.dp),
                )
                audioTrimDragSide != TrimDragSide.NONE -> AudioTrimFeedbackBadge(
                    startMs = audioLiveStartMs,
                    endMs = audioLiveEndMs,
                    accentColor = TrimAccentAmber,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 4.dp),
                )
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
        Triple(DrawingTool.ONION, ImageVector.vectorResource(R.drawable.ic_onion_skin), "Onion"),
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
