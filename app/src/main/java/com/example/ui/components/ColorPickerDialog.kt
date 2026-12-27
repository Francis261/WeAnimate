package com.example.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.EditorUiPrefs
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPickerDialog(
    initialColorArgb: Long,
    savedPalette: List<Long>,
    onDismiss: () -> Unit,
    onColorSelected: (Long) -> Unit,
    onSaveToPalette: (Long) -> Unit,
    onRemoveFromPalette: (Long) -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember(context) { EditorUiPrefs(context) }
    val recentColors = remember { prefs.loadRecentColors() }
    val initHsv = remember(initialColorArgb) {
        FloatArray(3).also { AndroidColor.colorToHSV(initialColorArgb.toInt(), it) }
    }
    var hue by remember { mutableFloatStateOf(initHsv[0]) }
    var sat by remember { mutableFloatStateOf(initHsv[1]) }
    var value by remember { mutableFloatStateOf(initHsv[2]) }

    val selectedInt = AndroidColor.HSVToColor(floatArrayOf(hue, sat, value))
    val selectedArgb = (selectedInt.toLong() and 0x00FFFFFFL) or 0xFF000000L
    val hexLabel = "#%06X".format(selectedInt and 0x00FFFFFF)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.studioDialogSize(maxWidth = 460.dp, maxHeight = 720.dp, horizontalPadding = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(selectedArgb))
                                .border(2.dp, Color.White, CircleShape),
                        )
                        Column {
                            Text("Color Studio", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(hexLabel, style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = BrandPink)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                // 2D Saturation / Value Spectrum Box
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, StudioOutline, RoundedCornerShape(14.dp))
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                sat = (offset.x / size.width).coerceIn(0f, 1f)
                                value = 1f - (offset.y / size.height).coerceIn(0f, 1f)
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                sat = (change.position.x / size.width).coerceIn(0f, 1f)
                                value = 1f - (change.position.y / size.height).coerceIn(0f, 1f)
                            }
                        },
                ) {
                    val pureHue = Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
                    drawRect(brush = Brush.horizontalGradient(listOf(Color.White, pureHue)))
                    drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    val cx = sat * size.width
                    val cy = (1f - value) * size.height
                    drawCircle(Color.Black.copy(alpha = 0.5f), radius = 12.dp.toPx(), center = Offset(cx, cy), style = Stroke(3.dp.toPx()))
                    drawCircle(Color.White, radius = 10.dp.toPx(), center = Offset(cx, cy), style = Stroke(2.5.dp.toPx()))
                }

                // Full 360° Hue Spectrum Slider Bar
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .border(1.dp, StudioOutline, RoundedCornerShape(99.dp))
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                hue = ((offset.x / size.width) * 360f).coerceIn(0f, 359.9f)
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                hue = ((change.position.x / size.width) * 360f).coerceIn(0f, 359.9f)
                            }
                        },
                ) {
                    val rainbow = listOf(
                        Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red,
                    )
                    drawRect(brush = Brush.horizontalGradient(rainbow))
                    val hx = (hue / 360f) * size.width
                    drawCircle(Color.White, radius = size.height * 0.44f, center = Offset(hx, size.height / 2f), style = Stroke(3.dp.toPx()))
                }

                if (recentColors.isNotEmpty()) {
                    Text("Recent Custom", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("color_picker_recent_row"),
                    ) {
                        recentColors.forEach { hex ->
                            val isCur = hex == selectedArgb
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .border(if (isCur) 2.5.dp else 1.dp, if (isCur) BrandPink else StudioOutline, CircleShape)
                                    .padding(if (isCur) 2.dp else 0.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex))
                                    .clickable {
                                        val hsv = FloatArray(3)
                                        AndroidColor.colorToHSV(hex.toInt(), hsv)
                                        hue = hsv[0]
                                        sat = hsv[1]
                                        value = hsv[2]
                                    },
                            )
                        }
                    }
                }

                // Saved Palette Section
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Saved Palette", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Surface(
                        onClick = { onSaveToPalette(selectedArgb) },
                        shape = RoundedCornerShape(8.dp),
                        color = StudioSurfaceHigh,
                        border = BorderStroke(1.dp, StudioOutline),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = BrandPink, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save Color", style = MaterialTheme.typography.labelSmall, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    savedPalette.forEach { hex ->
                        val isCur = hex == selectedArgb
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .border(if (isCur) 2.5.dp else 1.dp, if (isCur) BrandPink else StudioOutline, CircleShape)
                                .padding(if (isCur) 3.dp else 0.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .clickable {
                                    val hsv = FloatArray(3)
                                    AndroidColor.colorToHSV(hex.toInt(), hsv)
                                    hue = hsv[0]
                                    sat = hsv[1]
                                    value = hsv[2]
                                },
                        )
                    }
                }

                Button(
                    onClick = {
                        prefs.recordRecentColor(selectedArgb)
                        onColorSelected(selectedArgb)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                ) {
                    Text("Use $hexLabel", style = MaterialTheme.typography.labelLarge, color = Color.White, fontFamily = MonoFontFamily)
                }
            }
        }
    }
}
