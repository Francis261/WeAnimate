package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.StayCurrentLandscape
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.model.DrawingTool
import com.example.ui.theme.BrandPink
import com.example.ui.theme.BrandPinkSoft
import com.example.ui.theme.MonoFontFamily
import androidx.compose.foundation.border
import androidx.compose.ui.res.vectorResource
import com.example.R
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Valid dock edges for the draggable Quick Tools bar.
 * - [TOP] & [BOTTOM]: rendered horizontally.
 * - [LEFT] & [RIGHT]: rendered vertically.
 */
enum class QuickToolDockEdge(val label: String) {
    TOP("Top"),
    LEFT("Left"),
    RIGHT("Right"),
    BOTTOM("Bottom");

    val isHorizontal: Boolean
        get() = this == TOP || this == BOTTOM

    companion object {
        fun fromStored(raw: String?): QuickToolDockEdge {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LEFT
        }
    }
}

private const val PREFS_STUDIO_UI = "weanimate_studio_ui_prefs"
private const val KEY_QUICK_TOOL_DOCK_EDGE = "quick_tool_dock_edge"

fun loadQuickToolDockEdge(context: Context): QuickToolDockEdge {
    val prefs = context.getSharedPreferences(PREFS_STUDIO_UI, Context.MODE_PRIVATE)
    return QuickToolDockEdge.fromStored(prefs.getString(KEY_QUICK_TOOL_DOCK_EDGE, QuickToolDockEdge.LEFT.name))
}

fun saveQuickToolDockEdge(context: Context, edge: QuickToolDockEdge) {
    val prefs = context.getSharedPreferences(PREFS_STUDIO_UI, Context.MODE_PRIVATE)
    prefs.edit().putString(KEY_QUICK_TOOL_DOCK_EDGE, edge.name).apply()
}

/**
 * Pure nearest-edge resolver used when dropping the dragged Quick Tools bar.
 * Inputs are normalized coordinates inside the stage container (0f..1f).
 */
fun resolveDockEdgeFromDrag(xFrac: Float, yFrac: Float): QuickToolDockEdge {
    val x = xFrac.coerceIn(0f, 1f)
    val y = yFrac.coerceIn(0f, 1f)
    val dTop = y
    val dBottom = 1f - y
    val dLeft = x
    val dRight = 1f - x
    val minDist = minOf(dTop, dBottom, dLeft, dRight)
    return when (minDist) {
        dTop -> QuickToolDockEdge.TOP
        dBottom -> QuickToolDockEdge.BOTTOM
        dRight -> QuickToolDockEdge.RIGHT
        else -> QuickToolDockEdge.LEFT
    }
}

fun QuickToolDockEdge.anchorNormalized(): Offset = when (this) {
    QuickToolDockEdge.TOP -> Offset(0.5f, 0.08f)
    QuickToolDockEdge.LEFT -> Offset(0.08f, 0.5f)
    QuickToolDockEdge.RIGHT -> Offset(0.92f, 0.5f)
    QuickToolDockEdge.BOTTOM -> Offset(0.5f, 0.92f)
}

