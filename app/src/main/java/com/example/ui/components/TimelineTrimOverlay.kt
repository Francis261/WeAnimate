package com.example.ui.components

import android.view.PointerIcon as PlatformPointerIcon
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AudioTrackData
import com.example.data.model.BrushTrackerTag
import com.example.data.model.ProjectData
import com.example.data.model.SfxClip
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextTertiary
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Distinct Warm Amber-Gold accent for trim handles & trim rails so they stand out
 * clearly against white frames, the white playhead line, pink active borders, and blue markers.
 */
val TrimAccentAmber = Color(0xFFFFB800)
val TrimAccentNotchDark = Color(0xFF1F1600)

/**
 * Distinct Mint/Emerald accent for timeline snap guides and draggable SFX lane clips.
 */
val SnapGuideColor = Color(0xFF00E5A3)
val SfxLaneAccent = Color(0xFF2ED8B6)

/**
 * Computes how many pixels the timeline should auto-scroll per 16ms tick when a dragged
 * playhead stick or trim handle enters or crosses the left/right edge zone of the viewport.
 */
fun computeTimelineEdgeScrollDelta(
    localXInViewport: Float,
    viewportWidthPx: Float,
    currentScrollPx: Int,
    maxScrollPx: Int,
    edgeZonePx: Float,
    maxSpeedPxPerTick: Float = 26f,
): Float {
    if (viewportWidthPx <= 0f || maxScrollPx <= 0 || edgeZonePx <= 0f) return 0f
    return when {
        localXInViewport > viewportWidthPx - edgeZonePx && currentScrollPx < maxScrollPx -> {
            val depth = (localXInViewport - (viewportWidthPx - edgeZonePx)) / edgeZonePx
            (depth.coerceIn(0.15f, 1.6f) * maxSpeedPxPerTick)
        }
        localXInViewport < edgeZonePx && currentScrollPx > 0 -> {
            val depth = (edgeZonePx - localXInViewport) / edgeZonePx
            -(depth.coerceIn(0.15f, 1.6f) * maxSpeedPxPerTick)
        }
        else -> 0f
    }
}

data class SnapTarget(
    val frameIndex: Int,
    val label: String,
    val isEndEdge: Boolean = false,
)

data class SnapResult(
    val frameIndex: Int,
    val snapEdgePx: Float?,
    val label: String?,
)

/**
 * Exact horizontal layout geometry for a single frame cell in the timeline strip.
 */
data class TimelineFrameSpan(
    val frameIndex: Int,
    val startDp: Float,
    val widthDp: Float,
) {
    val endDp: Float get() = startDp + widthDp
}

enum class TrimDragSide { NONE, LEFT, RIGHT }

const val TIMELINE_GAP_DP = 4f
const val TIMELINE_TRIM_SIDE_PAD_DP = 14f
const val TIMELINE_MIN_ZOOM = 0.6f
const val TIMELINE_MAX_ZOOM = 2.2f

/**
 * Matches [MultiLayerTimeline]'s cell width formula scaled by [zoomScale] so trim handles,
 * drag-and-drop hit testing, and the playhead stay pixel-aligned at every zoom level.
 */
fun timelineCellWidthDp(holdCount: Int, zoomScale: Float = 1f): Float {
    val base = (46 + (holdCount.coerceAtLeast(1) - 1) * 18).coerceAtMost(118).toFloat()
    val z = zoomScale.coerceIn(TIMELINE_MIN_ZOOM, TIMELINE_MAX_ZOOM)
    return base * z
}

fun timelineGapDp(zoomScale: Float = 1f): Float =
    (TIMELINE_GAP_DP * zoomScale.coerceIn(TIMELINE_MIN_ZOOM, TIMELINE_MAX_ZOOM)).coerceAtLeast(2f)

fun computeFrameSpans(
    frameCount: Int,
    holdForFrame: (Int) -> Int,
    gapDp: Float = TIMELINE_GAP_DP,
    zoomScale: Float = 1f,
): List<TimelineFrameSpan> {
    if (frameCount <= 0) return emptyList()
    val scaledGap = if (zoomScale == 1f) gapDp else gapDp * zoomScale.coerceIn(TIMELINE_MIN_ZOOM, TIMELINE_MAX_ZOOM)
    val spans = ArrayList<TimelineFrameSpan>(frameCount)
    var cursor = 0f
    for (i in 0 until frameCount) {
        val w = timelineCellWidthDp(holdForFrame(i), zoomScale)
        spans.add(TimelineFrameSpan(frameIndex = i, startDp = cursor, widthDp = w))
        cursor += w + scaledGap
    }
    return spans
}

/**
 * Snaps a dragged left edge (in px relative to the strip start) to the nearest frame start,
 * strictly clamped to [0, maxEndFrame].
 */
fun resolveTrimStartFrame(
    dragLeftPx: Float,
    spansPx: List<Pair<Float, Float>>,
    maxEndFrame: Int,
): Int {
    if (spansPx.isEmpty()) return 0
    val safeMax = maxEndFrame.coerceIn(0, spansPx.lastIndex)
    var bestIdx = 0
    var bestDist = Float.MAX_VALUE
    for (i in 0..safeMax) {
        val dist = abs(dragLeftPx - spansPx[i].first)
        if (dist < bestDist) {
            bestDist = dist
            bestIdx = i
        }
    }
    return bestIdx
}

/**
 * Snaps a dragged right edge (in px relative to the strip start) to the nearest frame end,
 * strictly clamped to [minStartFrame, lastIndex].
 */
fun resolveTrimEndFrame(
    dragRightPx: Float,
    spansPx: List<Pair<Float, Float>>,
    minStartFrame: Int,
): Int {
    if (spansPx.isEmpty()) return 0
    val safeMin = minStartFrame.coerceIn(0, spansPx.lastIndex)
    var bestIdx = safeMin
    var bestDist = Float.MAX_VALUE
    for (i in safeMin..spansPx.lastIndex) {
        val dist = abs(dragRightPx - spansPx[i].second)
        if (dist < bestDist) {
            bestDist = dist
            bestIdx = i
        }
    }
    return bestIdx
}

