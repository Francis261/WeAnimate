package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.CameraKeyframe
import com.example.data.model.FrameTag
import com.example.data.model.KeyframeEasing
import com.example.data.model.LayerTransform
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private val KeyframeGold = Color(0xFFFFD166)

@Composable
fun KeyframeEditorDialog(
    sceneName: String,
    frameIndex: Int,
    layerName: String,
    currentTag: FrameTag,
    currentLabel: String,
    currentEasing: KeyframeEasing = KeyframeEasing.SMOOTH,
    currentTransform: LayerTransform,
    currentCamera: CameraKeyframe?,
    onSaveKeyframe: (
        offsetX: Float,
        offsetY: Float,
        scaleX: Float,
        scaleY: Float,
        rotationDeg: Float,
        cameraZoom: Float,
        label: String,
        easing: KeyframeEasing,
    ) -> Unit,
    onAutoInterpolate: (KeyframeEasing) -> Unit = {},
    onRemoveKeyframe: () -> Unit,
    onDismiss: () -> Unit,
) {
    var label by remember(frameIndex, currentLabel) { mutableStateOf(currentLabel) }
    var easing by remember(frameIndex, currentEasing) { mutableStateOf(currentEasing) }
    var offsetX by remember(frameIndex, currentTransform) { mutableFloatStateOf(currentTransform.offsetX) }
    var offsetY by remember(frameIndex, currentTransform) { mutableFloatStateOf(currentTransform.offsetY) }
    var rotation by remember(frameIndex, currentTransform) { mutableFloatStateOf(currentTransform.rotationDeg) }
    var scaleX by remember(frameIndex, currentTransform) { mutableFloatStateOf(currentTransform.scaleX) }
    var scaleY by remember(frameIndex, currentTransform) { mutableFloatStateOf(currentTransform.scaleY) }
    var camZoom by remember(frameIndex, currentCamera) { mutableFloatStateOf(currentCamera?.zoom ?: 1f) }

    val isAlreadyKey = currentTag == FrameTag.KEY || currentCamera != null

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .studioDialogWidth(maxWidth = 560.dp, horizontalPadding = 16.dp)
                .testTag("keyframe_editor_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, KeyframeGold.copy(alpha = 0.55f)),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioSurfaceHigh)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(KeyframeGold.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Diamond, contentDescription = null, tint = KeyframeGold, modifier = Modifier.size(20.dp))
                        }
                        Column {
                            Text(
                                text = "Keyframe · F${frameIndex + 1}",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.5.sp,
                            )
                            Text(
                                text = "$sceneName · $layerName",
                                color = TextSecondary,
                                fontFamily = MonoFontFamily,
                                fontSize = 10.5.sp,
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Mark a key pose where position, rotation, scale, or camera zoom changes.",
                        color = TextSecondary,
                        fontSize = 12.sp,
                    )

                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it.take(24) },
                        label = { Text("Pose label (optional)", color = TextSecondary, fontSize = 12.sp) },
                        placeholder = { Text("e.g., Lift leg, Land, Step", color = TextSecondary) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("keyframe_label_input"),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = KeyframeGold,
                            unfocusedBorderColor = StudioOutline,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                        ),
                    )

                    KeySlider("Position X", offsetX, -0.5f..0.5f, "${"%.2f".format(offsetX)}") { offsetX = it }
                    KeySlider("Position Y", offsetY, -0.5f..0.5f, "${"%.2f".format(offsetY)}") { offsetY = it }
                    KeySlider("Rotation", rotation, -180f..180f, "${rotation.toInt()}°") { rotation = it }
                    KeySlider("Scale X (Squash)", scaleX, 0.5f..1.8f, "${"%.2f".format(scaleX)}×") { scaleX = it }
                    KeySlider("Scale Y (Stretch)", scaleY, 0.5f..1.8f, "${"%.2f".format(scaleY)}×") { scaleY = it }
                    KeySlider("Camera Zoom", camZoom, 1f..2.5f, "${"%.2f".format(camZoom)}×") { camZoom = it }

                    KeyframeCurveEditor(
                        easing = easing,
                        onSelectEasing = { easing = it },
                    )

                    OutlinedButton(
                        onClick = {
                            onAutoInterpolate(easing)
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("auto_interpolate_keys_btn"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, BrandPink.copy(alpha = 0.7f)),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = BrandPink, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Auto-Interpolate Between Keys", color = BrandPink, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }

                    Spacer(Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (isAlreadyKey) {
                            OutlinedButton(
                                onClick = {
                                    onRemoveKeyframe()
                                    onDismiss()
                                },
                                modifier = Modifier.height(48.dp),
                                border = BorderStroke(1.dp, StudioError.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear keyframe", tint = StudioError, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Clear", color = StudioError, fontSize = 12.5.sp)
                            }
                        }
                        Button(
                            onClick = {
                                onSaveKeyframe(offsetX, offsetY, scaleX, scaleY, rotation, camZoom, label, easing)
                                onDismiss()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("save_keyframe_btn"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = KeyframeGold),
                        ) {
                            Icon(Icons.Rounded.Diamond, contentDescription = null, tint = Color(0xFF1A1405), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isAlreadyKey) "Update Keyframe" else "Add Keyframe",
                                color = Color(0xFF1A1405),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeySlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    readout: String,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(readout, color = KeyframeGold, fontFamily = MonoFontFamily, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = KeyframeGold,
                activeTrackColor = BrandPink,
                inactiveTrackColor = StudioOutline,
            ),
        )
    }
}
