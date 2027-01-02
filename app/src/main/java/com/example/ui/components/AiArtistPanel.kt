package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.artist.AiArtistRunMode
import com.example.ai.artist.AiArtistUiState
import com.example.ai.artist.AnimationTaskStatus
import com.example.ai.artist.ArtistLayerChoice
import com.example.ai.artist.ArtistStageStatus
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.StudioSurfaceHighest
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Compact live floating HUD pinned on top of the canvas while the Agentic AI Artist
 * paints in real time, letting the user watch the strokes arrive and Pause/Resume/Stop/Inspect.
 */
@Composable
fun AiArtistFloatingHud(
    state: AiArtistUiState,
    onPauseToggle: () -> Unit,
    onStop: () -> Unit,
    onOpenPanel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val task = state.task ?: return
    if (!state.isActive) return

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clickable { onOpenPanel() }
            .testTag("ai_artist_floating_hud"),
        shape = RoundedCornerShape(16.dp),
        color = StudioSurface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, if (task.awaitingConfirmation != null) Color(0xFFFFD166) else BrandPink.copy(alpha = 0.7f)),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    if (state.isRunning && !task.isPaused && task.awaitingConfirmation == null) {
                        CircularProgressIndicator(color = BrandPink, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    } else {
                        Icon(
                            imageVector = when {
                                task.isCompleted -> Icons.Rounded.CheckCircle
                                task.awaitingConfirmation != null -> Icons.Rounded.WarningAmber
                                else -> Icons.Rounded.Brush
                            },
                            contentDescription = null,
                            tint = when {
                                task.isCompleted -> StudioSuccess
                                task.awaitingConfirmation != null -> Color(0xFFFFD166)
                                else -> BrandPink
                            },
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = if (task.isCompleted) "AI Artist Complete · ${task.stages.size} stages" else "AI Artist · ${task.currentStage?.title ?: task.lastOperation}",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val dirSummary = state.directorSummary
                        val hudSub = buildString {
                            append("${task.progressPercent}%")
                            if (dirSummary?.hasUnfinishedResume == true) append(" · Resume ready")
                            else if (dirSummary != null && dirSummary.continuityDefectCount > 0) append(" · ${dirSummary.continuityDefectCount} defect(s)")
                            else if (dirSummary != null && dirSummary.checkpointCount > 0) append(" · ${dirSummary.checkpointCount} cp")
                            append(" · ")
                            append(task.lastProgressLabel.ifBlank { task.lastOperation })
                        }
                        Text(
                            text = hudSub,
                            color = if (dirSummary != null && dirSummary.continuityDefectCount > 0) Color(0xFFFFD166) else TextSecondary,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!task.isCompleted && !task.isStopped) {
                        IconButton(onClick = onPauseToggle, modifier = Modifier.testTag("ai_artist_hud_pause")) {
                            Icon(
                                if (task.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = if (task.isPaused) "Resume AI Artist" else "Pause AI Artist",
                                tint = OnionPrevBlue,
                            )
                        }
                        IconButton(onClick = onStop, modifier = Modifier.testTag("ai_artist_hud_stop")) {
                            Icon(Icons.Rounded.Stop, contentDescription = "Stop AI Artist", tint = StudioError)
                        }
                    } else {
                        IconButton(onClick = onStop, modifier = Modifier.testTag("ai_artist_hud_dismiss")) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = TextSecondary)
                        }
                    }
                }
            }
            LinearProgressIndicator(
                progress = { task.progressPercent / 100f },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp)),
                color = if (task.isCompleted) StudioSuccess else BrandPink,
                trackColor = StudioSurfaceHighest,
            )
        }
    }
}

/**
 * Full interactive Agentic AI Artist activity panel showing mode selector, live vision
 * thumbnail, persistent working-memory stage checklist, fallback notice, errors/recoveries,
 * Pause/Resume/Stop/Undo, destructive-action confirmation, and live mid-run steering input.
 */
