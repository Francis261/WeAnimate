package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.model.BrushTrackerTag
import com.example.ui.theme.BrandPink
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.io.File
import kotlin.math.roundToInt

/**
 * Floating draggable, resizable, collapsible reference image window for character sheets
 * and color scripts. Sits non-blockingly over the studio workspace.
 */
@Composable
fun ReferenceOverlayWindow(
    imagePath: String,
    opacity: Float,
    scale: Float,
    onOpacityChange: (Float) -> Unit,
    onScaleChange: (Float) -> Unit,
    onReplaceImage: () -> Unit,
    onHide: () -> Unit,
    onRemove: () -> Unit,
    assignedTag: BrushTrackerTag? = null,
    onOpenTagPicker: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var offsetX by remember { mutableFloatStateOf(16f) }
    var offsetY by remember { mutableFloatStateOf(130f) }
    var collapsed by remember { mutableStateOf(false) }

    val bmp = remember(imagePath) {
        val file = File(imagePath)
        if (!file.exists()) null else runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(imagePath, opts)
            var sample = 1
            while (opts.outWidth / sample > 640 || opts.outHeight / sample > 640) sample *= 2
            BitmapFactory.decodeFile(imagePath, BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull()
    }

    val panelWidth = (156f * scale).roundToInt().dp

    Surface(
        modifier = modifier
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .width(if (collapsed) 144.dp else panelWidth)
            .alpha(opacity.coerceIn(0.3f, 1f))
            .testTag("reference_overlay_window"),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xE816161D),
        border = BorderStroke(1.dp, StudioOutline),
        shadowElevation = 10.dp,
    ) {
        Column {
            // Draggable header bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioSurface)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            offsetX += dragAmount.x
                            offsetY = (offsetY + dragAmount.y).coerceAtLeast(0f)
                        }
                    }
                    .padding(start = 6.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.DragIndicator, contentDescription = "Drag Reference", tint = TextSecondary, modifier = Modifier.size(16.dp))
                    Text(assignedTag?.name?.take(8) ?: "Ref", style = MaterialTheme.typography.labelSmall, color = assignedTag?.let { Color(it.badgeColorArgb) } ?: TextPrimary, maxLines = 1)
                }
                if (onOpenTagPicker != null) {
                    IconButton(onClick = onOpenTagPicker, modifier = Modifier.testTag("reference_overlay_tag_btn")) {
                        Icon(
                            Icons.Rounded.Label,
                            contentDescription = assignedTag?.let { "Reference tag: ${it.name}" } ?: "Tag reference",
                            tint = assignedTag?.let { Color(it.badgeColorArgb) } ?: TextSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
                IconButton(onClick = { collapsed = !collapsed }) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Collapse Reference", tint = TextSecondary, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = onHide) {
                    Icon(Icons.Rounded.Close, contentDescription = "Hide Reference", tint = TextSecondary, modifier = Modifier.size(16.dp))
                }
            }

            if (!collapsed) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Reference Image",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((118f * scale).roundToInt().dp)
                            .clip(RoundedCornerShape(4.dp)),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(90.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("No image", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                }

                // Compact zoom, replace, and opacity footer
                Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        IconButton(onClick = { onScaleChange(scale - 0.18f) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.ZoomOut, contentDescription = "Shrink Reference", tint = TextSecondary, modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = { onScaleChange(scale + 0.18f) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.ZoomIn, contentDescription = "Enlarge Reference", tint = TextSecondary, modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = onReplaceImage, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Replace Reference", tint = BrandPink, modifier = Modifier.size(15.dp))
                        }
                        IconButton(onClick = onRemove, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove Reference", tint = Color(0xFFFF6B6B), modifier = Modifier.size(15.dp))
                        }
                    }
                    Slider(
                        value = opacity,
                        onValueChange = onOpacityChange,
                        valueRange = 0.25f..1f,
                        modifier = Modifier.fillMaxWidth().height(18.dp),
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                    )
                }
            }
        }
    }
}
