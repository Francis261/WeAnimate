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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ai.AI_QUICK_TOOL_PROMPTS
import com.example.ai.AiChatMessage
import com.example.ai.AiChatRole
import com.example.ai.AiToolExecutionBadge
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

@Composable
fun AiStudioChatDialog(
    projectTitle: String,
    frameCount: Int,
    currentFrameIndex: Int,
    layerCount: Int,
    fps: Int,
    messages: List<AiChatMessage>,
    isThinking: Boolean,
    thinkingLabel: String,
    onSendMessage: (prompt: String, attachFrame: Boolean) -> Unit,
    onSetImageAsBgLayer: (filePath: String) -> Unit,
    onExportVideoNow: () -> Unit,
    onPreviewLoopNow: () -> Unit,
    onClearChat: () -> Unit,
    onGenerateAnimatic: (premise: String, sceneCount: Int, generateBgs: Boolean) -> Unit = { _, _, _ -> },
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.90f)
                .testTag("ai_chat_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
        ) {
            AiDirectorChatPanel(
                projectTitle = projectTitle,
                frameCount = frameCount,
                currentFrameIndex = currentFrameIndex,
                layerCount = layerCount,
                fps = fps,
                messages = messages,
                isThinking = isThinking,
                thinkingLabel = thinkingLabel,
                onSendMessage = onSendMessage,
                onSetImageAsBgLayer = onSetImageAsBgLayer,
                onExportVideoNow = onExportVideoNow,
                onPreviewLoopNow = onPreviewLoopNow,
                onClearChat = onClearChat,
                onGenerateAnimatic = onGenerateAnimatic,
                onClose = onDismiss,
                isDocked = false,
            )
        }
    }
}

