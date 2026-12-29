package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.artist.AiStudioInspector
import com.example.ai.artist.ArtistInspectionRequest
import com.example.ai.artist.ArtistViewportMode
import com.example.data.model.ProjectData
import com.example.data.model.SkeletonData
import com.example.data.model.StrokeElement
import com.example.engine.SkeletonEngine
import com.example.engine.WeightBrushMode
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.hypot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Pure hit-test helper: returns nearest IK target ID within normalized radius, or null. */
fun findNearestIkTargetId(
    skeleton: SkeletonData,
    normX: Float,
    normY: Float,
    maxDistNorm: Float = 0.14f,
): String? = skeleton.ikTargets
    .filter { it.enabled }
    .map { it.id to hypot(it.targetX - normX, it.targetY - normY) }
    .filter { it.second <= maxDistNorm }
    .minByOrNull { it.second }
    ?.first

/** Pure hit-test helper: returns nearest IK pole-vector handle target ID within normalized radius, or null. */
fun findNearestPoleTargetId(
    skeleton: SkeletonData,
    normX: Float,
    normY: Float,
    maxDistNorm: Float = 0.11f,
): String? = skeleton.ikTargets
    .filter { it.enabled }
    .map { it.id to hypot(it.poleX - normX, it.poleY - normY) }
    .filter { it.second <= maxDistNorm }
    .minByOrNull { it.second }
    ?.first

/** Pure hit-test helper: returns nearest control-point index within normalized radius, or null. */
fun findNearestControlPointIndex(
    element: StrokeElement,
    normX: Float,
    normY: Float,
    maxDistNorm: Float = 0.14f,
): Int? = element.points
    .mapIndexed { idx, pt -> idx to hypot(pt.x - normX, pt.y - normY) }
    .filter { it.second <= maxDistNorm }
    .minByOrNull { it.second }
    ?.first

@Composable
private fun rememberFrameBackdropBitmap(
    project: ProjectData,
    currentFrameIndex: Int,
): Bitmap? {
    var bmp by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(project.updatedAt, currentFrameIndex) {
        bmp = withContext(Dispatchers.Default) {
            runCatching {
                AiStudioInspector.renderInspectionBitmap(
                    project = project,
                    frameIndex = currentFrameIndex,
                    request = ArtistInspectionRequest(mode = ArtistViewportMode.FULL_CANVAS),
                )
            }.getOrNull()
        }
    }
    return bmp
}

private enum class RigTouchMode(val label: String) {
    POSE_IK("Drag IK"),
    WEIGHT_PAINT("Paint Weight"),
}

/**
 * Interactive touch/stylus stage for dragging 2-bone IK targets and painting skin weights
 * directly onto the selected artwork at exact finger/stylus coordinates.
 */
