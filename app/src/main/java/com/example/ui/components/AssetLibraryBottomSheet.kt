package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Chair
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Fastfood
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.StrokeElement
import com.example.data.model.SymbolItem
import com.example.engine.AssetCategory
import com.example.engine.AssetLibraryCatalog
import com.example.engine.CanvasRenderer
import com.example.engine.LibraryAssetItem
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

enum class AssetSheetTab(val label: String) {
    MY_ASSETS("My Assets"),
    LIBRARY("Library"),
}

internal object AssetPreviewCache {
    private const val SIZE = 192
    private val cache = LruCache<String, Bitmap>(160)

    fun renderThumbnail(
        cacheKey: String,
        elements: List<StrokeElement>,
        darkBg: Boolean,
    ): Bitmap {
        cache.get(cacheKey)?.let { return it }
        val bmp = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(if (darkBg) 0xFF14141D.toInt() else 0xFFF7F7FA.toInt())
        val layer = LayerData(name = "Asset", frames = listOf(FrameData(elements = elements)))
        CanvasRenderer.drawLayerFrame(
            canvas = canvas,
            layer = layer,
            frameIndex = 0,
            width = SIZE.toFloat(),
            height = SIZE.toFloat(),
            tintColorArgb = null,
            alphaMultiplier = 1f,
        )
        cache.put(cacheKey, bmp)
        return bmp
    }
}

