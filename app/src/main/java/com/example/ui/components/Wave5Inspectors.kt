package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.LayerEffectConfig
import com.example.data.model.SfxClip
import com.example.ui.theme.BrandPink
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

private val GlowSwatches = listOf(
    0xFFFF1F71L,
    0xFF00D4FFL,
    0xFF06D6A0L,
    0xFFFFD166L,
    0xFFA855F7L,
    0xFFFFFFFFL,
)

private val ShadowSwatches = listOf(
    0x99000000L,
    0xCC000000L,
    0x992D1B4EL,
    0x990F2D46L,
    0x99FF1F71L,
    0x88FFFFFFL,
)

@Composable
fun LayerEffectsInspectorContent(
    layerName: String,
    effects: LayerEffectConfig,
    onUpdateEffects: ((LayerEffectConfig) -> LayerEffectConfig) -> Unit,
    onReset: () -> Unit,
    clipToLayerBelow: Boolean = false,
    canClipBelow: Boolean = false,
    onToggleClipMask: (() -> Unit)? = null,
    parallaxDepth: Float = 1f,
    onUpdateParallax: ((Float) -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Layer FX · $layerName",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (onToggleClipMask != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(end = 6.dp),
                ) {
                    Text(
                        text = "Clip Below",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = if (clipToLayerBelow) BrandPink else TextSecondary,
                    )
                    Switch(
                        checked = clipToLayerBelow,
                        onCheckedChange = { onToggleClipMask() },
                        enabled = canClipBelow,
                        colors = SwitchDefaults.colors(checkedTrackColor = BrandPink),
                        modifier = Modifier.testTag("layer_clip_mask_switch"),
                    )
                }
            }
            TextButton(onClick = onReset, modifier = Modifier.testTag("layer_fx_reset")) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = BrandPink)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Reset", color = BrandPink)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CompactFxSlider(
                label = "Bright ${effects.brightness.roundToInt()}",
                value = effects.brightness,
                range = -80f..80f,
                onChange = { v -> onUpdateEffects { it.copy(brightness = v) } },
                modifier = Modifier.weight(1f),
            )
            CompactFxSlider(
                label = "Contrast ${"%.1f".format(effects.contrast)}x",
                value = effects.contrast,
                range = 0.4f..2.0f,
                onChange = { v -> onUpdateEffects { it.copy(contrast = v) } },
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CompactFxSlider(
                label = "Sat ${"%.1f".format(effects.saturation)}x",
                value = effects.saturation,
                range = 0f..2.0f,
                onChange = { v -> onUpdateEffects { it.copy(saturation = v) } },
                modifier = Modifier.weight(1f),
            )
            CompactFxSlider(
                label = "Hue ${effects.hueShiftDeg.roundToInt()}°",
                value = effects.hueShiftDeg,
                range = -180f..180f,
                onChange = { v -> onUpdateEffects { it.copy(hueShiftDeg = v) } },
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CompactFxSlider(
                label = "Glow ${effects.glowRadius.roundToInt()}",
                value = effects.glowRadius,
                range = 0f..24f,
                onChange = { v -> onUpdateEffects { it.copy(glowRadius = v) } },
                modifier = Modifier.weight(1f),
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlowSwatches.forEach { argb ->
                    val selected = effects.glowColorArgb == argb
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(if (selected) 26.dp else 22.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) Color.White else StudioOutline,
                                shape = CircleShape,
                            )
                            .clickable { onUpdateEffects { it.copy(glowColorArgb = argb) } },
                    )
                }
            }
        }

        // Offset Drop Shadow controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CompactFxSlider(
                label = "Shadow X ${(effects.shadowOffsetX * 100).roundToInt()}",
                value = effects.shadowOffsetX,
                range = -0.06f..0.06f,
                onChange = { v -> onUpdateEffects { it.copy(shadowOffsetX = v) } },
                modifier = Modifier.weight(1f),
            )
            CompactFxSlider(
                label = "Shadow Y ${(effects.shadowOffsetY * 100).roundToInt()}",
                value = effects.shadowOffsetY,
                range = -0.06f..0.06f,
                onChange = { v -> onUpdateEffects { it.copy(shadowOffsetY = v) } },
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CompactFxSlider(
                label = "Sh. Blur ${effects.shadowBlur.roundToInt()}",
                value = effects.shadowBlur,
                range = 0f..22f,
                onChange = { v -> onUpdateEffects { it.copy(shadowBlur = v) } },
                modifier = Modifier.weight(1f),
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ShadowSwatches.forEach { argb ->
                    val selected = effects.shadowColorArgb == argb
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(if (selected) 26.dp else 22.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) Color.White else StudioOutline,
                                shape = CircleShape,
                            )
                            .clickable { onUpdateEffects { it.copy(shadowColorArgb = argb) } },
                    )
                }
            }
        }
        if (onUpdateParallax != null) {
            CompactFxSlider(
                label = "Parallax Depth ${"%.2f".format(parallaxDepth)}x",
                value = parallaxDepth,
                range = 0.2f..1.8f,
                onChange = onUpdateParallax,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CompactFxSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = TextSecondary,
        )
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = BrandPink,
                activeTrackColor = BrandPink,
                inactiveTrackColor = StudioOutline,
            ),
            modifier = Modifier.height(28.dp),
        )
    }
}

@Composable
fun SfxInspectorContent(
    currentFrameIndex: Int,
    sfxClips: List<SfxClip>,
    audioScrubEnabled: Boolean,
    onAddSfx: () -> Unit,
    onToggleScrub: (Boolean) -> Unit,
    onToggleMute: (String) -> Unit,
    onJumpToFrame: (Int) -> Unit,
    onRemoveSfx: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Button(
                onClick = onAddSfx,
                colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("add_sfx_button"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add SFX @ F${currentFrameIndex + 1}")
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Scrub Tick",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
                Switch(
                    checked = audioScrubEnabled,
                    onCheckedChange = onToggleScrub,
                    colors = SwitchDefaults.colors(checkedTrackColor = BrandPink),
                )
            }
        }

        if (sfxClips.isEmpty()) {
            Text(
                text = "No frame-anchored SFX clips yet. Step to a frame and tap Add SFX.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                sfxClips.forEach { clip ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StudioSurfaceHigh,
                        border = BorderStroke(
                            1.dp,
                            if (clip.frameIndex == currentFrameIndex) BrandPink else StudioOutline,
                        ),
                        modifier = Modifier.clickable { onJumpToFrame(clip.frameIndex) },
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 8.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFF00A6FF).copy(alpha = 0.2f),
                            ) {
                                Text(
                                    text = "F${clip.frameIndex + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF00D4FF),
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                )
                            }
                            Text(
                                text = clip.displayName.take(12),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (clip.isMuted) TextSecondary else Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(onClick = { onToggleMute(clip.id) }) {
                                Icon(
                                    imageVector = if (clip.isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                    contentDescription = "Mute SFX",
                                    tint = if (clip.isMuted) TextSecondary else BrandPink,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            IconButton(onClick = { onRemoveSfx(clip.id) }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Remove SFX",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
