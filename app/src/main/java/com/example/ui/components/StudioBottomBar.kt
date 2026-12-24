package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ChangeHistory
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.Create
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flare
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PanoramaFishEye
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BrushStyle
import com.example.data.model.DrawingTool
import com.example.data.model.GradientStyle
import com.example.data.model.SelectMode
import com.example.data.model.ShapeKind
import com.example.ui.theme.BrandPink
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextSecondary

enum class BottomBarCategory(val label: String) {
    DRAW("Draw"),
    SHAPES("Shapes"),
    SELECT("Select"),
    COLOR("Color"),
    STAGE("Stage"),
    TIMELINE("Timeline"),
    MEDIA("Media"),
}

private data class SubBarAction(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val selected: Boolean = false,
    val accentTint: Color? = null,
    val swatchColor: Color? = null,
    val onClick: () -> Unit,
)

@Composable
fun StudioBottomBar(
    activeTool: DrawingTool,
    brushStyle: BrushStyle,
    brushColorArgb: Long,
    shapeKind: ShapeKind,
    shapeFilled: Boolean,
    gradientStyle: GradientStyle,
    selectMode: SelectMode,
    showLayerFxMode: Boolean,
    showSfxMode: Boolean,
    hasReferenceImage: Boolean,
    showReferenceOverlay: Boolean,
    onSelectTool: (DrawingTool) -> Unit,
    onSelectBrushStyle: (BrushStyle) -> Unit,
    onOpenColorPicker: () -> Unit,
    onSelectShapeKind: (ShapeKind) -> Unit,
    onToggleShapeFilled: () -> Unit,
    onCycleGradient: () -> Unit,
    onSelectMode: (SelectMode) -> Unit,
    onOpenSymbols: () -> Unit,
    onOpenText: () -> Unit,
    onOpenLayerFx: () -> Unit,
    onOpenLayers: () -> Unit,
    onOpenXSheet: () -> Unit,
    onOpenStoryboard: () -> Unit,
    onOpenMarker: () -> Unit,
    onOpenTween: () -> Unit,
    onOpenReference: () -> Unit,
    onOpenAudio: () -> Unit,
    onOpenSfx: () -> Unit,
    onPickPhotoBg: () -> Unit,
    onPickVideoTrace: () -> Unit,
    onOpenMotionPath: () -> Unit = {},
    onOpenLipSync: () -> Unit = {},
    onToggleMiniPreview: () -> Unit = {},
    miniPreviewVisible: Boolean = false,
    onOpenHistory: () -> Unit = {},
    onToggleRadialMenu: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var activeCategory by remember { mutableStateOf<BottomBarCategory?>(null) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioOutline.copy(alpha = 0.7f)),
    ) {
        AnimatedContent(
            targetState = activeCategory,
            transitionSpec = {
                val enteringSub = targetState != null && initialState == null
                val slideIn = slideInHorizontally(animationSpec = tween(220)) { w ->
                    if (enteringSub) w / 2 else -w / 2
                } + fadeIn(tween(180))
                val slideOut = slideOutHorizontally(animationSpec = tween(200)) { w ->
                    if (enteringSub) -w / 3 else w / 3
                } + fadeOut(tween(140))
                slideIn togetherWith slideOut
            },
            label = "bottom_bar_slide",
        ) { category ->
            if (category == null) {
                ScrollableBarStrip(
                    keyId = "root",
                    leadingBackButton = null,
                    content = {
                        RootCategoryButton(
                            label = "Draw",
                            icon = Icons.Rounded.Brush,
                            selected = activeTool == DrawingTool.DRAW || activeTool == DrawingTool.ERASER,
                            testTag = "cat_draw",
                            onClick = { activeCategory = BottomBarCategory.DRAW },
                        )
                        RootCategoryButton(
                            label = "Shapes",
                            icon = Icons.Rounded.Category,
                            selected = activeTool == DrawingTool.SHAPES,
                            testTag = "cat_shapes",
                            onClick = { activeCategory = BottomBarCategory.SHAPES },
                        )
                        RootCategoryButton(
                            label = "Select",
                            icon = Icons.Rounded.NearMe,
                            selected = activeTool == DrawingTool.SELECT || activeTool == DrawingTool.TEXT,
                            testTag = "cat_select",
                            onClick = { activeCategory = BottomBarCategory.SELECT },
                        )
                        RootCategoryButton(
                            label = "Color",
                            icon = Icons.Rounded.Palette,
                            selected = activeTool == DrawingTool.FILL || activeTool == DrawingTool.EYEDROPPER,
                            swatchColor = Color(brushColorArgb),
                            testTag = "cat_color",
                            onClick = { activeCategory = BottomBarCategory.COLOR },
                        )
                        RootCategoryButton(
                            label = "Stage",
                            icon = Icons.Rounded.Layers,
                            selected = activeTool == DrawingTool.LAYERS ||
                                activeTool == DrawingTool.ONION ||
                                activeTool == DrawingTool.GUIDES ||
                                activeTool == DrawingTool.CAMERA,
                            testTag = "cat_stage",
                            onClick = { activeCategory = BottomBarCategory.STAGE },
                        )
                        RootCategoryButton(
                            label = "Timeline",
                            icon = Icons.Rounded.Dashboard,
                            selected = false,
                            testTag = "cat_timeline",
                            onClick = { activeCategory = BottomBarCategory.TIMELINE },
                        )
                        RootCategoryButton(
                            label = "Media",
                            icon = Icons.Rounded.PermMedia,
                            selected = activeTool == DrawingTool.AUDIO || activeTool == DrawingTool.MEDIA,
                            testTag = "cat_media",
                            onClick = { activeCategory = BottomBarCategory.MEDIA },
                        )
                    },
                )
            } else {
                val actions = buildSubActions(
                    category = category,
                    activeTool = activeTool,
                    brushStyle = brushStyle,
                    brushColorArgb = brushColorArgb,
                    shapeKind = shapeKind,
                    shapeFilled = shapeFilled,
                    gradientStyle = gradientStyle,
                    selectMode = selectMode,
                    showLayerFxMode = showLayerFxMode,
                    showSfxMode = showSfxMode,
                    hasReferenceImage = hasReferenceImage,
                    showReferenceOverlay = showReferenceOverlay,
                    onSelectTool = onSelectTool,
                    onSelectBrushStyle = onSelectBrushStyle,
                    onOpenColorPicker = onOpenColorPicker,
                    onSelectShapeKind = onSelectShapeKind,
                    onToggleShapeFilled = onToggleShapeFilled,
                    onCycleGradient = onCycleGradient,
                    onSelectMode = onSelectMode,
                    onOpenSymbols = onOpenSymbols,
                    onOpenText = onOpenText,
                    onOpenLayerFx = onOpenLayerFx,
                    onOpenLayers = onOpenLayers,
                    onOpenXSheet = onOpenXSheet,
                    onOpenStoryboard = onOpenStoryboard,
                    onOpenMarker = onOpenMarker,
                    onOpenTween = onOpenTween,
                    onOpenReference = onOpenReference,
                    onOpenAudio = onOpenAudio,
                    onOpenSfx = onOpenSfx,
                    onPickPhotoBg = onPickPhotoBg,
                    onPickVideoTrace = onPickVideoTrace,
                    onOpenMotionPath = onOpenMotionPath,
                    onOpenLipSync = onOpenLipSync,
                    onToggleMiniPreview = onToggleMiniPreview,
                    miniPreviewVisible = miniPreviewVisible,
                    onOpenHistory = onOpenHistory,
                    onToggleRadialMenu = onToggleRadialMenu,
                )

                ScrollableBarStrip(
                    keyId = category.name,
                    leadingBackButton = {
                        BackToRootButton(
                            categoryLabel = category.label,
                            onClick = { activeCategory = null },
                        )
                    },
                    content = {
                        actions.forEach { act ->
                            SubActionButton(action = act)
                        }
                    },
                )
            }
        }
    }
}

