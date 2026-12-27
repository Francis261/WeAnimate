package com.example.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.EnhancePreset
import com.example.data.model.LayerEffectConfig
import com.example.data.model.NormalizedPoint
import com.example.engine.BgRemovalMode
import com.example.engine.CreativeEffectsEngine
import com.example.engine.DetectedSubject
import com.example.engine.MediaCropAspect
import com.example.engine.MediaEditEngine
import com.example.engine.MediaImportDestination
import com.example.engine.NormRect
import com.example.engine.RefineStroke
import com.example.engine.SmartBgMode
import com.example.engine.SmartBgPreviewBackdrop
import com.example.engine.SmartBgRemovalEngine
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
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

private enum class MediaEditTab(val label: String, val icon: ImageVector) {
    CROP("Crop", Icons.Rounded.Crop),
    TRANSFORM("Transform", Icons.Rounded.Transform),
    ADJUST("Adjust", Icons.Rounded.Tune),
    LASSO("Lasso", Icons.Rounded.Gesture),
    REMOVE_BG("Remove BG", Icons.Rounded.AutoFixHigh),
}

private enum class MediaAdjustSub(val label: String) {
    TONE("Tone"),
    ENHANCE("Enhance"),
    OPTICS("Optics"),
}

private data class FitRect(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
    fun toNorm(pos: Offset): NormalizedPoint = NormalizedPoint(
        x = ((pos.x - left) / width.coerceAtLeast(1f)).coerceIn(0f, 1f),
        y = ((pos.y - top) / height.coerceAtLeast(1f)).coerceIn(0f, 1f),
    )
    fun toScreen(nx: Float, ny: Float): Offset = Offset(left + nx * width, top + ny * height)
}

private fun computeFitRect(canvasW: Float, canvasH: Float, bmpW: Int, bmpH: Int, padPx: Float): FitRect {
    val availW = (canvasW - padPx * 2f).coerceAtLeast(1f)
    val availH = (canvasH - padPx * 2f).coerceAtLeast(1f)
    val scale = min(availW / bmpW.coerceAtLeast(1), availH / bmpH.coerceAtLeast(1))
    val w = bmpW * scale
    val h = bmpH * scale
    val l = (canvasW - w) * 0.5f
    val t = (canvasH - h) * 0.5f
    return FitRect(l, t, w, h)
}

