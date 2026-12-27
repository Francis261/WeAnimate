package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.BrushStyle
import com.example.data.model.DispersionStyle
import com.example.data.model.DrawingTool
import com.example.data.model.EnhancePreset
import com.example.data.model.FrameData
import com.example.data.model.KeyframeEasing
import com.example.data.model.LassoSelectionOp
import com.example.data.model.LayerData
import com.example.data.model.LayerEffectConfig
import com.example.data.model.LayerTransform
import com.example.data.model.NormalizedPoint
import com.example.data.model.ReflectionMode
import com.example.data.model.SavedFxPreset
import com.example.data.model.SelectMode
import com.example.data.model.StrokeElement
import com.example.data.model.VirtualControllerStore
import com.example.engine.CanvasRenderer
import com.example.engine.CreativeEffectsEngine
import com.example.engine.DrawingControllerManager
import com.example.engine.DrawingInputDispatcher
import com.example.engine.FxCrossLayerContext
import com.example.engine.FxHistogramData
import com.example.engine.FxIsolationEngine
import com.example.engine.FxMaskSettings
import com.example.engine.FxPreviewBuffers
import com.example.engine.FxViewMode
import com.example.engine.FxWorkspaceTool
import com.example.engine.LassoEngine
import com.example.engine.LassoSplitResult
import com.example.ui.components.vdc.VirtualControllerOverlayHost
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

private enum class FxColorPickerTarget {
    NONE,
    BRUSH_OR_FILL,
    GLOW,
    SHADOW,
}

enum class CreativeFxTab(val label: String, val icon: ImageVector) {
    ADJUST("Adjust", Icons.Rounded.Tune),
    ENHANCE("Enhance", Icons.Rounded.AutoAwesome),
    PERSPECTIVE("Perspective", Icons.Rounded.Transform),
    DISPERSION("Dispersion", Icons.Rounded.Grain),
    REFLECTION("Reflection", Icons.Rounded.Flip),
    MORE("More", Icons.Rounded.AutoFixHigh),
}

private data class FxSessionSnapshot(
    val frame: FrameData,
    val selectedIds: Set<String>,
    val polygons: List<List<NormalizedPoint>>,
    val paintStrokes: List<StrokeElement>,
    val didModifyElements: Boolean,
    val maskSettings: FxMaskSettings = FxMaskSettings(),
)

private val STUDIO_EMERALD = Color(0xFF00E5A3)
private val STUDIO_AMBER = Color(0xFFFFB800)

private val QUICK_GLOW_COLORS = listOf(
    0xFFFF1F71L,
    0xFF3E95FFL,
    0xFF00E5A3L,
    0xFFFFB800L,
    0xFF9C6BFFL,
    0xFFFFFFFFL,
)

private val QUICK_SHADOW_COLORS = listOf(
    0x99000000L,
    0x992D1B4EL,
    0x990F2D46L,
    0x99FF1F71L,
    0x88FFFFFFL,
)

private fun defaultCornerQuad(): List<NormalizedPoint> = listOf(
    NormalizedPoint(0f, 0f),
    NormalizedPoint(1f, 0f),
    NormalizedPoint(1f, 1f),
    NormalizedPoint(0f, 1f),
)

