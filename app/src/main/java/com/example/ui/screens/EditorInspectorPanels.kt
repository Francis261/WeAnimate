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
import androidx.compose.material.icons.rounded.Computer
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
internal fun EditorTopBar(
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
    spatialGridEnabled: Boolean = false,
    onOpenSpatialGrid: (() -> Unit)? = null,
    onOpenSmartStudio: (() -> Unit)? = null,
    desktopConnectRunning: Boolean = false,
    desktopClientCount: Int = 0,
    onOpenDesktopConnect: (() -> Unit)? = null,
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
                if (onOpenDesktopConnect != null) {
                    IconButton(
                        onClick = onOpenDesktopConnect,
                        modifier = Modifier.testTag("editor_desktop_connect_button"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (desktopConnectRunning) Color(0xFF22C55E).copy(alpha = 0.16f)
                                    else Color.Transparent
                                )
                                .border(
                                    if (desktopConnectRunning) 1.dp else 0.dp,
                                    if (desktopConnectRunning) Color(0xFF22C55E).copy(alpha = 0.5f) else Color.Transparent,
                                    RoundedCornerShape(8.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Computer,
                                contentDescription = if (desktopClientCount > 0) "Desktop Connect ($desktopClientCount connected)" else "Desktop Connect",
                                tint = if (desktopConnectRunning) Color(0xFF22C55E) else TextSecondary,
                                modifier = Modifier.size(19.dp),
                            )
                        }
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
                        if (onOpenSmartStudio != null) {
                            DropdownMenuItem(
                                text = { Text("Smart Studio (Objects · Animate · Light)", color = BrandPink) },
                                leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = BrandPink) },
                                onClick = { onOpenSmartStudio(); moreExpanded = false },
                            )
                        }
                        if (onOpenSpatialGrid != null) {
                            DropdownMenuItem(
                                text = { Text(if (spatialGridEnabled) "AI Spatial Grid (On)" else "AI Spatial Grid", color = if (spatialGridEnabled) BrandPink else TextPrimary) },
                                leadingIcon = { Icon(Icons.Rounded.GridOn, contentDescription = null, tint = if (spatialGridEnabled) BrandPink else TextSecondary) },
                                onClick = { onOpenSpatialGrid(); moreExpanded = false },
                            )
                        }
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
                        if (onOpenDesktopConnect != null) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = when {
                                            desktopClientCount > 0 -> "Desktop Connect ($desktopClientCount live)"
                                            desktopConnectRunning -> "Desktop Connect (Hosting)"
                                            else -> "Desktop Connect"
                                        },
                                        color = if (desktopConnectRunning) Color(0xFF22C55E) else TextPrimary,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Computer,
                                        contentDescription = null,
                                        tint = if (desktopConnectRunning) Color(0xFF22C55E) else TextSecondary,
                                    )
                                },
                                onClick = { onOpenDesktopConnect(); moreExpanded = false },
                            )
                        }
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
internal fun InspectorPanel(
    state: EditorUiState,
    project: ProjectData,
    viewModel: EditorViewModel,
    onPickMedia: () -> Unit,
    onPickVideo: () -> Unit,
    onPickAudio: () -> Unit,
    onPickSfx: () -> Unit,
    onToggleRecordVoice: () -> Unit,
    onOpenFullFxStudio: () -> Unit = {},
    onTagSfx: ((String) -> Unit)? = null,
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
                        onTagSfx = onTagSfx,
                    )
                }
            }
        }
    }
}

@Composable
internal fun InspectorBodyContent(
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
    onTagSfx: ((String) -> Unit)? = null,
) {
    when (state.activeTool) {
        DrawingTool.DRAW, DrawingTool.ERASER -> BrushInspectorContent(state, project, viewModel, onOpenFullFxStudio = onOpenFullFxStudio)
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
        DrawingTool.ONION -> OnionSkinProInspectorContent(
            onion = project.onionSkin,
            onUpdateOnion = viewModel::updateOnionSkin,
            savedPalette = state.savedPalette,
            onSaveToPalette = viewModel::saveColorToPalette,
            onRemoveFromPalette = viewModel::removeColorFromPalette,
        )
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
                trackerTags = project.trackerTags,
                onTagSfx = onTagSfx,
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
internal fun BrushInspectorContent(
    state: EditorUiState,
    project: ProjectData,
    viewModel: EditorViewModel,
    onOpenFullFxStudio: () -> Unit = {},
) {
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
            onCreateTag = { name, color -> viewModel.createTrackerTag(name, color) },
            onDeleteTag = viewModel::deleteTrackerTag,
            onSelectElementsByTag = viewModel::selectElementsByTrackerTag,
            project = project,
            savedPalette = state.savedPalette,
            onSaveToPalette = viewModel::saveColorToPalette,
            onRemoveFromPalette = viewModel::removeColorFromPalette,
            onRenameTag = viewModel::renameTrackerTag,
            onUpdateTagColor = viewModel::updateTrackerTagColor,
            onAssignTagToUsage = viewModel::assignTagToUsage,
            onJumpToUsage = viewModel::jumpToTagUsage,
            onToggleSkipOnExport = viewModel::toggleTrackerTagSkipOnExport,
            onBulkRecolorByTag = viewModel::recolorAllByTrackerTag,
            onBulkSetHiddenByTag = viewModel::setHiddenAllByTrackerTag,
            onBulkSetMutedByTag = viewModel::setMutedAllByTrackerTag,
            onOpenFxForTag = { tid ->
                if (viewModel.prepareSelectionForTagFxStudio(tid)) {
                    onOpenFullFxStudio()
                }
            },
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
internal fun ShapesInspectorContent(state: EditorUiState, viewModel: EditorViewModel) {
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
            savedPalette = state.savedPalette,
            onSaveToPalette = viewModel::saveColorToPalette,
            onRemoveFromPalette = viewModel::removeColorFromPalette,
        )
    }
    PaletteSwatchRow(state.savedPalette, state.brushColorArgb, viewModel::setBrushColor) {
        viewModel.setShowColorPicker(true)
    }
}

@Composable
internal fun FillInspectorContent(state: EditorUiState, viewModel: EditorViewModel) {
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
            savedPalette = state.savedPalette,
            onSaveToPalette = viewModel::saveColorToPalette,
            onRemoveFromPalette = viewModel::removeColorFromPalette,
        )
    }
    PaletteSwatchRow(state.savedPalette, state.brushColorArgb, viewModel::setBrushColor) {
        viewModel.setShowColorPicker(true)
    }
}

@Composable
internal fun EyedropperInspectorContent(state: EditorUiState) {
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
internal fun TransformInspectorContent(state: EditorUiState, project: ProjectData, viewModel: EditorViewModel) {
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
internal fun OnionSkinInspectorContent(project: ProjectData, viewModel: EditorViewModel) {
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
internal fun LayersInspectorContent(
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
internal fun CameraInspectorContent(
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
internal fun AudioInspectorContent(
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
internal fun CompactPill(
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
internal fun StudioSlimSlider(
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
internal fun PaletteSwatchRow(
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

