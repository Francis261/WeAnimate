package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ai.AiArtStylePreset
import com.example.ai.AiImageQuality
import com.example.ai.AiMotionPreset
import com.example.engine.AssetCategory
import com.example.engine.LibraryAssetItem
import com.example.ui.theme.BrandPink
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

enum class AiAssetGeneratorMode(val label: String) {
    STUDIO_ART("Studio Art"),
    ANIMATED_CLIP("Animated Clip"),
    VECTOR("Vector"),
}

sealed interface AiAssetUiState {
    data object Idle : AiAssetUiState
    data class Loading(val label: String = "Generating with Firebase AI…") : AiAssetUiState
    data class Success(val asset: LibraryAssetItem) : AiAssetUiState
    data class RasterSuccess(
        val name: String,
        val filePath: String,
        val category: AssetCategory,
        val styleLabel: String,
        val qualityLabel: String,
        val transparentBg: Boolean,
    ) : AiAssetUiState
    data class AnimatedClipSuccess(
        val name: String,
        val framePaths: List<String>,
        val fps: Int,
        val styleLabel: String,
        val motionLabel: String,
        val qualityLabel: String,
        val transparentBg: Boolean,
    ) : AiAssetUiState
    data class Error(val message: String) : AiAssetUiState
}

private val AiAssetInspirationPrompts = listOf(
    "Brave fox knight" to AssetCategory.CHARACTERS,
    "Cute baby dragon" to AssetCategory.ANIMALS,
    "Cyberpunk hovercar" to AssetCategory.VEHICLES,
    "Glowing potion bottle" to AssetCategory.OBJECTS,
    "Magic flame burst" to AssetCategory.FX,
    "Sakura tree" to AssetCategory.NATURE,
)

