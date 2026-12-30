package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BrushStyle
import com.example.data.model.DrawingTool
import com.example.data.model.GradientStyle
import com.example.data.model.GuideConfig
import com.example.data.model.GuideMode
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.SelectMode
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import com.example.engine.CanvasRenderer
import com.example.engine.GuideSnapEngine
import com.example.ui.theme.BrandPink
import com.example.ui.theme.StudioOutline
import android.graphics.Bitmap
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Rect
import com.example.data.model.FrameTag
import com.example.data.model.SceneTransition
import com.example.data.model.VirtualControllerStore
import com.example.engine.DrawingControllerManager
import com.example.engine.LassoEngine
import com.example.engine.SceneSequenceEngine
import com.example.engine.SelectionHitTarget
import com.example.engine.SelectionInteractionEngine
import com.example.ui.components.vdc.VirtualCanvasCursorLayer
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.delay
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.pow

/**
 * Computes the largest width/height pair that fits strictly inside
 * [availableWidth] x [availableHeight] while preserving [aspectRatio] (width / height)
 * with zero stretching or cropping.
 */
fun computeFitCanvasBounds(
    availableWidth: Float,
    availableHeight: Float,
    aspectRatio: Float,
): Pair<Float, Float> {
    val safeW = availableWidth.coerceAtLeast(1f)
    val safeH = availableHeight.coerceAtLeast(1f)
    val ratio = aspectRatio.coerceIn(0.25f, 4f)
    val containerRatio = safeW / safeH
    return if (containerRatio > ratio) {
        (safeH * ratio) to safeH
    } else {
        safeW to (safeW / ratio)
    }
}

const val CANVAS_MIN_ZOOM = 0.70f
const val CANVAS_MAX_ZOOM = 6.0f

/**
 * Computes generous per-axis screen-space pan limits so every corner of a zoomed canvas
 * (plus a small breathing margin) can be panned comfortably into the center of the viewport.
 */
fun computeCanvasPanBounds(
    canvasW: Float,
    canvasH: Float,
    containerW: Float,
    containerH: Float,
    zoom: Float,
    allowExtendedMargin: Boolean = false,
): Pair<Float, Float> {
    val safeZoom = zoom.coerceIn(CANVAS_MIN_ZOOM, CANVAS_MAX_ZOOM)
    val overflowX = ((canvasW * safeZoom) - containerW).coerceAtLeast(0f) * 0.5f
    val overflowY = ((canvasH * safeZoom) - containerH).coerceAtLeast(0f) * 0.5f
    val marginFactor = (safeZoom - 0.85f).coerceAtLeast(0f)
    val extraX = if (allowExtendedMargin) canvasW * 0.75f * safeZoom else 0f
    val extraY = if (allowExtendedMargin) canvasH * 0.75f * safeZoom else 0f
    val maxPanX = (overflowX + canvasW * 0.35f * marginFactor + extraX).coerceAtLeast(0f)
    val maxPanY = (overflowY + canvasH * 0.35f * marginFactor + extraY).coerceAtLeast(0f)
    return maxPanX to maxPanY
}

/**
 * Focal-point preserving zoom + screen-space pan transform.
 * Operates strictly in unscaled, unflipped outer container coordinates so flipping
 * or deep zooming never causes reversed panning, drift, or oscillation.
 */
fun computeFocalZoomPan(
    currentZoom: Float,
    currentPan: Offset,
    zoomChange: Float,
    panChangeScreen: Offset,
    centroidScreen: Offset,
    containerW: Float,
    containerH: Float,
    canvasW: Float,
    canvasH: Float,
): Pair<Float, Offset> {
    val safeCurZoom = currentZoom.coerceIn(CANVAS_MIN_ZOOM, CANVAS_MAX_ZOOM)
    val nextZoom = (safeCurZoom * zoomChange).coerceIn(CANVAS_MIN_ZOOM, CANVAS_MAX_ZOOM)
    val center = Offset(containerW * 0.5f, containerH * 0.5f)
    val s = centroidScreen - center
    val scaleRatio = nextZoom / safeCurZoom
    val rawPan = (s + panChangeScreen) - (s - currentPan) * scaleRatio
    val (maxPanX, maxPanY) = computeCanvasPanBounds(canvasW, canvasH, containerW, containerH, nextZoom)
    val clampedPan = Offset(
        x = rawPan.x.coerceIn(-maxPanX, maxPanX),
        y = rawPan.y.coerceIn(-maxPanY, maxPanY),
    )
    return nextZoom to clampedPan
}

