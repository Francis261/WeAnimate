package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.BrushStyle
import com.example.data.model.BrushTuning
import com.example.data.model.StrokeElement
import com.example.engine.BrushEngine
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun BrushTuningDialog(
    baseStyle: BrushStyle,
    initialTuning: BrushTuning,
    onApply: (BrushTuning) -> Unit,
    onSaveVariant: (name: String, baseStyle: BrushStyle, tuning: BrushTuning) -> Unit,
    onDismiss: () -> Unit,
) {
    var tuning by remember(baseStyle, initialTuning) { mutableStateOf(initialTuning.clamped()) }
    var presetName by remember(baseStyle) { mutableStateOf("${baseStyle.label} Custom".take(24)) }

    val previewBitmap = remember(baseStyle, tuning) {
        val w = 480
        val h = 132
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val darkBg = BrushEngine.prefersDarkPreview(baseStyle)
        canvas.drawColor(if (darkBg) 0xFF14141D.toInt() else 0xFFF7F7FA.toInt())
        val el = StrokeElement(
            id = "tune_${baseStyle.name}",
            points = BrushEngine.buildPreviewStrokePoints(),
            colorArgb = BrushEngine.defaultPreviewColorArgb(baseStyle),
            strokeWidthNorm = 0.092f,
            opacity = 1f,
            brushStyle = baseStyle,
            brushTuning = tuning,
        )
        val strokePx = (el.strokeWidthNorm * h).coerceAtLeast(3.5f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            isDither = true
            this.style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        BrushEngine.configureStrokePaint(paint, el, strokePx, isOnionTint = false)
        BrushEngine.drawBrushStroke(canvas, el, paint, w.toFloat(), h.toFloat(), strokePx, isOnionTint = false)
        bmp
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
            modifier = Modifier
                .studioDialogWidth(maxWidth = 520.dp, horizontalPadding = 16.dp)
                .testTag("brush_tuning_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, tint = BrandPink)
                        Column {
                            Text(
                                text = "Tune ${baseStyle.label}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                            )
                            Text(
                                text = baseStyle.category.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("brush_tuning_close")) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(StudioSurfaceHigh),
                ) {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = "Live tuned brush preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                    )
                }

                TuningSlider(
                    label = "Spacing",
                    value = tuning.spacing,
                    range = 0.35f..2.5f,
                    valueLabel = String.format("%.2fx", tuning.spacing),
                    testTag = "tune_spacing_slider",
                    onValueChange = { tuning = tuning.copy(spacing = it) },
                )
                TuningSlider(
                    label = "Jitter",
                    value = tuning.jitter,
                    range = 0f..1f,
                    valueLabel = "${(tuning.jitter * 100).toInt()}%",
                    testTag = "tune_jitter_slider",
                    onValueChange = { tuning = tuning.copy(jitter = it) },
                )
                TuningSlider(
                    label = "Taper",
                    value = tuning.taper,
                    range = 0f..1f,
                    valueLabel = "${(tuning.taper * 100).toInt()}%",
                    testTag = "tune_taper_slider",
                    onValueChange = { tuning = tuning.copy(taper = it) },
                )
                TuningSlider(
                    label = "Pressure Response",
                    value = tuning.pressureResponse,
                    range = 0.3f..2.2f,
                    valueLabel = String.format("%.2fx", tuning.pressureResponse),
                    testTag = "tune_pressure_slider",
                    onValueChange = { tuning = tuning.copy(pressureResponse = it) },
                )
                TuningSlider(
                    label = "Flow",
                    value = tuning.flow,
                    range = 0.2f..1f,
                    valueLabel = "${(tuning.flow * 100).toInt()}%",
                    testTag = "tune_flow_slider",
                    onValueChange = { tuning = tuning.copy(flow = it) },
                )

                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it.take(28) },
                    label = { Text("Variant Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandPink,
                        unfocusedBorderColor = StudioOutline,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tune_variant_name_input"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = { tuning = BrushTuning() },
                        modifier = Modifier.testTag("tune_reset_button"),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                onSaveVariant(
                                    presetName.trim().ifBlank { "${baseStyle.label} Custom" },
                                    baseStyle,
                                    tuning.clamped(),
                                )
                                onDismiss()
                            },
                            border = BorderStroke(1.dp, BrandPink),
                            modifier = Modifier.testTag("tune_save_variant_button"),
                        ) {
                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, tint = BrandPink, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save", color = BrandPink)
                        }
                        Button(
                            onClick = {
                                onApply(tuning.clamped())
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BrandPink, contentColor = Color.White),
                            modifier = Modifier.testTag("tune_apply_button"),
                        ) {
                            Text("Apply")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TuningSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    testTag: String,
    onValueChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            Text(valueLabel, style = MaterialTheme.typography.labelMedium, fontFamily = MonoFontFamily, color = BrandPink)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = BrandPink,
                activeTrackColor = BrandPink,
                inactiveTrackColor = StudioOutline,
            ),
            modifier = Modifier.testTag(testTag),
        )
    }
}
