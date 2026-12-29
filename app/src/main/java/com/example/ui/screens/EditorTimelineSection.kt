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
import androidx.compose.runtime.derivedStateOf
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
internal fun PlaybackTransportBar(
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
internal fun EditorTimelineDock(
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
    onOpenTagTarget: (QuickTagTarget) -> Unit = {},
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
                onOpenTagTarget = onOpenTagTarget,
            )
        }
    }
}

@Composable
internal fun MultiLayerTimeline(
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
    onOpenTagTarget: (QuickTagTarget) -> Unit = {},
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

            var highlightedTagId by remember { mutableStateOf<String?>(null) }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(vertical = 3.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                if (project.trackerTags.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val allActive = highlightedTagId == null
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (allActive) BrandPinkContainer else StudioSurfaceHigh,
                            border = BorderStroke(0.8.dp, if (allActive) BrandPink else StudioOutlineSubtle),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { highlightedTagId = null }
                                .testTag("timeline_tag_filter_all"),
                        ) {
                            Text(
                                text = "All",
                                fontSize = 8.5.sp,
                                fontWeight = if (allActive) FontWeight.Bold else FontWeight.Medium,
                                color = if (allActive) BrandPinkSoft else TextSecondary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                        project.trackerTags.forEach { tag ->
                            val col = Color(tag.badgeColorArgb)
                            val active = highlightedTagId == tag.id
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (active) col.copy(alpha = 0.28f) else StudioSurfaceHigh,
                                border = BorderStroke(0.8.dp, if (active) col else StudioOutlineSubtle),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { highlightedTagId = if (active) null else tag.id }
                                    .testTag("timeline_tag_filter_${tag.id}"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(col),
                                    )
                                    Text(
                                        text = tag.name,
                                        fontSize = 8.5.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) TextPrimary else TextSecondary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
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
                            val layerTagMatch = highlightedTagId == null || layer.trackerTagId == highlightedTagId
                            val layerTagColor = layer.trackerTagId?.let { tid -> project.trackerTags.firstOrNull { it.id == tid }?.badgeColorArgb }?.let { Color(it) }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = when {
                                    isDraggingThisLayer -> BrandPinkContainer
                                    isHoverRow -> OnionPrevBlue.copy(alpha = 0.25f)
                                    isViewingThisLayer -> SnapGuideColor.copy(alpha = 0.20f)
                                    highlightedTagId != null && layer.trackerTagId == highlightedTagId -> (layerTagColor ?: BrandPink).copy(alpha = 0.24f)
                                    isActiveLayer -> BrandPinkContainer
                                    else -> StudioSurfaceHigh
                                },
                                border = BorderStroke(
                                    width = if (isDraggingThisLayer || isActiveLayer || isHoverRow || isViewingThisLayer || (highlightedTagId != null && layer.trackerTagId == highlightedTagId)) 1.25.dp else 0.5.dp,
                                    color = when {
                                        isDraggingThisLayer -> SnapGuideColor
                                        isHoverRow -> OnionPrevBlue
                                        isViewingThisLayer -> SnapGuideColor
                                        highlightedTagId != null && layer.trackerTagId == highlightedTagId -> layerTagColor ?: BrandPink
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
                                        alpha = when {
                                            isDraggingThisLayer -> 0.94f
                                            !layerTagMatch -> 0.35f
                                            else -> 1f
                                        }
                                        if (isDraggingThisLayer) {
                                            scaleX = 1.04f
                                            scaleY = 1.04f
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
                                        assignedTag = layer.trackerTagId?.let { tid -> project.trackerTags.firstOrNull { it.id == tid } },
                                        onOpenTagPicker = { onOpenTagTarget(QuickTagTarget.Layer(layerIdx)) },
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
                                val visibleFrameRange by remember(project.frameCount, currentFrameIndex, spansPx) {
                                    derivedStateOf {
                                        val count = project.frameCount
                                        if (count <= 0) return@derivedStateOf IntRange.EMPTY
                                        if (viewportWidthPx <= 0 || spansPx.size < count) {
                                            val lo = (currentFrameIndex - 5).coerceAtLeast(0)
                                            val hi = (currentFrameIndex + 5).coerceAtMost(count - 1)
                                            return@derivedStateOf lo..hi
                                        }
                                        val bufferPx = 240f
                                        val minX = hScroll.value.toFloat() - bufferPx
                                        val maxX = hScroll.value.toFloat() + viewportWidthPx.toFloat() + bufferPx
                                        var first = 0
                                        while (first < count && spansPx[first].second < minX) first++
                                        var last = first
                                        while (last < count && spansPx[last].first <= maxX) last++
                                        val startIdx = first.coerceIn(0, count - 1)
                                        val endIdx = (last - 1).coerceIn(startIdx, count - 1)
                                        startIdx..endIdx
                                    }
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
                                        val isInVisibleWindow = fIdx in visibleFrameRange
                                        Box(
                                            modifier = Modifier
                                                .width(cellWidth)
                                                .fillMaxHeight()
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
                                                .pointerInput(layerIdx, fIdx, rowIdx, layersTopDown.size, project.frameCount) {
                                                    detectDragGesturesAfterLongPress(
                                                        onDragStart = { startOffset ->
                                                            draggingRef = cellRef
                                                            val cellX = latestSpansPx.getOrNull(fIdx)?.first ?: 0f
                                                            val cellY = rowIdx * rowStepPx
                                                            dragPointerInRoot = gridOriginInRoot + Offset(cellX, cellY) + startOffset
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
                                            if (isInVisibleWindow) {
                                                FrameThumbnailCanvas(project, layerIdx, fIdx, revision, Modifier.fillMaxSize())
                                            } else {
                                                Box(Modifier.fillMaxSize().background(Color(project.backgroundColorArgb)))
                                            }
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
                        assignedTag = project.referenceImageTagId?.let { tid -> project.trackerTags.firstOrNull { it.id == tid } },
                        onOpenTagPicker = { onOpenTagTarget(QuickTagTarget.Reference) },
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
                        val audTag = audio.trackerTagId?.let { tid -> project.trackerTags.firstOrNull { it.id == tid } }
                        val audTagTint = audTag?.let { Color(it.badgeColorArgb) } ?: TextSecondary
                        Spacer(Modifier.width(3.dp))
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(22.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (audTag != null) audTagTint.copy(alpha = 0.24f) else StudioSurfaceHigh)
                                .clickable { onOpenTagTarget(QuickTagTarget.Audio) }
                                .testTag("audio_track_tag_btn"),
                        ) {
                            Icon(
                                Icons.Rounded.Label,
                                contentDescription = audTag?.let { "Audio tag: ${it.name}" } ?: "Tag audio track",
                                tint = audTagTint,
                                modifier = Modifier.size(12.dp),
                            )
                        }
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
                        assignedTag = project.voiceoverTrack?.trackerTagId?.let { tid -> project.trackerTags.firstOrNull { it.id == tid } },
                        onOpenTagPicker = { onOpenTagTarget(QuickTagTarget.Voiceover) },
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
                                trackerTags = project.trackerTags,
                                highlightedTagId = highlightedTagId,
                                onTagSfxClip = { clip -> onOpenTagTarget(QuickTagTarget.Sfx(clip.id)) },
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

