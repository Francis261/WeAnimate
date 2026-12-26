package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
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
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.engine.AssetCategory
import com.example.engine.LibraryAssetItem
import com.example.ui.theme.BrandPink
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

sealed interface AiAssetUiState {
    data object Idle : AiAssetUiState
    data object Loading : AiAssetUiState
    data class Success(val asset: LibraryAssetItem) : AiAssetUiState
    data class Error(val message: String) : AiAssetUiState
}

private val AiAssetInspirationPrompts = listOf(
    "Cute baby dragon" to AssetCategory.ANIMALS,
    "Cozy campfire" to AssetCategory.FX,
    "Cyberpunk hovercar" to AssetCategory.VEHICLES,
    "Haunted house" to AssetCategory.BUILDINGS,
    "Wizard hat" to AssetCategory.OBJECTS,
    "Sakura tree" to AssetCategory.NATURE,
)

@Composable
fun AiAssetGeneratorDialog(
    uiState: AiAssetUiState,
    onGenerate: (String, AssetCategory) -> Unit,
    onAddToCanvas: (LibraryAssetItem) -> Unit,
    onSaveToMyAssets: (LibraryAssetItem) -> Unit,
    onDismiss: () -> Unit,
) {
    var prompt by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(AssetCategory.OBJECTS) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .studioDialogWidth(maxWidth = 580.dp, horizontalPadding = 16.dp)
                .padding(vertical = 16.dp)
                .testTag("ai_asset_dialog"),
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = BrandPink)
                        Text("AI Asset Generator", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("ai_asset_close")) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                // Category chips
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

                // Prompt input
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it.take(160) },
                    label = { Text("Describe your asset", color = TextSecondary) },
                    placeholder = { Text("e.g., Cute smiling toaster, glowing sword, neon city…", color = TextSecondary, fontSize = 13.sp) },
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

                // Result / Status panel
                when (uiState) {
                    is AiAssetUiState.Idle -> {
                        Button(
                            onClick = { onGenerate(prompt, category) },
                            enabled = prompt.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("ai_asset_submit_button"),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Generate Editable Asset", fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                    is AiAssetUiState.Loading -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth().height(160.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = StudioSurfaceHigh,
                            border = BorderStroke(1.dp, BrandPink.copy(alpha = 0.4f)),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                CircularProgressIndicator(color = BrandPink, strokeWidth = 3.dp)
                                Spacer(Modifier.height(10.dp))
                                Text("Sketching your vector asset…", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                Text("Uses Gemini via Firebase AI Logic", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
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
                                    onClick = { onGenerate(prompt, category) },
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
                                            onClick = { onGenerate(prompt, category) },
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