fun findActivity(context: Context): Activity? {
    var ctx: Context? = context
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/**
 * Draggable & 4-edge dockable Quick Tools bar.
 * Replaces Circle & Square/Cube quick shapes with:
 * - Drawing Controller icon
 * - Full Screen toggle button
 *
 * Users can drag the grip handle toward TOP, LEFT, RIGHT, or BOTTOM to snap
 * into horizontal or vertical orientation, or tap the grip handle to pick an edge.
 */
@Composable
fun DraggableQuickToolRail(
    dockEdge: QuickToolDockEdge,
    stageWidthPx: Float,
    stageHeightPx: Float,
    activeTool: DrawingTool,
    drawingControllerActive: Boolean,
    isFullscreen: Boolean,
    panModeEnabled: Boolean = false,
    rulerActive: Boolean = false,
    blurActive: Boolean = false,
    highlightedToolId: String? = null,
    onSelectTool: (DrawingTool) -> Unit,
    onToggleRuler: () -> Unit = {},
    onSelectBlur: () -> Unit = {},
    onOpenDrawingController: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onTogglePanMode: () -> Unit = {},
    onClearFrame: () -> Unit,
    onDragHoverEdgeChanged: (QuickToolDockEdge?) -> Unit,
    onDockEdgeChange: (QuickToolDockEdge) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var isDragging by remember { mutableStateOf(false) }
    var dockMenuExpanded by remember { mutableStateOf(false) }

    val latestStageW by rememberUpdatedState(stageWidthPx.coerceAtLeast(1f))
    val latestStageH by rememberUpdatedState(stageHeightPx.coerceAtLeast(1f))
    val latestHoverCb by rememberUpdatedState(onDragHoverEdgeChanged)
    val latestEdgeCb by rememberUpdatedState(onDockEdgeChange)

    val horizontal = dockEdge.isHorizontal
    var hoveredEdge by remember { mutableStateOf<QuickToolDockEdge?>(null) }

    val gripModifier = Modifier
        .pointerInput(dockEdge) {
            detectDragGestures(
                onDragStart = {
                    isDragging = true
                    dragOffset = Offset.Zero
                    hoveredEdge = dockEdge
                    latestHoverCb(dockEdge)
                },
                onDragEnd = {
                    val target = hoveredEdge ?: dockEdge
                    isDragging = false
                    dragOffset = Offset.Zero
                    hoveredEdge = null
                    latestHoverCb(null)
                    if (target != dockEdge) {
                        latestEdgeCb(target)
                    }
                },
                onDragCancel = {
                    isDragging = false
                    dragOffset = Offset.Zero
                    hoveredEdge = null
                    latestHoverCb(null)
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    dragOffset += dragAmount
                    val anchor = dockEdge.anchorNormalized()
                    val xFrac = anchor.x + (dragOffset.x / latestStageW)
                    val yFrac = anchor.y + (dragOffset.y / latestStageH)
                    val nextEdge = resolveDockEdgeFromDrag(xFrac, yFrac)
                    if (nextEdge != hoveredEdge) {
                        hoveredEdge = nextEdge
                        latestHoverCb(nextEdge)
                    }
                },
            )
        }

    val toolItems: @Composable () -> Unit = {
        QuickRailIconButton(
            icon = Icons.Rounded.Edit,
            contentDesc = "Draw",
            active = activeTool == DrawingTool.DRAW,
            highlighted = highlightedToolId == "draw_brush",
            onClick = { onSelectTool(DrawingTool.DRAW) },
            testTag = "rail_draw",
        )
        QuickRailIconButton(
            icon = Icons.Rounded.NearMe,
            contentDesc = "Select",
            active = activeTool == DrawingTool.SELECT,
            highlighted = highlightedToolId == "sel_stroke",
            onClick = { onSelectTool(DrawingTool.SELECT) },
            testTag = "rail_select",
        )
        QuickRailIconButton(
            icon = Icons.Rounded.Gamepad,
            contentDesc = "Drawing Controller",
            active = drawingControllerActive,
            activeColor = BrandPink,
            highlighted = highlightedToolId == "rail_drawing_controller",
            onClick = onOpenDrawingController,
            testTag = "rail_drawing_controller",
        )
        QuickRailIconButton(
            icon = if (isFullscreen) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
            contentDesc = if (isFullscreen) "Exit Full Screen" else "Full Screen",
            active = isFullscreen,
            activeColor = BrandPink,
            highlighted = highlightedToolId == "rail_fullscreen",
            onClick = onToggleFullscreen,
            testTag = "rail_fullscreen",
        )
        QuickRailIconButton(
            icon = Icons.Rounded.PanTool,
            contentDesc = if (panModeEnabled) "Exit Pan Mode" else "Pan Canvas",
            active = panModeEnabled,
            activeColor = Color(0xFF00E5A3),
            highlighted = highlightedToolId == "rail_pan",
            onClick = onTogglePanMode,
            testTag = "rail_pan",
        )
        QuickRailIconButton(
            icon = Icons.Rounded.Colorize,
            contentDesc = "Eyedropper",
            active = activeTool == DrawingTool.EYEDROPPER,
            highlighted = highlightedToolId == "col_pick",
            onClick = { onSelectTool(DrawingTool.EYEDROPPER) },
            testTag = "rail_eyedropper",
        )
        QuickRailIconButton(
            icon = Icons.Rounded.Straighten,
            contentDesc = "Ruler",
            active = rulerActive,
            activeColor = OnionPrevBlue,
            highlighted = highlightedToolId == "draw_ruler",
            onClick = onToggleRuler,
            testTag = "rail_ruler",
        )
        QuickRailIconButton(
            icon = Icons.Rounded.BlurOn,
            contentDesc = "Blur",
            active = blurActive,
            activeColor = BrandPink,
            highlighted = highlightedToolId == "draw_blur",
            onClick = onSelectBlur,
            testTag = "rail_blur",
        )
        QuickRailIconButton(
            icon = Icons.Outlined.Delete,
            contentDesc = "Clear Frame",
            active = false,
            onClick = onClearFrame,
            testTag = "rail_clear_frame",
        )
    }

    val gripContent: @Composable () -> Unit = {
        Box {
            Box(
                modifier = Modifier
                    .size(if (horizontal) 36.dp else 48.dp, if (horizontal) 48.dp else 32.dp)
                    .then(gripModifier)
                    .clickable { dockMenuExpanded = true }
                    .testTag("rail_drag_handle"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (horizontal) Icons.Rounded.DragIndicator else Icons.Rounded.DragHandle,
                    contentDescription = "Drag or tap to reposition quick tools",
                    tint = if (isDragging) BrandPink else TextSecondary.copy(alpha = 0.75f),
                    modifier = Modifier.size(18.dp),
                )
            }
            DropdownMenu(
                expanded = dockMenuExpanded,
                onDismissRequest = { dockMenuExpanded = false },
                containerColor = StudioSurfaceHigh,
            ) {
                QuickToolDockEdge.entries.forEach { edge ->
                    val orientHint = if (edge.isHorizontal) "Horizontal" else "Vertical"
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "Dock ${edge.label} ($orientHint)",
                                color = if (edge == dockEdge) BrandPink else TextPrimary,
                                fontWeight = if (edge == dockEdge) FontWeight.Bold else FontWeight.Normal,
                            )
                        },
                        onClick = {
                            dockMenuExpanded = false
                            if (edge != dockEdge) onDockEdgeChange(edge)
                        },
                    )
                }
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = StudioSurface.copy(alpha = if (isDragging) 0.92f else 1f),
        border = BorderStroke(
            width = if (isDragging) 1.5.dp else 1.dp,
            color = if (isDragging) BrandPink else StudioOutlineSubtle,
        ),
        shadowElevation = if (isDragging) 10.dp else 0.dp,
        modifier = modifier
            .zIndex(if (isDragging) 20f else 1f)
            .graphicsLayer {
                translationX = dragOffset.x
                translationY = dragOffset.y
            }
            .testTag("quick_tools_rail_${dockEdge.name.lowercase()}"),
    ) {
        if (horizontal) {
            Row(
                modifier = Modifier
                    .height(48.dp)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                gripContent()
                VerticalDivider(
                    color = StudioOutlineSubtle,
                    modifier = Modifier
                        .height(22.dp)
                        .padding(horizontal = 2.dp),
                )
                toolItems()
            }
        } else {
            Column(
                modifier = Modifier
                    .width(48.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                gripContent()
                HorizontalDivider(
                    color = StudioOutlineSubtle,
                    modifier = Modifier
                        .width(24.dp)
                        .padding(vertical = 2.dp),
                )
                toolItems()
            }
        }
    }
}

@Composable
private fun QuickRailIconButton(
    icon: ImageVector,
    contentDesc: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String,
    activeColor: Color = BrandPink,
    highlighted: Boolean = false,
) {
    IconButton(onClick = onClick, modifier = Modifier.testTag(testTag)) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (active) activeColor else if (highlighted) OnionPrevBlue.copy(alpha = 0.18f) else Color.Transparent)
                .border(
                    width = if (highlighted) 2.dp else 0.dp,
                    color = if (highlighted) OnionPrevBlue else Color.Transparent,
                    shape = RoundedCornerShape(10.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                tint = if (active) Color.White else if (highlighted) OnionPrevBlue else TextSecondary,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

/**
 * Translucent glowing edge guide displayed while dragging the Quick Tools bar.
 */
@Composable
fun DockSnapPreviewOverlay(
    hoveredEdge: QuickToolDockEdge?,
    modifier: Modifier = Modifier,
) {
    if (hoveredEdge == null) return
    Box(modifier = modifier.fillMaxSize().zIndex(15f)) {
        val barMod = when (hoveredEdge) {
            QuickToolDockEdge.TOP -> Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .height(8.dp)
            QuickToolDockEdge.BOTTOM -> Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .height(8.dp)
            QuickToolDockEdge.LEFT -> Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .padding(horizontal = 4.dp, vertical = 12.dp)
                .width(8.dp)
            QuickToolDockEdge.RIGHT -> Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .padding(horizontal = 4.dp, vertical = 12.dp)
                .width(8.dp)
        }
        Box(
            modifier = barMod
                .clip(RoundedCornerShape(4.dp))
                .background(BrandPink.copy(alpha = 0.72f)),
        )
    }
}

/**
 * Adaptive Full Screen Canvas HUD + Drawing Tools / Sub-Tools Sheet.
 * - Portrait: floating tools trigger pill at top-right; tools open as a scrollable bottom sheet.
 * - Horizontal / Landscape: sleek left mini-rail for rapid thumb actions + right-docked
 *   scrollable side tools panel so the wide canvas remains fully visible.
 * - Sheet includes a Close button and a Horizontal/Portrait orientation toggle button.
 */
@Composable
fun FullscreenCanvasHudAndSheet(
    showToolsSheet: Boolean,
    isLandscapeRequested: Boolean,
    activeTool: DrawingTool,
    activeLayerName: String,
    fps: Int,
    canUndo: Boolean,
    canRedo: Boolean,
    onionEnabled: Boolean,
    gridEnabled: Boolean,
    flipHorizontal: Boolean,
    drawingControllerActive: Boolean,
    rulerActive: Boolean = false,
    blurActive: Boolean = false,
    onToggleToolsSheet: () -> Unit,
    onCloseToolsSheet: () -> Unit,
    onToggleOrientation: () -> Unit,
    onExitFullscreen: () -> Unit,
    onSelectTool: (DrawingTool) -> Unit,
    onToggleRuler: () -> Unit = {},
    onSelectBlur: () -> Unit = {},
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleOnion: () -> Unit,
    onToggleGrid: () -> Unit,
    onToggleFlipH: () -> Unit,
    onResetZoom: () -> Unit,
    onOpenDrawingController: () -> Unit,
    onClearFrame: () -> Unit,
    subToolsContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        val isHorizontal = maxWidth > maxHeight || isLandscapeRequested

        // Horizontal quick mini-strip on far-left edge when in landscape fullscreen
        if (isHorizontal && !showToolsSheet) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xCC13131A),
                border = BorderStroke(1.dp, StudioOutline),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 8.dp)
                    .testTag("fullscreen_landscape_mini_rail"),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(vertical = 2.dp),
                ) {
                    IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.testTag("fs_mini_undo")) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = "Undo",
                            tint = if (canUndo) Color.White else TextSecondary.copy(alpha = 0.35f),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.testTag("fs_mini_redo")) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Redo,
                            contentDescription = "Redo",
                            tint = if (canRedo) Color.White else TextSecondary.copy(alpha = 0.35f),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(onClick = onOpenDrawingController, modifier = Modifier.testTag("fs_mini_controller")) {
                        Icon(
                            Icons.Rounded.Gamepad,
                            contentDescription = "Drawing Controller",
                            tint = if (drawingControllerActive) BrandPink else Color.White,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(onClick = onResetZoom, modifier = Modifier.testTag("fs_mini_fit")) {
                        Icon(
                            Icons.Rounded.FitScreen,
                            contentDescription = "Fit Canvas",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }

        // Floating Tools & Exit pill when tools sheet is closed
        AnimatedVisibility(
            visible = !showToolsSheet,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 8.dp, end = 8.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xCC13131A),
                border = BorderStroke(1.dp, StudioOutline),
                shadowElevation = 6.dp,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    IconButton(
                        onClick = onToggleToolsSheet,
                        modifier = Modifier.testTag("fullscreen_tools_toggle_btn"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(BrandPink),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Tune,
                                contentDescription = "Open Drawing Tools",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onExitFullscreen,
                        modifier = Modifier.testTag("fullscreen_exit_btn"),
                    ) {
                        Icon(
                            Icons.Rounded.CloseFullscreen,
                            contentDescription = "Exit Full Screen",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        // Adaptive Drawing Tools & Sub-Tools Sheet
        if (isHorizontal) {
            AnimatedVisibility(
                visible = showToolsSheet,
                enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
                exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(minOf(maxWidth * 0.42f, 320.dp).coerceAtLeast(256.dp))
                    .padding(top = 6.dp, bottom = 6.dp, end = 6.dp),
            ) {
                FullscreenToolsSheetContent(
                    isHorizontal = true,
                    isLandscapeRequested = isLandscapeRequested,
                    activeTool = activeTool,
                    activeLayerName = activeLayerName,
                    fps = fps,
                    canUndo = canUndo,
                    canRedo = canRedo,
                    onionEnabled = onionEnabled,
                    gridEnabled = gridEnabled,
                    flipHorizontal = flipHorizontal,
                    drawingControllerActive = drawingControllerActive,
                    rulerActive = rulerActive,
                    blurActive = blurActive,
                    onClose = onCloseToolsSheet,
                    onToggleOrientation = onToggleOrientation,
                    onExitFullscreen = onExitFullscreen,
                    onSelectTool = onSelectTool,
                    onToggleRuler = onToggleRuler,
                    onSelectBlur = onSelectBlur,
                    onUndo = onUndo,
                    onRedo = onRedo,
                    onToggleOnion = onToggleOnion,
                    onToggleGrid = onToggleGrid,
                    onToggleFlipH = onToggleFlipH,
                    onResetZoom = onResetZoom,
                    onOpenDrawingController = onOpenDrawingController,
                    onClearFrame = onClearFrame,
                    subToolsContent = subToolsContent,
                )
            }
        } else {
            AnimatedVisibility(
                visible = showToolsSheet,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .heightIn(max = maxHeight * 0.58f)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            ) {
                FullscreenToolsSheetContent(
                    isHorizontal = false,
                    isLandscapeRequested = isLandscapeRequested,
                    activeTool = activeTool,
                    activeLayerName = activeLayerName,
                    fps = fps,
                    canUndo = canUndo,
                    canRedo = canRedo,
                    onionEnabled = onionEnabled,
                    gridEnabled = gridEnabled,
                    flipHorizontal = flipHorizontal,
                    drawingControllerActive = drawingControllerActive,
                    rulerActive = rulerActive,
                    blurActive = blurActive,
                    onClose = onCloseToolsSheet,
                    onToggleOrientation = onToggleOrientation,
                    onExitFullscreen = onExitFullscreen,
                    onSelectTool = onSelectTool,
                    onToggleRuler = onToggleRuler,
                    onSelectBlur = onSelectBlur,
                    onUndo = onUndo,
                    onRedo = onRedo,
                    onToggleOnion = onToggleOnion,
                    onToggleGrid = onToggleGrid,
                    onToggleFlipH = onToggleFlipH,
                    onResetZoom = onResetZoom,
                    onOpenDrawingController = onOpenDrawingController,
                    onClearFrame = onClearFrame,
                    subToolsContent = subToolsContent,
                )
            }
        }
    }
}

@Composable
private fun FullscreenToolsSheetContent(
    isHorizontal: Boolean,
    isLandscapeRequested: Boolean,
    activeTool: DrawingTool,
    activeLayerName: String,
    fps: Int,
    canUndo: Boolean,
    canRedo: Boolean,
    onionEnabled: Boolean,
    gridEnabled: Boolean,
    flipHorizontal: Boolean,
    drawingControllerActive: Boolean,
    rulerActive: Boolean,
    blurActive: Boolean,
    onClose: () -> Unit,
    onToggleOrientation: () -> Unit,
    onExitFullscreen: () -> Unit,
    onSelectTool: (DrawingTool) -> Unit,
    onToggleRuler: () -> Unit,
    onSelectBlur: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleOnion: () -> Unit,
    onToggleGrid: () -> Unit,
    onToggleFlipH: () -> Unit,
    onResetZoom: () -> Unit,
    onOpenDrawingController: () -> Unit,
    onClearFrame: () -> Unit,
    subToolsContent: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = StudioSurface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, StudioOutline),
        shadowElevation = 12.dp,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isHorizontal) Modifier.fillMaxHeight() else Modifier)
            .testTag("fullscreen_tools_sheet"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Sheet Header with Rotate/Horizontal button + Close button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Drawing Tools",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "$activeLayerName · $fps fps",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        color = BrandPinkSoft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Horizontal / Portrait toggle button
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isLandscapeRequested) BrandPink.copy(alpha = 0.2f) else StudioSurfaceHigh,
                    border = BorderStroke(1.dp, if (isLandscapeRequested) BrandPink else StudioOutlineSubtle),
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onToggleOrientation() }
                        .testTag("fullscreen_rotate_orientation_btn"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = when {
                                isLandscapeRequested -> Icons.Rounded.StayCurrentPortrait
                                isHorizontal -> Icons.Rounded.ScreenRotation
                                else -> Icons.Rounded.StayCurrentLandscape
                            },
                            contentDescription = if (isLandscapeRequested) "Switch to Portrait" else "Switch to Horizontal Full Screen",
                            tint = if (isLandscapeRequested) BrandPink else TextPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (isLandscapeRequested) "Portrait" else "Horizontal",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isLandscapeRequested) BrandPink else TextPrimary,
                            maxLines = 1,
                        )
                    }
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("fullscreen_tools_close_btn"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close Drawing Tools",
                        tint = TextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            HorizontalDivider(color = StudioOutlineSubtle)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Quick Actions strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FsActionChip(Icons.AutoMirrored.Rounded.Undo, "Undo", false, enabled = canUndo, onClick = onUndo, tag = "fs_undo_btn")
                    FsActionChip(Icons.AutoMirrored.Rounded.Redo, "Redo", false, enabled = canRedo, onClick = onRedo, tag = "fs_redo_btn")
                    FsActionChip(Icons.Rounded.Gamepad, "Controller", drawingControllerActive, onClick = onOpenDrawingController, tag = "fs_controller_btn")
                    FsActionChip(Icons.Rounded.Straighten, "Ruler", rulerActive, activeTint = OnionPrevBlue, onClick = onToggleRuler, tag = "fs_ruler_btn")
                    FsActionChip(Icons.Rounded.BlurOn, "Blur", blurActive, activeTint = OnionPrevBlue, onClick = onSelectBlur, tag = "fs_blur_btn")
                    FsActionChip(ImageVector.vectorResource(R.drawable.ic_onion_skin), "Onion", onionEnabled, activeTint = OnionPrevBlue, onClick = onToggleOnion, tag = "fs_onion_btn")
                    FsActionChip(Icons.Rounded.GridOn, "Grid", gridEnabled, onClick = onToggleGrid, tag = "fs_grid_btn")
                    FsActionChip(Icons.Rounded.Flip, "Flip", flipHorizontal, onClick = onToggleFlipH, tag = "fs_flip_btn")
                    FsActionChip(Icons.Rounded.FitScreen, "Fit", false, onClick = onResetZoom, tag = "fs_fit_btn")
                    FsActionChip(Icons.Outlined.Delete, "Clear", false, onClick = onClearFrame, tag = "fs_clear_btn")
                    FsActionChip(Icons.Rounded.CloseFullscreen, "Exit FS", false, onClick = onExitFullscreen, tag = "fs_exit_btn")
                }

                // Primary Tools selector
                Text(
                    text = "TOOLS",
                    fontSize = 10.sp,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FsToolChip(Icons.Rounded.Edit, "Draw", activeTool == DrawingTool.DRAW) { onSelectTool(DrawingTool.DRAW) }
                    FsToolChip(Icons.Rounded.AutoFixNormal, "Eraser", activeTool == DrawingTool.ERASER) { onSelectTool(DrawingTool.ERASER) }
                    FsToolChip(Icons.Rounded.CropSquare, "Shapes", activeTool == DrawingTool.SHAPES) { onSelectTool(DrawingTool.SHAPES) }
                    FsToolChip(Icons.Rounded.FormatColorFill, "Fill", activeTool == DrawingTool.FILL) { onSelectTool(DrawingTool.FILL) }
                    FsToolChip(Icons.Rounded.Colorize, "Pick", activeTool == DrawingTool.EYEDROPPER) { onSelectTool(DrawingTool.EYEDROPPER) }
                    FsToolChip(Icons.Rounded.NearMe, "Select", activeTool == DrawingTool.SELECT) { onSelectTool(DrawingTool.SELECT) }
                    FsToolChip(Icons.Rounded.TextFields, "Text", activeTool == DrawingTool.TEXT) { onSelectTool(DrawingTool.TEXT) }
                    FsToolChip(Icons.Rounded.Straighten, "Guides", activeTool == DrawingTool.GUIDES) { onSelectTool(DrawingTool.GUIDES) }
                    FsToolChip(Icons.Rounded.Layers, "Layers", activeTool == DrawingTool.LAYERS) { onSelectTool(DrawingTool.LAYERS) }
                    FsToolChip(Icons.Rounded.Videocam, "Camera", activeTool == DrawingTool.CAMERA) { onSelectTool(DrawingTool.CAMERA) }
                }

                HorizontalDivider(color = StudioOutlineSubtle)

                // Active tool's real sub-tools (brushes, sliders, colors, symmetry, shapes, etc.)
                subToolsContent()
            }
        }
    }
}

@Composable
private fun FsActionChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean = true,
    activeTint: Color = BrandPink,
    onClick: () -> Unit,
    tag: String,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (active) activeTint.copy(alpha = 0.22f) else StudioSurfaceHigh,
        border = BorderStroke(1.dp, if (active) activeTint else StudioOutlineSubtle),
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled) { onClick() }
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = when {
                    !enabled -> TextSecondary.copy(alpha = 0.35f)
                    active -> activeTint
                    else -> TextPrimary
                },
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                fontSize = 11.sp,
                color = when {
                    !enabled -> TextSecondary.copy(alpha = 0.35f)
                    active -> activeTint
                    else -> TextPrimary
                },
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun FsToolChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (active) BrandPink else StudioSurfaceHigh,
        border = BorderStroke(1.dp, if (active) BrandPink else StudioOutlineSubtle),
        modifier = Modifier
            .heightIn(min = 42.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Color.White else TextSecondary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = if (active) Color.White else TextPrimary,
                maxLines = 1,
            )
        }
    }
}