/**
 * Maps a scrubbed playhead X coordinate (in px relative to the strip start) to the frame
 * whose cell spans or is closest to [xPx].
 */
fun resolvePlayheadFrame(
    xPx: Float,
    spansPx: List<Pair<Float, Float>>,
): Int {
    if (spansPx.isEmpty()) return 0
    if (xPx <= spansPx.first().first) return 0
    if (xPx >= spansPx.last().second) return spansPx.lastIndex
    var bestIdx = 0
    var bestDist = Float.MAX_VALUE
    for (i in spansPx.indices) {
        val (s, e) = spansPx[i]
        if (xPx in s..e) return i
        val dist = minOf(abs(xPx - s), abs(xPx - e))
        if (dist < bestDist) {
            bestDist = dist
            bestIdx = i
        }
    }
    return bestIdx
}

fun resolveAudioTrimMs(fraction: Float, durationMs: Long): Long {
    val safeDur = durationMs.coerceAtLeast(100L)
    return (fraction.coerceIn(0f, 1f) * safeDur).roundToLong().coerceIn(0L, safeDur)
}

fun computeExpandedFrameStart(
    frameIndex: Int,
    holdForFrame: (Int) -> Int,
): Int {
    var total = 0
    for (i in 0 until frameIndex.coerceAtLeast(0)) {
        total += holdForFrame(i).coerceAtLeast(1)
    }
    return total
}

fun computeClipExpandedCount(
    startFrame: Int,
    endFrame: Int,
    holdForFrame: (Int) -> Int,
): Int {
    if (endFrame < startFrame) return 0
    var total = 0
    for (i in startFrame..endFrame) {
        total += holdForFrame(i).coerceAtLeast(1)
    }
    return total
}

fun computeClipDurationSeconds(
    startFrame: Int,
    endFrame: Int,
    fps: Int,
    holdForFrame: (Int) -> Int,
): Float {
    val safeFps = fps.coerceAtLeast(1)
    val expanded = computeClipExpandedCount(startFrame, endFrame, holdForFrame)
    return expanded.toFloat() / safeFps.toFloat()
}

fun formatTimecodeSeconds(seconds: Float): String {
    val clamped = seconds.coerceAtLeast(0f)
    val totalCentis = (clamped * 100f).roundToInt()
    val mins = totalCentis / 6000
    val secs = (totalCentis % 6000) / 100
    val centis = totalCentis % 100
    return String.format(Locale.US, "%02d:%02d.%02d", mins, secs, centis)
}

fun formatTrimDurationLabel(seconds: Float): String =
    String.format(Locale.US, "%.2fs", seconds.coerceAtLeast(0f))

/**
 * Collects magnetic snap targets from scene markers, camera keyframes, SFX clips,
 * timeline bounds, and other layers' trim edges (never the active layer's own edges
 * when trimming per-layer so handles never stick to themselves).
 */
fun collectSnapTargets(
    project: ProjectData,
    activeLayerIndex: Int,
    linkTrimAllLayers: Boolean,
): List<SnapTarget> {
    val count = project.frameCount
    if (count <= 0) return emptyList()
    val lastIdx = count - 1
    val targets = ArrayList<SnapTarget>()

    targets.add(SnapTarget(0, "Start"))
    targets.add(SnapTarget(lastIdx, "End", isEndEdge = true))

    project.sceneMarkers.forEach { marker ->
        if (marker.frameIndex in 0..lastIdx) {
            val shortName = marker.name.trim().take(10).ifBlank { "Marker" }
            targets.add(SnapTarget(marker.frameIndex, shortName))
        }
    }
    project.cameraKeyframes.forEach { kf ->
        if (kf.frameIndex in 0..lastIdx) {
            targets.add(SnapTarget(kf.frameIndex, "KF"))
        }
    }
    project.sfxClips.forEach { clip ->
        if (clip.frameIndex in 0..lastIdx) {
            targets.add(SnapTarget(clip.frameIndex, "SFX"))
        }
    }
    if (!linkTrimAllLayers) {
        project.layers.forEachIndexed { idx, layer ->
            if (idx == activeLayerIndex) return@forEachIndexed
            val shortLayer = layer.name.trim().take(8).ifBlank { "L${idx + 1}" }
            layer.trimStartFrame?.takeIf { it in 0..lastIdx }?.let { startF ->
                targets.add(SnapTarget(startF, "$shortLayer In"))
            }
            layer.trimEndFrame?.takeIf { it in 0..lastIdx }?.let { endF ->
                targets.add(SnapTarget(endF, "$shortLayer Out", isEndEdge = true))
            }
        }
    }
    return targets
}

/**
 * Snaps a dragged pixel position or candidate frame to the nearest [SnapTarget] within [thresholdPx].
 */
fun snapFrameToTargets(
    dragXPx: Float,
    candidateFrame: Int,
    spansPx: List<Pair<Float, Float>>,
    targets: List<SnapTarget>,
    thresholdPx: Float,
    useEndEdge: Boolean = false,
): SnapResult {
    if (spansPx.isEmpty() || targets.isEmpty() || thresholdPx <= 0f) {
        return SnapResult(candidateFrame, null, null)
    }
    var bestTarget: SnapTarget? = null
    var bestEdgePx: Float? = null
    var bestDist = thresholdPx + 0.001f

    for (t in targets) {
        val span = spansPx.getOrNull(t.frameIndex) ?: continue
        val edgePx = if (useEndEdge || t.isEndEdge) {
            if (useEndEdge) span.second else span.first
        } else {
            span.first
        }
        val dist = abs(dragXPx - edgePx)
        if (dist <= thresholdPx && dist < bestDist) {
            bestDist = dist
            bestTarget = t
            bestEdgePx = edgePx
        }
    }

    return if (bestTarget != null && bestEdgePx != null) {
        SnapResult(
            frameIndex = bestTarget.frameIndex.coerceIn(0, spansPx.lastIndex),
            snapEdgePx = bestEdgePx,
            label = bestTarget.label,
        )
    } else {
        SnapResult(candidateFrame, null, null)
    }
}

