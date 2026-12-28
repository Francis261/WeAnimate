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
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ChangeHistory
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.Create
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flare
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.Grain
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
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.rounded.ControlPointDuplicate
import androidx.compose.ui.res.vectorResource
import com.example.R
import com.example.data.model.BrushStyle
import com.example.data.model.DrawingTool
import com.example.data.model.GradientStyle
import com.example.data.model.LayerEffectConfig
import com.example.data.model.SelectMode
import com.example.data.model.ShapeKind
import com.example.ui.theme.BrandPink
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextSecondary

enum class BottomBarCategory(val label: String) {
    DRAW("Draw"),
    SHAPES("Shapes"),
    SELECT("Select"),
    TEXT("Text"),
    COLOR("Color"),
    ASSET("Asset"),
    STAGE("Stage"),
    FX("Effects/FX"),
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
    onOpenBrushes: () -> Unit = {},
    quickBrushes: List<BrushStyle> = emptyList(),
    rulerActive: Boolean = false,
    onToggleRuler: () -> Unit = {},
    onSelectBlur: () -> Unit = {},
    onOpenColorPicker: () -> Unit,
    onSelectShapeKind: (ShapeKind) -> Unit,
    onToggleShapeFilled: () -> Unit,
    onCycleGradient: () -> Unit,
    onSelectMode: (SelectMode) -> Unit,
    onOpenSymbols: () -> Unit,
    onOpenMyAssets: () -> Unit = {},
    onOpenAssetLibrary: () -> Unit = {},
    onOpenAiAssetGenerator: () -> Unit = {},
    onOpenText: () -> Unit,
    onOpenLayerFx: () -> Unit,
    onOpenFxAdjust: () -> Unit = {},
    onOpenFxEnhance: () -> Unit = {},
    onOpenFxPerspective: () -> Unit = {},
    onOpenFxDispersion: () -> Unit = {},
    onOpenFxReflection: () -> Unit = {},
    onOpenFxOptics: () -> Unit = {},
    activeEffects: LayerEffectConfig = LayerEffectConfig(),
    hasFxKeyframes: Boolean = false,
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
    onOpenParticles: () -> Unit = {},
    onOpenRig: () -> Unit = {},
    onOpenAnimationLab: () -> Unit = {},
    onOpenBeats: () -> Unit = {},
    onOpenPalettes: () -> Unit = {},
    onOpenStats: () -> Unit = {},
    onToggleHeatmap: () -> Unit = {},
    heatmapVisible: Boolean = false,
    onOpenFinishing: () -> Unit = {},
    onOpenActionBurst: () -> Unit = {},
    onOpenLoopChecker: () -> Unit = {},
    onOpenLayerCleanup: () -> Unit = {},
    onOpenStrokeCleanup: () -> Unit = {},
    onOpenCelShade: () -> Unit = {},
    onOpenCycleGuide: () -> Unit = {},
    onOpenSquash: () -> Unit = {},
    onOpenTransitions: () -> Unit = {},
    onOpenAiStudio: () -> Unit = {},
    onOpenScenes: () -> Unit = {},
    activeTextSubTab: TextSubTab = TextSubTab.FONTS,
    openTextCategoryNonce: Int = 0,
    highlightedToolId: String? = null,
    forceCategory: BottomBarCategory? = null,
    forceCategoryNonce: Int = 0,
    onOpenTextFonts: () -> Unit = {},
    onOpenTextStyles: () -> Unit = {},
    onOpenTextEffects: () -> Unit = {},
    onOpenTextMotion: () -> Unit = {},
    onOpenTextAnimation: () -> Unit = {},
    onOpenTextToAudio: () -> Unit = {},
    onOpenAiTextFx: () -> Unit = {},
    onRotateSelectedText: () -> Unit = {},
    onDuplicateSelectedText: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var activeCategory by remember { mutableStateOf<BottomBarCategory?>(null) }
    LaunchedEffect(openTextCategoryNonce) {
        if (openTextCategoryNonce > 0) {
            activeCategory = BottomBarCategory.TEXT
        }
    }
    LaunchedEffect(forceCategoryNonce) {
        if (forceCategoryNonce > 0) {
            activeCategory = forceCategory
        }
    }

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
                            highlighted = highlightedToolId == "cat_draw",
                            testTag = "cat_draw",
                            onClick = { activeCategory = BottomBarCategory.DRAW },
                        )
                        RootCategoryButton(
                            label = "Shapes",
                            icon = Icons.Rounded.Category,
                            selected = activeTool == DrawingTool.SHAPES,
                            highlighted = highlightedToolId == "cat_shapes",
                            testTag = "cat_shapes",
                            onClick = { activeCategory = BottomBarCategory.SHAPES },
                        )
                        RootCategoryButton(
                            label = "Select",
                            icon = Icons.Rounded.NearMe,
                            selected = activeTool == DrawingTool.SELECT,
                            highlighted = highlightedToolId == "cat_select",
                            testTag = "cat_select",
                            onClick = { activeCategory = BottomBarCategory.SELECT },
                        )
                        RootCategoryButton(
                            label = "Text",
                            icon = Icons.Rounded.TextFields,
                            selected = activeTool == DrawingTool.TEXT,
                            highlighted = highlightedToolId == "cat_text",
                            testTag = "cat_text",
                            onClick = {
                                onSelectTool(DrawingTool.TEXT)
                                activeCategory = BottomBarCategory.TEXT
                            },
                        )
                        RootCategoryButton(
                            label = "Color",
                            icon = Icons.Rounded.Palette,
                            selected = activeTool == DrawingTool.FILL || activeTool == DrawingTool.EYEDROPPER,
                            swatchColor = Color(brushColorArgb),
                            highlighted = highlightedToolId == "cat_color",
                            testTag = "cat_color",
                            onClick = { activeCategory = BottomBarCategory.COLOR },
                        )
                        RootCategoryButton(
                            label = "Asset",
                            icon = Icons.Rounded.Widgets,
                            selected = false,
                            highlighted = highlightedToolId == "cat_asset",
                            testTag = "cat_asset",
                            onClick = { activeCategory = BottomBarCategory.ASSET },
                        )
                        RootCategoryButton(
                            label = "Stage",
                            icon = Icons.Rounded.Layers,
                            selected = (activeTool == DrawingTool.LAYERS && !showLayerFxMode) ||
                                activeTool == DrawingTool.ONION ||
                                activeTool == DrawingTool.GUIDES ||
                                activeTool == DrawingTool.CAMERA,
                            highlighted = highlightedToolId == "cat_stage",
                            testTag = "cat_stage",
                            onClick = { activeCategory = BottomBarCategory.STAGE },
                        )
                        val hasActiveFx = !activeEffects.isDefault || hasFxKeyframes
                        RootCategoryButton(
                            label = "Effects/FX",
                            icon = Icons.Rounded.AutoFixHigh,
                            selected = (activeTool == DrawingTool.LAYERS && showLayerFxMode) || hasActiveFx,
                            swatchColor = if (hasActiveFx) Color(0xFFFFB800) else null,
                            highlighted = highlightedToolId == "cat_fx",
                            testTag = "cat_fx",
                            onClick = { activeCategory = BottomBarCategory.FX },
                        )
                        RootCategoryButton(
                            label = "Timeline",
                            icon = Icons.Rounded.Dashboard,
                            selected = false,
                            highlighted = highlightedToolId == "cat_timeline",
                            testTag = "cat_timeline",
                            onClick = { activeCategory = BottomBarCategory.TIMELINE },
                        )
                        RootCategoryButton(
                            label = "Media",
                            icon = Icons.Rounded.PermMedia,
                            selected = activeTool == DrawingTool.AUDIO || activeTool == DrawingTool.MEDIA,
                            highlighted = highlightedToolId == "cat_media",
                            testTag = "cat_media",
                            onClick = { activeCategory = BottomBarCategory.MEDIA },
                        )
                        RootCategoryButton(
                            label = "AI",
                            icon = Icons.Rounded.AutoAwesome,
                            selected = false,
                            swatchColor = BrandPink,
                            highlighted = highlightedToolId == "cat_ai",
                            testTag = "cat_ai",
                            onClick = onOpenAiStudio,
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
                    onOpenBrushes = onOpenBrushes,
                    quickBrushes = quickBrushes,
                    rulerActive = rulerActive,
                    onToggleRuler = onToggleRuler,
                    onSelectBlur = onSelectBlur,
                    onOpenColorPicker = onOpenColorPicker,
                    onSelectShapeKind = onSelectShapeKind,
                    onToggleShapeFilled = onToggleShapeFilled,
                    onCycleGradient = onCycleGradient,
                    onSelectMode = onSelectMode,
                    onOpenSymbols = onOpenSymbols,
                    onOpenMyAssets = onOpenMyAssets,
                    onOpenAssetLibrary = onOpenAssetLibrary,
                    onOpenAiAssetGenerator = onOpenAiAssetGenerator,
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
                    onOpenParticles = onOpenParticles,
                    onOpenRig = onOpenRig,
                    onOpenAnimationLab = onOpenAnimationLab,
                    onOpenBeats = onOpenBeats,
                    onOpenPalettes = onOpenPalettes,
                    onOpenStats = onOpenStats,
                    onToggleHeatmap = onToggleHeatmap,
                    heatmapVisible = heatmapVisible,
                    onOpenFinishing = onOpenFinishing,
                    onOpenActionBurst = onOpenActionBurst,
                    onOpenLoopChecker = onOpenLoopChecker,
                    onOpenLayerCleanup = onOpenLayerCleanup,
                    onOpenStrokeCleanup = onOpenStrokeCleanup,
                    onOpenCelShade = onOpenCelShade,
                    onOpenCycleGuide = onOpenCycleGuide,
                    onOpenSquash = onOpenSquash,
                    onOpenTransitions = onOpenTransitions,
                    onOpenAiStudio = onOpenAiStudio,
                    onOpenScenes = onOpenScenes,
                    activeTextSubTab = activeTextSubTab,
                    onOpenTextFonts = onOpenTextFonts,
                    onOpenTextStyles = onOpenTextStyles,
                    onOpenTextEffects = onOpenTextEffects,
                    onOpenTextMotion = onOpenTextMotion,
                    onOpenTextAnimation = onOpenTextAnimation,
                    onOpenTextToAudio = onOpenTextToAudio,
                    onOpenAiTextFx = onOpenAiTextFx,
                    onRotateSelectedText = onRotateSelectedText,
                    onDuplicateSelectedText = onDuplicateSelectedText,
                    activeEffects = activeEffects,
                    onOpenFxAdjust = onOpenFxAdjust,
                    onOpenFxEnhance = onOpenFxEnhance,
                    onOpenFxPerspective = onOpenFxPerspective,
                    onOpenFxDispersion = onOpenFxDispersion,
                    onOpenFxReflection = onOpenFxReflection,
                    onOpenFxOptics = onOpenFxOptics,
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
                            SubActionButton(
                                action = act,
                                highlighted = highlightedToolId == act.id,
                            )
                        }
                    },
                )
            }
        }
    }
}