@Composable
fun AiArtistActivityPanel(
    state: AiArtistUiState,
    onSelectRunMode: (AiArtistRunMode) -> Unit,
    onStartArtist: (prompt: String) -> Unit,
    onPauseToggle: () -> Unit,
    onStop: () -> Unit,
    onUndoLastStage: () -> Unit,
    onSendSteering: (note: String) -> Unit,
    onDismissTask: () -> Unit,
    onCollapse: () -> Unit = onDismissTask,
    onRetryResume: () -> Unit = onPauseToggle,
    onRollbackAiTask: () -> Unit = {},
    availableLayers: List<ArtistLayerChoice> = emptyList(),
    onAcceptStage: (stageId: String) -> Unit = {},
    onSkipStage: (stageId: String) -> Unit = {},
    onReassignStageLayer: (stageId: String, existingLayerId: String?, newLayerName: String?) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier,
) {
    var steerInput by remember { mutableStateOf("") }
    var launchPrompt by remember { mutableStateOf("") }
    var confirmRollback by remember { mutableStateOf(false) }
    var selectedReviewStageId by remember { mutableStateOf<String?>(null) }
    val task = state.task

    Surface(
        modifier = modifier.fillMaxWidth().testTag("ai_artist_panel"),
        shape = RoundedCornerShape(16.dp),
        color = StudioSurfaceHigh,
        border = BorderStroke(1.dp, BrandPink.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            // Header + mode chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Icon(Icons.Rounded.Brush, contentDescription = null, tint = BrandPink, modifier = Modifier.size(18.dp))
                    Text("Autonomous AI Artist", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                }
                IconButton(onClick = onCollapse, modifier = Modifier.testTag("ai_artist_dismiss")) {
                    Icon(Icons.Rounded.Close, contentDescription = "Minimize AI Artist panel", tint = TextSecondary, modifier = Modifier.size(18.dp))
                }
            }

            // Execution Mode selector
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AiArtistRunMode.entries.forEach { m ->
                    val sel = state.runMode == m
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(9.dp))
                            .clickable(enabled = !state.isRunning) { onSelectRunMode(m) }
                            .testTag("ai_artist_mode_${m.name.lowercase()}"),
                        color = if (sel) BrandPink.copy(alpha = 0.22f) else StudioSurfaceHighest,
                        border = BorderStroke(1.dp, if (sel) BrandPink else StudioOutline),
                        shape = RoundedCornerShape(9.dp),
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp), contentAlignment = Alignment.Center) {
                            Text(m.label, color = if (sel) BrandPink else TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }

            if (task == null) {
                OutlinedTextField(
                    value = launchPrompt,
                    onValueChange = { launchPrompt = it },
                    placeholder = {
                        Text(
                            "e.g. Detailed 2D cartoon superhero in red & black with futuristic city BG",
                            color = TextSecondary,
                            fontSize = 12.sp,
                        )
                    },
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandPink,
                        unfocusedBorderColor = StudioOutline,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("ai_artist_launch_input"),
                )
                Button(
                    onClick = {
                        val p = launchPrompt.trim()
                        if (p.isNotEmpty()) {
                            onStartArtist(p)
                            launchPrompt = ""
                        }
                    },
                    enabled = launchPrompt.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ai_artist_start_btn"),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Paint Step-by-Step on Canvas", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                }
                return@Column
            }

            // Fallback notice banner if direct image gen fell back transparently
            if (!task.fallbackNotice.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = OnionPrevBlue.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, OnionPrevBlue.copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(15.dp))
                        Text(task.fallbackNotice, color = TextPrimary, fontSize = 11.sp, lineHeight = 14.sp)
                    }
                }
            }

            // Objective & progress
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    Text(task.mainObjective, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Text("${task.progressPercent}%", color = if (task.isCompleted) StudioSuccess else BrandPink, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                LinearProgressIndicator(
                    progress = { task.progressPercent / 100f },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                    color = if (task.isCompleted) StudioSuccess else BrandPink,
                    trackColor = StudioSurfaceHighest,
                )
                Text(
                    text = "Batch ${task.executionBatch + 1} · Calls ${task.totalModelCalls}/${task.maxTotalModelCalls} · " +
                        "${task.activeModelLabel.ifBlank { "Native Studio Engine" }}" +
                        "${if (task.recoveryAttempts > 0) " · ${task.recoveryAttempts} recoveries" else ""}",
                    color = TextSecondary,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                )
                // Context, compaction and review status (Part 16)
                val contextLine = buildString {
                    append("Ctx ~${task.contextEstimateTokens} tok")
                    if (task.contextCompactionCount > 0) append(" · ${task.contextCompactionCount} compaction")
                    if (task.lastContextBudgetSource.isNotBlank()) append(" · ${task.lastContextBudgetSource}")
                    append(" · ${if (task.sceneModel.hasAcceptedBackground) "bg locked" else "bg open"}")
                    append(" · ${task.sceneModel.objects.size} objects")
                }
                Text(
                    text = contextLine,
                    color = TextSecondary,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                )
            }

            // Director Status, Checkpoints, Continuity & Recovery Strip
            val dir = state.directorSummary
            if (dir != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = when {
                        dir.hasUnfinishedResume -> OnionPrevBlue.copy(alpha = 0.14f)
                        dir.continuityDefectCount > 0 -> Color(0xFFFFD166).copy(alpha = 0.12f)
                        dir.isAccepted -> StudioSuccess.copy(alpha = 0.14f)
                        else -> StudioSurfaceHighest
                    },
                    border = BorderStroke(
                        1.dp,
                        when {
                            dir.hasUnfinishedResume -> OnionPrevBlue.copy(alpha = 0.5f)
                            dir.continuityDefectCount > 0 -> Color(0xFFFFD166).copy(alpha = 0.55f)
                            dir.isAccepted -> StudioSuccess.copy(alpha = 0.55f)
                            else -> StudioOutline
                        },
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("ai_director_status_strip"),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (dir.hasUnfinishedResume) "Resume Ready · ${dir.overallStatusLabel}" else "Director · ${dir.overallStatusLabel}",
                                color = when {
                                    dir.hasUnfinishedResume -> OnionPrevBlue
                                    dir.continuityDefectCount > 0 -> Color(0xFFFFD166)
                                    dir.isAccepted -> StudioSuccess
                                    else -> TextPrimary
                                },
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${dir.checkpointCount} cp · ${dir.aiLayerCount}L" + if (dir.taggedElementCount > 0) " · ${dir.taggedElementCount} tag" else "",
                                color = TextSecondary,
                                fontFamily = MonoFontFamily,
                                fontSize = 9.5.sp,
                            )
                        }
                        if (dir.continuityDefectCount > 0) {
                            Text(
                                text = "${dir.continuityDefectCount} continuity issue(s): ${dir.continuityHighlights.joinToString("; ")}",
                                color = Color(0xFFFFD166),
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (dir.hasUnfinishedResume) {
                            Text(
                                text = "Project reopened with saved checkpoints. Tap Resume to continue without duplicating layers.",
                                color = TextSecondary,
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                            )
                        }
                    }
                }
            }

            // Live Vision thumbnail + last observation
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                val visionBmp = remember(state.latestVisionPath, task.iterationCount) {
                    state.latestVisionPath?.let { runCatching { BitmapFactory.decodeFile(it) }.getOrNull() }
                }
                if (visionBmp != null) {
                    Box(
                        modifier = Modifier
                            .size(82.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black),
                    ) {
                        Image(
                            bitmap = visionBmp.asImageBitmap(),
                            contentDescription = "Latest canvas view seen by AI Artist",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize(),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(3.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.Black.copy(alpha = 0.72f))
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                Icon(Icons.Rounded.Visibility, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(9.dp))
                                Text(task.lastInspectionLabel, color = Color.White, fontSize = 8.sp, maxLines = 1)
                            }
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(task.lastOperation, color = OnionPrevBlue, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    if (task.lastCritique.isNotBlank()) {
                        Text(task.lastCritique, color = TextSecondary, fontSize = 11.sp, lineHeight = 14.5.sp)
                    }
                }
            }

            // Real-state progress readout for multi-frame animation tasks
            if (task.lastProgressLabel.isNotBlank() || task.animationTasks.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    if (task.lastProgressLabel.isNotBlank()) {
                        Text(
                            text = task.lastProgressLabel,
                            color = OnionPrevBlue,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (task.lastReconciliationSummary.isNotBlank()) {
                        Text(
                            text = task.lastReconciliationSummary,
                            color = Color(0xFFFFD166),
                            fontSize = 10.sp,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    task.animationTasks.take(5).forEach { comp ->
                        val cTint = when (comp.status) {
                            AnimationTaskStatus.COMPLETED -> StudioSuccess
                            AnimationTaskStatus.IN_PROGRESS -> BrandPink
                            AnimationTaskStatus.NEEDS_REVIEW -> Color(0xFFFFD166)
                            AnimationTaskStatus.BLOCKED -> StudioError
                            AnimationTaskStatus.NOT_STARTED -> TextSecondary
                        }
                        val idHint = if (comp.layerId.isNotBlank()) " #${comp.layerId.take(4)}" else ""
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "${comp.layerName.ifBlank { comp.title }}$idHint",
                                color = TextPrimary,
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${comp.completedFrameCount}/${comp.totalPlannedFrames}F · ${comp.status.label}",
                                color = cTint,
                                fontFamily = MonoFontFamily,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            // Stage checklist (tappable for manual review / override on any non-terminal stage)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                task.stages.forEach { st ->
                    val (icon, tint) = when (st.status) {
                        ArtistStageStatus.COMPLETED -> Icons.Rounded.CheckCircle to StudioSuccess
                        ArtistStageStatus.SKIPPED -> Icons.Rounded.SkipNext to TextSecondary
                        ArtistStageStatus.IN_PROGRESS -> Icons.Rounded.Brush to BrandPink
                        ArtistStageStatus.NEEDS_REVISION -> Icons.Rounded.WarningAmber to Color(0xFFFFD166)
                        ArtistStageStatus.NEEDS_MANUAL_REVIEW -> Icons.Rounded.ErrorOutline to StudioError
                        ArtistStageStatus.FAILED -> Icons.Rounded.ErrorOutline to StudioError
                        else -> Icons.Rounded.RadioButtonUnchecked to TextSecondary
                    }
                    val isTerminal = st.status == ArtistStageStatus.COMPLETED || st.status == ArtistStageStatus.SKIPPED
                    val isSelected = selectedReviewStageId == st.id
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (isSelected) tint.copy(alpha = 0.14f) else Color.Transparent,
                        border = if (isSelected) BorderStroke(1.dp, tint.copy(alpha = 0.45f)) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(enabled = !isTerminal) {
                                selectedReviewStageId = if (selectedReviewStageId == st.id) null else st.id
                            }
                            .testTag("ai_stage_row_${st.id}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Icon(icon, contentDescription = st.status.label, tint = tint, modifier = Modifier.size(15.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = st.title,
                                    color = if (st.status == ArtistStageStatus.PENDING) TextSecondary else TextPrimary,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val meta = buildString {
                                    append(st.targetLayerName.ifBlank { st.layerRole.label })
                                    if (st.lastQcScore != null) append(" · QC ${st.lastQcScore}")
                                    if (st.attempts > 0) append(" · ${st.attempts}/${st.maxAttempts}")
                                }
                                Text(
                                    text = meta,
                                    color = TextSecondary,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 9.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = st.status.label,
                                color = tint,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            // Stage Review & Manual Override card (auto-shown when blocked/review/paused, or for tapped stage)
            val reviewStage = remember(task.stages, task.activeStageIndex, task.isPaused, task.isStopped, task.isCompleted, selectedReviewStageId) {
                when {
                    task.isCompleted -> null
                    selectedReviewStageId != null -> task.stages.firstOrNull {
                        it.id == selectedReviewStageId &&
                            it.status != ArtistStageStatus.COMPLETED &&
                            it.status != ArtistStageStatus.SKIPPED
                    }
                    else -> task.stages.firstOrNull {
                        it.status == ArtistStageStatus.NEEDS_MANUAL_REVIEW || it.status == ArtistStageStatus.FAILED
                    } ?: task.currentStage?.takeIf {
                        it.status != ArtistStageStatus.COMPLETED &&
                            it.status != ArtistStageStatus.SKIPPED &&
                            (it.status == ArtistStageStatus.NEEDS_REVISION || !state.isRunning || task.isPaused || task.isStopped)
                    }
                }
            }
            if (reviewStage != null) {
                AiStageReviewCard(
                    stage = reviewStage,
                    availableLayers = availableLayers,
                    onAcceptStage = {
                        selectedReviewStageId = null
                        onAcceptStage(reviewStage.id)
                    },
                    onSkipStage = {
                        selectedReviewStageId = null
                        onSkipStage(reviewStage.id)
                    },
                    onReassignLayer = { existingId, newName ->
                        selectedReviewStageId = null
                        onReassignStageLayer(reviewStage.id, existingId, newName)
                    },
                )
            }

            // Last error if any
            if (!task.lastError.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = StudioError.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, StudioError.copy(alpha = 0.55f)),
                ) {
                    Text(task.lastError, color = TextPrimary, fontSize = 11.sp, modifier = Modifier.padding(8.dp))
                }
            }

            // Prominent Retry / Exact Resume button when blocked, retry-limited, or stopped
            val needsExactResume = !state.isRunning && !task.isCompleted && (
                task.isStopped ||
                    task.isPaused ||
                    state.directorSummary?.overallStatusLabel?.equals("Blocked", ignoreCase = true) == true ||
                    task.stages.any { it.status == ArtistStageStatus.NEEDS_MANUAL_REVIEW || it.status == ArtistStageStatus.FAILED }
                )
            if (needsExactResume) {
                Button(
                    onClick = onRetryResume,
                    colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ai_artist_retry_resume_btn"),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Retry & Continue (${task.progressPercent}%)",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            // Control buttons: Pause/Resume | Stop | Undo Stage
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!task.isCompleted && !task.isStopped) {
                    OutlinedButton(
                        onClick = if (needsExactResume) onRetryResume else onPauseToggle,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("ai_artist_pause_btn"),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(if (task.isPaused || !state.isRunning) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (task.isPaused || !state.isRunning) "Resume" else "Pause", color = OnionPrevBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onStop,
                        modifier = Modifier.weight(0.9f).height(48.dp).testTag("ai_artist_stop_btn"),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, tint = StudioError, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stop", color = StudioError, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(
                    onClick = onUndoLastStage,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("ai_artist_undo_btn"),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Undo Step", color = TextPrimary, fontSize = 11.5.sp)
                }
            }

            // Safe 2-tap Rollback AI Task (strictly preserves user-authored layers & drawings)
            if (state.directorSummary?.canRollback == true) {
                if (confirmRollback) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = StudioError.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, StudioError.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth().testTag("ai_director_rollback_confirm"),
                    ) {
                        Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "Remove only AI-created layers/strokes for this task? Your own artwork stays untouched.",
                                color = TextPrimary,
                                fontSize = 10.5.sp,
                                lineHeight = 14.sp,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { confirmRollback = false },
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("ai_director_rollback_cancel"),
                                    shape = RoundedCornerShape(10.dp),
                                ) { Text("Keep", color = TextPrimary, fontSize = 11.5.sp) }
                                Button(
                                    onClick = {
                                        confirmRollback = false
                                        onRollbackAiTask()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = StudioError),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("ai_director_rollback_execute"),
                                    shape = RoundedCornerShape(10.dp),
                                ) { Text("Rollback AI", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.5.sp) }
                            }
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = { confirmRollback = true },
                        border = BorderStroke(1.dp, StudioError.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ai_director_rollback_btn"),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, tint = StudioError, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Rollback AI Task (Preserve User Art)", color = StudioError, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Live steering composer while running or refining
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = steerInput,
                    onValueChange = { steerInput = it },
                    placeholder = { Text("Steer artist (e.g. make cape longer, glow sword)", color = TextSecondary, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OnionPrevBlue,
                        unfocusedBorderColor = StudioOutline,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                    modifier = Modifier.weight(1f).testTag("ai_artist_steer_input"),
                )
                IconButton(
                    onClick = {
                        val note = steerInput.trim()
                        if (note.isNotEmpty()) {
                            onSendSteering(note)
                            steerInput = ""
                        }
                    },
                    enabled = steerInput.isNotBlank(),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (steerInput.isNotBlank()) OnionPrevBlue else StudioSurfaceHighest)
                        .testTag("ai_artist_steer_send"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send instruction to AI Artist", tint = if (steerInput.isNotBlank()) Color(0xFF06131C) else TextSecondary, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
