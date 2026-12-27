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
internal fun BottomToolStrip(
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
internal fun TweenGeneratorDialog(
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