private fun buildSubActions(
    category: BottomBarCategory,
    activeTool: DrawingTool,
    brushStyle: BrushStyle,
    brushColorArgb: Long,
    shapeKind: ShapeKind,
    shapeFilled: Boolean,
    gradientStyle: GradientStyle,
    selectMode: SelectMode,
    showLayerFxMode: Boolean,
    showSfxMode: Boolean,
    hasReferenceImage: Boolean,
    showReferenceOverlay: Boolean,
    onSelectTool: (DrawingTool) -> Unit,
    onSelectBrushStyle: (BrushStyle) -> Unit,
    onOpenColorPicker: () -> Unit,
    onSelectShapeKind: (ShapeKind) -> Unit,
    onToggleShapeFilled: () -> Unit,
    onCycleGradient: () -> Unit,
    onSelectMode: (SelectMode) -> Unit,
    onOpenSymbols: () -> Unit,
    onOpenText: () -> Unit,
    onOpenLayerFx: () -> Unit,
    onOpenLayers: () -> Unit,
    onOpenXSheet: () -> Unit,
    onOpenStoryboard: () -> Unit,
    onOpenMarker: () -> Unit,
    onOpenTween: () -> Unit,
    onOpenReference: () -> Unit,
    onOpenAudio: () -> Unit,
    onOpenSfx: () -> Unit,
    onPickPhotoBg: () -> Unit,
    onPickVideoTrace: () -> Unit,
    onOpenMotionPath: () -> Unit,
    onOpenLipSync: () -> Unit,
    onToggleMiniPreview: () -> Unit,
    miniPreviewVisible: Boolean,
    onOpenHistory: () -> Unit,
    onToggleRadialMenu: () -> Unit,
): List<SubBarAction> = when (category) {
    BottomBarCategory.DRAW -> listOf(
        SubBarAction("brush_pen", "Pen", Icons.Rounded.Edit, activeTool == DrawingTool.DRAW && brushStyle == BrushStyle.PEN) {
            onSelectTool(DrawingTool.DRAW); onSelectBrushStyle(BrushStyle.PEN)
        },
        SubBarAction("brush_ink", "Ink", Icons.Rounded.Create, activeTool == DrawingTool.DRAW && brushStyle == BrushStyle.INK) {
            onSelectTool(DrawingTool.DRAW); onSelectBrushStyle(BrushStyle.INK)
        },
        SubBarAction("brush_marker", "Marker", Icons.Rounded.Brush, activeTool == DrawingTool.DRAW && brushStyle == BrushStyle.MARKER) {
            onSelectTool(DrawingTool.DRAW); onSelectBrushStyle(BrushStyle.MARKER)
        },
        SubBarAction("brush_pencil", "Pencil", Icons.Rounded.Gesture, activeTool == DrawingTool.DRAW && brushStyle == BrushStyle.PENCIL) {
            onSelectTool(DrawingTool.DRAW); onSelectBrushStyle(BrushStyle.PENCIL)
        },
        SubBarAction("brush_air", "Airbrush", Icons.Rounded.BlurOn, activeTool == DrawingTool.DRAW && brushStyle == BrushStyle.AIRBRUSH) {
            onSelectTool(DrawingTool.DRAW); onSelectBrushStyle(BrushStyle.AIRBRUSH)
        },
        SubBarAction("brush_crayon", "Crayon", Icons.Rounded.AutoAwesome, activeTool == DrawingTool.DRAW && brushStyle == BrushStyle.CRAYON) {
            onSelectTool(DrawingTool.DRAW); onSelectBrushStyle(BrushStyle.CRAYON)
        },
        SubBarAction("brush_glow", "Glow", Icons.Rounded.Flare, activeTool == DrawingTool.DRAW && brushStyle == BrushStyle.GLOW) {
            onSelectTool(DrawingTool.DRAW); onSelectBrushStyle(BrushStyle.GLOW)
        },
        SubBarAction("brush_smudge", "Smudge", Icons.Rounded.AutoFixHigh, activeTool == DrawingTool.DRAW && brushStyle == BrushStyle.SMUDGE) {
            onSelectTool(DrawingTool.DRAW); onSelectBrushStyle(BrushStyle.SMUDGE)
        },
        SubBarAction("draw_color", "Color", Icons.Rounded.Palette, false, swatchColor = Color(brushColorArgb)) {
            onOpenColorPicker()
        },
        SubBarAction("draw_eraser", "Eraser", Icons.Rounded.AutoFixHigh, activeTool == DrawingTool.ERASER) {
            onSelectTool(DrawingTool.ERASER)
        },
        SubBarAction("draw_radial", "Wheel", Icons.Rounded.TouchApp, false) {
            onToggleRadialMenu()
        },
    )
    BottomBarCategory.SHAPES -> listOf(
        SubBarAction("shape_oval", "Circle", Icons.Rounded.PanoramaFishEye, activeTool == DrawingTool.SHAPES && shapeKind == ShapeKind.OVAL) {
            onSelectTool(DrawingTool.SHAPES); onSelectShapeKind(ShapeKind.OVAL)
        },
        SubBarAction("shape_rect", "Square", Icons.Rounded.CropSquare, activeTool == DrawingTool.SHAPES && shapeKind == ShapeKind.RECT) {
            onSelectTool(DrawingTool.SHAPES); onSelectShapeKind(ShapeKind.RECT)
        },
        SubBarAction("shape_line", "Line", Icons.Rounded.HorizontalRule, activeTool == DrawingTool.SHAPES && shapeKind == ShapeKind.LINE) {
            onSelectTool(DrawingTool.SHAPES); onSelectShapeKind(ShapeKind.LINE)
        },
        SubBarAction("shape_tri", "Triangle", Icons.Rounded.ChangeHistory, activeTool == DrawingTool.SHAPES && shapeKind == ShapeKind.TRIANGLE) {
            onSelectTool(DrawingTool.SHAPES); onSelectShapeKind(ShapeKind.TRIANGLE)
        },
        SubBarAction("shape_star", "Star", Icons.Rounded.Star, activeTool == DrawingTool.SHAPES && shapeKind == ShapeKind.STAR) {
            onSelectTool(DrawingTool.SHAPES); onSelectShapeKind(ShapeKind.STAR)
        },
        SubBarAction("shape_arrow", "Arrow", Icons.AutoMirrored.Rounded.ArrowForward, activeTool == DrawingTool.SHAPES && shapeKind == ShapeKind.ARROW) {
            onSelectTool(DrawingTool.SHAPES); onSelectShapeKind(ShapeKind.ARROW)
        },
        SubBarAction("shape_fill", if (shapeFilled) "Filled" else "Outline", Icons.Rounded.FormatColorFill, shapeFilled) {
            onSelectTool(DrawingTool.SHAPES); onToggleShapeFilled()
        },
        SubBarAction("shape_grad", gradientStyle.label, Icons.Rounded.Gradient, gradientStyle != GradientStyle.NONE) {
            onSelectTool(DrawingTool.SHAPES); onCycleGradient()
        },
    )
    BottomBarCategory.SELECT -> listOf(
        SubBarAction("sel_stroke", "Stroke", Icons.Rounded.NearMe, activeTool == DrawingTool.SELECT && selectMode == SelectMode.STROKE) {
            onSelectTool(DrawingTool.SELECT); onSelectMode(SelectMode.STROKE)
        },
        SubBarAction("sel_lasso", "Lasso", Icons.Rounded.Gesture, activeTool == DrawingTool.SELECT && selectMode == SelectMode.LASSO) {
            onSelectTool(DrawingTool.SELECT); onSelectMode(SelectMode.LASSO)
        },
        SubBarAction("sel_layer", "Layer", Icons.Rounded.SelectAll, activeTool == DrawingTool.SELECT && selectMode == SelectMode.LAYER) {
            onSelectTool(DrawingTool.SELECT); onSelectMode(SelectMode.LAYER)
        },
        SubBarAction("sel_symbols", "Symbols", Icons.Rounded.LibraryAdd, false) {
            onOpenSymbols()
        },
        SubBarAction("sel_text", "Text", Icons.Rounded.TextFields, activeTool == DrawingTool.TEXT) {
            onOpenText()
        },
    )
    BottomBarCategory.COLOR -> listOf(
        SubBarAction("col_fill", "Bucket", Icons.Rounded.FormatColorFill, activeTool == DrawingTool.FILL) {
            onSelectTool(DrawingTool.FILL)
        },
        SubBarAction("col_pick", "Picker", Icons.Rounded.Colorize, activeTool == DrawingTool.EYEDROPPER) {
            onSelectTool(DrawingTool.EYEDROPPER)
        },
        SubBarAction("col_wheel", "Wheel", Icons.Rounded.Palette, false, swatchColor = Color(brushColorArgb)) {
            onOpenColorPicker()
        },
        SubBarAction("col_grad", gradientStyle.label, Icons.Rounded.Gradient, gradientStyle != GradientStyle.NONE) {
            onCycleGradient()
        },
    )
    BottomBarCategory.STAGE -> listOf(
        SubBarAction("stg_layers", "Layers", Icons.Rounded.Layers, activeTool == DrawingTool.LAYERS && !showLayerFxMode) {
            onOpenLayers()
        },
        SubBarAction("stg_fx", "Layer FX", Icons.Rounded.Tune, activeTool == DrawingTool.LAYERS && showLayerFxMode) {
            onOpenLayerFx()
        },
        SubBarAction("stg_onion", "Onion", Icons.Rounded.RadioButtonUnchecked, activeTool == DrawingTool.ONION) {
            onSelectTool(DrawingTool.ONION)
        },
        SubBarAction("stg_guides", "Guides", Icons.Rounded.Straighten, activeTool == DrawingTool.GUIDES) {
            onSelectTool(DrawingTool.GUIDES)
        },
        SubBarAction("stg_cam", "Camera", Icons.Rounded.Videocam, activeTool == DrawingTool.CAMERA) {
            onSelectTool(DrawingTool.CAMERA)
        },
        SubBarAction("stg_mini", "Mini Prev", Icons.Rounded.PictureInPictureAlt, miniPreviewVisible) {
            onToggleMiniPreview()
        },
        SubBarAction("stg_radial", "Wheel", Icons.Rounded.TouchApp, false) {
            onToggleRadialMenu()
        },
    )
    BottomBarCategory.TIMELINE -> listOf(
        SubBarAction("tl_xsheet", "X-Sheet", Icons.Rounded.TableChart, false) {
            onOpenXSheet()
        },
        SubBarAction("tl_story", "Board", Icons.Rounded.GridOn, false) {
            onOpenStoryboard()
        },
        SubBarAction("tl_marker", "Marker", Icons.Rounded.Bookmark, false) {
            onOpenMarker()
        },
        SubBarAction("tl_tween", "Tween", Icons.Rounded.AutoGraph, false) {
            onOpenTween()
        },
        SubBarAction("tl_motion", "Motion", Icons.Rounded.AutoAwesome, false) {
            onOpenMotionPath()
        },
        SubBarAction("tl_history", "History", Icons.Rounded.History, false) {
            onOpenHistory()
        },
        SubBarAction("tl_ref", "Ref Win", Icons.Rounded.PictureInPictureAlt, hasReferenceImage && showReferenceOverlay) {
            onOpenReference()
        },
    )
    BottomBarCategory.MEDIA -> listOf(
        SubBarAction("med_audio", "Audio", Icons.Rounded.MusicNote, activeTool == DrawingTool.AUDIO && !showSfxMode) {
            onOpenAudio()
        },
        SubBarAction("med_sfx", "SFX", Icons.Rounded.VolumeUp, activeTool == DrawingTool.AUDIO && showSfxMode) {
            onOpenSfx()
        },
        SubBarAction("med_lipsync", "Lip-Sync", Icons.Rounded.RecordVoiceOver, false) {
            onOpenLipSync()
        },
        SubBarAction("med_photo", "Photo BG", Icons.Rounded.Image, false) {
            onPickPhotoBg()
        },
        SubBarAction("med_trace", "Trace Vid", Icons.Rounded.MovieFilter, false) {
            onPickVideoTrace()
        },
        SubBarAction("med_lib", "Symbols", Icons.Rounded.PhotoLibrary, false) {
            onOpenSymbols()
        },
    )
}