/**
 * Computes real-second ruler tick labels (e.g. "0.0s", "0.5s", "1.0s") for the frame ruler.
 * Uses 0.25s precision at high zoom (>= 1.6x) and 0.5s precision at normal zoom.
 */
fun computeRulerTimecodeLabel(
    frameIndex: Int,
    fps: Int,
    holdForFrame: (Int) -> Int,
    zoomScale: Float = 1f,
): String? {
    if (frameIndex < 0) return null
    val safeFps = fps.coerceAtLeast(1)
    if (frameIndex == 0) return "0.0s"
    val stepSec = if (zoomScale >= 1.6f) 0.25f else 0.5f
    val startSec = computeExpandedFrameStart(frameIndex, holdForFrame).toFloat() / safeFps
    val prevStartSec = computeExpandedFrameStart(frameIndex - 1, holdForFrame).toFloat() / safeFps
    val curBucket = (startSec / stepSec + 1e-4f).toInt()
    val prevBucket = (prevStartSec / stepSec + 1e-4f).toInt()
    if (curBucket > prevBucket) {
        val tickSec = curBucket * stepSec
        return if (zoomScale >= 1.6f && (curBucket % 2 != 0)) {
            String.format(Locale.US, "%.2fs", tickSec)
        } else {
            String.format(Locale.US, "%.1fs", tickSec)
        }
    }
    return null
}

/**
 * CapCut-style clip trim boundary handles and selection rails rendered in warm Amber-Gold
 * (distinct from the white playhead line and pink frame accents).
 *
 * Uses [awaitEachGesture] + pointer consumption so both touch and desktop mouse
 * dragging stay captured smoothly while locking parent timeline scroll.
 */