@Composable
fun AiAssetGeneratorDialog(
    uiState: AiAssetUiState,
    onGenerate: (String, AssetCategory) -> Unit,
    onGenerateStudio: (
        prompt: String,
        category: AssetCategory,
        mode: AiAssetGeneratorMode,
        quality: AiImageQuality,
        style: AiArtStylePreset,
        motion: AiMotionPreset,
        spriteFrames: Int,
        removeBg: Boolean,
    ) -> Unit = { p, c, _, _, _, _, _, _ -> onGenerate(p, c) },
    onAddToCanvas: (LibraryAssetItem) -> Unit,
    onSaveToMyAssets: (LibraryAssetItem) -> Unit,
    onAddRasterToCanvas: (filePath: String, name: String) -> Unit = { _, _ -> },
    onSaveRasterToMyAssets: (filePath: String, name: String, transparentBg: Boolean) -> Unit = { _, _, _ -> },
    onAddAnimatedClipToTimeline: (framePaths: List<String>, name: String, fps: Int) -> Unit = { _, _, _ -> },
    onSaveAnimatedClipToMyAssets: (framePaths: List<String>, name: String, fps: Int, transparentBg: Boolean) -> Unit = { _, _, _, _ -> },
    onDismiss: () -> Unit,
) {
    var mode by remember { mutableStateOf(AiAssetGeneratorMode.STUDIO_ART) }
    var prompt by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(AssetCategory.CHARACTERS) }
    var quality by remember { mutableStateOf(AiImageQuality.STUDIO_PRO) }
    var style by remember { mutableStateOf(AiArtStylePreset.ANIME_CEL) }
    var motion by remember { mutableStateOf(AiMotionPreset.WALK) }
    var spriteFrames by remember { mutableIntStateOf(6) }
    var removeBg by remember { mutableStateOf(true) }

    val triggerGenerate = {
        onGenerateStudio(prompt, category, mode, quality, style, motion, spriteFrames, removeBg)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .studioDialogWidth(maxWidth = 600.dp, horizontalPadding = 16.dp)
                .heightIn(max = 720.dp)
                .padding(vertical = 12.dp)
                .testTag("ai_asset_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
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
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = BrandPink)
                        Column {
                            Text("AI Asset & Clip Studio", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                            Text("Nano Banana Pro · Cutout PNG · Animated Sprite Clips", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("ai_asset_close")) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                // Primary mode switcher: Studio Art | Animated Clip | Vector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AiAssetGeneratorMode.entries.forEach { m ->
                        val selected = mode == m
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { mode = m }
                                .testTag("ai_mode_${m.name.lowercase()}"),
                            color = if (selected) BrandPink.copy(alpha = 0.22f) else StudioSurfaceHigh,
                            border = BorderStroke(1.dp, if (selected) BrandPink else StudioOutline),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = m.label,
                                    color = if (selected) BrandPink else TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                if (mode != AiAssetGeneratorMode.VECTOR) {
                    // Quality selector: Fast vs Studio Pro
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AiImageQuality.entries.forEach { q ->
                            val selected = quality == q
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { quality = q }
                                    .testTag("ai_quality_${q.name.lowercase()}"),
                                color = if (selected) OnionPrevBlue.copy(alpha = 0.20f) else StudioSurfaceHigh,
                                border = BorderStroke(1.dp, if (selected) OnionPrevBlue else StudioOutline),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(q.label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (selected) OnionPrevBlue else TextPrimary)
                                    Text(q.subtitle, fontSize = 10.sp, color = TextSecondary, maxLines = 1)
                                }
                            }
                        }
                    }

                    // Art style chips
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AiArtStylePreset.entries.forEach { st ->
                            val selected = style == st
                            Surface(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { style = st },
                                color = if (selected) BrandPink.copy(alpha = 0.2f) else StudioSurfaceHigh,
                                border = BorderStroke(1.dp, if (selected) BrandPink else StudioOutline),
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Text(
                                    text = st.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) BrandPink else TextPrimary,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                }

                if (mode == AiAssetGeneratorMode.ANIMATED_CLIP) {
                    // Motion preset chips
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AiMotionPreset.entries.forEach { mp ->
                            val selected = motion == mp
                            Surface(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { motion = mp },
                                color = if (selected) StudioSuccess.copy(alpha = 0.2f) else StudioSurfaceHigh,
                                border = BorderStroke(1.dp, if (selected) StudioSuccess else StudioOutline),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text(
                                    text = mp.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) StudioSuccess else TextPrimary,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }

                    // Frame count picker: 4F | 6F | 8F
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Frames:", color = TextSecondary, fontSize = 12.sp)
                        listOf(4, 6, 8).forEach { count ->
                            val selected = spriteFrames == count
                            Surface(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { spriteFrames = count },
                                color = if (selected) BrandPink.copy(alpha = 0.2f) else StudioSurfaceHigh,
                                border = BorderStroke(1.dp, if (selected) BrandPink else StudioOutline),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text(
                                    text = "${count}F Loop",
                                    color = if (selected) BrandPink else TextPrimary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                } else {
                    // Category chips for Studio Art & Vector
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AssetCategory.entries.forEach { cat ->
                            val selected = category == cat
                            Surface(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { category = cat },
                                color = if (selected) BrandPink.copy(alpha = 0.22f) else StudioSurfaceHigh,
                                border = BorderStroke(1.dp, if (selected) BrandPink else StudioOutline),
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(cat.icon(), contentDescription = null, tint = if (selected) BrandPink else TextSecondary, modifier = Modifier.size(13.dp))
                                    Text(cat.label, style = MaterialTheme.typography.labelSmall, color = if (selected) BrandPink else TextPrimary, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                                }
                            }
                        }
                    }
                }

                // Prompt input
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it.take(220) },
                    label = {
                        Text(
                            when (mode) {
                                AiAssetGeneratorMode.ANIMATED_CLIP -> "Describe character / object & action"
                                AiAssetGeneratorMode.STUDIO_ART -> "Describe your studio cutout asset"
                                AiAssetGeneratorMode.VECTOR -> "Describe your editable vector asset"
                            },
                            color = TextSecondary,
                        )
                    },
                    placeholder = {
                        Text(
                            when (mode) {
                                AiAssetGeneratorMode.ANIMATED_CLIP -> "e.g., Brave fox knight with flowing red scarf…"
                                AiAssetGeneratorMode.STUDIO_ART -> "e.g., Stylized cyberpunk cat drone with glowing visor…"
                                AiAssetGeneratorMode.VECTOR -> "e.g., Cute smiling toaster, glowing sword…"
                            },
                            color = TextSecondary,
                            fontSize = 13.sp,
                        )
                    },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandPink,
                        unfocusedBorderColor = StudioOutline,
                        focusedContainerColor = StudioSurfaceHigh,
                        unfocusedContainerColor = StudioSurfaceHigh,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("ai_asset_prompt_input"),
                )

                // Quick inspiration chips
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AiAssetInspirationPrompts.forEach { (label, cat) ->
                        Surface(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    prompt = label
                                    category = cat
                                },
                            color = StudioSurfaceHigh,
                            border = BorderStroke(1.dp, StudioOutline),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = OnionPrevBlue,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }

                if (mode != AiAssetGeneratorMode.VECTOR) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Remove background (transparent PNG)", color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                            Text("Auto-isolates & centers subject cleanly for animation", color = TextSecondary, fontSize = 10.5.sp)
                        }
                        Switch(
                            checked = removeBg,
                            onCheckedChange = { removeBg = it },
                            modifier = Modifier.testTag("ai_remove_bg_switch"),
                        )
                    }
                }

                // Result / Status panel
                when (uiState) {
                    is AiAssetUiState.Idle -> {
                        Button(
                            onClick = triggerGenerate,
                            enabled = prompt.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("ai_asset_submit_button"),
                        ) {
                            Icon(
                                if (mode == AiAssetGeneratorMode.ANIMATED_CLIP) Icons.Rounded.Movie else Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                when (mode) {
                                    AiAssetGeneratorMode.ANIMATED_CLIP -> "Generate ${spriteFrames}F Animated Clip"
                                    AiAssetGeneratorMode.STUDIO_ART -> "Generate ${quality.label} Asset"
                                    AiAssetGeneratorMode.VECTOR -> "Generate Editable Vector"
                                },
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                        }
                    }
                    is AiAssetUiState.Loading -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth().height(152.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = StudioSurfaceHigh,
                            border = BorderStroke(1.dp, BrandPink.copy(alpha = 0.4f)),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                CircularProgressIndicator(color = BrandPink, strokeWidth = 3.dp)
                                Spacer(Modifier.height(10.dp))
                                Text(uiState.label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                Text("Powered by Firebase AI Logic", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                        }
                    }
                    is AiAssetUiState.Error -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                    Text(uiState.message, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                }
                                Button(
                                    onClick = triggerGenerate,
                                    enabled = prompt.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Try Again", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    is AiAssetUiState.RasterSuccess -> {
                        val bmp = remember(uiState.filePath) {
                            runCatching { BitmapFactory.decodeFile(uiState.filePath) }.getOrNull()
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = StudioSurfaceHigh,
                            border = BorderStroke(1.dp, BrandPink.copy(alpha = 0.5f)),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(116.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (uiState.transparentBg) Color(0xFF222633) else Color.Black),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "${uiState.name} preview",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize().padding(4.dp),
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(uiState.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1)
                                    Text("${uiState.styleLabel} · ${uiState.qualityLabel}${if (uiState.transparentBg) " · Cutout PNG" else ""}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    Button(
                                        onClick = { onAddRasterToCanvas(uiState.filePath, uiState.name) },
                                        colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("ai_asset_add_btn"),
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Add Layer", fontWeight = FontWeight.Bold)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = { onSaveRasterToMyAssets(uiState.filePath, uiState.name, uiState.transparentBg) },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("ai_asset_save_btn"),
                                        ) {
                                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Save", fontSize = 12.sp)
                                        }
                                        OutlinedButton(
                                            onClick = triggerGenerate,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                        ) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = "Regenerate", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    is AiAssetUiState.AnimatedClipSuccess -> {
                        AnimatedClipPreviewCard(
                            name = uiState.name,
                            framePaths = uiState.framePaths,
                            fps = uiState.fps,
                            subtitle = "${uiState.framePaths.size}F · ${uiState.motionLabel} · ${uiState.qualityLabel}",
                            transparentBg = uiState.transparentBg,
                            onAddToTimeline = { onAddAnimatedClipToTimeline(uiState.framePaths, uiState.name, uiState.fps) },
                            onSaveAsset = { onSaveAnimatedClipToMyAssets(uiState.framePaths, uiState.name, uiState.fps, uiState.transparentBg) },
                            onRegenerate = triggerGenerate,
                        )
                    }
                    is AiAssetUiState.Success -> {
                        val bmp = remember(uiState.asset.id) {
                            AssetPreviewCache.renderThumbnail(uiState.asset.id, uiState.asset.elements, uiState.asset.prefersDarkPreview)
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = StudioSurfaceHigh,
                            border = BorderStroke(1.dp, BrandPink.copy(alpha = 0.5f)),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(110.dp)
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(12.dp)),
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "${uiState.asset.name} preview",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(uiState.asset.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextPrimary)
                                    Text("${uiState.asset.elements.size} editable layers · ${uiState.asset.category.label}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    Button(
                                        onClick = { onAddToCanvas(uiState.asset) },
                                        colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("ai_asset_add_btn"),
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Add to Canvas", fontWeight = FontWeight.Bold)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = { onSaveToMyAssets(uiState.asset) },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("ai_asset_save_btn"),
                                        ) {
                                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Save", fontSize = 12.sp)
                                        }
                                        OutlinedButton(
                                            onClick = triggerGenerate,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                        ) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = "Regenerate", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AnimatedClipPreviewCard(
    name: String,
    framePaths: List<String>,
    fps: Int,
    subtitle: String,
    transparentBg: Boolean,
    onAddToTimeline: () -> Unit,
    onSaveAsset: () -> Unit,
    onRegenerate: (() -> Unit)? = null,
) {
    val frames = remember(framePaths) {
        framePaths.mapNotNull { runCatching { BitmapFactory.decodeFile(it) }.getOrNull() }
    }
    var tick by remember(framePaths) { mutableIntStateOf(0) }
    LaunchedEffect(frames.size, fps) {
        if (frames.size > 1) {
            val delayMs = (1000L / fps.coerceIn(4, 24)).coerceAtLeast(50L)
            while (true) {
                delay(delayMs)
                tick = (tick + 1) % frames.size
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = StudioSurfaceHigh,
        border = BorderStroke(1.dp, StudioSuccess.copy(alpha = 0.55f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(116.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (transparentBg) Color(0xFF222633) else Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                val active = frames.getOrNull(tick % frames.size.coerceAtLeast(1))
                if (active != null) {
                    Image(
                        bitmap = active.asImageBitmap(),
                        contentDescription = "$name animated frame preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(4.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.7f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                ) {
                    Text("F${(tick % frames.size.coerceAtLeast(1)) + 1}/${frames.size}", color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Button(
                    onClick = onAddToTimeline,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioSuccess),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("ai_clip_add_timeline_btn"),
                ) {
                    Icon(Icons.Rounded.Movie, contentDescription = null, tint = Color(0xFF0A140F), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Clip", color = Color(0xFF0A140F), fontWeight = FontWeight.Bold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onSaveAsset,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("ai_clip_save_asset_btn"),
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save", fontSize = 12.sp)
                    }
                    if (onRegenerate != null) {
                        OutlinedButton(
                            onClick = onRegenerate,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Regenerate", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}
