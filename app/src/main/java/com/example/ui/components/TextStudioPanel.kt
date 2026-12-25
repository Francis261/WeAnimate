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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.TextAnimationKind
import com.example.data.model.TextEffectKind
import com.example.data.model.TextFontFamily
import com.example.data.model.TextStylePreset
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

enum class TextSubTab(val label: String) {
    FONTS("Fonts"),
    STYLES("Styles"),
    EFFECTS("Effects"),
    MOTION("FX & Motion"),
}

private val TEXT_SWATCH_COLORS = listOf(
    0xFFFFFFFFL,
    0xFF16161DL,
    0xFFFF1F71L,
    0xFF00D4FFL,
    0xFFFFD166L,
    0xFF06D6A0L,
    0xFF8B5CF6L,
    0xFFFF6B35L,
)

/**
 * Contextual Text Studio inspector rendered inside InspectorPanel and Fullscreen Tools Sheet.
 * Mirrors & edits the currently selected text element live, or sets defaults for new text.
 */
@Composable
fun TextInspectorContent(
    selectedText: String?,
    activeSubTab: TextSubTab,
    font: TextFontFamily,
    style: TextStylePreset,
    effect: TextEffectKind,
    colorArgb: Long,
    effectColorArgb: Long,
    sizeNorm: Float,
    opacity: Float,
    letterSpacing: Float,
    rotationDeg: Float,
    onSelectSubTab: (TextSubTab) -> Unit,
    onSelectFont: (TextFontFamily) -> Unit,
    onSelectStyle: (TextStylePreset) -> Unit,
    onSelectEffect: (TextEffectKind) -> Unit,
    onSelectColor: (Long) -> Unit,
    onSelectEffectColor: (Long) -> Unit,
    onSizeChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onSpacingChange: (Float) -> Unit,
    onRotationChange: (Float) -> Unit,
    onOpenAddText: () -> Unit,
    onOpenColorPicker: () -> Unit,
    onOpenAnimation: () -> Unit,
    onOpenTextToAudio: () -> Unit,
    onOpenAiTextFx: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Quick action row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextActionPill(Icons.Rounded.Add, if (selectedText == null) "Add Text" else "New Text", BrandPink, onOpenAddText, "text_insp_add")
            TextActionPill(Icons.Rounded.Animation, "Animate", Color(0xFF00D4FF), onOpenAnimation, "text_insp_animate")
            TextActionPill(Icons.Rounded.RecordVoiceOver, "Text→Audio", Color(0xFF06D6A0), onOpenTextToAudio, "text_insp_tts")
            TextActionPill(Icons.Rounded.AutoAwesome, "AI Text FX", BrandPink, onOpenAiTextFx, "text_insp_ai_fx")
        }

        if (selectedText != null) {
            Text(
                text = "Editing: \"${selectedText.replace('\n', ' ').take(28)}\"",
                style = MaterialTheme.typography.labelSmall,
                color = BrandPink,
                maxLines = 1,
            )
        } else {
            Text(
                text = "Default style for new text (tap Select to edit existing text)",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
            )
        }

        // Sub-tab selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TextSubTab.entries.forEach { tab ->
                FilterChip(
                    selected = activeSubTab == tab,
                    onClick = { onSelectSubTab(tab) },
                    label = { Text(tab.label, fontSize = 11.sp) },
                    leadingIcon = {
                        val icon = when (tab) {
                            TextSubTab.FONTS -> Icons.Rounded.FontDownload
                            TextSubTab.STYLES -> Icons.Rounded.FormatBold
                            TextSubTab.EFFECTS -> Icons.Rounded.AutoFixHigh
                            TextSubTab.MOTION -> Icons.Rounded.Tune
                        }
                        Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = BrandPink.copy(alpha = 0.22f),
                        selectedLabelColor = BrandPink,
                        selectedLeadingIconColor = BrandPink,
                    ),
                )
            }
        }

        when (activeSubTab) {
            TextSubTab.FONTS -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TextFontFamily.entries.forEach { preset ->
                        val selected = font == preset
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) BrandPink else StudioSurfaceHigh,
                            border = BorderStroke(1.dp, if (selected) BrandPink else StudioOutlineSubtle),
                            modifier = Modifier
                                .heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectFont(preset) }
                                .testTag("text_font_${preset.name.lowercase()}"),
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = preset.label,
                                    fontFamily = when (preset) {
                                        TextFontFamily.SANS, TextFontFamily.ROUNDED, TextFontFamily.CONDENSED -> FontFamily.SansSerif
                                        TextFontFamily.SERIF -> FontFamily.Serif
                                        TextFontFamily.MONO -> FontFamily.Monospace
                                        TextFontFamily.CURSIVE -> FontFamily.Cursive
                                    },
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else TextPrimary,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }
                TextSliderRow("Size", "${(sizeNorm * 1000).roundToInt()}pt", sizeNorm, 0.03f..0.24f, onSizeChange)
            }

            TextSubTab.STYLES -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TextStylePreset.entries.forEach { preset ->
                        val selected = style == preset
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectStyle(preset) },
                            label = {
                                Text(
                                    preset.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (preset == TextStylePreset.BOLD || preset == TextStylePreset.BOLD_ITALIC) FontWeight.Bold else FontWeight.Normal,
                                    fontStyle = if (preset == TextStylePreset.ITALIC || preset == TextStylePreset.BOLD_ITALIC) FontStyle.Italic else FontStyle.Normal,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BrandPink.copy(alpha = 0.22f),
                                selectedLabelColor = BrandPink,
                            ),
                            modifier = Modifier.testTag("text_style_${preset.name.lowercase()}"),
                        )
                    }
                }
                // Text color swatch strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = StudioSurfaceHigh,
                        border = BorderStroke(1.dp, StudioOutline),
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable { onOpenColorPicker() },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Palette, contentDescription = "Pick Text Color", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                    TEXT_SWATCH_COLORS.forEach { hex ->
                        val active = (hex and 0xFFFFFFL) == (colorArgb and 0xFFFFFFL)
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(if (active) 2.dp else 1.dp, if (active) BrandPink else StudioOutline, CircleShape)
                                .clickable { onSelectColor(hex) },
                        )
                    }
                }
            }

            TextSubTab.EFFECTS -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TextEffectKind.entries.forEach { fx ->
                        val selected = effect == fx
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectEffect(fx) },
                            label = { Text(fx.label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BrandPink.copy(alpha = 0.22f),
                                selectedLabelColor = BrandPink,
                            ),
                            modifier = Modifier.testTag("text_fx_${fx.name.lowercase()}"),
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("FX Color", fontSize = 11.sp, color = TextSecondary)
                    TEXT_SWATCH_COLORS.forEach { hex ->
                        val active = (hex and 0xFFFFFFL) == (effectColorArgb and 0xFFFFFFL)
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(if (active) 2.dp else 1.dp, if (active) BrandPink else StudioOutline, CircleShape)
                                .clickable { onSelectEffectColor(hex) },
                        )
                    }
                }
                TextSliderRow("Opacity", "${(opacity * 100).roundToInt()}%", opacity, 0.1f..1f, onOpacityChange)
            }

            TextSubTab.MOTION -> {
                TextSliderRow("Spacing", String.format("%.2f", letterSpacing), letterSpacing, -0.04f..0.28f, onSpacingChange)
                TextSliderRow("Rotate", "${rotationDeg.roundToInt()}°", rotationDeg, -45f..45f, onRotationChange)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onOpenAnimation,
                        border = BorderStroke(1.dp, Color(0xFF00D4FF)),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Animation, contentDescription = null, tint = Color(0xFF00D4FF), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Text Animation", color = TextPrimary, fontSize = 11.sp, maxLines = 1)
                    }
                    Button(
                        onClick = onOpenAiTextFx,
                        colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("AI Text FX", color = Color.White, fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun TextActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
        modifier = Modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(15.dp))
            Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary, maxLines = 1)
        }
    }
}

