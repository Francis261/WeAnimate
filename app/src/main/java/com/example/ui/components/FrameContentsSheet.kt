package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.example.data.model.BrushTrackerTag
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.StrokeElement
import com.example.engine.CanvasRenderer
import com.example.ui.theme.BrandPink
import com.example.ui.theme.BrandPinkSoft
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import kotlin.math.roundToInt

private enum class ContentFilter(val label: String) {
    ALL("All"),
    STROKES("Strokes"),
    SHAPES("Shapes"),
    FILLS("Fills"),
    CUTOUTS("Cut-outs"),
    TEXT("Text"),
    HIDDEN("Hidden"),
}

private val INSPECTOR_RECOLOR_SWATCHES = listOf(
    0xFF16161DL,
    0xFFFFFFFFL,
    0xFFFF1F71L,
    0xFFFF6B35L,
    0xFFFFD166L,
    0xFF00E5A3L,
    0xFF3E95FFL,
    0xFF9B5DE5L,
)

/**
 * Generates a readable automatic name for any [StrokeElement] when no custom label is set.
 */
fun frameElementDisplayName(el: StrokeElement, zNumber: Int): String {
    el.label?.takeIf { it.isNotBlank() }?.let { return it }
    return when {
        el.isEraser -> "Eraser #$zNumber"
        el.fillBitmapPath != null -> "Cut-out / Fill #$zNumber"
        el.textContent != null -> "Text: ${el.textContent.take(16)}"
        el.fillColorArgb != null -> "Paint Fill #$zNumber"
        el.shapeKind != null -> "${el.shapeKind.label} #$zNumber"
        else -> "${el.brushStyle.label} #$zNumber"
    }
}

private fun elementSubtitle(el: StrokeElement): String {
    val alphaPct = (el.opacity.coerceIn(0f, 1f) * 100f).roundToInt()
    val kind = when {
        el.isEraser -> "Eraser"
        el.fillBitmapPath != null -> "Raster"
        el.textContent != null -> "${el.textFont.label} · ${el.textStyle.label}"
        el.fillColorArgb != null -> "Bucket Fill"
        el.shapeKind != null -> if (el.shapeFilled) "Filled Shape" else "Outline Shape"
        else -> "${el.points.size} pts"
    }
    return "$kind · $alphaPct%${if (el.alphaClipped) " · Clip" else ""}"
}

private fun matchesFilter(el: StrokeElement, filter: ContentFilter): Boolean = when (filter) {
    ContentFilter.ALL -> true
    ContentFilter.STROKES -> !el.isEraser && el.shapeKind == null && el.textContent == null && el.fillColorArgb == null && el.fillBitmapPath == null
    ContentFilter.SHAPES -> el.shapeKind != null
    ContentFilter.FILLS -> el.fillColorArgb != null
    ContentFilter.CUTOUTS -> el.fillBitmapPath != null
    ContentFilter.TEXT -> el.textContent != null
    ContentFilter.HIDDEN -> el.isHidden
}

/**
 * Rich deep-inspection sheet for a single layer frame's drawings/elements stack.
 * Shows front-to-back Z-order (top row = drawn on top / frontmost) with smooth drag-to-reorder,
 * quick Z-index controls, hide/unhide, solo, lock, live opacity, recolor, rename, alpha-clip,
 * duplicate, extract to new layer, select on canvas, and delete.
 */