@Composable
fun ClipTrimHandlesOverlay(
    rowTopOffset: Dp,
    rowHeight: Dp,
    totalStripWidthPx: Float,
    leftEdgePx: Float,
    rightEdgePx: Float,
    activeDragSide: TrimDragSide,
    accentColor: Color = TrimAccentAmber,
    onDragStart: (TrimDragSide) -> Unit,
    onDragDelta: (TrimDragSide, Float) -> Unit,
    onDragEnd: (TrimDragSide) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val hitWidthPx = with(density) { 48.dp.toPx() }
    val innerBiasPx = with(density) { 20.dp.toPx() }
    val capExtendPx = with(density) { 3.5.dp.toPx() }
    val barWidthPx = with(density) { 5.5.dp.toPx() }
    val railHeightPx = with(density) { 2.dp.toPx() }
    val capWidthPx = with(density) { 9.5.dp.toPx() }
    val capHeightPx = with(density) { 3.5.dp.toPx() }
    val cornerPx = with(density) { 3.dp.toPx() }
    val notchWPx = with(density) { 1.8.dp.toPx() }
    val notchHPx = with(density) { 12.dp.toPx() }

    val latestOnStart by rememberUpdatedState(onDragStart)
    val latestOnDelta by rememberUpdatedState(onDragDelta)
    val latestOnEnd by rememberUpdatedState(onDragEnd)

    val rowTopPx = with(density) { rowTopOffset.toPx() }
    val rowHeightPx = with(density) { rowHeight.toPx() }
    val handleContainerHeight = rowHeight + 12.dp
    val handleTopPx = rowTopPx - with(density) { 6.dp.toPx() }
    val safeLeft = leftEdgePx.coerceIn(0f, totalStripWidthPx)
    val safeRight = rightEdgePx.coerceIn(safeLeft, totalStripWidthPx)

    val resizeIcon = PointerIcon(PlatformPointerIcon.TYPE_HORIZONTAL_DOUBLE_ARROW)

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.matchParentSize()) {
            // Left trimmed-out veil (only on this layer row unless Sync All is on)
            if (safeLeft > 0f) {
                drawRoundRect(
                    color = Color(0xA60A0B10),
                    topLeft = Offset(0f, rowTopPx),
                    size = Size(safeLeft, rowHeightPx),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                )
            }
            // Right trimmed-out veil
            if (safeRight < totalStripWidthPx) {
                drawRoundRect(
                    color = Color(0xA60A0B10),
                    topLeft = Offset(safeRight, rowTopPx),
                    size = Size((totalStripWidthPx - safeRight).coerceAtLeast(0f), rowHeightPx),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                )
            }

            // Selected clip top & bottom amber rails joining left & right handles
            val spanW = (safeRight - safeLeft).coerceAtLeast(0f)
            if (spanW > 0f) {
                drawRect(
                    color = Color(0x77000000),
                    topLeft = Offset(safeLeft, rowTopPx - 1f),
                    size = Size(spanW, railHeightPx + 2f),
                )
                drawRect(
                    color = accentColor,
                    topLeft = Offset(safeLeft, rowTopPx),
                    size = Size(spanW, railHeightPx),
                )
                drawRect(
                    color = Color(0x77000000),
                    topLeft = Offset(safeLeft, rowTopPx + rowHeightPx - railHeightPx - 1f),
                    size = Size(spanW, railHeightPx + 2f),
                )
                drawRect(
                    color = accentColor,
                    topLeft = Offset(safeLeft, rowTopPx + rowHeightPx - railHeightPx),
                    size = Size(spanW, railHeightPx),
                )
            }

            fun drawHandle(edgeX: Float, isLeft: Boolean, isActive: Boolean) {
                val barX = if (isLeft) edgeX - barWidthPx * 0.45f else edgeX - barWidthPx * 0.55f
                val barTop = rowTopPx - capExtendPx
                val barHeight = rowHeightPx + capExtendPx * 2f
                val capX = barX + (barWidthPx - capWidthPx) / 2f
                val fill = if (isActive) accentColor.copy(alpha = 1f) else accentColor

                // Dark contrast shadow halo so handle stands out cleanly over any thumbnail
                drawRoundRect(
                    color = Color(0xAA000000),
                    topLeft = Offset(barX - 1.5f, barTop - 1.5f),
                    size = Size(barWidthPx + 3f, barHeight + 3f),
                    cornerRadius = CornerRadius(cornerPx + 1f, cornerPx + 1f),
                )
                drawRoundRect(
                    color = Color(0xAA000000),
                    topLeft = Offset(capX - 1f, barTop - 1f),
                    size = Size(capWidthPx + 2f, capHeightPx + 2f),
                    cornerRadius = CornerRadius(capHeightPx / 2f + 1f, capHeightPx / 2f + 1f),
                )
                drawRoundRect(
                    color = Color(0xAA000000),
                    topLeft = Offset(capX - 1f, barTop + barHeight - capHeightPx - 1f),
                    size = Size(capWidthPx + 2f, capHeightPx + 2f),
                    cornerRadius = CornerRadius(capHeightPx / 2f + 1f, capHeightPx / 2f + 1f),
                )

                // Solid amber-gold vertical bar
                drawRoundRect(
                    color = fill,
                    topLeft = Offset(barX, barTop),
                    size = Size(barWidthPx, barHeight),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                )
                // Wider rounded top & bottom grab caps/brackets
                drawRoundRect(
                    color = fill,
                    topLeft = Offset(capX, barTop),
                    size = Size(capWidthPx, capHeightPx),
                    cornerRadius = CornerRadius(capHeightPx / 2f, capHeightPx / 2f),
                )
                drawRoundRect(
                    color = fill,
                    topLeft = Offset(capX, barTop + barHeight - capHeightPx),
                    size = Size(capWidthPx, capHeightPx),
                    cornerRadius = CornerRadius(capHeightPx / 2f, capHeightPx / 2f),
                )
                // Crisp dark inner pill grip notch
                val gripH = notchHPx.coerceAtMost(barHeight * 0.42f)
                drawRoundRect(
                    color = TrimAccentNotchDark,
                    topLeft = Offset(
                        x = barX + (barWidthPx - notchWPx) / 2f,
                        y = barTop + (barHeight - gripH) / 2f,
                    ),
                    size = Size(notchWPx, gripH),
                    cornerRadius = CornerRadius(notchWPx / 2f, notchWPx / 2f),
                )
            }

            drawHandle(edgeX = safeLeft, isLeft = true, isActive = activeDragSide == TrimDragSide.LEFT)
            drawHandle(edgeX = safeRight, isLeft = false, isActive = activeDragSide == TrimDragSide.RIGHT)
        }

        // Left invisible wide grab target (48.dp)
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = (safeLeft - (hitWidthPx - innerBiasPx)).roundToInt(),
                        y = handleTopPx.roundToInt(),
                    )
                }
                .width(48.dp)
                .height(handleContainerHeight)
                .pointerHoverIcon(resizeIcon)
                .semantics { contentDescription = "Trim start handle" }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        latestOnStart(TrimDragSide.LEFT)
                        val pointerId = down.id
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                val dx = change.positionChange().x
                                if (dx != 0f) {
                                    latestOnDelta(TrimDragSide.LEFT, dx)
                                }
                                change.consume()
                            }
                        } finally {
                            latestOnEnd(TrimDragSide.LEFT)
                        }
                    }
                }
                .testTag("trim_handle_left"),
        )

        // Right invisible wide grab target (48.dp)
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = (safeRight - innerBiasPx).roundToInt(),
                        y = handleTopPx.roundToInt(),
                    )
                }
                .width(48.dp)
                .height(handleContainerHeight)
                .pointerHoverIcon(resizeIcon)
                .semantics { contentDescription = "Trim end handle" }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        latestOnStart(TrimDragSide.RIGHT)
                        val pointerId = down.id
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                val dx = change.positionChange().x
                                if (dx != 0f) {
                                    latestOnDelta(TrimDragSide.RIGHT, dx)
                                }
                                change.consume()
                            }
                        } finally {
                            latestOnEnd(TrimDragSide.RIGHT)
                        }
                    }
                }
                .testTag("trim_handle_right"),
        )
    }
}

/**
 * Thin crisp white vertical playhead line intersecting the frame ruler and every layer row,
 * with a draggable 48.dp-wide ruler cap scrub target.
 */
@Composable
fun TimelinePlayheadLine(
    playheadXPx: Float,
    isScrubbing: Boolean = false,
    onScrubStart: () -> Unit = {},
    onScrubDelta: (Float) -> Unit = {},
    onScrubEnd: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val latestOnStart by rememberUpdatedState(onScrubStart)
    val latestOnDelta by rememberUpdatedState(onScrubDelta)
    val latestOnEnd by rememberUpdatedState(onScrubEnd)
    val scrubIcon = PointerIcon(PlatformPointerIcon.TYPE_HORIZONTAL_DOUBLE_ARROW)

    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxHeight()
                .width(12.dp)
                .offset { IntOffset(x = (playheadXPx - 6.dp.toPx()).roundToInt(), y = 0) }
                .testTag("timeline_playhead_line"),
        ) {
            val cx = size.width / 2f
            val lineW = if (isScrubbing) 2.5.dp.toPx() else 2.dp.toPx()
            val capHalfW = if (isScrubbing) 5.5.dp.toPx() else 4.5.dp.toPx()
            val capH = if (isScrubbing) 8.5.dp.toPx() else 7.dp.toPx()

            drawRect(
                color = Color(0x88000000),
                topLeft = Offset(cx - lineW / 2f - 1f, 0f),
                size = Size(lineW + 2f, size.height),
            )
            drawRect(
                color = Color.White,
                topLeft = Offset(cx - lineW / 2f, capH * 0.5f),
                size = Size(lineW, (size.height - capH * 0.5f).coerceAtLeast(0f)),
            )
            val capPath = Path().apply {
                moveTo(cx - capHalfW, 0f)
                lineTo(cx + capHalfW, 0f)
                lineTo(cx + capHalfW, capH * 0.58f)
                lineTo(cx, capH)
                lineTo(cx - capHalfW, capH * 0.58f)
                close()
            }
            drawPath(capPath, color = Color(0x88000000))
            drawPath(
                Path().apply {
                    val inset = 0.6.dp.toPx()
                    moveTo(cx - capHalfW + inset, inset)
                    lineTo(cx + capHalfW - inset, inset)
                    lineTo(cx + capHalfW - inset, capH * 0.56f)
                    lineTo(cx, capH - inset)
                    lineTo(cx - capHalfW + inset, capH * 0.56f)
                    close()
                },
                color = Color.White,
            )
        }

        // Draggable 48.dp-wide scrub handle over the playhead cap in the ruler row
        Box(
            modifier = Modifier
                .offset { IntOffset(x = (playheadXPx - 24.dp.toPx()).roundToInt(), y = 0) }
                .width(48.dp)
                .height(30.dp)
                .pointerHoverIcon(scrubIcon)
                .semantics { contentDescription = "Scrub playhead" }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        latestOnStart()
                        val pointerId = down.id
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                val dx = change.positionChange().x
                                if (dx != 0f) {
                                    latestOnDelta(dx)
                                }
                                change.consume()
                            }
                        } finally {
                            latestOnEnd()
                        }
                    }
                }
                .testTag("timeline_playhead_scrub"),
        )
    }
}

