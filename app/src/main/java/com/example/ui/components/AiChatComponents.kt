package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.ai.AiQuestionCardData
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ai.AiChatMode
import com.example.ai.AiImageModelOption
import com.example.ai.AiLongTermMemory
import com.example.ai.AiPlanCardData
import com.example.ai.AiStudioModelOption
import com.example.ai.AiToolCallBlockItem
import com.example.ai.AiToolCallStatus
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.StudioSurfaceHighest
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

/**
 * Prominent Plan | Draw segmented tab switch with mode helper caption.
 */
@Composable
fun AiModeSegmentedTabs(
    activeMode: AiChatMode,
    onSelectMode: (AiChatMode) -> Unit,
    modifier: Modifier = Modifier,
    showSubtitle: Boolean = true,
    /** Compact variant for dense strips: smaller hit targets, no outer border. */
    compact: Boolean = false,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(9.dp),
            color = if (compact) Color.Transparent else StudioSurfaceHigh,
            border = if (compact) null else BorderStroke(1.dp, StudioOutline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(if (compact) 1.dp else 2.dp),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 2.dp),
            ) {
                AiChatMode.entries.forEach { mode ->
                    val selected = activeMode == mode
                    val accent = if (mode == AiChatMode.PLAN) OnionPrevBlue else BrandPink
                    val bgColor by animateColorAsState(
                        targetValue = if (selected) StudioSurfaceHighest else Color.Transparent,
                        label = "ai_mode_bg",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .height(if (compact) 26.dp else 32.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(bgColor)
                            .then(
                                if (selected) Modifier.border(1.dp, StudioOutline, RoundedCornerShape(7.dp)) else Modifier
                            )
                            .clickable { onSelectMode(mode) }
                            .testTag("ai_mode_tab_${mode.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = if (compact) 4.dp else 6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (compact) 4.dp else 5.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) accent else Color.Transparent),
                            )
                            Spacer(Modifier.width(if (compact) 3.dp else 4.dp))
                            Text(
                                text = mode.label,
                                color = if (selected) TextPrimary else TextSecondary,
                                fontSize = if (compact) 10.5.sp else 11.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        if (showSubtitle) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = if (activeMode == AiChatMode.PLAN) Icons.Rounded.Visibility else Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text = activeMode.subtitle,
                    color = TextSecondary,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Subtle collapsible reasoning line showing what the agent checked and decided BEFORE calling tools.
 */
@Composable
fun AiThoughtStrip(
    thought: String,
    modifier: Modifier = Modifier,
) {
    if (thought.isBlank()) return
    var expanded by remember(thought) { mutableStateOf(false) }
    val firstLine = remember(thought) {
        thought.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(StudioSurface.copy(alpha = 0.72f))
            .border(1.dp, StudioOutline.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            .minimumInteractiveComponentSize()
            .clickable { expanded = !expanded }
            .animateContentSize()
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .testTag("ai_thought_strip"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Lightbulb,
                contentDescription = null,
                tint = OnionPrevBlue.copy(alpha = 0.85f),
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = if (expanded) "Reasoning" else firstLine.ifBlank { "Reasoning" },
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = if (expanded) 1 else 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Collapse reasoning" else "Expand reasoning",
                tint = TextSecondary.copy(alpha = 0.75f),
                modifier = Modifier.size(15.dp),
            )
        }
        if (expanded) {
            Text(
                text = thought,
                color = TextSecondary.copy(alpha = 0.92f),
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
            )
        }
    }
}

/**
 * Expandable tool-call execution block rendered directly inside assistant chat bubbles.
 * Lets users inspect every tool the AI called, its status, 1-line summary, and detail rows.
 */
@Composable
fun AiToolCallsBlockCard(
    blocks: List<AiToolCallBlockItem>,
    initiallyExpanded: Boolean = true,
    modifier: Modifier = Modifier,
) {
    if (blocks.isEmpty()) return
    var expanded by remember(blocks.size) { mutableStateOf(initiallyExpanded || blocks.any { it.status == AiToolCallStatus.ERROR || it.status == AiToolCallStatus.RUNNING }) }
    val doneCount = blocks.count { it.status == AiToolCallStatus.DONE }
    val errCount = blocks.count { it.status == AiToolCallStatus.ERROR }
    val runCount = blocks.count { it.status == AiToolCallStatus.RUNNING }

    val accent = when {
        errCount > 0 -> StudioError
        runCount > 0 -> OnionPrevBlue
        else -> StudioSuccess
    }
    val summaryChip = buildString {
        append("${blocks.size} ${if (blocks.size == 1) "tool" else "tools"}")
        if (runCount > 0) append(" · running")
        else if (errCount > 0) append(" · $errCount err")
        else append(" · $doneCount done")
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioOutline),
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .testTag("ai_tool_calls_block"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (runCount > 0) {
                    CircularProgressIndicator(
                        color = OnionPrevBlue,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(15.dp),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Build, contentDescription = null, tint = accent, modifier = Modifier.size(13.dp))
                    }
                }
                Text(
                    text = summaryChip,
                    color = TextPrimary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = MonoFontFamily,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse tool calls" else "Expand tool calls",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    HorizontalDivider(color = StudioOutline.copy(alpha = 0.6f))
                    Spacer(Modifier.height(2.dp))
                    blocks.forEach { item ->
                        AiSingleToolRow(item)
                    }
                }
            }
        }
    }
}

@Composable
private fun AiSingleToolRow(item: AiToolCallBlockItem) {
    var showDetails by remember(item.id) { mutableStateOf(item.status == AiToolCallStatus.ERROR) }
    val statusColor = when (item.status) {
        AiToolCallStatus.DONE -> StudioSuccess
        AiToolCallStatus.RUNNING -> OnionPrevBlue
        AiToolCallStatus.SKIPPED -> Color(0xFFFFD166)
        AiToolCallStatus.ERROR -> StudioError
    }
    val hasDetails = item.detailLines.isNotEmpty()
    val statusBadge = when (item.status) {
        AiToolCallStatus.DONE -> "OK"
        AiToolCallStatus.RUNNING -> "RUN"
        AiToolCallStatus.SKIPPED -> "SKIP"
        AiToolCallStatus.ERROR -> "ERR"
    }
    val durationLabel = remember(item.durationMs) {
        when {
            item.durationMs <= 0L -> null
            item.durationMs < 1000L -> "${item.durationMs}ms"
            else -> "${"%.1f".format(item.durationMs / 1000f)}s"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(StudioSurfaceHigh)
            .border(1.dp, StudioOutline.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
            .then(
                if (hasDetails) Modifier.clickable { showDetails = !showDetails } else Modifier
            )
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            when (item.status) {
                AiToolCallStatus.RUNNING -> CircularProgressIndicator(color = statusColor, strokeWidth = 2.dp, modifier = Modifier.size(13.dp))
                AiToolCallStatus.DONE -> Icon(Icons.Rounded.CheckCircle, contentDescription = "Done", tint = statusColor, modifier = Modifier.size(14.dp))
                AiToolCallStatus.SKIPPED -> Icon(Icons.Rounded.SkipNext, contentDescription = "Skipped", tint = statusColor, modifier = Modifier.size(14.dp))
                AiToolCallStatus.ERROR -> Icon(Icons.Rounded.ErrorOutline, contentDescription = "Error", tint = statusColor, modifier = Modifier.size(14.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = item.displayTitle,
                        color = TextPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = StudioSurfaceHighest,
                    ) {
                        Text(
                            text = item.category,
                            color = TextSecondary,
                            fontSize = 8.5.sp,
                            fontFamily = MonoFontFamily,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = statusColor.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = statusBadge,
                            color = statusColor,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = MonoFontFamily,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                    if (durationLabel != null) {
                        Text(
                            text = durationLabel,
                            color = TextSecondary.copy(alpha = 0.8f),
                            fontSize = 9.sp,
                            fontFamily = MonoFontFamily,
                        )
                    }
                }
                if (item.summary.isNotBlank()) {
                    Text(
                        text = item.summary,
                        color = TextSecondary,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        maxLines = if (showDetails) 4 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (hasDetails) {
                Icon(
                    imageVector = if (showDetails) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = "Details",
                    tint = TextSecondary,
                    modifier = Modifier.size(15.dp),
                )
            }
        }

        AnimatedVisibility(visible = showDetails && hasDetails) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(StudioSurface)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                item.detailLines.forEach { line ->
                    Text(
                        text = "• $line",
                        color = TextSecondary,
                        fontSize = 10.sp,
                        fontFamily = MonoFontFamily,
                        lineHeight = 13.sp,
                    )
                }
            }
        }
    }
}

/**
 * Interactive Plan Card showing existing canvas check, stages, palette swatches,
 * and an actionable button to execute the plan in Draw mode.
 */
@Composable
fun AiPlanCardView(
    plan: AiPlanCardData,
    isBusy: Boolean,
    onExecutePlan: (AiPlanCardData) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = if (plan.isPreFlightForDraw) BrandPink else OnionPrevBlue
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioOutline),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ai_plan_card"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = accent.copy(alpha = 0.18f),
                ) {
                    Text(
                        text = if (plan.isPreFlightForDraw) "PRE-FLIGHT PLAN" else "ACTION PLAN",
                        color = accent,
                        fontFamily = MonoFontFamily,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                if (plan.steps.isNotEmpty()) {
                    Text(
                        text = "${plan.steps.size} stages",
                        color = TextSecondary,
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                    )
                }
            }

            Text(
                text = plan.objective,
                color = TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 17.sp,
            )

            if (plan.existingContextCheck.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioSurfaceHigh)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Layers, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(14.dp))
                    Text(
                        text = "Canvas check: ${plan.existingContextCheck}",
                        color = TextSecondary,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                    )
                }
            }

            if (plan.paletteHexes.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Palette", color = TextSecondary, fontSize = 10.sp, fontFamily = MonoFontFamily)
                    plan.paletteHexes.take(6).forEach { hex ->
                        val parsed = runCatching {
                            Color(android.graphics.Color.parseColor(hex))
                        }.getOrNull()
                        if (parsed != null) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(parsed)
                                    .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape),
                            )
                        }
                    }
                }
            }

            if (plan.steps.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    plan.steps.forEach { step ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(StudioSurfaceHigh.copy(alpha = if (step.alreadyExists) 0.5f else 1f))
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(19.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (step.alreadyExists) StudioSuccess.copy(alpha = 0.2f) else accent.copy(alpha = 0.2f)
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (step.alreadyExists) "✓" else "${step.index}",
                                    color = if (step.alreadyExists) StudioSuccess else accent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Text(
                                        text = step.title,
                                        color = TextPrimary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (step.alreadyExists) {
                                        Text("reused", color = StudioSuccess, fontSize = 9.sp, fontFamily = MonoFontFamily)
                                    } else if (step.targetLayer.isNotBlank()) {
                                        Text(step.targetLayer, color = TextSecondary, fontSize = 9.sp, fontFamily = MonoFontFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                if (step.goal.isNotBlank()) {
                                    Text(
                                        text = step.goal,
                                        color = TextSecondary,
                                        fontSize = 10.5.sp,
                                        lineHeight = 14.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (plan.risksOrQuestions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    plan.risksOrQuestions.forEach { q ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = Color(0xFFFFD166), modifier = Modifier.size(13.dp))
                            Text(q, color = Color(0xFFFFE599), fontSize = 10.5.sp, lineHeight = 14.sp)
                        }
                    }
                }
            }

            if (!plan.isPreFlightForDraw) {
                Button(
                    onClick = { onExecutePlan(plan) },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = TextPrimary),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("ai_execute_plan_btn"),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = StudioSurface, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (plan.isExecuted) "Run Plan Again in Draw Mode" else "Start Drawing This Plan",
                        color = StudioSurface,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                    )
                }
            }
        }
    }
}

