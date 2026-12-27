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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Chair
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.ControlPointDuplicate
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Fastfood
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Visibility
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.border
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.StrokeElement
import com.example.data.model.SymbolItem
import com.example.engine.AssetCategory
import com.example.engine.AssetLibraryCatalog
import com.example.engine.AssetSignature
import com.example.engine.CanvasRenderer
import com.example.engine.LibraryAssetItem
import com.example.engine.MyAssetFilter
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
    FX_LOOKS("FX Looks"),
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

    fun renderImageThumbnail(cacheKey: String, imagePath: String): Bitmap? {
        cache.get(cacheKey)?.let { return it }
        val file = java.io.File(imagePath)
        if (!file.exists()) return null
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(imagePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > SIZE * 2) sample *= 2
        val raw = android.graphics.BitmapFactory.decodeFile(
            imagePath,
            android.graphics.BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return null
        val bmp = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        // Subtle checkerboard for transparent PNGs
        val cell = 16
        val p1 = android.graphics.Paint().apply { color = 0xFFEDEFF4.toInt() }
        val p2 = android.graphics.Paint().apply { color = 0xFFD9DEE8.toInt() }
        var y = 0
        while (y < SIZE) {
            var x = 0
            while (x < SIZE) {
                canvas.drawRect(
                    x.toFloat(),
                    y.toFloat(),
                    (x + cell).toFloat(),
                    (y + cell).toFloat(),
                    if (((x / cell) + (y / cell)) % 2 == 0) p1 else p2,
                )
                x += cell
            }
            y += cell
        }
        val scale = minOf(SIZE.toFloat() / raw.width, SIZE.toFloat() / raw.height)
        val dw = raw.width * scale
        val dh = raw.height * scale
        val dst = android.graphics.RectF((SIZE - dw) * 0.5f, (SIZE - dh) * 0.5f, (SIZE + dw) * 0.5f, (SIZE + dh) * 0.5f)
        canvas.drawBitmap(raw, null, dst, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG))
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
    onInsertMyAssetElement: (StrokeElement, String) -> Unit = { _, _ -> },
    onReorderMyAssetElement: (String, Int, Int) -> Unit = { _, _, _ -> },
    onRemoveMyAssetElement: (String, Int) -> Unit = { _, _ -> },
    onExtractMyAssetElement: (String, Int) -> Unit = { _, _ -> },
    onDeleteMyAsset: (String) -> Unit,
    onRenameMyAsset: (String, String) -> Unit = { _, _ -> },
    onSetMyAssetFolder: (String, String) -> Unit = { _, _ -> },
    onTogglePinMyAsset: (String) -> Unit = {},
    onMergeMyAssets: (Set<String>, String, String) -> Unit = { _, _, _ -> },
    pendingUndoLabel: String? = null,
    onUndoAssetMutation: () -> Unit = {},
    onDismissUndo: () -> Unit = {},
    onDuplicateMyAsset: (SymbolItem) -> Unit = {},
    onExportMyAssetPng: (SymbolItem) -> Unit = {},
    onExportMyAssetPackage: (SymbolItem) -> Unit = {},
    onExportAnimationAsAsset: () -> Unit = {},
    onImportAssetPackage: () -> Unit = {},
    onImportPhotoSticker: () -> Unit = {},
    onOpenAiGenerator: () -> Unit,
    savedFxLooks: List<com.example.data.model.SavedFxPreset> = emptyList(),
    onApplyFxLook: (com.example.data.model.SavedFxPreset) -> Unit = {},
    onDeleteFxLook: (String) -> Unit = {},
    trackerTags: List<com.example.data.model.BrushTrackerTag> = emptyList(),
    onSetMyAssetTag: (String, String?) -> Unit = { _, _ -> },
    onCreateTrackerTag: (String, Long?) -> String? = { _, _ -> null },
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var selectedCategory by remember { mutableStateOf<AssetCategory?>(null) }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var myAssetFilter by remember { mutableStateOf(MyAssetFilter.ALL) }
    var myAssetSearchQuery by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var saveName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<SymbolItem?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var folderTarget by remember { mutableStateOf<SymbolItem?>(null) }
    var folderDraft by remember { mutableStateOf("") }
    var tagTargetAsset by remember { mutableStateOf<SymbolItem?>(null) }
    var inspectTargetId by remember { mutableStateOf<String?>(null) }
    var mergeMode by remember { mutableStateOf(false) }
    var selectedForMerge by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showMergeDialog by remember { mutableStateOf(false) }
    var mergeName by remember { mutableStateOf("") }
    var mergeFolder by remember { mutableStateOf("") }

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
                        text = when (activeTab) {
                            AssetSheetTab.MY_ASSETS -> "My Assets"
                            AssetSheetTab.LIBRARY -> "Asset Library"
                            AssetSheetTab.FX_LOOKS -> "Saved FX Looks"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                    )
                    Surface(
                        color = BrandPink.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        val badge = when (activeTab) {
                            AssetSheetTab.MY_ASSETS -> myAssets.size
                            AssetSheetTab.LIBRARY -> AssetLibraryCatalog.allAssets.size
                            AssetSheetTab.FX_LOOKS -> savedFxLooks.size
                        }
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
                        val count = when (tab) {
                            AssetSheetTab.MY_ASSETS -> myAssets.size
                            AssetSheetTab.LIBRARY -> AssetLibraryCatalog.allAssets.size
                            AssetSheetTab.FX_LOOKS -> savedFxLooks.size
                        }
                        val tabIcon = when (tab) {
                            AssetSheetTab.MY_ASSETS -> Icons.Rounded.LibraryAdd
                            AssetSheetTab.LIBRARY -> Icons.Rounded.Widgets
                            AssetSheetTab.FX_LOOKS -> Icons.Rounded.AutoAwesome
                        }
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
                                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 2.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = tabIcon,
                                    contentDescription = null,
                                    tint = if (selected) Color.White else TextSecondary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "${tab.label} ($count)",
                                    style = MaterialTheme.typography.labelMedium,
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
                // Search bar for My Assets
                OutlinedTextField(
                    value = myAssetSearchQuery,
                    onValueChange = { myAssetSearchQuery = it },
                    placeholder = { Text("Search your saved assets…", color = TextSecondary, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary) },
                    trailingIcon = {
                        if (myAssetSearchQuery.isNotEmpty()) {
                            IconButton(onClick = { myAssetSearchQuery = "" }) {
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
                    modifier = Modifier.fillMaxWidth().testTag("my_asset_search_input"),
                )
                Spacer(Modifier.height(8.dp))
                val folders = remember(myAssets) {
                    myAssets.map { it.folder.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
                }
                val pinnedCount = remember(myAssets) { myAssets.count { it.isPinned } }
                val singleCount = remember(myAssets) { myAssets.count { it.elements.size <= 1 } }
                val stackedCount = remember(myAssets) { myAssets.count { it.elements.size > 1 } }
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
                    OutlinedButton(
                        onClick = onImportAssetPackage,
                        border = BorderStroke(1.dp, Color(0xFF00E5A3)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("my_asset_import_anim_btn"),
                    ) {
                        Icon(Icons.Rounded.LibraryAdd, contentDescription = null, tint = Color(0xFF00E5A3), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import Asset", color = Color(0xFF00E5A3), style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onExportAnimationAsAsset,
                        border = BorderStroke(1.dp, BrandPink),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("my_asset_export_anim_btn"),
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, tint = BrandPink, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export Anim", color = BrandPink, style = MaterialTheme.typography.labelMedium)
                    }
                    if (myAssets.size >= 2) {
                        Surface(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    mergeMode = !mergeMode
                                    if (!mergeMode) selectedForMerge = emptySet()
                                }
                                .testTag("my_asset_merge_toggle"),
                            color = if (mergeMode) Color(0xFFFFD166).copy(alpha = 0.22f) else StudioSurfaceHigh,
                            border = BorderStroke(1.dp, if (mergeMode) Color(0xFFFFD166) else StudioOutline),
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = if (mergeMode) Icons.Rounded.Close else Icons.Rounded.LibraryAdd,
                                    contentDescription = null,
                                    tint = if (mergeMode) Color(0xFFFFD166) else TextSecondary,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = if (mergeMode) "Cancel Merge" else "Merge",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (mergeMode) FontWeight.Bold else FontWeight.Medium,
                                    color = if (mergeMode) Color(0xFFFFD166) else TextPrimary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    MyAssetFilter.entries.forEach { filter ->
                        val cnt = when (filter) {
                            MyAssetFilter.ALL -> myAssets.size
                            MyAssetFilter.PINNED -> pinnedCount
                            MyAssetFilter.SINGLE -> singleCount
                            MyAssetFilter.STACKED -> stackedCount
                        }
                        AssetCategoryChip(
                            label = filter.label,
                            icon = when (filter) {
                                MyAssetFilter.ALL -> Icons.Rounded.Widgets
                                MyAssetFilter.PINNED -> Icons.Rounded.Star
                                MyAssetFilter.SINGLE -> Icons.Rounded.Layers
                                MyAssetFilter.STACKED -> Icons.AutoMirrored.Rounded.MenuBook
                            },
                            count = cnt,
                            selected = myAssetFilter == filter,
                            onClick = { myAssetFilter = filter },
                            testTag = "my_asset_filter_${filter.name.lowercase()}",
                        )
                    }
                    if (folders.isNotEmpty()) {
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
            } else if (activeTab == AssetSheetTab.FX_LOOKS) {
                Text(
                    text = "Reuse saved Adjust, Enhance, Perspective, Dispersion & Reflection looks on any layer or tagged drawing part.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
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
                    val visibleAssets = remember(myAssets, myAssetSearchQuery, selectedFolder, myAssetFilter) {
                        AssetSignature.filterMyAssets(
                            items = myAssets,
                            query = myAssetSearchQuery,
                            folder = selectedFolder,
                            filter = myAssetFilter,
                        )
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
                                        val isMergeSelected = sym.id in selectedForMerge
                                        MyAssetCard(
                                            symbol = sym,
                                            mergeMode = mergeMode,
                                            selectedForMerge = isMergeSelected,
                                            onToggleMergeSelect = {
                                                selectedForMerge = if (isMergeSelected) {
                                                    selectedForMerge - sym.id
                                                } else {
                                                    selectedForMerge + sym.id
                                                }
                                            },
                                            onInsert = { onInsertMyAsset(sym) },
                                            onViewContents = { inspectTargetId = sym.id },
                                            onTogglePin = { onTogglePinMyAsset(sym.id) },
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
                                            onExportPackage = { onExportMyAssetPackage(sym) },
                                            onDelete = { onDeleteMyAsset(sym.id) },
                                            assignedTag = sym.defaultTrackerTagId?.let { tid -> trackerTags.firstOrNull { it.id == tid } },
                                            onSetTag = { tagTargetAsset = sym },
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
                } else if (activeTab == AssetSheetTab.FX_LOOKS) {
                    if (savedFxLooks.isEmpty()) {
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
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color(0xFFFFB800), modifier = Modifier.size(32.dp))
                                Text("No saved FX Looks yet", style = MaterialTheme.typography.titleSmall, color = TextPrimary, fontWeight = FontWeight.Bold)
                                Text(
                                    "Open Effects/FX Studio, dial in your look, and tap \"Save to Assets\" to reuse it across frames and projects.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().testTag("fx_looks_asset_list"),
                            contentPadding = PaddingValues(bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(items = savedFxLooks, key = { it.id }) { look ->
                                FxLookAssetCard(
                                    look = look,
                                    onApply = { onApplyFxLook(look) },
                                    onDelete = { onDeleteFxLook(look.id) },
                                )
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

            // Merge selection action bar when Merge mode is active
            if (activeTab == AssetSheetTab.MY_ASSETS && mergeMode) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF2B2614),
                    border = BorderStroke(1.dp, Color(0xFFFFD166).copy(alpha = 0.7f)),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (selectedForMerge.size < 2) "Select 2+ assets to combine" else "${selectedForMerge.size} assets selected",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFFD166),
                            )
                            Text(
                                text = "Combines them into one stacked book asset",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Button(
                            onClick = {
                                mergeName = ""
                                mergeFolder = selectedFolder.orEmpty()
                                showMergeDialog = true
                            },
                            enabled = selectedForMerge.size >= 2,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD166)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("my_asset_merge_confirm_open"),
                        ) {
                            Text(
                                text = "Merge (${selectedForMerge.size})",
                                color = Color(0xFF1A1405),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            // In-sheet Undo banner for deleted assets or removed stack items
            if (activeTab == AssetSheetTab.MY_ASSETS && pendingUndoLabel != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp).testTag("my_asset_undo_banner"),
                    shape = RoundedCornerShape(12.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, OnionPrevBlue.copy(alpha = 0.7f)),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(16.dp))
                        Text(
                            text = pendingUndoLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = onUndoAssetMutation,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("my_asset_undo_btn"),
                        ) {
                            Text("UNDO", color = OnionPrevBlue, fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = onDismissUndo) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss undo", tint = TextSecondary, modifier = Modifier.size(16.dp))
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

    if (showMergeDialog) {
        AlertDialog(
            onDismissRequest = { showMergeDialog = false },
            containerColor = StudioSurfaceHigh,
            title = { Text("Merge Into Stacked Asset", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Combine ${selectedForMerge.size} selected assets into a single stacked book asset. Your originals remain untouched.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    OutlinedTextField(
                        value = mergeName,
                        onValueChange = { mergeName = it.take(28) },
                        singleLine = true,
                        label = { Text("Stack name") },
                        placeholder = { Text("e.g. Hero Outfit") },
                        modifier = Modifier.fillMaxWidth().testTag("merge_my_asset_name_input"),
                    )
                    OutlinedTextField(
                        value = mergeFolder,
                        onValueChange = { mergeFolder = it.take(24) },
                        singleLine = true,
                        label = { Text("Folder (optional)") },
                        placeholder = { Text("e.g. Characters, Props") },
                        modifier = Modifier.fillMaxWidth().testTag("merge_my_asset_folder_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onMergeMyAssets(selectedForMerge, mergeName, mergeFolder)
                        showMergeDialog = false
                        mergeMode = false
                        selectedForMerge = emptySet()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                    modifier = Modifier.testTag("merge_my_asset_confirm"),
                ) {
                    Text("Merge", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showMergeDialog = false }) { Text("Cancel") }
            },
        )
    }

    val liveInspectTarget = inspectTargetId?.let { id -> myAssets.firstOrNull { it.id == id } }
    if (liveInspectTarget != null) {
        AssetContentsDialog(
            symbol = liveInspectTarget,
            onInsertAll = {
                inspectTargetId = null
                onInsertMyAsset(liveInspectTarget)
            },
            onInsertSingle = { el, label ->
                inspectTargetId = null
                onInsertMyAssetElement(el, label)
            },
            onMoveUp = { idx ->
                onReorderMyAssetElement(liveInspectTarget.id, idx, idx - 1)
            },
            onMoveDown = { idx ->
                onReorderMyAssetElement(liveInspectTarget.id, idx, idx + 1)
            },
            onExtractSingle = { idx ->
                onExtractMyAssetElement(liveInspectTarget.id, idx)
            },
            onRemoveSingle = { idx ->
                onRemoveMyAssetElement(liveInspectTarget.id, idx)
            },
            onDismiss = { inspectTargetId = null },
        )
    }

    val liveTagTarget = tagTargetAsset?.let { target -> myAssets.firstOrNull { it.id == target.id } ?: target }
    if (liveTagTarget != null) {
        QuickTagPickerDialog(
            title = "Auto-Tag Asset: ${liveTagTarget.name}",
            tags = trackerTags,
            currentTagId = liveTagTarget.defaultTrackerTagId,
            onSelectTag = { tid -> onSetMyAssetTag(liveTagTarget.id, tid) },
            onCreateTag = onCreateTrackerTag,
            onDismiss = { tagTargetAsset = null },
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
    mergeMode: Boolean = false,
    selectedForMerge: Boolean = false,
    onToggleMergeSelect: () -> Unit = {},
    onInsert: () -> Unit,
    onViewContents: () -> Unit,
    onTogglePin: () -> Unit = {},
    onRename: () -> Unit,
    onSetFolder: () -> Unit,
    onDuplicate: () -> Unit,
    onExportPng: () -> Unit,
    onExportPackage: () -> Unit = {},
    onDelete: () -> Unit,
    assignedTag: com.example.data.model.BrushTrackerTag? = null,
    onSetTag: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val itemCount = symbol.elements.size
    val isPhoto = !symbol.imagePath.isNullOrBlank()
    val isStack = !isPhoto && itemCount > 1
    val imgPath = symbol.imagePath
    val bmp = remember(symbol.id, itemCount, imgPath) {
        if (!imgPath.isNullOrBlank()) {
            AssetPreviewCache.renderImageThumbnail("my_img_${symbol.id}_$imgPath", imgPath)
                ?: AssetPreviewCache.renderThumbnail("my_${symbol.id}_$itemCount", symbol.elements, darkBg = false)
        } else {
            AssetPreviewCache.renderThumbnail("my_${symbol.id}_$itemCount", symbol.elements, darkBg = false)
        }
    }

    val frontCardContent: @Composable (Modifier) -> Unit = { cardMod ->
        Surface(
            modifier = cardMod
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = { if (mergeMode) onToggleMergeSelect() else onInsert() })
                .testTag("my_asset_card_${symbol.id}"),
            shape = RoundedCornerShape(14.dp),
            color = StudioSurfaceHigh,
            border = BorderStroke(
                width = if (selectedForMerge || isStack || symbol.isPinned) 1.5.dp else 1.dp,
                color = when {
                    selectedForMerge -> Color(0xFFFFD166)
                    symbol.isPinned -> Color(0xFFFFD166).copy(alpha = 0.72f)
                    isStack -> OnionPrevBlue.copy(alpha = 0.72f)
                    else -> StudioOutline
                },
            ),
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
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
                        if (mergeMode) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(6.dp)
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(if (selectedForMerge) Color(0xFFFFD166) else StudioSurface.copy(alpha = 0.85f))
                                    .border(1.5.dp, if (selectedForMerge) Color(0xFFFFD166) else TextSecondary, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selectedForMerge) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected for merge",
                                        tint = Color(0xFF1A1405),
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        } else {
                            // Pin / Star toggle button (top-left overlay with 48.dp touch target)
                            IconButton(
                                onClick = onTogglePin,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .testTag("my_asset_pin_${symbol.id}"),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (symbol.isPinned) Color(0xFF332910).copy(alpha = 0.92f)
                                            else StudioSurface.copy(alpha = 0.72f),
                                        )
                                        .border(
                                            1.dp,
                                            if (symbol.isPinned) Color(0xFFFFD166) else StudioOutline.copy(alpha = 0.6f),
                                            CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (symbol.isPinned) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                        contentDescription = if (symbol.isPinned) "Unpin ${symbol.name}" else "Pin ${symbol.name}",
                                        tint = if (symbol.isPinned) Color(0xFFFFD166) else TextSecondary,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        }
                        if (symbol.folder.isNotBlank()) {
                            Surface(
                                color = StudioSurface.copy(alpha = 0.86f),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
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
                        if (symbol.isAnimated) {
                            Surface(
                                color = StudioSurface.copy(alpha = 0.92f),
                                border = BorderStroke(1.dp, BrandPink.copy(alpha = 0.85f)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .testTag("my_asset_anim_badge_${symbol.id}"),
                            ) {
                                Text(
                                    text = if (symbol.isTransparentBg) "ANIM ${symbol.frames.size}f · NoBG" else "ANIM ${symbol.frames.size}f",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = BrandPink,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                )
                            }
                        } else if (isPhoto) {
                            Surface(
                                color = StudioSurface.copy(alpha = 0.90f),
                                border = BorderStroke(1.dp, Color(0xFF00E5A3).copy(alpha = 0.72f)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp),
                            ) {
                                Text(
                                    text = "PHOTO",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF00E5A3),
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                )
                            }
                        } else if (isStack) {
                            // Stacked-book count badge (top-right)
                            Surface(
                                color = StudioSurface.copy(alpha = 0.90f),
                                border = BorderStroke(1.dp, OnionPrevBlue.copy(alpha = 0.7f)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .testTag("my_asset_stack_badge_${symbol.id}"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                        contentDescription = null,
                                        tint = OnionPrevBlue,
                                        modifier = Modifier.size(11.dp),
                                    )
                                    Text(
                                        text = "$itemCount",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = OnionPrevBlue,
                                    )
                                }
                            }
                            // View-inside icon button (bottom-right overlay with 48.dp touch target)
                            IconButton(
                                onClick = onViewContents,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .testTag("my_asset_view_contents_${symbol.id}"),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(StudioSurface.copy(alpha = 0.90f))
                                        .border(1.dp, OnionPrevBlue, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Visibility,
                                        contentDescription = "View items inside ${symbol.name}",
                                        tint = OnionPrevBlue,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                        if (assignedTag != null) {
                            Surface(
                                color = StudioSurface.copy(alpha = 0.92f),
                                border = BorderStroke(1.dp, Color(assignedTag.badgeColorArgb)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(6.dp)
                                    .testTag("my_asset_tag_badge_${symbol.id}"),
                            ) {
                                Text(
                                    text = assignedTag.name.take(10),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = Color(assignedTag.badgeColorArgb),
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = if (isStack) 12.dp else 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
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
                                if (isStack) {
                                    DropdownMenuItem(
                                        text = { Text("View Contents ($itemCount)", color = OnionPrevBlue) },
                                        leadingIcon = { Icon(Icons.Rounded.Visibility, null, tint = OnionPrevBlue) },
                                        onClick = { menuExpanded = false; onViewContents() },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(if (symbol.isPinned) "Unpin" else "Pin to Top", color = Color(0xFFFFD166)) },
                                    leadingIcon = { Icon(if (symbol.isPinned) Icons.Rounded.StarBorder else Icons.Rounded.Star, null, tint = Color(0xFFFFD166)) },
                                    onClick = { menuExpanded = false; onTogglePin() },
                                )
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
                                    text = {
                                        Text(
                                            if (assignedTag != null) "Tag: ${assignedTag.name}" else "Set Auto-Tag",
                                            color = assignedTag?.let { Color(it.badgeColorArgb) } ?: TextPrimary,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.AutoAwesome,
                                            null,
                                            tint = assignedTag?.let { Color(it.badgeColorArgb) } ?: TextSecondary,
                                        )
                                    },
                                    onClick = { menuExpanded = false; onSetTag() },
                                )
                                DropdownMenuItem(
                                    text = { Text("Duplicate", color = TextPrimary) },
                                    leadingIcon = { Icon(Icons.Rounded.ControlPointDuplicate, null, tint = TextSecondary) },
                                    onClick = { menuExpanded = false; onDuplicate() },
                                )
                                DropdownMenuItem(
                                    text = { Text("Export PNG", color = TextPrimary) },
                                    leadingIcon = { Icon(Icons.Rounded.Share, null, tint = OnionPrevBlue) },
                                    onClick = { menuExpanded = false; onExportPng() },
                                )
                                DropdownMenuItem(
                                    text = { Text("Export Asset (.weasset)", color = Color(0xFF00E5A3)) },
                                    leadingIcon = { Icon(Icons.Rounded.LibraryAdd, null, tint = Color(0xFF00E5A3)) },
                                    onClick = { menuExpanded = false; onExportPackage() },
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
                if (isStack) {
                    // Subtle book-spine accent bar along the left edge
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .padding(end = 0.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .fillMaxHeight()
                                .width(4.dp)
                                .background(OnionPrevBlue.copy(alpha = 0.78f)),
                        )
                    }
                }
            }
        }
    }

    if (isStack) {
        // Stacked-book deck wrapper: 2 offset page layers behind the front cover
        Box(modifier = modifier) {
            if (itemCount >= 3) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF1A1C28),
                    border = BorderStroke(1.dp, StudioOutline.copy(alpha = 0.85f)),
                    modifier = Modifier
                        .matchParentSize()
                        .padding(start = 8.dp, top = 8.dp),
                ) {}
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF232636),
                border = BorderStroke(1.dp, OnionPrevBlue.copy(alpha = 0.42f)),
                modifier = Modifier
                    .matchParentSize()
                    .padding(
                        start = 4.dp,
                        top = 4.dp,
                        end = if (itemCount >= 3) 4.dp else 0.dp,
                        bottom = if (itemCount >= 3) 4.dp else 0.dp,
                    ),
            ) {}
            frontCardContent(
                Modifier
                    .fillMaxWidth()
                    .padding(
                        end = if (itemCount >= 3) 8.dp else 4.dp,
                        bottom = if (itemCount >= 3) 8.dp else 4.dp,
                    ),
            )
        }
    } else {
        frontCardContent(modifier)
    }
}

@Composable
internal fun AssetContentsDialog(
    symbol: SymbolItem,
    onInsertAll: () -> Unit,
    onInsertSingle: (StrokeElement, String) -> Unit,
    onMoveUp: ((Int) -> Unit)? = null,
    onMoveDown: ((Int) -> Unit)? = null,
    onExtractSingle: ((Int) -> Unit)? = null,
    onRemoveSingle: ((Int) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val contentHash = remember(symbol.elements) { AssetSignature.compute(symbol.elements) }
    val compositeBmp = remember(symbol.id, contentHash) {
        AssetPreviewCache.renderThumbnail(
            "my_${symbol.id}_cmp_${contentHash.take(12)}",
            symbol.elements,
            darkBg = false,
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, OnionPrevBlue.copy(alpha = 0.55f)),
            shadowElevation = 16.dp,
            modifier = Modifier
                .studioDialogWidth(maxWidth = 580.dp, horizontalPadding = 16.dp)
                .heightIn(max = 600.dp)
                .testTag("asset_contents_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                        contentDescription = null,
                        tint = OnionPrevBlue,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = symbol.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Stacked Asset · ${symbol.elements.size} items inside",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            color = OnionPrevBlue,
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("asset_contents_close"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close Contents",
                            tint = TextSecondary,
                        )
                    }
                }

                // Combined preview + Insert All CTA
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, StudioOutline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White)
                                .border(1.dp, OnionPrevBlue.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
                        ) {
                            Image(
                                bitmap = compositeBmp.asImageBitmap(),
                                contentDescription = "${symbol.name} combined preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Combined Group",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                            )
                            Text(
                                text = "Tap Insert All to place all ${symbol.elements.size} items grouped, or insert any single piece below.",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 310.dp)
                        .testTag("asset_contents_list"),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    itemsIndexed(
                        items = symbol.elements,
                        key = { idx, el -> "${symbol.id}_${idx}_${el.id}" },
                    ) { idx, el ->
                        val itemBmp = remember(symbol.id, idx, el.id) {
                            AssetPreviewCache.renderThumbnail(
                                "my_${symbol.id}_el_${idx}_${el.id}",
                                listOf(el),
                                darkBg = false,
                            )
                        }
                        val label = remember(el) { AssetSignature.describeElement(el) }
                        val meta = remember(el) { AssetSignature.describeElementMeta(el) }
                        val swatchColor = Color(el.fillColorArgb ?: el.colorArgb)

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = StudioSurfaceHigh,
                            border = BorderStroke(1.dp, StudioOutline.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onInsertSingle(el, label) }
                                .testTag("asset_contents_item_$idx"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.White)
                                        .border(1.dp, StudioOutline.copy(alpha = 0.5f), RoundedCornerShape(8.dp)),
                                ) {
                                    Image(
                                        bitmap = itemBmp.asImageBitmap(),
                                        contentDescription = "Item ${idx + 1} preview",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "#${idx + 1} · $label",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(swatchColor)
                                                .border(0.5.dp, Color.White.copy(alpha = 0.6f), CircleShape),
                                        )
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = MonoFontFamily,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(0.dp),
                                    ) {
                                        if (onMoveUp != null) {
                                            IconButton(
                                                onClick = { onMoveUp(idx) },
                                                enabled = idx > 0,
                                                modifier = Modifier.testTag("asset_contents_move_up_$idx"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.KeyboardArrowUp,
                                                    contentDescription = "Move item ${idx + 1} up",
                                                    tint = if (idx > 0) TextSecondary else TextSecondary.copy(alpha = 0.28f),
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                        if (onMoveDown != null) {
                                            IconButton(
                                                onClick = { onMoveDown(idx) },
                                                enabled = idx < symbol.elements.lastIndex,
                                                modifier = Modifier.testTag("asset_contents_move_down_$idx"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                                    contentDescription = "Move item ${idx + 1} down",
                                                    tint = if (idx < symbol.elements.lastIndex) TextSecondary else TextSecondary.copy(alpha = 0.28f),
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                        if (onExtractSingle != null) {
                                            IconButton(
                                                onClick = { onExtractSingle(idx) },
                                                modifier = Modifier.testTag("asset_contents_extract_$idx"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.LibraryAdd,
                                                    contentDescription = "Save item ${idx + 1} as single asset",
                                                    tint = OnionPrevBlue,
                                                    modifier = Modifier.size(17.dp),
                                                )
                                            }
                                        }
                                        if (onRemoveSingle != null) {
                                            IconButton(
                                                onClick = { onRemoveSingle(idx) },
                                                modifier = Modifier.testTag("asset_contents_remove_$idx"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Remove item ${idx + 1} from stack",
                                                    tint = BrandPink,
                                                    modifier = Modifier.size(17.dp),
                                                )
                                            }
                                        }
                                        Spacer(Modifier.weight(1f))
                                        TextButton(
                                            onClick = { onInsertSingle(el, label) },
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                        ) {
                                            Text("Insert", color = OnionPrevBlue, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = TextSecondary)
                    }
                    Button(
                        onClick = onInsertAll,
                        colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("asset_contents_insert_all"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Insert All (${symbol.elements.size})", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun FxLookAssetCard(
    look: com.example.data.model.SavedFxPreset,
    onApply: () -> Unit,
    onDelete: () -> Unit,
) {
    val fx = look.effects
    val badges = buildList {
        if (fx.hasAdjust) add("Adjust" to BrandPink)
        if (fx.hasEnhance) add(fx.enhancePreset.label to Color(0xFFFFB800))
        if (fx.hasPerspective) add("Perspective" to OnionPrevBlue)
        if (fx.hasDispersion) add("Disperse" to Color(0xFF00E5A3))
        if (fx.hasReflection) add("Reflect" to OnionPrevBlue)
        if (fx.glowRadius > 0.2f) add("Glow" to Color(0xFFFFB800))
        if (fx.hasShadow) add("Shadow" to TextSecondary)
    }.ifEmpty { listOf("Neutral" to TextSecondary) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("fx_look_card_${look.id}"),
        shape = RoundedCornerShape(14.dp),
        color = StudioSurfaceHigh,
        border = BorderStroke(1.dp, if (look.savedToAssets) Color(0xFF00E5A3).copy(alpha = 0.4f) else StudioOutline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFFFB800).copy(alpha = 0.16f),
                border = BorderStroke(1.dp, Color(0xFFFFB800).copy(alpha = 0.4f)),
                modifier = Modifier.size(42.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color(0xFFFFB800), modifier = Modifier.size(20.dp))
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = look.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!look.defaultTagName.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFF00E5A3).copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = "Tag: ${look.defaultTagName}",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF00E5A3),
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    badges.forEach { (label, tint) ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = tint.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = label,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tint,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
            Button(
                onClick = onApply,
                colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("fx_look_apply_${look.id}"),
            ) {
                Text("Apply", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("fx_look_delete_${look.id}"),
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete FX look ${look.name}", tint = TextSecondary)
            }
        }
    }
}