@Composable
private fun TextSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, fontSize = 11.sp, color = TextSecondary, modifier = Modifier.width(52.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = BrandPink,
                activeTrackColor = BrandPink,
                inactiveTrackColor = StudioSurfaceHigh,
            ),
            modifier = Modifier.weight(1f),
        )
        Text(valueText, fontSize = 11.sp, fontFamily = MonoFontFamily, color = TextPrimary, modifier = Modifier.width(42.dp))
    }
}

@Composable
fun TextAnimationDialog(
    selectedTextPreview: String?,
    onDismiss: () -> Unit,
    onApply: (animation: TextAnimationKind, durationFrames: Int, customText: String) -> Unit,
) {
    var selectedAnim by remember { mutableStateOf(TextAnimationKind.TYPEWRITER) }
    var durationFrames by remember { mutableIntStateOf(8) }
    var textInput by remember { mutableStateOf(selectedTextPreview ?: "POW!") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioSurface,
        title = { Text("Text Animation", color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    label = { Text("Animated Text") },
                    singleLine = false,
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandPink,
                        unfocusedBorderColor = StudioOutline,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("text_anim_input"),
                )
                Text("Preset", fontSize = 11.sp, color = TextSecondary)
                TextAnimationKind.entries.filter { it != TextAnimationKind.NONE }.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        pair.forEach { anim ->
                            val selected = selectedAnim == anim
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) BrandPink.copy(alpha = 0.22f) else StudioSurfaceHigh,
                                border = BorderStroke(1.dp, if (selected) BrandPink else StudioOutlineSubtle),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { selectedAnim = anim }
                                    .testTag("text_anim_${anim.name.lowercase()}"),
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(anim.label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (selected) BrandPink else TextPrimary)
                                    Text(anim.summary, fontSize = 10.sp, color = TextSecondary, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                TextSliderRow(
                    label = "Frames",
                    valueText = "${durationFrames}f",
                    value = durationFrames.toFloat(),
                    range = 3f..24f,
                    onValueChange = { durationFrames = it.roundToInt().coerceIn(3, 24) },
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(selectedAnim, durationFrames, textInput.trim().ifEmpty { "POW!" }) },
                colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                modifier = Modifier.testTag("text_anim_apply_btn"),
            ) {
                Text("Animate", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        },
    )
}

@Composable
fun TextToAudioDialog(
    initialText: String?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onGenerate: (text: String, pitch: Float, speed: Float, anchorAsSfx: Boolean) -> Unit,
) {
    var script by remember { mutableStateOf(initialText ?: "") }
    var pitch by remember { mutableFloatStateOf(1f) }
    var speed by remember { mutableFloatStateOf(1f) }
    var anchorAsSfx by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        containerColor = StudioSurface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = Color(0xFF06D6A0))
                Text("Text to Audio", color = TextPrimary, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = script,
                    onValueChange = { script = it },
                    placeholder = { Text("Type dialogue or narration…") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF06D6A0),
                        unfocusedBorderColor = StudioOutline,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("tts_script_input"),
                )
                TextSliderRow("Pitch", String.format("%.1f×", pitch), pitch, 0.6f..1.8f) { pitch = it }
                TextSliderRow("Speed", String.format("%.1f×", speed), speed, 0.6f..1.8f) { speed = it }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Anchor as Frame SFX", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
                        Text(
                            if (anchorAsSfx) "Triggers at current frame" else "Replaces main audio track",
                            fontSize = 10.sp,
                            color = TextSecondary,
                        )
                    }
                    Switch(
                        checked = anchorAsSfx,
                        onCheckedChange = { anchorAsSfx = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF06D6A0)),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onGenerate(script.trim(), pitch, speed, anchorAsSfx) },
                enabled = script.isNotBlank() && !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF06D6A0)),
                modifier = Modifier.testTag("tts_generate_btn"),
            ) {
                if (isBusy) {
                    CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(if (isBusy) "Generating…" else "Generate Voice", color = Color(0xFF0B0C11), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) { Text("Cancel", color = TextSecondary) }
        },
    )
}

