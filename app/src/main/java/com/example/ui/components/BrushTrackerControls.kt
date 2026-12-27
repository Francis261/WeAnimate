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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownloadOff
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.ManageSearch
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.BrushTrackerTag
import com.example.data.model.ProjectData
import com.example.engine.TagTrackerEngine
import com.example.engine.TagUsageEntry
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private val TAG_SUGGESTIONS = listOf("Hair", "Jacket", "Eyes", "Skin", "Weapon", "Audio", "BG", "FX Glow")
private val TAG_EMERALD = Color(0xFF00E5A3)
private val TAG_AMBER = Color(0xFFFFB800)

/**
 * Reusable rainbow-bordered button that opens the app's custom HSV ColorPickerDialog
 * wherever a color can be picked.
 */
@Composable
fun CustomColorPickerSwatchButton(
    currentColorArgb: Long,
    onClick: () -> Unit,
    testTag: String = "custom_color_picker_btn",
    contentDescription: String = "Open custom color picker",
    modifier: Modifier = Modifier,
) {
    val rainbow = remember {
        Brush.sweepGradient(
            listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
        )
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(28.dp)
            .clip(CircleShape)
            .background(rainbow)
            .padding(2.dp)
            .clip(CircleShape)
            .background(Color(currentColorArgb))
            .border(1.dp, Color(0xFF101218), CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Icon(
            imageVector = Icons.Rounded.Colorize,
            contentDescription = contentDescription,
            tint = if (Color(currentColorArgb).run { red * 0.299f + green * 0.587f + blue * 0.114f } > 0.58f) {
                Color(0xFF121218)
            } else {
                Color.White
            },
            modifier = Modifier.size(13.dp),
        )
    }
}

/**
 * Compact Tag Tracker chip + management dialog.
 * Tags work across drawings, fills, shapes, text, images, layers, audio, voiceover, SFX, and reference media.
 */
@Composable
fun BrushTrackerTagChip(
    tags: List<BrushTrackerTag>,
    activeTagId: String?,
    onSelectTag: (String?) -> Unit,
    onCreateTag: (String, Long?) -> String?,
    onDeleteTag: (String) -> Unit,
    onSelectElementsByTag: (String) -> Unit,
    project: ProjectData? = null,
    savedPalette: List<Long> = emptyList(),
    onSaveToPalette: (Long) -> Unit = {},
    onRemoveFromPalette: (Long) -> Unit = {},
    onRenameTag: (String, String) -> Boolean = { _, _ -> false },
    onUpdateTagColor: (String, Long) -> Unit = { _, _ -> },
    onAssignTagToUsage: (TagUsageEntry, String?) -> Unit = { _, _ -> },
    onJumpToUsage: (TagUsageEntry) -> Unit = {},
    onToggleSkipOnExport: (String) -> Unit = {},
    onBulkRecolorByTag: (String, Long) -> Unit = { _, _ -> },
    onBulkSetHiddenByTag: (String, Boolean) -> Unit = { _, _ -> },
    onBulkSetMutedByTag: (String, Boolean) -> Unit = { _, _ -> },
    onOpenFxForTag: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showDialog by remember { mutableStateOf(false) }
    val activeTag = tags.firstOrNull { it.id == activeTagId }
    val accent = activeTag?.let { Color(it.badgeColorArgb) } ?: TextSecondary

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (activeTag != null) accent.copy(alpha = 0.18f) else StudioSurfaceHigh,
        border = BorderStroke(1.dp, if (activeTag != null) accent.copy(alpha = 0.8f) else StudioOutlineSubtle),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable { showDialog = true }
            .testTag("brush_tracker_tag_chip"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (activeTag != null) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Label,
                    contentDescription = "Tag Tracker",
                    tint = TextSecondary,
                    modifier = Modifier.size(13.dp),
                )
            }
            Text(
                text = activeTag?.let { "Tag: ${it.name}" } ?: "Tag Tracker",
                fontSize = 10.5.sp,
                fontWeight = if (activeTag != null) FontWeight.Bold else FontWeight.Medium,
                color = if (activeTag != null) TextPrimary else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    if (showDialog) {
        TagTrackerManagerDialog(
            tags = tags,
            activeTagId = activeTagId,
            project = project,
            savedPalette = savedPalette,
            onSaveToPalette = onSaveToPalette,
            onRemoveFromPalette = onRemoveFromPalette,
            onSelectTag = {
                onSelectTag(it)
                showDialog = false
            },
            onCreateTag = onCreateTag,
            onRenameTag = onRenameTag,
            onUpdateTagColor = onUpdateTagColor,
            onDeleteTag = onDeleteTag,
            onSelectElementsByTag = {
                onSelectElementsByTag(it)
                showDialog = false
            },
            onAssignTagToUsage = onAssignTagToUsage,
            onJumpToUsage = { entry ->
                onJumpToUsage(entry)
                showDialog = false
            },
            onToggleSkipOnExport = onToggleSkipOnExport,
            onBulkRecolorByTag = onBulkRecolorByTag,
            onBulkSetHiddenByTag = onBulkSetHiddenByTag,
            onBulkSetMutedByTag = onBulkSetMutedByTag,
            onOpenFxForTag = { tid ->
                onOpenFxForTag(tid)
                showDialog = false
            },
            onDismiss = { showDialog = false },
        )
    }
}

@Composable
fun TagTrackerManagerDialog(
    tags: List<BrushTrackerTag>,
    activeTagId: String?,
    project: ProjectData?,
    savedPalette: List<Long>,
    onSaveToPalette: (Long) -> Unit,
    onRemoveFromPalette: (Long) -> Unit,
    onSelectTag: (String?) -> Unit,
    onCreateTag: (String, Long?) -> String?,
    onRenameTag: (String, String) -> Boolean,
    onUpdateTagColor: (String, Long) -> Unit,
    onDeleteTag: (String) -> Unit,
    onSelectElementsByTag: (String) -> Unit,
    onAssignTagToUsage: (TagUsageEntry, String?) -> Unit,
    onJumpToUsage: (TagUsageEntry) -> Unit,
    onToggleSkipOnExport: (String) -> Unit = {},
    onBulkRecolorByTag: (String, Long) -> Unit = { _, _ -> },
    onBulkSetHiddenByTag: (String, Boolean) -> Unit = { _, _ -> },
    onBulkSetMutedByTag: (String, Boolean) -> Unit = { _, _ -> },
    onOpenFxForTag: (String) -> Unit = {},
    onDismiss: () -> Unit,
) {
    var newTagName by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var duplicateTag by remember { mutableStateOf<BrushTrackerTag?>(null) }
    var highlightedTagId by remember { mutableStateOf<String?>(null) }
    var draftColorArgb by remember(tags.size) {
        mutableLongStateOf(TagTrackerEngine.DEFAULT_TAG_PALETTE[tags.size % TagTrackerEngine.DEFAULT_TAG_PALETTE.size])
    }
    var colorPickerTargetTagId by remember { mutableStateOf<String?>(null) }
    var bulkRecolorTargetTag by remember { mutableStateOf<BrushTrackerTag?>(null) }
    var showDraftColorPicker by remember { mutableStateOf(false) }
    var usageModalTag by remember { mutableStateOf<BrushTrackerTag?>(null) }
    var renamingTag by remember { mutableStateOf<BrushTrackerTag?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var renameDuplicate by remember { mutableStateOf<BrushTrackerTag?>(null) }

    val usageCounts = remember(project) {
        project?.let { TagTrackerEngine.countAllTagUsages(it) }.orEmpty()
    }
    val filteredTags = remember(tags, searchQuery) {
        TagTrackerEngine.filterTagsByQuery(tags, searchQuery)
    }
    val listState = rememberLazyListState()

    LaunchedEffect(highlightedTagId, filteredTags) {
        val hid = highlightedTagId ?: return@LaunchedEffect
        val idx = filteredTags.indexOfFirst { it.id == hid }
        if (idx >= 0) {
            listState.animateScrollToItem(idx)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 680.dp)
                .testTag("tag_tracker_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Label, contentDescription = null, tint = TAG_EMERALD, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Tag Tracker", style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                        Text(
                            "Tag drawings, fills, images, audio, video, colors & layers to track or edit them across frames.",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("tag_tracker_close_btn")) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close Tag Tracker", tint = TextSecondary)
                    }
                }

                // Create tag row: color picker + name input + Auto button + Add button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CustomColorPickerSwatchButton(
                        currentColorArgb = draftColorArgb,
                        onClick = { showDraftColorPicker = true },
                        testTag = "tracker_tag_draft_color_btn",
                        contentDescription = "Choose custom tag color",
                    )
                    OutlinedTextField(
                        value = newTagName,
                        onValueChange = {
                            newTagName = it.take(24)
                            duplicateTag = TagTrackerEngine.findDuplicateTag(tags, newTagName)
                        },
                        placeholder = { Text("New tag name...") },
                        singleLine = true,
                        isError = duplicateTag != null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tracker_tag_name_input"),
                    )
                    IconButton(
                        onClick = {
                            val generated = TagTrackerEngine.generateUniqueTagName(tags, "Tag")
                            newTagName = generated
                            duplicateTag = null
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(OnionPrevBlue.copy(alpha = 0.16f))
                            .testTag("tracker_tag_auto_btn"),
                    ) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = "Auto-generate unique tag name",
                            tint = OnionPrevBlue,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Button(
                        enabled = newTagName.trim().isNotEmpty(),
                        onClick = {
                            val dup = TagTrackerEngine.findDuplicateTag(tags, newTagName)
                            if (dup != null) {
                                duplicateTag = dup
                            } else {
                                onCreateTag(newTagName.trim(), draftColorArgb)
                                newTagName = ""
                                duplicateTag = null
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TAG_EMERALD, contentColor = Color(0xFF0A1612)),
                        modifier = Modifier.testTag("tracker_tag_add_btn"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Create tag", modifier = Modifier.size(18.dp))
                    }
                }

                // Duplicate tag error + "Go to tag" button
                duplicateTag?.let { dup ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = StudioError.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, StudioError.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tracker_tag_duplicate_error"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Tag \"${dup.name}\" already exists.",
                                color = StudioError,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    searchQuery = ""
                                    highlightedTagId = dup.id
                                    duplicateTag = null
                                    newTagName = ""
                                },
                                modifier = Modifier.testTag("tracker_tag_go_to_dup_btn"),
                            ) {
                                Text("Go to tag", color = TAG_EMERALD, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(3.dp))
                                Icon(Icons.Rounded.ArrowForward, contentDescription = null, tint = TAG_EMERALD, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }

                // Quick suggestions
                val availableSuggestions = remember(tags) {
                    TAG_SUGGESTIONS.filter { sug -> TagTrackerEngine.findDuplicateTag(tags, sug) == null }
                }
                if (availableSuggestions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        availableSuggestions.forEach { sug ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = StudioSurfaceHigh,
                                border = BorderStroke(1.dp, StudioOutlineSubtle),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onCreateTag(sug, null) },
                            ) {
                                Text(
                                    text = "+ $sug",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }

                // Search tags
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search tags...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search tags", tint = TextSecondary) },
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = TextSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    } else null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tracker_tag_search_input"),
                )

                // Off button
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (activeTagId == null) BrandPink.copy(alpha = 0.2f) else StudioSurfaceHigh,
                    border = BorderStroke(1.dp, if (activeTagId == null) BrandPink else StudioOutline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectTag(null) }
                        .testTag("tracker_tag_off_btn"),
                ) {
                    Text(
                        text = if (activeTagId == null) "Active Tagging Off" else "Turn Auto-Tagging Off",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (activeTagId == null) BrandPink else TextSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }

                HorizontalDivider(color = StudioOutlineSubtle)

                // Tags list
                if (filteredTags.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 22.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (tags.isEmpty()) "No tags yet. Type a name or tap the sparkle button to auto-generate one."
                            else "No tags match \"$searchQuery\".",
                            color = TextSecondary,
                            fontSize = 12.sp,
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(filteredTags, key = { it.id }) { tag ->
                            val isActive = tag.id == activeTagId
                            val isHighlighted = tag.id == highlightedTagId
                            val col = Color(tag.badgeColorArgb)
                            val useCount = usageCounts[tag.id] ?: 0
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = when {
                                    isHighlighted -> TAG_AMBER.copy(alpha = 0.22f)
                                    isActive -> col.copy(alpha = 0.18f)
                                    else -> StudioSurfaceHigh
                                },
                                border = BorderStroke(
                                    width = if (isHighlighted || isActive) 1.5.dp else 1.dp,
                                    color = when {
                                        isHighlighted -> TAG_AMBER
                                        isActive -> col
                                        else -> StudioOutlineSubtle
                                    },
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectTag(tag.id) }
                                    .testTag("tracker_tag_row_${tag.id}"),
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 8.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(col)
                                            .border(1.5.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                                            .clickable { colorPickerTargetTagId = tag.id }
                                            .testTag("tracker_tag_color_${tag.id}"),
                                    ) {}
                                    Spacer(Modifier.width(6.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tag.name,
                                            color = TextPrimary,
                                            fontWeight = if (isActive || isHighlighted) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 12.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "$useCount ${if (useCount == 1) "use" else "uses"}",
                                            color = if (useCount > 0) col else TextSecondary,
                                            fontSize = 10.sp,
                                            fontFamily = MonoFontFamily,
                                        )
                                    }
                                    IconButton(
                                        onClick = { usageModalTag = tag },
                                        modifier = Modifier.testTag("tracker_tag_usage_${tag.id}"),
                                    ) {
                                        Icon(
                                            Icons.Rounded.ManageSearch,
                                            contentDescription = "Where ${tag.name} is used",
                                            tint = if (useCount > 0) OnionPrevBlue else TextSecondary,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = { onSelectElementsByTag(tag.id) },
                                        modifier = Modifier.testTag("tracker_tag_select_${tag.id}"),
                                    ) {
                                        Icon(
                                            Icons.Rounded.SelectAll,
                                            contentDescription = "Select all ${tag.name} on frame",
                                            tint = col,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            renamingTag = tag
                                            renameDraft = tag.name
                                            renameDuplicate = null
                                        },
                                        modifier = Modifier.testTag("tracker_tag_rename_${tag.id}"),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Edit,
                                            contentDescription = "Rename ${tag.name}",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteTag(tag.id) },
                                        modifier = Modifier.testTag("tracker_tag_delete_${tag.id}"),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Delete tag ${tag.name}",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                // Bulk tag actions & Skip-on-Export toggle row
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    TagBulkActionChip(
                                        label = "Recolor",
                                        icon = Icons.Rounded.FormatColorFill,
                                        tint = col,
                                        active = false,
                                        testTag = "tracker_tag_recolor_${tag.id}",
                                        onClick = { bulkRecolorTargetTag = tag },
                                    )
                                    TagBulkActionChip(
                                        label = "Hide",
                                        icon = Icons.Rounded.VisibilityOff,
                                        tint = TextSecondary,
                                        active = false,
                                        testTag = "tracker_tag_hide_${tag.id}",
                                        onClick = { onBulkSetHiddenByTag(tag.id, true) },
                                    )
                                    TagBulkActionChip(
                                        label = "Show",
                                        icon = Icons.Rounded.Visibility,
                                        tint = TAG_EMERALD,
                                        active = false,
                                        testTag = "tracker_tag_show_${tag.id}",
                                        onClick = { onBulkSetHiddenByTag(tag.id, false) },
                                    )
                                    TagBulkActionChip(
                                        label = "Mute",
                                        icon = Icons.AutoMirrored.Rounded.VolumeOff,
                                        tint = TAG_AMBER,
                                        active = false,
                                        testTag = "tracker_tag_mute_${tag.id}",
                                        onClick = { onBulkSetMutedByTag(tag.id, true) },
                                    )
                                    TagBulkActionChip(
                                        label = "Unmute",
                                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                                        tint = OnionPrevBlue,
                                        active = false,
                                        testTag = "tracker_tag_unmute_${tag.id}",
                                        onClick = { onBulkSetMutedByTag(tag.id, false) },
                                    )
                                    TagBulkActionChip(
                                        label = "FX",
                                        icon = Icons.Rounded.AutoFixHigh,
                                        tint = BrandPink,
                                        active = false,
                                        testTag = "tracker_tag_fx_${tag.id}",
                                        onClick = { onOpenFxForTag(tag.id) },
                                    )
                                    TagBulkActionChip(
                                        label = if (tag.skipOnExport) "Skipped on export" else "Skip export",
                                        icon = Icons.Rounded.FileDownloadOff,
                                        tint = if (tag.skipOnExport) StudioError else TextSecondary,
                                        active = tag.skipOnExport,
                                        testTag = "tracker_tag_skip_export_${tag.id}",
                                        onClick = { onToggleSkipOnExport(tag.id) },
                                    )
                                }
                                }
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text("Done", color = TextPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // Color picker for new tag draft
    if (showDraftColorPicker) {
        ColorPickerDialog(
            initialColorArgb = draftColorArgb,
            savedPalette = savedPalette,
            onDismiss = { showDraftColorPicker = false },
            onColorSelected = { draftColorArgb = it },
            onSaveToPalette = onSaveToPalette,
            onRemoveFromPalette = onRemoveFromPalette,
        )
    }

    // Color picker for existing tag badge
    colorPickerTargetTagId?.let { tid ->
        val existing = tags.firstOrNull { it.id == tid }
        if (existing != null) {
            ColorPickerDialog(
                initialColorArgb = existing.badgeColorArgb,
                savedPalette = savedPalette,
                onDismiss = { colorPickerTargetTagId = null },
                onColorSelected = { color ->
                    onUpdateTagColor(tid, color)
                    colorPickerTargetTagId = null
                },
                onSaveToPalette = onSaveToPalette,
                onRemoveFromPalette = onRemoveFromPalette,
            )
        }
    }

    // Color picker for bulk recoloring ALL drawings/fills matching a tag
    bulkRecolorTargetTag?.let { target ->
        ColorPickerDialog(
            initialColorArgb = target.badgeColorArgb,
            savedPalette = savedPalette,
            onDismiss = { bulkRecolorTargetTag = null },
            onColorSelected = { color ->
                onBulkRecolorByTag(target.id, color)
                bulkRecolorTargetTag = null
            },
            onSaveToPalette = onSaveToPalette,
            onRemoveFromPalette = onRemoveFromPalette,
        )
    }

    // Color picker for bulk recoloring ALL drawings/fills matching a tag
    bulkRecolorTargetTag?.let { target ->
        ColorPickerDialog(
            initialColorArgb = target.badgeColorArgb,
            savedPalette = savedPalette,
            onDismiss = { bulkRecolorTargetTag = null },
            onColorSelected = { color ->
                onBulkRecolorByTag(target.id, color)
                bulkRecolorTargetTag = null
            },
            onSaveToPalette = onSaveToPalette,
            onRemoveFromPalette = onRemoveFromPalette,
        )
    }

    // Rename dialog with duplicate detection + Go to tag
    renamingTag?.let { target ->
        AlertDialog(
            onDismissRequest = { renamingTag = null },
            containerColor = StudioSurface,
            title = { Text("Rename Tag", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = renameDraft,
                        onValueChange = {
                            renameDraft = it.take(24)
                            renameDuplicate = TagTrackerEngine.findDuplicateTag(tags, renameDraft, excludeTagId = target.id)
                        },
                        singleLine = true,
                        isError = renameDuplicate != null,
                        label = { Text("Tag Name") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    renameDuplicate?.let { dup ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("\"${dup.name}\" already exists.", color = StudioError, fontSize = 11.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                searchQuery = ""
                                highlightedTagId = dup.id
                                renamingTag = null
                            }) {
                                Text("Go to tag", color = TAG_EMERALD, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = renameDraft.trim().isNotEmpty() && renameDuplicate == null,
                    onClick = {
                        if (onRenameTag(target.id, renameDraft.trim())) {
                            renamingTag = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TAG_EMERALD, contentColor = Color(0xFF0A1612)),
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingTag = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
        )
    }

    // Tag Usage modal ("Where this tag is used")
    usageModalTag?.let { tag ->
        val freshTag = tags.firstOrNull { it.id == tag.id } ?: tag
        val usages = remember(project, freshTag.id) {
            project?.let { TagTrackerEngine.collectTagUsages(it, freshTag.id) }.orEmpty()
        }
        TagUsageModalDialog(
            tag = freshTag,
            allTags = tags,
            usages = usages,
            onJump = { entry ->
                usageModalTag = null
                onJumpToUsage(entry)
            },
            onReassign = { entry, newTagId ->
                onAssignTagToUsage(entry, newTagId)
            },
            onRemoveFromEntry = { entry ->
                onAssignTagToUsage(entry, null)
            },
            onDismiss = { usageModalTag = null },
        )
    }
}

@Composable
private fun TagUsageModalDialog(
    tag: BrushTrackerTag,
    allTags: List<BrushTrackerTag>,
    usages: List<TagUsageEntry>,
    onJump: (TagUsageEntry) -> Unit,
    onReassign: (TagUsageEntry, String) -> Unit,
    onRemoveFromEntry: (TagUsageEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    val col = Color(tag.badgeColorArgb)
    var reassignTarget by remember { mutableStateOf<TagUsageEntry?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, col.copy(alpha = 0.65f)),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 560.dp)
                .testTag("tag_usage_modal"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(col),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Where \"${tag.name}\" is used", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("${usages.size} tagged ${if (usages.size == 1) "item" else "items"}", color = TextSecondary, fontSize = 11.sp)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close usage modal", tint = TextSecondary)
                    }
                }
                HorizontalDivider(color = StudioOutlineSubtle)
                if (usages.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Not used anywhere in this project yet.", color = TextSecondary, fontSize = 12.sp)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(usages, key = { it.id }) { entry ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = StudioSurfaceHigh,
                                border = BorderStroke(1.dp, StudioOutlineSubtle),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.displayName, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(entry.subtitle, color = TextSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(
                                        onClick = { onJump(entry) },
                                        modifier = Modifier.testTag("tag_usage_jump_${entry.id}"),
                                    ) {
                                        Icon(Icons.Rounded.NearMe, contentDescription = "Jump to ${entry.displayName}", tint = TAG_EMERALD, modifier = Modifier.size(18.dp))
                                    }
                                    if (allTags.size > 1) {
                                        IconButton(
                                            onClick = { reassignTarget = entry },
                                            modifier = Modifier.testTag("tag_usage_change_${entry.id}"),
                                        ) {
                                            Icon(Icons.Rounded.SwapHoriz, contentDescription = "Change tag on ${entry.displayName}", tint = OnionPrevBlue, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    IconButton(
                                        onClick = { onRemoveFromEntry(entry) },
                                        modifier = Modifier.testTag("tag_usage_remove_${entry.id}"),
                                    ) {
                                        Icon(Icons.Rounded.LinkOff, contentDescription = "Remove tag from ${entry.displayName}", tint = StudioError, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = TextPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    reassignTarget?.let { entry ->
        AlertDialog(
            onDismissRequest = { reassignTarget = null },
            containerColor = StudioSurface,
            title = { Text("Change Tag for ${entry.displayName}", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    allTags.filter { it.id != tag.id }.forEach { candidate ->
                        val c = Color(candidate.badgeColorArgb)
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = c.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, c.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(9.dp))
                                .clickable {
                                    onReassign(entry, candidate.id)
                                    reassignTarget = null
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(c))
                                Text(candidate.name, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { reassignTarget = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun TagBulkActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = if (active) tint.copy(alpha = 0.22f) else StudioSurface,
        border = BorderStroke(0.8.dp, if (active) tint else StudioOutlineSubtle),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(12.dp))
            Text(
                text = label,
                fontSize = 9.5.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = if (active) tint else TextPrimary,
                maxLines = 1,
            )
        }
    }
}

/**
 * Lightweight modal picker for assigning, changing, or clearing a tracker tag directly
 * from layers, music/audio, voiceover, SFX clips, or reference images.
 */
@Composable
fun QuickTagPickerDialog(
    title: String,
    tags: List<BrushTrackerTag>,
    currentTagId: String?,
    onSelectTag: (String?) -> Unit,
    onCreateTag: ((String, Long?) -> String?)? = null,
    onDismiss: () -> Unit,
) {
    var quickName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioSurface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Label, contentDescription = null, tint = TAG_EMERALD, modifier = Modifier.size(18.dp))
                Text(title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onCreateTag != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedTextField(
                            value = quickName,
                            onValueChange = { quickName = it.take(24) },
                            placeholder = { Text("New tag...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("quick_tag_new_input"),
                        )
                        IconButton(
                            onClick = {
                                val name = quickName.trim().ifEmpty { TagTrackerEngine.generateUniqueTagName(tags, "Tag") }
                                val createdId = onCreateTag(name, null)
                                if (createdId != null) {
                                    onSelectTag(createdId)
                                    onDismiss()
                                }
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(TAG_EMERALD.copy(alpha = 0.2f))
                                .testTag("quick_tag_create_btn"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Create and assign tag", tint = TAG_EMERALD, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = if (currentTagId == null) BrandPink.copy(alpha = 0.16f) else StudioSurfaceHigh,
                    border = BorderStroke(1.dp, if (currentTagId == null) BrandPink else StudioOutlineSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(9.dp))
                        .clickable {
                            onSelectTag(null)
                            onDismiss()
                        }
                        .testTag("quick_tag_clear_btn"),
                ) {
                    Text(
                        text = if (currentTagId == null) "No Tag (selected)" else "Remove Tag",
                        color = if (currentTagId == null) BrandPink else TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
                if (tags.isEmpty()) {
                    Text("No tags yet. Type a name above or tap + to auto-generate one.", color = TextSecondary, fontSize = 11.5.sp)
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        items(tags, key = { it.id }) { tag ->
                            val sel = tag.id == currentTagId
                            val c = Color(tag.badgeColorArgb)
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = if (sel) c.copy(alpha = 0.22f) else StudioSurfaceHigh,
                                border = BorderStroke(if (sel) 1.5.dp else 1.dp, if (sel) c else StudioOutlineSubtle),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable {
                                        onSelectTag(tag.id)
                                        onDismiss()
                                    }
                                    .testTag("quick_tag_option_${tag.id}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(Modifier.size(10.dp).clip(CircleShape).background(c))
                                    Text(
                                        text = tag.name,
                                        color = TextPrimary,
                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 12.5.sp,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (tag.skipOnExport) {
                                        Text("Skip export", color = StudioError, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = TextSecondary)
            }
        },
    )
}