@Composable
fun FrameContentsSheet(
    layer: LayerData,
    layerIndex: Int,
    frameIndex: Int,
    frame: FrameData,
    revision: Int,
    onDismiss: () -> Unit,
    onReorderElement: (elementId: String, toBackingIndex: Int) -> Unit,
    onMoveElementStep: (elementId: String, delta: Int) -> Unit,
    onMoveElementToExtreme: (elementId: String, toFront: Boolean) -> Unit,
    onToggleElementHidden: (elementId: String) -> Unit,
    onSoloElement: (elementId: String) -> Unit,
    onShowAllElements: () -> Unit,
    onToggleElementLocked: (elementId: String) -> Unit,
    onSetElementOpacity: (elementId: String, opacity: Float) -> Unit,
    onRecolorElement: (elementId: String, colorArgb: Long) -> Unit,
    onToggleElementAlphaClip: (elementId: String) -> Unit,
    onRenameElement: (elementId: String, newLabel: String) -> Unit,
    onDuplicateElement: (elementId: String) -> Unit,
    onExtractElementToNewLayer: (elementId: String) -> Unit,
    onSelectElementOnCanvas: (elementId: String) -> Unit,
    onDeleteElement: (elementId: String) -> Unit,
    trackerTags: List<BrushTrackerTag> = emptyList(),
    savedPalette: List<Long> = emptyList(),
    onSaveToPalette: (Long) -> Unit = {},
    onRemoveFromPalette: (Long) -> Unit = {},
    onAssignElementTag: (elementId: String, tagId: String?) -> Unit = { _, _ -> },
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    var activeFilter by remember { mutableStateOf(ContentFilter.ALL) }
    var selectedTagFilterId by remember { mutableStateOf<String?>(null) }
    var expandedId by remember { mutableStateOf<String?>(null) }
    var renamingEl by remember { mutableStateOf<StrokeElement?>(null) }
    var renameText by remember { mutableStateOf("") }
    var recolorPickerEl by remember { mutableStateOf<StrokeElement?>(null) }
    val tagById = remember(trackerTags) { trackerTags.associateBy { it.id } }

    // Top-to-bottom list represents front-to-back Z-order (index 0 = frontmost / highest Z-index)
    val allTopDown = remember(frame.elements, revision) { frame.elements.asReversed() }
    val filteredTopDown = remember(allTopDown, activeFilter, selectedTagFilterId) {
        allTopDown.filter { el ->
            matchesFilter(el, activeFilter) && (selectedTagFilterId == null || el.trackerTagId == selectedTagFilterId)
        }
    }
    val hiddenCount = remember(frame.elements, revision) { frame.elements.count { it.isHidden } }
    val canDragReorder = activeFilter == ContentFilter.ALL && selectedTagFilterId == null && allTopDown.size > 1

    // Drag-to-reorder state (in top-down display indices)
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragFromIdx by remember { mutableIntStateOf(-1) }
    var dragHoverIdx by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val estimatedRowStridePx = with(density) { 74.dp.toPx() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
            shadowElevation = 18.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 560.dp)
                .heightIn(max = 680.dp)
                .testTag("frame_contents_sheet"),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioSurfaceHigh)
                        .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF00E5A3).copy(alpha = 0.16f))
                            .border(1.dp, Color(0xFF00E5A3).copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Layers,
                            contentDescription = null,
                            tint = Color(0xFF00E5A3),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${layer.name} · F${frameIndex + 1} Contents",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${frame.elements.size} drawing${if (frame.elements.size == 1) "" else "s"} · Top row is frontmost (highest Z)",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (hiddenCount > 0) {
                        Surface(
                            onClick = onShowAllElements,
                            shape = RoundedCornerShape(8.dp),
                            color = OnionPrevBlue.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, OnionPrevBlue.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("frame_contents_show_all_btn"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            ) {
                                Icon(Icons.Rounded.Visibility, contentDescription = "Show all", tint = OnionPrevBlue, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Show ($hiddenCount)", color = OnionPrevBlue, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("frame_contents_close_btn"),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                // Filter chip row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioSurfaceHigh.copy(alpha = 0.65f))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ContentFilter.entries.forEach { filter ->
                        val count = if (filter == ContentFilter.ALL) allTopDown.size else allTopDown.count { matchesFilter(it, filter) }
                        if (filter != ContentFilter.ALL && count == 0 && activeFilter != filter) return@forEach
                        val selected = activeFilter == filter
                        Surface(
                            onClick = { activeFilter = filter },
                            shape = RoundedCornerShape(9.dp),
                            color = if (selected) BrandPink.copy(alpha = 0.22f) else StudioSurface,
                            border = BorderStroke(1.dp, if (selected) BrandPink else StudioOutlineSubtle),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("frame_contents_filter_${filter.name.lowercase()}"),
                        ) {
                            Text(
                                text = "${filter.label} ($count)",
                                color = if (selected) BrandPinkSoft else TextSecondary,
                                fontSize = 10.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            )
                        }
                    }
                }

                HorizontalDivider(color = StudioOutlineSubtle)

                if (trackerTags.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val allSelected = selectedTagFilterId == null
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (allSelected) BrandPink.copy(alpha = 0.22f) else StudioSurfaceHigh,
                            border = BorderStroke(1.dp, if (allSelected) BrandPink else StudioOutline),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { selectedTagFilterId = null }
                                .testTag("frame_contents_tag_filter_all"),
                        ) {
                            Text(
                                text = "All Tags",
                                fontSize = 10.5.sp,
                                fontWeight = if (allSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (allSelected) BrandPink else TextSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                        trackerTags.forEach { tag ->
                            val count = allTopDown.count { it.trackerTagId == tag.id }
                            val tagCol = Color(tag.badgeColorArgb)
                            val active = selectedTagFilterId == tag.id
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (active) tagCol.copy(alpha = 0.24f) else StudioSurfaceHigh,
                                border = BorderStroke(1.dp, if (active) tagCol else StudioOutlineSubtle),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { selectedTagFilterId = if (active) null else tag.id }
                                    .testTag("frame_contents_tag_filter_${tag.id}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(tagCol),
                                    )
                                    Text(
                                        text = if (count > 0) "${tag.name} ($count)" else tag.name,
                                        fontSize = 10.5.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) TextPrimary else TextSecondary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = StudioOutlineSubtle)
                }

                if (filteredTopDown.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Rounded.Layers,
                                contentDescription = null,
                                tint = TextTertiary,
                                modifier = Modifier.size(36.dp),
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (frame.elements.isEmpty()) {
                                    "This frame has no drawings yet"
                                } else {
                                    "No items match \"${activeFilter.label}\""
                                },
                                color = TextSecondary,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = if (frame.elements.isEmpty()) {
                                    "Draw, paint, or paste artwork on ${layer.name} F${frameIndex + 1} to manage its Z-order here."
                                } else {
                                    "Tap \"All\" above to see every drawing in this frame."
                                },
                                color = TextTertiary,
                                fontSize = 11.5.sp,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                } else {
                    if (canDragReorder) {
                        Text(
                            text = "Drag ≡ handles to reorder Z-index, or tap any row for opacity, color, rename & more.",
                            color = TextTertiary,
                            fontSize = 10.5.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(
                            items = filteredTopDown,
                            key = { _, el -> el.id },
                        ) { displayIdx, el ->
                            val backingIndex = frame.elements.indexOfFirst { it.id == el.id }
                            val zNumber = backingIndex + 1
                            val isDragging = draggingId == el.id
                            val isExpanded = expandedId == el.id

                            val shiftOffsetPx = when {
                                draggingId == null || isDragging || dragFromIdx < 0 || dragHoverIdx < 0 -> 0f
                                dragFromIdx < dragHoverIdx && displayIdx in (dragFromIdx + 1)..dragHoverIdx -> -estimatedRowStridePx
                                dragFromIdx > dragHoverIdx && displayIdx in dragHoverIdx until dragFromIdx -> estimatedRowStridePx
                                else -> 0f
                            }
                            val animatedShift by animateFloatAsState(
                                targetValue = shiftOffsetPx,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "zRowShift",
                            )
                            val activeTy = if (isDragging) dragOffsetY else animatedShift

                            val canMoveUp = backingIndex < frame.elements.lastIndex
                            val canMoveDown = backingIndex > 0

                            FrameElementRowCard(
                                el = el,
                                zNumber = zNumber,
                                revision = revision,
                                isExpanded = isExpanded,
                                isDragging = isDragging,
                                canDragReorder = canDragReorder,
                                canMoveUp = canMoveUp,
                                canMoveDown = canMoveDown,
                                translationYPx = activeTy,
                                onToggleExpand = {
                                    expandedId = if (isExpanded) null else el.id
                                },
                                onToggleHidden = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleElementHidden(el.id)
                                },
                                onToggleLock = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleElementLocked(el.id)
                                },
                                onMoveStep = { delta ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onMoveElementStep(el.id, delta)
                                },
                                onMoveToExtreme = { toFront ->
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onMoveElementToExtreme(el.id, toFront)
                                },
                                onSolo = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSoloElement(el.id)
                                },
                                onOpacityChange = { op -> onSetElementOpacity(el.id, op) },
                                onRecolor = { argb -> onRecolorElement(el.id, argb) },
                                onOpenRecolorPicker = { recolorPickerEl = el },
                                assignedTag = el.trackerTagId?.let { tagById[it] },
                                allTrackerTags = trackerTags,
                                onAssignTag = { tid -> onAssignElementTag(el.id, tid) },
                                onToggleAlphaClip = { onToggleElementAlphaClip(el.id) },
                                onStartRename = {
                                    renameText = el.label ?: frameElementDisplayName(el, zNumber)
                                    renamingEl = el
                                },
                                onDuplicate = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onDuplicateElement(el.id)
                                },
                                onExtractLayer = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onExtractElementToNewLayer(el.id)
                                },
                                onSelectOnCanvas = {
                                    onSelectElementOnCanvas(el.id)
                                    onDismiss()
                                },
                                onDelete = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (expandedId == el.id) expandedId = null
                                    onDeleteElement(el.id)
                                },
                                dragHandleModifier = if (canDragReorder) {
                                    Modifier.pointerInput(el.id, allTopDown.size) {
                                        detectVerticalDragGestures(
                                            onDragStart = {
                                                val startIdx = allTopDown.indexOfFirst { it.id == el.id }
                                                if (startIdx >= 0) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    draggingId = el.id
                                                    dragFromIdx = startIdx
                                                    dragHoverIdx = startIdx
                                                    dragOffsetY = 0f
                                                }
                                            },
                                            onVerticalDrag = { change, dy ->
                                                change.consume()
                                                dragOffsetY += dy
                                                val target = (dragFromIdx + (dragOffsetY / estimatedRowStridePx).roundToInt())
                                                    .coerceIn(0, allTopDown.lastIndex)
                                                if (target != dragHoverIdx) {
                                                    dragHoverIdx = target
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                            },
                                            onDragEnd = {
                                                val id = draggingId
                                                val from = dragFromIdx
                                                val to = dragHoverIdx
                                                if (id != null && from >= 0 && to >= 0 && from != to) {
                                                    val toBacking = (frame.elements.lastIndex - to).coerceIn(0, frame.elements.lastIndex)
                                                    onReorderElement(id, toBacking)
                                                }
                                                draggingId = null
                                                dragFromIdx = -1
                                                dragHoverIdx = -1
                                                dragOffsetY = 0f
                                            },
                                            onDragCancel = {
                                                draggingId = null
                                                dragFromIdx = -1
                                                dragHoverIdx = -1
                                                dragOffsetY = 0f
                                            },
                                        )
                                    }
                                } else Modifier,
                            )
                        }
                    }
                }
            }
        }
    }

    // Inline rename dialog
    renamingEl?.let { target ->
        Dialog(onDismissRequest = { renamingEl = null }) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = StudioSurface,
                border = BorderStroke(1.dp, StudioOutline),
                modifier = Modifier.fillMaxWidth(0.9f),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Rename Drawing", style = MaterialTheme.typography.titleSmall, color = TextPrimary, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = renameText,
                        onValueChange = { renameText = it.take(36) },
                        singleLine = true,
                        label = { Text("Name") },
                        modifier = Modifier.fillMaxWidth().testTag("frame_contents_rename_input"),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Surface(
                            onClick = { renamingEl = null },
                            shape = RoundedCornerShape(8.dp),
                            color = Color.Transparent,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Text("Cancel", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            onClick = {
                                onRenameElement(target.id, renameText.trim())
                                renamingEl = null
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = BrandPink,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("frame_contents_rename_save"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = "Save name", tint = Color.White, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Save", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    recolorPickerEl?.let { target ->
        ColorPickerDialog(
            initialColorArgb = target.fillColorArgb ?: target.colorArgb,
            savedPalette = savedPalette,
            onDismiss = { recolorPickerEl = null },
            onColorSelected = { argb ->
                onRecolorElement(target.id, argb)
                recolorPickerEl = null
            },
            onSaveToPalette = onSaveToPalette,
            onRemoveFromPalette = onRemoveFromPalette,
        )
    }
}

@Composable
private fun FrameElementRowCard(
    el: StrokeElement,
    zNumber: Int,
    revision: Int,
    isExpanded: Boolean,
    isDragging: Boolean,
    canDragReorder: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    translationYPx: Float,
    onToggleExpand: () -> Unit,
    onToggleHidden: () -> Unit,
    onToggleLock: () -> Unit,
    onMoveStep: (Int) -> Unit,
    onMoveToExtreme: (Boolean) -> Unit,
    onSolo: () -> Unit,
    onOpacityChange: (Float) -> Unit,
    onRecolor: (Long) -> Unit,
    onOpenRecolorPicker: () -> Unit,
    assignedTag: BrushTrackerTag?,
    allTrackerTags: List<BrushTrackerTag>,
    onAssignTag: (String?) -> Unit,
    onToggleAlphaClip: () -> Unit,
    onStartRename: () -> Unit,
    onDuplicate: () -> Unit,
    onExtractLayer: () -> Unit,
    onSelectOnCanvas: () -> Unit,
    onDelete: () -> Unit,
    dragHandleModifier: Modifier,
) {
    val borderColor = when {
        isDragging -> Color(0xFF00E5A3)
        isExpanded -> BrandPink.copy(alpha = 0.85f)
        el.isHidden -> StudioOutlineSubtle
        else -> StudioOutline
    }
    val cardBg = when {
        isDragging -> StudioSurfaceHigh
        el.isHidden -> StudioSurface.copy(alpha = 0.55f)
        isExpanded -> StudioSurfaceHigh
        else -> StudioSurfaceHigh.copy(alpha = 0.72f)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cardBg,
        border = BorderStroke(if (isDragging || isExpanded) 1.5.dp else 1.dp, borderColor),
        shadowElevation = if (isDragging) 12.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 10f else 0f)
            .graphicsLayer {
                translationY = translationYPx
                scaleX = if (isDragging) 1.02f else 1f
                scaleY = if (isDragging) 1.02f else 1f
            }
            .testTag("frame_element_row_${el.id}"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Drag handle
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .then(dragHandleModifier)
                        .testTag("frame_element_drag_${el.id}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragIndicator,
                        contentDescription = "Drag to reorder Z-index",
                        tint = if (canDragReorder) TextSecondary else TextTertiary.copy(alpha = 0.35f),
                        modifier = Modifier.size(18.dp),
                    )
                }

                // Live thumbnail preview
                ElementThumbnailBox(
                    el = el,
                    revision = revision,
                    modifier = Modifier
                        .size(46.dp)
                        .alpha(if (el.isHidden) 0.42f else 1f),
                )
                Spacer(Modifier.width(9.dp))

                // Title, Z-badge, metadata
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .alpha(if (el.isHidden) 0.55f else 1f),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF00E5A3).copy(alpha = 0.16f))
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = "Z$zNumber",
                                color = Color(0xFF00E5A3),
                                fontSize = 9.sp,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        if (el.isHidden) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(StudioError.copy(alpha = 0.2f))
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                            ) {
                                Text("HIDDEN", color = StudioError, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (el.isLocked) {
                            Icon(Icons.Rounded.Lock, contentDescription = "Locked", tint = BrandPinkSoft, modifier = Modifier.size(11.dp))
                        }
                        if (assignedTag != null) {
                            val tagCol = Color(assignedTag.badgeColorArgb)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(tagCol.copy(alpha = 0.2f))
                                    .border(0.6.dp, tagCol.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                                    .testTag("frame_element_tag_badge_${el.id}"),
                            ) {
                                Text(
                                    text = assignedTag.name,
                                    color = tagCol,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = frameElementDisplayName(el, zNumber),
                        color = TextPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = elementSubtitle(el),
                        color = TextTertiary,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Quick Hide / Unhide
                IconButton(
                    onClick = onToggleHidden,
                    modifier = Modifier.testTag("frame_element_vis_${el.id}"),
                ) {
                    Icon(
                        imageVector = if (el.isHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (el.isHidden) "Unhide drawing" else "Hide drawing",
                        tint = if (el.isHidden) StudioError else TextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }

                // Quick Z-up / Z-down stacked pair
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(width = 30.dp, height = 24.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .clickable(enabled = canMoveUp) { onMoveStep(1) }
                            .testTag("frame_element_up_${el.id}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.ArrowUpward,
                            contentDescription = "Bring forward",
                            tint = if (canMoveUp) OnionPrevBlue else TextTertiary.copy(alpha = 0.25f),
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(width = 30.dp, height = 24.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .clickable(enabled = canMoveDown) { onMoveStep(-1) }
                            .testTag("frame_element_down_${el.id}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.ArrowDownward,
                            contentDescription = "Send backward",
                            tint = if (canMoveDown) OnionPrevBlue else TextTertiary.copy(alpha = 0.25f),
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }

            // Expandable deep-properties drawer
            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioSurface.copy(alpha = 0.7f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HorizontalDivider(color = StudioOutlineSubtle)

                    // Opacity slider
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Opacity", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(52.dp))
                        Slider(
                            value = el.opacity.coerceIn(0f, 1f),
                            onValueChange = onOpacityChange,
                            valueRange = 0.05f..1f,
                            colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                            modifier = Modifier.weight(1f).testTag("frame_element_opacity_${el.id}"),
                        )
                        Text(
                            text = "${(el.opacity.coerceIn(0f, 1f) * 100f).roundToInt()}%",
                            color = TextPrimary,
                            fontFamily = MonoFontFamily,
                            fontSize = 10.5.sp,
                            modifier = Modifier.width(36.dp),
                        )
                    }

                    // Recolor swatches + Custom Color Picker (skip for eraser & raster cutout)
                    if (!el.isEraser && el.fillBitmapPath == null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.FormatColorFill, contentDescription = "Recolor", tint = TextSecondary, modifier = Modifier.size(14.dp))
                            CustomColorPickerSwatchButton(
                                currentColorArgb = el.fillColorArgb ?: el.colorArgb,
                                onClick = onOpenRecolorPicker,
                                testTag = "frame_element_color_picker_${el.id}",
                                contentDescription = "Pick custom recolor",
                            )
                            INSPECTOR_RECOLOR_SWATCHES.forEach { argb ->
                                val isCurrent = (el.fillColorArgb ?: el.colorArgb) == argb
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .border(if (isCurrent) 2.dp else 1.dp, if (isCurrent) Color(0xFF00E5A3) else StudioOutline, CircleShape)
                                        .clickable { onRecolor(argb) },
                                )
                            }
                        }
                    }

                    // Tag Tracker assignment row (assign / change / remove)
                    if (allTrackerTags.isNotEmpty() || assignedTag != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Label, contentDescription = "Tag", tint = Color(0xFF00E5A3), modifier = Modifier.size(14.dp))
                            Text("Tag:", color = TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                            allTrackerTags.forEach { tag ->
                                val selected = assignedTag?.id == tag.id
                                val tagCol = Color(tag.badgeColorArgb)
                                Surface(
                                    onClick = { onAssignTag(if (selected) null else tag.id) },
                                    shape = RoundedCornerShape(7.dp),
                                    color = if (selected) tagCol.copy(alpha = 0.25f) else StudioSurfaceHigh,
                                    border = BorderStroke(1.dp, if (selected) tagCol else StudioOutlineSubtle),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("frame_element_assign_tag_${el.id}_${tag.id}"),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                    ) {
                                        Box(Modifier.size(6.dp).clip(CircleShape).background(tagCol))
                                        Text(
                                            text = tag.name,
                                            color = if (selected) TextPrimary else TextSecondary,
                                            fontSize = 10.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                            if (assignedTag != null) {
                                Surface(
                                    onClick = { onAssignTag(null) },
                                    shape = RoundedCornerShape(7.dp),
                                    color = StudioError.copy(alpha = 0.14f),
                                    border = BorderStroke(0.8.dp, StudioError.copy(alpha = 0.55f)),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("frame_element_remove_tag_${el.id}"),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                    ) {
                                        Icon(Icons.Rounded.LinkOff, contentDescription = "Remove tag", tint = StudioError, modifier = Modifier.size(12.dp))
                                        Text("Clear", color = StudioError, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    // Deep actions grid row 1: Z extremes, Solo, Lock, Rename
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        InspectorActionChip("Front", Icons.Rounded.VerticalAlignTop, OnionPrevBlue, enabled = canMoveUp, tag = "frame_element_front_${el.id}") { onMoveToExtreme(true) }
                        InspectorActionChip("Back", Icons.Rounded.VerticalAlignBottom, OnionPrevBlue, enabled = canMoveDown, tag = "frame_element_back_${el.id}") { onMoveToExtreme(false) }
                        InspectorActionChip("Solo", Icons.Rounded.RemoveRedEye, Color(0xFF00E5A3), tag = "frame_element_solo_${el.id}", onClick = onSolo)
                        InspectorActionChip(if (el.isLocked) "Unlock" else "Lock", if (el.isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen, BrandPinkSoft, tag = "frame_element_lock_${el.id}", onClick = onToggleLock)
                        InspectorActionChip("Rename", Icons.Rounded.Edit, TextPrimary, tag = "frame_element_rename_${el.id}", onClick = onStartRename)
                    }

                    // Deep actions grid row 2: Alpha Clip, Select, Duplicate, Layer+, Delete
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        InspectorActionChip("Select", Icons.Rounded.NearMe, Color(0xFF00E5A3), tag = "frame_element_select_${el.id}", onClick = onSelectOnCanvas)
                        if (!el.isEraser) {
                            InspectorActionChip(
                                if (el.alphaClipped) "Clip ON" else "Alpha Clip",
                                Icons.Rounded.Layers,
                                if (el.alphaClipped) Color(0xFFFFD166) else TextSecondary,
                                onClick = onToggleAlphaClip,
                            )
                        }
                        InspectorActionChip("Dup", Icons.Rounded.ContentCopy, OnionPrevBlue, tag = "frame_element_dup_${el.id}", onClick = onDuplicate)
                        InspectorActionChip("Layer+", Icons.Rounded.Layers, BrandPinkSoft, tag = "frame_element_extract_${el.id}", onClick = onExtractLayer)
                        InspectorActionChip("Delete", Icons.Rounded.DeleteOutline, StudioError, tag = "frame_element_del_${el.id}", onClick = onDelete)
                    }
                }
            }
        }
    }
}

@Composable
private fun InspectorActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    enabled: Boolean = true,
    tag: String = "",
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(8.dp),
        color = tint.copy(alpha = if (enabled) 0.14f else 0.05f),
        border = BorderStroke(0.8.dp, tint.copy(alpha = if (enabled) 0.55f else 0.2f)),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .then(if (tag.isNotEmpty()) Modifier.testTag(tag) else Modifier),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
        ) {
            Icon(icon, contentDescription = label, tint = tint.copy(alpha = if (enabled) 1f else 0.4f), modifier = Modifier.size(13.dp))
            Text(label, color = tint.copy(alpha = if (enabled) 1f else 0.4f), fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun ElementThumbnailBox(
    el: StrokeElement,
    revision: Int,
    modifier: Modifier = Modifier,
) {
    val bmp = remember(el, revision) {
        val sz = 92
        val b = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val c = AndroidCanvas(b)
        CanvasRenderer.drawElementPreview(c, el, sz.toFloat(), sz.toFloat())
        b
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, StudioOutline, RoundedCornerShape(8.dp)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cell = 6.dp.toPx()
            val cols = (size.width / cell).toInt() + 1
            val rows = (size.height / cell).toInt() + 1
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    drawRect(
                        color = if ((r + c) % 2 == 0) Color(0xFF2B2B38) else Color(0xFF1F1F29),
                        topLeft = Offset(c * cell, r * cell),
                        size = Size(cell, cell),
                    )
                }
            }
            drawImage(
                image = bmp.asImageBitmap(),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
            )
        }
    }
}