@Composable
fun CreativeFxStudioDialog(
    layer: LayerData,
    frameIndex: Int,
    frameCount: Int,
    canvasBackgroundArgb: Long,
    canvasAspectRatio: Float,
    selectedCount: Int,
    hasCopiedFx: Boolean,
    copiedFx: LayerEffectConfig? = null,
    savedPresets: List<SavedFxPreset>,
    initialTab: CreativeFxTab = CreativeFxTab.ADJUST,
    // Selection & isolation integration
    allLayers: List<LayerData> = emptyList(),
    activeLayerIndex: Int = 0,
    initialSelectedIds: Set<String> = emptySet(),
    initialLassoPolygon: List<NormalizedPoint> = emptyList(),
    initialLassoOp: LassoSelectionOp = LassoSelectionOp.REPLACE,
    resolvedTransform: LayerTransform = LayerTransform(),
    resolvedLayerTransformProvider: ((Int, Int) -> LayerTransform)? = null,
    initialBrushColorArgb: Long = 0xFFFF1F71L,
    initialBrushSizeNorm: Float = 0.018f,
    initialBrushStyle: BrushStyle = BrushStyle.PEN,
    initialBrushOpacity: Float = 1f,
    initialBrushStabilizer: Float = 0.25f,
    quickBrushes: List<BrushStyle> = emptyList(),
    trackerTags: List<com.example.data.model.BrushTrackerTag> = emptyList(),
    onSplitLassoInSession: ((FrameData, List<NormalizedPoint>, Set<String>, LassoSelectionOp, LayerTransform) -> LassoSplitResult)? = null,
    onCommitSession: ((
        workingFrame: FrameData,
        workingFx: LayerEffectConfig,
        selectedIds: Set<String>,
        selectionPolygons: List<List<NormalizedPoint>>,
        isolatedPaintStrokes: List<StrokeElement>,
        isolatedMode: Boolean,
        didModifyElements: Boolean,
        maskSettings: FxMaskSettings,
        keepBackupLayer: Boolean,
        crossLayerEnabled: Boolean,
        batchFrameRange: IntRange?,
        trackByTagId: String?,
        onDone: () -> Unit,
    ) -> Unit)? = null,
    onSaveLookToAssets: ((name: String, fx: LayerEffectConfig, defaultTagName: String?) -> Unit)? = null,
    // Legacy & layer-wide controls
    onUpdateEffects: ((LayerEffectConfig) -> LayerEffectConfig) -> Unit,
    onResetEffects: () -> Unit,
    onCopyFx: () -> Unit,
    onPasteFx: () -> Unit,
    onApplyFxToAllLayers: () -> Unit,
    onSavePreset: (name: String, fx: LayerEffectConfig) -> Unit,
    onDeletePreset: (presetId: String) -> Unit,
    onApplyPreset: (SavedFxPreset) -> Unit,
    onJumpToFrame: (Int) -> Unit,
    onSetKeyframe: (frameIndex: Int, fx: LayerEffectConfig, easing: KeyframeEasing) -> Unit,
    onRemoveKeyframe: (frameIndex: Int) -> Unit,
    onClearKeyframes: () -> Unit,
    onBakePerspectiveSelection: (tiltX: Float, tiltY: Float, skewXDeg: Float, skewYDeg: Float) -> Unit,
    onBakeCornerPerspectiveSelection: (cornersNorm: List<NormalizedPoint>) -> Unit,
    onBakeDispersionSelection: (LayerEffectConfig) -> Unit,
    onBakeReflectionSelection: (LayerEffectConfig) -> Unit,
    savedPalette: List<Long> = emptyList(),
    onSaveToPalette: (Long) -> Unit = {},
    onRemoveFromPalette: (Long) -> Unit = {},
    virtualControllerManager: DrawingControllerManager? = null,
    virtualControllerStore: VirtualControllerStore? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val initialFrame = remember(layer.id, frameIndex) {
        layer.frames.getOrNull(frameIndex) ?: FrameData()
    }
    val initialHasSelection = initialSelectedIds.isNotEmpty() || initialLassoPolygon.size >= 3
    val resolvedLayerFx = CreativeEffectsEngine.resolveLayerEffectsAtFrame(layer, frameIndex)

    val initialMatchingLayerCount = remember(allLayers, frameIndex, initialSelectedIds) {
        if (allLayers.size <= 1 || initialSelectedIds.isEmpty()) 1
        else allLayers.count { l ->
            l.isVisible && !l.isLocked &&
                (l.frames.getOrNull(frameIndex)?.elements?.any { it.id in initialSelectedIds } == true)
        }.coerceAtLeast(1)
    }
    var crossLayerEnabled by remember(layer.id, frameIndex) {
        mutableStateOf(initialMatchingLayerCount > 1)
    }

    // Non-destructive working session state (never mutates main canvas until Apply!)
    var workingFrame by remember(layer.id, frameIndex) { mutableStateOf(initialFrame) }
    var workingSelectedIds by remember(layer.id, frameIndex) {
        if (initialMatchingLayerCount > 1) {
            mutableStateOf(initialSelectedIds)
        } else {
            val layerIds = initialFrame.elements.map { it.id }.toSet()
            mutableStateOf(initialSelectedIds.filter { it in layerIds }.toSet().ifEmpty { initialSelectedIds })
        }
    }
    var workingPolygons by remember(layer.id, frameIndex) {
        mutableStateOf(if (initialLassoPolygon.size >= 3) listOf(initialLassoPolygon) else emptyList())
    }
    var isolatedPaintStrokes by remember(layer.id, frameIndex) { mutableStateOf<List<StrokeElement>>(emptyList()) }
    var didModifyElements by remember(layer.id, frameIndex) { mutableStateOf(false) }
    var maskSettings by remember(layer.id, frameIndex) { mutableStateOf(FxMaskSettings()) }

    // Backup layer, batch frame-range & invisible brush tracker tag options
    var keepBackupLayer by remember { mutableStateOf(false) }
    var batchRangeEnabled by remember { mutableStateOf(false) }
    var batchStartFrame by remember(frameIndex) { mutableStateOf(frameIndex) }
    var batchEndFrame by remember(frameIndex, frameCount) { mutableStateOf((frameIndex + 2).coerceAtMost((frameCount - 1).coerceAtLeast(0))) }
    val detectedTagId = remember(workingFrame, workingSelectedIds) {
        FxIsolationEngine.detectCommonTrackerTagId(workingFrame, workingSelectedIds)
    }
    val detectedTag = remember(trackerTags, detectedTagId) {
        trackerTags.firstOrNull { it.id == detectedTagId }
    }
    var trackByTagEnabled by remember(detectedTagId) { mutableStateOf(detectedTagId != null) }
    var saveToAssetsChecked by remember { mutableStateOf(false) }

    // FX config starts fresh when isolating a selection (loading existing live tag FX if tracked!)
    var workingFx by remember(layer.id, frameIndex) {
        val initTagId = FxIsolationEngine.detectCommonTrackerTagId(initialFrame, initialSelectedIds)
        val liveTagFx = initTagId?.let { FxIsolationEngine.resolveTagEffectAtFrame(layer, it, frameIndex) }
        mutableStateOf(
            when {
                liveTagFx != null -> liveTagFx
                initialHasSelection -> LayerEffectConfig()
                else -> resolvedLayerFx
            }
        )
    }

    // Isolation & visibility controls
    var isolationEnabled by remember(layer.id, frameIndex) { mutableStateOf(initialHasSelection) }
    var viewMode by remember(layer.id, frameIndex) {
        mutableStateOf(if (initialHasSelection) FxViewMode.ISOLATED_ONION else FxViewMode.FULL_DRAWING)
    }
    var onionOpacity by remember { mutableFloatStateOf(0.30f) }
    var showSelectionOutline by remember { mutableStateOf(true) }
    var activeTool by remember { mutableStateOf(FxWorkspaceTool.VIEW) }
    var lassoOp by remember { mutableStateOf(initialLassoOp) }
    var brushColorArgb by remember { mutableStateOf(initialBrushColorArgb) }
    var brushSizeNorm by remember { mutableFloatStateOf(initialBrushSizeNorm.coerceIn(0.004f, 0.08f)) }
    var brushStyle by remember { mutableStateOf(initialBrushStyle) }
    var brushOpacity by remember { mutableFloatStateOf(initialBrushOpacity.coerceIn(0.05f, 1f)) }
    var brushStabilizer by remember { mutableFloatStateOf(initialBrushStabilizer.coerceIn(0f, 1f)) }
    var fillTolerance by remember { mutableIntStateOf(48) }
    var colorPickerTarget by remember { mutableStateOf(FxColorPickerTarget.NONE) }
    var isCommitting by remember { mutableStateOf(false) }

    // Preview zoom & pan
    var previewZoom by remember { mutableFloatStateOf(1f) }
    var previewPanX by remember { mutableFloatStateOf(0f) }
    var previewPanY by remember { mutableFloatStateOf(0f) }

    // Session undo & redo stacks for lasso / box / tap / paint / fill / erase / move / mask edits
    val undoStack = remember(layer.id, frameIndex) { mutableStateListOf<FxSessionSnapshot>() }
    val redoStack = remember(layer.id, frameIndex) { mutableStateListOf<FxSessionSnapshot>() }
    fun currentSnapshot(): FxSessionSnapshot = FxSessionSnapshot(
        frame = workingFrame,
        selectedIds = workingSelectedIds,
        polygons = workingPolygons,
        paintStrokes = isolatedPaintStrokes,
        didModifyElements = didModifyElements,
        maskSettings = maskSettings,
    )
    fun applySnapshot(snap: FxSessionSnapshot) {
        workingFrame = snap.frame
        workingSelectedIds = snap.selectedIds
        workingPolygons = snap.polygons
        isolatedPaintStrokes = snap.paintStrokes
        didModifyElements = snap.didModifyElements
        maskSettings = snap.maskSettings
    }
    fun pushUndoSnapshot() {
        undoStack.add(currentSnapshot())
        if (undoStack.size > 30) undoStack.removeAt(0)
        redoStack.clear()
    }
    fun performSessionUndo() {
        if (undoStack.isNotEmpty()) {
            redoStack.add(currentSnapshot())
            applySnapshot(undoStack.removeAt(undoStack.lastIndex))
        }
    }
    fun performSessionRedo() {
        if (redoStack.isNotEmpty()) {
            undoStack.add(currentSnapshot())
            applySnapshot(redoStack.removeAt(redoStack.lastIndex))
        }
    }

    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var splitFraction by remember { mutableFloatStateOf(0f) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var presetNameDraft by remember { mutableStateOf("") }
    var keyEasing by remember { mutableStateOf(KeyframeEasing.SMOOTH) }

    var cornerQuad by remember { mutableStateOf(defaultCornerQuad()) }
    var cornersCustomized by remember { mutableStateOf(false) }

    val sortedKeys = remember(layer.effectKeyframes) { layer.effectKeyframes.sortedBy { it.frameIndex } }
    val hasKeyAtCurrent = sortedKeys.any { it.frameIndex == frameIndex }
    val hasSelection = workingSelectedIds.isNotEmpty() || workingPolygons.any { it.size >= 3 }
    val effectiveIsolated = isolationEnabled && hasSelection
    val effectiveSelectedCount = if (workingSelectedIds.isNotEmpty()) workingSelectedIds.size else if (workingPolygons.isNotEmpty()) 1 else 0
    val previewAspect = canvasAspectRatio.coerceIn(0.6f, 2.0f)

    // Keep workingFx synced when user jumps frames without isolation active
    LaunchedEffect(frameIndex, sortedKeys) {
        sortedKeys.firstOrNull { it.frameIndex == frameIndex }?.let { keyEasing = it.easing }
        if (!effectiveIsolated) {
            workingFx = CreativeEffectsEngine.resolveLayerEffectsAtFrame(layer, frameIndex)
        }
    }

    // Unified FX update wrapper: non-destructive in isolated session, instant live preview everywhere
    val applyFxUpdate: ((LayerEffectConfig) -> LayerEffectConfig) -> Unit = { transform ->
        val next = transform(workingFx)
        workingFx = next
        if (!effectiveIsolated && onCommitSession == null) {
            onUpdateEffects(transform)
        }
    }

    // Compute selection bounds in canvas-normalized space for marching-ants box fallback
    val selectionBoundsNorm = remember(workingFrame, workingSelectedIds, workingPolygons, resolvedTransform) {
        FxIsolationEngine.computeSelectionBoundsCanvasNorm(
            frame = workingFrame,
            selectedIds = workingSelectedIds,
            layerTransform = resolvedTransform,
            lassoPolygons = workingPolygons,
        )
    }

    // Eligible visible unlocked layers for Cross-Layer Isolation
    val crossLayerContexts = remember(
        allLayers,
        activeLayerIndex,
        workingFrame,
        frameIndex,
        resolvedTransform,
        crossLayerEnabled,
        workingSelectedIds,
    ) {
        if (!crossLayerEnabled || allLayers.size <= 1) return@remember emptyList()
        allLayers.mapIndexedNotNull { idx, l ->
            if (!l.isVisible || l.isLocked) return@mapIndexedNotNull null
            val fr = if (idx == activeLayerIndex) workingFrame else (l.frames.getOrNull(frameIndex) ?: return@mapIndexedNotNull null)
            val t = if (idx == activeLayerIndex) resolvedTransform else (resolvedLayerTransformProvider?.invoke(idx, frameIndex) ?: LayerTransform())
            if (idx == activeLayerIndex || fr.elements.any { it.id in workingSelectedIds }) {
                FxCrossLayerContext(layerIndex = idx, layer = l, frame = fr, transform = t)
            } else null
        }
    }
    val canCrossLayer = allLayers.count { it.isVisible && !it.isLocked } > 1 && workingSelectedIds.isNotEmpty()

    // Separate 3-buffer rendering (unselected onion reference + selected original + isolated live FX + RGB/Luma histogram)
    var previewBuffers by remember { mutableStateOf<FxPreviewBuffers?>(null) }
    DisposableEffect(Unit) {
        onDispose { previewBuffers?.recycleAll() }
    }
    val handleEyedropperSample: (NormalizedPoint) -> Unit = { pt ->
        val sampled = FxIsolationEngine.sampleBitmapColorAt(
            bitmap = previewBuffers?.overlayCompositeBitmap,
            canvasNorm = pt,
            fallbackArgb = canvasBackgroundArgb,
        )
        brushColorArgb = sampled
    }
    LaunchedEffect(
        layer.id,
        workingFrame,
        frameIndex,
        resolvedTransform,
        workingSelectedIds,
        workingPolygons,
        isolatedPaintStrokes,
        workingFx,
        effectiveIsolated,
        canvasBackgroundArgb,
        previewAspect,
        viewMode,
        onionOpacity,
        splitFraction,
        maskSettings,
        crossLayerContexts,
    ) {
        val rendered = withContext(Dispatchers.Default) {
            val baseW = 540
            val baseH = (baseW / previewAspect).roundToInt().coerceIn(260, 720)
            FxIsolationEngine.renderPreviewBuffers(
                layer = layer,
                workingFrame = workingFrame,
                frameIndex = frameIndex,
                resolvedTransform = resolvedTransform,
                selectedIds = workingSelectedIds,
                selectionMaskPolygons = workingPolygons,
                isolatedPaintStrokes = isolatedPaintStrokes,
                activeFx = workingFx,
                isolationActive = effectiveIsolated,
                width = baseW,
                height = baseH,
                canvasBackgroundArgb = canvasBackgroundArgb,
                viewMode = viewMode,
                onionOpacity = onionOpacity,
                splitFraction = splitFraction,
                maskSettings = maskSettings,
                extraLayers = crossLayerContexts,
            )
        }
        val old = previewBuffers
        previewBuffers = rendered
        old?.recycleAll()
    }

    // Selection actions inside FX Studio
    val handleLassoComplete: (List<NormalizedPoint>) -> Unit = { polygon ->
        if (polygon.size >= 3) {
            pushUndoSnapshot()
            val splitter = onSplitLassoInSession
            val result = if (splitter != null) {
                splitter(workingFrame, polygon, workingSelectedIds, lassoOp, resolvedTransform)
            } else {
                FxIsolationEngine.splitAndCombineFrameSelection(
                    frame = workingFrame,
                    polygon = polygon,
                    existingSelectedIds = workingSelectedIds,
                    op = lassoOp,
                    overrideTransform = resolvedTransform,
                    rasterCutoutDir = null,
                )
            }
            if (result.didSplit) {
                workingFrame = workingFrame.copy(elements = result.updatedElements)
                didModifyElements = true
            }
            workingSelectedIds = result.selectedIds
            workingPolygons = if (result.selectedIds.isNotEmpty()) {
                FxIsolationEngine.combinePolygons(workingPolygons, polygon, lassoOp)
            } else {
                if (lassoOp == LassoSelectionOp.REPLACE) listOf(polygon) else emptyList()
            }
            if (workingSelectedIds.isNotEmpty() || workingPolygons.isNotEmpty()) {
                isolationEnabled = true
                if (viewMode == FxViewMode.FULL_DRAWING && !initialHasSelection) {
                    viewMode = FxViewMode.ISOLATED_ONION
                }
            }
        }
    }

    val handleTapPickElement: (NormalizedPoint) -> Unit = { canvasPt ->
        val hit = CanvasRenderer.findElementAt(
            frame = workingFrame,
            normX = canvasPt.x,
            normY = canvasPt.y,
            overrideTransform = resolvedTransform,
        )
        if (hit != null) {
            pushUndoSnapshot()
            val next = FxIsolationEngine.combineSelectedIds(workingSelectedIds, setOf(hit.id), lassoOp)
            workingSelectedIds = next
            workingPolygons = emptyList() // Exact outline wraps selected element bounds
            if (next.isNotEmpty()) {
                isolationEnabled = true
            }
        } else if (lassoOp == LassoSelectionOp.REPLACE && workingSelectedIds.isNotEmpty()) {
            pushUndoSnapshot()
            workingSelectedIds = emptySet()
            workingPolygons = emptyList()
        }
    }

    val handlePaintComplete: (List<NormalizedPoint>, Boolean) -> Unit = { canvasPts, isEraser ->
        if (canvasPts.isNotEmpty()) {
            pushUndoSnapshot()
            val rawLocal = canvasPts.map { FxIsolationEngine.canvasNormToLayerLocal(it, resolvedTransform) }
            val localPts = if (brushStabilizer > 0.05f && rawLocal.size >= 3) {
                val lapIters = (brushStabilizer * 4f).roundToInt().coerceIn(1, 4)
                val chaikin = if (brushStabilizer > 0.45f) 1 else 0
                LassoEngine.smoothLassoPoints(rawLocal, laplacianIterations = lapIters, chaikinPasses = chaikin, closed = false)
            } else {
                rawLocal
            }
            val stroke = StrokeElement(
                id = UUID.randomUUID().toString(),
                points = localPts,
                colorArgb = if (isEraser) 0xFFFFFFFFL else brushColorArgb,
                strokeWidthNorm = brushSizeNorm,
                opacity = brushOpacity.coerceIn(0.05f, 1f),
                brushStyle = if (isEraser) BrushStyle.PEN else brushStyle,
                isEraser = isEraser,
                groupId = if (isEraser) FxIsolationEngine.FX_ISO_ERASER_GROUP else FxIsolationEngine.FX_ISO_PAINT_GROUP,
            )
            isolatedPaintStrokes = isolatedPaintStrokes + stroke
        }
    }

    val handlePaintFillTap: (NormalizedPoint) -> Unit = { tapCanvasPt ->
        scope.launch {
            val fillDir = File(context.cacheDir, "fx_fills")
            val snapFrame = workingFrame
            val snapStrokes = isolatedPaintStrokes
            val snapPolys = if (effectiveIsolated) workingPolygons else emptyList()
            val fillEl = withContext(Dispatchers.Default) {
                FxIsolationEngine.floodFillWorkingFrameToElement(
                    layer = layer,
                    workingFrame = snapFrame,
                    existingPaintStrokes = snapStrokes,
                    frameIndex = frameIndex,
                    resolvedTransform = resolvedTransform,
                    tapCanvasNorm = tapCanvasPt,
                    fillColorArgb = brushColorArgb,
                    opacity = brushOpacity,
                    canvasBackgroundArgb = canvasBackgroundArgb,
                    selectionMaskPolygons = snapPolys,
                    outputDir = fillDir,
                    aspectRatio = previewAspect,
                    tolerance = fillTolerance,
                )
            }
            if (fillEl != null) {
                pushUndoSnapshot()
                isolatedPaintStrokes = isolatedPaintStrokes + fillEl
            }
        }
    }

    var moveUndoRecorded by remember { mutableStateOf(false) }
    val handleMoveDelta: (Float, Float, Boolean) -> Unit = { dx, dy, finished ->
        if (finished) {
            moveUndoRecorded = false
        } else if ((dx != 0f || dy != 0f) && workingSelectedIds.isNotEmpty()) {
            if (!moveUndoRecorded) {
                pushUndoSnapshot()
                moveUndoRecorded = true
            }
            workingFrame = FxIsolationEngine.translateSelection(
                frame = workingFrame,
                selectedIds = workingSelectedIds,
                dxCanvas = dx,
                dyCanvas = dy,
                layerTransform = resolvedTransform,
            )
            workingPolygons = workingPolygons.map { poly ->
                poly.map { pt -> pt.copy(x = pt.x + dx, y = pt.y + dy) }
            }
            didModifyElements = true
        }
    }

    val handleRevertAll = {
        cornerQuad = defaultCornerQuad()
        cornersCustomized = false
        workingFx = LayerEffectConfig()
        isolatedPaintStrokes = emptyList()
        maskSettings = FxMaskSettings()
        if (didModifyElements) {
            workingFrame = initialFrame
            didModifyElements = false
        }
        workingSelectedIds = initialSelectedIds
        workingPolygons = if (initialLassoPolygon.size >= 3) listOf(initialLassoPolygon) else emptyList()
        undoStack.clear()
        redoStack.clear()
        redoStack.clear()
        if (!effectiveIsolated) onResetEffects()
    }

    val handleApplyCommit = {
        val commitFn = onCommitSession
        if (commitFn != null) {
            isCommitting = true
            val rangeOrNull = if (batchRangeEnabled && frameCount > 1) {
                val lo = minOf(batchStartFrame, batchEndFrame).coerceIn(0, (frameCount - 1).coerceAtLeast(0))
                val hi = maxOf(batchStartFrame, batchEndFrame).coerceIn(0, (frameCount - 1).coerceAtLeast(0))
                lo..hi
            } else null
            val activeTrackTag = if (trackByTagEnabled && detectedTagId != null) detectedTagId else null
            commitFn(
                workingFrame,
                workingFx,
                workingSelectedIds,
                workingPolygons,
                isolatedPaintStrokes,
                effectiveIsolated,
                didModifyElements,
                maskSettings,
                keepBackupLayer,
                crossLayerEnabled && canCrossLayer,
                rangeOrNull,
                activeTrackTag,
            ) {
                isCommitting = false
                onDismiss()
            }
        } else {
            onUpdateEffects { workingFx }
            onDismiss()
        }
    }

    if (showSavePresetDialog) {
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            containerColor = StudioSurface,
            title = {
                Text(
                    if (saveToAssetsChecked) "Save FX Look to Assets" else "Save FX Preset",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (saveToAssetsChecked)
                            "Saves this look inside your Asset Library's FX Looks tab so you can reuse it on any layer or tagged part."
                        else
                            "Save your current Adjust, Enhance, Perspective, Dispersion & Reflection look to reuse across layers and projects.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    OutlinedTextField(
                        value = presetNameDraft,
                        onValueChange = { presetNameDraft = it.take(28) },
                        label = { Text("Look / Preset Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("fx_preset_name_input"),
                    )
                    if (onSaveLookToAssets != null) {
                        FxMiniChip(
                            label = if (saveToAssetsChecked) "In Asset Library: ON" else "Also Save to Assets",
                            icon = Icons.Rounded.BookmarkAdd,
                            tint = STUDIO_EMERALD,
                            enabled = true,
                            tag = "fx_save_to_assets_toggle",
                            onClick = { saveToAssetsChecked = !saveToAssetsChecked },
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = presetNameDraft.trim().isNotEmpty(),
                    onClick = {
                        val cleanName = presetNameDraft.trim()
                        if (saveToAssetsChecked && onSaveLookToAssets != null) {
                            onSaveLookToAssets(cleanName, workingFx, detectedTag?.name)
                        } else {
                            onSavePreset(cleanName, workingFx)
                        }
                        presetNameDraft = ""
                        saveToAssetsChecked = false
                        showSavePresetDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = if (saveToAssetsChecked) STUDIO_EMERALD else BrandPink, contentColor = if (saveToAssetsChecked) Color(0xFF0A1612) else Color.White),
                    modifier = Modifier.testTag("fx_preset_save_confirm"),
                ) {
                    Text(if (saveToAssetsChecked) "Save to Assets" else "Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
        )
    }

    Dialog(
        onDismissRequest = { if (!isCommitting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .padding(horizontal = 8.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            val isWide = maxWidth >= 640.dp
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = if (isWide) 980.dp else 580.dp)
                    .heightIn(max = if (isWide) 700.dp else 860.dp)
                    .testTag("creative_fx_studio_dialog"),
                shape = RoundedCornerShape(22.dp),
                color = StudioSurface,
                border = BorderStroke(1.dp, if (effectiveIsolated) STUDIO_EMERALD.copy(alpha = 0.5f) else StudioOutline),
                shadowElevation = 24.dp,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 7.dp, bottom = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = (if (effectiveIsolated) STUDIO_EMERALD else STUDIO_AMBER).copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, (if (effectiveIsolated) STUDIO_EMERALD else STUDIO_AMBER).copy(alpha = 0.45f)),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = null,
                                tint = if (effectiveIsolated) STUDIO_EMERALD else STUDIO_AMBER,
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(18.dp),
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Adjust & FX Studio",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = when {
                                    effectiveIsolated -> "${layer.name} · Isolated ($effectiveSelectedCount) · F${frameIndex + 1}"
                                    hasSelection -> "${layer.name} · Selection unlocked · F${frameIndex + 1}"
                                    else -> "Layer: ${layer.name} · F${frameIndex + 1}/$frameCount"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (effectiveIsolated) STUDIO_EMERALD else TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        val compareLabel = when {
                            splitFraction <= 0.03f -> "Wipe"
                            splitFraction >= 0.97f -> "After"
                            else -> "Before"
                        }
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = if (splitFraction > 0.03f) OnionPrevBlue.copy(alpha = 0.25f) else StudioSurfaceHigh,
                            border = BorderStroke(1.dp, if (splitFraction > 0.03f) OnionPrevBlue else StudioOutlineSubtle),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(9.dp))
                                .clickable {
                                    activeTool = FxWorkspaceTool.VIEW
                                    splitFraction = when {
                                        splitFraction <= 0.03f -> 0.5f
                                        splitFraction < 0.97f -> 1f
                                        else -> 0f
                                    }
                                }
                                .testTag("fx_compare_toggle"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Compare,
                                    contentDescription = "Cycle compare split wipe",
                                    tint = if (splitFraction > 0.03f) OnionPrevBlue else TextSecondary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = compareLabel,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (splitFraction > 0.03f) OnionPrevBlue else TextSecondary,
                                )
                            }
                        }
                        if (virtualControllerManager != null && virtualControllerStore != null) {
                            val vdcOn = virtualControllerStore.enabled
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = if (vdcOn) STUDIO_EMERALD.copy(alpha = 0.22f) else StudioSurfaceHigh,
                                border = BorderStroke(1.dp, if (vdcOn) STUDIO_EMERALD else StudioOutlineSubtle),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable { virtualControllerManager.setEnabled(!vdcOn) }
                                    .testTag("fx_vdc_toggle_btn"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SportsEsports,
                                    contentDescription = if (vdcOn) "Hide Drawing Controller" else "Show Drawing Controller",
                                    tint = if (vdcOn) STUDIO_EMERALD else TextSecondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp).size(18.dp),
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                        }
                        IconButton(
                            onClick = { if (!isCommitting) onDismiss() },
                            modifier = Modifier.testTag("fx_studio_close"),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancel and close FX Studio", tint = TextPrimary)
                        }
                    }

                    // Preset & Copy/Paste Bar
                    FxPresetClipboardBar(
                        hasCopiedFx = hasCopiedFx,
                        savedPresets = savedPresets,
                        onCopy = onCopyFx,
                        onPaste = {
                            if (copiedFx != null) {
                                workingFx = copiedFx
                            }
                            if (!effectiveIsolated) {
                                onPasteFx()
                            }
                        },
                        onApplyAll = onApplyFxToAllLayers,
                        onOpenSave = {
                            saveToAssetsChecked = false
                            showSavePresetDialog = true
                        },
                        onOpenSaveToAssets = if (onSaveLookToAssets != null) {
                            {
                                saveToAssetsChecked = true
                                showSavePresetDialog = true
                            }
                        } else null,
                        onApplyPreset = { preset ->
                            workingFx = preset.effects
                            if (!effectiveIsolated) onApplyPreset(preset)
                        },
                        onDeletePreset = onDeletePreset,
                    )

                    // Animated FX Keyframe Bar (shown for full-layer non-destructive FX)
                    if (!effectiveIsolated) {
                        FxKeyframeBar(
                            frameIndex = frameIndex,
                            frameCount = frameCount,
                            sortedKeys = sortedKeys,
                            hasKeyAtCurrent = hasKeyAtCurrent,
                            currentEasing = keyEasing,
                            onCycleEasing = {
                                val order = KeyframeEasing.entries
                                val next = order[(order.indexOf(keyEasing) + 1) % order.size]
                                keyEasing = next
                                if (hasKeyAtCurrent) onSetKeyframe(frameIndex, workingFx, next)
                            },
                            onToggleKey = {
                                if (hasKeyAtCurrent) onRemoveKeyframe(frameIndex)
                                else onSetKeyframe(frameIndex, workingFx, keyEasing)
                            },
                            onJumpToFrame = onJumpToFrame,
                            onClearAll = onClearKeyframes,
                        )
                    }

                    // Perspective 4-corner handlers
                    val cornerOverlayActive = activeTab == CreativeFxTab.PERSPECTIVE && splitFraction <= 0.03f
                    val onCornerDrag: (Int, NormalizedPoint) -> Unit = { idx, np ->
                        val next = cornerQuad.toMutableList()
                        next[idx] = np
                        cornerQuad = next
                        cornersCustomized = true
                        val est = CreativeEffectsEngine.estimateTiltSkewFromCorners(next)
                        applyFxUpdate {
                            it.copy(
                                perspectiveTiltX = est[0],
                                perspectiveTiltY = est[1],
                                skewXDeg = est[2],
                                skewYDeg = est[3],
                            )
                        }
                    }
                    val onResetCorners = {
                        cornerQuad = defaultCornerQuad()
                        cornersCustomized = false
                        applyFxUpdate {
                            it.copy(perspectiveTiltX = 0f, perspectiveTiltY = 0f, skewXDeg = 0f, skewYDeg = 0f)
                        }
                    }

                    val isolationPanelComposable: @Composable () -> Unit = {
                        FxIsolationViewPanel(
                            hasSelection = hasSelection,
                            selectedCount = effectiveSelectedCount,
                            isolationEnabled = isolationEnabled,
                            viewMode = viewMode,
                            onionOpacity = onionOpacity,
                            showSelectionOutline = showSelectionOutline,
                            maskSettings = maskSettings,
                            canCrossLayer = canCrossLayer,
                            crossLayerEnabled = crossLayerEnabled && canCrossLayer,
                            crossLayerCount = crossLayerContexts.size.coerceAtLeast(1),
                            onToggleIsolation = { isolationEnabled = !isolationEnabled },
                            onSelectViewMode = { viewMode = it },
                            onOnionOpacityChange = { onionOpacity = FxIsolationEngine.clampOnionOpacity(it) },
                            onToggleOutline = { showSelectionOutline = !showSelectionOutline },
                            onInvertSelection = {
                                pushUndoSnapshot()
                                if (workingPolygons.isNotEmpty()) {
                                    maskSettings = maskSettings.copy(invertMask = !maskSettings.invertMask)
                                } else {
                                    val inverted = FxIsolationEngine.invertSelectedIds(workingFrame, workingSelectedIds)
                                    workingSelectedIds = inverted
                                }
                            },
                            onUpdateMaskSettings = { maskSettings = it },
                            onToggleCrossLayer = { crossLayerEnabled = !crossLayerEnabled },
                            onReselect = {
                                showSelectionOutline = true
                                activeTool = FxWorkspaceTool.LASSO
                            },
                            onClearSelection = {
                                pushUndoSnapshot()
                                workingSelectedIds = emptySet()
                                workingPolygons = emptyList()
                                maskSettings = FxMaskSettings()
                                isolationEnabled = false
                                viewMode = FxViewMode.FULL_DRAWING
                            },
                        )
                    }

                    val toolBarComposable: @Composable () -> Unit = {
                        FxWorkspaceToolBar(
                            activeTool = activeTool,
                            lassoOp = lassoOp,
                            hasSelection = hasSelection,
                            canUndoSession = undoStack.isNotEmpty(),
                            canRedoSession = redoStack.isNotEmpty(),
                            brushColorArgb = brushColorArgb,
                            brushSizeNorm = brushSizeNorm,
                            brushStyle = brushStyle,
                            brushOpacity = brushOpacity,
                            brushStabilizer = brushStabilizer,
                            fillTolerance = fillTolerance,
                            quickBrushes = quickBrushes,
                            zoom = previewZoom,
                            onSelectTool = { activeTool = it },
                            onChangeLassoOp = { lassoOp = it },
                            onSelectBrushColor = { brushColorArgb = it },
                            onOpenColorPicker = { colorPickerTarget = FxColorPickerTarget.BRUSH_OR_FILL },
                            onChangeBrushSize = { brushSizeNorm = it },
                            onSelectBrushStyle = { brushStyle = it },
                            onChangeBrushOpacity = { brushOpacity = it },
                            onChangeBrushStabilizer = { brushStabilizer = it },
                            onChangeFillTolerance = { fillTolerance = it },
                            onUndoSession = { performSessionUndo() },
                            onRedoSession = { performSessionRedo() },
                            onResetZoom = {
                                previewZoom = 1f
                                previewPanX = 0f
                                previewPanY = 0f
                            },
                        )
                    }

                    val stageComposable: @Composable (Modifier) -> Unit = { mod ->
                        FxInteractiveStage(
                            compositeBitmap = previewBuffers?.overlayCompositeBitmap,
                            aspectRatio = previewAspect,
                            activeTool = activeTool,
                            lassoOp = lassoOp,
                            viewMode = viewMode,
                            onionOpacity = onionOpacity,
                            isolationEnabled = effectiveIsolated,
                            hasSelection = hasSelection,
                            showSelectionOutline = showSelectionOutline,
                            selectionPolygons = workingPolygons,
                            selectionBoundsNorm = selectionBoundsNorm,
                            splitFraction = splitFraction,
                            onSplitChange = { splitFraction = it },
                            showCornerHandles = cornerOverlayActive,
                            cornerQuad = cornerQuad,
                            onCornerDrag = onCornerDrag,
                            brushColorArgb = brushColorArgb,
                            brushSizeNorm = brushSizeNorm,
                            brushOpacity = brushOpacity,
                            zoom = previewZoom,
                            panX = previewPanX,
                            panY = previewPanY,
                            onZoomPanChange = { z, px, py ->
                                previewZoom = z
                                previewPanX = px
                                previewPanY = py
                            },
                            onLassoComplete = handleLassoComplete,
                            onTapPickElement = handleTapPickElement,
                            onPaintFillTap = handlePaintFillTap,
                            onEyedropperSample = handleEyedropperSample,
                            onPaintStrokeComplete = handlePaintComplete,
                            onMoveSelectionDelta = handleMoveDelta,
                            virtualControllerManager = virtualControllerManager,
                            virtualControllerStore = virtualControllerStore,
                            modifier = mod,
                        )
                    }

                    if (isWide) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(0.52f)
                                    .fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                isolationPanelComposable()
                                stageComposable(Modifier.weight(1f).fillMaxWidth())
                                toolBarComposable()
                            }
                            Column(
                                modifier = Modifier
                                    .weight(0.48f)
                                    .fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                FxTabBar(activeTab = activeTab, fx = workingFx, onSelect = { activeTab = it })
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState()),
                                ) {
                                    FxTabControls(
                                        activeTab = activeTab,
                                        fx = workingFx,
                                        histogram = previewBuffers?.histogram ?: FxHistogramData.EMPTY,
                                        hasSelection = hasSelection,
                                        selectedCount = effectiveSelectedCount,
                                        cornersCustomized = cornersCustomized,
                                        onResetCorners = onResetCorners,
                                        onUpdateEffects = applyFxUpdate,
                                        onBakePerspectiveSelection = { tx, ty, sx, sy ->
                                            if (cornersCustomized) {
                                                onBakeCornerPerspectiveSelection(cornerQuad)
                                                cornerQuad = defaultCornerQuad()
                                                cornersCustomized = false
                                            } else {
                                                onBakePerspectiveSelection(tx, ty, sx, sy)
                                            }
                                        },
                                        onBakeDispersionSelection = onBakeDispersionSelection,
                                        onBakeReflectionSelection = onBakeReflectionSelection,
                                        onOpenGlowColorPicker = { colorPickerTarget = FxColorPickerTarget.GLOW },
                                        onOpenShadowColorPicker = { colorPickerTarget = FxColorPickerTarget.SHADOW },
                                    )
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            isolationPanelComposable()
                            stageComposable(Modifier.fillMaxWidth().height(215.dp))
                            toolBarComposable()
                            FxTabBar(activeTab = activeTab, fx = workingFx, onSelect = { activeTab = it })
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                FxTabControls(
                                    activeTab = activeTab,
                                    fx = workingFx,
                                    histogram = previewBuffers?.histogram ?: FxHistogramData.EMPTY,
                                    hasSelection = hasSelection,
                                    selectedCount = effectiveSelectedCount,
                                    cornersCustomized = cornersCustomized,
                                    onResetCorners = onResetCorners,
                                    onUpdateEffects = applyFxUpdate,
                                    onBakePerspectiveSelection = { tx, ty, sx, sy ->
                                        if (cornersCustomized) {
                                            onBakeCornerPerspectiveSelection(cornerQuad)
                                            cornerQuad = defaultCornerQuad()
                                            cornersCustomized = false
                                        } else {
                                            onBakePerspectiveSelection(tx, ty, sx, sy)
                                        }
                                    },
                                    onBakeDispersionSelection = onBakeDispersionSelection,
                                    onBakeReflectionSelection = onBakeReflectionSelection,
                                    onOpenGlowColorPicker = { colorPickerTarget = FxColorPickerTarget.GLOW },
                                    onOpenShadowColorPicker = { colorPickerTarget = FxColorPickerTarget.SHADOW },
                                )
                            }
                        }
                    }

                    // Compact Commit Options: Keep Backup Layer + Batch Frame Range
                    if (onCommitSession != null) {
                        val maxF = (frameCount - 1).coerceAtLeast(0)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(StudioSurfaceHigh.copy(alpha = 0.42f))
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (detectedTag != null) {
                                val scanLayers = if (allLayers.isNotEmpty() && crossLayerEnabled) allLayers else listOf(layer)
                                val hitCount = FxIsolationEngine.countTaggedFramesInRange(
                                    layers = scanLayers,
                                    tagId = detectedTag.id,
                                    range = if (batchRangeEnabled && frameCount > 1) {
                                        minOf(batchStartFrame, batchEndFrame)..maxOf(batchStartFrame, batchEndFrame)
                                    } else {
                                        0..(frameCount - 1).coerceAtLeast(0)
                                    },
                                )
                                FxMiniChip(
                                    label = if (trackByTagEnabled) "Track: ${detectedTag.name} (${hitCount}f)" else "Tag: ${detectedTag.name}",
                                    icon = Icons.Rounded.AutoFixHigh,
                                    tint = Color(detectedTag.badgeColorArgb),
                                    enabled = true,
                                    tag = "fx_track_by_tag_toggle",
                                    onClick = { trackByTagEnabled = !trackByTagEnabled },
                                )
                            }
                            FxMiniChip(
                                label = if (keepBackupLayer) "Backup: ON" else "Keep Backup",
                                icon = Icons.Rounded.Layers,
                                tint = STUDIO_EMERALD,
                                enabled = true,
                                tag = "fx_keep_backup_toggle",
                                onClick = { keepBackupLayer = !keepBackupLayer },
                            )
                            if (frameCount > 1) {
                                FxMiniChip(
                                    label = if (batchRangeEnabled) "Batch F${minOf(batchStartFrame, batchEndFrame) + 1}–F${maxOf(batchStartFrame, batchEndFrame) + 1}" else "Frame Range",
                                    icon = Icons.Rounded.AutoAwesome,
                                    tint = STUDIO_AMBER,
                                    enabled = true,
                                    tag = "fx_batch_range_toggle",
                                    onClick = { batchRangeEnabled = !batchRangeEnabled },
                                )
                                if (batchRangeEnabled) {
                                    Text("From", fontSize = 9.5.sp, color = TextSecondary)
                                    FxMiniChip("−", Icons.Rounded.Remove, TextSecondary, batchStartFrame > 0, "fx_batch_start_dec") {
                                        batchStartFrame = (batchStartFrame - 1).coerceAtLeast(0)
                                    }
                                    Text("F${batchStartFrame + 1}", fontSize = 10.sp, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, color = TextPrimary)
                                    FxMiniChip("+", Icons.Rounded.Add, TextSecondary, batchStartFrame < maxF, "fx_batch_start_inc") {
                                        batchStartFrame = (batchStartFrame + 1).coerceAtMost(maxF)
                                    }
                                    Text("To", fontSize = 9.5.sp, color = TextSecondary)
                                    FxMiniChip("−", Icons.Rounded.Remove, TextSecondary, batchEndFrame > 0, "fx_batch_end_dec") {
                                        batchEndFrame = (batchEndFrame - 1).coerceAtLeast(0)
                                    }
                                    Text("F${batchEndFrame + 1}", fontSize = 10.sp, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, color = TextPrimary)
                                    FxMiniChip("+", Icons.Rounded.Add, TextSecondary, batchEndFrame < maxF, "fx_batch_end_inc") {
                                        batchEndFrame = (batchEndFrame + 1).coerceAtMost(maxF)
                                    }
                                }
                            }
                        }
                    }

                    // Footer: Cancel / Revert / Apply
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(StudioSurfaceHigh.copy(alpha = 0.65f))
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                enabled = !isCommitting,
                                onClick = handleRevertAll,
                                modifier = Modifier.testTag("fx_studio_reset_all"),
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = BrandPink, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Revert", color = BrandPink, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            }
                            TextButton(
                                enabled = !isCommitting,
                                onClick = onDismiss,
                                modifier = Modifier.testTag("fx_studio_cancel"),
                            ) {
                                Text("Cancel", color = TextSecondary, fontWeight = FontWeight.Medium, fontSize = 12.sp)
                            }
                        }
                        Button(
                            enabled = !isCommitting,
                            onClick = handleApplyCommit,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (effectiveIsolated) STUDIO_EMERALD else BrandPink,
                                contentColor = if (effectiveIsolated) Color(0xFF0A1612) else Color.White,
                            ),
                            modifier = Modifier.testTag("fx_studio_done"),
                        ) {
                            if (isCommitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = if (effectiveIsolated) Color(0xFF0A1612) else Color.White,
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Applying...", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (effectiveIsolated) "Apply Isolated" else "Apply",
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }

            // Virtual Drawing Controller overlay scoped inside FX Studio dialog
            if (virtualControllerManager != null && virtualControllerStore != null && virtualControllerStore.enabled) {
                val fxVdcTool = when (activeTool) {
                    FxWorkspaceTool.ERASER -> DrawingTool.ERASER
                    FxWorkspaceTool.PAINT_FILL -> DrawingTool.FILL
                    FxWorkspaceTool.EYEDROPPER -> DrawingTool.EYEDROPPER
                    FxWorkspaceTool.LASSO, FxWorkspaceTool.RECT_SELECT -> DrawingTool.SELECT
                    FxWorkspaceTool.STROKE_PICK -> DrawingTool.SELECT
                    FxWorkspaceTool.MOVE -> DrawingTool.SELECT
                    else -> DrawingTool.DRAW
                }
                val fxVdcSelectMode = when (activeTool) {
                    FxWorkspaceTool.LASSO, FxWorkspaceTool.RECT_SELECT -> SelectMode.LASSO
                    else -> SelectMode.STROKE
                }
                VirtualControllerOverlayHost(
                    manager = virtualControllerManager,
                    store = virtualControllerStore,
                    isPlaying = false,
                    brushSnapshot = {
                        DrawingInputDispatcher.BrushSnapshot(
                            tool = fxVdcTool,
                            colorArgb = brushColorArgb,
                            sizeNorm = brushSizeNorm,
                            opacity = brushOpacity,
                            style = brushStyle,
                            shapeKind = com.example.data.model.ShapeKind.LINE,
                            shapeFilled = false,
                            gradientStyle = com.example.data.model.GradientStyle.NONE,
                            gradientEndColorArgb = brushColorArgb,
                            guideConfig = com.example.data.model.GuideConfig(),
                        )
                    },
                    onStrokeCommit = { stroke ->
                        if (stroke.points.isNotEmpty()) {
                            handlePaintComplete(stroke.points, stroke.isEraser)
                        }
                    },
                    onFillTap = { x, y -> handlePaintFillTap(NormalizedPoint(x, y)) },
                    onEyedropperTap = { x, y -> handleEyedropperSample(NormalizedPoint(x, y)) },
                    onSelectTap = { x, y -> handleTapPickElement(NormalizedPoint(x, y)) },
                    activeTool = fxVdcTool,
                    activeSelectMode = fxVdcSelectMode,
                    onLassoCommit = { poly -> handleLassoComplete(poly) },
                    onSelectDrag = { dx, dy -> handleMoveDelta(dx, dy, false) },
                    onSelectDragStart = {},
                    onTextTap = { _, _ -> },
                    hasSelectedElement = { hasSelection },
                    selectedCount = effectiveSelectedCount,
                    onSelectionAction = {},
                    onUndo = { performSessionUndo() },
                    onZoomPanDelta = { zFactor, panDelta ->
                        val (nz, npx, npy) = FxIsolationEngine.computeFocalZoomPan(
                            currentZoom = previewZoom,
                            currentPanX = previewPanX,
                            currentPanY = previewPanY,
                            zoomFactor = zFactor,
                            panDeltaX = panDelta.x,
                            panDeltaY = panDelta.y,
                            centroidX = 270f,
                            centroidY = 180f,
                            viewportW = 540f,
                            viewportH = 360f,
                        )
                        previewZoom = nz
                        previewPanX = npx
                        previewPanY = npy
                    },
                    onSmudgeStart = { _, _ -> },
                    onUniversalAction = { action ->
                        if (virtualControllerStore.universal.hapticFeedback) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        virtualControllerManager.executeAction(
                            action = action,
                            onUndo = { performSessionUndo() },
                            onRedo = { performSessionRedo() },
                            onAdjustBrushSize = { delta -> brushSizeNorm = (brushSizeNorm + delta).coerceIn(0.004f, 0.08f) },
                            onAdjustBrushOpacity = { delta -> brushOpacity = (brushOpacity + delta).coerceIn(0.05f, 1f) },
                            onOpenColorPicker = { colorPickerTarget = FxColorPickerTarget.BRUSH_OR_FILL },
                            onZoomDelta = { factor -> previewZoom = (previewZoom * factor).coerceIn(0.7f, 6.0f) },
                            onResetZoomPan = { previewZoom = 1f; previewPanX = 0f; previewPanY = 0f },
                            onFlipH = {},
                            onSelectDrawTool = { activeTool = FxWorkspaceTool.BRUSH },
                            onSelectEraserTool = { activeTool = FxWorkspaceTool.ERASER },
                        )
                    },
                )
            }
        }
    }

    if (colorPickerTarget != FxColorPickerTarget.NONE) {
        val initColor = when (colorPickerTarget) {
            FxColorPickerTarget.BRUSH_OR_FILL -> brushColorArgb
            FxColorPickerTarget.GLOW -> workingFx.glowColorArgb
            FxColorPickerTarget.SHADOW -> workingFx.shadowColorArgb
            FxColorPickerTarget.NONE -> brushColorArgb
        }
        ColorPickerDialog(
            initialColorArgb = initColor,
            savedPalette = savedPalette,
            onDismiss = { colorPickerTarget = FxColorPickerTarget.NONE },
            onColorSelected = { argb ->
                when (colorPickerTarget) {
                    FxColorPickerTarget.BRUSH_OR_FILL -> brushColorArgb = argb
                    FxColorPickerTarget.GLOW -> applyFxUpdate { it.copy(glowColorArgb = argb) }
                    FxColorPickerTarget.SHADOW -> {
                        val withShadowAlpha = (argb and 0x00FFFFFFL) or 0x99000000L
                        applyFxUpdate { it.copy(shadowColorArgb = withShadowAlpha) }
                    }
                    FxColorPickerTarget.NONE -> Unit
                }
                colorPickerTarget = FxColorPickerTarget.NONE
            },
            onSaveToPalette = onSaveToPalette,
            onRemoveFromPalette = onRemoveFromPalette,
        )
    }
}

