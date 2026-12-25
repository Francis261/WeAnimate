package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Create
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flare
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import com.example.data.model.BrushCategory
import com.example.data.model.BrushStyle
import com.example.data.model.BrushTuning
import com.example.data.model.CustomBrushPreset
import com.example.data.model.StrokeElement
import com.example.engine.BrushEngine
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private enum class BrushSheetTab(val label: String) {
    FAVOURITE("Favourite"),
    BRUSHES("Brushes"),
}

private object BrushPreviewCache {
    private const val PREVIEW_W = 360
    private const val PREVIEW_H = 88
    private val cache = LruCache<BrushStyle, Bitmap>(128)
    private val previewPoints by lazy { BrushEngine.buildPreviewStrokePoints() }

    fun getOrRender(style: BrushStyle): Bitmap {
        cache.get(style)?.let { return it }
        val bmp = Bitmap.createBitmap(PREVIEW_W, PREVIEW_H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val darkBg = BrushEngine.prefersDarkPreview(style)
        canvas.drawColor(if (darkBg) 0xFF14141D.toInt() else 0xFFF7F7FA.toInt())

        val colorArgb = BrushEngine.defaultPreviewColorArgb(style)
        val el = StrokeElement(
            id = "preview_${style.name}",
            points = previewPoints,
            colorArgb = colorArgb,
            strokeWidthNorm = 0.088f,
            opacity = 1f,
            brushStyle = style,
        )
        val strokePx = (el.strokeWidthNorm * PREVIEW_H.toFloat()).coerceAtLeast(3.5f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            isDither = true
            this.style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        BrushEngine.configureStrokePaint(paint, el, strokePx, isOnionTint = false)
        BrushEngine.drawBrushStroke(
            canvas = canvas,
            el = el,
            basePaint = paint,
            width = PREVIEW_W.toFloat(),
            height = PREVIEW_H.toFloat(),
            strokePx = strokePx,
            isOnionTint = false,
        )
        cache.put(style, bmp)
        return bmp
    }
}

private fun BrushCategory.icon(): ImageVector = when (this) {
    BrushCategory.BASIC -> Icons.Rounded.Edit
    BrushCategory.CALLIGRAPHY -> Icons.Rounded.Create
    BrushCategory.PENCILS -> Icons.Rounded.Gesture
    BrushCategory.MARKERS -> Icons.Rounded.Brush
    BrushCategory.AIRBRUSH -> Icons.Rounded.BlurOn
    BrushCategory.WATERCOLOR -> Icons.Rounded.WaterDrop
    BrushCategory.PAINT -> Icons.Rounded.FormatColorFill
    BrushCategory.PIXEL -> Icons.Rounded.GridOn
    BrushCategory.TEXTURE -> Icons.Rounded.Grain
    BrushCategory.LIGHT -> Icons.Rounded.Flare
    BrushCategory.FX -> Icons.Rounded.Park
    BrushCategory.PATTERN -> Icons.Rounded.AutoAwesome
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrushesBottomSheet(
    activeBrush: BrushStyle,
    activeTuning: BrushTuning = BrushTuning(),
    favoriteBrushes: List<BrushStyle>,
    recentBrushes: List<BrushStyle>,
    customPresets: List<CustomBrushPreset> = emptyList(),
    onSelectBrush: (BrushStyle) -> Unit,
    onToggleFavorite: (BrushStyle) -> Unit,
    onApplyTuning: (BrushTuning) -> Unit = {},
    onSaveCustomPreset: (name: String, baseStyle: BrushStyle, tuning: BrushTuning) -> Unit = { _, _, _ -> },
    onApplyCustomPreset: (CustomBrushPreset) -> Unit = {},
    onDeleteCustomPreset: (String) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    var activeTab by remember { mutableStateOf(BrushSheetTab.BRUSHES) }
    var selectedCategory by remember { mutableStateOf<BrushCategory?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showTuningDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioSurface,
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("brushes_bottom_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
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
                    Text(
                        text = "Brushes",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                    )
                    Surface(
                        color = BrandPink.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            text = "${BrushStyle.entries.size}",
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
                    modifier = Modifier.testTag("brushes_sheet_close"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close Brushes",
                        tint = TextSecondary,
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // Favourite | Brushes Tab Bar
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = StudioSurfaceHigh,
                border = BorderStroke(1.dp, StudioOutline),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BrushSheetTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        val countLabel = when (tab) {
                            BrushSheetTab.FAVOURITE -> "${favoriteBrushes.size}"
                            BrushSheetTab.BRUSHES -> "${BrushStyle.entries.size}"
                        }
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { activeTab = tab }
                                .testTag("brushes_tab_${tab.name.lowercase()}"),
                            color = if (selected) BrandPink else Color.Transparent,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (tab == BrushSheetTab.FAVOURITE) Icons.Rounded.Star else Icons.Rounded.Brush,
                                    contentDescription = null,
                                    tint = if (selected) Color.White else TextSecondary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "${tab.label} ($countLabel)",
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

            // Search bar (only on Brushes tab or when actively searching)
            if (activeTab == BrushSheetTab.BRUSHES) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search pens, watercolor, stamps…", color = TextSecondary, fontSize = 13.sp) },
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("brushes_search_input"),
                )

                Spacer(Modifier.height(8.dp))

                // Category filter chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CategoryFilterChip(
                        label = "All",
                        icon = Icons.Rounded.AutoAwesome,
                        selected = selectedCategory == null,
                        count = BrushStyle.entries.size,
                        onClick = { selectedCategory = null },
                        testTag = "brush_cat_all",
                    )
                    BrushCategory.entries.forEach { cat ->
                        val count = remember(cat) { BrushEngine.brushesInCategory(cat).size }
                        CategoryFilterChip(
                            label = cat.label,
                            icon = cat.icon(),
                            selected = selectedCategory == cat,
                            count = count,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                            testTag = "brush_cat_${cat.name.lowercase()}",
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            // Main scrollable brush list
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val columns = if (maxWidth >= 520.dp) 2 else 1

                if (activeTab == BrushSheetTab.FAVOURITE) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("brushes_favourite_list"),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (customPresets.isNotEmpty()) {
                            item {
                                BrushSectionHeader(
                                    title = "Custom Variants",
                                    icon = Icons.Rounded.Tune,
                                    count = customPresets.size,
                                    accent = BrandPink,
                                )
                            }
                            items(customPresets, key = { "preset_${it.id}" }) { preset ->
                                Surface(
                                    color = StudioSurfaceHigh,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, StudioOutline),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onApplyCustomPreset(preset) }
                                        .testTag("custom_brush_preset_${preset.id}"),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = preset.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "${preset.baseStyle.label} · Jitter ${(preset.tuning.jitter * 100).toInt()}% · Flow ${(preset.tuning.flow * 100).toInt()}%",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        IconButton(onClick = { onDeleteCustomPreset(preset.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete ${preset.name}", tint = TextSecondary)
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            BrushSectionHeader(
                                title = "Recently Used",
                                icon = Icons.Rounded.History,
                                count = recentBrushes.size,
                                accent = OnionPrevBlue,
                            )
                        }
                        if (recentBrushes.isEmpty()) {
                            item {
                                Text(
                                    text = "Pick any brush to see your latest used brushes here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(vertical = 8.dp),
                                )
                            }
                        } else {
                            items(recentBrushes.chunked(columns)) { rowItems ->
                                BrushCardRow(
                                    items = rowItems,
                                    columns = columns,
                                    activeBrush = activeBrush,
                                    favoriteBrushes = favoriteBrushes,
                                    onSelectBrush = onSelectBrush,
                                    onToggleFavorite = onToggleFavorite,
                                )
                            }
                        }

                        item {
                            Spacer(Modifier.height(6.dp))
                            BrushSectionHeader(
                                title = "Favourites",
                                icon = Icons.Rounded.Star,
                                count = favoriteBrushes.size,
                                accent = BrandPink,
                            )
                        }
                        if (favoriteBrushes.isEmpty()) {
                            item {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = StudioSurfaceHigh,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, StudioOutline),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.StarBorder,
                                            contentDescription = null,
                                            tint = TextSecondary,
                                            modifier = Modifier.size(28.dp),
                                        )
                                        Text(
                                            "No favourite brushes yet",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary,
                                        )
                                        Text(
                                            "Tap the star icon on any brush in the Brushes tab to pin it here and inside Brush & Symmetry.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                        )
                                    }
                                }
                            }
                        } else {
                            items(favoriteBrushes.chunked(columns)) { rowItems ->
                                BrushCardRow(
                                    items = rowItems,
                                    columns = columns,
                                    activeBrush = activeBrush,
                                    favoriteBrushes = favoriteBrushes,
                                    onSelectBrush = onSelectBrush,
                                    onToggleFavorite = onToggleFavorite,
                                )
                            }
                        }
                    }
                } else {
                    val query = searchQuery.trim().lowercase()
                    val filteredGroups = remember(selectedCategory, query) {
                        val cats = if (selectedCategory != null) listOf(selectedCategory!!) else BrushCategory.entries
                        cats.mapNotNull { cat ->
                            val matches = BrushEngine.brushesInCategory(cat).filter { b ->
                                query.isEmpty() ||
                                    b.label.lowercase().contains(query) ||
                                    b.summary.lowercase().contains(query) ||
                                    cat.label.lowercase().contains(query)
                            }
                            if (matches.isEmpty()) null else cat to matches
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("brushes_catalog_list"),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (filteredGroups.isEmpty()) {
                            item {
                                Text(
                                    text = "No brushes match \"$searchQuery\".",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(vertical = 24.dp),
                                )
                            }
                        } else {
                            filteredGroups.forEach { (category, brushes) ->
                                item(key = "header_${category.name}") {
                                    BrushSectionHeader(
                                        title = category.label,
                                        icon = category.icon(),
                                        count = brushes.size,
                                        accent = BrandPink,
                                    )
                                }
                                items(
                                    items = brushes.chunked(columns),
                                    key = { chunk -> "${category.name}_${chunk.first().name}" },
                                ) { rowItems ->
                                    BrushCardRow(
                                        items = rowItems,
                                        columns = columns,
                                        activeBrush = activeBrush,
                                        favoriteBrushes = favoriteBrushes,
                                        onSelectBrush = onSelectBrush,
                                        onToggleFavorite = onToggleFavorite,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Sticky active brush footer bar
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                shape = RoundedCornerShape(16.dp),
                color = StudioSurfaceHigh,
                border = BorderStroke(1.dp, BrandPink.copy(alpha = 0.45f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeBrush.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${activeBrush.category.label} · ${activeBrush.summary}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = { showTuningDialog = true },
                        modifier = Modifier.testTag("brushes_tune_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Tune ${activeBrush.label}",
                            tint = if (!activeTuning.isDefault) BrandPink else TextSecondary,
                        )
                    }
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("brushes_done_button"),
                    ) {
                        Text("Use Brush", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }

    if (showTuningDialog) {
        BrushTuningDialog(
            baseStyle = activeBrush,
            initialTuning = activeTuning,
            onApply = onApplyTuning,
            onSaveVariant = { name, base, tuning ->
                onSaveCustomPreset(name, base, tuning)
                activeTab = BrushSheetTab.FAVOURITE
            },
            onDismiss = { showTuningDialog = false },
        )
    }
}

@Composable
private fun BrushSectionHeader(
    title: String,
    icon: ImageVector,
    count: Int,
    accent: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
        )
        Text(
            text = "($count)",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = MonoFontFamily,
            color = TextSecondary,
        )
    }
}

@Composable
private fun CategoryFilterChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    count: Int,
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
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) BrandPink else TextSecondary,
                modifier = Modifier.size(14.dp),
            )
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
                color = if (selected) BrandPink.copy(alpha = 0.9f) else TextSecondary,
            )
        }
    }
}

@Composable
private fun BrushCardRow(
    items: List<BrushStyle>,
    columns: Int,
    activeBrush: BrushStyle,
    favoriteBrushes: List<BrushStyle>,
    onSelectBrush: (BrushStyle) -> Unit,
    onToggleFavorite: (BrushStyle) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items.forEach { brush ->
            BrushPreviewCard(
                style = brush,
                selected = brush == activeBrush,
                isFavorite = brush in favoriteBrushes,
                onClick = { onSelectBrush(brush) },
                onToggleFavorite = { onToggleFavorite(brush) },
                modifier = Modifier.weight(1f),
            )
        }
        repeat((columns - items.size).coerceAtLeast(0)) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun BrushPreviewCard(
    style: BrushStyle,
    selected: Boolean,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val previewBmp = remember(style) { BrushPreviewCache.getOrRender(style) }
    val borderColor = if (selected) BrandPink else StudioOutline
    val bgColor = if (selected) BrandPink.copy(alpha = 0.12f) else StudioSurfaceHigh

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("brush_card_${style.name.lowercase()}"),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(topStart = 13.dp, topEnd = 13.dp)),
            ) {
                Image(
                    bitmap = previewBmp.asImageBitmap(),
                    contentDescription = "${style.label} stroke preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                )
                if (selected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(BrandPink),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Active brush",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = style.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (selected) BrandPink else TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = style.summary,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.testTag("brush_fav_${style.name.lowercase()}"),
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = if (isFavorite) "Remove ${style.label} from favourites" else "Add ${style.label} to favourites",
                        tint = if (isFavorite) Color(0xFFFFD166) else TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