/**
 * Interactive waveform track with draggable amber-gold left/right audio trim handles.
 */
@Composable
fun AudioTrimWaveformStrip(
    audio: AudioTrackData,
    accentColor: Color = TrimAccentAmber,
    onTrimCommit: (Long, Long?) -> Unit,
    onLiveTrimChange: (TrimDragSide, Long, Long) -> Unit,
    maxFrameOffset: Int = 120,
    onStartFrameOffsetCommit: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    var stripWidthPx by remember { mutableFloatStateOf(0f) }
    var dragSide by remember { mutableStateOf(TrimDragSide.NONE) }
    var liveStartMs by remember(audio.filePath, audio.trimStartMs) {
        mutableStateOf(audio.effectiveTrimStartMs)
    }
    var liveEndMs by remember(audio.filePath, audio.trimEndMs, audio.durationMs) {
        mutableStateOf(audio.effectiveTrimEndMs)
    }
    val safeDur = audio.durationMs.coerceAtLeast(100L)
    val latestOnCommit by rememberUpdatedState(onTrimCommit)
    val latestOnLive by rememberUpdatedState(onLiveTrimChange)
    val latestOnOffsetCommit by rememberUpdatedState(onStartFrameOffsetCommit)
    var isDraggingBody by remember { mutableStateOf(false) }
    var dragAccumX by remember { mutableFloatStateOf(0f) }
    var liveFrameOffset by remember(audio.filePath, audio.startFrameOffset) {
        mutableStateOf(audio.effectiveStartFrameOffset)
    }
    val resizeIcon = PointerIcon(PlatformPointerIcon.TYPE_HORIZONTAL_DOUBLE_ARROW)

    val displayStart = if (dragSide != TrimDragSide.NONE) liveStartMs else audio.effectiveTrimStartMs
    val displayEnd = if (dragSide != TrimDragSide.NONE) liveEndMs else audio.effectiveTrimEndMs
    val displayOffset = if (isDraggingBody) liveFrameOffset else audio.effectiveStartFrameOffset
    val startFrac = (displayStart.toFloat() / safeDur).coerceIn(0f, 1f)
    val endFrac = (displayEnd.toFloat() / safeDur).coerceIn(startFrac, 1f)
    val leftPx = startFrac * stripWidthPx
    val rightPx = endFrac * stripWidthPx
    val bodyShiftPx = if (maxFrameOffset > 0 && stripWidthPx > 1f) {
        ((displayOffset.toFloat() / (maxFrameOffset + 12f)) * stripWidthPx * 0.35f)
            .coerceIn(0f, stripWidthPx * 0.35f)
    } else 0f

    Box(
        modifier = modifier
            .onSizeChanged { stripWidthPx = it.width.toFloat() }
            .clip(RoundedCornerShape(6.dp))
            .background(if (audio.isMuted) StudioSurfaceHigh else BrandPink.copy(alpha = 0.14f))
            .pointerInput(onStartFrameOffsetCommit != null, maxFrameOffset, stripWidthPx) {
                if (latestOnOffsetCommit == null) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val x = down.position.x
                    val handleMargin = with(density) { 18.dp.toPx() }
                    // Avoid competing with left/right trim handles
                    if (kotlin.math.abs(x - leftPx) <= handleMargin || kotlin.math.abs(x - rightPx) <= handleMargin) {
                        return@awaitEachGesture
                    }
                    down.consume()
                    val baseOffset = audio.effectiveStartFrameOffset
                    dragAccumX = 0f
                    liveFrameOffset = baseOffset
                    isDraggingBody = true
                    val pointerId = down.id
                    val frameStepPx = with(density) { 14.dp.toPx() }.coerceAtLeast(8f)
                    try {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!ch.pressed) { ch.consume(); break }
                            dragAccumX += ch.positionChange().x
                            val deltaFrames = kotlin.math.round(dragAccumX / frameStepPx).toInt()
                            liveFrameOffset = (baseOffset + deltaFrames).coerceIn(0, maxFrameOffset.coerceAtLeast(0))
                            ch.consume()
                        }
                    } finally {
                        val finalOffset = liveFrameOffset
                        isDraggingBody = false
                        if (finalOffset != baseOffset) {
                            latestOnOffsetCommit?.invoke(finalOffset)
                        }
                    }
                }
            }
            .testTag("audio_trim_strip"),
    ) {
        if (displayOffset > 0 || isDraggingBody) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xCC0D0E14))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            ) {
                androidx.compose.material3.Text(
                    text = "+${displayOffset}f",
                    fontSize = androidx.compose.ui.unit.TextUnit(7.5f, androidx.compose.ui.unit.TextUnitType.Sp),
                    fontFamily = MonoFontFamily,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = if (isDraggingBody) SnapGuideColor else accentColor,
                )
            }
        }
        Canvas(modifier = Modifier.fillMaxSize().offset { IntOffset(bodyShiftPx.roundToInt(), 0) }) {
            val peaks = audio.waveformPeaks
            val padX = 4.dp.toPx()
            val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
            if (peaks.isNotEmpty()) {
                val barW = usableW / peaks.size
                peaks.forEachIndexed { idx, amp ->
                    val frac = idx.toFloat() / peaks.size.coerceAtLeast(1)
                    val inTrim = frac in startFrac..endFrac
                    val h = (amp * (size.height - 6.dp.toPx())).coerceAtLeast(3f)
                    val y = (size.height - h) / 2f
                    val barColor = when {
                        audio.isMuted -> TextTertiary.copy(alpha = 0.45f)
                        inTrim -> BrandPink
                        else -> TextTertiary.copy(alpha = 0.35f)
                    }
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(padX + idx * barW, y),
                        size = Size((barW * 0.65f).coerceAtLeast(1.5f), h),
                        cornerRadius = CornerRadius(2f, 2f),
                    )
                }
            }
            // Dim outside trim
            if (leftPx > 0f) {
                drawRect(color = Color(0x990A0B10), topLeft = Offset.Zero, size = Size(leftPx, size.height))
            }
            if (rightPx < size.width) {
                drawRect(color = Color(0x990A0B10), topLeft = Offset(rightPx, 0f), size = Size((size.width - rightPx).coerceAtLeast(0f), size.height))
            }
            // Amber top/bottom rails & vertical trim handles
            val railH = 1.8.dp.toPx()
            val handleW = 5.dp.toPx()
            if (rightPx > leftPx) {
                drawRect(color = accentColor, topLeft = Offset(leftPx, 0f), size = Size(rightPx - leftPx, railH))
                drawRect(color = accentColor, topLeft = Offset(leftPx, size.height - railH), size = Size(rightPx - leftPx, railH))
            }
            drawRoundRect(
                color = accentColor,
                topLeft = Offset((leftPx - handleW * 0.2f).coerceAtLeast(0f), 0f),
                size = Size(handleW, size.height),
                cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
            )
            drawRoundRect(
                color = accentColor,
                topLeft = Offset((rightPx - handleW * 0.8f).coerceAtLeast(0f), 0f),
                size = Size(handleW, size.height),
                cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
            )
        }

        // Left invisible audio trim handle
        Box(
            modifier = Modifier
                .offset { IntOffset(x = (leftPx - with(density) { 12.dp.toPx() }).roundToInt(), y = 0) }
                .width(32.dp)
                .fillMaxHeight()
                .pointerHoverIcon(resizeIcon)
                .semantics { contentDescription = "Trim audio start" }
                .pointerInput(safeDur, stripWidthPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        liveStartMs = audio.effectiveTrimStartMs
                        liveEndMs = audio.effectiveTrimEndMs
                        dragSide = TrimDragSide.LEFT
                        latestOnLive(TrimDragSide.LEFT, liveStartMs, liveEndMs)
                        val pointerId = down.id
                        try {
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == pointerId } ?: break
                                if (!ch.pressed) { ch.consume(); break }
                                val dx = ch.positionChange().x
                                if (dx != 0f && stripWidthPx > 1f) {
                                    val curFrac = liveStartMs.toFloat() / safeDur
                                    val nextMs = resolveAudioTrimMs(curFrac + dx / stripWidthPx, safeDur)
                                        .coerceIn(0L, (liveEndMs - 50L).coerceAtLeast(0L))
                                    liveStartMs = nextMs
                                    latestOnLive(TrimDragSide.LEFT, liveStartMs, liveEndMs)
                                }
                                ch.consume()
                            }
                        } finally {
                            val s = liveStartMs
                            val e = liveEndMs
                            dragSide = TrimDragSide.NONE
                            latestOnLive(TrimDragSide.NONE, s, e)
                            latestOnCommit(s, e.takeIf { it < safeDur })
                        }
                    }
                }
                .testTag("audio_trim_handle_left"),
        )

        // Right invisible audio trim handle
        Box(
            modifier = Modifier
                .offset { IntOffset(x = (rightPx - with(density) { 20.dp.toPx() }).roundToInt(), y = 0) }
                .width(32.dp)
                .fillMaxHeight()
                .pointerHoverIcon(resizeIcon)
                .semantics { contentDescription = "Trim audio end" }
                .pointerInput(safeDur, stripWidthPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        liveStartMs = audio.effectiveTrimStartMs
                        liveEndMs = audio.effectiveTrimEndMs
                        dragSide = TrimDragSide.RIGHT
                        latestOnLive(TrimDragSide.RIGHT, liveStartMs, liveEndMs)
                        val pointerId = down.id
                        try {
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == pointerId } ?: break
                                if (!ch.pressed) { ch.consume(); break }
                                val dx = ch.positionChange().x
                                if (dx != 0f && stripWidthPx > 1f) {
                                    val curFrac = liveEndMs.toFloat() / safeDur
                                    val nextMs = resolveAudioTrimMs(curFrac + dx / stripWidthPx, safeDur)
                                        .coerceIn((liveStartMs + 50L).coerceAtMost(safeDur), safeDur)
                                    liveEndMs = nextMs
                                    latestOnLive(TrimDragSide.RIGHT, liveStartMs, liveEndMs)
                                }
                                ch.consume()
                            }
                        } finally {
                            val s = liveStartMs
                            val e = liveEndMs
                            dragSide = TrimDragSide.NONE
                            latestOnLive(TrimDragSide.NONE, s, e)
                            latestOnCommit(s, e.takeIf { it < safeDur })
                        }
                    }
                }
                .testTag("audio_trim_handle_right"),
        )
    }
}

