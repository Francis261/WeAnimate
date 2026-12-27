package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.CelShadeMode
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun CelShadeDialog(
    activeLayerName: String,
    onBakeCelPass: (
        mode: CelShadeMode,
        lightAngleDeg: Float,
        offsetNorm: Float,
        shadowColorArgb: Long,
        rimColorArgb: Long,
        opacity: Float,
    ) -> Unit,
    savedPalette: List<Long> = emptyList(),
    onSaveToPalette: (Long) -> Unit = {},
    onRemoveFromPalette: (Long) -> Unit = {},
    onDismiss: () -> Unit,
) {
    var mode by remember { mutableStateOf(CelShadeMode.DUAL_TONE) }
    var lightAngle by remember { mutableFloatStateOf(-45f) }
    var offsetNorm by remember { mutableFloatStateOf(0.018f) }
    var opacity by remember { mutableFloatStateOf(0.45f) }
    var shadowColor by remember { mutableLongStateOf(0xFF282048L) }
    var rimColor by remember { mutableLongStateOf(0xFFFFF5B8L) }
    var pickingShadow by remember { mutableStateOf<Boolean?>(null) }

    val shadowSwatches = listOf(0xFF282048L, 0xFF1F2A44L, 0xFF4A1D2EL, 0xFF1B1B22L)
    val rimSwatches = listOf(0xFFFFF5B8L, 0xFF9EEFFF, 0xFFFF9EC8L, 0xFFFFFFFFL)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .studioDialogWidth(maxWidth = 520.dp, horizontalPadding = 16.dp)
                .testTag("cel_shade_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.WbSunny, contentDescription = null, tint = Color(0xFFFFD166), modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Auto Cel-Shade & Rim Light", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text("Source layer: $activeLayerName (clipped pass)", color = TextSecondary, fontSize = 12.sp)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CelShadeMode.entries.forEach { item ->
                        val selected = item == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) BrandPink.copy(alpha = 0.22f) else StudioSurfaceHigh)
                                .clickable { mode = item }
                                .padding(horizontal = 8.dp, vertical = 10.dp)
                                .testTag("cel_mode_${item.name}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = item.label,
                                color = if (selected) BrandPink else TextPrimary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }

                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Light Angle", color = TextSecondary, fontSize = 12.sp)
                        Text("${lightAngle.toInt()}°", color = TextPrimary, fontFamily = MonoFontFamily, fontSize = 12.sp)
                    }
                    Slider(
                        value = lightAngle,
                        onValueChange = { lightAngle = it },
                        valueRange = -180f..180f,
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                    )
                }

                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Shift Distance", color = TextSecondary, fontSize = 12.sp)
                        Text("${(offsetNorm * 1000).toInt()} px", color = TextPrimary, fontFamily = MonoFontFamily, fontSize = 12.sp)
                    }
                    Slider(
                        value = offsetNorm,
                        onValueChange = { offsetNorm = it },
                        valueRange = 0.006f..0.045f,
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                    )
                }

                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Pass Opacity", color = TextSecondary, fontSize = 12.sp)
                        Text("${(opacity * 100).toInt()}%", color = TextPrimary, fontFamily = MonoFontFamily, fontSize = 12.sp)
                    }
                    Slider(
                        value = opacity,
                        onValueChange = { opacity = it },
                        valueRange = 0.15f..0.90f,
                        colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                    )
                }

                if (mode != CelShadeMode.RIM_LIGHT) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Shadow", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.width(56.dp))
                        CustomColorPickerSwatchButton(
                            currentColorArgb = shadowColor,
                            onClick = { pickingShadow = true },
                            testTag = "cel_shadow_custom_picker_btn",
                            contentDescription = "Pick custom shadow color",
                        )
                        shadowSwatches.forEach { argb ->
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .clickable { shadowColor = argb },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (argb == shadowColor) {
                                    Box(Modifier.size(9.dp).clip(CircleShape).background(Color.White))
                                }
                            }
                        }
                    }
                }

                if (mode != CelShadeMode.SHADOW) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Rim", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.width(56.dp))
                        CustomColorPickerSwatchButton(
                            currentColorArgb = rimColor,
                            onClick = { pickingShadow = false },
                            testTag = "cel_rim_custom_picker_btn",
                            contentDescription = "Pick custom rim light color",
                        )
                        rimSwatches.forEach { argb ->
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .clickable { rimColor = argb },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (argb == rimColor) {
                                    Box(Modifier.size(9.dp).clip(CircleShape).background(BrandPink))
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = { onBakeCelPass(mode, lightAngle, offsetNorm, shadowColor, rimColor, opacity) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("cel_bake_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Generate ${mode.label} Pass", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    pickingShadow?.let { isShadow ->
        ColorPickerDialog(
            initialColorArgb = if (isShadow) shadowColor else rimColor,
            savedPalette = savedPalette,
            onDismiss = { pickingShadow = null },
            onColorSelected = { argb ->
                if (isShadow) shadowColor = argb else rimColor = argb
            },
            onSaveToPalette = onSaveToPalette,
            onRemoveFromPalette = onRemoveFromPalette,
        )
    }
}