@Composable
fun AiDirectorChatPanel(
    projectTitle: String,
    frameCount: Int,
    currentFrameIndex: Int,
    layerCount: Int,
    fps: Int,
    messages: List<AiChatMessage>,
    isThinking: Boolean,
    thinkingLabel: String,
    onSendMessage: (prompt: String, attachFrame: Boolean) -> Unit,
    onSetImageAsBgLayer: (filePath: String) -> Unit,
    onExportVideoNow: () -> Unit,
    onPreviewLoopNow: () -> Unit,
    onClearChat: () -> Unit,
    onGenerateAnimatic: (premise: String, sceneCount: Int, generateBgs: Boolean) -> Unit = { _, _, _ -> },
    onClose: (() -> Unit)? = null,
    isDocked: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var inputText by remember { mutableStateOf("") }
    var attachFrame by remember { mutableStateOf(false) }
    var showAnimaticBuilder by remember { mutableStateOf(false) }
    var animaticPremise by remember { mutableStateOf("") }
    var animaticScenes by remember { mutableStateOf(3) }
    var animaticGenBgs by remember { mutableStateOf(true) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, isThinking) {
        val target = (messages.size + if (isThinking) 1 else 0).coerceAtLeast(1) - 1
        if (target >= 0) {
            listState.animateScrollToItem(target)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioSurfaceHigh)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(BrandPink.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = BrandPink, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "AI Director & Tools",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "$projectTitle · F${currentFrameIndex + 1}/$frameCount · ${layerCount}L · ${fps}fps",
                                color = TextSecondary,
                                fontFamily = MonoFontFamily,
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (messages.isNotEmpty()) {
                            IconButton(onClick = onClearChat, modifier = Modifier.testTag("ai_chat_clear")) {
                                Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear chat", tint = TextSecondary)
                            }
                        }
                        if (onClose != null) {
                            IconButton(onClick = onClose, modifier = Modifier.testTag("ai_chat_close")) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                            }
                        }
                    }
                }

                // Expandable Script-to-Multi-Scene Animatic builder
                if (showAnimaticBuilder) {
                    Surface(
                        color = StudioSurfaceHigh,
                        border = BorderStroke(1.dp, OnionPrevBlue.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Script → Multi-Scene Animatic", color = OnionPrevBlue, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                Text(
                                    text = "$animaticScenes scenes",
                                    color = TextSecondary,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                )
                            }
                            OutlinedTextField(
                                value = animaticPremise,
                                onValueChange = { animaticPremise = it.take(180) },
                                placeholder = { Text("e.g. A stray robot finds a glowing flower in the rain", color = TextSecondary, fontSize = 12.sp) },
                                singleLine = false,
                                maxLines = 2,
                                modifier = Modifier.fillMaxWidth().testTag("animatic_premise_input"),
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = OnionPrevBlue,
                                    unfocusedBorderColor = StudioOutline,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary,
                                ),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                listOf(2, 3, 4).forEach { count ->
                                    Surface(
                                        onClick = { animaticScenes = count },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (animaticScenes == count) OnionPrevBlue.copy(alpha = 0.22f) else StudioSurfaceHighest,
                                        border = BorderStroke(1.dp, if (animaticScenes == count) OnionPrevBlue else StudioOutline),
                                    ) {
                                        Text("${count}S", color = if (animaticScenes == count) OnionPrevBlue else TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                    }
                                }
                                Surface(
                                    onClick = { animaticGenBgs = !animaticGenBgs },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (animaticGenBgs) BrandPink.copy(alpha = 0.2f) else StudioSurfaceHighest,
                                    border = BorderStroke(1.dp, if (animaticGenBgs) BrandPink else StudioOutline),
                                ) {
                                    Text(if (animaticGenBgs) "AI BG: ON" else "AI BG: OFF", color = if (animaticGenBgs) BrandPink else TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
                                }
                                Spacer(Modifier.weight(1f))
                                Button(
                                    onClick = {
                                        val p = animaticPremise.trim()
                                        if (p.isNotEmpty() && !isThinking) {
                                            onGenerateAnimatic(p, animaticScenes, animaticGenBgs)
                                            showAnimaticBuilder = false
                                            animaticPremise = ""
                                        }
                                    },
                                    enabled = animaticPremise.isNotBlank() && !isThinking,
                                    colors = ButtonDefaults.buttonColors(containerColor = OnionPrevBlue),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("generate_animatic_btn"),
                                ) {
                                    Text("Build", color = Color(0xFF06131C), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                // Chat stream
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (messages.isEmpty()) {
                        item(key = "welcome_card") {
                            AiWelcomeCard(
                                onPickPrompt = { prompt, withFrame ->
                                    if (isThinking) return@AiWelcomeCard
                                    attachFrame = withFrame
                                    inputText = prompt
                                },
                            )
                        }
                    }

                    items(messages, key = { it.id }) { msg ->
                        AiMessageBubble(
                            message = msg,
                            onSetImageAsBgLayer = onSetImageAsBgLayer,
                            onExportVideoNow = onExportVideoNow,
                            onPreviewLoopNow = onPreviewLoopNow,
                        )
                    }

                    if (isThinking) {
                        item(key = "thinking_bubble") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = StudioSurfaceHigh,
                                border = BorderStroke(1.dp, BrandPink.copy(alpha = 0.4f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    CircularProgressIndicator(
                                        color = BrandPink,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = thinkingLabel.ifBlank { "Directing & running tools..." },
                                        color = TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }

                // Quick Tool Dock
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioSurfaceHigh.copy(alpha = 0.7f))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AI_QUICK_TOOL_PROMPTS.forEach { tool ->
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(StudioSurfaceHighest)
                                .clickable(enabled = !isThinking) {
                                    if (tool.id == "animatic") {
                                        showAnimaticBuilder = !showAnimaticBuilder
                                    } else {
                                        attachFrame = tool.attachFrame
                                        inputText = tool.prefillPrompt
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("ai_quick_${tool.id}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = tool.label,
                                color = if (tool.id == "video" || tool.id == "draw") BrandPink else TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                // Composer bar
                Surface(
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, StudioOutline),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (attachFrame) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(OnionPrevBlue.copy(alpha = 0.16f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Rounded.Visibility, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(14.dp))
                                Text(
                                    text = "Frame F${currentFrameIndex + 1} attached for visual AI",
                                    color = OnionPrevBlue,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            IconButton(
                                onClick = { attachFrame = !attachFrame },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (attachFrame) OnionPrevBlue.copy(alpha = 0.24f) else StudioSurfaceHighest)
                                    .testTag("ai_attach_frame_btn"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Image,
                                    contentDescription = "Attach current frame",
                                    tint = if (attachFrame) OnionPrevBlue else TextSecondary,
                                )
                            }

                            OutlinedTextField(
                                value = inputText,
                                onValueChange = { inputText = it },
                                placeholder = {
                                    Text(
                                        text = "Draw, build a full video, create assets, add FX...",
                                        color = TextSecondary,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ai_chat_input"),
                                shape = RoundedCornerShape(16.dp),
                                maxLines = 4,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = BrandPink,
                                    unfocusedBorderColor = StudioOutline,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary,
                                ),
                            )

                            IconButton(
                                onClick = {
                                    val msg = inputText.trim()
                                    if (msg.isNotEmpty() && !isThinking) {
                                        onSendMessage(msg, attachFrame)
                                        inputText = ""
                                    }
                                },
                                enabled = inputText.isNotBlank() && !isThinking,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (inputText.isNotBlank() && !isThinking) BrandPink else StudioSurfaceHighest)
                                    .testTag("ai_chat_send_btn"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Send",
                                    tint = if (inputText.isNotBlank() && !isThinking) Color.White else TextSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }

@Composable
private fun AiWelcomeCard(
    onPickPrompt: (prompt: String, attachFrame: Boolean) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = StudioSurfaceHigh,
        border = BorderStroke(1.dp, StudioOutline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Your Animation Director is ready",
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
            )
            Text(
                text = "Ask me in plain English — I run live tools directly on your canvas, timeline, asset library, FX stack, and video exporter.",
                color = TextSecondary,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
            )
            val starters = listOf(
                Triple("Draw a smiling ninja mascot on a new layer", false, "Draw Character"),
                Triple("Create a full 12-frame production animation of a rocket launching with embers, camera shake, and scene markers", false, "Build Full Video"),
                Triple("Create a reusable vector asset of a treasure chest and save it to my symbol library", false, "Create Asset"),
                Triple("Critique my current frame and suggest how to polish the pose", true, "Visual Frame Coach"),
            )
            starters.forEach { (prompt, withFrame, title) ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioSurfaceHighest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable { onPickPrompt(prompt, withFrame) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = BrandPink, modifier = Modifier.size(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(title, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                            Text(prompt, color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiMessageBubble(
    message: AiChatMessage,
    onSetImageAsBgLayer: (filePath: String) -> Unit,
    onExportVideoNow: () -> Unit,
    onPreviewLoopNow: () -> Unit,
) {
    val isUser = message.role == AiChatRole.USER
    val align = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
    val bgColor = when {
        message.isError -> StudioError.copy(alpha = 0.14f)
        isUser -> BrandPink.copy(alpha = 0.22f)
        else -> StudioSurfaceHigh
    }
    val borderColor = when {
        message.isError -> StudioError.copy(alpha = 0.55f)
        isUser -> BrandPink.copy(alpha = 0.45f)
        else -> StudioOutline
    }

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = align) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = bgColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.widthIn(max = 315.dp),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (message.attachedFrameLabel != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.Visibility, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(13.dp))
                        Text(message.attachedFrameLabel, color = OnionPrevBlue, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                if (message.isError) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = StudioError, modifier = Modifier.size(16.dp))
                        Text(message.text, color = TextPrimary, fontSize = 12.5.sp, lineHeight = 17.sp)
                    }
                } else {
                    Text(
                        text = message.text,
                        color = TextPrimary,
                        fontSize = 13.sp,
                        lineHeight = 18.5.sp,
                    )
                }

                if (message.toolBadges.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        message.toolBadges.forEach { badge ->
                            ToolBadgeRow(badge)
                        }
                    }
                }

                if (!message.generatedImagePath.isNullOrBlank()) {
                    val bmp = remember(message.generatedImagePath) {
                        runCatching { BitmapFactory.decodeFile(message.generatedImagePath) }.getOrNull()
                    }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Generated AI asset",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(168.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Button(
                            onClick = { onSetImageAsBgLayer(message.generatedImagePath) },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text("Add Image as BG Layer", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                        }
                    }
                }

                if (message.hasExportAction) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onPreviewLoopNow,
                            modifier = Modifier.weight(1f).height(48.dp),
                            border = BorderStroke(1.dp, StudioOutline),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Play", color = TextPrimary, fontSize = 12.sp)
                        }
                        Button(
                            onClick = onExportVideoNow,
                            modifier = Modifier.weight(1.2f).height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = StudioSuccess),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(Icons.Rounded.Movie, contentDescription = null, tint = Color(0xFF0A140F), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Export MP4", color = Color(0xFF0A140F), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolBadgeRow(badge: AiToolExecutionBadge) {
    val accent = if (badge.succeeded) StudioSuccess else StudioError
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.14f))
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(
            imageVector = if (badge.succeeded) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(15.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(badge.title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
            if (badge.detail.isNotBlank()) {
                Text(badge.detail, color = TextSecondary, fontSize = 10.5.sp)
            }
        }
    }
}
