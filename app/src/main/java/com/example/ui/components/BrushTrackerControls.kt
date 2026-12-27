package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BrushTrackerTag
import com.example.ui.theme.BrandPink
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private val TAG_SUGGESTIONS = listOf("Hair", "Jacket", "Eyes", "Skin", "Weapon", "FX Glow")

/**
 * Compact invisible Brush/Paint Tracker Tag chip + quick picker dialog.
 * Allows users to stamp an invisible ID onto any brush stroke or bucket fill so FX Studio
 * can track and edit that exact part across frames even as it moves.
 */
@Composable
fun BrushTrackerTagChip(
    tags: List<BrushTrackerTag>,
    activeTagId: String?,
    onSelectTag: (String?) -> Unit,
    onCreateTag: (String) -> Unit,
    onDeleteTag: (String) -> Unit,
    onSelectElementsByTag: (String) -> Unit,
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
                    contentDescription = "Brush tracker tag",
                    tint = TextSecondary,
                    modifier = Modifier.size(13.dp),
                )
            }
            Text(
                text = activeTag?.let { "Tag: ${it.name}" } ?: "Tag: Off",
                fontSize = 10.5.sp,
                fontWeight = if (activeTag != null) FontWeight.Bold else FontWeight.Medium,
                color = if (activeTag != null) TextPrimary else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    if (showDialog) {
        var newTagName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showDialog = false },
            containerColor = StudioSurface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Label, contentDescription = null, tint = Color(0xFF00E5A3))
                    Text("Invisible Brush Tracker", color = TextPrimary, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Attach an invisible ID to your brush & fill so FX Studio can track and edit that exact part across frames—even when it moves.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )

                    // Create new tag input
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedTextField(
                            value = newTagName,
                            onValueChange = { newTagName = it.take(24) },
                            placeholder = { Text("e.g. Hero Jacket") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tracker_tag_name_input"),
                        )
                        Button(
                            enabled = newTagName.trim().isNotEmpty(),
                            onClick = {
                                onCreateTag(newTagName.trim())
                                newTagName = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5A3), contentColor = Color(0xFF0A1612)),
                            modifier = Modifier.testTag("tracker_tag_add_btn"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Create tracker tag", modifier = Modifier.size(16.dp))
                        }
                    }

                    // Quick suggestions
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TAG_SUGGESTIONS.filter { sug -> tags.none { it.name.equals(sug, ignoreCase = true) } }.forEach { sug ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = StudioSurfaceHigh,
                                border = BorderStroke(1.dp, StudioOutlineSubtle),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onCreateTag(sug) },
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

                    // Off button
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (activeTagId == null) BrandPink.copy(alpha = 0.2f) else StudioSurfaceHigh,
                        border = BorderStroke(1.dp, if (activeTagId == null) BrandPink else StudioOutline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onSelectTag(null)
                                showDialog = false
                            }
                            .testTag("tracker_tag_off_btn"),
                    ) {
                        Text(
                            text = if (activeTagId == null) "Tracking Off (Active)" else "Turn Tracking Off",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (activeTagId == null) BrandPink else TextSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }

                    // Existing project tags
                    tags.forEach { tag ->
                        val isActive = tag.id == activeTagId
                        val col = Color(tag.badgeColorArgb)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isActive) col.copy(alpha = 0.18f) else StudioSurfaceHigh,
                            border = BorderStroke(1.dp, if (isActive) col else StudioOutlineSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onSelectTag(tag.id)
                                    showDialog = false
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(col),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = tag.name,
                                    color = TextPrimary,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.5.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = {
                                        onSelectElementsByTag(tag.id)
                                        showDialog = false
                                    },
                                    modifier = Modifier.testTag("tracker_tag_select_${tag.id}"),
                                ) {
                                    Icon(Icons.Rounded.SelectAll, contentDescription = "Select all ${tag.name} on frame", tint = col, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onDeleteTag(tag.id) },
                                    modifier = Modifier.testTag("tracker_tag_delete_${tag.id}"),
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Delete tag ${tag.name}", tint = TextSecondary, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDialog = false }) {
                    Text("Done", color = TextPrimary, fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}