internal fun AssetCategory.icon(): ImageVector = when (this) {
    AssetCategory.OBJECTS -> Icons.Rounded.Inventory2
    AssetCategory.NATURE -> Icons.Rounded.Park
    AssetCategory.FURNITURE -> Icons.Rounded.Chair
    AssetCategory.TEXTURES -> Icons.Rounded.Grain
    AssetCategory.BACKGROUNDS -> Icons.Rounded.Landscape
    AssetCategory.CHARACTERS -> Icons.Rounded.Face
    AssetCategory.ANIMALS -> Icons.Rounded.Pets
    AssetCategory.FX -> Icons.Rounded.AutoAwesome
    AssetCategory.VEHICLES -> Icons.Rounded.DirectionsCar
    AssetCategory.BUILDINGS -> Icons.Rounded.Apartment
    AssetCategory.FOOD -> Icons.Rounded.Fastfood
    AssetCategory.UI_COMIC -> Icons.Rounded.ChatBubbleOutline
    AssetCategory.WEATHER -> Icons.Rounded.Cloud
    AssetCategory.SHAPES_DECOR -> Icons.Rounded.Star
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetLibraryBottomSheet(
    initialTab: AssetSheetTab,
    myAssets: List<SymbolItem>,
    hasSelection: Boolean,
    onInsertLibraryAsset: (LibraryAssetItem) -> Unit,
    onSaveLibraryAssetToMine: (LibraryAssetItem) -> Unit,
    onSaveSelectionToMyAssets: (String) -> Unit,
    onInsertMyAsset: (SymbolItem) -> Unit,
    onDeleteMyAsset: (String) -> Unit,
    onRenameMyAsset: (String, String) -> Unit = { _, _ -> },
    onSetMyAssetFolder: (String, String) -> Unit = { _, _ -> },
    onDuplicateMyAsset: (SymbolItem) -> Unit = {},
    onExportMyAssetPng: (SymbolItem) -> Unit = {},
    onImportPhotoSticker: () -> Unit = {},
    onOpenAiGenerator: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var selectedCategory by remember { mutableStateOf<AssetCategory?>(null) }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var saveName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<SymbolItem?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var folderTarget by remember { mutableStateOf<SymbolItem?>(null) }
    var folderDraft by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioSurface,
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("asset_library_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Widgets, contentDescription = null, tint = BrandPink)
                    Text(
                        text = if (activeTab == AssetSheetTab.MY_ASSETS) "My Assets" else "Asset Library",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                    )
                    Surface(
                        color = BrandPink.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        val badge = if (activeTab == AssetSheetTab.MY_ASSETS) myAssets.size else AssetLibraryCatalog.allAssets.size
                        Text(
                            text = "$badge",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = BrandPink,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("asset_sheet_close"),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close Assets", tint = TextSecondary)
                }
            }

            Spacer(Modifier.height(6.dp))

            // My Assets | Library tab switcher
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = StudioSurfaceHigh,
                border = BorderStroke(1.dp, StudioOutline),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AssetSheetTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        val count = if (tab == AssetSheetTab.MY_ASSETS) myAssets.size else AssetLibraryCatalog.allAssets.size
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { activeTab = tab }
                                .testTag("asset_tab_${tab.name.lowercase()}"),
                            color = if (selected) BrandPink else Color.Transparent,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (tab == AssetSheetTab.MY_ASSETS) Icons.Rounded.LibraryAdd else Icons.Rounded.Widgets,
                                    contentDescription = null,
                                    tint = if (selected) Color.White else TextSecondary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "${tab.label} ($count)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            if (activeTab == AssetSheetTab.MY_ASSETS) {
                // Save current selection / frame as reusable asset
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = saveName,
                        onValueChange = { saveName = it.take(24) },
                        placeholder = {
                            Text(
                                text = if (hasSelection) "Name selected strokes…" else "Name current frame asset…",
                                color = TextSecondary,
                                fontSize = 13.sp,
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BrandPink,
                            unfocusedBorderColor = StudioOutline,
                            focusedContainerColor = StudioSurfaceHigh,
                            unfocusedContainerColor = StudioSurfaceHigh,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                        ),
                        modifier = Modifier.weight(1f).testTag("my_asset_name_input"),
                    )
                    Button(
                        onClick = {
                            onSaveSelectionToMyAssets(saveName)
                            saveName = ""
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(52.dp).testTag("my_asset_save_btn"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save", fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(8.dp))
                val folders = remember(myAssets) {
                    myAssets.map { it.folder.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = onImportPhotoSticker,
                        border = BorderStroke(1.dp, OnionPrevBlue),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("my_asset_import_photo_btn"),
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import Photo", color = OnionPrevBlue, style = MaterialTheme.typography.labelMedium)
                    }
                    if (folders.isNotEmpty()) {
                        AssetCategoryChip(
                            label = "All",
                            icon = Icons.Rounded.Folder,
                            count = myAssets.size,
                            selected = selectedFolder == null,
                            onClick = { selectedFolder = null },
                            testTag = "my_asset_folder_all",
                        )
                        folders.forEach { folder ->
                            val cnt = myAssets.count { it.folder.trim() == folder }
                            AssetCategoryChip(
                                label = folder,
                                icon = Icons.Rounded.Folder,
                                count = cnt,
                                selected = selectedFolder == folder,
                                onClick = { selectedFolder = if (selectedFolder == folder) null else folder },
                                testTag = "my_asset_folder_${folder.lowercase().replace(" ", "_")}",
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            } else {
                // Search bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search props, nature, characters, FX…", color = TextSecondary, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = TextSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandPink,
                        unfocusedBorderColor = StudioOutline,
                        focusedContainerColor = StudioSurfaceHigh,
                        unfocusedContainerColor = StudioSurfaceHigh,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("asset_search_input"),
                )
                Spacer(Modifier.height(8.dp))

                // Category filter chips
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AssetCategoryChip(
                        label = "All",
                        icon = Icons.Rounded.AutoAwesome,
                        count = AssetLibraryCatalog.allAssets.size,
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        testTag = "asset_cat_all",
                    )
                    AssetCategory.entries.forEach { cat ->
                        val count = remember(cat) { AssetLibraryCatalog.assetsInCategory(cat).size }
                        AssetCategoryChip(
                            label = cat.label,
                            icon = cat.icon(),
                            count = count,
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                            testTag = "asset_cat_${cat.name.lowercase()}",
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            // Content Grid
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val columns = if (maxWidth >= 520.dp) 3 else 2

                if (activeTab == AssetSheetTab.MY_ASSETS) {
                    val visibleAssets = remember(myAssets, selectedFolder) {
                        if (selectedFolder == null) myAssets
                        else myAssets.filter { it.folder.trim() == selectedFolder }
                    }
                    if (visibleAssets.isEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = StudioSurfaceHigh,
                            border = BorderStroke(1.dp, StudioOutline),
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.LibraryAdd, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(32.dp))
                                Text("No saved assets yet", style = MaterialTheme.typography.titleSmall, color = TextPrimary, fontWeight = FontWeight.Bold)
                                Text(
                                    "Save your drawings above, import a transparent photo/sticker, bookmark items from the Library, or generate assets with AI.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().testTag("my_assets_list"),
                            contentPadding = PaddingValues(bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(visibleAssets.chunked(columns)) { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    rowItems.forEach { sym ->
                                        MyAssetCard(
                                            symbol = sym,
                                            onInsert = { onInsertMyAsset(sym) },
                                            onRename = {
                                                renameTarget = sym
                                                renameDraft = sym.name
                                            },
                                            onSetFolder = {
                                                folderTarget = sym
                                                folderDraft = sym.folder
                                            },
                                            onDuplicate = { onDuplicateMyAsset(sym) },
                                            onExportPng = { onExportMyAssetPng(sym) },
                                            onDelete = { onDeleteMyAsset(sym.id) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    repeat((columns - rowItems.size).coerceAtLeast(0)) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val query = searchQuery.trim().lowercase()
                    val groups = remember(selectedCategory, query) {
                        val cats = if (selectedCategory != null) listOf(selectedCategory!!) else AssetCategory.entries
                        cats.mapNotNull { cat ->
                            val matches = AssetLibraryCatalog.assetsInCategory(cat).filter { item ->
                                query.isEmpty() ||
                                    item.name.lowercase().contains(query) ||
                                    item.tags.lowercase().contains(query) ||
                                    cat.label.lowercase().contains(query)
                            }
                            if (matches.isEmpty()) null else cat to matches
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().testTag("asset_library_list"),
                        contentPadding = PaddingValues(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (groups.isEmpty()) {
                            item {
                                Text(
                                    text = "No assets match \"$searchQuery\". Try AI Generate below!",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(vertical = 24.dp),
                                )
                            }
                        } else {
                            groups.forEach { (cat, assets) ->
                                item(key = "header_${cat.name}") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(cat.icon(), contentDescription = null, tint = BrandPink, modifier = Modifier.size(16.dp))
                                        Text(cat.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = TextPrimary)
                                        Text("(${assets.size})", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = TextSecondary)
                                    }
                                }
                                items(
                                    items = assets.chunked(columns),
                                    key = { chunk -> "${cat.name}_${chunk.first().id}" },
                                ) { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        rowItems.forEach { item ->
                                            LibraryAssetCard(
                                                item = item,
                                                onInsert = { onInsertLibraryAsset(item) },
                                                onSaveToMine = { onSaveLibraryAssetToMine(item) },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        repeat((columns - rowItems.size).coerceAtLeast(0)) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Sticky footer CTA to generate assets with AI
            Surface(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                shape = RoundedCornerShape(16.dp),
                color = StudioSurfaceHigh,
                border = BorderStroke(1.dp, BrandPink.copy(alpha = 0.45f)),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Need something custom?",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                        )
                        Text(
                            text = "Generate editable props, characters & backgrounds with AI",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Button(
                        onClick = onOpenAiGenerator,
                        colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("asset_ai_generate_button"),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("AI Generate", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = StudioSurfaceHigh,
            title = { Text("Rename Asset", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it.take(28) },
                    singleLine = true,
                    label = { Text("Name") },
                    modifier = Modifier.fillMaxWidth().testTag("rename_my_asset_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameMyAsset(target.id, renameDraft)
                        renameTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                    modifier = Modifier.testTag("rename_my_asset_confirm"),
                ) {
                    Text("Save", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            },
        )
    }

    folderTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { folderTarget = null },
            containerColor = StudioSurfaceHigh,
            title = { Text("Set Asset Folder", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = folderDraft,
                    onValueChange = { folderDraft = it.take(24) },
                    singleLine = true,
                    label = { Text("Folder (blank to remove)") },
                    placeholder = { Text("e.g. Characters, Props, FX") },
                    modifier = Modifier.fillMaxWidth().testTag("folder_my_asset_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSetMyAssetFolder(target.id, folderDraft)
                        folderTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                    modifier = Modifier.testTag("folder_my_asset_confirm"),
                ) {
                    Text("Save", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { folderTarget = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun AssetCategoryChip(
    label: String,
    icon: ImageVector,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        color = if (selected) BrandPink.copy(alpha = 0.22f) else StudioSurfaceHigh,
        border = BorderStroke(1.dp, if (selected) BrandPink else StudioOutline),
        shape = RoundedCornerShape(999.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(icon, contentDescription = null, tint = if (selected) BrandPink else TextSecondary, modifier = Modifier.size(14.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) BrandPink else TextPrimary,
                maxLines = 1,
            )
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                fontFamily = MonoFontFamily,
                color = if (selected) BrandPink else TextSecondary,
            )
        }
    }
}

@Composable
private fun LibraryAssetCard(
    item: LibraryAssetItem,
    onInsert: () -> Unit,
    onSaveToMine: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bmp = remember(item.id) {
        AssetPreviewCache.renderThumbnail(item.id, item.elements, item.prefersDarkPreview)
    }
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onInsert)
            .testTag("library_asset_${item.id}"),
        shape = RoundedCornerShape(14.dp),
        color = StudioSurfaceHigh,
        border = BorderStroke(1.dp, StudioOutline),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.15f)
                    .clip(RoundedCornerShape(topStart = 13.dp, topEnd = 13.dp)),
            ) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "${item.name} preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = item.category.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onSaveToMine,
                    modifier = Modifier.testTag("save_asset_${item.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkAdd,
                        contentDescription = "Save ${item.name} to My Assets",
                        tint = OnionPrevBlue,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MyAssetCard(
    symbol: SymbolItem,
    onInsert: () -> Unit,
    onRename: () -> Unit,
    onSetFolder: () -> Unit,
    onDuplicate: () -> Unit,
    onExportPng: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val bmp = remember(symbol.id) {
        AssetPreviewCache.renderThumbnail("my_${symbol.id}", symbol.elements, darkBg = false)
    }
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onInsert)
            .testTag("my_asset_card_${symbol.id}"),
        shape = RoundedCornerShape(14.dp),
        color = StudioSurfaceHigh,
        border = BorderStroke(1.dp, StudioOutline),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.15f)
                    .clip(RoundedCornerShape(topStart = 13.dp, topEnd = 13.dp))
                    .background(Color.White),
            ) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "${symbol.name} preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (symbol.folder.isNotBlank()) {
                    Surface(
                        color = StudioSurface.copy(alpha = 0.86f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                    ) {
                        Text(
                            text = symbol.folder,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = BrandPink,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = symbol.name,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("my_asset_menu_${symbol.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "More actions for ${symbol.name}",
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = StudioSurfaceHigh,
                    ) {
                        DropdownMenuItem(
                            text = { Text("Rename", color = TextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = TextSecondary) },
                            onClick = { menuExpanded = false; onRename() },
                        )
                        DropdownMenuItem(
                            text = { Text("Set Folder", color = TextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.Folder, null, tint = TextSecondary) },
                            onClick = { menuExpanded = false; onSetFolder() },
                        )
                        DropdownMenuItem(
                            text = { Text("Duplicate", color = TextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, tint = TextSecondary) },
                            onClick = { menuExpanded = false; onDuplicate() },
                        )
                        DropdownMenuItem(
                            text = { Text("Export PNG", color = TextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.Share, null, tint = OnionPrevBlue) },
                            onClick = { menuExpanded = false; onExportPng() },
                        )
                        DropdownMenuItem(
                            text = { Text("Delete", color = BrandPink) },
                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = BrandPink) },
                            onClick = { menuExpanded = false; onDelete() },
                        )
                    }
                }
            }
        }
    }
}
