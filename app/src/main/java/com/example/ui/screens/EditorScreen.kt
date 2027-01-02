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
import androidx.compose.material.icons.rounded.Label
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
import com.example.ui.components.AiChatMinimizedPill
import com.example.ui.components.AiProviderSettingsDialog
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
import com.example.viewmodel.applySmartMotionToLayer
import com.example.viewmodel.applyUnifiedSceneLighting
import com.example.viewmodel.clearUnifiedSceneLighting
import com.example.viewmodel.insertSmartBlueprint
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
import com.example.ui.components.AiArtistFloatingHud
import com.example.viewmodel.EditorUiState
import com.example.viewmodel.EditorViewModel
import com.example.viewmodel.addAiAnimatedClipToTimeline
import com.example.viewmodel.addAiRasterAssetToCanvas
import com.example.viewmodel.dismissAiArtistPanel
import com.example.viewmodel.generateAiStudioAsset
import com.example.viewmodel.pauseResumeAiArtist
import com.example.viewmodel.acceptArtistStageAndContinue
import com.example.viewmodel.reassignArtistStageLayer
import com.example.viewmodel.resolveAiArtistConfirmation
import com.example.viewmodel.resumeArtistFromExactCheckpoint
import com.example.viewmodel.setAiAutoApproveDestructiveActions
import com.example.viewmodel.saveAiAnimatedClipToMyAssets
import com.example.viewmodel.saveAiRasterAssetToMyAssets
import com.example.viewmodel.rollbackCurrentAiDirectorTask
import com.example.viewmodel.sendAiArtistSteering
import com.example.viewmodel.setAiArtistRunMode
import com.example.viewmodel.skipArtistStageAndContinue
import com.example.viewmodel.startAutonomousAiArtist
import com.example.viewmodel.stopAiArtist
import com.example.viewmodel.undoLastAiArtistStep
import kotlin.math.roundToInt

