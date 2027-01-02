package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Square
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.AiChatMessage
import com.example.data.model.DrawingTool
import com.example.data.model.FrameTag
import com.example.data.model.KeyframeEasing
import com.example.data.model.ProjectData
import com.example.data.model.SceneTransition
import com.example.data.model.ShapeKind
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import androidx.compose.ui.res.vectorResource
import com.example.R
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.StudioSurfaceHighest
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Wide-screen left tool dock: compact icon rail on Medium (foldable/small tablet),
 * labeled studio toolbar on Expanded/TV/Desktop.
 */
@Composable
fun WideLeftToolSidebar(
    formFactor: ScreenFormFactor,
    activeTool: DrawingTool,
    activeShape: ShapeKind,
    activeColorArgb: Long = 0xFFFF1F71L,
    onionEnabled: Boolean = false,
    guidesActive: Boolean = false,
    showRigOverlay: Boolean,
    showCrossSceneOnion: Boolean,
    rulerActive: Boolean = false,
    blurActive: Boolean = false,
    drawingControllerActive: Boolean = false,
    isFullscreen: Boolean = false,
    panModeEnabled: Boolean = false,
    dockedOnRight: Boolean = false,
    onSelectTool: (DrawingTool) -> Unit,
    onOpenColorPicker: () -> Unit = {},
    onOpenBrushes: () -> Unit = {},
    onOpenAssets: () -> Unit = {},
    onToggleRuler: () -> Unit = {},
    onSelectBlur: () -> Unit = {},
    onQuickShape: (ShapeKind) -> Unit,
    onToggleRig: () -> Unit,
    onToggleCrossSceneOnion: () -> Unit,
    onOpenDrawingController: () -> Unit = {},
    onToggleFullscreen: () -> Unit = {},
    onTogglePanMode: () -> Unit = {},
    onToggleDockSide: (() -> Unit)? = null,
    onOpenAiStudio: () -> Unit,
    onOpenExport: () -> Unit,
    onClearFrame: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val labeled = formFactor.showLabeledLeftRail
    val width = if (labeled) 154.dp else 56.dp

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioOutline),
        modifier = modifier
            .width(width)
            .fillMaxHeight(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (labeled) 8.dp else 4.dp, vertical = 8.dp),
            horizontalAlignment = if (labeled) Alignment.Start else Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (labeled) {
                Text(
                    text = "TOOLS",
                    color = TextSecondary,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }

            // Live Color Swatch shortcut
            Surface(
                onClick = onOpenColorPicker,
                shape = RoundedCornerShape(12.dp),
                color = StudioSurfaceHigh,
                border = BorderStroke(1.dp, StudioOutline),
                modifier = Modifier
                    .then(if (labeled) Modifier.fillMaxWidth() else Modifier.width(48.dp))
                    .heightIn(min = 48.dp)
                    .testTag("wide_open_color_picker"),
            ) {
                if (labeled) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(activeColorArgb))
                                .border(1.5.dp, Color.White, CircleShape),
                        )
                        Text(
                            text = "Color",
                            color = TextPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(activeColorArgb))
                                .border(1.5.dp, Color.White, CircleShape),
                        )
                    }
                }
            }

            WideRailToolItem(Icons.Rounded.Edit, "Draw", activeTool == DrawingTool.DRAW, labeled, "wide_tool_draw") { onSelectTool(DrawingTool.DRAW) }
            WideRailToolItem(Icons.Rounded.Brush, "Brushes", false, labeled, "wide_open_brushes", accent = BrandPink, onClick = onOpenBrushes)
            WideRailToolItem(Icons.Rounded.AutoFixNormal, "Eraser", activeTool == DrawingTool.ERASER, labeled, "wide_tool_eraser") { onSelectTool(DrawingTool.ERASER) }
            WideRailToolItem(Icons.Rounded.FormatColorFill, "Fill", activeTool == DrawingTool.FILL, labeled, "wide_tool_fill") { onSelectTool(DrawingTool.FILL) }
            WideRailToolItem(Icons.Rounded.NearMe, "Select / Nodes", activeTool == DrawingTool.SELECT, labeled, "wide_tool_select") { onSelectTool(DrawingTool.SELECT) }
            WideRailToolItem(Icons.Rounded.Colorize, "Eyedropper", activeTool == DrawingTool.EYEDROPPER, labeled, "wide_tool_pick") { onSelectTool(DrawingTool.EYEDROPPER) }
            WideRailToolItem(Icons.Rounded.Straighten, "Ruler", rulerActive, labeled, "wide_tool_ruler") { onToggleRuler() }
            WideRailToolItem(Icons.Rounded.BlurOn, "Blur", blurActive, labeled, "wide_tool_blur") { onSelectBlur() }
            WideRailToolItem(Icons.Rounded.CropSquare, "Shapes", activeTool == DrawingTool.SHAPES, labeled, "wide_tool_shapes") { onSelectTool(DrawingTool.SHAPES) }
            WideRailToolItem(Icons.Rounded.Title, "Text", activeTool == DrawingTool.TEXT, labeled, "wide_tool_text") { onSelectTool(DrawingTool.TEXT) }
            WideRailToolItem(Icons.Rounded.Widgets, "Assets", false, labeled, "wide_open_assets", accent = OnionPrevBlue, onClick = onOpenAssets)
            WideRailToolItem(Icons.Rounded.Videocam, "Camera", activeTool == DrawingTool.CAMERA, labeled, "wide_tool_camera") { onSelectTool(DrawingTool.CAMERA) }
            WideRailToolItem(Icons.Rounded.PhotoLibrary, "Media BG", activeTool == DrawingTool.MEDIA, labeled, "wide_tool_media") { onSelectTool(DrawingTool.MEDIA) }
            WideRailToolItem(
                icon = ImageVector.vectorResource(R.drawable.ic_onion_skin),
                label = "Onion Skin",
                active = activeTool == DrawingTool.ONION || onionEnabled,
                labeled = labeled,
                testTag = "wide_tool_onion",
                accent = OnionPrevBlue,
            ) { onSelectTool(DrawingTool.ONION) }
            WideRailToolItem(
                icon = Icons.Rounded.Timeline,
                label = "Guides",
                active = activeTool == DrawingTool.GUIDES || guidesActive,
                labeled = labeled,
                testTag = "wide_tool_guides",
                accent = OnionPrevBlue,
            ) { onSelectTool(DrawingTool.GUIDES) }

            HorizontalDivider(color = StudioOutline, modifier = Modifier.padding(vertical = 6.dp))

            if (labeled) {
                Text(
                    text = "SHAPES",
                    color = TextSecondary,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            WideRailToolItem(Icons.Outlined.Square, "Rect", activeTool == DrawingTool.SHAPES && activeShape == ShapeKind.RECT, labeled, "wide_shape_rect") { onQuickShape(ShapeKind.RECT) }
            WideRailToolItem(Icons.Outlined.Circle, "Oval", activeTool == DrawingTool.SHAPES && activeShape == ShapeKind.OVAL, labeled, "wide_shape_oval") { onQuickShape(ShapeKind.OVAL) }
            WideRailToolItem(Icons.Rounded.Straighten, "Line", activeTool == DrawingTool.SHAPES && activeShape == ShapeKind.LINE, labeled, "wide_shape_line") { onQuickShape(ShapeKind.LINE) }

            HorizontalDivider(color = StudioOutline, modifier = Modifier.padding(vertical = 6.dp))

            if (labeled) {
                Text(
                    text = "OVERLAYS",
                    color = TextSecondary,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            WideRailToolItem(
                icon = Icons.Rounded.AccountTree,
                label = "Rig Bones",
                active = showRigOverlay,
                labeled = labeled,
                testTag = "wide_toggle_rig",
                accent = OnionPrevBlue,
                onClick = onToggleRig,
            )
            WideRailToolItem(
                icon = ImageVector.vectorResource(R.drawable.ic_onion_skin),
                label = "Scene Ghost",
                active = showCrossSceneOnion,
                labeled = labeled,
                testTag = "wide_toggle_cross_onion",
                accent = OnionPrevBlue,
                onClick = onToggleCrossSceneOnion,
            )
            WideRailToolItem(
                icon = Icons.Rounded.Gamepad,
                label = "Controller",
                active = drawingControllerActive,
                labeled = labeled,
                testTag = "wide_open_drawing_controller",
                accent = BrandPink,
                onClick = onOpenDrawingController,
            )
            WideRailToolItem(
                icon = if (isFullscreen) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
                label = if (isFullscreen) "Exit Full" else "Full Screen",
                active = isFullscreen,
                labeled = labeled,
                testTag = "wide_toggle_fullscreen",
                accent = BrandPink,
                onClick = onToggleFullscreen,
            )
            WideRailToolItem(
                icon = Icons.Rounded.PanTool,
                label = if (panModeEnabled) "Pan On" else "Pan",
                active = panModeEnabled,
                labeled = labeled,
                testTag = "wide_toggle_pan",
                accent = Color(0xFF00E5A3),
                onClick = onTogglePanMode,
            )
            if (onToggleDockSide != null) {
                WideRailToolItem(
                    icon = Icons.Rounded.SwapHoriz,
                    label = if (dockedOnRight) "Move Left" else "Move Right",
                    active = false,
                    labeled = labeled,
                    testTag = "wide_toggle_dock_side",
                    accent = OnionPrevBlue,
                    onClick = onToggleDockSide,
                )
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = StudioOutline, modifier = Modifier.padding(vertical = 6.dp))

            WideRailToolItem(
                icon = Icons.Rounded.AutoAwesome,
                label = "AI Director",
                active = false,
                labeled = labeled,
                testTag = "wide_open_ai",
                accent = BrandPink,
                onClick = onOpenAiStudio,
            )
            WideRailToolItem(
                icon = Icons.Rounded.Upload,
                label = "Export",
                active = false,
                labeled = labeled,
                testTag = "wide_open_export",
                accent = Color(0xFF4ADE80),
                onClick = onOpenExport,
            )
            WideRailToolItem(
                icon = Icons.Outlined.Delete,
                label = "Clear Frame",
                active = false,
                labeled = labeled,
                testTag = "wide_clear_frame",
                accent = StudioError,
                onClick = onClearFrame,
            )
        }
    }
}

@Composable
private fun WideRailToolItem(
    icon: ImageVector,
    label: String,
    active: Boolean,
    labeled: Boolean,
    testTag: String,
    accent: Color = BrandPink,
    onClick: () -> Unit,
) {
    val bgColor = if (active) accent.copy(alpha = 0.2f) else Color.Transparent
    val tint = if (active) accent else TextPrimary

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = if (active) BorderStroke(1.dp, accent.copy(alpha = 0.55f)) else null,
        modifier = Modifier
            .then(if (labeled) Modifier.fillMaxWidth() else Modifier.width(48.dp))
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .testTag(testTag),
    ) {
        if (labeled) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(19.dp))
                Text(
                    text = label,
                    color = if (active) accent else TextPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/**
 * Wide-screen right tabbed inspector panel featuring Tools, Layers, Scenes + Keyframe Curves,
 * and an embedded live AI Director chat panel side-by-side with the canvas.
 */
@Composable
fun WideRightInspectorSidebar(
    width: Dp,
    activeTab: WideInspectorTab,
    onSelectTab: (WideInspectorTab) -> Unit,
    onCollapse: () -> Unit,
    project: ProjectData,
    currentFrameIndex: Int,
    activeLayerIndex: Int,
    showRigOverlay: Boolean,
    showMotionArc: Boolean,
    showCrossSceneOnion: Boolean,
    showLayerFxMode: Boolean = false,
    onSetLayerFxMode: (Boolean) -> Unit = {},
    onToggleRigOverlay: () -> Unit,
    onToggleMotionArc: () -> Unit,
    onToggleCrossSceneOnion: () -> Unit,
    onSwitchScene: (Int) -> Unit,
    onUpdateSceneTransition: (Int, SceneTransition, Int) -> Unit,
    onOpenSceneManager: () -> Unit,
    onOpenKeyframeEditor: () -> Unit,
    onSelectKeyframeEasing: (KeyframeEasing) -> Unit,
    onAutoInterpolateKeyframes: () -> Unit,
    // Embedded AI Director state
    aiMessages: List<AiChatMessage>,
    aiIsThinking: Boolean,
    aiThinkingLabel: String,
    aiChatMode: com.example.ai.AiChatMode = com.example.ai.AiChatMode.DRAW,
    selectedAiModel: com.example.ai.AiStudioModelOption = com.example.ai.AiStudioModelOption.DEFAULT,
    selectedAiImageModel: com.example.ai.AiImageModelOption = com.example.ai.AiImageModelOption.DEFAULT,
    aiMemory: com.example.ai.AiLongTermMemory = com.example.ai.AiLongTermMemory(),
    onSelectAiChatMode: (com.example.ai.AiChatMode) -> Unit = {},
    onSelectAiModel: (com.example.ai.AiStudioModelOption) -> Unit = {},
    onSelectAiImageModel: (com.example.ai.AiImageModelOption) -> Unit = {},
    activeAiProviderLabel: String = "Gemini",
    activeAiModelShortLabel: String? = null,
    activeAiModelSupportsVision: Boolean = true,
    onOpenAiProviderSettings: () -> Unit = {},
    onStopAiGeneration: () -> Unit = {},
    onCompactAiMemoryNow: () -> Unit = {},
    onClearAiMemory: () -> Unit = {},
    onExecuteAiPlan: (com.example.ai.AiPlanCardData) -> Unit = {},
    onRetryAiMessage: (AiChatMessage, Boolean) -> Unit = { _, _ -> },
    onSendAiMessage: (String, Boolean) -> Unit,
    onGenerateAnimatic: (String, Int, Boolean) -> Unit,
    onSetAiImageAsBg: (String) -> Unit,
    onAddAiRasterLayer: (String, String) -> Unit = { p, _ -> onSetAiImageAsBg(p) },
    onSaveAiRasterAsset: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onAddAiAnimatedClip: (List<String>, String, Int) -> Unit = { _, _, _ -> },
    onSaveAiAnimatedClip: (List<String>, String, Int, Boolean) -> Unit = { _, _, _, _ -> },
    onExportVideoNow: () -> Unit,
    onPreviewLoopNow: () -> Unit,
    onClearAiChat: () -> Unit,
    aiArtistState: com.example.ai.artist.AiArtistUiState = com.example.ai.artist.AiArtistUiState(),
    onSelectArtistRunMode: (com.example.ai.artist.AiArtistRunMode) -> Unit = {},
    onStartAiArtist: (String) -> Unit = {},
    onPauseResumeAiArtist: () -> Unit = {},
    onRetryResumeAiArtist: () -> Unit = onPauseResumeAiArtist,
    onStopAiArtist: () -> Unit = {},
    onUndoAiArtistStep: () -> Unit = {},
    onSendAiArtistSteering: (String) -> Unit = {},
    onResolveAiArtistConfirm: (Boolean) -> Unit = {},
    onDismissAiArtist: () -> Unit = {},
    onRollbackAiTask: () -> Unit = {},
    onAcceptAiStage: (String) -> Unit = {},
    onSkipAiStage: (String) -> Unit = {},
    onReassignAiStageLayer: (String, String?, String?) -> Unit = { _, _, _ -> },
    // Reused slots from EditorScreen
    toolsContent: @Composable () -> Unit,
    layersContent: @Composable () -> Unit,
    studioContent: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioOutline),
        modifier = modifier
            .width(width)
            .fillMaxHeight(),
    ) {
        Column(modifier = Modifier.fillMaxHeight()) {
            // Tab Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioSurfaceHigh)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WideInspectorTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    val icon = when (tab) {
                        WideInspectorTab.TOOLS -> Icons.Rounded.Tune
                        WideInspectorTab.LAYERS -> Icons.Rounded.Layers
                        WideInspectorTab.SCENES -> Icons.Rounded.Movie
                        WideInspectorTab.STUDIO -> Icons.Rounded.DashboardCustomize
                        WideInspectorTab.AI -> Icons.Rounded.AutoAwesome
                    }
                    Surface(
                        onClick = { onSelectTab(tab) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) {
                            if (tab == WideInspectorTab.AI) BrandPink.copy(alpha = 0.22f) else StudioSurfaceHighest
                        } else Color.Transparent,
                        border = if (selected) BorderStroke(1.dp, if (tab == WideInspectorTab.AI) BrandPink else StudioOutline) else null,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("wide_tab_${tab.name.lowercase()}"),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp),
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = tab.label,
                                tint = when {
                                    selected && tab == WideInspectorTab.AI -> BrandPink
                                    selected && tab == WideInspectorTab.STUDIO -> OnionPrevBlue
                                    selected -> TextPrimary
                                    else -> TextSecondary
                                },
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = tab.label,
                                color = if (selected) TextPrimary else TextSecondary,
                                fontSize = 9.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Clip,
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onCollapse,
                    modifier = Modifier.testTag("wide_inspector_collapse"),
                ) {
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = "Collapse Inspector",
                        tint = TextSecondary,
                    )
                }
            }

            HorizontalDivider(color = StudioOutline)

            // Tab body
            when (activeTab) {
                WideInspectorTab.TOOLS -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        toolsContent()
                    }
                }
                WideInspectorTab.LAYERS -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Surface(
                                onClick = { onSetLayerFxMode(false) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (!showLayerFxMode) BrandPink.copy(alpha = 0.22f) else StudioSurfaceHigh,
                                border = BorderStroke(1.dp, if (!showLayerFxMode) BrandPink else StudioOutline),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wide_layers_mode_stack"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "Stack (${project.layers.size})",
                                        color = if (!showLayerFxMode) Color.White else TextSecondary,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (!showLayerFxMode) FontWeight.Bold else FontWeight.Medium,
                                    )
                                }
                            }
                            Surface(
                                onClick = { onSetLayerFxMode(true) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (showLayerFxMode) OnionPrevBlue.copy(alpha = 0.22f) else StudioSurfaceHigh,
                                border = BorderStroke(1.dp, if (showLayerFxMode) OnionPrevBlue else StudioOutline),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wide_layers_mode_fx"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "Layer FX",
                                        color = if (showLayerFxMode) Color.White else TextSecondary,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (showLayerFxMode) FontWeight.Bold else FontWeight.Medium,
                                    )
                                }
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = StudioSurfaceHigh,
                            border = BorderStroke(1.dp, StudioOutline),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Puppet Rig Bones", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    Switch(
                                        checked = showRigOverlay,
                                        onCheckedChange = { onToggleRigOverlay() },
                                        colors = SwitchDefaults.colors(checkedTrackColor = OnionPrevBlue),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Motion Path Arc", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    Switch(
                                        checked = showMotionArc,
                                        onCheckedChange = { onToggleMotionArc() },
                                        colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFFFFD166)),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Cross-Scene Ghost", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    Switch(
                                        checked = showCrossSceneOnion,
                                        onCheckedChange = { onToggleCrossSceneOnion() },
                                        colors = SwitchDefaults.colors(checkedTrackColor = OnionPrevBlue),
                                    )
                                }
                            }
                        }
                        layersContent()
                    }
                }
                WideInspectorTab.SCENES -> {
                    val scenes = project.normalizedScenes()
                    val activeLayer = project.layers.getOrNull(activeLayerIndex)
                    val safeF = currentFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
                    val curFrame = activeLayer?.frames?.getOrNull(safeF)
                    val curEasing = curFrame?.keyframeEasing ?: KeyframeEasing.SMOOTH

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "SCENES (${scenes.size})",
                                color = TextSecondary,
                                fontFamily = MonoFontFamily,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Button(
                                onClick = onOpenSceneManager,
                                colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("wide_manage_scenes_btn"),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Manage", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        scenes.forEachIndexed { idx, scene ->
                            val isActive = idx == project.activeSceneIndex
                            Surface(
                                onClick = { onSwitchScene(idx) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isActive) BrandPink.copy(alpha = 0.14f) else StudioSurfaceHigh,
                                border = BorderStroke(1.dp, if (isActive) BrandPink else StudioOutline),
                                modifier = Modifier.fillMaxWidth().testTag("wide_scene_card_$idx"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(Color(scene.backgroundColorArgb)),
                                        )
                                        Text(
                                            text = "${idx + 1}. ${scene.name}",
                                            color = TextPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = "${scene.frameCount}f",
                                            color = TextSecondary,
                                            fontFamily = MonoFontFamily,
                                            fontSize = 10.5.sp,
                                        )
                                    }
                                    if (isActive && idx < scenes.lastIndex) {
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            SceneTransition.entries.forEach { tr ->
                                                val chosen = scene.transitionOut == tr
                                                Surface(
                                                    onClick = { onUpdateSceneTransition(idx, tr, scene.transitionFrames) },
                                                    shape = RoundedCornerShape(7.dp),
                                                    color = if (chosen) OnionPrevBlue.copy(alpha = 0.22f) else StudioSurfaceHighest,
                                                    border = BorderStroke(1.dp, if (chosen) OnionPrevBlue else StudioOutline),
                                                    modifier = Modifier.heightIn(min = 48.dp),
                                                ) {
                                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                                        Text(
                                                            text = tr.label,
                                                            color = if (chosen) OnionPrevBlue else TextSecondary,
                                                            fontSize = 10.5.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = StudioOutline)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Rounded.Diamond, contentDescription = null, tint = Color(0xFFFFD166), modifier = Modifier.size(16.dp))
                                Text(
                                    text = "KEYFRAME F${safeF + 1}",
                                    color = Color(0xFFFFD166),
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Text(
                                text = if (curFrame?.tag == FrameTag.KEY) "KEY POSE" else "Break / Hold",
                                color = TextSecondary,
                                fontSize = 10.5.sp,
                            )
                        }

                        KeyframeCurveEditor(
                            easing = curEasing,
                            onSelectEasing = onSelectKeyframeEasing,
                            graphHeightDp = 88,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            OutlinedButton(
                                onClick = onOpenKeyframeEditor,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0xFFFFD166).copy(alpha = 0.6f)),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            ) {
                                Text("Edit Pose", color = Color(0xFFFFD166), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = onAutoInterpolateKeyframes,
                                colors = ButtonDefaults.buttonColors(containerColor = OnionPrevBlue),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            ) {
                                Text("Bake Keys", color = Color(0xFF06131C), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                WideInspectorTab.STUDIO -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        studioContent()
                    }
                }
                WideInspectorTab.AI -> {
                    AiDirectorChatPanel(
                        projectTitle = project.title,
                        frameCount = project.frameCount,
                        currentFrameIndex = currentFrameIndex,
                        layerCount = project.layers.size,
                        fps = project.fps,
                        messages = aiMessages,
                        isThinking = aiIsThinking,
                        thinkingLabel = aiThinkingLabel,
                        activeChatMode = aiChatMode,
                        selectedModel = selectedAiModel,
                        selectedImageModel = selectedAiImageModel,
                        aiMemory = aiMemory,
                        onSelectChatMode = onSelectAiChatMode,
                        onSelectModel = onSelectAiModel,
                        onSelectImageModel = onSelectAiImageModel,
                        activeProviderLabel = activeAiProviderLabel,
                        activeModelShortLabel = activeAiModelShortLabel,
                        activeModelSupportsVision = activeAiModelSupportsVision,
                        onOpenProviderSettings = onOpenAiProviderSettings,
                        onStopGeneration = onStopAiGeneration,
                        onCompactMemoryNow = onCompactAiMemoryNow,
                        onClearMemory = onClearAiMemory,
                        onExecutePlan = onExecuteAiPlan,
                        onRetryMessage = onRetryAiMessage,
                        onSendMessage = onSendAiMessage,
                        onGenerateAnimatic = onGenerateAnimatic,
                        onSetImageAsBgLayer = onSetAiImageAsBg,
                        onAddRasterAssetLayer = onAddAiRasterLayer,
                        onSaveRasterAsset = onSaveAiRasterAsset,
                        onAddAnimatedClipToTimeline = onAddAiAnimatedClip,
                        onSaveAnimatedClipAsset = onSaveAiAnimatedClip,
                        onExportVideoNow = onExportVideoNow,
                        onPreviewLoopNow = onPreviewLoopNow,
                        onClearChat = onClearAiChat,
                        artistState = aiArtistState,
                        onSelectArtistRunMode = onSelectArtistRunMode,
                        onStartAiArtist = onStartAiArtist,
                        onPauseResumeAiArtist = onPauseResumeAiArtist,
                        onRetryResumeAiArtist = onRetryResumeAiArtist,
                        onStopAiArtist = onStopAiArtist,
                        onUndoAiArtistStep = onUndoAiArtistStep,
                        onSendAiArtistSteering = onSendAiArtistSteering,
                        onResolveAiArtistConfirm = onResolveAiArtistConfirm,
                        onDismissAiArtist = onDismissAiArtist,
                        onRollbackAiTask = onRollbackAiTask,
                        availableLayers = project.layers.map {
                            com.example.ai.artist.ArtistLayerChoice(
                                id = it.id,
                                name = it.name,
                                isLocked = it.isLocked,
                                isVisible = it.isVisible,
                            )
                        },
                        onAcceptAiStage = onAcceptAiStage,
                        onSkipAiStage = onSkipAiStage,
                        onReassignAiStageLayer = onReassignAiStageLayer,
                        onClose = onCollapse,
                        isDocked = true,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            }
        }
    }
}