@Composable
fun MediaEditorDialog(
    sourceUri: Uri,
    initialDestination: MediaImportDestination,
    onDismiss: () -> Unit,
    onConfirm: (Bitmap, MediaImportDestination) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var originalBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val history = remember { mutableStateListOf<Bitmap>() }
    var historyIndex by remember { mutableIntStateOf(-1) }
    val currentBitmap: Bitmap? = history.getOrNull(historyIndex)

    var activeTab by remember { mutableStateOf(MediaEditTab.CROP) }
    var statusTip by remember { mutableStateOf<String?>(null) }

    // Crop state
    var cropAspect by remember { mutableStateOf(MediaCropAspect.FREE) }
    var cropRect by remember { mutableStateOf(NormRect(0.05f, 0.05f, 0.95f, 0.95f)) }
    var dragCropHandle by remember { mutableIntStateOf(0) } // 0=none, 1=TL, 2=TR, 3=BL, 4=BR, 5=MOVE

    // Transform state (previewed live, baked when user taps Apply or Confirm)
    var rotDeg by remember { mutableFloatStateOf(0f) }
    var flipH by remember { mutableStateOf(false) }
    var flipV by remember { mutableStateOf(false) }
    var scaleFactor by remember { mutableFloatStateOf(1f) }
    var offsetXNorm by remember { mutableFloatStateOf(0f) }
    var offsetYNorm by remember { mutableFloatStateOf(0f) }

    // Lasso state
    val lassoPoints = remember { mutableStateListOf<NormalizedPoint>() }
    var lassoKeepInside by remember { mutableStateOf(true) }
    var lassoFeatherPx by remember { mutableFloatStateOf(2f) }

    // Remove BG state (Smart Multi-Object + Keep/Cut Brush + Edge-Aware Tap + Color Key)
    var smartBgMode by remember { mutableStateOf(SmartBgMode.SMART_AI) }
    var bgTolerance by remember { mutableFloatStateOf(0.36f) }
    var bgEdgeSmooth by remember { mutableFloatStateOf(0.35f) }
    var bgFeather by remember { mutableFloatStateOf(0.24f) }
    var bgFillHoles by remember { mutableStateOf(true) }
    var bgDecontaminate by remember { mutableStateOf(true) }
    var bgBackdrop by remember { mutableStateOf(SmartBgPreviewBackdrop.CHECKER) }
    var bgCompareOriginal by remember { mutableStateOf(false) }
    var bgSampleColor by remember { mutableStateOf<Int?>(null) }
    var bgSamplePoint by remember { mutableStateOf<NormalizedPoint?>(null) }
    var showBgColorKeyPicker by remember { mutableStateOf(false) }
    var detectedSubjects by remember { mutableStateOf<List<DetectedSubject>>(emptyList()) }
    val refineStrokes = remember { mutableStateListOf<RefineStroke>() }
    var activeRefinePts by remember { mutableStateOf<List<NormalizedPoint>>(emptyList()) }
    var refineIsKeep by remember { mutableStateOf(true) }
    var refineBrushRadius by remember { mutableFloatStateOf(0.035f) }
    var bgSourceSnapshot by remember { mutableStateOf<Bitmap?>(null) }
    var bgModeBadge by remember { mutableStateOf<String?>(null) }

    // Adjust / Enhance / Optics state (non-destructive until Apply or Confirm)
    var adjustFx by remember { mutableStateOf(LayerEffectConfig()) }
    var adjustSub by remember { mutableStateOf(MediaAdjustSub.TONE) }
    var adjustPreviewBmp by remember { mutableStateOf<Bitmap?>(null) }
    val hasPendingAdjust = !adjustFx.isDefault

    val hasPendingTransform = abs(rotDeg) > 0.4f || flipH || flipV ||
        abs(scaleFactor - 1f) > 0.01f || abs(offsetXNorm) > 0.004f || abs(offsetYNorm) > 0.004f

    fun pushBitmap(bmp: Bitmap, message: String? = null) {
        while (history.size > historyIndex + 1) {
            history.removeAt(history.lastIndex)
        }
        if (history.size >= 14) {
            history.removeAt(0)
            historyIndex--
        }
        history.add(bmp)
        historyIndex = history.lastIndex
        cropRect = NormRect(0.05f, 0.05f, 0.95f, 0.95f)
        lassoPoints.clear()
        statusTip = message
    }

    fun resetTransformControls() {
        rotDeg = 0f
        flipH = false
        flipV = false
        scaleFactor = 1f
        offsetXNorm = 0f
        offsetYNorm = 0f
    }

    fun bakeTransformIfNeeded(onDone: (Bitmap) -> Unit) {
        val base = currentBitmap ?: return
        if (!hasPendingTransform) {
            onDone(base)
            return
        }
        scope.launch {
            busy = true
            val transformed = withContext(Dispatchers.Default) {
                MediaEditEngine.transformBitmap(
                    src = base,
                    rotationDeg = rotDeg,
                    flipH = flipH,
                    flipV = flipV,
                    scale = scaleFactor,
                    offsetXNorm = offsetXNorm,
                    offsetYNorm = offsetYNorm,
                )
            }
            resetTransformControls()
            pushBitmap(transformed, "Transform applied")
            busy = false
            onDone(transformed)
        }
    }

    fun finishWith(dest: MediaImportDestination) {
        if (busy) return
        val base = currentBitmap ?: return
        scope.launch {
            busy = true
            var result = base
            if (hasPendingTransform) {
                result = withContext(Dispatchers.Default) {
                    MediaEditEngine.transformBitmap(
                        src = result,
                        rotationDeg = rotDeg,
                        flipH = flipH,
                        flipV = flipV,
                        scale = scaleFactor,
                        offsetXNorm = offsetXNorm,
                        offsetYNorm = offsetYNorm,
                    )
                }
            }
            if (hasPendingAdjust) {
                val fxSnap = adjustFx
                result = withContext(Dispatchers.Default) {
                    CreativeEffectsEngine.processBitmap(result, fxSnap, includeColorMatrix = true, includePerspective = true)
                }
            }
            if (activeTab == MediaEditTab.LASSO && lassoPoints.size >= 3) {
                val poly = lassoPoints.toList()
                result = withContext(Dispatchers.Default) {
                    MediaEditEngine.applyLassoCutout(result, poly, lassoKeepInside, lassoFeatherPx)
                }
            }
            busy = false
            onConfirm(result, dest)
        }
    }

    LaunchedEffect(sourceUri) {
        loading = true
        loadError = null
        val decoded = withContext(Dispatchers.IO) {
            MediaEditEngine.decodeBitmapForEditing(context, sourceUri, MediaEditEngine.MAX_EDIT_DIMENSION)
        }
        if (decoded == null) {
            loadError = "Could not load selected photo."
        } else {
            originalBitmap = decoded
            history.clear()
            history.add(decoded)
            historyIndex = 0
            cropRect = NormRect(0.05f, 0.05f, 0.95f, 0.95f)
        }
        loading = false
    }

    val emerald = Color(0xFF00E5A3)

    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 18.dp)
                .widthIn(max = 760.dp)
                .testTag("media_editor_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
            shadowElevation = 20.dp,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { if (!busy) onDismiss() },
                        modifier = Modifier.testTag("media_edit_close"),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel media edit", tint = TextPrimary)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Edit Photo",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        val infoText = statusTip ?: currentBitmap?.let { "${it.width} × ${it.height} px" } ?: ""
                        if (infoText.isNotEmpty()) {
                            Text(
                                text = infoText,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                color = if (statusTip != null) emerald else TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    IconButton(
                        enabled = historyIndex > 0 && !busy,
                        onClick = {
                            if (historyIndex > 0) {
                                resetTransformControls()
                                historyIndex--
                                lassoPoints.clear()
                                cropRect = NormRect(0.05f, 0.05f, 0.95f, 0.95f)
                                statusTip = "Undone"
                            }
                        },
                        modifier = Modifier.testTag("media_edit_undo"),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = "Undo photo edit",
                            tint = if (historyIndex > 0) TextPrimary else TextSecondary.copy(alpha = 0.35f),
                        )
                    }
                    IconButton(
                        enabled = historyIndex < history.lastIndex && !busy,
                        onClick = {
                            if (historyIndex < history.lastIndex) {
                                resetTransformControls()
                                historyIndex++
                                lassoPoints.clear()
                                cropRect = NormRect(0.05f, 0.05f, 0.95f, 0.95f)
                                statusTip = "Redone"
                            }
                        },
                        modifier = Modifier.testTag("media_edit_redo"),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Redo,
                            contentDescription = "Redo photo edit",
                            tint = if (historyIndex < history.lastIndex) TextPrimary else TextSecondary.copy(alpha = 0.35f),
                        )
                    }
                    IconButton(
                        enabled = originalBitmap != null && !busy,
                        onClick = {
                            originalBitmap?.let { orig ->
                                resetTransformControls()
                                adjustFx = LayerEffectConfig()
                                bgSampleColor = null
                                bgSamplePoint = null
                                pushBitmap(orig, "Reset to original")
                            }
                        },
                        modifier = Modifier.testTag("media_edit_reset"),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Reset photo to original", tint = TextSecondary)
                    }
                }

                // Stage Area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF101218)),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        loading -> CircularProgressIndicator(color = BrandPink)
                        loadError != null -> Text(
                            text = loadError ?: "Unable to open photo",
                            color = BrandPink,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        currentBitmap != null -> {
                            val bmp = currentBitmap
                            LaunchedEffect(bmp, adjustFx, hasPendingAdjust) {
                                if (!hasPendingAdjust) {
                                    val old = adjustPreviewBmp
                                    adjustPreviewBmp = null
                                    if (old != null && old !== bmp && !old.isRecycled) old.recycle()
                                } else {
                                    val rendered = withContext(Dispatchers.Default) {
                                        val maxSide = 640
                                        val scale = min(1f, maxSide.toFloat() / maxOf(bmp.width, bmp.height).coerceAtLeast(1))
                                        val pw = (bmp.width * scale).roundToInt().coerceAtLeast(2)
                                        val ph = (bmp.height * scale).roundToInt().coerceAtLeast(2)
                                        val proxy = if (scale < 0.99f) Bitmap.createScaledBitmap(bmp, pw, ph, true) else bmp
                                        val out = CreativeEffectsEngine.processBitmap(proxy, adjustFx, includeColorMatrix = true, includePerspective = true)
                                        if (proxy !== bmp && proxy !== out) proxy.recycle()
                                        out
                                    }
                                    val old = adjustPreviewBmp
                                    adjustPreviewBmp = rendered
                                    if (old != null && old !== rendered && old !== bmp && !old.isRecycled) old.recycle()
                                }
                            }
                            val displayBmp = adjustPreviewBmp?.takeIf { !it.isRecycled && hasPendingAdjust } ?: bmp
                            val imageBmp = remember(displayBmp) { displayBmp.asImageBitmap() }
                            var stageW by remember { mutableFloatStateOf(1f) }
                            var stageH by remember { mutableFloatStateOf(1f) }
                            val padPx = 24f

                            val gestureModifier = when (activeTab) {
                                MediaEditTab.ADJUST -> Modifier
                                MediaEditTab.CROP -> Modifier.pointerInput(bmp, stageW, stageH) {
                                    detectDragGestures(
                                        onDragStart = { pos ->
                                            val fit = computeFitRect(stageW, stageH, bmp.width, bmp.height, padPx)
                                            val tl = fit.toScreen(cropRect.left, cropRect.top)
                                            val tr = fit.toScreen(cropRect.right, cropRect.top)
                                            val bl = fit.toScreen(cropRect.left, cropRect.bottom)
                                            val br = fit.toScreen(cropRect.right, cropRect.bottom)
                                            val r = 46f
                                            dragCropHandle = when {
                                                hypot(pos.x - tl.x, pos.y - tl.y) <= r -> 1
                                                hypot(pos.x - tr.x, pos.y - tr.y) <= r -> 2
                                                hypot(pos.x - bl.x, pos.y - bl.y) <= r -> 3
                                                hypot(pos.x - br.x, pos.y - br.y) <= r -> 4
                                                pos.x in tl.x..br.x && pos.y in tl.y..br.y -> 5
                                                else -> 0
                                            }
                                        },
                                        onDragEnd = { dragCropHandle = 0 },
                                        onDragCancel = { dragCropHandle = 0 },
                                        onDrag = { change, drag ->
                                            change.consume()
                                            val fit = computeFitRect(stageW, stageH, bmp.width, bmp.height, padPx)
                                            val dx = drag.x / fit.width.coerceAtLeast(1f)
                                            val dy = drag.y / fit.height.coerceAtLeast(1f)
                                            cropRect = when (dragCropHandle) {
                                                1 -> cropRect.copy(left = cropRect.left + dx, top = cropRect.top + dy).clamped()
                                                2 -> cropRect.copy(right = cropRect.right + dx, top = cropRect.top + dy).clamped()
                                                3 -> cropRect.copy(left = cropRect.left + dx, bottom = cropRect.bottom + dy).clamped()
                                                4 -> cropRect.copy(right = cropRect.right + dx, bottom = cropRect.bottom + dy).clamped()
                                                5 -> {
                                                    val w = cropRect.width
                                                    val h = cropRect.height
                                                    val nl = (cropRect.left + dx).coerceIn(0f, 1f - w)
                                                    val nt = (cropRect.top + dy).coerceIn(0f, 1f - h)
                                                    NormRect(nl, nt, nl + w, nt + h)
                                                }
                                                else -> cropRect
                                            }
                                        },
                                    )
                                }
                                MediaEditTab.TRANSFORM -> Modifier.pointerInput(bmp, stageW, stageH) {
                                    detectDragGestures { change, drag ->
                                        change.consume()
                                        val fit = computeFitRect(stageW, stageH, bmp.width, bmp.height, padPx)
                                        offsetXNorm = (offsetXNorm + drag.x / fit.width.coerceAtLeast(1f)).coerceIn(-0.8f, 0.8f)
                                        offsetYNorm = (offsetYNorm + drag.y / fit.height.coerceAtLeast(1f)).coerceIn(-0.8f, 0.8f)
                                    }
                                }
                                MediaEditTab.LASSO -> Modifier.pointerInput(bmp, stageW, stageH) {
                                    detectDragGestures(
                                        onDragStart = { pos ->
                                            val fit = computeFitRect(stageW, stageH, bmp.width, bmp.height, padPx)
                                            lassoPoints.clear()
                                            lassoPoints.add(fit.toNorm(pos))
                                            statusTip = null
                                        },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            val fit = computeFitRect(stageW, stageH, bmp.width, bmp.height, padPx)
                                            val np = fit.toNorm(change.position)
                                            val last = lassoPoints.lastOrNull()
                                            if (last == null || hypot(np.x - last.x, np.y - last.y) >= 0.008f) {
                                                lassoPoints.add(np)
                                            }
                                        },
                                    )
                                }
                                MediaEditTab.REMOVE_BG -> when (smartBgMode) {
                                    SmartBgMode.KEEP_CUT_BRUSH -> Modifier.pointerInput(bmp, stageW, stageH, refineIsKeep, refineBrushRadius) {
                                        detectDragGestures(
                                            onDragStart = { pos ->
                                                val fit = computeFitRect(stageW, stageH, bmp.width, bmp.height, padPx)
                                                val np = fit.toNorm(pos)
                                                activeRefinePts = listOf(np)
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                val fit = computeFitRect(stageW, stageH, bmp.width, bmp.height, padPx)
                                                val np = fit.toNorm(change.position)
                                                val last = activeRefinePts.lastOrNull()
                                                if (last == null || hypot(np.x - last.x, np.y - last.y) >= 0.008f) {
                                                    activeRefinePts = activeRefinePts + np
                                                }
                                            },
                                            onDragEnd = {
                                                if (activeRefinePts.isNotEmpty()) {
                                                    refineStrokes.add(RefineStroke(activeRefinePts, refineBrushRadius, refineIsKeep))
                                                    activeRefinePts = emptyList()
                                                }
                                            },
                                            onDragCancel = { activeRefinePts = emptyList() },
                                        )
                                    }
                                    SmartBgMode.MULTI_SUBJECT -> Modifier.pointerInput(bmp, stageW, stageH, detectedSubjects) {
                                        detectTapGestures { pos ->
                                            if (busy || detectedSubjects.isEmpty()) return@detectTapGestures
                                            val fit = computeFitRect(stageW, stageH, bmp.width, bmp.height, padPx)
                                            if (pos.x in fit.left..fit.right && pos.y in fit.top..fit.bottom) {
                                                val np = fit.toNorm(pos)
                                                // Pick smallest matching subject box under tap so foreground overlapping objects win
                                                val hit = detectedSubjects
                                                    .filter { s ->
                                                        np.x in s.boundsNorm.left..s.boundsNorm.right &&
                                                            np.y in s.boundsNorm.top..s.boundsNorm.bottom
                                                    }
                                                    .minByOrNull { it.areaFraction }
                                                if (hit != null) {
                                                    val updated = detectedSubjects.map { s ->
                                                        if (s.id == hit.id) s.copy(selected = !s.selected) else s
                                                    }
                                                    detectedSubjects = updated
                                                    val base = bgSourceSnapshot ?: bmp
                                                    scope.launch {
                                                        busy = true
                                                        val out = withContext(Dispatchers.Default) {
                                                            SmartBgRemovalEngine.applySelectedSubjects(
                                                                src = base,
                                                                subjects = updated,
                                                                edgeSmooth = bgEdgeSmooth,
                                                                feather = bgFeather,
                                                                fillHoles = bgFillHoles,
                                                                decontaminate = bgDecontaminate,
                                                            )
                                                        }
                                                        pushBitmap(out, "${updated.count { it.selected }}/${updated.size} objects kept")
                                                        busy = false
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    SmartBgMode.EDGE_TAP, SmartBgMode.COLOR_KEY -> Modifier.pointerInput(bmp, stageW, stageH, smartBgMode, bgTolerance, bgEdgeSmooth, bgFeather, bgDecontaminate) {
                                        detectTapGestures { pos ->
                                            if (busy) return@detectTapGestures
                                            val fit = computeFitRect(stageW, stageH, bmp.width, bmp.height, padPx)
                                            if (pos.x in fit.left..fit.right && pos.y in fit.top..fit.bottom) {
                                                val np = fit.toNorm(pos)
                                                val sampled = MediaEditEngine.sampleColorAtNormalized(bmp, np.x, np.y)
                                                bgSampleColor = sampled
                                                bgSamplePoint = np
                                                if (bgSourceSnapshot == null) bgSourceSnapshot = bmp
                                                scope.launch {
                                                    busy = true
                                                    val next = withContext(Dispatchers.Default) {
                                                        if (smartBgMode == SmartBgMode.EDGE_TAP) {
                                                            SmartBgRemovalEngine.edgeAwareTapRemove(
                                                                src = bmp,
                                                                seedXNorm = np.x,
                                                                seedYNorm = np.y,
                                                                toleranceFraction = bgTolerance,
                                                                edgeSmooth = bgEdgeSmooth,
                                                                feather = bgFeather,
                                                                decontaminate = bgDecontaminate,
                                                            )
                                                        } else {
                                                            MediaEditEngine.removeBackground(
                                                                src = bmp,
                                                                mode = BgRemovalMode.COLOR_KEY,
                                                                toleranceFraction = bgTolerance,
                                                                featherFraction = bgFeather,
                                                                seedColorArgb = sampled,
                                                                seedXNorm = np.x,
                                                                seedYNorm = np.y,
                                                            )
                                                        }
                                                    }
                                                    bgModeBadge = if (smartBgMode == SmartBgMode.EDGE_TAP) "Edge-Aware Tap" else "Color Key"
                                                    pushBitmap(next, "Background refined")
                                                    busy = false
                                                }
                                            }
                                        }
                                    }
                                    SmartBgMode.SMART_AI -> Modifier.pointerInput(bmp, stageW, stageH, bgTolerance, bgEdgeSmooth, bgFeather, bgFillHoles, bgDecontaminate) {
                                        detectTapGestures { pos ->
                                            if (busy) return@detectTapGestures
                                            val fit = computeFitRect(stageW, stageH, bmp.width, bmp.height, padPx)
                                            if (pos.x in fit.left..fit.right && pos.y in fit.top..fit.bottom) {
                                                val np = fit.toNorm(pos)
                                                bgSampleColor = MediaEditEngine.sampleColorAtNormalized(bmp, np.x, np.y)
                                                bgSamplePoint = np
                                                smartBgMode = SmartBgMode.EDGE_TAP
                                                if (bgSourceSnapshot == null) bgSourceSnapshot = bmp
                                                scope.launch {
                                                    busy = true
                                                    val next = withContext(Dispatchers.Default) {
                                                        SmartBgRemovalEngine.edgeAwareTapRemove(
                                                            src = bmp,
                                                            seedXNorm = np.x,
                                                            seedYNorm = np.y,
                                                            toleranceFraction = bgTolerance,
                                                            edgeSmooth = bgEdgeSmooth,
                                                            feather = bgFeather,
                                                            decontaminate = bgDecontaminate,
                                                        )
                                                    }
                                                    bgModeBadge = "Edge-Aware Tap"
                                                    pushBitmap(next, "Region removed cleanly")
                                                    busy = false
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .onSizeChanged {
                                        stageW = it.width.toFloat().coerceAtLeast(1f)
                                        stageH = it.height.toFloat().coerceAtLeast(1f)
                                    }
                                    .then(gestureModifier)
                                    .testTag("media_edit_canvas"),
                            ) {
                                val displayedImageBmp = remember(imageBmp, bgCompareOriginal, bgSourceSnapshot, activeTab) {
                                    val snap = bgSourceSnapshot
                                    if (activeTab == MediaEditTab.REMOVE_BG && bgCompareOriginal && snap != null) {
                                        snap.asImageBitmap()
                                    } else {
                                        imageBmp
                                    }
                                }
                                // Preview backdrop (checkerboard / dark / white / green chroma) + image
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            if (activeTab == MediaEditTab.TRANSFORM) {
                                                rotationZ = rotDeg
                                                scaleX = if (flipH) -scaleFactor else scaleFactor
                                                scaleY = if (flipV) -scaleFactor else scaleFactor
                                                translationX = offsetXNorm * size.width
                                                translationY = offsetYNorm * size.height
                                            }
                                        },
                                ) {
                                    val fit = computeFitRect(size.width, size.height, bmp.width, bmp.height, padPx)
                                    val activeBackdrop = if (activeTab == MediaEditTab.REMOVE_BG) bgBackdrop else SmartBgPreviewBackdrop.CHECKER
                                    when (activeBackdrop) {
                                        SmartBgPreviewBackdrop.CHECKER -> {
                                            val cell = 14.dp.toPx()
                                            val cols = ((fit.width / cell).toInt() + 1)
                                            val rows = ((fit.height / cell).toInt() + 1)
                                            for (ry in 0 until rows) {
                                                for (cx in 0 until cols) {
                                                    val x = fit.left + cx * cell
                                                    val y = fit.top + ry * cell
                                                    val cw = min(cell, fit.right - x)
                                                    val ch = min(cell, fit.bottom - y)
                                                    if (cw > 0f && ch > 0f) {
                                                        drawRect(
                                                            color = if ((cx + ry) % 2 == 0) Color(0xFF2B2F3A) else Color(0xFF20232C),
                                                            topLeft = Offset(x, y),
                                                            size = Size(cw, ch),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        SmartBgPreviewBackdrop.DARK -> drawRect(Color(0xFF0C0E14), Offset(fit.left, fit.top), Size(fit.width, fit.height))
                                        SmartBgPreviewBackdrop.LIGHT -> drawRect(Color(0xFFF6F7FA), Offset(fit.left, fit.top), Size(fit.width, fit.height))
                                        SmartBgPreviewBackdrop.CHROMA -> drawRect(Color(0xFF00C853), Offset(fit.left, fit.top), Size(fit.width, fit.height))
                                    }
                                    drawImage(
                                        image = displayedImageBmp,
                                        dstOffset = IntOffset(fit.left.roundToInt(), fit.top.roundToInt()),
                                        dstSize = IntSize(fit.width.roundToInt().coerceAtLeast(1), fit.height.roundToInt().coerceAtLeast(1)),
                                    )
                                }

                                // Interactive Overlay (Crop rect / Lasso path / Sample marker)
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val fit = computeFitRect(size.width, size.height, bmp.width, bmp.height, padPx)
                                    when (activeTab) {
                                        MediaEditTab.CROP -> {
                                            val tl = fit.toScreen(cropRect.left, cropRect.top)
                                            val br = fit.toScreen(cropRect.right, cropRect.bottom)
                                            val cw = br.x - tl.x
                                            val ch = br.y - tl.y
                                            // Dim outside crop
                                            val dim = Color.Black.copy(alpha = 0.56f)
                                            drawRect(dim, Offset(fit.left, fit.top), Size(fit.width, (tl.y - fit.top).coerceAtLeast(0f)))
                                            drawRect(dim, Offset(fit.left, br.y), Size(fit.width, (fit.bottom - br.y).coerceAtLeast(0f)))
                                            drawRect(dim, Offset(fit.left, tl.y), Size((tl.x - fit.left).coerceAtLeast(0f), ch))
                                            drawRect(dim, Offset(br.x, tl.y), Size((fit.right - br.x).coerceAtLeast(0f), ch))
                                            // Rule of thirds
                                            val third = Color.White.copy(alpha = 0.3f)
                                            for (i in 1..2) {
                                                drawLine(third, Offset(tl.x + cw * i / 3f, tl.y), Offset(tl.x + cw * i / 3f, br.y), 1f)
                                                drawLine(third, Offset(tl.x, tl.y + ch * i / 3f), Offset(br.x, tl.y + ch * i / 3f), 1f)
                                            }
                                            drawRect(emerald, tl, Size(cw, ch), style = Stroke(width = 2.dp.toPx()))
                                            // Corner handles
                                            val hr = 10.dp.toPx()
                                            listOf(
                                                tl,
                                                Offset(br.x, tl.y),
                                                Offset(tl.x, br.y),
                                                br,
                                            ).forEach { c ->
                                                drawCircle(Color(0xFF101218), hr, c)
                                                drawCircle(emerald, hr, c, style = Stroke(width = 2.5.dp.toPx()))
                                            }
                                        }
                                        MediaEditTab.LASSO -> {
                                            if (lassoPoints.size >= 2) {
                                                val p = Path()
                                                val p0 = fit.toScreen(lassoPoints[0].x, lassoPoints[0].y)
                                                p.moveTo(p0.x, p0.y)
                                                for (i in 1 until lassoPoints.size) {
                                                    val sp = fit.toScreen(lassoPoints[i].x, lassoPoints[i].y)
                                                    p.lineTo(sp.x, sp.y)
                                                }
                                                if (lassoPoints.size >= 3) {
                                                    p.close()
                                                    drawPath(
                                                        p,
                                                        color = if (lassoKeepInside) emerald.copy(alpha = 0.16f) else BrandPink.copy(alpha = 0.2f),
                                                    )
                                                }
                                                drawPath(
                                                    p,
                                                    color = Color.Black.copy(alpha = 0.65f),
                                                    style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                                                )
                                                drawPath(
                                                    p,
                                                    color = if (lassoKeepInside) emerald else BrandPink,
                                                    style = Stroke(
                                                        width = 3f,
                                                        cap = StrokeCap.Round,
                                                        join = StrokeJoin.Round,
                                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                                                    ),
                                                )
                                                drawCircle(Color.White, 6f, p0)
                                            }
                                        }
                                        MediaEditTab.REMOVE_BG -> {
                                            // Draw detected multi-subject outlines in Subjects mode
                                            if (smartBgMode == SmartBgMode.MULTI_SUBJECT && detectedSubjects.isNotEmpty() && !bgCompareOriginal) {
                                                detectedSubjects.forEach { subj ->
                                                    val tl = fit.toScreen(subj.boundsNorm.left, subj.boundsNorm.top)
                                                    val br = fit.toScreen(subj.boundsNorm.right, subj.boundsNorm.bottom)
                                                    val boxColor = if (subj.selected) emerald else BrandPink
                                                    drawRect(
                                                        color = boxColor.copy(alpha = if (subj.selected) 0.08f else 0.16f),
                                                        topLeft = tl,
                                                        size = Size((br.x - tl.x).coerceAtLeast(4f), (br.y - tl.y).coerceAtLeast(4f)),
                                                    )
                                                    drawRect(
                                                        color = boxColor,
                                                        topLeft = tl,
                                                        size = Size((br.x - tl.x).coerceAtLeast(4f), (br.y - tl.y).coerceAtLeast(4f)),
                                                        style = Stroke(
                                                            width = if (subj.selected) 2.2.dp.toPx() else 1.5.dp.toPx(),
                                                            pathEffect = if (subj.selected) null else PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f),
                                                        ),
                                                    )
                                                }
                                            }
                                            // Draw interactive Keep (green) / Cut (pink-red) refine strokes
                                            if (smartBgMode == SmartBgMode.KEEP_CUT_BRUSH && !bgCompareOriginal) {
                                                val allStrokes = if (activeRefinePts.isNotEmpty()) {
                                                    refineStrokes + RefineStroke(activeRefinePts, refineBrushRadius, refineIsKeep)
                                                } else refineStrokes
                                                allStrokes.forEach { st ->
                                                    if (st.points.isEmpty()) return@forEach
                                                    val strokeColor = if (st.isKeep) emerald.copy(alpha = 0.72f) else BrandPink.copy(alpha = 0.72f)
                                                    val pxWidth = (st.radiusNorm * min(fit.width, fit.height) * 2f).coerceAtLeast(8f)
                                                    if (st.points.size == 1) {
                                                        val c = fit.toScreen(st.points[0].x, st.points[0].y)
                                                        drawCircle(strokeColor, pxWidth * 0.5f, c)
                                                    } else {
                                                        val path = Path().apply {
                                                            val p0 = fit.toScreen(st.points[0].x, st.points[0].y)
                                                            moveTo(p0.x, p0.y)
                                                            for (i in 1 until st.points.size) {
                                                                val pi = fit.toScreen(st.points[i].x, st.points[i].y)
                                                                lineTo(pi.x, pi.y)
                                                            }
                                                        }
                                                        drawPath(
                                                            path = path,
                                                            color = strokeColor,
                                                            style = Stroke(width = pxWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
                                                        )
                                                    }
                                                }
                                            }
                                            bgSamplePoint?.let { sp ->
                                                val pt = fit.toScreen(sp.x, sp.y)
                                                val c = bgSampleColor?.let { Color(it) } ?: Color.White
                                                drawCircle(Color.Black.copy(alpha = 0.7f), 11.dp.toPx(), pt)
                                                drawCircle(c, 8.dp.toPx(), pt)
                                                drawCircle(emerald, 11.dp.toPx(), pt, style = Stroke(width = 2.dp.toPx()))
                                            }
                                        }
                                        MediaEditTab.TRANSFORM -> {
                                            val tl = Offset(fit.left, fit.top)
                                            drawRect(
                                                color = OnionPrevBlue.copy(alpha = 0.35f),
                                                topLeft = tl,
                                                size = Size(fit.width, fit.height),
                                                style = Stroke(
                                                    width = 1.5f,
                                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                                                ),
                                            )
                                        }
                                        MediaEditTab.ADJUST -> Unit
                                    }
                                }
                            }
                        }
                    }

                    if (busy) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = emerald)
                        }
                    }
                }

                // Mode-specific controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    when (activeTab) {
                        MediaEditTab.CROP -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MediaCropAspect.entries.forEach { aspect ->
                                    MediaEditChip(
                                        label = aspect.label,
                                        active = cropAspect == aspect,
                                        accent = emerald,
                                        onClick = {
                                            cropAspect = aspect
                                            currentBitmap?.let { bmp ->
                                                cropRect = MediaEditEngine.computeAspectCropRect(bmp.width, bmp.height, aspect.ratio)
                                            }
                                        },
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                Button(
                                    enabled = currentBitmap != null && !busy,
                                    onClick = {
                                        val bmp = currentBitmap ?: return@Button
                                        scope.launch {
                                            busy = true
                                            val cropped = withContext(Dispatchers.Default) {
                                                MediaEditEngine.cropNormalized(bmp, cropRect)
                                            }
                                            pushBitmap(cropped, "Cropped ${cropped.width}×${cropped.height}")
                                            busy = false
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = emerald, contentColor = Color(0xFF0A1612)),
                                    modifier = Modifier.testTag("media_apply_crop"),
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Apply Crop", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        MediaEditTab.TRANSFORM -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MediaEditChip("−90°", false, OnionPrevBlue, icon = Icons.AutoMirrored.Rounded.RotateLeft) {
                                    rotDeg = ((rotDeg - 90f + 180f) % 360f) - 180f
                                }
                                MediaEditChip("+90°", false, OnionPrevBlue, icon = Icons.AutoMirrored.Rounded.RotateRight) {
                                    rotDeg = ((rotDeg + 90f + 180f) % 360f) - 180f
                                }
                                MediaEditChip("Flip H", flipH, OnionPrevBlue, icon = Icons.Rounded.Flip) {
                                    flipH = !flipH
                                }
                                MediaEditChip("Flip V", flipV, OnionPrevBlue) {
                                    flipV = !flipV
                                }
                                MediaEditChip("Reset", false, TextSecondary) {
                                    resetTransformControls()
                                }
                                Button(
                                    enabled = currentBitmap != null && hasPendingTransform && !busy,
                                    onClick = { bakeTransformIfNeeded { } },
                                    colors = ButtonDefaults.buttonColors(containerColor = OnionPrevBlue, contentColor = Color.White),
                                    modifier = Modifier.testTag("media_apply_transform"),
                                ) {
                                    Text("Apply", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    "Rot ${rotDeg.roundToInt()}°",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = MonoFontFamily,
                                    color = TextSecondary,
                                    modifier = Modifier.width(56.dp),
                                )
                                Slider(
                                    value = rotDeg,
                                    onValueChange = { rotDeg = it },
                                    valueRange = -180f..180f,
                                    colors = SliderDefaults.colors(thumbColor = OnionPrevBlue, activeTrackColor = OnionPrevBlue),
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    "${(scaleFactor * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = MonoFontFamily,
                                    color = TextSecondary,
                                    modifier = Modifier.width(42.dp),
                                )
                                Slider(
                                    value = scaleFactor,
                                    onValueChange = { scaleFactor = it },
                                    valueRange = 0.5f..2.5f,
                                    colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        MediaEditTab.ADJUST -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MediaAdjustSub.entries.forEach { sub ->
                                    MediaEditChip(sub.label, adjustSub == sub, OnionPrevBlue) { adjustSub = sub }
                                }
                                MediaEditChip("Reset", false, TextSecondary) {
                                    adjustFx = LayerEffectConfig()
                                }
                                Button(
                                    enabled = currentBitmap != null && hasPendingAdjust && !busy,
                                    onClick = {
                                        val bmp = currentBitmap ?: return@Button
                                        val fxSnap = adjustFx
                                        scope.launch {
                                            busy = true
                                            val processed = withContext(Dispatchers.Default) {
                                                CreativeEffectsEngine.processBitmap(bmp, fxSnap, includeColorMatrix = true, includePerspective = true)
                                            }
                                            adjustFx = LayerEffectConfig()
                                            pushBitmap(processed, "Adjust applied")
                                            busy = false
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = emerald, contentColor = Color(0xFF0A1612)),
                                    modifier = Modifier.testTag("media_apply_adjust"),
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Apply", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            when (adjustSub) {
                                MediaAdjustSub.TONE -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        MediaCompactSlider("Bright", "${adjustFx.brightness.roundToInt()}", adjustFx.brightness, -100f..100f, BrandPink) { v -> adjustFx = adjustFx.copy(brightness = v) }
                                        MediaCompactSlider("Contrast", "${"%.1f".format(adjustFx.contrast)}x", adjustFx.contrast, 0.25f..2.2f, BrandPink) { v -> adjustFx = adjustFx.copy(contrast = v) }
                                        MediaCompactSlider("Clarity", "${adjustFx.clarity.roundToInt()}", adjustFx.clarity, -100f..100f, emerald) { v -> adjustFx = adjustFx.copy(clarity = v) }
                                        MediaCompactSlider("Sat", "${"%.1f".format(adjustFx.saturation)}x", adjustFx.saturation, 0f..2.2f, OnionPrevBlue) { v -> adjustFx = adjustFx.copy(saturation = v) }
                                        MediaCompactSlider("Shadow", "${adjustFx.shadows.roundToInt()}", adjustFx.shadows, -100f..100f, OnionPrevBlue) { v -> adjustFx = adjustFx.copy(shadows = v) }
                                        MediaCompactSlider("Highlt", "${adjustFx.highlights.roundToInt()}", adjustFx.highlights, -100f..100f, Color(0xFFFFB800)) { v -> adjustFx = adjustFx.copy(highlights = v) }
                                        MediaCompactSlider("Temp", "${adjustFx.temperature.roundToInt()}", adjustFx.temperature, -100f..100f, Color(0xFFFFB800)) { v -> adjustFx = adjustFx.copy(temperature = v) }
                                        MediaCompactSlider("Hue", "${adjustFx.hueShiftDeg.roundToInt()}°", adjustFx.hueShiftDeg, -180f..180f, Color(0xFF9C6BFF)) { v -> adjustFx = adjustFx.copy(hueShiftDeg = v) }
                                    }
                                }
                                MediaAdjustSub.ENHANCE -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        EnhancePreset.entries.forEach { preset ->
                                            MediaEditChip(preset.label, adjustFx.enhancePreset == preset, Color(0xFFFFB800)) {
                                                adjustFx = adjustFx.copy(enhancePreset = preset)
                                            }
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            "Str ${(adjustFx.enhanceStrength * 100).roundToInt()}%",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = MonoFontFamily,
                                            color = TextSecondary,
                                            modifier = Modifier.width(62.dp),
                                        )
                                        Slider(
                                            value = adjustFx.enhanceStrength,
                                            onValueChange = { adjustFx = adjustFx.copy(enhanceStrength = it) },
                                            valueRange = 0f..1f,
                                            colors = SliderDefaults.colors(thumbColor = Color(0xFFFFB800), activeTrackColor = Color(0xFFFFB800)),
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                                MediaAdjustSub.OPTICS -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        MediaCompactSlider("Tilt X", "${(adjustFx.perspectiveTiltX * 100).roundToInt()}%", adjustFx.perspectiveTiltX, -1f..1f, OnionPrevBlue) { v -> adjustFx = adjustFx.copy(perspectiveTiltX = v) }
                                        MediaCompactSlider("Tilt Y", "${(adjustFx.perspectiveTiltY * 100).roundToInt()}%", adjustFx.perspectiveTiltY, -1f..1f, OnionPrevBlue) { v -> adjustFx = adjustFx.copy(perspectiveTiltY = v) }
                                        MediaCompactSlider("Vignette", "${(adjustFx.vignette * 100).roundToInt()}%", adjustFx.vignette, 0f..1f, Color(0xFFFFB800)) { v -> adjustFx = adjustFx.copy(vignette = v) }
                                        MediaCompactSlider("RGB Split", "${(adjustFx.chromaticShift * 100).roundToInt()}%", adjustFx.chromaticShift, 0f..1f, BrandPink) { v -> adjustFx = adjustFx.copy(chromaticShift = v) }
                                        MediaCompactSlider("Pixelate", "${(adjustFx.pixelate * 100).roundToInt()}%", adjustFx.pixelate, 0f..1f, emerald) { v -> adjustFx = adjustFx.copy(pixelate = v) }
                                    }
                                }
                            }
                        }

                        MediaEditTab.LASSO -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MediaEditChip("Keep Inside", lassoKeepInside, emerald) { lassoKeepInside = true }
                                MediaEditChip("Erase Inside", !lassoKeepInside, BrandPink) { lassoKeepInside = false }
                                MediaEditChip("Clear", false, TextSecondary) { lassoPoints.clear() }
                                Button(
                                    enabled = currentBitmap != null && lassoPoints.size >= 3 && !busy,
                                    onClick = {
                                        val bmp = currentBitmap ?: return@Button
                                        val poly = lassoPoints.toList()
                                        scope.launch {
                                            busy = true
                                            val cut = withContext(Dispatchers.Default) {
                                                MediaEditEngine.applyLassoCutout(bmp, poly, lassoKeepInside, lassoFeatherPx)
                                            }
                                            pushBitmap(cut, if (lassoKeepInside) "Kept lasso cutout" else "Erased lasso region")
                                            busy = false
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (lassoKeepInside) emerald else BrandPink,
                                        contentColor = if (lassoKeepInside) Color(0xFF0A1612) else Color.White,
                                    ),
                                    modifier = Modifier.testTag("media_apply_lasso"),
                                ) {
                                    Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Cut", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    "Soft ${lassoFeatherPx.roundToInt()}px",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = MonoFontFamily,
                                    color = TextSecondary,
                                    modifier = Modifier.width(64.dp),
                                )
                                Slider(
                                    value = lassoFeatherPx,
                                    onValueChange = { lassoFeatherPx = it },
                                    valueRange = 0f..14f,
                                    colors = SliderDefaults.colors(thumbColor = emerald, activeTrackColor = emerald),
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = if (lassoPoints.size < 3) "Draw loop on photo" else "${lassoPoints.size} pts",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                )
                            }
                        }

                        MediaEditTab.REMOVE_BG -> {
                            // Top row: intelligent mode selector + Before/After compare + Backdrop switcher
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SmartBgMode.entries.forEach { mode ->
                                    MediaEditChip(mode.label, smartBgMode == mode, emerald) {
                                        smartBgMode = mode
                                        if (mode == SmartBgMode.MULTI_SUBJECT && detectedSubjects.isEmpty() && currentBitmap != null && !busy) {
                                            val src = bgSourceSnapshot ?: currentBitmap
                                            if (bgSourceSnapshot == null) bgSourceSnapshot = src
                                            scope.launch {
                                                busy = true
                                                val found = withContext(Dispatchers.Default) {
                                                    SmartBgRemovalEngine.detectSelectableSubjects(
                                                        src = src,
                                                        sensitivity = bgTolerance,
                                                        tryMlKit = true,
                                                    )
                                                }
                                                detectedSubjects = found
                                                bgModeBadge = if (found.isEmpty()) "No objects isolated" else "${found.size} objects detected"
                                                statusTip = if (found.isEmpty()) "Try Keep/Cut brush to mark foreground" else "Tap any object box to keep or remove"
                                                busy = false
                                            }
                                        }
                                    }
                                }
                                if (bgSourceSnapshot != null) {
                                    MediaEditChip(
                                        label = if (bgCompareOriginal) "Original" else "Compare",
                                        active = bgCompareOriginal,
                                        accent = OnionPrevBlue,
                                    ) { bgCompareOriginal = !bgCompareOriginal }
                                }
                                SmartBgPreviewBackdrop.entries.forEach { bd ->
                                    val bdColor = when (bd) {
                                        SmartBgPreviewBackdrop.CHECKER -> Color(0xFF475066)
                                        SmartBgPreviewBackdrop.DARK -> Color(0xFF10131A)
                                        SmartBgPreviewBackdrop.LIGHT -> Color(0xFFF2F4F8)
                                        SmartBgPreviewBackdrop.CHROMA -> Color(0xFF00C853)
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = bdColor,
                                        border = BorderStroke(if (bgBackdrop == bd) 2.dp else 1.dp, if (bgBackdrop == bd) emerald else StudioOutline),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .clickable { bgBackdrop = bd }
                                            .testTag("media_bg_backdrop_${bd.name.lowercase()}"),
                                    ) {}
                                }
                            }

                            // Contextual action bar per Smart BG mode
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                when (smartBgMode) {
                                    SmartBgMode.SMART_AI -> {
                                        Button(
                                            enabled = currentBitmap != null && !busy,
                                            onClick = {
                                                val base = bgSourceSnapshot ?: currentBitmap ?: return@Button
                                                if (bgSourceSnapshot == null) bgSourceSnapshot = base
                                                scope.launch {
                                                    busy = true
                                                    val res = withContext(Dispatchers.Default) {
                                                        SmartBgRemovalEngine.smartAutoRemoveBackground(
                                                            src = base,
                                                            sensitivity = bgTolerance,
                                                            edgeSmooth = bgEdgeSmooth,
                                                            feather = bgFeather,
                                                            fillHoles = bgFillHoles,
                                                            decontaminate = bgDecontaminate,
                                                            tryMlKit = true,
                                                        )
                                                    }
                                                    detectedSubjects = res.detectedSubjects
                                                    bgModeBadge = res.modeLabel
                                                    bgCompareOriginal = false
                                                    pushBitmap(res.bitmap, res.modeLabel)
                                                    busy = false
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = emerald, contentColor = Color(0xFF0A1612)),
                                            modifier = Modifier.testTag("media_apply_bg_remove"),
                                        ) {
                                            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Smart Remove BG", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        MediaEditChip("Fill Holes", bgFillHoles, OnionPrevBlue) { bgFillHoles = !bgFillHoles }
                                        MediaEditChip("Spill Fix", bgDecontaminate, emerald) { bgDecontaminate = !bgDecontaminate }
                                        bgModeBadge?.let { badge ->
                                            Text(badge, fontSize = 10.sp, color = emerald, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    SmartBgMode.MULTI_SUBJECT -> {
                                        detectedSubjects.forEach { subj ->
                                            MediaEditChip(
                                                label = subj.label,
                                                active = subj.selected,
                                                accent = if (subj.selected) emerald else BrandPink,
                                            ) {
                                                val updated = detectedSubjects.map { if (it.id == subj.id) it.copy(selected = !it.selected) else it }
                                                detectedSubjects = updated
                                                val base = bgSourceSnapshot ?: currentBitmap ?: return@MediaEditChip
                                                scope.launch {
                                                    busy = true
                                                    val out = withContext(Dispatchers.Default) {
                                                        SmartBgRemovalEngine.applySelectedSubjects(
                                                            src = base,
                                                            subjects = updated,
                                                            edgeSmooth = bgEdgeSmooth,
                                                            feather = bgFeather,
                                                            fillHoles = bgFillHoles,
                                                            decontaminate = bgDecontaminate,
                                                        )
                                                    }
                                                    pushBitmap(out, "${updated.count { it.selected }}/${updated.size} kept")
                                                    busy = false
                                                }
                                            }
                                        }
                                        MediaEditChip("Detect", false, OnionPrevBlue) {
                                            val src = bgSourceSnapshot ?: currentBitmap ?: return@MediaEditChip
                                            if (bgSourceSnapshot == null) bgSourceSnapshot = src
                                            scope.launch {
                                                busy = true
                                                val found = withContext(Dispatchers.Default) {
                                                    SmartBgRemovalEngine.detectSelectableSubjects(src, sensitivity = bgTolerance, tryMlKit = true)
                                                }
                                                detectedSubjects = found
                                                statusTip = "${found.size} objects found — tap to keep/remove"
                                                busy = false
                                            }
                                        }
                                        if (detectedSubjects.isNotEmpty()) {
                                            MediaEditChip("Invert", false, BrandPink) {
                                                val updated = detectedSubjects.map { it.copy(selected = !it.selected) }
                                                detectedSubjects = updated
                                                val base = bgSourceSnapshot ?: currentBitmap ?: return@MediaEditChip
                                                scope.launch {
                                                    busy = true
                                                    val out = withContext(Dispatchers.Default) {
                                                        SmartBgRemovalEngine.applySelectedSubjects(
                                                            src = base,
                                                            subjects = updated,
                                                            edgeSmooth = bgEdgeSmooth,
                                                            feather = bgFeather,
                                                            fillHoles = bgFillHoles,
                                                            decontaminate = bgDecontaminate,
                                                        )
                                                    }
                                                    pushBitmap(out, "Selection inverted")
                                                    busy = false
                                                }
                                            }
                                        }
                                    }
                                    SmartBgMode.KEEP_CUT_BRUSH -> {
                                        MediaEditChip("Keep", refineIsKeep, emerald) { refineIsKeep = true }
                                        MediaEditChip("Cut", !refineIsKeep, BrandPink) { refineIsKeep = false }
                                        MediaEditChip("Undo", false, TextSecondary) {
                                            if (refineStrokes.isNotEmpty()) refineStrokes.removeAt(refineStrokes.lastIndex)
                                        }
                                        MediaEditChip("Clear", false, TextSecondary) { refineStrokes.clear() }
                                        Button(
                                            enabled = refineStrokes.isNotEmpty() && currentBitmap != null && !busy,
                                            onClick = {
                                                val cur = currentBitmap ?: return@Button
                                                val base = bgSourceSnapshot ?: cur
                                                if (bgSourceSnapshot == null) bgSourceSnapshot = base
                                                val snapStrokes = refineStrokes.toList()
                                                scope.launch {
                                                    busy = true
                                                    val out = withContext(Dispatchers.Default) {
                                                        SmartBgRemovalEngine.applyRefineStrokes(
                                                            originalSrc = base,
                                                            currentCutout = cur,
                                                            strokes = snapStrokes,
                                                            edgeSmooth = bgEdgeSmooth,
                                                            feather = bgFeather,
                                                            fillHoles = bgFillHoles,
                                                            decontaminate = bgDecontaminate,
                                                        )
                                                    }
                                                    refineStrokes.clear()
                                                    bgCompareOriginal = false
                                                    pushBitmap(out, "Edge-aware refine applied")
                                                    busy = false
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = emerald, contentColor = Color(0xFF0A1612)),
                                            modifier = Modifier.testTag("media_apply_refine_strokes"),
                                        ) {
                                            Text("Apply Refine", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    SmartBgMode.EDGE_TAP -> {
                                        Text(
                                            "Tap any background or overlapping object to remove cleanly up to its edge.",
                                            fontSize = 10.5.sp,
                                            color = TextSecondary,
                                        )
                                        MediaEditChip("Spill Fix", bgDecontaminate, emerald) { bgDecontaminate = !bgDecontaminate }
                                    }
                                    SmartBgMode.COLOR_KEY -> {
                                        bgSampleColor?.let { c ->
                                            Box(
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .size(26.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(c))
                                                    .clickable { showBgColorKeyPicker = true }
                                                    .testTag("media_color_key_swatch"),
                                            )
                                        }
                                        MediaEditChip("Pick Color", false, BrandPink) { showBgColorKeyPicker = true }
                                        Button(
                                            enabled = currentBitmap != null && !busy,
                                            onClick = {
                                                val bmp = currentBitmap ?: return@Button
                                                if (bgSourceSnapshot == null) bgSourceSnapshot = bmp
                                                scope.launch {
                                                    busy = true
                                                    val res = withContext(Dispatchers.Default) {
                                                        MediaEditEngine.removeBackground(
                                                            src = bmp,
                                                            mode = BgRemovalMode.COLOR_KEY,
                                                            toleranceFraction = bgTolerance,
                                                            featherFraction = bgFeather,
                                                            seedColorArgb = bgSampleColor,
                                                            seedXNorm = bgSamplePoint?.x ?: 0f,
                                                            seedYNorm = bgSamplePoint?.y ?: 0f,
                                                        )
                                                    }
                                                    pushBitmap(res, "Color key applied")
                                                    busy = false
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = emerald, contentColor = Color(0xFF0A1612)),
                                            modifier = Modifier.testTag("media_apply_bg_remove"),
                                        ) {
                                            Text("Remove Color", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            // Precision sliders row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (smartBgMode == SmartBgMode.KEEP_CUT_BRUSH) {
                                    MediaCompactSlider("Brush", "${(refineBrushRadius * 1000).roundToInt()}", refineBrushRadius, 0.012f..0.09f, if (refineIsKeep) emerald else BrandPink) { refineBrushRadius = it }
                                } else {
                                    MediaCompactSlider("Sens", "${(bgTolerance * 100).roundToInt()}%", bgTolerance, 0.08f..0.82f, emerald) { bgTolerance = it }
                                }
                                MediaCompactSlider("Edge", "${(bgEdgeSmooth * 100).roundToInt()}%", bgEdgeSmooth, 0f..1f, OnionPrevBlue) { bgEdgeSmooth = it }
                                MediaCompactSlider("Feather", "${(bgFeather * 100).roundToInt()}%", bgFeather, 0f..0.7f, BrandPink) { bgFeather = it }
                            }
                            if (showBgColorKeyPicker) {
                                ColorPickerDialog(
                                    initialColorArgb = ((bgSampleColor ?: 0xFFFFFFFF.toInt()).toLong() and 0x00FFFFFFL) or 0xFF000000L,
                                    savedPalette = emptyList(),
                                    onDismiss = { showBgColorKeyPicker = false },
                                    onColorSelected = { argb ->
                                        bgSampleColor = argb.toInt()
                                        showBgColorKeyPicker = false
                                    },
                                    onSaveToPalette = {},
                                    onRemoveFromPalette = {},
                                )
                            }
                        }
                    }

                    // Edit Tool Tabs
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(StudioSurfaceHigh)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        MediaEditTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = if (selected) BrandPink.copy(alpha = 0.22f) else Color.Transparent,
                                border = if (selected) BorderStroke(1.dp, BrandPink) else null,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clickable {
                                        if (activeTab == MediaEditTab.TRANSFORM && tab != MediaEditTab.TRANSFORM && hasPendingTransform) {
                                            bakeTransformIfNeeded { activeTab = tab }
                                        } else {
                                            activeTab = tab
                                        }
                                    }
                                    .testTag("media_tab_${tab.name.lowercase()}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        tab.icon,
                                        contentDescription = tab.label,
                                        tint = if (selected) BrandPink else TextSecondary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = tab.label,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) TextPrimary else TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    // Destination Action Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            enabled = currentBitmap != null && !busy,
                            onClick = { finishWith(MediaImportDestination.MY_ASSETS) },
                            border = BorderStroke(1.dp, OnionPrevBlue.copy(alpha = 0.8f)),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("media_save_assets_btn"),
                        ) {
                            Icon(Icons.Rounded.Inventory2, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("To Assets", color = OnionPrevBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }

                        if (initialDestination == MediaImportDestination.REFERENCE_WINDOW) {
                            Button(
                                enabled = currentBitmap != null && !busy,
                                onClick = { finishWith(MediaImportDestination.REFERENCE_WINDOW) },
                                colors = ButtonDefaults.buttonColors(containerColor = BrandPink, contentColor = Color.White),
                                modifier = Modifier
                                    .weight(1.2f)
                                    .testTag("media_save_reference_btn"),
                            ) {
                                Text("Use Reference", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        } else {
                            OutlinedButton(
                                enabled = currentBitmap != null && !busy,
                                onClick = { finishWith(MediaImportDestination.BOTH_CANVAS_AND_ASSET) },
                                border = BorderStroke(1.dp, emerald.copy(alpha = 0.8f)),
                                modifier = Modifier
                                    .weight(0.95f)
                                    .testTag("media_save_both_btn"),
                            ) {
                                Text("Both", color = emerald, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            Button(
                                enabled = currentBitmap != null && !busy,
                                onClick = { finishWith(initialDestination) },
                                colors = ButtonDefaults.buttonColors(containerColor = BrandPink, contentColor = Color.White),
                                modifier = Modifier
                                    .weight(1.15f)
                                    .testTag("media_save_canvas_btn"),
                            ) {
                                Icon(Icons.Rounded.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("To Canvas", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaEditChip(
    label: String,
    active: Boolean,
    accent: Color,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (active) accent.copy(alpha = 0.22f) else StudioSurfaceHigh,
        border = BorderStroke(1.dp, if (active) accent else StudioOutlineSubtle),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = label, tint = if (active) accent else TextSecondary, modifier = Modifier.size(15.dp))
            }
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = if (active) TextPrimary else TextSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun MediaCompactSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.width(126.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, fontSize = 10.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
            Text(valueText, fontSize = 10.sp, fontFamily = MonoFontFamily, color = accent, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