internal sealed interface QuickTagTarget {
    data class Layer(val layerIndex: Int) : QuickTagTarget
    data object Audio : QuickTagTarget
    data object Voiceover : QuickTagTarget
    data object Reference : QuickTagTarget
    data class Sfx(val sfxId: String) : QuickTagTarget
}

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
    var showAnimationLabDialog by remember { mutableStateOf(false) }
    var animationLabInitialTab by remember { mutableStateOf(com.example.ui.components.StudioRoadmapTab.RIG) }
    var quickTagTarget by remember { mutableStateOf<QuickTagTarget?>(null) }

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
    var appliedFullscreenWindow by remember { mutableStateOf(false) }
    LaunchedEffect(state.isFullscreenPreview, fullscreenLandscapeRequested) {
        if (!state.isFullscreenPreview) {
            showFullscreenToolsSheet = false
            fullscreenLandscapeRequested = false
            if (!appliedFullscreenWindow) return@LaunchedEffect
        }
        val activity = findActivity(context) ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(activity.window, view)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (state.isFullscreenPreview) {
            appliedFullscreenWindow = true
            controller.hide(WindowInsetsCompat.Type.systemBars())
            val desiredOrientation = if (fullscreenLandscapeRequested) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            if (activity.requestedOrientation != desiredOrientation) {
                activity.requestedOrientation = desiredOrientation
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val lp = activity.window.attributes
                if (lp.layoutInDisplayCutoutMode != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES) {
                    lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    activity.window.attributes = lp
                }
            }
        } else {
            appliedFullscreenWindow = false
            controller.show(WindowInsetsCompat.Type.systemBars())
            if (activity.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val lp = activity.window.attributes
                if (lp.layoutInDisplayCutoutMode != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT) {
                    lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                    activity.window.attributes = lp
                }
            }
        }
    }
    DisposableEffect(vdcManager, context, view) {
        onDispose {
            vdcManager.cancelActiveStroke()
            if (appliedFullscreenWindow) {
                appliedFullscreenWindow = false
                findActivity(context)?.let { activity ->
                    if (activity.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
                        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val lp = activity.window.attributes
                        if (lp.layoutInDisplayCutoutMode != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT) {
                            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                            activity.window.attributes = lp
                        }
                    }
                    WindowCompat.getInsetsController(activity.window, view)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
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
            val chooser = android.content.Intent.createChooser(sendIntent, "Export Animation Asset").apply {
                if (context !is android.app.Activity) {
                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
        }.onFailure {
            viewModel.showStatus("Could not open share sheet for asset")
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
            viewModel.cancelVoiceRecording("Microphone permission is required to record voiceover")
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
                spatialGridOverlay = state.spatialGridOverlay,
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
                    onOpenAnimationLab = {
                        animationLabInitialTab = com.example.ui.components.StudioRoadmapTab.PATH
                        showAnimationLabDialog = true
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
                    spatialGridEnabled = state.spatialGridOverlay.enabled,
                    onOpenSpatialGrid = { viewModel.setShowSpatialGridSheet(true) },
                    onOpenSmartStudio = { viewModel.setShowSmartStudioSheet(true) },
                    desktopConnectRunning = com.example.desktop.DesktopConnectManager.status.collectAsStateWithLifecycle().value.state == com.example.desktop.DesktopServerState.RUNNING,
                    desktopClientCount = com.example.desktop.DesktopConnectManager.status.collectAsStateWithLifecycle().value.activeSocketCount,
                    onOpenDesktopConnect = { com.example.desktop.DesktopConnectManager.setShowSheet(true) },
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
                                onOpenTagTarget = { target -> quickTagTarget = target },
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
                            aiChatMode = state.aiChatMode,
                            selectedAiModel = state.selectedAiModel,
                            selectedAiImageModel = state.selectedAiImageModel,
                            aiMemory = state.aiMemory,
                            onSelectAiChatMode = viewModel::setAiChatMode,
                            onSelectAiModel = viewModel::setAiModel,
                            onSelectAiImageModel = viewModel::setAiImageModel,
                            activeAiProviderLabel = state.aiProviderRegistry.activeProvider.name,
                            activeAiModelShortLabel = if (state.aiProviderRegistry.activeProvider.protocol == com.example.ai.AiProviderProtocol.FIREBASE_GEMINI) {
                                state.selectedAiModel.shortName
                            } else {
                                state.aiProviderRegistry.activeModel.displayName
                            },
                            activeAiModelSupportsVision = state.aiProviderRegistry.activeProvider.supportsVision && state.aiProviderRegistry.activeModel.supportsVision,
                            onOpenAiProviderSettings = { viewModel.setShowAiProviderSettings(true) },
                            onStopAiGeneration = viewModel::stopAiChatTurn,
                            onCompactAiMemoryNow = { viewModel.compactAiMemoryNow(false) },
                            onClearAiMemory = viewModel::clearAiMemory,
                            onExecuteAiPlan = viewModel::executeAiPlanCard,
                            onRetryAiMessage = viewModel::retryAiChatMessage,
                            onSendAiMessage = viewModel::sendAiChatMessage,
                            onGenerateAnimatic = viewModel::generateAiAnimatic,
                            onSetAiImageAsBg = viewModel::setAiImageAsBgLayer,
                            onAddAiRasterLayer = { path, name -> viewModel.addAiRasterAssetToCanvas(path, name) },
                            onSaveAiRasterAsset = { path, name, transparent -> viewModel.saveAiRasterAssetToMyAssets(path, name, transparent) },
                            onAddAiAnimatedClip = { paths, name, fps -> viewModel.addAiAnimatedClipToTimeline(paths, name, fps) },
                            onSaveAiAnimatedClip = { paths, name, fps, transparent -> viewModel.saveAiAnimatedClipToMyAssets(paths, name, fps, transparent) },
                            onExportVideoNow = viewModel::exportVideoFromAiChat,
                            onPreviewLoopNow = viewModel::previewLoopFromAiChat,
                            onClearAiChat = viewModel::clearAiChat,
                            aiArtistState = state.aiArtistState,
                            onSelectArtistRunMode = { viewModel.setAiArtistRunMode(it) },
                            onStartAiArtist = { viewModel.startAutonomousAiArtist(it) },
                            onPauseResumeAiArtist = { viewModel.pauseResumeAiArtist() },
                            onRetryResumeAiArtist = { viewModel.resumeArtistFromExactCheckpoint() },
                            onStopAiArtist = { viewModel.stopAiArtist() },
                            onUndoAiArtistStep = { viewModel.undoLastAiArtistStep() },
                            onSendAiArtistSteering = { viewModel.sendAiArtistSteering(it) },
                            onResolveAiArtistConfirm = { viewModel.resolveAiArtistConfirmation(it) },
                            onDismissAiArtist = { viewModel.dismissAiArtistPanel() },
                            onRollbackAiTask = { viewModel.rollbackCurrentAiDirectorTask() },
                            onAcceptAiStage = { viewModel.acceptArtistStageAndContinue(it) },
                            onSkipAiStage = { viewModel.skipArtistStageAndContinue(it) },
                            onReassignAiStageLayer = { stageId, existingId, newName ->
                                viewModel.reassignArtistStageLayer(stageId, existingId, newName)
                            },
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
                                    onTagSfx = { sfxId -> quickTagTarget = QuickTagTarget.Sfx(sfxId) },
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
                                                StudioHubAction("Anim Lab", Icons.Rounded.Animation, Color(0xFF00E5A3), testTag = "hub_animation_lab") {
                                                    animationLabInitialTab = com.example.ui.components.StudioRoadmapTab.RIG
                                                    showAnimationLabDialog = true
                                                },
                                                StudioHubAction("Notes", Icons.Rounded.Flag, Color(0xFFFFD166), testTag = "hub_pinned_notes") {
                                                    animationLabInitialTab = com.example.ui.components.StudioRoadmapTab.NOTES
                                                    showAnimationLabDialog = true
                                                },
                                                StudioHubAction("Clips/QC", Icons.Rounded.MovieFilter, BrandPink, testTag = "hub_clips_qc") {
                                                    animationLabInitialTab = com.example.ui.components.StudioRoadmapTab.CLIPS
                                                    showAnimationLabDialog = true
                                                },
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
                    onTagSfx = { sfxId -> quickTagTarget = QuickTagTarget.Sfx(sfxId) },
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
                    onOpenTagTarget = { target -> quickTagTarget = target },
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
                    onOpenAnimationLab = {
                        animationLabInitialTab = com.example.ui.components.StudioRoadmapTab.RIG
                        showAnimationLabDialog = true
                    },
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
                assignedTag = project.referenceImageTagId?.let { tid -> project.trackerTags.firstOrNull { it.id == tid } },
                onOpenTagPicker = { quickTagTarget = QuickTagTarget.Reference },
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
                        onTagSfx = { sfxId -> quickTagTarget = QuickTagTarget.Sfx(sfxId) },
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
            trackerTags = project.trackerTags,
            onSetMyAssetTag = viewModel::updateSymbolTrackerTag,
            onCreateTrackerTag = { name, color -> viewModel.createTrackerTag(name, color) },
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
            assignedTag = orgLayer.trackerTagId?.let { tid -> project.trackerTags.firstOrNull { it.id == tid } },
            onOpenTagPicker = { quickTagTarget = QuickTagTarget.Layer(orgIdx) },
        )
    }
    val activeQuickTagTarget = quickTagTarget
    if (activeQuickTagTarget != null && project != null) {
        val (tagTitle, currentTid) = when (activeQuickTagTarget) {
            is QuickTagTarget.Layer -> {
                val layer = project.layers.getOrNull(activeQuickTagTarget.layerIndex)
                "Tag Layer: ${layer?.name ?: "Layer"}" to layer?.trackerTagId
            }
            QuickTagTarget.Audio -> "Tag Audio Track" to project.audioTrack?.trackerTagId
            QuickTagTarget.Voiceover -> "Tag Voiceover Track" to project.voiceoverTrack?.trackerTagId
            QuickTagTarget.Reference -> "Tag Reference Image" to project.referenceImageTagId
            is QuickTagTarget.Sfx -> {
                val clip = project.sfxClips.firstOrNull { it.id == activeQuickTagTarget.sfxId }
                "Tag SFX: ${clip?.displayName?.substringBeforeLast('.') ?: "Clip"}" to clip?.trackerTagId
            }
        }
        com.example.ui.components.QuickTagPickerDialog(
            title = tagTitle,
            tags = project.trackerTags,
            currentTagId = currentTid,
            onSelectTag = { tid ->
                when (activeQuickTagTarget) {
                    is QuickTagTarget.Layer -> viewModel.assignLayerTrackerTag(activeQuickTagTarget.layerIndex, tid)
                    QuickTagTarget.Audio -> viewModel.assignAudioTrackerTag(tid)
                    QuickTagTarget.Voiceover -> viewModel.assignVoiceoverTrackerTag(tid)
                    QuickTagTarget.Reference -> viewModel.assignReferenceTrackerTag(tid)
                    is QuickTagTarget.Sfx -> {
                        val entry = com.example.engine.TagUsageEntry(
                            id = "sfx_${activeQuickTagTarget.sfxId}",
                            kind = com.example.engine.TagUsageKind.SFX,
                            displayName = "SFX",
                            sfxId = activeQuickTagTarget.sfxId,
                            subtitle = "",
                        )
                        viewModel.assignTagToUsage(entry, tid)
                    }
                }
            },
            onCreateTag = { name, col -> viewModel.createTrackerTag(name, col) },
            onDismiss = { quickTagTarget = null },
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
            onGenerateStudio = { prompt, cat, mode, quality, style, motion, frames, removeBg ->
                viewModel.generateAiStudioAsset(prompt, cat, mode, quality, style, motion, frames, removeBg)
            },
            onAddToCanvas = viewModel::insertLibraryAsset,
            onSaveToMyAssets = viewModel::saveLibraryAssetToMyAssets,
            onAddRasterToCanvas = { path, name -> viewModel.addAiRasterAssetToCanvas(path, name) },
            onSaveRasterToMyAssets = { path, name, transparent -> viewModel.saveAiRasterAssetToMyAssets(path, name, transparent) },
            onAddAnimatedClipToTimeline = { paths, name, fps -> viewModel.addAiAnimatedClipToTimeline(paths, name, fps) },
            onSaveAnimatedClipToMyAssets = { paths, name, fps, transparent -> viewModel.saveAiAnimatedClipToMyAssets(paths, name, fps, transparent) },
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
    EditorSpatialAndRigDialogs(
        state = state,
        project = project,
        viewModel = viewModel,
    )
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
            savedPalette = state.savedPalette,
            onSaveToPalette = viewModel::saveColorToPalette,
            onRemoveFromPalette = viewModel::removeColorFromPalette,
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
            savedPalette = state.savedPalette,
            onSaveToPalette = viewModel::saveColorToPalette,
            onRemoveFromPalette = viewModel::removeColorFromPalette,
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
            activeChatMode = state.aiChatMode,
            selectedModel = state.selectedAiModel,
            selectedImageModel = state.selectedAiImageModel,
            aiMemory = state.aiMemory,
            onSelectChatMode = viewModel::setAiChatMode,
            onSelectModel = viewModel::setAiModel,
            onSelectImageModel = viewModel::setAiImageModel,
            activeProviderLabel = state.aiProviderRegistry.activeProvider.name,
            activeModelShortLabel = if (state.aiProviderRegistry.activeProvider.protocol == com.example.ai.AiProviderProtocol.FIREBASE_GEMINI) {
                state.selectedAiModel.shortName
            } else {
                state.aiProviderRegistry.activeModel.shortDisplayLabel
            },
            activeModelSupportsVision = state.aiProviderRegistry.canInspectCanvasVisually(),
            onOpenProviderSettings = { viewModel.setShowAiProviderSettings(true) },
            onCompactMemoryNow = { viewModel.compactAiMemoryNow(false) },
            onClearMemory = viewModel::clearAiMemory,
            onExecutePlan = viewModel::executeAiPlanCard,
            onAnswerQuestion = viewModel::answerAiQuestionCard,
            onRetryMessage = viewModel::retryAiChatMessage,
            onSendMessage = viewModel::sendAiChatMessage,
            onStopGeneration = viewModel::stopAiChatTurn,
            onMinimize = viewModel::minimizeAiChat,
            onGenerateAnimatic = viewModel::generateAiAnimatic,
            onSetImageAsBgLayer = viewModel::setAiImageAsBgLayer,
            onAddRasterAssetLayer = { path, name -> viewModel.addAiRasterAssetToCanvas(path, name) },
            onSaveRasterAsset = { path, name, transparent -> viewModel.saveAiRasterAssetToMyAssets(path, name, transparent) },
            onAddAnimatedClipToTimeline = { paths, name, fps -> viewModel.addAiAnimatedClipToTimeline(paths, name, fps) },
            onSaveAnimatedClipAsset = { paths, name, fps, transparent -> viewModel.saveAiAnimatedClipToMyAssets(paths, name, fps, transparent) },
            onExportVideoNow = viewModel::exportVideoFromAiChat,
            onPreviewLoopNow = viewModel::previewLoopFromAiChat,
            onClearChat = viewModel::clearAiChat,
            artistState = state.aiArtistState,
            onSelectArtistRunMode = { viewModel.setAiArtistRunMode(it) },
            onStartAiArtist = { viewModel.startAutonomousAiArtist(it) },
            onPauseResumeAiArtist = { viewModel.pauseResumeAiArtist() },
            onRetryResumeAiArtist = { viewModel.resumeArtistFromExactCheckpoint() },
            onStopAiArtist = { viewModel.stopAiArtist() },
            onUndoAiArtistStep = { viewModel.undoLastAiArtistStep() },
            onSendAiArtistSteering = { viewModel.sendAiArtistSteering(it) },
            onResolveAiArtistConfirm = { viewModel.resolveAiArtistConfirmation(it) },
            onDismissAiArtist = { viewModel.dismissAiArtistPanel() },
            onRollbackAiTask = { viewModel.rollbackCurrentAiDirectorTask() },
            availableLayers = project?.layers?.map {
                com.example.ai.artist.ArtistLayerChoice(
                    id = it.id,
                    name = it.name,
                    isLocked = it.isLocked,
                    isVisible = it.isVisible,
                )
            }.orEmpty(),
            onAcceptAiStage = { viewModel.acceptArtistStageAndContinue(it) },
            onSkipAiStage = { viewModel.skipArtistStageAndContinue(it) },
            onReassignAiStageLayer = { stageId, existingId, newName ->
                viewModel.reassignArtistStageLayer(stageId, existingId, newName)
            },
            onDismiss = { viewModel.minimizeAiChat() },
        )
    }
    if (state.showAiProviderSettings) {
        AiProviderSettingsDialog(
            registry = state.aiProviderRegistry,
            permissions = state.aiPermissions,
            onSetAutoApproveDestructive = { viewModel.setAiAutoApproveDestructiveActions(it) },
            selectedImageModel = state.selectedAiImageModel,
            connectionResult = state.aiProviderTestResult,
            isTestingConnection = state.aiProviderTesting,
            isFetchingModels = state.aiProviderFetchingModels,
            fetchModelsMessage = state.aiProviderFetchMessage,
            onSelectActive = viewModel::selectActiveAiProviderModel,
            onSelectImageModel = viewModel::setAiImageModel,
            onAssignRole = viewModel::setAiModelRoleAssignment,
            onSetImageGenMode = viewModel::setAiImageGenMode,
            onSaveProvider = viewModel::saveAiProviderConfig,
            onClearApiKey = viewModel::clearAiProviderApiKey,
            onResetBuiltIn = viewModel::resetBuiltInAiProvider,
            onDeleteCustomProvider = viewModel::deleteCustomAiProvider,
            onTestConnection = viewModel::testAiProviderConnection,
            onFetchModels = viewModel::fetchAiProviderModels,
            onClearTransientStatus = viewModel::clearAiProviderTransientStatus,
            onDismiss = { viewModel.setShowAiProviderSettings(false) },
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
                trackerTags = project.trackerTags,
                savedPalette = state.savedPalette,
                onSaveToPalette = viewModel::saveColorToPalette,
                onRemoveFromPalette = viewModel::removeColorFromPalette,
                onAssignElementTag = { id, tid -> viewModel.assignFrameElementTag(fcLayerIdx, fcFrameIdx, id, tid) },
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
                savedPalette = state.savedPalette,
                onSaveToPalette = viewModel::saveColorToPalette,
                onRemoveFromPalette = viewModel::removeColorFromPalette,
                virtualControllerManager = vdcManager,
                virtualControllerStore = vdcStore,
                onDismiss = { showCreativeFxDialog = false },
            )
        }
    }

    if (showAnimationLabDialog && project != null) {
        com.example.ui.components.StudioAnimationLabHost(
            viewModel = viewModel,
            project = project,
            currentFrameIndex = state.currentFrameIndex,
            activeLayerIndex = state.activeLayerIndex,
            selectedElementId = state.selectedElementId ?: state.selectedElementIds.firstOrNull(),
            initialTab = animationLabInitialTab,
            onDismiss = { showAnimationLabDialog = false },
        )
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
                    "stg_anim_lab" -> {
                        animationLabInitialTab = com.example.ui.components.StudioRoadmapTab.RIG
                        showAnimationLabDialog = true
                    }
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
                    "smart_studio" -> viewModel.setShowSmartStudioSheet(true)
                    "top_grid" -> viewModel.toggleGrid()
                    "spatial_grid" -> viewModel.setShowSpatialGridSheet(true)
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
        // Live floating AI Artist HUD pinned at top of canvas so users can watch strokes arrive in real time
        if (state.aiArtistState.isActive && !state.showAiStudioDialog && !state.aiChatMinimized) {
            androidx.compose.ui.window.Popup(
                alignment = Alignment.TopCenter,
                properties = androidx.compose.ui.window.PopupProperties(
                    focusable = false,
                    dismissOnBackPress = false,
                    dismissOnClickOutside = false,
                ),
            ) {
                AiArtistFloatingHud(
                    state = state.aiArtistState,
                    onPauseToggle = { viewModel.pauseResumeAiArtist() },
                    onStop = {
                        if (state.aiArtistState.isRunning) viewModel.stopAiArtist()
                        else viewModel.minimizeAiChat()
                    },
                    onOpenPanel = { viewModel.setShowAiStudioDialog(true) },
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(top = 56.dp, start = 12.dp, end = 12.dp),
                )
            }
        } else if ((state.aiChatMinimized || state.aiIsThinking || state.aiArtistState.isRunning) && !state.showAiStudioDialog) {
            androidx.compose.ui.window.Popup(
                alignment = Alignment.TopCenter,
                properties = androidx.compose.ui.window.PopupProperties(
                    focusable = false,
                    dismissOnBackPress = false,
                    dismissOnClickOutside = false,
                ),
            ) {
                val activeArtistTask = state.aiArtistState.task
                val pillStatus = when {
                    activeArtistTask != null && state.aiArtistState.isRunning -> "Director ${activeArtistTask.progressPercent}% · ${activeArtistTask.lastOperation}"
                    activeArtistTask != null && !activeArtistTask.isCompleted -> "Director ${activeArtistTask.progressPercent}% · Paused"
                    else -> state.aiThinkingLabel
                }
                AiChatMinimizedPill(
                    isRunning = state.aiIsThinking || state.aiArtistState.isRunning,
                    statusText = pillStatus,
                    modelLabel = if (state.aiProviderRegistry.activeProvider.protocol == com.example.ai.AiProviderProtocol.FIREBASE_GEMINI) {
                        state.selectedAiModel.shortName
                    } else {
                        "${state.aiProviderRegistry.activeProvider.name} · ${state.aiProviderRegistry.activeModel.displayName.take(16)}"
                    },
                    onRestore = { viewModel.restoreAiChatFromMinimized() },
                    onStop = { viewModel.stopAiChatTurn() },
                    onDismiss = { viewModel.dismissMinimizedAiChat() },
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(top = 56.dp, start = 12.dp, end = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun EditorSpatialAndRigDialogs(
    state: com.example.viewmodel.EditorUiState,
    project: ProjectData?,
    viewModel: EditorViewModel,
) {
    if (state.showParticleDialog && project != null) {
        ParticleFxDialog(
            frameCount = project.frameCount,
            fps = project.fps,
            onBake = viewModel::bakeParticleFxLayer,
            savedPalette = state.savedPalette,
            onSaveToPalette = viewModel::saveColorToPalette,
            onRemoveFromPalette = viewModel::removeColorFromPalette,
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
    if (state.showSpatialGridSheet) {
        com.example.ui.components.SpatialGridOverlaySheet(
            config = state.spatialGridOverlay,
            onUpdate = viewModel::updateSpatialGridOverlay,
            onDismiss = { viewModel.setShowSpatialGridSheet(false) },
        )
    }
    if (state.showSmartStudioSheet && project != null) {
        com.example.ui.components.SmartStudioSheet(
            layers = project.layers,
            activeLayerIndex = state.activeLayerIndex,
            frameCount = project.frameCount,
            onInsertBlueprint = { preset, hex, rel, relTo, depth, snap, avoid, scale ->
                viewModel.insertSmartBlueprint(
                    preset = preset,
                    primaryHex = hex,
                    placeRelation = rel,
                    relativeTo = relTo,
                    depthPlane = depth,
                    snapToSurface = snap,
                    avoidOverlap = avoid,
                    scale = scale,
                )
            },
            onAnimateLayer = { layerId, preset, intensity, cycles, allFrames ->
                viewModel.applySmartMotionToLayer(
                    layerId = layerId,
                    preset = preset,
                    intensity = intensity,
                    cycles = cycles,
                    allFrames = allFrames,
                )
            },
            onApplyLighting = { preset, intensity, angleDeg ->
                viewModel.applyUnifiedSceneLighting(preset, intensity, angleDeg)
            },
            onClearLighting = { viewModel.clearUnifiedSceneLighting() },
            onDismiss = { viewModel.setShowSmartStudioSheet(false) },
        )
    }
    if (state.showBeatSyncDialog && project != null) {
        BeatSyncDialog(
            frameCount = project.frameCount,
            fps = project.fps,
            onStampBeats = viewModel::stampBeatMarkers,
            onDismiss = { viewModel.setShowBeatSyncDialog(false) },
        )
    }
}