@Composable
fun InteractiveAnimationCanvas(
    project: ProjectData,
    currentFrameIndex: Int,
    activeLayerIndex: Int,
    activeTool: DrawingTool,
    brushColorArgb: Long,
    brushSizeNorm: Float,
    brushOpacity: Float,
    brushStyle: BrushStyle,
    brushStabilizer: Float = 0.25f,
    brushTuning: com.example.data.model.BrushTuning? = null,
    blurStrength: Float = 0.65f,
    shapeKind: ShapeKind,
    shapeFilled: Boolean,
    gradientStyle: GradientStyle = GradientStyle.NONE,
    gradientEndColorArgb: Long? = null,
    selectMode: SelectMode,
    selectedElementId: String?,
    selectedElementIds: Set<String> = emptySet(),
    selectedLassoPolygon: List<NormalizedPoint> = emptyList(),
    selectionMoveOnly: Boolean = false,
    isPlaying: Boolean,
    isFullscreen: Boolean,
    revision: Int,
    zoom: Float,
    panOffset: Offset,
    panModeEnabled: Boolean = false,
    flipHorizontal: Boolean = false,
    flipVertical: Boolean = false,
    stylusOnlyMode: Boolean = false,
    pressureCurve: Float = 1f,
    applyCamera: Boolean = false,
    showCameraViewfinder: Boolean = false,
    showGuides: Boolean = false,
    showMotionHeatmap: Boolean = false,
    showRigOverlay: Boolean = false,
    showCrossSceneOnion: Boolean = true,
    showMotionArc: Boolean = true,
    spatialGridOverlay: com.example.ai.artist.spatial.SpatialGridOverlayConfig = com.example.ai.artist.spatial.SpatialGridOverlayConfig(),
    soloLayerIndex: Int? = null,
    liveTransitionFromBitmap: Bitmap? = null,
    liveTransitionType: SceneTransition = SceneTransition.CUT,
    liveTransitionProgress: Float = 0f,
    onZoomPanChange: (Float, Offset) -> Unit,
    onStrokeCommit: (StrokeElement) -> Unit,
    onFillTap: (normX: Float, normY: Float) -> Unit,
    onEyedropperTap: (normX: Float, normY: Float) -> Unit,
    onSelectTap: (normX: Float, normY: Float) -> Unit,
    onSelectDrag: (dxNorm: Float, dyNorm: Float) -> Unit,
    onTextTap: (normX: Float, normY: Float) -> Boolean = { _, _ -> false },
    onTextDoubleTap: (normX: Float, normY: Float) -> Boolean = { _, _ -> false },
    onDragStart: () -> Unit = {},
    onClearSelection: () -> Unit = {},
    onEditStrokeNode: (elementId: String, pointIndex: Int, newX: Float, newY: Float) -> Unit = { _, _, _, _ -> },
    onTransformSelectionDelta: (scaleFactor: Float, rotateDeg: Float, pivotX: Float, pivotY: Float) -> Unit = { _, _, _, _ -> },
    onRigPoseDrag: (dxNorm: Float, dyNorm: Float) -> Unit = { _, _ -> },
    onRulerGesture: (centerX: Float, centerY: Float, angleDeg: Float) -> Unit = { _, _, _ -> },
    onGuideGesture: (GuideConfig) -> Unit = {},
    onLassoCommit: (List<NormalizedPoint>) -> Unit = {},
    onSmudgeStart: (normX: Float, normY: Float) -> Unit = { _, _ -> },
    onTwoFingerUndo: () -> Unit = {},
    onThreeFingerRedo: () -> Unit = {},
    onToggleFullscreen: () -> Unit,
    onActiveStrokeChange: (StrokeElement?) -> Unit = {},
    virtualControllerManager: DrawingControllerManager? = null,
    virtualControllerStore: VirtualControllerStore? = null,
    modifier: Modifier = Modifier,
) {
    var activeStroke by remember { mutableStateOf<StrokeElement?>(null) }
    var lassoPolygon by remember { mutableStateOf<List<NormalizedPoint>>(emptyList()) }
    var lastTapTimeMs by remember { mutableLongStateOf(0L) }
    var lastTapPos by remember { mutableStateOf(Offset.Zero) }
    var lastTapWasDrawDot by remember { mutableStateOf(false) }

    val currentTool by rememberUpdatedState(activeTool)
    val currentColor by rememberUpdatedState(brushColorArgb)
    val currentSize by rememberUpdatedState(brushSizeNorm)
    val currentOpacity by rememberUpdatedState(brushOpacity)
    val currentStyle by rememberUpdatedState(brushStyle)
    val currentStabilizer by rememberUpdatedState(brushStabilizer)
    val currentTuning by rememberUpdatedState(brushTuning)
    val currentBlurStrength by rememberUpdatedState(blurStrength)
    val currentShape by rememberUpdatedState(shapeKind)
    val currentFilled by rememberUpdatedState(shapeFilled)
    val currentGradientStyle by rememberUpdatedState(gradientStyle)
    val currentGradientEnd by rememberUpdatedState(gradientEndColorArgb)
    val currentSelectMode by rememberUpdatedState(selectMode)
    val currentSelectedId by rememberUpdatedState(selectedElementId)
    val currentSelectedIds by rememberUpdatedState(selectedElementIds)
    val currentSelectedLassoPolygon by rememberUpdatedState(selectedLassoPolygon)
    val currentSelectionMoveOnly by rememberUpdatedState(selectionMoveOnly)
    val currentSoloLayerIdx by rememberUpdatedState(soloLayerIndex)
    val currentFlipH by rememberUpdatedState(flipHorizontal)
    val currentFlipV by rememberUpdatedState(flipVertical)
    val currentProject by rememberUpdatedState(project)
    val currentFrameIdx by rememberUpdatedState(currentFrameIndex)
    val currentLayerIdx by rememberUpdatedState(activeLayerIndex)
    val playingState by rememberUpdatedState(isPlaying)
    val currentZoom by rememberUpdatedState(zoom)
    val currentPan by rememberUpdatedState(panOffset)
    val currentStylusOnly by rememberUpdatedState(stylusOnlyMode)
    val currentPressureCurve by rememberUpdatedState(pressureCurve)
    val currentShowRigOverlay by rememberUpdatedState(showRigOverlay)
    val currentShowGuides by rememberUpdatedState(showGuides)
    val currentOnEditNode by rememberUpdatedState(onEditStrokeNode)
    val currentOnTransformDelta by rememberUpdatedState(onTransformSelectionDelta)
    val currentOnRigDrag by rememberUpdatedState(onRigPoseDrag)
    val currentOnRulerGesture by rememberUpdatedState(onRulerGesture)
    val currentOnGuideGesture by rememberUpdatedState(onGuideGesture)
    val currentOnTextTap by rememberUpdatedState(onTextTap)
    val currentOnTextDoubleTap by rememberUpdatedState(onTextDoubleTap)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnClearSelection by rememberUpdatedState(onClearSelection)
    val currentOnSelectTap by rememberUpdatedState(onSelectTap)
    val currentOnSelectDrag by rememberUpdatedState(onSelectDrag)

    val currentOnZoomPanChange by rememberUpdatedState(onZoomPanChange)
    val currentOnTwoFingerUndo by rememberUpdatedState(onTwoFingerUndo)
    val currentOnThreeFingerRedo by rememberUpdatedState(onThreeFingerRedo)
    val currentOnActiveStrokeChange by rememberUpdatedState(onActiveStrokeChange)
    val currentPanMode by rememberUpdatedState(panModeEnabled && !isPlaying)
    val densityPx = LocalDensity.current.density

    val liveCompositeStroke = activeStroke ?: virtualControllerManager?.activeVirtualStroke
    LaunchedEffect(liveCompositeStroke) {
        currentOnActiveStrokeChange(liveCompositeStroke)
    }

    val activeSelIdsForOverlay = remember(selectedElementId, selectedElementIds) {
        buildSet {
            selectedElementId?.let { add(it) }
            addAll(selectedElementIds)
        }
    }
    var activeDragTarget by remember { mutableStateOf(SelectionHitTarget.NONE) }
    var dragDeltaPx by remember { mutableStateOf(Offset.Zero) }
    var dragScaleFactor by remember { mutableFloatStateOf(1f) }
    var dragAngleDeg by remember { mutableFloatStateOf(0f) }
    var lastDragScreenPos by remember { mutableStateOf<Offset?>(null) }

    var marchingAntsPhase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(selectedLassoPolygon.size >= 3 || activeSelIdsForOverlay.isNotEmpty(), isPlaying) {
        if ((selectedLassoPolygon.size >= 3 || activeSelIdsForOverlay.isNotEmpty()) && !isPlaying) {
            while (true) {
                marchingAntsPhase = (marchingAntsPhase - 1.6f) % 14f
                delay(55L)
            }
        } else {
            marchingAntsPhase = 0f
        }
    }

    val outerPad = if (isFullscreen) 0.dp else 2.dp
    val cornerRadius = if (isFullscreen) 0.dp else 6.dp
    val canvasShape = RoundedCornerShape(cornerRadius)

    var containerW by remember { mutableFloatStateOf(1f) }
    var containerH by remember { mutableFloatStateOf(1f) }
    var measuredCanvasW by remember { mutableFloatStateOf(600f) }
    var measuredCanvasH by remember { mutableFloatStateOf(600f) }

    // Smooth edge auto-panning when dragging a cut-out or selected artwork close to any viewport edge
    LaunchedEffect(activeDragTarget, isPlaying) {
        if ((activeDragTarget == SelectionHitTarget.MOVE || activeDragTarget == SelectionHitTarget.MOVE_HANDLE) && !isPlaying) {
            var lastTickNs = System.nanoTime()
            while (true) {
                delay(16L)
                val nowNs = System.nanoTime()
                val dt = ((nowNs - lastTickNs) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
                lastTickNs = nowNs
                val ptr = lastDragScreenPos ?: continue
                val (vx, vy) = SelectionInteractionEngine.computeAutoPanVelocityPxPerSec(
                    touchX = ptr.x,
                    touchY = ptr.y,
                    containerW = containerW,
                    containerH = containerH,
                    density = densityPx,
                )
                if (vx != 0f || vy != 0f) {
                    val panDx = vx * dt
                    val panDy = vy * dt
                    val z = currentZoom
                    val (maxPanX, maxPanY) = computeCanvasPanBounds(
                        measuredCanvasW, measuredCanvasH, containerW, containerH, z,
                        allowExtendedMargin = true,
                    )
                    val curP = currentPan
                    val nextP = Offset(
                        x = (curP.x + panDx).coerceIn(-maxPanX, maxPanX),
                        y = (curP.y + panDy).coerceIn(-maxPanY, maxPanY),
                    )
                    val appliedPanDx = nextP.x - curP.x
                    val appliedPanDy = nextP.y - curP.y
                    if (kotlin.math.abs(appliedPanDx) > 0.05f || kotlin.math.abs(appliedPanDy) > 0.05f) {
                        currentOnZoomPanChange(z, nextP)
                        val (cdx, cdy) = SelectionInteractionEngine.screenDeltaToCanvasNorm(
                            dxPx = -appliedPanDx,
                            dyPx = -appliedPanDy,
                            canvasW = measuredCanvasW,
                            canvasH = measuredCanvasH,
                            zoom = z,
                            flipHorizontal = currentFlipH,
                            flipVertical = currentFlipV,
                        )
                        currentOnSelectDrag(cdx, cdy)
                        dragDeltaPx = Offset(dragDeltaPx.x - appliedPanDx, dragDeltaPx.y - appliedPanDy)
                    }
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged {
                containerW = it.width.toFloat().coerceAtLeast(1f)
                containerH = it.height.toFloat().coerceAtLeast(1f)
            }
            .pointerInput(Unit) {
                // Runs in unscaled, unflipped screen coordinates so pinch-zoom, 2-finger pan,
                // palm-pan (stylus mode), and Hand Pan mode all feel 1:1 with zero flip/scale bugs.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (playingState) return@awaitEachGesture

                    val startMs = System.currentTimeMillis()
                    var gestureZoom = currentZoom
                    var gesturePan = currentPan
                    var isMultiTouch = false
                    var maxPtrCount = 1
                    var totalMultiMove = 0f
                    val isSingleFingerPan = currentPanMode || (currentStylusOnly && down.type != PointerType.Stylus)
                    var singlePanMoved = false

                    // Unclipped, viewport-space selection manipulation (Move / Move Pill / Resize / Rotate)
                    // Runs before the clipped Canvas so cut-outs near or outside edges stay 100% grabbable
                    // and follow touch, stylus, and mouse 1:1 across any zoom or flip!
                    val outerSelIds = buildSet {
                        currentSelectedId?.let { add(it) }
                        addAll(currentSelectedIds)
                    }
                    var outerTarget = SelectionHitTarget.NONE
                    var outerPivotNormX = 0.5f
                    var outerPivotNormY = 0.5f
                    var outerCenterScreenX = containerW * 0.5f
                    var outerCenterScreenY = containerH * 0.5f
                    var outerLastScreenPos = down.position
                    var outerDragCheckpoint = false

                    if (!isSingleFingerPan && currentTool == DrawingTool.SELECT &&
                        currentSelectMode != SelectMode.LAYER && outerSelIds.isNotEmpty()
                    ) {
                        val selUnlocked = currentProject.layers.none { layer ->
                            layer.isVisible &&
                                layer.frames.getOrNull(currentFrameIdx)?.elements?.any { it.id in outerSelIds && it.isLocked } == true
                        }
                        if (selUnlocked) {
                            val activeFrame = currentProject.layers.getOrNull(currentLayerIdx)?.frames?.getOrNull(currentFrameIdx)
                            val isSingleText = outerSelIds.size == 1 &&
                                activeFrame?.elements?.firstOrNull { it.id in outerSelIds }?.textContent != null
                            val b = CanvasRenderer.computeProjectSelectionBounds(
                                currentProject,
                                currentFrameIdx,
                                outerSelIds,
                                currentSoloLayerIdx,
                            )
                            if (b != null) {
                                val layout = SelectionInteractionEngine.computeHandleLayout(
                                    boundsNorm = b,
                                    canvasW = measuredCanvasW,
                                    canvasH = measuredCanvasH,
                                    containerW = containerW,
                                    containerH = containerH,
                                    zoom = currentZoom,
                                    panX = currentPan.x,
                                    panY = currentPan.y,
                                    flipHorizontal = currentFlipH,
                                    flipVertical = currentFlipV,
                                    density = densityPx,
                                )
                                val lassoScreen = SelectionInteractionEngine.lassoToScreenPoints(
                                    lassoNorm = currentSelectedLassoPolygon,
                                    canvasW = measuredCanvasW,
                                    canvasH = measuredCanvasH,
                                    containerW = containerW,
                                    containerH = containerH,
                                    zoom = currentZoom,
                                    panX = currentPan.x,
                                    panY = currentPan.y,
                                    flipHorizontal = currentFlipH,
                                    flipVertical = currentFlipV,
                                )
                                val (downNormX, downNormY) = SelectionInteractionEngine.screenToCanvasNorm(
                                    screenX = down.position.x,
                                    screenY = down.position.y,
                                    canvasW = measuredCanvasW,
                                    canvasH = measuredCanvasH,
                                    containerW = containerW,
                                    containerH = containerH,
                                    zoom = currentZoom,
                                    panX = currentPan.x,
                                    panY = currentPan.y,
                                    flipHorizontal = currentFlipH,
                                    flipVertical = currentFlipV,
                                )
                                val directHit = SelectionInteractionEngine.hasDirectSelectedElementHit(
                                    project = currentProject,
                                    frameIndex = currentFrameIdx,
                                    normX = downNormX,
                                    normY = downNormY,
                                    selectedIds = outerSelIds,
                                    soloLayerIndex = currentSoloLayerIdx,
                                )
                                val hit = SelectionInteractionEngine.hitTestSelection(
                                    touchX = down.position.x,
                                    touchY = down.position.y,
                                    layout = layout,
                                    selectedLassoScreenPoly = lassoScreen,
                                    density = densityPx,
                                    allowResizeAndRotate = !isSingleText,
                                    moveOnlyLocked = currentSelectionMoveOnly,
                                    hasDirectElementHit = directHit,
                                )
                                if (hit != SelectionHitTarget.NONE) {
                                    outerTarget = hit
                                    outerPivotNormX = b.centerX()
                                    outerPivotNormY = b.centerY()
                                    outerCenterScreenX = layout.centerXPx
                                    outerCenterScreenY = layout.centerYPx
                                    activeDragTarget = hit
                                    dragDeltaPx = Offset.Zero
                                    dragScaleFactor = 1f
                                    dragAngleDeg = 0f
                                    lastDragScreenPos = down.position
                                    down.consume()
                                }
                            }
                        }
                    }

                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size > maxPtrCount) maxPtrCount = pressed.size

                        if (pressed.size >= 2) {
                            if (outerTarget != SelectionHitTarget.NONE) {
                                outerTarget = SelectionHitTarget.NONE
                                activeDragTarget = SelectionHitTarget.NONE
                                lastDragScreenPos = null
                            }
                            if (!isMultiTouch) {
                                isMultiTouch = true
                                gestureZoom = currentZoom
                                gesturePan = currentPan
                            }
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val rotChange = event.calculateRotation()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            totalMultiMove += hypot(panChange.x, panChange.y) +
                                kotlin.math.abs(zoomChange - 1f) * 80f +
                                kotlin.math.abs(rotChange) * 2f

                            if (currentShowGuides &&
                                (currentProject.guideConfig.mode == GuideMode.RULER || currentProject.guideConfig.mode == GuideMode.ELLIPSE) &&
                                kotlin.math.abs(rotChange) > 0.35f
                            ) {
                                val g = currentProject.guideConfig
                                var nextDeg = g.angleDeg + rotChange
                                while (nextDeg > 90f) nextDeg -= 180f
                                while (nextDeg < -90f) nextDeg += 180f
                                val clamped = nextDeg.coerceIn(-90f, 90f)
                                currentOnGuideGesture(g.copy(angleDeg = clamped))
                                currentOnRulerGesture(g.centerX, g.centerY, clamped)
                            }

                            if (zoomChange != 1f || panChange != Offset.Zero) {
                                val safeCentroid = if (centroid == Offset.Unspecified) {
                                    Offset(containerW * 0.5f, containerH * 0.5f)
                                } else centroid
                                val (nextZ, nextP) = computeFocalZoomPan(
                                    currentZoom = gestureZoom,
                                    currentPan = gesturePan,
                                    zoomChange = zoomChange,
                                    panChangeScreen = panChange,
                                    centroidScreen = safeCentroid,
                                    containerW = containerW,
                                    containerH = containerH,
                                    canvasW = measuredCanvasW,
                                    canvasH = measuredCanvasH,
                                )
                                gestureZoom = nextZ
                                gesturePan = nextP
                                currentOnZoomPanChange(nextZ, nextP)
                            }
                            event.changes.forEach { it.consume() }
                        } else if (outerTarget != SelectionHitTarget.NONE && !isMultiTouch && pressed.size == 1) {
                            val ch = pressed.first()
                            val pos = ch.position
                            lastDragScreenPos = pos
                            when (outerTarget) {
                                SelectionHitTarget.MOVE, SelectionHitTarget.MOVE_HANDLE -> {
                                    val dxPx = pos.x - outerLastScreenPos.x
                                    val dyPx = pos.y - outerLastScreenPos.y
                                    if (hypot(dxPx, dyPx) >= 0.8f) {
                                        if (!outerDragCheckpoint) {
                                            currentOnDragStart()
                                            outerDragCheckpoint = true
                                        }
                                        val (cdx, cdy) = SelectionInteractionEngine.screenDeltaToCanvasNorm(
                                            dxPx = dxPx,
                                            dyPx = dyPx,
                                            canvasW = measuredCanvasW,
                                            canvasH = measuredCanvasH,
                                            zoom = currentZoom,
                                            flipHorizontal = currentFlipH,
                                            flipVertical = currentFlipV,
                                        )
                                        currentOnSelectDrag(cdx, cdy)
                                        dragDeltaPx = Offset(dragDeltaPx.x + dxPx, dragDeltaPx.y + dyPx)
                                        outerLastScreenPos = pos
                                    }
                                }
                                SelectionHitTarget.RESIZE_TL,
                                SelectionHitTarget.RESIZE_TR,
                                SelectionHitTarget.RESIZE_BL,
                                SelectionHitTarget.RESIZE_BR -> {
                                    val prevDist = hypot(outerLastScreenPos.x - outerCenterScreenX, outerLastScreenPos.y - outerCenterScreenY)
                                    val curDist = hypot(pos.x - outerCenterScreenX, pos.y - outerCenterScreenY)
                                    if (prevDist > 12f && curDist > 12f) {
                                        val factor = (curDist / prevDist).coerceIn(0.82f, 1.22f)
                                        if (kotlin.math.abs(factor - 1f) > 0.004f) {
                                            if (!outerDragCheckpoint) {
                                                currentOnDragStart()
                                                outerDragCheckpoint = true
                                            }
                                            currentOnTransformDelta(factor, 0f, outerPivotNormX, outerPivotNormY)
                                            dragScaleFactor = (dragScaleFactor * factor).coerceIn(0.15f, 8f)
                                            outerLastScreenPos = pos
                                        }
                                    }
                                }
                                SelectionHitTarget.ROTATE -> {
                                    val prevAng = Math.toDegrees(
                                        atan2((outerLastScreenPos.y - outerCenterScreenY).toDouble(), (outerLastScreenPos.x - outerCenterScreenX).toDouble())
                                    ).toFloat()
                                    val curAng = Math.toDegrees(
                                        atan2((pos.y - outerCenterScreenY).toDouble(), (pos.x - outerCenterScreenX).toDouble())
                                    ).toFloat()
                                    var deltaDeg = curAng - prevAng
                                    if (deltaDeg > 180f) deltaDeg -= 360f
                                    if (deltaDeg < -180f) deltaDeg += 360f
                                    if (kotlin.math.abs(deltaDeg) > 0.35f) {
                                        if (!outerDragCheckpoint) {
                                            currentOnDragStart()
                                            outerDragCheckpoint = true
                                        }
                                        val flipSign = if (currentFlipH != currentFlipV) -1f else 1f
                                        currentOnTransformDelta(1f, deltaDeg * flipSign, outerPivotNormX, outerPivotNormY)
                                        dragAngleDeg += deltaDeg
                                        outerLastScreenPos = pos
                                    }
                                }
                                SelectionHitTarget.NONE -> Unit
                            }
                            ch.consume()
                        } else if (isSingleFingerPan && !isMultiTouch && pressed.size == 1) {
                            val ch = pressed.first()
                            val d = ch.positionChange()
                            if (d != Offset.Zero) {
                                singlePanMoved = true
                                val (maxPanX, maxPanY) = computeCanvasPanBounds(
                                    measuredCanvasW, measuredCanvasH, containerW, containerH, gestureZoom,
                                    allowExtendedMargin = outerSelIds.isNotEmpty(),
                                )
                                val nextPan = Offset(
                                    x = (gesturePan.x + d.x).coerceIn(-maxPanX, maxPanX),
                                    y = (gesturePan.y + d.y).coerceIn(-maxPanY, maxPanY),
                                )
                                gesturePan = nextPan
                                currentOnZoomPanChange(gestureZoom, nextPan)
                                ch.consume()
                            }
                        } else if (isMultiTouch && pressed.size == 1) {
                            // Keep consuming tail finger lift after a pinch so no stray dot is drawn.
                            pressed.first().consume()
                        }

                        if (pressed.isEmpty()) break
                    }

                    if (outerTarget != SelectionHitTarget.NONE) {
                        activeDragTarget = SelectionHitTarget.NONE
                        lastDragScreenPos = null
                    }
                    val elapsed = System.currentTimeMillis() - startMs
                    if (isMultiTouch && elapsed < 340L && totalMultiMove < 26f) {
                        if (maxPtrCount >= 3) currentOnThreeFingerRedo()
                        else if (maxPtrCount == 2) currentOnTwoFingerUndo()
                    } else if (singlePanMoved) {
                        // Pan already applied smoothly.
                    }
                }
            }
            .padding(outerPad),
        contentAlignment = Alignment.Center,
    ) {
        val (targetW, targetH) = computeFitCanvasBounds(
            availableWidth = maxWidth.value,
            availableHeight = maxHeight.value,
            aspectRatio = project.aspectRatio,
        )

        LaunchedEffect(measuredCanvasW, measuredCanvasH, zoom, panOffset, flipHorizontal, flipVertical, virtualControllerManager) {
            virtualControllerManager?.syncViewportTransform(
                canvasWidthPx = measuredCanvasW,
                canvasHeightPx = measuredCanvasH,
                zoom = zoom,
                panX = panOffset.x,
                panY = panOffset.y,
                flipHorizontal = flipHorizontal,
                flipVertical = flipVertical,
            )
        }

        Box(
            modifier = Modifier
                .size(width = targetW.dp, height = targetH.dp)
                .onSizeChanged {
                    measuredCanvasW = it.width.toFloat().coerceAtLeast(1f)
                    measuredCanvasH = it.height.toFloat().coerceAtLeast(1f)
                }
                .graphicsLayer {
                    scaleX = zoom * if (flipHorizontal) -1f else 1f
                    scaleY = zoom * if (flipVertical) -1f else 1f
                    translationX = panOffset.x
                    translationY = panOffset.y
                }
                .then(if (isFullscreen) Modifier else Modifier.shadow(8.dp, canvasShape))
                .clip(canvasShape)
                .border(
                    width = when {
                        project.onionSkin.enabled && !isPlaying -> 1.5.dp
                        isFullscreen -> 0.5.dp
                        else -> 1.dp
                    },
                    color = when {
                        project.onionSkin.enabled && !isPlaying -> BrandPink.copy(alpha = 0.55f)
                        isFullscreen -> StudioOutline.copy(alpha = 0.45f)
                        else -> StudioOutline
                    },
                    shape = canvasShape,
                )
                .background(Color(project.backgroundColorArgb))
                .testTag("animation_drawing_canvas"),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(project.id, currentFrameIndex, activeLayerIndex) {
                        awaitEachGesture {
                            val firstDown = awaitFirstDown(requireUnconsumed = false)
                            val canvasW = size.width.toFloat().coerceAtLeast(1f)
                            val canvasH = size.height.toFloat().coerceAtLeast(1f)

                            if (playingState) {
                                do {
                                    val e = awaitPointerEvent()
                                } while (e.changes.any { it.pressed })
                                return@awaitEachGesture
                            }

                            val isPalmPanOnly = currentPanMode || (currentStylusOnly && firstDown.type != PointerType.Stylus)
                            if (isPalmPanOnly || firstDown.isConsumed || activeDragTarget != SelectionHitTarget.NONE) {
                                do {
                                    val e = awaitPointerEvent()
                                } while (e.changes.any { it.pressed })
                                return@awaitEachGesture
                            }
                            var isMultiTouch = false
                            var maxPointerCount = 1
                            var totalMultiMove = 0f
                            val gestureStartMs = System.currentTimeMillis()
                            val rawStart = NormalizedPoint(
                                (firstDown.position.x / canvasW).coerceIn(-0.05f, 1.05f),
                                (firstDown.position.y / canvasH).coerceIn(-0.05f, 1.05f),
                                pressure = 0.55f,
                            )
                            val tool = currentTool

                            val startNorm = if (!isPalmPanOnly && (tool == DrawingTool.DRAW || tool == DrawingTool.SHAPES) &&
                                (currentProject.guideConfig.mode == GuideMode.RULER || currentProject.guideConfig.mode == GuideMode.ELLIPSE)
                            ) {
                                GuideSnapEngine.snapPointToGuide(rawStart, rawStart, currentProject.guideConfig)
                            } else rawStart

                            val points = mutableListOf(startNorm)
                            val lassoPts = mutableListOf<NormalizedPoint>()
                            var lastPos = firstDown.position
                            var lastTimeMs = System.currentTimeMillis()
                            var dragged = false
                            var draggingLassoSelection = false
                            var draggingTextElement = false
                            var dragCheckpointRecorded = false
                            var draggingNodeElementId: String? = null
                            var draggingNodePointIdx = -1
                            var draggingTransformMode = 0 // 0 = none, 1 = resize corner, 2 = rotate knob
                            var transformPivotX = 0.5f
                            var transformPivotY = 0.5f
                            var draggingRigPivot = false
                            // 0=none, 1=ruler pivot, 2=ruler rot, 3=ellipse pivot, 4=ellipse rx, 5=ellipse ry,
                            // 6=ellipse rot, 7=persp vp1, 8=persp vp2, 9=persp horizon
                            var draggingGuideMode = 0
                            var guideGrabOffsetX = 0f
                            var guideGrabOffsetY = 0f

                            if (!isPalmPanOnly && currentShowGuides && currentProject.guideConfig.mode != GuideMode.OFF) {
                                val guide = currentProject.guideConfig
                                val hitRadiusPx = (kotlin.math.min(canvasW, canvasH) * 0.088f).coerceIn(30f, 68f)
                                when (guide.mode) {
                                    GuideMode.RULER -> {
                                        val distPivotPx = hypot((rawStart.x - guide.centerX) * canvasW, (rawStart.y - guide.centerY) * canvasH)
                                        if (distPivotPx <= hitRadiusPx) {
                                            draggingGuideMode = 1
                                            guideGrabOffsetX = rawStart.x - guide.centerX
                                            guideGrabOffsetY = rawStart.y - guide.centerY
                                        } else {
                                            val (hLeft, hRight) = CanvasRenderer.rulerHandlesNorm(guide, canvasW, canvasH)
                                            val dLeft = hypot((rawStart.x - hLeft.first) * canvasW, (rawStart.y - hLeft.second) * canvasH)
                                            val dRight = hypot((rawStart.x - hRight.first) * canvasW, (rawStart.y - hRight.second) * canvasH)
                                            if (dLeft <= hitRadiusPx || dRight <= hitRadiusPx) {
                                                draggingGuideMode = 2
                                            }
                                        }
                                    }
                                    GuideMode.ELLIPSE -> {
                                        val handles = CanvasRenderer.ellipseHandlesNorm(guide, canvasW, canvasH)
                                        val dPivot = hypot((rawStart.x - guide.centerX) * canvasW, (rawStart.y - guide.centerY) * canvasH)
                                        val dRot = hypot((rawStart.x - handles.rotateHandle.first) * canvasW, (rawStart.y - handles.rotateHandle.second) * canvasH)
                                        val dRx = hypot((rawStart.x - handles.rxHandle.first) * canvasW, (rawStart.y - handles.rxHandle.second) * canvasH)
                                        val dRy = hypot((rawStart.x - handles.ryHandle.first) * canvasW, (rawStart.y - handles.ryHandle.second) * canvasH)
                                        when {
                                            dRot <= hitRadiusPx -> draggingGuideMode = 6
                                            dRx <= hitRadiusPx -> draggingGuideMode = 4
                                            dRy <= hitRadiusPx -> draggingGuideMode = 5
                                            dPivot <= hitRadiusPx -> {
                                                draggingGuideMode = 3
                                                guideGrabOffsetX = rawStart.x - guide.centerX
                                                guideGrabOffsetY = rawStart.y - guide.centerY
                                            }
                                        }
                                    }
                                    GuideMode.PERSPECTIVE_1PT, GuideMode.PERSPECTIVE_2PT -> {
                                        val vp1PxX = (guide.vp1X * canvasW).coerceIn(18f, canvasW - 18f)
                                        val hyPx = (guide.horizonY * canvasH).coerceIn(14f, canvasH - 14f)
                                        val ptrX = rawStart.x * canvasW
                                        val ptrY = rawStart.y * canvasH
                                        val dVp1 = hypot(ptrX - vp1PxX, ptrY - hyPx)
                                        val dVp2 = if (guide.mode == GuideMode.PERSPECTIVE_2PT) {
                                            val vp2PxX = (guide.vp2X * canvasW).coerceIn(18f, canvasW - 18f)
                                            hypot(ptrX - vp2PxX, ptrY - hyPx)
                                        } else Float.MAX_VALUE
                                        val (hhX, hhY) = CanvasRenderer.perspectiveHorizonHandleNorm(guide)
                                        val dHorizon = hypot(ptrX - hhX * canvasW, ptrY - hhY * canvasH)
                                        when {
                                            dVp1 <= hitRadiusPx && dVp1 <= dVp2 -> {
                                                draggingGuideMode = 7
                                                guideGrabOffsetX = rawStart.x - guide.vp1X
                                                guideGrabOffsetY = rawStart.y - guide.horizonY
                                            }
                                            dVp2 <= hitRadiusPx -> {
                                                draggingGuideMode = 8
                                                guideGrabOffsetX = rawStart.x - guide.vp2X
                                                guideGrabOffsetY = rawStart.y - guide.horizonY
                                            }
                                            dHorizon <= hitRadiusPx -> {
                                                draggingGuideMode = 9
                                                guideGrabOffsetY = rawStart.y - guide.horizonY
                                            }
                                        }
                                    }
                                    GuideMode.OFF -> {}
                                }
                            }

                            if (draggingGuideMode == 0 && !isPalmPanOnly && currentShowRigOverlay) {
                                val resolvedT = SceneSequenceEngine.resolveHierarchyTransform(currentProject.layers, currentLayerIdx, currentFrameIdx)
                                val pivotX = 0.5f + resolvedT.offsetX
                                val pivotY = 0.5f + resolvedT.offsetY
                                if (hypot(startNorm.x - pivotX, startNorm.y - pivotY) < 0.065f) {
                                    draggingRigPivot = true
                                }
                            }

                            if (draggingGuideMode == 0 && !draggingRigPivot && !isPalmPanOnly && tool == DrawingTool.TEXT) {
                                if (currentOnTextTap(startNorm.x, startNorm.y)) {
                                    draggingTextElement = true
                                }
                            } else if (draggingGuideMode == 0 && !draggingRigPivot && !isPalmPanOnly && tool == DrawingTool.SELECT) {
                                val frame = currentProject.layers.getOrNull(currentLayerIdx)?.frames?.getOrNull(currentFrameIdx)
                                val activeSelIds = buildSet {
                                    currentSelectedId?.let { add(it) }
                                    addAll(currentSelectedIds)
                                }
                                val selUnlocked = activeSelIds.isNotEmpty() &&
                                    currentProject.layers.none { layer ->
                                        layer.isVisible &&
                                            layer.frames.getOrNull(currentFrameIdx)?.elements?.any { it.id in activeSelIds && it.isLocked } == true
                                    }
                                // Check interactive transform handles first (top rotate knob & 4 corner resize rings)
                                if (selUnlocked && currentSelectMode != SelectMode.LAYER) {
                                    val isSingleText = activeSelIds.size == 1 &&
                                        frame?.elements?.firstOrNull { it.id in activeSelIds }?.textContent != null
                                    if (!isSingleText) {
                                        val b = CanvasRenderer.computeProjectSelectionBounds(
                                            currentProject,
                                            currentFrameIdx,
                                            activeSelIds,
                                            currentSoloLayerIdx,
                                        )
                                        if (b != null) {
                                            transformPivotX = b.centerX()
                                            transformPivotY = b.centerY()
                                            val (rx, ry) = CanvasRenderer.rotationHandleNorm(b)
                                            if (hypot(startNorm.x - rx, startNorm.y - ry) < 0.055f) {
                                                draggingTransformMode = 2
                                            } else {
                                                val corners = arrayOf(
                                                    b.left to b.top,
                                                    b.right to b.top,
                                                    b.left to b.bottom,
                                                    b.right to b.bottom,
                                                )
                                                if (corners.any { (cx, cy) -> hypot(startNorm.x - cx, startNorm.y - cy) < 0.052f }) {
                                                    draggingTransformMode = 1
                                                }
                                            }
                                        }
                                    }
                                }
                                if (draggingTransformMode == 0 && currentSelectMode == SelectMode.STROKE) {
                                    val selEl = if (frame != null && currentSelectedId != null && currentSelectedIds.isEmpty()) {
                                        frame.elements.firstOrNull { it.id == currentSelectedId }
                                    } else null
                                    // Only allow single-vertex node editing on an unlocked, ungrouped single stroke
                                    if (selEl != null && !selEl.isLocked && selEl.groupId == null && selEl.points.isNotEmpty() && selEl.textContent == null) {
                                        val hitIdx = selEl.points.indices.minByOrNull { idx ->
                                            val pt = selEl.points[idx]
                                            hypot(startNorm.x - pt.x, startNorm.y - pt.y)
                                        }
                                        if (hitIdx != null && hypot(startNorm.x - selEl.points[hitIdx].x, startNorm.y - selEl.points[hitIdx].y) < 0.05f) {
                                            draggingNodeElementId = selEl.id
                                            draggingNodePointIdx = hitIdx
                                        }
                                    }
                                    if (draggingNodeElementId == null) {
                                        val hitEl = if (frame != null) CanvasRenderer.findElementAt(frame, startNorm.x, startNorm.y) else null
                                        val alreadyInMultiSel = hitEl != null && currentSelectedIds.size > 1 && hitEl.id in currentSelectedIds
                                        if (!alreadyInMultiSel) {
                                            currentOnSelectTap(startNorm.x, startNorm.y)
                                        }
                                    }
                                } else if (draggingTransformMode == 0 && currentSelectMode == SelectMode.LASSO) {
                                    val hasSel = activeSelIds.isNotEmpty()
                                    val inSelectedLasso = hasSel && currentSelectedLassoPolygon.size >= 3 &&
                                        CanvasRenderer.pointInPolygon(startNorm.x, startNorm.y, currentSelectedLassoPolygon)
                                    val inBounds = if (hasSel) {
                                        CanvasRenderer.computeProjectSelectionBounds(
                                            currentProject,
                                            currentFrameIdx,
                                            activeSelIds,
                                            currentSoloLayerIdx,
                                        )?.let { b ->
                                            val pad = 0.025f
                                            startNorm.x in (b.left - pad)..(b.right + pad) &&
                                                startNorm.y in (b.top - pad)..(b.bottom + pad)
                                        } ?: false
                                    } else false
                                    val directHit = if (hasSel && !inSelectedLasso && !inBounds) {
                                        currentProject.layers.withIndex().any { (idx, layer) ->
                                            if (!layer.isVisible || layer.isLocked) return@any false
                                            if (currentSoloLayerIdx != null && idx != currentSoloLayerIdx) return@any false
                                            val f = layer.frames.getOrNull(currentFrameIdx) ?: return@any false
                                            val t = SceneSequenceEngine.resolveHierarchyTransform(currentProject.layers, idx, currentFrameIdx)
                                            val hitEl = CanvasRenderer.findElementAt(f, startNorm.x, startNorm.y, overrideTransform = t)
                                            hitEl != null && hitEl.id in activeSelIds
                                        }
                                    } else false
                                    if (inSelectedLasso || inBounds || directHit) {
                                        draggingLassoSelection = true
                                    } else {
                                        LassoEngine.appendFreehandPoint(lassoPts, startNorm)
                                        lassoPolygon = lassoPts.toList()
                                    }
                                }
                            }

                            if (draggingGuideMode == 0 && !draggingRigPivot && !isPalmPanOnly && (tool == DrawingTool.DRAW || tool == DrawingTool.ERASER)) {
                                if (tool == DrawingTool.DRAW && (currentStyle == BrushStyle.SMUDGE || currentStyle == BrushStyle.BLUR_BRUSH)) {
                                    onSmudgeStart(rawStart.x.coerceIn(0f, 1f), rawStart.y.coerceIn(0f, 1f))
                                }
                                activeStroke = StrokeElement(
                                    points = points.toList(),
                                    colorArgb = currentColor,
                                    strokeWidthNorm = currentSize,
                                    opacity = currentOpacity,
                                    brushStyle = currentStyle,
                                    isEraser = tool == DrawingTool.ERASER,
                                    tapered = currentStyle == BrushStyle.INK,
                                    brushTuning = currentTuning?.takeIf { !it.isDefault },
                                    blurStrength = currentBlurStrength.coerceIn(0.1f, 1f),
                                )
                            } else if (draggingGuideMode == 0 && !isPalmPanOnly && tool == DrawingTool.SHAPES) {
                                activeStroke = StrokeElement(
                                    points = listOf(startNorm, startNorm),
                                    colorArgb = currentColor,
                                    strokeWidthNorm = currentSize,
                                    opacity = currentOpacity,
                                    brushStyle = BrushStyle.PEN,
                                    shapeKind = currentShape,
                                    shapeFilled = currentFilled,
                                    gradientStyle = if (currentFilled) currentGradientStyle else GradientStyle.NONE,
                                    gradientEndColorArgb = if (currentFilled) currentGradientEnd else null,
                                )
                            }

                            while (true) {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount > maxPointerCount) maxPointerCount = pressedCount

                                if (pressedCount >= 2) {
                                    isMultiTouch = true
                                    activeStroke = null
                                    lassoPolygon = emptyList()
                                    if (event.changes.none { it.pressed }) break
                                    continue
                                }

                                if (pressedCount == 0) break

                                if (!isMultiTouch) {
                                    val change = event.changes.firstOrNull { it.id == firstDown.id } ?: event.changes.first()
                                    val pos = change.position
                                    val dist = hypot(pos.x - lastPos.x, pos.y - lastPos.y)
                                    val nowMs = System.currentTimeMillis()
                                    val dt = (nowMs - lastTimeMs).coerceAtLeast(1L).toFloat()
                                    val velocity = dist / dt
                                    val rawP = (1.30f - velocity * 0.42f).coerceIn(0.28f, 1.32f)
                                    val pressure = ((rawP / 1.32f).pow(currentPressureCurve.coerceIn(0.5f, 2.0f)) * 1.32f).coerceIn(0.25f, 1.45f)
                                    val rawX = (pos.x / canvasW).coerceIn(-0.08f, 1.08f)
                                    val rawY = (pos.y / canvasH).coerceIn(-0.08f, 1.08f)
                                    val norm = NormalizedPoint(x = rawX, y = rawY, pressure = pressure)
                                    if (draggingGuideMode != 0) {
                                        val g = currentProject.guideConfig
                                        val nextGuide = when (draggingGuideMode) {
                                            1 -> g.copy(
                                                centerX = (rawX - guideGrabOffsetX).coerceIn(0.05f, 0.95f),
                                                centerY = (rawY - guideGrabOffsetY).coerceIn(0.05f, 0.95f),
                                            )
                                            2 -> g.copy(
                                                angleDeg = CanvasRenderer.computeRulerAngleDeg(
                                                    g.centerX, g.centerY, rawX, rawY, canvasW, canvasH,
                                                ),
                                            )
                                            3 -> g.copy(
                                                centerX = (rawX - guideGrabOffsetX).coerceIn(0.05f, 0.95f),
                                                centerY = (rawY - guideGrabOffsetY).coerceIn(0.05f, 0.95f),
                                            )
                                            4 -> {
                                                val (rx, ry) = CanvasRenderer.computeEllipseRadii(g, rawX, rawY, canvasW, canvasH, axis = 1)
                                                g.copy(radiusX = rx, radiusY = ry)
                                            }
                                            5 -> {
                                                val (rx, ry) = CanvasRenderer.computeEllipseRadii(g, rawX, rawY, canvasW, canvasH, axis = 2)
                                                g.copy(radiusX = rx, radiusY = ry)
                                            }
                                            6 -> g.copy(
                                                angleDeg = CanvasRenderer.computeEllipseAngleDeg(
                                                    g.centerX, g.centerY, rawX, rawY, canvasW, canvasH,
                                                ),
                                            )
                                            7 -> g.copy(
                                                vp1X = (rawX - guideGrabOffsetX).coerceIn(0.02f, 0.98f),
                                                horizonY = (rawY - guideGrabOffsetY).coerceIn(0.05f, 0.95f),
                                            )
                                            8 -> g.copy(
                                                vp2X = (rawX - guideGrabOffsetX).coerceIn(0.02f, 0.98f),
                                                horizonY = (rawY - guideGrabOffsetY).coerceIn(0.05f, 0.95f),
                                            )
                                            9 -> g.copy(
                                                horizonY = (rawY - guideGrabOffsetY).coerceIn(0.05f, 0.95f),
                                            )
                                            else -> g
                                        }
                                        currentOnGuideGesture(nextGuide)
                                        if (draggingGuideMode == 1 || draggingGuideMode == 2) {
                                            currentOnRulerGesture(nextGuide.centerX, nextGuide.centerY, nextGuide.angleDeg)
                                        }
                                        lastPos = pos
                                        dragged = true
                                        change.consume()
                                        continue
                                    }
                                    if (draggingRigPivot) {
                                        val dx = (pos.x - lastPos.x) / canvasW
                                        val dy = (pos.y - lastPos.y) / canvasH
                                        if (kotlin.math.abs(dx) > 0.001f || kotlin.math.abs(dy) > 0.001f) {
                                            currentOnRigDrag(dx, dy)
                                            lastPos = pos
                                            dragged = true
                                        }
                                        change.consume()
                                        continue
                                    }
                                    when (tool) {
                                        DrawingTool.DRAW, DrawingTool.ERASER -> {
                                            if (dist >= 2.5f) {
                                                val snapped = if (tool == DrawingTool.DRAW) {
                                                    GuideSnapEngine.snapPointToGuide(norm, startNorm, currentProject.guideConfig)
                                                } else norm
                                                // Live lazy-brush stabilizer (exponential moving average)
                                                val s = currentStabilizer.coerceIn(0f, 0.85f)
                                                val prev = points.last()
                                                val alpha = 1f - s
                                                val smoothed = NormalizedPoint(
                                                    x = prev.x + (snapped.x - prev.x) * alpha,
                                                    y = prev.y + (snapped.y - prev.y) * alpha,
                                                    pressure = pressure,
                                                )
                                                points.add(smoothed)
                                                activeStroke = activeStroke?.copy(
                                                    colorArgb = currentColor,
                                                    points = points.toList(),
                                                )
                                                lastPos = pos
                                                lastTimeMs = nowMs
                                                dragged = true
                                            }
                                            change.consume()
                                        }
                                        DrawingTool.SHAPES -> {
                                            if (dist >= 2f) {
                                                val snappedEnd = GuideSnapEngine.snapPointToGuide(norm, startNorm, currentProject.guideConfig)
                                                activeStroke = activeStroke?.copy(points = listOf(startNorm, snappedEnd))
                                                lastPos = pos
                                                dragged = true
                                            }
                                            change.consume()
                                        }
                                        DrawingTool.TEXT -> {
                                            if (draggingTextElement) {
                                                val dx = (pos.x - lastPos.x) / canvasW
                                                val dy = (pos.y - lastPos.y) / canvasH
                                                if (kotlin.math.abs(dx) > 0.001f || kotlin.math.abs(dy) > 0.001f) {
                                                    if (!dragCheckpointRecorded) {
                                                        currentOnDragStart()
                                                        dragCheckpointRecorded = true
                                                    }
                                                    currentOnSelectDrag(dx, dy)
                                                    lastPos = pos
                                                    dragged = true
                                                }
                                            }
                                            change.consume()
                                        }
                                        DrawingTool.SELECT -> {
                                            if (draggingTransformMode == 1) {
                                                val prevX = (lastPos.x / canvasW)
                                                val prevY = (lastPos.y / canvasH)
                                                val prevDist = hypot(prevX - transformPivotX, prevY - transformPivotY)
                                                val curDist = hypot(rawX - transformPivotX, rawY - transformPivotY)
                                                if (prevDist > 0.015f && curDist > 0.015f) {
                                                    val factor = (curDist / prevDist).coerceIn(0.8f, 1.25f)
                                                    if (kotlin.math.abs(factor - 1f) > 0.004f) {
                                                        if (!dragCheckpointRecorded) {
                                                            currentOnDragStart()
                                                            dragCheckpointRecorded = true
                                                        }
                                                        currentOnTransformDelta(factor, 0f, transformPivotX, transformPivotY)
                                                        lastPos = pos
                                                        dragged = true
                                                    }
                                                }
                                            } else if (draggingTransformMode == 2) {
                                                val prevX = (lastPos.x / canvasW)
                                                val prevY = (lastPos.y / canvasH)
                                                val prevAng = Math.toDegrees(atan2((prevY - transformPivotY).toDouble(), (prevX - transformPivotX).toDouble())).toFloat()
                                                val curAng = Math.toDegrees(atan2((rawY - transformPivotY).toDouble(), (rawX - transformPivotX).toDouble())).toFloat()
                                                var deltaDeg = curAng - prevAng
                                                if (deltaDeg > 180f) deltaDeg -= 360f
                                                if (deltaDeg < -180f) deltaDeg += 360f
                                                if (kotlin.math.abs(deltaDeg) > 0.35f) {
                                                    if (!dragCheckpointRecorded) {
                                                        currentOnDragStart()
                                                        dragCheckpointRecorded = true
                                                    }
                                                    currentOnTransformDelta(1f, deltaDeg, transformPivotX, transformPivotY)
                                                    lastPos = pos
                                                    dragged = true
                                                }
                                            } else if (draggingNodeElementId != null && draggingNodePointIdx >= 0) {
                                                val nodeElId = draggingNodeElementId
                                                if (nodeElId != null) {
                                                    if (!dragCheckpointRecorded) {
                                                        currentOnDragStart()
                                                        dragCheckpointRecorded = true
                                                    }
                                                    currentOnEditNode(
                                                        nodeElId,
                                                        draggingNodePointIdx,
                                                        rawX.coerceIn(0.01f, 0.99f),
                                                        rawY.coerceIn(0.01f, 0.99f),
                                                    )
                                                    lastPos = pos
                                                    dragged = true
                                                }
                                            } else if (currentSelectMode == SelectMode.LASSO && !draggingLassoSelection) {
                                                if (LassoEngine.appendFreehandPoint(lassoPts, norm)) {
                                                    lassoPolygon = lassoPts.toList()
                                                    lastPos = pos
                                                    dragged = true
                                                }
                                            } else {
                                                val dx = (pos.x - lastPos.x) / canvasW
                                                val dy = (pos.y - lastPos.y) / canvasH
                                                if (kotlin.math.abs(dx) > 0.001f || kotlin.math.abs(dy) > 0.001f) {
                                                    if (!dragCheckpointRecorded) {
                                                        currentOnDragStart()
                                                        dragCheckpointRecorded = true
                                                    }
                                                    currentOnSelectDrag(dx, dy)
                                                    lastPos = pos
                                                    dragged = true
                                                }
                                            }
                                            change.consume()
                                        }
                                        DrawingTool.FILL, DrawingTool.EYEDROPPER -> {
                                            change.consume()
                                        }
                                        else -> {}
                                    }
                                }
                            }

                            val nowMs = System.currentTimeMillis()
                            val elapsed = nowMs - gestureStartMs
                            val isQuickTap = !isMultiTouch && !isPalmPanOnly && !dragged && elapsed < 280L
                            val isDoubleTap = isQuickTap &&
                                (gestureStartMs - lastTapTimeMs) in 1L..340L &&
                                hypot(firstDown.position.x - lastTapPos.x, firstDown.position.y - lastTapPos.y) < 56f

                            if (isMultiTouch) {
                                // Multi-touch Undo/Redo taps are now dispatched cleanly by the outer gesture handler.
                                lastTapTimeMs = 0L
                                lastTapWasDrawDot = false
                            } else if (!isPalmPanOnly) {
                                val doubleTappedText = draggingGuideMode == 0 && isDoubleTap && currentOnTextDoubleTap(startNorm.x, startNorm.y)
                                if (draggingGuideMode != 0) {
                                    lastTapTimeMs = 0L
                                    lastTapWasDrawDot = false
                                } else if (doubleTappedText) {
                                    if (lastTapWasDrawDot) {
                                        onTwoFingerUndo()
                                    }
                                    lastTapTimeMs = 0L
                                    lastTapWasDrawDot = false
                                } else {
                                    when (tool) {
                                        DrawingTool.DRAW, DrawingTool.ERASER -> {
                                            activeStroke?.let { if (it.points.isNotEmpty()) onStrokeCommit(it) }
                                            lastTapWasDrawDot = isQuickTap && (activeStroke?.points?.size ?: 0) <= 1
                                        }
                                        DrawingTool.SHAPES -> {
                                            if (dragged) activeStroke?.let { onStrokeCommit(it) }
                                            lastTapWasDrawDot = false
                                        }
                                        DrawingTool.TEXT -> {
                                            if (!draggingTextElement && !dragged) {
                                                currentOnClearSelection()
                                            }
                                            lastTapWasDrawDot = false
                                        }
                                        DrawingTool.SELECT -> {
                                            if (currentSelectMode == SelectMode.LASSO && !draggingLassoSelection) {
                                                if (lassoPts.size >= 3) {
                                                    val smoothed = LassoEngine.smoothLassoPoints(lassoPts.toList())
                                                    onLassoCommit(smoothed)
                                                } else if (isQuickTap) {
                                                    currentOnClearSelection()
                                                }
                                            }
                                            lastTapWasDrawDot = false
                                        }
                                        DrawingTool.FILL -> {
                                            onFillTap(startNorm.x.coerceIn(0f, 1f), startNorm.y.coerceIn(0f, 1f))
                                            lastTapWasDrawDot = false
                                        }
                                        DrawingTool.EYEDROPPER -> {
                                            onEyedropperTap(startNorm.x.coerceIn(0f, 1f), startNorm.y.coerceIn(0f, 1f))
                                            lastTapWasDrawDot = false
                                        }
                                        else -> {
                                            lastTapWasDrawDot = false
                                        }
                                    }
                                    if (isQuickTap) {
                                        lastTapTimeMs = nowMs
                                        lastTapPos = firstDown.position
                                    } else {
                                        lastTapTimeMs = 0L
                                    }
                                }
                            }
                            activeStroke = null
                            lassoPolygon = emptyList()
                        }
                    },
            ) {
                val rev = revision
                if (rev >= 0) {
                    drawIntoCanvas { canvas ->
                        val nc = canvas.nativeCanvas

                        // Cross-scene onion skin: faint ghost of previous scene's final frame on Scene 2+ F1
                        if (showCrossSceneOnion && !isPlaying && currentFrameIndex == 0 && project.activeSceneIndex > 0) {
                            val scenes = project.normalizedScenes()
                            val prevIdx = project.activeSceneIndex - 1
                            val prevScene = scenes.getOrNull(prevIdx)
                            if (prevScene != null) {
                                val prevProj = project.projectWithActiveScene(scenes, prevIdx)
                                val ghostSave = nc.saveLayerAlpha(0f, 0f, size.width, size.height, 64)
                                CanvasRenderer.drawProjectFrame(
                                    canvas = nc,
                                    project = prevProj,
                                    frameIndex = (prevScene.frameCount - 1).coerceAtLeast(0),
                                    width = size.width,
                                    height = size.height,
                                    includeOnionSkin = false,
                                    includeGrid = false,
                                    activeLayerIndex = (prevProj.layers.size - 1).coerceAtLeast(0),
                                    applyCamera = false,
                                )
                                nc.restoreToCount(ghostSave)
                            }
                        }

                        val activeLasso = if (!isPlaying) {
                            val vdcLasso = virtualControllerManager?.activeLassoPolygon.orEmpty()
                            if (lassoPolygon.isNotEmpty()) lassoPolygon else vdcLasso
                        } else emptyList()
                        val persistedLasso = if (!isPlaying) selectedLassoPolygon else emptyList()
                        val lassoPhase = when {
                            activeLasso.size >= 2 -> -((System.currentTimeMillis() / 32L) % 24L).toFloat()
                            persistedLasso.size >= 3 -> marchingAntsPhase
                            else -> 0f
                        }

                        CanvasRenderer.drawProjectFrame(
                            canvas = nc,
                            project = project,
                            frameIndex = currentFrameIndex,
                            width = size.width,
                            height = size.height,
                            includeOnionSkin = !isPlaying && project.onionSkin.enabled,
                            includeGrid = project.showGrid && !isPlaying,
                            activeLayerIndex = activeLayerIndex,
                            activeStroke = activeStroke ?: virtualControllerManager?.activeVirtualStroke,
                            showSymmetryGuides = !isPlaying && project.symmetryMode != com.example.data.model.SymmetryMode.OFF,
                            selectedElementId = if (!isPlaying) currentSelectedId else null,
                            selectedElementIds = if (!isPlaying) currentSelectedIds else emptySet(),
                            lassoPolygon = activeLasso,
                            selectedLassoPolygon = persistedLasso,
                            lassoDashPhase = lassoPhase,
                            soloLayerIndex = if (!isPlaying) soloLayerIndex else null,
                            applyCamera = applyCamera,
                            showCameraViewfinder = showCameraViewfinder,
                            showGuides = showGuides && !isPlaying,
                            showMotionHeatmap = showMotionHeatmap && !isPlaying,
                            showRigOverlay = showRigOverlay && !isPlaying,
                            activeDrawingColorArgb = brushColorArgb,
                            isDrawingNow = activeStroke != null || (virtualControllerManager?.activeVirtualStroke != null),
                            showElementSelectionOverlay = isPlaying || activeTool == DrawingTool.TEXT,
                        )

                        // M6 Motion-path arcs, spacing dots, clip event markers & loop seam overlay
                        if (showMotionArc && !isPlaying) {
                            CanvasRenderer.drawMotionArcsOverlay(
                                canvas = nc,
                                project = project,
                                activeLayerIndex = activeLayerIndex,
                                currentFrameIndex = currentFrameIndex,
                                width = size.width,
                                height = size.height,
                            )
                        }

                        // Editor-only numbered adaptive spatial grid overlay (never exported)
                        if (spatialGridOverlay.enabled && !isPlaying) {
                            com.example.engine.SpatialGridOverlayRenderer.drawOverlay(
                                canvas = nc,
                                project = project,
                                frameIndex = currentFrameIndex,
                                width = size.width,
                                height = size.height,
                                config = spatialGridOverlay,
                            )
                        }

                        // Human-visible pinned canvas notes (frame-scoped amber, global cyan; never exported)
                        if (!isPlaying && project.annotations.isNotEmpty()) {
                            CanvasRenderer.drawAnnotationsOverlay(
                                canvas = nc,
                                project = project,
                                currentFrameIndex = currentFrameIndex,
                                width = size.width,
                                height = size.height,
                            )
                        }

                        // Interactive parent-child puppet rig bone lines & draggable pivot handle
                        if (showRigOverlay && !isPlaying) {
                            val bonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = android.graphics.Color.argb(220, 0, 212, 255)
                                style = Paint.Style.STROKE
                                strokeWidth = 4f
                            }
                            val jointFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = android.graphics.Color.rgb(0, 212, 255)
                                style = Paint.Style.FILL
                            }
                            val byId = project.layers.mapIndexed { idx, l -> l.id to idx }.toMap()
                            project.layers.forEachIndexed { idx, layer ->
                                val t = SceneSequenceEngine.resolveHierarchyTransform(project.layers, idx, currentFrameIndex)
                                val cx = (0.5f + t.offsetX) * size.width
                                val cy = (0.5f + t.offsetY) * size.height
                                val pIdx = layer.parentLayerId?.let { byId[it] }
                                if (pIdx != null) {
                                    val pt = SceneSequenceEngine.resolveHierarchyTransform(project.layers, pIdx, currentFrameIndex)
                                    nc.drawLine((0.5f + pt.offsetX) * size.width, (0.5f + pt.offsetY) * size.height, cx, cy, bonePaint)
                                }
                                if (idx == activeLayerIndex) {
                                    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                        color = android.graphics.Color.argb(120, 255, 31, 113)
                                        style = Paint.Style.FILL
                                    }
                                    nc.drawCircle(cx, cy, 20f, ringPaint)
                                    nc.drawCircle(cx, cy, 9f, jointFill)
                                } else if (pIdx != null || project.layers.any { it.parentLayerId == layer.id }) {
                                    nc.drawCircle(cx, cy, 6f, jointFill)
                                }
                            }
                        }

                        // Draggable vector control-point node handles when editing a selected stroke/shape
                        if (!isPlaying && activeTool == DrawingTool.SELECT && selectMode == SelectMode.STROKE && currentSelectedId != null) {
                            val frame = project.layers.getOrNull(activeLayerIndex)?.frames?.getOrNull(currentFrameIndex)
                            val selEl = frame?.elements?.firstOrNull { it.id == currentSelectedId }
                            if (selEl != null && selEl.points.isNotEmpty() && selEl.textContent == null) {
                                val step = if (selEl.points.size > 16) (selEl.points.size / 12).coerceAtLeast(1) else 1
                                val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = android.graphics.Color.WHITE
                                    style = Paint.Style.FILL
                                }
                                val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = android.graphics.Color.rgb(255, 31, 113)
                                    style = Paint.Style.STROKE
                                    strokeWidth = 3.5f
                                }
                                var idx = 0
                                while (idx < selEl.points.size) {
                                    val pt = selEl.points[idx]
                                    val px = pt.x * size.width
                                    val py = pt.y * size.height
                                    nc.drawCircle(px, py, 9f, fillP)
                                    nc.drawCircle(px, py, 9f, strokeP)
                                    idx += step
                                }
                            }
                        }

                        // Real-time live scene transition overlay during Play All playback
                        if (isPlaying && liveTransitionFromBitmap != null && liveTransitionType != SceneTransition.CUT) {
                            val t = liveTransitionProgress.coerceIn(0f, 1f)
                            val dst = Rect(0, 0, size.width.toInt(), size.height.toInt())
                            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                            when (liveTransitionType) {
                                SceneTransition.CROSSFADE -> {
                                    p.alpha = ((1f - t) * 255f).toInt().coerceIn(0, 255)
                                    nc.drawBitmap(liveTransitionFromBitmap, null, dst, p)
                                }
                                SceneTransition.DIP_BLACK -> {
                                    if (t < 0.5f) {
                                        p.alpha = 255
                                        nc.drawBitmap(liveTransitionFromBitmap, null, dst, p)
                                        nc.drawColor(android.graphics.Color.argb((t * 2f * 255f).toInt().coerceIn(0, 255), 0, 0, 0))
                                    } else {
                                        nc.drawColor(android.graphics.Color.argb(((1f - (t - 0.5f) * 2f) * 255f).toInt().coerceIn(0, 255), 0, 0, 0))
                                    }
                                }
                                SceneTransition.WIPE_LEFT -> {
                                    val keepW = (size.width * (1f - t)).toInt().coerceIn(0, size.width.toInt())
                                    if (keepW > 0) {
                                        val src = Rect(0, 0, (liveTransitionFromBitmap.width * (1f - t)).toInt().coerceAtLeast(1), liveTransitionFromBitmap.height)
                                        val wipeDst = Rect(0, 0, keepW, size.height.toInt())
                                        nc.drawBitmap(liveTransitionFromBitmap, src, wipeDst, p)
                                    }
                                }
                                SceneTransition.SLIDE_LEFT -> {
                                    val shift = -(size.width * t)
                                    val slideDst = Rect(shift.toInt(), 0, (shift + size.width).toInt(), size.height.toInt())
                                    nc.drawBitmap(liveTransitionFromBitmap, null, slideDst, p)
                                }
                                SceneTransition.FLASH_WHITE -> {
                                    val flashAlpha = if (t < 0.5f) (t * 2f * 255f) else ((1f - t) * 2f * 255f)
                                    if (t < 0.5f) {
                                        nc.drawBitmap(liveTransitionFromBitmap, null, dst, p)
                                    }
                                    nc.drawColor(android.graphics.Color.argb(flashAlpha.toInt().coerceIn(0, 255), 255, 255, 255))
                                }
                                SceneTransition.CUT -> Unit
                            }
                        }
                    }
                }
            }

            if (virtualControllerManager != null && virtualControllerStore != null) {
                val loupeLasso = if (!isPlaying) {
                    val vdcLasso = virtualControllerManager.activeLassoPolygon
                    if (vdcLasso.size >= 2) vdcLasso else lassoPolygon
                } else emptyList()
                VirtualCanvasCursorLayer(
                    manager = virtualControllerManager,
                    store = virtualControllerStore,
                    project = project,
                    currentFrameIndex = currentFrameIndex,
                    activeLayerIndex = activeLayerIndex,
                    brushSizeNorm = brushSizeNorm,
                    isPlaying = isPlaying,
                    revision = revision,
                    soloLayerIndex = if (!isPlaying) soloLayerIndex else null,
                    activeLassoPolygon = loupeLasso,
                )
            }
        }

        // Unclipped, viewport-space selection manipulation overlay (constant-DP handles,
        // Move pill, marching ants, live drag feedback, and off-screen recovery indicator).
        if (!isPlaying && activeTool == DrawingTool.SELECT && selectMode != SelectMode.LAYER && activeSelIdsForOverlay.isNotEmpty()) {
            val selBounds = CanvasRenderer.computeProjectSelectionBounds(
                project = project,
                frameIndex = currentFrameIndex,
                selectedIds = activeSelIdsForOverlay,
                soloLayerIndex = soloLayerIndex,
            )
            if (selBounds != null) {
                val activeFrame = project.layers.getOrNull(activeLayerIndex)?.frames?.getOrNull(currentFrameIndex)
                val isSingleText = activeSelIdsForOverlay.size == 1 &&
                    activeFrame?.elements?.firstOrNull { it.id in activeSelIdsForOverlay }?.textContent != null
                val anyLocked = project.layers.any { layer ->
                    layer.isVisible &&
                        layer.frames.getOrNull(currentFrameIndex)?.elements?.any { it.id in activeSelIdsForOverlay && it.isLocked } == true
                }
                val layout = SelectionInteractionEngine.computeHandleLayout(
                    boundsNorm = selBounds,
                    canvasW = measuredCanvasW,
                    canvasH = measuredCanvasH,
                    containerW = containerW,
                    containerH = containerH,
                    zoom = zoom,
                    panX = panOffset.x,
                    panY = panOffset.y,
                    flipHorizontal = flipHorizontal,
                    flipVertical = flipVertical,
                    density = densityPx,
                )
                SelectionOverlayLayer(
                    layout = layout,
                    selectedLassoNorm = selectedLassoPolygon,
                    canvasW = measuredCanvasW,
                    canvasH = measuredCanvasH,
                    containerW = containerW,
                    containerH = containerH,
                    zoom = zoom,
                    panX = panOffset.x,
                    panY = panOffset.y,
                    flipHorizontal = flipHorizontal,
                    flipVertical = flipVertical,
                    marchingAntsPhase = marchingAntsPhase,
                    activeDragTarget = activeDragTarget,
                    isLocked = anyLocked,
                    allowResizeAndRotate = !isSingleText,
                    moveOnlyLocked = selectionMoveOnly,
                    dragDeltaPx = dragDeltaPx,
                    dragScaleFactor = dragScaleFactor,
                    dragAngleDeg = dragAngleDeg,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
fun FrameThumbnailCanvas(
    project: ProjectData,
    layerIndex: Int,
    frameIndex: Int,
    revision: Int,
    modifier: Modifier = Modifier,
) {
    val layer = project.layers.getOrNull(layerIndex)
    val frame = layer?.frames?.getOrNull(frameIndex)
    val hasGradient = layer?.backgroundGradientTopArgb != null && layer.backgroundGradientBottomArgb != null
    val isEmptyFrame = layer == null || (
        !hasGradient &&
            layer.staticImagePath == null &&
            frame?.backgroundImagePath == null &&
            (frame == null || frame.elements.isEmpty())
        )
    if (isEmptyFrame) {
        Box(modifier = modifier.background(Color(project.backgroundColorArgb)))
        return
    }

    var sizePx by remember { mutableStateOf(IntSize.Zero) }
    val thumbKey = remember(project.id, layer.id, frameIndex, revision, sizePx.width, sizePx.height) {
        if (sizePx.width <= 0 || sizePx.height <= 0) ""
        else com.example.engine.ThumbnailCache.buildKey(
            project = project,
            layerIndex = layerIndex,
            frameIndex = frameIndex,
            widthPx = sizePx.width.coerceIn(16, 320),
            heightPx = sizePx.height.coerceIn(16, 240),
        )
    }
    val cachedNow = remember(thumbKey, sizePx) {
        if (thumbKey.isEmpty()) null
        else com.example.engine.ThumbnailCache.getIfCached(
            project = project,
            layerIndex = layerIndex,
            frameIndex = frameIndex,
            widthPx = sizePx.width,
            heightPx = sizePx.height,
        )
    }
    val renderedBitmap by produceState<android.graphics.Bitmap?>(
        initialValue = cachedNow,
        key1 = thumbKey,
        key2 = sizePx,
    ) {
        if (thumbKey.isEmpty()) {
            value = null
            return@produceState
        }
        if (cachedNow != null && !cachedNow.isRecycled) {
            value = cachedNow
            return@produceState
        }
        val rendered = withContext(Dispatchers.Default) {
            com.example.engine.ThumbnailCache.getOrRender(
                project = project,
                layerIndex = layerIndex,
                frameIndex = frameIndex,
                widthPx = sizePx.width,
                heightPx = sizePx.height,
            )
        }
        value = rendered
    }
    val bgColor = remember(project.backgroundColorArgb) { Color(project.backgroundColorArgb) }
    Canvas(modifier = modifier.onSizeChanged { if (it != sizePx) sizePx = it }) {
        val bmp = renderedBitmap
        if (bmp != null && !bmp.isRecycled) {
            drawImage(
                image = bmp.asImageBitmap(),
                dstSize = IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)),
            )
        } else {
            drawRect(color = bgColor)
        }
    }
}

@Composable
fun ProjectPosterCanvas(
    project: ProjectData,
    frameIndex: Int,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        drawIntoCanvas { canvas ->
            CanvasRenderer.drawProjectFrame(
                canvas = canvas.nativeCanvas,
                project = project,
                frameIndex = frameIndex,
                width = size.width,
                height = size.height,
                includeOnionSkin = false,
                includeGrid = project.showGrid && project.layers.all { it.backgroundGradientTopArgb == null },
                activeLayerIndex = (project.layers.size - 1).coerceAtLeast(0),
            )
        }
    }
}
