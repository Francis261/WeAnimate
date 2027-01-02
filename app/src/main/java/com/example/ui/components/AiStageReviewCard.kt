package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.artist.ArtistLayerChoice
import com.example.ai.artist.ArtistStage
import com.example.ai.artist.ArtistStageStatus
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHighest
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Interactive Stage Review & Manual Override card rendered inside the Manage Director sheet.
 * Gives users direct control when a stage gets stuck near passing QC or blocked on a layer:
 * Accept stage & move on, Skip stage, or Try a different (new or existing) layer.
 */
@Composable
fun AiStageReviewCard(
    stage: ArtistStage,
    availableLayers: List<ArtistLayerChoice>,
    onAcceptStage: () -> Unit,
    onSkipStage: () -> Unit,
    onReassignLayer: (existingLayerId: String?, newLayerName: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showLayerPicker by remember(stage.id) { mutableStateOf(false) }
    var newLayerName by remember(stage.id, stage.targetLayerName) {
        mutableStateOf("${stage.targetLayerName.ifBlank { stage.title }} Alt".take(28))
    }

    val isUrgent = stage.status == ArtistStageStatus.NEEDS_MANUAL_REVIEW || stage.status == ArtistStageStatus.FAILED
    val accent = when {
        isUrgent -> StudioError
        stage.status == ArtistStageStatus.NEEDS_REVISION -> Color(0xFFFFD166)
        else -> OnionPrevBlue
    }
    val qcScore = stage.lastQcScore
    val qcColor = when {
        qcScore == null -> TextSecondary
        qcScore >= 70 -> Color(0xFFFFD166)
        else -> StudioError
    }

    Surface(
        modifier = modifier.fillMaxWidth().testTag("ai_stage_review_card"),
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.11f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Header row: Review status + QC pill + attempts
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Stage Review · ${stage.status.label}",
                        color = accent,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (qcScore != null) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = qcColor.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, qcColor.copy(alpha = 0.5f)),
                        ) {
                            Text(
                                text = "QC $qcScore/100",
                                color = qcColor,
                                fontFamily = MonoFontFamily,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = "${stage.attempts}/${stage.maxAttempts}",
                        color = TextSecondary,
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                    )
                }
            }

            // Stage title + current target layer + notes
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = stage.title,
                    color = TextPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Target layer: \"${stage.targetLayerName.ifBlank { stage.title }}\"",
                    color = OnionPrevBlue,
                    fontSize = 10.5.sp,
                    fontFamily = MonoFontFamily,
                )
                if (stage.notes.isNotBlank()) {
                    Text(
                        text = stage.notes,
                        color = TextSecondary,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                    )
                }
            }

            // Primary override button: Accept stage & move on
            Button(
                onClick = onAcceptStage,
                colors = ButtonDefaults.buttonColors(containerColor = StudioSuccess),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("ai_stage_accept_btn"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = Color(0xFF062114),
                    modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (qcScore != null) "Accept Stage (QC $qcScore) & Move On" else "Accept Stage & Move On",
                    color = Color(0xFF062114),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Secondary overrides: Skip Stage | Try Different Layer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedButton(
                    onClick = onSkipStage,
                    border = BorderStroke(1.dp, StudioOutline),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("ai_stage_skip_btn"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Skip Stage",
                        color = TextPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
                OutlinedButton(
                    onClick = { showLayerPicker = !showLayerPicker },
                    border = BorderStroke(1.dp, if (showLayerPicker) BrandPink else OnionPrevBlue.copy(alpha = 0.65f)),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1.2f)
                        .height(48.dp)
                        .testTag("ai_stage_change_layer_btn"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Layers,
                        contentDescription = null,
                        tint = if (showLayerPicker) BrandPink else OnionPrevBlue,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Different Layer",
                        color = if (showLayerPicker) BrandPink else OnionPrevBlue,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }

            // Expandable inline layer reassignment picker
            AnimatedVisibility(visible = showLayerPicker) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = StudioSurface,
                    border = BorderStroke(1.dp, StudioOutline),
                    modifier = Modifier.fillMaxWidth().testTag("ai_stage_layer_picker"),
                ) {
                    Column(
                        modifier = Modifier.padding(9.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Switch \"${stage.title}\" to a fresh or existing layer:",
                            color = TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            OutlinedTextField(
                                value = newLayerName,
                                onValueChange = { newLayerName = it.take(36) },
                                singleLine = true,
                                placeholder = { Text("New layer name", color = TextSecondary, fontSize = 11.sp) },
                                shape = RoundedCornerShape(9.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = OnionPrevBlue,
                                    unfocusedBorderColor = StudioOutline,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary,
                                ),
                                modifier = Modifier.weight(1f).testTag("ai_stage_new_layer_input"),
                            )
                            Button(
                                onClick = {
                                    showLayerPicker = false
                                    onReassignLayer(null, newLayerName.trim().ifBlank { "${stage.targetLayerName} Alt" })
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = OnionPrevBlue),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                shape = RoundedCornerShape(9.dp),
                                modifier = Modifier.height(48.dp).testTag("ai_stage_create_layer_btn"),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = Color(0xFF06131C), modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("New", color = Color(0xFF06131C), fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                            }
                        }

                        if (availableLayers.isNotEmpty()) {
                            Text(
                                text = "Existing layers",
                                color = TextSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                availableLayers.forEach { choice ->
                                    val isCurrent = choice.name.equals(stage.targetLayerName, ignoreCase = true)
                                    val enabled = !choice.isLocked
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isCurrent) BrandPink.copy(alpha = 0.14f) else StudioSurfaceHighest,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isCurrent) BrandPink.copy(alpha = 0.5f) else StudioOutline,
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clickable(enabled = enabled) {
                                                showLayerPicker = false
                                                onReassignLayer(choice.id, null)
                                            }
                                            .testTag("ai_stage_pick_layer_${choice.id}"),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                imageVector = if (choice.isLocked) Icons.Rounded.Lock else Icons.Rounded.Layers,
                                                contentDescription = null,
                                                tint = if (choice.isLocked) TextSecondary else if (isCurrent) BrandPink else OnionPrevBlue,
                                                modifier = Modifier.size(15.dp),
                                            )
                                            Text(
                                                text = choice.name,
                                                color = if (choice.isLocked) TextSecondary else TextPrimary,
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                text = when {
                                                    choice.isLocked -> "Locked"
                                                    isCurrent -> "Current"
                                                    !choice.isVisible -> "Hidden"
                                                    else -> "Use"
                                                },
                                                color = when {
                                                    choice.isLocked -> TextSecondary
                                                    isCurrent -> BrandPink
                                                    else -> OnionPrevBlue
                                                },
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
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