@Composable
private fun ScrollableBarStrip(
    keyId: String,
    leadingBackButton: (@Composable () -> Unit)?,
    content: @Composable () -> Unit,
) {
    val scrollState = rememberScrollState()
    val canScrollLeft = scrollState.value > 4
    val canScrollRight = scrollState.value < (scrollState.maxValue - 4)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(66.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingBackButton != null) {
            leadingBackButton()
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(34.dp)
                    .padding(horizontal = 0.dp)
                    .background(StudioOutline.copy(alpha = 0.8f)),
            )
            Spacer(modifier = Modifier.width(4.dp))
        }

        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .horizontalScroll(scrollState)
                    .padding(horizontal = 6.dp)
                    .testTag("bottom_strip_$keyId"),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.Start),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                content()
            }

            if (canScrollLeft) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(24.dp)
                        .fillMaxHeight()
                        .background(
                            Brush.horizontalGradient(
                                listOf(StudioSurface, StudioSurface.copy(alpha = 0f))
                            )
                        ),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = null,
                        tint = TextSecondary.copy(alpha = 0.8f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            if (canScrollRight) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(24.dp)
                        .fillMaxHeight()
                        .background(
                            Brush.horizontalGradient(
                                listOf(StudioSurface.copy(alpha = 0f), StudioSurface)
                            )
                        ),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = TextSecondary.copy(alpha = 0.8f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun BackToRootButton(
    categoryLabel: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .widthIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("bottom_bar_back"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back",
            tint = Color.White,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = categoryLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            fontWeight = FontWeight.SemiBold,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RootCategoryButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    swatchColor: Color? = null,
    testTag: String,
    onClick: () -> Unit,
) {
    val bg = if (selected) BrandPink.copy(alpha = 0.16f) else Color.Transparent
    val tint = if (selected) BrandPink else Color.White.copy(alpha = 0.88f)
    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .widthIn(min = 58.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(22.dp),
            )
            if (swatchColor != null) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(swatchColor),
                )
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) BrandPink else TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SubActionButton(action: SubBarAction) {
    val bg = if (action.selected) BrandPink.copy(alpha = 0.20f) else Color.Transparent
    val tint = action.accentTint ?: if (action.selected) BrandPink else Color.White.copy(alpha = 0.88f)
    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .widthIn(min = 54.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = action.onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("sub_${action.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (action.swatchColor != null) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(action.swatchColor),
                )
            } else {
                Icon(
                    imageVector = action.icon,
                    contentDescription = action.label,
                    tint = tint,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = action.label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            fontWeight = if (action.selected) FontWeight.Bold else FontWeight.Medium,
            color = if (action.selected) BrandPink else TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