/**
 * Actionable error bubble with Retry and Compact & Retry buttons.
 */
@Composable
fun AiErrorActionRow(
    isMaxTokenError: Boolean,
    canRetry: Boolean,
    onRetry: () -> Unit,
    onCompactAndRetry: () -> Unit,
) {
    if (!canRetry && !isMaxTokenError) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (isMaxTokenError) {
            Button(
                onClick = onCompactAndRetry,
                colors = ButtonDefaults.buttonColors(containerColor = OnionPrevBlue),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .weight(1.2f)
                    .heightIn(min = 48.dp)
                    .testTag("ai_compact_retry_btn"),
            ) {
                Icon(Icons.Rounded.Compress, contentDescription = null, tint = Color(0xFF06131C), modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Compact & Retry", color = Color(0xFF06131C), fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
            }
        }
        if (canRetry) {
            OutlinedButton(
                onClick = onRetry,
                border = BorderStroke(1.dp, StudioOutline),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("ai_retry_btn"),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Retry", color = TextPrimary, fontSize = 11.5.sp)
            }
        }
    }
}

/**
 * Dialog allowing the user to pick both their reasoning/vision model and image/clip model.
 */
@Composable
fun AiModelPickerDialog(
    selectedModel: AiStudioModelOption,
    selectedImageModel: AiImageModelOption,
    onSelectModel: (AiStudioModelOption) -> Unit,
    onSelectImageModel: (AiImageModelOption) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth(0.92f)
                .testTag("ai_model_picker_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Select AI Models", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Choose speed vs quality for planning, drawing & images", color = TextSecondary, fontSize = 11.5.sp)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                Text(
                    text = "REASONING, VISION & DRAWING MODEL",
                    color = OnionPrevBlue,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
                AiStudioModelOption.entries.forEach { option ->
                    val chosen = option == selectedModel
                    ModelOptionCard(
                        title = option.displayName,
                        badge = option.badge,
                        description = option.description,
                        meta = "${option.modelId} · ${option.maxOutputTokens / 1024}K out",
                        selected = chosen,
                        accent = BrandPink,
                        testTag = "ai_select_model_${option.name.lowercase()}",
                        onClick = { onSelectModel(option) },
                    )
                }

                HorizontalDivider(color = StudioOutline)

                Text(
                    text = "IMAGE & ANIMATION CLIP MODEL",
                    color = BrandPink,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
                AiImageModelOption.entries.forEach { option ->
                    val chosen = option == selectedImageModel
                    ModelOptionCard(
                        title = option.displayName,
                        badge = option.badge,
                        description = option.description,
                        meta = option.modelId,
                        selected = chosen,
                        accent = OnionPrevBlue,
                        testTag = "ai_select_img_model_${option.name.lowercase()}",
                        onClick = { onSelectImageModel(option) },
                    )
                }

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text("Done", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ModelOptionCard(
    title: String,
    badge: String,
    description: String,
    meta: String,
    selected: Boolean,
    accent: Color,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(13.dp),
        color = if (selected) accent.copy(alpha = 0.14f) else StudioSurfaceHigh,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) accent else StudioOutline),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = accent.copy(alpha = 0.22f),
                    ) {
                        Text(
                            text = badge,
                            color = accent,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
                Text(description, color = TextSecondary, fontSize = 11.sp, lineHeight = 14.5.sp)
                Text(meta, color = TextSecondary.copy(alpha = 0.78f), fontSize = 9.5.sp, fontFamily = MonoFontFamily)
            }
            if (selected) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = accent, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/**
 * Inspectable persistent Studio Memory sheet showing achieved milestones, next steps,
 * style & palette, preferences, decisions, open issues, and Compact / Clear actions.
 */
@Composable
fun AiMemorySheetDialog(
    memory: AiLongTermMemory,
    estimatedTokens: Int,
    onCompactNow: () -> Unit,
    onClearMemory: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth(0.92f)
                .testTag("ai_memory_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Memory, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(22.dp))
                        Column {
                            Text("Studio AI Memory", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = "~$estimatedTokens tok · ${memory.compactionCount} auto-compactions",
                                color = TextSecondary,
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                if (!memory.hasContent) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StudioSurfaceHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "No long-term memories yet. As you plan and draw, I automatically remember what's achieved, your style/palette, key decisions, and what comes next — and compact older turns to stay under token limits.",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                } else {
                    if (memory.compactedSummary.isNotBlank()) {
                        MemoryBucketCard("ROLLING SUMMARY", listOf(memory.compactedSummary), OnionPrevBlue)
                    }
                    if (memory.achievedItems.isNotEmpty()) {
                        MemoryBucketCard("ACHIEVED SO FAR", memory.achievedItems, StudioSuccess)
                    }
                    if (memory.nextSteps.isNotEmpty()) {
                        MemoryBucketCard("WHAT'S NEXT", memory.nextSteps, BrandPink)
                    }
                    if (memory.styleAndPaletteFacts.isNotEmpty()) {
                        MemoryBucketCard("STYLE & PALETTE", memory.styleAndPaletteFacts, Color(0xFFFFD166))
                    }
                    if (memory.userPreferences.isNotEmpty()) {
                        MemoryBucketCard("USER PREFERENCES", memory.userPreferences, OnionPrevBlue)
                    }
                    if (memory.keyDecisions.isNotEmpty()) {
                        MemoryBucketCard("KEY DECISIONS", memory.keyDecisions, TextPrimary)
                    }
                    if (memory.openIssues.isNotEmpty()) {
                        MemoryBucketCard("OPEN ISSUES", memory.openIssues, StudioError)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onCompactNow,
                        colors = ButtonDefaults.buttonColors(containerColor = OnionPrevBlue),
                        shape = RoundedCornerShape(11.dp),
                        modifier = Modifier
                            .weight(1.2f)
                            .heightIn(min = 48.dp)
                            .testTag("ai_compact_memory_now_btn"),
                    ) {
                        Icon(Icons.Rounded.Compress, contentDescription = null, tint = Color(0xFF06131C), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Compact Now", color = Color(0xFF06131C), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onClearMemory,
                        border = BorderStroke(1.dp, StudioError.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(11.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("ai_clear_memory_btn"),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = StudioError, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear", color = StudioError, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryBucketCard(
    title: String,
    items: List<String>,
    accent: Color,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = StudioSurfaceHigh,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                color = accent,
                fontFamily = MonoFontFamily,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
            )
            items.forEach { item ->
                Text(
                    text = "• $item",
                    color = TextPrimary,
                    fontSize = 11.5.sp,
                    lineHeight = 15.5.sp,
                )
            }
        }
    }
}

/**
 * Interactive clarifying question card rendered inside the agent chat stream so the user
 * can tap an option (e.g., Anime vs Cartoon) or write a custom preference to continue.
 */
@Composable
fun AiQuestionCardView(
    question: AiQuestionCardData,
    isBusy: Boolean,
    onSelectOption: (String) -> Unit,
) {
    var customAnswer by remember(question.id) { mutableStateOf("") }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = StudioSurfaceHigh,
        border = BorderStroke(
            1.dp,
            if (question.isAnswered) StudioOutlineSubtle else OnionPrevBlue.copy(alpha = 0.55f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_question_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Icon(
                    imageVector = if (question.isAnswered) Icons.Rounded.CheckCircle else Icons.Rounded.HelpOutline,
                    contentDescription = null,
                    tint = if (question.isAnswered) StudioSuccess else OnionPrevBlue,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = question.title.uppercase(),
                    color = if (question.isAnswered) StudioSuccess else OnionPrevBlue,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = MonoFontFamily,
                )
            }

            Text(
                text = question.question,
                color = TextPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 19.sp,
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                question.options.forEachIndexed { idx, opt ->
                    val chosen = question.isAnswered && question.selectedOption == opt
                    Surface(
                        onClick = { if (!question.isAnswered && !isBusy) onSelectOption(opt) },
                        enabled = !question.isAnswered && !isBusy,
                        shape = RoundedCornerShape(10.dp),
                        color = when {
                            chosen -> OnionPrevBlue.copy(alpha = 0.18f)
                            question.isAnswered -> StudioSurface
                            else -> StudioSurface
                        },
                        border = BorderStroke(
                            width = if (chosen) 1.5.dp else 1.dp,
                            color = if (chosen) OnionPrevBlue else StudioOutline,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("ai_question_option_$idx"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = opt,
                                color = if (question.isAnswered && !chosen) TextTertiary else TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                            if (chosen) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Selected option",
                                    tint = OnionPrevBlue,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (!question.isAnswered && question.allowCustom) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedTextField(
                        value = customAnswer,
                        onValueChange = { customAnswer = it },
                        placeholder = {
                            Text("Or write your own preference…", color = TextTertiary, fontSize = 12.sp)
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = OnionPrevBlue,
                            unfocusedBorderColor = StudioOutline,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = StudioSurface,
                            unfocusedContainerColor = StudioSurface,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_question_custom_input"),
                    )
                    IconButton(
                        onClick = {
                            val clean = customAnswer.trim()
                            if (clean.isNotEmpty() && !isBusy) {
                                onSelectOption(clean)
                            }
                        },
                        enabled = customAnswer.isNotBlank() && !isBusy,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("ai_question_custom_send"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send custom answer",
                            tint = if (customAnswer.isNotBlank() && !isBusy) OnionPrevBlue else TextTertiary,
                        )
                    }
                }
            } else if (question.isAnswered && !question.selectedOption.isNullOrBlank()) {
                Text(
                    text = "Answered: ${question.selectedOption}",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontFamily = MonoFontFamily,
                )
            }
        }
    }
}