@Composable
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
    onOpenBrushes: () -> Unit,
    quickBrushes: List<BrushStyle>,
    rulerActive: Boolean,
    onToggleRuler: () -> Unit,
    onSelectBlur: () -> Unit,
    onOpenColorPicker: () -> Unit,
    onSelectShapeKind: (ShapeKind) -> Unit,
    onToggleShapeFilled: () -> Unit,
    onCycleGradient: () -> Unit,
    onSelectMode: (SelectMode) -> Unit,
    onOpenSymbols: () -> Unit,
    onOpenMyAssets: () -> Unit,
    onOpenAssetLibrary: () -> Unit,
    onOpenAiAssetGenerator: () -> Unit,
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
    onOpenParticles: () -> Unit,
    onOpenRig: () -> Unit,
    onOpenAnimationLab: () -> Unit,
    onOpenBeats: () -> Unit,
    onOpenPalettes: () -> Unit,
    onOpenStats: () -> Unit,
    onToggleHeatmap: () -> Unit,
    heatmapVisible: Boolean,
    onOpenFinishing: () -> Unit,
    onOpenActionBurst: () -> Unit,
    onOpenLoopChecker: () -> Unit,
    onOpenLayerCleanup: () -> Unit,
    onOpenStrokeCleanup: () -> Unit,
    onOpenCelShade: () -> Unit,
    onOpenCycleGuide: () -> Unit,
    onOpenSquash: () -> Unit,
    onOpenTransitions: () -> Unit,
    onOpenAiStudio: () -> Unit,
    onOpenScenes: () -> Unit,
    activeTextSubTab: TextSubTab,
    onOpenTextFonts: () -> Unit,
    onOpenTextStyles: () -> Unit,
    onOpenTextEffects: () -> Unit,
    onOpenTextMotion: () -> Unit,
    onOpenTextAnimation: () -> Unit,
    onOpenTextToAudio: () -> Unit,
    onOpenAiTextFx: () -> Unit,
    onRotateSelectedText: () -> Unit,
    onDuplicateSelectedText: () -> Unit,
    activeEffects: LayerEffectConfig,
    onOpenFxAdjust: () -> Unit,
    onOpenFxEnhance: () -> Unit,
    onOpenFxPerspective: () -> Unit,
    onOpenFxDispersion: () -> Unit,
    onOpenFxReflection: () -> Unit,
    onOpenFxOptics: () -> Unit,
): List<SubBarAction> = when (category) {
    BottomBarCategory.DRAW -> buildList {
        add(
            SubBarAction("draw_brushes", "Brushes", Icons.Rounded.Brush, false, accentTint = BrandPink) {
                onOpenBrushes()
            }
        )
        val shownBrushes = (listOf(brushStyle) + quickBrushes).distinct().ifEmpty {
            listOf(BrushStyle.PEN, BrushStyle.INK, BrushStyle.MARKER, BrushStyle.PENCIL, BrushStyle.AIRBRUSH, BrushStyle.GLOW)
        }.take(8)
        shownBrushes.forEach { b ->
            val icon = when (b.category) {
                com.example.data.model.BrushCategory.BASIC -> Icons.Rounded.Edit
                com.example.data.model.BrushCategory.CALLIGRAPHY -> Icons.Rounded.Create
                com.example.data.model.BrushCategory.PENCILS -> Icons.Rounded.Gesture
                com.example.data.model.BrushCategory.MARKERS -> Icons.Rounded.Brush
                com.example.data.model.BrushCategory.AIRBRUSH -> Icons.Rounded.BlurOn
                com.example.data.model.BrushCategory.LIGHT -> Icons.Rounded.Flare
                com.example.data.model.BrushCategory.PIXEL -> Icons.Rounded.GridOn
                else -> Icons.Rounded.AutoAwesome
            }
            add(
                SubBarAction(
                    id = "brush_${b.name.lowercase()}",
                    label = b.label,
                    icon = icon,
                    selected = activeTool == DrawingTool.DRAW && brushStyle == b,
                ) {
                    onSelectTool(DrawingTool.DRAW)
                    onSelectBrushStyle(b)
                }
            )
        }
        add(
            SubBarAction("draw_color", "Color", Icons.Rounded.Palette, false, swatchColor = Color(brushColorArgb)) {
                onOpenColorPicker()
            }
        )
        add(
            SubBarAction("draw_eraser", "Eraser", Icons.Rounded.AutoFixHigh, activeTool == DrawingTool.ERASER) {
                onSelectTool(DrawingTool.ERASER)
            }
        )
        add(
            SubBarAction(
                id = "draw_ruler",
                label = "Ruler",
                icon = Icons.Rounded.Straighten,
                selected = rulerActive,
                accentTint = if (rulerActive) OnionPrevBlue else null,
            ) {
                onToggleRuler()
            }
        )
        add(
            SubBarAction(
                id = "draw_blur",
                label = "Blur",
                icon = Icons.Rounded.BlurOn,
                selected = activeTool == DrawingTool.DRAW && brushStyle == com.example.data.model.BrushStyle.BLUR_BRUSH,
            ) {
                onSelectBlur()
            }
        )
        add(
            SubBarAction("draw_polish", "Polish", Icons.Rounded.AutoFixNormal, false) {
                onOpenStrokeCleanup()
            }
        )
        add(
            SubBarAction("draw_radial", "Wheel", Icons.Rounded.TouchApp, false) {
                onToggleRadialMenu()
            }
        )
    }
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
    )
    BottomBarCategory.TEXT -> listOf(
        SubBarAction("txt_add", "Add Text", Icons.Rounded.Add, false, accentTint = BrandPink) {
            onOpenText()
        },
        SubBarAction("txt_fonts", "Fonts", Icons.Rounded.FontDownload, activeTool == DrawingTool.TEXT && activeTextSubTab == TextSubTab.FONTS) {
            onOpenTextFonts()
        },
        SubBarAction("txt_styles", "Styles", Icons.Rounded.FormatBold, activeTool == DrawingTool.TEXT && activeTextSubTab == TextSubTab.STYLES) {
            onOpenTextStyles()
        },
        SubBarAction("txt_effects", "Effects", Icons.Rounded.AutoFixHigh, activeTool == DrawingTool.TEXT && activeTextSubTab == TextSubTab.EFFECTS) {
            onOpenTextEffects()
        },
        SubBarAction("txt_motion", "FX & Motion", Icons.Rounded.Tune, activeTool == DrawingTool.TEXT && activeTextSubTab == TextSubTab.MOTION) {
            onOpenTextMotion()
        },
        SubBarAction("txt_anim", "Animate", Icons.Rounded.Animation, false, accentTint = Color(0xFF00D4FF)) {
            onOpenTextAnimation()
        },
        SubBarAction("txt_tts", "Text→Audio", Icons.Rounded.RecordVoiceOver, false, accentTint = Color(0xFF06D6A0)) {
            onOpenTextToAudio()
        },
        SubBarAction("txt_ai_fx", "AI Text FX", Icons.Rounded.AutoAwesome, false, accentTint = BrandPink) {
            onOpenAiTextFx()
        },
        SubBarAction("txt_color", "Color", Icons.Rounded.Palette, false, swatchColor = Color(brushColorArgb)) {
            onOpenColorPicker()
        },
        SubBarAction("txt_rotate", "Rotate", Icons.Rounded.RotateRight, false) {
            onRotateSelectedText()
        },
        SubBarAction("txt_dup", "Duplicate", Icons.Rounded.ControlPointDuplicate, false) {
            onDuplicateSelectedText()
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
        SubBarAction("col_palettes", "Palettes", Icons.Rounded.LibraryAdd, false) {
            onOpenPalettes()
        },
    )
    BottomBarCategory.ASSET -> listOf(
        SubBarAction("asset_mine", "My Assets", Icons.Rounded.LibraryAdd, false) {
            onOpenMyAssets()
        },
        SubBarAction("asset_library", "Asset Library", Icons.Rounded.Widgets, false, accentTint = BrandPink) {
            onOpenAssetLibrary()
        },
        SubBarAction("asset_ai", "AI Generate", Icons.Rounded.AutoAwesome, false, accentTint = Color(0xFF00D4FF)) {
            onOpenAiAssetGenerator()
        },
        SubBarAction("asset_save", "Save Pose", Icons.Rounded.Add, false) {
            onOpenSymbols()
        },
    )
    BottomBarCategory.STAGE -> listOf(
        SubBarAction("stg_layers", "Layers", Icons.Rounded.Layers, activeTool == DrawingTool.LAYERS && !showLayerFxMode) {
            onOpenLayers()
        },
        SubBarAction("stg_rig", "Rig", Icons.Rounded.Timeline, false) {
            onOpenRig()
        },
        SubBarAction("stg_anim_lab", "Anim Lab", Icons.Rounded.AccessibilityNew, false) {
            onOpenAnimationLab()
        },
        SubBarAction("stg_onion", "Onion", ImageVector.vectorResource(R.drawable.ic_onion_skin), activeTool == DrawingTool.ONION) {
            onSelectTool(DrawingTool.ONION)
        },
        SubBarAction("stg_heatmap", "Heatmap", Icons.Rounded.Whatshot, heatmapVisible) {
            onToggleHeatmap()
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
        SubBarAction("stg_cycle", "Cycle", Icons.Rounded.DirectionsRun, false) {
            onOpenCycleGuide()
        },
        SubBarAction("stg_cleanup", "Cleanup", Icons.Rounded.CleaningServices, false) {
            onOpenLayerCleanup()
        },
    )
    BottomBarCategory.FX -> listOf(
        SubBarAction(
            id = "fx_adjust",
            label = "Adjust",
            icon = Icons.Rounded.Tune,
            selected = activeEffects.hasAdjust,
            accentTint = Color(0xFFFFB800),
        ) {
            onOpenFxAdjust()
        },
        SubBarAction(
            id = "fx_enhance",
            label = "Enhance",
            icon = Icons.Rounded.AutoAwesome,
            selected = activeEffects.hasEnhance,
            accentTint = Color(0xFFFFB800),
        ) {
            onOpenFxEnhance()
        },
        SubBarAction(
            id = "fx_perspective",
            label = "Perspective",
            icon = Icons.Rounded.Transform,
            selected = activeEffects.hasPerspective,
            accentTint = OnionPrevBlue,
        ) {
            onOpenFxPerspective()
        },
        SubBarAction(
            id = "fx_dispersion",
            label = "Disperse",
            icon = Icons.Rounded.Grain,
            selected = activeEffects.hasDispersion,
            accentTint = BrandPink,
        ) {
            onOpenFxDispersion()
        },
        SubBarAction(
            id = "fx_reflection",
            label = "Reflect",
            icon = Icons.Rounded.Flip,
            selected = activeEffects.hasReflection,
            accentTint = OnionPrevBlue,
        ) {
            onOpenFxReflection()
        },
        SubBarAction(
            id = "fx_optics",
            label = "Optics",
            icon = Icons.Rounded.BlurOn,
            selected = activeEffects.hasExtras || activeEffects.glowRadius > 0f || activeEffects.hasShadow,
        ) {
            onOpenFxOptics()
        },
        SubBarAction(
            id = "stg_fx",
            label = "Layer FX",
            icon = Icons.Rounded.Layers,
            selected = activeTool == DrawingTool.LAYERS && showLayerFxMode,
        ) {
            onOpenLayerFx()
        },
        SubBarAction("stg_look", "Look", Icons.Rounded.MovieFilter, false) {
            onOpenFinishing()
        },
        SubBarAction("stg_burst", "Burst", Icons.Rounded.Bolt, false) {
            onOpenActionBurst()
        },
        SubBarAction("stg_cel", "Cel Shade", Icons.Rounded.WbSunny, false) {
            onOpenCelShade()
        },
        SubBarAction("stg_particles", "Particles", Icons.Rounded.AutoFixHigh, false) {
            onOpenParticles()
        },
    )
    BottomBarCategory.TIMELINE -> listOf(
        SubBarAction("tl_scenes", "Scenes", Icons.Rounded.MovieFilter, false, accentTint = Color(0xFF00A6FF)) {
            onOpenScenes()
        },
        SubBarAction("tl_xsheet", "X-Sheet", Icons.Rounded.TableChart, false) {
            onOpenXSheet()
        },
        SubBarAction("tl_story", "Board", Icons.Rounded.GridOn, false) {
            onOpenStoryboard()
        },
        SubBarAction("tl_marker", "Marker", Icons.Rounded.Bookmark, false) {
            onOpenMarker()
        },
        SubBarAction("tl_beats", "Beats", Icons.Rounded.GraphicEq, false) {
            onOpenBeats()
        },
        SubBarAction("tl_tween", "Tween", Icons.Rounded.AutoGraph, false) {
            onOpenTween()
        },
        SubBarAction("tl_squash", "Squash", Icons.Rounded.Speed, false) {
            onOpenSquash()
        },
        SubBarAction("tl_transitions", "Trans FX", Icons.Rounded.MovieFilter, false) {
            onOpenTransitions()
        },
        SubBarAction("tl_ai", "AI Coach", Icons.Rounded.AutoAwesome, false, accentTint = BrandPink) {
            onOpenAiStudio()
        },
        SubBarAction("tl_motion", "Motion", Icons.Rounded.AutoAwesome, false) {
            onOpenMotionPath()
        },
        SubBarAction("tl_loop", "Loop", Icons.Rounded.Repeat, false) {
            onOpenLoopChecker()
        },
        SubBarAction("tl_cleanup", "Cleanup", Icons.Rounded.CleaningServices, false) {
            onOpenLayerCleanup()
        },
        SubBarAction("tl_stats", "Stats", Icons.Rounded.Analytics, false) {
            onOpenStats()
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
        SubBarAction("med_particles", "Weather", Icons.Rounded.AutoAwesome, false) {
            onOpenParticles()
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RootCategoryButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    swatchColor: Color? = null,
    highlighted: Boolean = false,
    testTag: String,
    onClick: () -> Unit,
) {
    val bg = if (selected) BrandPink.copy(alpha = 0.16f) else if (highlighted) OnionPrevBlue.copy(alpha = 0.16f) else Color.Transparent
    val tint = if (selected) BrandPink else if (highlighted) OnionPrevBlue else Color.White.copy(alpha = 0.88f)
    val borderColor by animateColorAsState(
        targetValue = if (highlighted) OnionPrevBlue else Color.Transparent,
        animationSpec = tween(220),
        label = "root_highlight_border",
    )
    val bringIntoView = remember { BringIntoViewRequester() }
    LaunchedEffect(highlighted) {
        if (highlighted) bringIntoView.bringIntoView()
    }
    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .widthIn(min = 58.dp)
            .bringIntoViewRequester(bringIntoView)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(width = if (highlighted) 2.dp else 0.dp, color = borderColor, shape = RoundedCornerShape(12.dp))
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
            fontWeight = if (selected || highlighted) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) BrandPink else if (highlighted) OnionPrevBlue else TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SubActionButton(
    action: SubBarAction,
    highlighted: Boolean = false,
) {
    val bg = when {
        action.selected -> BrandPink.copy(alpha = 0.20f)
        highlighted -> OnionPrevBlue.copy(alpha = 0.18f)
        else -> Color.Transparent
    }
    val tint = when {
        highlighted -> OnionPrevBlue
        action.accentTint != null -> action.accentTint
        action.selected -> BrandPink
        else -> Color.White.copy(alpha = 0.88f)
    }
    val borderColor by animateColorAsState(
        targetValue = if (highlighted) OnionPrevBlue else Color.Transparent,
        animationSpec = tween(220),
        label = "sub_highlight_border",
    )
    val bringIntoView = remember { BringIntoViewRequester() }
    LaunchedEffect(highlighted) {
        if (highlighted) bringIntoView.bringIntoView()
    }
    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .widthIn(min = 54.dp)
            .bringIntoViewRequester(bringIntoView)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(width = if (highlighted) 2.dp else 0.dp, color = borderColor, shape = RoundedCornerShape(12.dp))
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
            fontWeight = if (action.selected || highlighted) FontWeight.Bold else FontWeight.Medium,
            color = if (action.selected) BrandPink else if (highlighted) OnionPrevBlue else TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