/**
 * Vertical mint/emerald snap guide line rendered across the full timeline height while
 * a trim handle or playhead snaps to a marker, keyframe, SFX clip, or another layer edge.
 */
@Composable
fun TimelineSnapGuideLine(
    snapXPx: Float,
    color: Color = SnapGuideColor,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .fillMaxHeight()
            .width(8.dp)
            .offset { IntOffset(x = (snapXPx - 4.dp.toPx()).roundToInt(), y = 0) }
            .testTag("timeline_snap_guide_line"),
    ) {
        val cx = size.width / 2f
        val lineW = 1.6.dp.toPx()
        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
        drawLine(
            color = Color(0x88000000),
            start = Offset(cx, 0f),
            end = Offset(cx, size.height),
            strokeWidth = lineW + 2f,
        )
        drawLine(
            color = color,
            start = Offset(cx, 0f),
            end = Offset(cx, size.height),
            strokeWidth = lineW,
            pathEffect = dash,
        )
        // Small top diamond indicator
        val d = 3.5.dp.toPx()
        val diamond = Path().apply {
            moveTo(cx, 0f)
            lineTo(cx + d, d)
            lineTo(cx, d * 2f)
            lineTo(cx - d, d)
            close()
        }
        drawPath(diamond, color = color)
    }
}