@Composable
private fun FxPresetClipboardBar(
    hasCopiedFx: Boolean,
    savedPresets: List<SavedFxPreset>,
    onCopy: () -> Unit,
    onPaste: () -> Unit,
    onApplyAll: () -> Unit,
    onOpenSave: () -> Unit,
    onOpenSaveToAssets: (() -> Unit)? = null,
    onApplyPreset: (SavedFxPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 1.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FxMiniChip("Copy FX", Icons.Rounded.ContentCopy, OnionPrevBlue, true, "fx_copy_btn", onCopy)
        FxMiniChip("Paste FX", Icons.Rounded.ContentPaste, STUDIO_EMERALD, hasCopiedFx, "fx_paste_btn", onPaste)
        FxMiniChip("All Layers", Icons.Rounded.Layers, STUDIO_AMBER, true, "fx_apply_all_btn", onApplyAll)
        FxMiniChip("Save Look", Icons.Rounded.BookmarkAdd, BrandPink, true, "fx_save_preset_btn", onOpenSave)
        if (onOpenSaveToAssets != null) {
            FxMiniChip("Save to Assets", Icons.Rounded.AutoAwesome, STUDIO_EMERALD, true, "fx_save_asset_btn", onOpenSaveToAssets)
        }
        if (savedPresets.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(20.dp)
                    .background(StudioOutlineSubtle),
            )
            savedPresets.forEach { preset ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, STUDIO_AMBER.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onApplyPreset(preset) }
                        .testTag("fx_preset_chip_${preset.id}"),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 8.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = preset.name,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary,
                            maxLines = 1,
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .clickable { onDeletePreset(preset.id) },
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Delete preset ${preset.name}",
                                tint = TextSecondary,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FxKeyframeBar(
    frameIndex: Int,
    frameCount: Int,
    sortedKeys: List<com.example.data.model.LayerEffectKeyframe>,
    hasKeyAtCurrent: Boolean,
    currentEasing: KeyframeEasing,
    onCycleEasing: () -> Unit,
    onToggleKey: () -> Unit,
    onJumpToFrame: (Int) -> Unit,
    onClearAll: () -> Unit,
) {
    val prevKey = sortedKeys.lastOrNull { it.frameIndex < frameIndex }
    val nextKey = sortedKeys.firstOrNull { it.frameIndex > frameIndex }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 1.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.Diamond,
            contentDescription = null,
            tint = if (sortedKeys.isNotEmpty()) STUDIO_AMBER else TextSecondary,
            modifier = Modifier.size(14.dp),
        )
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (hasKeyAtCurrent) STUDIO_AMBER.copy(alpha = 0.25f) else StudioSurfaceHigh,
            border = BorderStroke(1.dp, if (hasKeyAtCurrent) STUDIO_AMBER else StudioOutlineSubtle),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onToggleKey)
                .testTag("fx_keyframe_toggle_btn"),
        ) {
            Text(
                text = if (hasKeyAtCurrent) "Remove Key F${frameIndex + 1}" else "+ Key F${frameIndex + 1}",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (hasKeyAtCurrent) STUDIO_AMBER else TextPrimary,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            )
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = StudioSurfaceHigh,
            border = BorderStroke(1.dp, if (prevKey != null) OnionPrevBlue.copy(alpha = 0.5f) else StudioOutlineSubtle),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = prevKey != null) { prevKey?.let { onJumpToFrame(it.frameIndex) } },
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = "Previous FX keyframe",
                tint = if (prevKey != null) OnionPrevBlue else TextSecondary.copy(alpha = 0.35f),
                modifier = Modifier.padding(3.dp).size(18.dp),
            )
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = StudioSurfaceHigh,
            border = BorderStroke(1.dp, if (nextKey != null) OnionPrevBlue.copy(alpha = 0.5f) else StudioOutlineSubtle),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = nextKey != null) { nextKey?.let { onJumpToFrame(it.frameIndex) } },
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Next FX keyframe",
                tint = if (nextKey != null) OnionPrevBlue else TextSecondary.copy(alpha = 0.35f),
                modifier = Modifier.padding(3.dp).size(18.dp),
            )
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = StudioSurfaceHigh,
            border = BorderStroke(1.dp, StudioOutlineSubtle),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onCycleEasing)
                .testTag("fx_key_easing_btn"),
        ) {
            Text(
                text = currentEasing.label,
                fontSize = 10.sp,
                fontFamily = MonoFontFamily,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        sortedKeys.forEach { kf ->
            val isHere = kf.frameIndex == frameIndex
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = if (isHere) STUDIO_AMBER else STUDIO_AMBER.copy(alpha = 0.16f),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(7.dp))
                    .clickable { onJumpToFrame(kf.frameIndex.coerceIn(0, (frameCount - 1).coerceAtLeast(0))) },
            ) {
                Text(
                    text = "F${kf.frameIndex + 1}",
                    fontSize = 9.5.sp,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = if (isHere) Color(0xFF14110A) else STUDIO_AMBER,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }
        }
        if (sortedKeys.isNotEmpty()) {
            Text(
                text = "Clear",
                fontSize = 10.sp,
                color = BrandPink,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onClearAll)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun FxMiniChip(
    label: String,
    icon: ImageVector,
    tint: Color,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val activeTint = if (enabled) tint else TextSecondary.copy(alpha = 0.4f)
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (enabled) tint.copy(alpha = 0.14f) else StudioSurfaceHigh.copy(alpha = 0.5f),
        border = BorderStroke(0.8.dp, if (enabled) tint.copy(alpha = 0.5f) else StudioOutlineSubtle),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = label, tint = activeTint, modifier = Modifier.size(13.dp))
            Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = activeTint, maxLines = 1)
        }
    }
}