@Composable
fun AiTextFxDialog(
    initialText: String?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onGenerate: (prompt: String, text: String?) -> Unit,
) {
    var prompt by remember { mutableStateOf("") }
    var textOverride by remember { mutableStateOf(initialText ?: "") }
    val ideas = listOf(
        "Neon Cyberpunk Title",
        "Comic Book POW!",
        "Spooky Horror Glow",
        "Metallic Chrome Logo",
        "Cute Pastel Bounce",
    )

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        containerColor = StudioSurface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = BrandPink)
                Text("AI Text FX", color = TextPrimary, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = textOverride,
                    onValueChange = { textOverride = it },
                    label = { Text("Text (optional)") },
                    placeholder = { Text("Leave blank to let AI suggest") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandPink,
                        unfocusedBorderColor = StudioOutline,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("ai_text_fx_text_input"),
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("Style / FX Vibe") },
                    placeholder = { Text("e.g. Glowing retro arcade headline") },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandPink,
                        unfocusedBorderColor = StudioOutline,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("ai_text_fx_prompt_input"),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ideas.forEach { idea ->
                        FilterChip(
                            selected = prompt == idea,
                            onClick = { prompt = idea },
                            label = { Text(idea, fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BrandPink.copy(alpha = 0.22f),
                                selectedLabelColor = BrandPink,
                            ),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onGenerate(prompt.trim(), textOverride.trim().takeIf { it.isNotEmpty() }) },
                enabled = prompt.isNotBlank() && !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                modifier = Modifier.testTag("ai_text_fx_generate_btn"),
            ) {
                if (isBusy) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(if (isBusy) "Styling…" else "Generate FX", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) { Text("Cancel", color = TextSecondary) }
        },
    )
}