/**
 * Horizontally aligned draggable SFX clip lane synced to the main timeline's scroll & zoom.
 */
@Composable
fun SfxClipTimelineLane(
    sfxClips: List<SfxClip>,
    spansPx: List<Pair<Float, Float>>,
    totalStripWidthPx: Float,
    activeDragClipId: String?,
    liveDragXPx: Float,
    onDragStart: (SfxClip, Float) -> Unit,
    onDragDelta: (SfxClip, Float) -> Unit,
    onDragEnd: (SfxClip) -> Unit,
    modifier: Modifier = Modifier,
    trackerTags: List<BrushTrackerTag> = emptyList(),
    highlightedTagId: String? = null,
    onTagSfxClip: ((SfxClip) -> Unit)? = null,
) {
    val density = LocalDensity.current
    val stripWidthDp = with(density) { (totalStripWidthPx + with(density) { (TIMELINE_TRIM_SIDE_PAD_DP * 2f).dp.toPx() }).toDp() }
    val latestOnStart by rememberUpdatedState(onDragStart)
    val latestOnDelta by rememberUpdatedState(onDragDelta)
    val latestOnEnd by rememberUpdatedState(onDragEnd)
    val dragIcon = PointerIcon(PlatformPointerIcon.TYPE_HORIZONTAL_DOUBLE_ARROW)

    Box(
        modifier = modifier
            .width(stripWidthDp.coerceAtLeast(120.dp))
            .fillMaxHeight()
            .padding(horizontal = TIMELINE_TRIM_SIDE_PAD_DP.dp),
    ) {
        // Subtle dashed baseline track
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawLine(
                color = SfxLaneAccent.copy(alpha = 0.2f),
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = 1.dp.toPx(),
            )
            spansPx.forEach { (s, _) ->
                drawLine(
                    color = Color.White.copy(alpha = 0.08f),
                    start = Offset(s, 4.dp.toPx()),
                    end = Offset(s, size.height - 4.dp.toPx()),
                    strokeWidth = 0.8.dp.toPx(),
                )
            }
        }

        sfxClips.forEach { clip ->
            val baseX = spansPx.getOrNull(clip.frameIndex.coerceIn(0, (spansPx.lastIndex).coerceAtLeast(0)))?.first ?: 0f
            val isDragging = activeDragClipId == clip.id
            val displayX = if (isDragging) liveDragXPx else baseX
            val safeX = displayX.coerceIn(0f, (totalStripWidthPx - 24f).coerceAtLeast(0f))
            val assignedTag = clip.trackerTagId?.let { tid -> trackerTags.firstOrNull { it.id == tid } }
            val tagColor = assignedTag?.let { Color(it.badgeColorArgb) }
            val dimmed = highlightedTagId != null && clip.trackerTagId != highlightedTagId
            val pillColor = when {
                clip.isMuted -> StudioSurfaceHigh
                isDragging -> SfxLaneAccent
                tagColor != null && !dimmed -> tagColor.copy(alpha = 0.28f)
                else -> SfxLaneAccent.copy(alpha = if (dimmed) 0.08f else 0.24f)
            }
            val borderColor = when {
                clip.isMuted -> TextTertiary
                highlightedTagId != null && clip.trackerTagId == highlightedTagId -> tagColor ?: SfxLaneAccent
                dimmed -> TextTertiary.copy(alpha = 0.35f)
                else -> tagColor ?: SfxLaneAccent
            }
            val textColor = when {
                clip.isMuted || dimmed -> TextTertiary
                isDragging -> Color(0xFF061B15)
                else -> Color.White
            }

            Surface(
                shape = RoundedCornerShape(6.dp),
                color = pillColor,
                border = BorderStroke(if (isDragging || (highlightedTagId != null && clip.trackerTagId == highlightedTagId)) 1.5.dp else 1.dp, borderColor),
                modifier = Modifier
                    .offset { IntOffset(x = safeX.roundToInt(), y = 0) }
                    .fillMaxHeight()
                    .width(if (onTagSfxClip != null) 88.dp else 72.dp)
                    .pointerHoverIcon(dragIcon)
                    .semantics { contentDescription = "Move SFX ${clip.displayName}" }
                    .pointerInput(clip.id, totalStripWidthPx, spansPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val startX = spansPx.getOrNull(clip.frameIndex.coerceIn(0, (spansPx.lastIndex).coerceAtLeast(0)))?.first ?: 0f
                            latestOnStart(clip, startX)
                            val pointerId = down.id
                            try {
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == pointerId } ?: break
                                    if (!ch.pressed) {
                                        ch.consume()
                                        break
                                    }
                                    val dx = ch.positionChange().x
                                    if (dx != 0f) {
                                        latestOnDelta(clip, dx)
                                    }
                                    ch.consume()
                                }
                            } finally {
                                latestOnEnd(clip)
                            }
                        }
                    }
                    .testTag("sfx_clip_pill_${clip.id}"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    Icon(
                        Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = if (clip.isMuted || dimmed) TextTertiary else if (isDragging) Color(0xFF061B15) else (tagColor ?: SfxLaneAccent),
                        modifier = Modifier.size(11.dp),
                    )
                    Text(
                        text = clip.displayName.substringBeforeLast('.').take(7),
                        color = textColor,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (onTagSfxClip != null) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(18.dp)
                                .clip(CircleShape)
                                .clickable { onTagSfxClip(clip) }
                                .testTag("sfx_lane_tag_btn_${clip.id}"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Label,
                                contentDescription = if (assignedTag != null) "Tag ${assignedTag.name}" else "Tag SFX ${clip.displayName}",
                                tint = tagColor ?: TextTertiary,
                                modifier = Modifier.size(11.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Floating dark pill shown while dragging a clip trim handle, playhead scrub, SFX clip, or audio trim handle.
 */
@Composable
fun TrimFeedbackBadge(
    side: TrimDragSide,
    startFrame: Int,
    endFrame: Int,
    fps: Int,
    holdForFrame: (Int) -> Int,
    isLayerScoped: Boolean = true,
    snapLabel: String? = null,
    accentColor: Color = TrimAccentAmber,
    modifier: Modifier = Modifier,
) {
    val startExpanded = computeExpandedFrameStart(startFrame, holdForFrame)
    val endExpandedInclusive = computeExpandedFrameStart(endFrame + 1, holdForFrame)
    val safeFps = fps.coerceAtLeast(1)
    val startSec = startExpanded.toFloat() / safeFps
    val endSec = endExpandedInclusive.toFloat() / safeFps
    val durSec = computeClipDurationSeconds(startFrame, endFrame, safeFps, holdForFrame)
    val frameSpanCount = (endFrame - startFrame + 1).coerceAtLeast(1)
    val scope = if (isLayerScoped) "Layer" else "All"
    val snapSuffix = if (!snapLabel.isNullOrBlank()) "  · Snap: $snapLabel" else ""

    val text = when (side) {
        TrimDragSide.LEFT -> "$scope In F${startFrame + 1} · ${formatTimecodeSeconds(startSec)}  |  ${formatTrimDurationLabel(durSec)} (${frameSpanCount}f)$snapSuffix"
        TrimDragSide.RIGHT -> "$scope Out F${endFrame + 1} · ${formatTimecodeSeconds(endSec)}  |  ${formatTrimDurationLabel(durSec)} (${frameSpanCount}f)$snapSuffix"
        TrimDragSide.NONE -> return
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color(0xF0111219),
        border = BorderStroke(1.dp, if (!snapLabel.isNullOrBlank()) SnapGuideColor else accentColor.copy(alpha = 0.9f)),
        modifier = modifier
            .shadow(6.dp, RoundedCornerShape(999.dp))
            .testTag("trim_feedback_badge"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Icon(
                Icons.Rounded.ContentCut,
                contentDescription = null,
                tint = if (!snapLabel.isNullOrBlank()) SnapGuideColor else accentColor,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFontFamily,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun ScrubFeedbackBadge(
    frameIndex: Int,
    fps: Int,
    holdForFrame: (Int) -> Int,
    snapLabel: String? = null,
    modifier: Modifier = Modifier,
) {
    val startExpanded = computeExpandedFrameStart(frameIndex, holdForFrame)
    val secs = startExpanded.toFloat() / fps.coerceAtLeast(1)
    val snapSuffix = if (!snapLabel.isNullOrBlank()) " · Snap: $snapLabel" else ""
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color(0xF0111219),
        border = BorderStroke(1.dp, if (!snapLabel.isNullOrBlank()) SnapGuideColor else Color.White.copy(alpha = 0.85f)),
        modifier = modifier
            .shadow(6.dp, RoundedCornerShape(999.dp))
            .testTag("playhead_scrub_badge"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Icon(
                Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = if (!snapLabel.isNullOrBlank()) SnapGuideColor else Color.White,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = "F${frameIndex + 1} · ${formatTimecodeSeconds(secs)}$snapSuffix",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFontFamily,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun SfxDragFeedbackBadge(
    clipName: String,
    frameIndex: Int,
    fps: Int,
    holdForFrame: (Int) -> Int,
    modifier: Modifier = Modifier,
) {
    val startExpanded = computeExpandedFrameStart(frameIndex, holdForFrame)
    val secs = startExpanded.toFloat() / fps.coerceAtLeast(1)
    val shortName = clipName.substringBeforeLast('.').take(14)
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color(0xF0111219),
        border = BorderStroke(1.dp, SfxLaneAccent),
        modifier = modifier
            .shadow(6.dp, RoundedCornerShape(999.dp))
            .testTag("sfx_drag_feedback_badge"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = SfxLaneAccent, modifier = Modifier.size(13.dp))
            Text(
                text = "SFX \"$shortName\" → F${frameIndex + 1} (${formatTimecodeSeconds(secs)})",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFontFamily,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun AudioTrimFeedbackBadge(
    startMs: Long,
    endMs: Long,
    accentColor: Color = TrimAccentAmber,
    modifier: Modifier = Modifier,
) {
    val durSec = ((endMs - startMs).coerceAtLeast(0L)) / 1000f
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color(0xF0111219),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.9f)),
        modifier = modifier
            .shadow(6.dp, RoundedCornerShape(999.dp))
            .testTag("audio_trim_feedback_badge"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = accentColor, modifier = Modifier.size(13.dp))
            Text(
                text = "Audio ${formatTimecodeSeconds(startMs / 1000f)}–${formatTimecodeSeconds(endMs / 1000f)} (${formatTrimDurationLabel(durSec)})",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFontFamily,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}