@Composable
private fun FxTabBar(
    activeTab: CreativeFxTab,
    fx: LayerEffectConfig,
    onSelect: (CreativeFxTab) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CreativeFxTab.entries.forEach { tab ->
            val selected = activeTab == tab
            val isActive = when (tab) {
                CreativeFxTab.ADJUST -> fx.hasAdjust
                CreativeFxTab.ENHANCE -> fx.hasEnhance
                CreativeFxTab.PERSPECTIVE -> fx.hasPerspective
                CreativeFxTab.DISPERSION -> fx.hasDispersion
                CreativeFxTab.REFLECTION -> fx.hasReflection
                CreativeFxTab.MORE -> fx.hasExtras || fx.hasShadow || fx.glowRadius > 0.2f
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = when {
                    selected -> BrandPink.copy(alpha = 0.22f)
                    isActive -> STUDIO_EMERALD.copy(alpha = 0.12f)
                    else -> StudioSurfaceHigh
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = when {
                        selected -> BrandPink
                        isActive -> STUDIO_EMERALD.copy(alpha = 0.6f)
                        else -> StudioOutlineSubtle
                    },
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelect(tab) }
                    .testTag("fx_tab_${tab.name.lowercase()}"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = when {
                            selected -> BrandPink
                            isActive -> STUDIO_EMERALD
                            else -> TextSecondary
                        },
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = tab.label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) TextPrimary else TextSecondary,
                        maxLines = 1,
                    )
                    if (isActive) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (selected) BrandPink else STUDIO_EMERALD),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FxTabControls(
    activeTab: CreativeFxTab,
    fx: LayerEffectConfig,
    histogram: FxHistogramData = FxHistogramData.EMPTY,
    hasSelection: Boolean,
    selectedCount: Int,
    cornersCustomized: Boolean,
    onResetCorners: () -> Unit,
    onUpdateEffects: ((LayerEffectConfig) -> LayerEffectConfig) -> Unit,
    onBakePerspectiveSelection: (Float, Float, Float, Float) -> Unit,
    onBakeDispersionSelection: (LayerEffectConfig) -> Unit,
    onBakeReflectionSelection: (LayerEffectConfig) -> Unit,
    onOpenGlowColorPicker: () -> Unit = {},
    onOpenShadowColorPicker: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        when (activeTab) {
            CreativeFxTab.ADJUST -> {
                FxHistogramCard(histogram = histogram)
                Text(
                    text = "Tap any label to reset that slider.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
                FxSliderRow("Brightness", "${fx.brightness.roundToInt()}", fx.brightness, -100f..100f, BrandPink, onReset = { onUpdateEffects { it.copy(brightness = 0f) } }) { v ->
                    onUpdateEffects { it.copy(brightness = v) }
                }
                FxSliderRow("Contrast", "${"%.2f".format(fx.contrast)}x", fx.contrast, 0.25f..2.2f, BrandPink, onReset = { onUpdateEffects { it.copy(contrast = 1f) } }) { v ->
                    onUpdateEffects { it.copy(contrast = v) }
                }
                FxSliderRow("Clarity", "${fx.clarity.roundToInt()}", fx.clarity, -100f..100f, STUDIO_EMERALD, onReset = { onUpdateEffects { it.copy(clarity = 0f) } }) { v ->
                    onUpdateEffects { it.copy(clarity = v) }
                }
                FxSliderRow("Saturation", "${"%.2f".format(fx.saturation)}x", fx.saturation, 0f..2.2f, OnionPrevBlue, onReset = { onUpdateEffects { it.copy(saturation = 1f) } }) { v ->
                    onUpdateEffects { it.copy(saturation = v) }
                }
                FxSliderRow("Shadows", "${fx.shadows.roundToInt()}", fx.shadows, -100f..100f, OnionPrevBlue, onReset = { onUpdateEffects { it.copy(shadows = 0f) } }) { v ->
                    onUpdateEffects { it.copy(shadows = v) }
                }
                FxSliderRow("Highlights", "${fx.highlights.roundToInt()}", fx.highlights, -100f..100f, STUDIO_AMBER, onReset = { onUpdateEffects { it.copy(highlights = 0f) } }) { v ->
                    onUpdateEffects { it.copy(highlights = v) }
                }
                FxSliderRow("Temperature", "${fx.temperature.roundToInt()}", fx.temperature, -100f..100f, STUDIO_AMBER, onReset = { onUpdateEffects { it.copy(temperature = 0f) } }) { v ->
                    onUpdateEffects { it.copy(temperature = v) }
                }
                FxSliderRow("Hue Shift", "${fx.hueShiftDeg.roundToInt()}°", fx.hueShiftDeg, -180f..180f, Color(0xFF9C6BFF), onReset = { onUpdateEffects { it.copy(hueShiftDeg = 0f) } }) { v ->
                    onUpdateEffects { it.copy(hueShiftDeg = v) }
                }
            }

            CreativeFxTab.ENHANCE -> {
                Text(
                    text = "One-tap smart looks blended with your manual Adjust sliders.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    EnhancePreset.entries.forEach { preset ->
                        val selected = fx.enhancePreset == preset
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) STUDIO_AMBER.copy(alpha = 0.22f) else StudioSurfaceHigh,
                            border = BorderStroke(1.dp, if (selected) STUDIO_AMBER else StudioOutlineSubtle),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onUpdateEffects { it.copy(enhancePreset = preset) } }
                                .testTag("fx_enhance_${preset.name.lowercase()}"),
                        ) {
                            Text(
                                text = preset.label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) STUDIO_AMBER else TextPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
                FxSliderRow(
                    label = "Strength",
                    valueText = "${(fx.enhanceStrength * 100).roundToInt()}%",
                    value = fx.enhanceStrength,
                    range = 0f..1f,
                    accent = STUDIO_AMBER,
                    onReset = { onUpdateEffects { it.copy(enhanceStrength = 1f) } },
                ) { v ->
                    onUpdateEffects { it.copy(enhanceStrength = v) }
                }
            }

            CreativeFxTab.PERSPECTIVE -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Drag any corner on the preview (in Wipe mode) or fine-tune with sliders.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onResetCorners, modifier = Modifier.testTag("fx_reset_corners_btn")) {
                        Text("Reset Quad", color = OnionPrevBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                FxSliderRow("Tilt X (Top/Bottom)", "${(fx.perspectiveTiltX * 100).roundToInt()}%", fx.perspectiveTiltX, -1f..1f, OnionPrevBlue, onReset = { onUpdateEffects { it.copy(perspectiveTiltX = 0f) } }) { v ->
                    onUpdateEffects { it.copy(perspectiveTiltX = v) }
                }
                FxSliderRow("Tilt Y (Left/Right)", "${(fx.perspectiveTiltY * 100).roundToInt()}%", fx.perspectiveTiltY, -1f..1f, OnionPrevBlue, onReset = { onUpdateEffects { it.copy(perspectiveTiltY = 0f) } }) { v ->
                    onUpdateEffects { it.copy(perspectiveTiltY = v) }
                }
                FxSliderRow("Skew X", "${fx.skewXDeg.roundToInt()}°", fx.skewXDeg, -45f..45f, BrandPink, onReset = { onUpdateEffects { it.copy(skewXDeg = 0f) } }) { v ->
                    onUpdateEffects { it.copy(skewXDeg = v) }
                }
                FxSliderRow("Skew Y", "${fx.skewYDeg.roundToInt()}°", fx.skewYDeg, -45f..45f, BrandPink, onReset = { onUpdateEffects { it.copy(skewYDeg = 0f) } }) { v ->
                    onUpdateEffects { it.copy(skewYDeg = v) }
                }
                if (hasSelection) {
                    Spacer(Modifier.height(4.dp))
                    Button(
                        enabled = fx.hasPerspective || cornersCustomized,
                        onClick = {
                            onBakePerspectiveSelection(fx.perspectiveTiltX, fx.perspectiveTiltY, fx.skewXDeg, fx.skewYDeg)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = STUDIO_EMERALD, contentColor = Color(0xFF0A1612)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("fx_bake_perspective_btn"),
                    ) {
                        Icon(Icons.Rounded.Transform, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (cornersCustomized) "4-Corner Warp $selectedCount Item(s) (Bake)"
                            else "Warp $selectedCount Selected Item(s) (Bake)",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            CreativeFxTab.DISPERSION -> {
                Text(
                    text = "Shatter the active selection into drifting particles matched to its colors.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DispersionStyle.entries.forEach { st ->
                        val selected = fx.dispersionStyle == st
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) BrandPink.copy(alpha = 0.22f) else StudioSurfaceHigh,
                            border = BorderStroke(1.dp, if (selected) BrandPink else StudioOutlineSubtle),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onUpdateEffects { it.copy(dispersionStyle = st) } }
                                .testTag("fx_dispersion_style_${st.name.lowercase()}"),
                        ) {
                            Text(
                                text = st.label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) BrandPink else TextPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
                FxSliderRow("Amount", "${(fx.dispersionAmount * 100).roundToInt()}%", fx.dispersionAmount, 0f..1f, BrandPink, onReset = { onUpdateEffects { it.copy(dispersionAmount = 0f) } }) { v ->
                    onUpdateEffects { it.copy(dispersionAmount = v) }
                }
                FxSliderRow("Spread", "${(fx.dispersionSpread * 100).roundToInt()}%", fx.dispersionSpread, 0f..1f, OnionPrevBlue, onReset = { onUpdateEffects { it.copy(dispersionSpread = 0.55f) } }) { v ->
                    onUpdateEffects { it.copy(dispersionSpread = v) }
                }
                FxSliderRow("Direction", "${fx.dispersionAngleDeg.roundToInt()}°", fx.dispersionAngleDeg, 0f..360f, STUDIO_AMBER, onReset = { onUpdateEffects { it.copy(dispersionAngleDeg = 0f) } }) { v ->
                    onUpdateEffects { it.copy(dispersionAngleDeg = v) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("→" to 0f, "↓" to 90f, "←" to 180f, "↑" to 270f, "↗" to 315f).forEach { (arrow, deg) ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = StudioSurfaceHigh,
                            border = BorderStroke(1.dp, StudioOutlineSubtle),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onUpdateEffects { it.copy(dispersionAngleDeg = deg) } },
                        ) {
                            Text(arrow, color = TextPrimary, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                }
                FxSliderRow("Shard Size", "${"%.1f".format(fx.dispersionSize)}x", fx.dispersionSize, 0.4f..2.2f, STUDIO_EMERALD, onReset = { onUpdateEffects { it.copy(dispersionSize = 1f) } }) { v ->
                    onUpdateEffects { it.copy(dispersionSize = v) }
                }
                if (hasSelection) {
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = { onBakeDispersionSelection(fx) },
                        colors = ButtonDefaults.buttonColors(containerColor = STUDIO_EMERALD, contentColor = Color(0xFF0A1612)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("fx_bake_dispersion_btn"),
                    ) {
                        Icon(Icons.Rounded.Grain, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Bake Shards onto Layer", fontWeight = FontWeight.Bold)
                    }
                }
            }

            CreativeFxTab.REFLECTION -> {
                Text(
                    text = "Cast a glossy faded mirror reflection with optional blur and water ripples.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ReflectionMode.entries.forEach { mode ->
                        val selected = fx.reflectionMode == mode
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) OnionPrevBlue.copy(alpha = 0.24f) else StudioSurfaceHigh,
                            border = BorderStroke(1.dp, if (selected) OnionPrevBlue else StudioOutlineSubtle),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onUpdateEffects { it.copy(reflectionMode = mode) } }
                                .testTag("fx_reflection_mode_${mode.name.lowercase()}"),
                        ) {
                            Text(
                                text = mode.label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) OnionPrevBlue else TextPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
                FxSliderRow("Opacity", "${(fx.reflectionOpacity * 100).roundToInt()}%", fx.reflectionOpacity, 0f..1f, OnionPrevBlue, onReset = { onUpdateEffects { it.copy(reflectionOpacity = 0.45f) } }) { v ->
                    onUpdateEffects { it.copy(reflectionOpacity = v) }
                }
                FxSliderRow("Fade Length", "${(fx.reflectionFade * 100).roundToInt()}%", fx.reflectionFade, 0.2f..1f, STUDIO_EMERALD, onReset = { onUpdateEffects { it.copy(reflectionFade = 0.72f) } }) { v ->
                    onUpdateEffects { it.copy(reflectionFade = v) }
                }
                FxSliderRow("Gap Offset", "${(fx.reflectionGap * 100).roundToInt()}%", fx.reflectionGap, -0.15f..0.15f, TextSecondary, onReset = { onUpdateEffects { it.copy(reflectionGap = 0.02f) } }) { v ->
                    onUpdateEffects { it.copy(reflectionGap = v) }
                }
                FxSliderRow("Blur Softness", "${fx.reflectionBlur.roundToInt()}px", fx.reflectionBlur, 0f..18f, BrandPink, onReset = { onUpdateEffects { it.copy(reflectionBlur = 3f) } }) { v ->
                    onUpdateEffects { it.copy(reflectionBlur = v) }
                }
                FxSliderRow("Water Ripple", "${(fx.reflectionRipple * 100).roundToInt()}%", fx.reflectionRipple, 0f..1f, OnionPrevBlue, onReset = { onUpdateEffects { it.copy(reflectionRipple = 0f) } }) { v ->
                    onUpdateEffects { it.copy(reflectionRipple = v) }
                }
                if (hasSelection) {
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = { onBakeReflectionSelection(fx) },
                        colors = ButtonDefaults.buttonColors(containerColor = STUDIO_EMERALD, contentColor = Color(0xFF0A1612)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("fx_bake_reflection_btn"),
                    ) {
                        Icon(Icons.Rounded.Flip, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Bake Mirror Copy Behind Selection", fontWeight = FontWeight.Bold)
                    }
                }
            }

            CreativeFxTab.MORE -> {
                Text(
                    text = "Stylized optics, glow halo, and drop shadow.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
                FxSliderRow("Vignette", "${(fx.vignette * 100).roundToInt()}%", fx.vignette, 0f..1f, STUDIO_AMBER, onReset = { onUpdateEffects { it.copy(vignette = 0f) } }) { v ->
                    onUpdateEffects { it.copy(vignette = v) }
                }
                FxSliderRow("Chromatic Shift", "${(fx.chromaticShift * 100).roundToInt()}%", fx.chromaticShift, 0f..1f, BrandPink, onReset = { onUpdateEffects { it.copy(chromaticShift = 0f) } }) { v ->
                    onUpdateEffects { it.copy(chromaticShift = v) }
                }
                FxSliderRow("Pixelate", "${(fx.pixelate * 100).roundToInt()}%", fx.pixelate, 0f..1f, OnionPrevBlue, onReset = { onUpdateEffects { it.copy(pixelate = 0f) } }) { v ->
                    onUpdateEffects { it.copy(pixelate = v) }
                }
                FxSliderRow("Glow Halo", "${fx.glowRadius.roundToInt()}px", fx.glowRadius, 0f..24f, BrandPink, onReset = { onUpdateEffects { it.copy(glowRadius = 0f) } }) { v ->
                    onUpdateEffects { it.copy(glowRadius = v) }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Glow Color", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    CustomColorPickerSwatchButton(
                        currentColorArgb = fx.glowColorArgb,
                        onClick = onOpenGlowColorPicker,
                        testTag = "fx_glow_color_picker_btn",
                        contentDescription = "Pick custom glow color",
                    )
                    QUICK_GLOW_COLORS.forEach { argb ->
                        val sel = fx.glowColorArgb == argb
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(if (sel) 26.dp else 22.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(if (sel) 2.dp else 1.dp, if (sel) Color.White else StudioOutline, CircleShape)
                                .clickable { onUpdateEffects { it.copy(glowColorArgb = argb) } },
                        )
                    }
                }
                FxSliderRow("Shadow Blur", "${fx.shadowBlur.roundToInt()}px", fx.shadowBlur, 0f..22f, TextSecondary, onReset = { onUpdateEffects { it.copy(shadowBlur = 0f) } }) { v ->
                    onUpdateEffects { it.copy(shadowBlur = v) }
                }
                FxSliderRow("Shadow X", "${(fx.shadowOffsetX * 100).roundToInt()}", fx.shadowOffsetX, -0.06f..0.06f, TextSecondary, onReset = { onUpdateEffects { it.copy(shadowOffsetX = 0f) } }) { v ->
                    onUpdateEffects { it.copy(shadowOffsetX = v) }
                }
                FxSliderRow("Shadow Y", "${(fx.shadowOffsetY * 100).roundToInt()}", fx.shadowOffsetY, -0.06f..0.06f, TextSecondary, onReset = { onUpdateEffects { it.copy(shadowOffsetY = 0f) } }) { v ->
                    onUpdateEffects { it.copy(shadowOffsetY = v) }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Shadow Tint", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    CustomColorPickerSwatchButton(
                        currentColorArgb = fx.shadowColorArgb,
                        onClick = onOpenShadowColorPicker,
                        testTag = "fx_shadow_color_picker_btn",
                        contentDescription = "Pick custom shadow color",
                    )
                    QUICK_SHADOW_COLORS.forEach { argb ->
                        val sel = fx.shadowColorArgb == argb
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(if (sel) 26.dp else 22.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(if (sel) 2.dp else 1.dp, if (sel) Color.White else StudioOutline, CircleShape)
                                .clickable { onUpdateEffects { it.copy(shadowColorArgb = argb) } },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FxSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onReset: () -> Unit,
    onChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onReset),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFontFamily,
                color = accent,
                fontWeight = FontWeight.Bold,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = StudioOutlineSubtle,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