@Composable
internal fun InteractiveRigTouchStage(
    project: ProjectData,
    currentFrameIndex: Int,
    skeleton: SkeletonData,
    selectedBoneId: String,
    selectedElement: StrokeElement?,
    brushMode: WeightBrushMode,
    brushStrength: Float,
    onDragIkTarget: (targetId: String, x: Float, y: Float) -> Unit,
    onDragPoleVector: (targetId: String, poleX: Float, poleY: Float) -> Unit = { _, _, _ -> },
    onPaintWeightAt: (centerX: Float, centerY: Float) -> Unit,
) {
    val backdrop = rememberFrameBackdropBitmap(project, currentFrameIndex)
    val worldPoses = remember(skeleton) { SkeletonEngine.evaluateWorldPoses(skeleton) }
    val (_, ikReach) = remember(skeleton) { SkeletonEngine.applyIkTargets(skeleton) }
    var touchMode by remember { mutableStateOf(RigTouchMode.POSE_IK) }
    var activeIkId by remember(skeleton.id) { mutableStateOf<String?>(null) }
    var draggingPole by remember(skeleton.id) { mutableStateOf(false) }
    var lastBrushPos by remember { mutableStateOf<Offset?>(null) }
    val weightBinding = remember(skeleton, selectedElement?.id) {
        selectedElement?.let { el -> skeleton.skinBindings.firstOrNull { it.elementId == el.id } }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            RigTouchMode.entries.forEach { mode ->
                FilterChip(
                    selected = touchMode == mode,
                    onClick = { touchMode = mode },
                    label = { Text(mode.label, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = if (mode == RigTouchMode.POSE_IK) OnionPrevBlue.copy(alpha = 0.25f) else BrandPink.copy(alpha = 0.25f),
                        selectedLabelColor = TextPrimary,
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("rig_touch_mode_${mode.name.lowercase()}"),
                )
            }
            Text(
                text = if (touchMode == RigTouchMode.POSE_IK) "Drag cyan ring / yellow pole" else "Tap/drag artwork",
                color = TextSecondary,
                fontSize = 10.sp,
                fontFamily = MonoFontFamily,
            )
        }

        val ratio = project.aspectRatio.coerceIn(0.65f, 1.9f)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(ratio)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0E1017))
                .pointerInput(skeleton.id, touchMode, selectedBoneId, selectedElement?.id, brushMode, brushStrength) {
                    detectTapGestures { pos ->
                        val nx = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0.02f, 0.98f)
                        val ny = (pos.y / size.height.coerceAtLeast(1)).coerceIn(0.02f, 0.98f)
                        if (touchMode == RigTouchMode.WEIGHT_PAINT && selectedElement != null && selectedBoneId.isNotBlank()) {
                            lastBrushPos = Offset(nx, ny)
                            onPaintWeightAt(nx, ny)
                        } else if (touchMode == RigTouchMode.POSE_IK) {
                            val poleHit = findNearestPoleTargetId(skeleton, nx, ny, maxDistNorm = 0.09f)
                            if (poleHit != null) {
                                activeIkId = poleHit
                                draggingPole = true
                                onDragPoleVector(poleHit, nx, ny)
                            } else {
                                val hit = findNearestIkTargetId(skeleton, nx, ny)
                                if (hit != null) {
                                    activeIkId = hit
                                    draggingPole = false
                                    onDragIkTarget(hit, nx, ny)
                                }
                            }
                        }
                    }
                }
                .pointerInput(skeleton.id, touchMode, selectedBoneId, selectedElement?.id, brushMode, brushStrength) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val nx = (start.x / size.width.coerceAtLeast(1)).coerceIn(0.02f, 0.98f)
                            val ny = (start.y / size.height.coerceAtLeast(1)).coerceIn(0.02f, 0.98f)
                            if (touchMode == RigTouchMode.POSE_IK) {
                                val poleHit = findNearestPoleTargetId(skeleton, nx, ny, maxDistNorm = 0.11f)
                                if (poleHit != null) {
                                    activeIkId = poleHit
                                    draggingPole = true
                                } else {
                                    activeIkId = findNearestIkTargetId(skeleton, nx, ny, maxDistNorm = 0.2f)
                                    draggingPole = false
                                }
                            } else if (selectedElement != null && selectedBoneId.isNotBlank()) {
                                lastBrushPos = Offset(nx, ny)
                                onPaintWeightAt(nx, ny)
                            }
                        },
                        onDragEnd = {
                            activeIkId = null
                            draggingPole = false
                        },
                        onDragCancel = {
                            activeIkId = null
                            draggingPole = false
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0.02f, 0.98f)
                            val ny = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0.02f, 0.98f)
                            if (touchMode == RigTouchMode.POSE_IK) {
                                val targetId = activeIkId ?: return@detectDragGestures
                                if (draggingPole) {
                                    onDragPoleVector(targetId, nx, ny)
                                } else {
                                    onDragIkTarget(targetId, nx, ny)
                                }
                            } else if (selectedElement != null && selectedBoneId.isNotBlank()) {
                                lastBrushPos = Offset(nx, ny)
                                onPaintWeightAt(nx, ny)
                            }
                        },
                    )
                }
                .testTag("interactive_rig_touch_stage"),
        ) {
            if (backdrop != null && !backdrop.isRecycled) {
                Image(
                    bitmap = backdrop.asImageBitmap(),
                    contentDescription = "Rig stage frame preview",
                    contentScale = ContentScale.FillBounds,
                    alpha = 0.72f,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // Skin weight heatmap dots for the selected stroke & bone
                if (selectedElement != null) {
                    selectedElement.points.forEachIndexed { idx, pt ->
                        val weight = weightBinding?.pointWeights?.getOrNull(idx)
                            ?.firstOrNull { it.boneId == selectedBoneId }?.weight ?: 0f
                        val dotColor = if (weight <= 0.01f) {
                            Color.White.copy(alpha = 0.35f)
                        } else {
                            lerpColor(Color(0xFFFFB800), BrandPink, weight.coerceIn(0f, 1f))
                        }
                        drawCircle(color = dotColor, radius = if (weight > 0.01f) 7f else 4f, center = Offset(pt.x * w, pt.y * h))
                    }
                }

                // Bones & joints
                worldPoses.values.forEach { pose ->
                    val start = Offset(pose.startX * w, pose.startY * h)
                    val end = Offset(pose.endX * w, pose.endY * h)
                    val isSelected = pose.boneId == selectedBoneId
                    drawLine(
                        color = if (isSelected) BrandPink else OnionPrevBlue,
                        start = start,
                        end = end,
                        strokeWidth = if (isSelected) 7f else 4.5f,
                        cap = StrokeCap.Round,
                    )
                    drawCircle(
                        color = if (isSelected) BrandPink else Color.White,
                        radius = if (isSelected) 9f else 6f,
                        center = start,
                    )
                }

                // IK target rings + pole-vector diamond handles
                skeleton.ikTargets.filter { it.enabled }.forEach { target ->
                    val center = Offset(target.targetX * w, target.targetY * h)
                    val pole = Offset(target.poleX * w, target.poleY * h)
                    val endPose = worldPoses[target.endBoneId]
                    val midJoint = endPose?.let { Offset(it.startX * w, it.startY * h) } ?: center
                    val reachable = ikReach[target.id] ?: true
                    val ringColor = if (reachable) Color(0xFF00E5A3) else StudioError

                    // Pole connector & yellow diamond handle
                    val poleColor = Color(0xFFFFD166)
                    drawLine(
                        color = poleColor.copy(alpha = 0.5f),
                        start = midJoint,
                        end = pole,
                        strokeWidth = 2f,
                    )
                    val d = 11f
                    val diamond = androidx.compose.ui.graphics.Path().apply {
                        moveTo(pole.x, pole.y - d)
                        lineTo(pole.x + d, pole.y)
                        lineTo(pole.x, pole.y + d)
                        lineTo(pole.x - d, pole.y)
                        close()
                    }
                    drawPath(path = diamond, color = poleColor.copy(alpha = 0.85f))
                    drawPath(path = diamond, color = Color(0xFF12141C), style = Stroke(width = 2f))

                    // End-effector IK ring
                    drawCircle(color = ringColor.copy(alpha = 0.25f), radius = 22f, center = center)
                    drawCircle(color = ringColor, radius = 16f, center = center, style = Stroke(width = 3.5f))
                }

                // Weight brush radius indicator
                if (touchMode == RigTouchMode.WEIGHT_PAINT) {
                    lastBrushPos?.let { p ->
                        drawCircle(
                            color = BrandPink.copy(alpha = 0.85f),
                            radius = 0.14f * minOf(w, h),
                            center = Offset(p.x * w, p.y * h),
                            style = Stroke(width = 2.5f),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Interactive touch/stylus stage for picking and dragging vector control points directly
 * on the selected stroke over the live frame backdrop.
 */
@Composable
internal fun InteractivePathTouchStage(
    project: ProjectData,
    currentFrameIndex: Int,
    element: StrokeElement,
    selectedPointIndex: Int,
    onSelectPoint: (Int) -> Unit,
    onDragPoint: (pointIndex: Int, nx: Float, ny: Float) -> Unit,
) {
    val backdrop = rememberFrameBackdropBitmap(project, currentFrameIndex)
    var draggingIdx by remember(element.id) { mutableStateOf<Int?>(null) }
    val ratio = project.aspectRatio.coerceIn(0.65f, 1.9f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF0E1017))
            .pointerInput(element.id, element.points.size) {
                detectTapGestures { pos ->
                    val nx = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val ny = (pos.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                    findNearestControlPointIndex(element, nx, ny)?.let(onSelectPoint)
                }
            }
            .pointerInput(element.id, element.points.size) {
                detectDragGestures(
                    onDragStart = { start ->
                        val nx = (start.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val ny = (start.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val hit = findNearestControlPointIndex(element, nx, ny, maxDistNorm = 0.2f)
                        draggingIdx = hit
                        if (hit != null) onSelectPoint(hit)
                    },
                    onDragEnd = { draggingIdx = null },
                    onDragCancel = { draggingIdx = null },
                    onDrag = { change, _ ->
                        change.consume()
                        val idx = draggingIdx ?: return@detectDragGestures
                        val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val ny = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onDragPoint(idx, nx, ny)
                    },
                )
            }
            .testTag("interactive_path_touch_stage"),
    ) {
        if (backdrop != null && !backdrop.isRecycled) {
            Image(
                bitmap = backdrop.asImageBitmap(),
                contentDescription = "Path editing frame preview",
                contentScale = ContentScale.FillBounds,
                alpha = 0.55f,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val pts = element.points
            for (i in 0 until pts.lastIndex) {
                drawLine(
                    color = OnionPrevBlue,
                    start = Offset(pts[i].x * w, pts[i].y * h),
                    end = Offset(pts[i + 1].x * w, pts[i + 1].y * h),
                    strokeWidth = 3.5f,
                )
            }
            pts.forEachIndexed { idx, pt ->
                val center = Offset(pt.x * w, pt.y * h)
                val active = idx == selectedPointIndex
                drawCircle(
                    color = if (active) BrandPink else Color.White,
                    radius = if (active) 11f else 6.5f,
                    center = center,
                )
                if (active) {
                    drawCircle(
                        color = BrandPink.copy(alpha = 0.3f),
                        radius = 20f,
                        center = center,
                    )
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = Color(0xCC161822),
            border = BorderStroke(1.dp, StudioOutline),
            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
        ) {
            Text(
                text = "Tap or drag handle #${selectedPointIndex + 1}",
                color = TextPrimary,
                fontSize = 9.5.sp,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

/**
 * Tap/drag frame preview allowing humans to pin a new Canvas Note directly onto
 * the exact body part, prop, or background spot they want to flag.
 */
@Composable
internal fun InteractiveNotePinStage(
    project: ProjectData,
    currentFrameIndex: Int,
    pinX: Float,
    pinY: Float,
    onMovePin: (nx: Float, ny: Float) -> Unit,
) {
    val backdrop = rememberFrameBackdropBitmap(project, currentFrameIndex)
    val ratio = project.aspectRatio.coerceIn(0.65f, 1.9f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF0E1017))
            .pointerInput(currentFrameIndex) {
                detectTapGestures { pos ->
                    onMovePin(
                        (pos.x / size.width.coerceAtLeast(1)).coerceIn(0.05f, 0.95f),
                        (pos.y / size.height.coerceAtLeast(1)).coerceIn(0.05f, 0.95f),
                    )
                }
            }
            .pointerInput(currentFrameIndex) {
                detectDragGestures { change, _ ->
                    change.consume()
                    onMovePin(
                        (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0.05f, 0.95f),
                        (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0.05f, 0.95f),
                    )
                }
            }
            .testTag("interactive_note_pin_stage"),
    ) {
        if (backdrop != null && !backdrop.isRecycled) {
            Image(
                bitmap = backdrop.asImageBitmap(),
                contentDescription = "Tap to place pinned note",
                contentScale = ContentScale.FillBounds,
                alpha = 0.8f,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(pinX * size.width, pinY * size.height)
            drawCircle(color = Color(0xFFFFB800).copy(alpha = 0.28f), radius = 24f, center = center)
            drawCircle(color = Color(0xFFFFB800), radius = 12f, center = center)
            drawCircle(color = Color(0xFF12141C), radius = 12f, center = center, style = Stroke(width = 2.5f))
        }
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = Color(0xCC161822),
            border = BorderStroke(1.dp, StudioOutline),
            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
        ) {
            Text(
                text = "Tap to pin (${"%.2f".format(pinX)}, ${"%.2f".format(pinY)})",
                color = TextPrimary,
                fontSize = 9.5.sp,
                fontFamily = MonoFontFamily,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}
