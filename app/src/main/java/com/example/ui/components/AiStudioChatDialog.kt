package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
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
import com.example.ai.AiChatMode
import com.example.ai.AiChatRole
import com.example.ai.AiImageModelOption
import com.example.ai.AiLongTermMemory
import com.example.ai.AiPlanCardData
import com.example.ai.AiStudioMemoryManager
import com.example.ai.AiStudioModelOption
import com.example.ai.artist.AiArtistRunMode
import com.example.ai.artist.AiArtistUiState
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
    activeChatMode: AiChatMode = AiChatMode.DRAW,
    selectedModel: AiStudioModelOption = AiStudioModelOption.DEFAULT,
    selectedImageModel: AiImageModelOption = AiImageModelOption.DEFAULT,
    activeProviderLabel: String = "Gemini",
    activeModelShortLabel: String? = null,
    aiMemory: AiLongTermMemory = AiLongTermMemory(),
    onOpenProviderSettings: () -> Unit = {},
    onSelectChatMode: (AiChatMode) -> Unit = {},
    onSelectModel: (AiStudioModelOption) -> Unit = {},
    onSelectImageModel: (AiImageModelOption) -> Unit = {},
    onCompactMemoryNow: () -> Unit = {},
    onClearMemory: () -> Unit = {},
    onExecutePlan: (AiPlanCardData) -> Unit = {},
    onRetryMessage: (AiChatMessage, Boolean) -> Unit = { _, _ -> },
    onSendMessage: (prompt: String, attachFrame: Boolean) -> Unit,
    onSetImageAsBgLayer: (filePath: String) -> Unit,
    onAddRasterAssetLayer: (filePath: String, name: String) -> Unit = { p, _ -> onSetImageAsBgLayer(p) },
    onSaveRasterAsset: (filePath: String, name: String, transparentBg: Boolean) -> Unit = { _, _, _ -> },
    onAddAnimatedClipToTimeline: (framePaths: List<String>, name: String, fps: Int) -> Unit = { _, _, _ -> },
    onSaveAnimatedClipAsset: (framePaths: List<String>, name: String, fps: Int, transparentBg: Boolean) -> Unit = { _, _, _, _ -> },
    onExportVideoNow: () -> Unit,
    onPreviewLoopNow: () -> Unit,
    onClearChat: () -> Unit,
    onGenerateAnimatic: (premise: String, sceneCount: Int, generateBgs: Boolean) -> Unit = { _, _, _ -> },
    artistState: AiArtistUiState = AiArtistUiState(),
    onSelectArtistRunMode: (AiArtistRunMode) -> Unit = {},
    onStartAiArtist: (prompt: String) -> Unit = {},
    onPauseResumeAiArtist: () -> Unit = {},
    onStopAiArtist: () -> Unit = {},
    onUndoAiArtistStep: () -> Unit = {},
    onSendAiArtistSteering: (String) -> Unit = {},
    onResolveAiArtistConfirm: (Boolean) -> Unit = {},
    onDismissAiArtist: () -> Unit = {},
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
                .fillMaxHeight(0.92f)
                .imePadding()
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
                activeChatMode = activeChatMode,
                selectedModel = selectedModel,
                selectedImageModel = selectedImageModel,
                activeProviderLabel = activeProviderLabel,
                activeModelShortLabel = activeModelShortLabel,
                aiMemory = aiMemory,
                onOpenProviderSettings = onOpenProviderSettings,
                onSelectChatMode = onSelectChatMode,
                onSelectModel = onSelectModel,
                onSelectImageModel = onSelectImageModel,
                onCompactMemoryNow = onCompactMemoryNow,
                onClearMemory = onClearMemory,
                onExecutePlan = onExecutePlan,
                onRetryMessage = onRetryMessage,
                onSendMessage = onSendMessage,
                onSetImageAsBgLayer = onSetImageAsBgLayer,
                onAddRasterAssetLayer = onAddRasterAssetLayer,
                onSaveRasterAsset = onSaveRasterAsset,
                onAddAnimatedClipToTimeline = onAddAnimatedClipToTimeline,
                onSaveAnimatedClipAsset = onSaveAnimatedClipAsset,
                onExportVideoNow = onExportVideoNow,
                onPreviewLoopNow = onPreviewLoopNow,
                onClearChat = onClearChat,
                onGenerateAnimatic = onGenerateAnimatic,
                artistState = artistState,
                onSelectArtistRunMode = onSelectArtistRunMode,
                onStartAiArtist = onStartAiArtist,
                onPauseResumeAiArtist = onPauseResumeAiArtist,
                onStopAiArtist = onStopAiArtist,
                onUndoAiArtistStep = onUndoAiArtistStep,
                onSendAiArtistSteering = onSendAiArtistSteering,
                onResolveAiArtistConfirm = onResolveAiArtistConfirm,
                onDismissAiArtist = onDismissAiArtist,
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
    activeChatMode: AiChatMode = AiChatMode.DRAW,
    selectedModel: AiStudioModelOption = AiStudioModelOption.DEFAULT,
    selectedImageModel: AiImageModelOption = AiImageModelOption.DEFAULT,
    activeProviderLabel: String = "Gemini",
    activeModelShortLabel: String? = null,
    aiMemory: AiLongTermMemory = AiLongTermMemory(),
    onOpenProviderSettings: () -> Unit = {},
    onSelectChatMode: (AiChatMode) -> Unit = {},
    onSelectModel: (AiStudioModelOption) -> Unit = {},
    onSelectImageModel: (AiImageModelOption) -> Unit = {},
    onCompactMemoryNow: () -> Unit = {},
    onClearMemory: () -> Unit = {},
    onExecutePlan: (AiPlanCardData) -> Unit = {},
    onRetryMessage: (AiChatMessage, Boolean) -> Unit = { _, _ -> },
    onSendMessage: (prompt: String, attachFrame: Boolean) -> Unit,
    onSetImageAsBgLayer: (filePath: String) -> Unit,
    onAddRasterAssetLayer: (filePath: String, name: String) -> Unit = { p, _ -> onSetImageAsBgLayer(p) },
    onSaveRasterAsset: (filePath: String, name: String, transparentBg: Boolean) -> Unit = { _, _, _ -> },
    onAddAnimatedClipToTimeline: (framePaths: List<String>, name: String, fps: Int) -> Unit = { _, _, _ -> },
    onSaveAnimatedClipAsset: (framePaths: List<String>, name: String, fps: Int, transparentBg: Boolean) -> Unit = { _, _, _, _ -> },
    onExportVideoNow: () -> Unit,
    onPreviewLoopNow: () -> Unit,
    onClearChat: () -> Unit,
    onGenerateAnimatic: (premise: String, sceneCount: Int, generateBgs: Boolean) -> Unit = { _, _, _ -> },
    artistState: AiArtistUiState = AiArtistUiState(),
    onSelectArtistRunMode: (AiArtistRunMode) -> Unit = {},
    onStartAiArtist: (prompt: String) -> Unit = {},
    onPauseResumeAiArtist: () -> Unit = {},
    onStopAiArtist: () -> Unit = {},
    onUndoAiArtistStep: () -> Unit = {},
    onSendAiArtistSteering: (String) -> Unit = {},
    onResolveAiArtistConfirm: (Boolean) -> Unit = {},
    onDismissAiArtist: () -> Unit = {},
    onClose: (() -> Unit)? = null,
    isDocked: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var inputText by remember { mutableStateOf("") }
    var attachFrame by remember { mutableStateOf(false) }
    var showAnimaticBuilder by remember { mutableStateOf(false) }
    var showArtistPanel by remember { mutableStateOf(false) }
    var showModelPicker by remember { mutableStateOf(false) }
    var showMemorySheet by remember { mutableStateOf(false) }
    var animaticPremise by remember { mutableStateOf("") }
    var animaticScenes by remember { mutableStateOf(3) }
    var animaticGenBgs by remember { mutableStateOf(true) }
    val listState = rememberLazyListState()
    val estimatedTokens = remember(messages, aiMemory) {
        AiStudioMemoryManager.estimateConversationTokens(messages, aiMemory)
    }
    val approachingLimit = remember(messages, aiMemory) {
        AiStudioMemoryManager.isApproachingTokenLimit(messages, aiMemory)
    }
    val modeAccent = if (activeChatMode == AiChatMode.PLAN) OnionPrevBlue else BrandPink
    val isBusy = isThinking || artistState.isRunning

    LaunchedEffect(messages.size, messages.lastOrNull()?.effectiveToolBlocks?.size, isThinking) {
        val target = (messages.size + if (isThinking) 1 else 0).coerceAtLeast(1) - 1
        if (target >= 0 && messages.isNotEmpty()) {
            listState.animateScrollToItem(target)
        }
    }

    if (showModelPicker) {
        AiModelPickerDialog(
            selectedModel = selectedModel,
            selectedImageModel = selectedImageModel,
            onSelectModel = onSelectModel,
            onSelectImageModel = onSelectImageModel,
            onDismiss = { showModelPicker = false },
        )
    }

    if (showMemorySheet) {
        AiMemorySheetDialog(
            memory = aiMemory,
            estimatedTokens = estimatedTokens,
            onCompactNow = { onCompactMemoryNow() },
            onClearMemory = { onClearMemory() },
            onDismiss = { showMemorySheet = false },
        )
    }

    Column(modifier = modifier.fillMaxSize().background(StudioSurface)) {
        // Redesigned Studio Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioSurfaceHigh)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(modeAccent.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (activeChatMode == AiChatMode.PLAN) Icons.Rounded.Route else Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = modeAccent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(9.dp))
                    Column {
                        Text(
                            text = "AI Studio",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "$projectTitle · F${currentFrameIndex + 1}/$frameCount · ${layerCount}L · ${fps}fps",
                            color = TextSecondary,
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenProviderSettings,
                        modifier = Modifier.testTag("ai_chat_settings_btn"),
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = "AI provider settings", tint = TextPrimary)
                    }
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

            // Compact Model Selector + Memory Pill row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = {
                        if (activeProviderLabel.equals("Gemini", ignoreCase = true)) showModelPicker = true
                        else onOpenProviderSettings()
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = StudioSurfaceHighest,
                    border = BorderStroke(1.dp, StudioOutline),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("ai_model_picker_chip"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = BrandPink, modifier = Modifier.size(14.dp))
                        Text(
                            text = activeModelShortLabel ?: selectedModel.shortName,
                            color = TextPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = activeProviderLabel,
                            color = BrandPink,
                            fontSize = 9.5.sp,
                            fontFamily = MonoFontFamily,
                            maxLines = 1,
                        )
                        Icon(Icons.Rounded.ExpandMore, contentDescription = "Change model", tint = TextSecondary, modifier = Modifier.size(16.dp))
                    }
                }

                Surface(
                    onClick = { showMemorySheet = true },
                    shape = RoundedCornerShape(10.dp),
                    color = if (aiMemory.hasContent) OnionPrevBlue.copy(alpha = 0.14f) else StudioSurfaceHighest,
                    border = BorderStroke(1.dp, if (aiMemory.hasContent) OnionPrevBlue.copy(alpha = 0.5f) else StudioOutline),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("ai_memory_chip"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(Icons.Rounded.Memory, contentDescription = null, tint = if (aiMemory.hasContent) OnionPrevBlue else TextSecondary, modifier = Modifier.size(14.dp))
                        Text(
                            text = if (aiMemory.totalFactsCount > 0) "Memory · ${aiMemory.totalFactsCount}" else "Memory",
                            color = if (aiMemory.hasContent) TextPrimary else TextSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        Text(
                            text = "~${estimatedTokens}t",
                            color = if (approachingLimit) Color(0xFFFFD166) else TextSecondary,
                            fontSize = 9.5.sp,
                            fontFamily = MonoFontFamily,
                        )
                    }
                }

                if (approachingLimit && messages.size > AiStudioMemoryManager.KEEP_RECENT_MESSAGES) {
                    Surface(
                        onClick = onCompactMemoryNow,
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFFD166).copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, Color(0xFFFFD166).copy(alpha = 0.6f)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("ai_header_compact_chip"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Rounded.Compress, contentDescription = null, tint = Color(0xFFFFD166), modifier = Modifier.size(14.dp))
                            Text(
                                text = "Compact",
                                color = Color(0xFFFFE599),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }
                }

                // Engine toggle inside Draw mode
                if (activeChatMode == AiChatMode.DRAW) {
                    Surface(
                        onClick = { showArtistPanel = !showArtistPanel },
                        shape = RoundedCornerShape(10.dp),
                        color = if (showArtistPanel || artistState.isActive) BrandPink.copy(alpha = 0.18f) else StudioSurfaceHighest,
                        border = BorderStroke(1.dp, if (showArtistPanel || artistState.isActive) BrandPink.copy(alpha = 0.6f) else StudioOutline),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("ai_quick_artist"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Rounded.Brush, contentDescription = null, tint = BrandPink, modifier = Modifier.size(13.dp))
                            Text(
                                text = if (artistState.isRunning) "Artist Live" else "Artist Engine",
                                color = if (showArtistPanel || artistState.isActive) BrandPink else TextPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Prominent Plan | Draw Mode Switcher
            AiModeSegmentedTabs(
                activeMode = activeChatMode,
                onSelectMode = onSelectChatMode,
            )
        }

        HorizontalDivider(color = StudioOutline)

        // Expandable / active Autonomous AI Artist panel
        AnimatedVisibility(visible = showArtistPanel || artistState.isActive) {
            AiArtistActivityPanel(
                state = artistState,
                onSelectRunMode = onSelectArtistRunMode,
                onStartArtist = { p ->
                    onSelectChatMode(AiChatMode.DRAW)
                    onStartAiArtist(p)
                    showArtistPanel = false
                },
                onPauseToggle = onPauseResumeAiArtist,
                onStop = onStopAiArtist,
                onUndoLastStage = onUndoAiArtistStep,
                onSendSteering = onSendAiArtistSteering,
                onResolveConfirmation = onResolveAiArtistConfirm,
                onDismissTask = {
                    onDismissAiArtist()
                    showArtistPanel = false
                },
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }

        // Expandable Script-to-Multi-Scene Animatic builder
        AnimatedVisibility(visible = showAnimaticBuilder) {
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
                        Text("$animaticScenes scenes", color = TextSecondary, fontFamily = MonoFontFamily, fontSize = 11.sp)
                    }
                    OutlinedTextField(
                        value = animaticPremise,
                        onValueChange = { animaticPremise = it.take(180) },
                        placeholder = { Text("e.g. A stray robot finds a glowing flower in the rain", color = TextSecondary, fontSize = 12.sp) },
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
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                    Text("${count}S", color = if (animaticScenes == count) OnionPrevBlue else TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Surface(
                            onClick = { animaticGenBgs = !animaticGenBgs },
                            shape = RoundedCornerShape(8.dp),
                            color = if (animaticGenBgs) BrandPink.copy(alpha = 0.2f) else StudioSurfaceHighest,
                            border = BorderStroke(1.dp, if (animaticGenBgs) BrandPink else StudioOutline),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                Text(if (animaticGenBgs) "BG: ON" else "BG: OFF", color = if (animaticGenBgs) BrandPink else TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Button(
                            onClick = {
                                val p = animaticPremise.trim()
                                if (p.isNotEmpty() && !isBusy) {
                                    onGenerateAnimatic(p, animaticScenes, animaticGenBgs)
                                    showAnimaticBuilder = false
                                    animaticPremise = ""
                                }
                            },
                            enabled = animaticPremise.isNotBlank() && !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = OnionPrevBlue),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("generate_animatic_btn"),
                        ) {
                            Text("Build", color = Color(0xFF06131C), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Chat Stream
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (messages.isEmpty()) {
                item(key = "welcome_card") {
                    AiWelcomeCard(
                        mode = activeChatMode,
                        selectedModel = selectedModel,
                        memory = aiMemory,
                        onPickPrompt = { prompt, withFrame ->
                            if (isBusy) return@AiWelcomeCard
                            attachFrame = withFrame
                            inputText = prompt
                        },
                        onOpenMemory = { showMemorySheet = true },
                    )
                }
            }

            items(messages, key = { it.id }) { msg ->
                AiMessageBubble(
                    message = msg,
                    isBusy = isBusy,
                    onExecutePlan = onExecutePlan,
                    onRetry = { compactFirst -> onRetryMessage(msg, compactFirst) },
                    onOpenMemory = { showMemorySheet = true },
                    onSetImageAsBgLayer = onSetImageAsBgLayer,
                    onAddRasterAssetLayer = onAddRasterAssetLayer,
                    onSaveRasterAsset = onSaveRasterAsset,
                    onAddAnimatedClipToTimeline = onAddAnimatedClipToTimeline,
                    onSaveAnimatedClipAsset = onSaveAnimatedClipAsset,
                    onExportVideoNow = onExportVideoNow,
                    onPreviewLoopNow = onPreviewLoopNow,
                )
            }

            val hasLiveRunningTool = messages.lastOrNull()?.effectiveToolBlocks?.any {
                it.status == com.example.ai.AiToolCallStatus.RUNNING
            } == true
            if (isThinking && !hasLiveRunningTool) {
                item(key = "thinking_bubble") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = StudioSurfaceHigh,
                        border = BorderStroke(1.dp, modeAccent.copy(alpha = 0.45f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(
                                color = modeAccent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = thinkingLabel.ifBlank {
                                    if (activeChatMode == AiChatMode.PLAN) "Checking canvas & building plan..."
                                    else "Checking canvas, planning & running tools..."
                                },
                                color = TextPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }

        // Scrollable Quick Tool Dock
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioSurfaceHigh.copy(alpha = 0.65f))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AI_QUICK_TOOL_PROMPTS.forEach { tool ->
                Surface(
                    onClick = {
                        if (isBusy) return@Surface
                        if (tool.id == "animatic") {
                            showAnimaticBuilder = !showAnimaticBuilder
                        } else {
                            attachFrame = tool.attachFrame
                            inputText = tool.prefillPrompt
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = StudioSurfaceHighest,
                    border = BorderStroke(1.dp, StudioOutline.copy(alpha = 0.8f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("ai_quick_${tool.id}"),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = tool.label,
                            color = if (tool.id == "clip" || tool.id == "cutout" || tool.id == "video") modeAccent else TextPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        // Floating-style Docked Composer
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
                            text = "Frame F${currentFrameIndex + 1} attached for vision",
                            color = OnionPrevBlue,
                            fontSize = 11.sp,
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
                                text = if (activeChatMode == AiChatMode.PLAN) {
                                    "Plan scenes, layers, style, palette..."
                                } else {
                                    "Draw, refine, add FX, create clips..."
                                },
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
                            focusedBorderColor = modeAccent,
                            unfocusedBorderColor = StudioOutline,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                        ),
                    )

                    if (artistState.isRunning) {
                        IconButton(
                            onClick = onStopAiArtist,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(StudioError)
                                .testTag("ai_chat_stop_btn"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "Stop AI Artist",
                                tint = Color.White,
                            )
                        }
                    } else {
                        IconButton(
                            onClick = {
                                val msg = inputText.trim()
                                if (msg.isNotEmpty() && !isBusy) {
                                    onSendMessage(msg, attachFrame)
                                    inputText = ""
                                }
                            },
                            enabled = inputText.isNotBlank() && !isBusy,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (inputText.isNotBlank() && !isBusy) modeAccent else StudioSurfaceHighest)
                                .testTag("ai_chat_send_btn"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send",
                                tint = if (inputText.isNotBlank() && !isBusy) {
                                    if (activeChatMode == AiChatMode.PLAN) Color(0xFF06131C) else Color.White
                                } else TextSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiWelcomeCard(
    mode: AiChatMode,
    selectedModel: AiStudioModelOption,
    memory: AiLongTermMemory,
    onPickPrompt: (prompt: String, attachFrame: Boolean) -> Unit,
    onOpenMemory: () -> Unit,
) {
    val accent = if (mode == AiChatMode.PLAN) OnionPrevBlue else BrandPink
    val starters = if (mode == AiChatMode.PLAN) {
        listOf(
            Triple("Check my current canvas and plan a complete 2D anime character illustration with layered lighting, palette, and line art", true, "Plan Character Illustration"),
            Triple("Plan a 4-stage cyberpunk rooftop background with atmospheric depth, parallax layers, and neon glow FX", false, "Plan Background Scene"),
            Triple("Plan a smooth 12-frame jump animation with anticipation, squash & stretch, dust FX, and camera shake", false, "Plan Animation Sequence"),
            Triple("Review what's currently on my canvas and suggest the highest-impact next polish steps", true, "Audit & Suggest Next Steps"),
        )
    } else {
        listOf(
            Triple("Check what exists on my canvas, plan the steps, and draw a detailed 2D cartoon knight holding a sword with layered shading", false, "Draw Native Layered Character"),
            Triple("Generate a Studio Pro 6-frame anime cel-shaded sprite-sheet animation clip of a brave fox knight running, transparent background", false, "Generate AI Animation Clip"),
            Triple("Generate a Studio Pro transparent cutout character asset of a cute cyberpunk cat drone in crisp anime cel style", false, "Create Cutout Asset"),
            Triple("Restyle my current frame into polished anime cel-shaded production art while preserving the exact pose", true, "Restyle Current Frame"),
        )
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = StudioSurfaceHigh,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.2f),
                ) {
                    Text(
                        text = "${mode.label.uppercase()} MODE",
                        color = accent,
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Text(
                    text = selectedModel.displayName,
                    color = TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = if (mode == AiChatMode.PLAN) "Plan before you paint" else "Check, plan, and draw live",
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
            )
            Text(
                text = if (mode == AiChatMode.PLAN) {
                    "I inspect your existing layers, saved assets, and studio memory to build an actionable blueprint without changing your artwork until you tap Start Drawing."
                } else {
                    "In Draw mode I still inspect what already exists first, plan the remaining steps, and post live tool-call blocks as I draw directly with native studio tools."
                },
                color = TextSecondary,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
            )
            if (memory.hasContent) {
                Surface(
                    onClick = onOpenMemory,
                    shape = RoundedCornerShape(10.dp),
                    color = OnionPrevBlue.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, OnionPrevBlue.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Memory, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Remembered: ${memory.achievedItems.size} achieved · ${memory.nextSteps.size} next steps",
                            color = TextPrimary,
                            fontSize = 11.5.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Text("View", color = OnionPrevBlue, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            starters.forEach { (prompt, withFrame, title) ->
                Surface(
                    onClick = { onPickPrompt(prompt, withFrame) },
                    shape = RoundedCornerShape(12.dp),
                    color = StudioSurfaceHighest,
                    border = BorderStroke(1.dp, StudioOutline.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = if (mode == AiChatMode.PLAN) Icons.Rounded.Route else Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp),
                        )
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
    isBusy: Boolean,
    onExecutePlan: (AiPlanCardData) -> Unit,
    onRetry: (compactFirst: Boolean) -> Unit,
    onOpenMemory: () -> Unit,
    onSetImageAsBgLayer: (filePath: String) -> Unit,
    onAddRasterAssetLayer: (filePath: String, name: String) -> Unit,
    onSaveRasterAsset: (filePath: String, name: String, transparentBg: Boolean) -> Unit,
    onAddAnimatedClipToTimeline: (framePaths: List<String>, name: String, fps: Int) -> Unit,
    onSaveAnimatedClipAsset: (framePaths: List<String>, name: String, fps: Int, transparentBg: Boolean) -> Unit,
    onExportVideoNow: () -> Unit,
    onPreviewLoopNow: () -> Unit,
) {
    if (message.wasCompacted) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = onOpenMemory,
                shape = RoundedCornerShape(99.dp),
                color = OnionPrevBlue.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, OnionPrevBlue.copy(alpha = 0.4f)),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(Icons.Rounded.Compress, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(13.dp))
                    Text(message.text, color = OnionPrevBlue, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        return
    }

    val isUser = message.role == AiChatRole.USER
    val modeAccent = if (message.mode == AiChatMode.PLAN) OnionPrevBlue else BrandPink
    val align = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
    val bgColor = when {
        message.isError -> StudioError.copy(alpha = 0.14f)
        isUser -> modeAccent.copy(alpha = 0.18f)
        else -> StudioSurfaceHigh
    }
    val borderColor = when {
        message.isError -> StudioError.copy(alpha = 0.55f)
        isUser -> modeAccent.copy(alpha = 0.45f)
        else -> StudioOutline
    }
    val toolBlocks = message.effectiveToolBlocks

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = align) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp,
            ),
            color = bgColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.widthIn(max = if (isUser) 330.dp else 520.dp),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Header tag row (mode + model + attached frame)
                if (!isUser || message.attachedFrameLabel != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (!isUser && !message.isError) {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = modeAccent.copy(alpha = 0.18f),
                            ) {
                                Text(
                                    text = message.mode.label.uppercase(),
                                    color = modeAccent,
                                    fontSize = 8.5.sp,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                )
                            }
                        }
                        if (!isUser && message.modelLabel.isNotBlank()) {
                            Text(
                                text = message.modelLabel,
                                color = TextSecondary,
                                fontSize = 9.5.sp,
                                fontFamily = MonoFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (message.attachedFrameLabel != null) {
                            Icon(Icons.Rounded.Visibility, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(12.dp))
                            Text(message.attachedFrameLabel, color = OnionPrevBlue, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Live vision preview thumbnail when inspecting canvas
                if (!message.visionPreviewPath.isNullOrBlank()) {
                    val vBmp = remember(message.visionPreviewPath) {
                        runCatching { BitmapFactory.decodeFile(message.visionPreviewPath) }.getOrNull()
                    }
                    if (vBmp != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(108.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black),
                        ) {
                            Image(
                                bitmap = vBmp.asImageBitmap(),
                                contentDescription = "AI live canvas inspection preview",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.Black.copy(alpha = 0.68f),
                                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(Icons.Rounded.Visibility, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(11.dp))
                                    Text("Canvas Inspection", color = Color.White, fontSize = 9.5.sp, fontFamily = MonoFontFamily)
                                }
                            }
                        }
                    }
                }

                // Message text
                if (message.isError) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = StudioError, modifier = Modifier.size(16.dp))
                        Text(message.text, color = TextPrimary, fontSize = 12.5.sp, lineHeight = 17.sp)
                    }
                    AiErrorActionRow(
                        isMaxTokenError = message.isMaxTokenError,
                        canRetry = message.canRetry,
                        onRetry = { onRetry(false) },
                        onCompactAndRetry = { onRetry(true) },
                    )
                } else {
                    Text(
                        text = message.text,
                        color = TextPrimary,
                        fontSize = 13.sp,
                        lineHeight = 18.5.sp,
                    )
                }

                // Interactive Plan Card (Plan mode blueprint OR Draw mode pre-flight plan)
                if (message.planCard != null) {
                    AiPlanCardView(
                        plan = message.planCard,
                        isBusy = isBusy,
                        onExecutePlan = onExecutePlan,
                    )
                }

                // Rich Expandable Tool Call Block UI
                if (toolBlocks.isNotEmpty()) {
                    AiToolCallsBlockCard(
                        blocks = toolBlocks,
                        initiallyExpanded = toolBlocks.size <= 4,
                    )
                }

                // Inline Animated Clip or Raster Image Preview
                if (message.generatedFramePaths.size > 1) {
                    val clipName = message.generatedTitle.ifBlank { "AI Clip" }
                    AnimatedClipPreviewCard(
                        name = clipName,
                        framePaths = message.generatedFramePaths,
                        fps = message.generatedFps,
                        subtitle = "${message.generatedFramePaths.size}F loop · ${if (message.generatedIsCutout) "Cutout PNG" else "Full frame"}",
                        transparentBg = message.generatedIsCutout,
                        onAddToTimeline = { onAddAnimatedClipToTimeline(message.generatedFramePaths, clipName, message.generatedFps) },
                        onSaveAsset = { onSaveAnimatedClipAsset(message.generatedFramePaths, clipName, message.generatedFps, message.generatedIsCutout) },
                    )
                } else if (!message.generatedImagePath.isNullOrBlank()) {
                    val bmp = remember(message.generatedImagePath) {
                        runCatching { BitmapFactory.decodeFile(message.generatedImagePath) }.getOrNull()
                    }
                    if (bmp != null) {
                        val assetTitle = message.generatedTitle.ifBlank { "AI Asset" }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(168.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (message.generatedIsCutout) Color(0xFF222633) else Color.Black),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Generated AI asset",
                                modifier = Modifier.fillMaxSize().padding(if (message.generatedIsCutout) 6.dp else 0.dp),
                                contentScale = if (message.generatedIsCutout) ContentScale.Fit else ContentScale.Crop,
                            )
                        }
                        if (message.generatedIsCutout) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Button(
                                    onClick = { onAddRasterAssetLayer(message.generatedImagePath, assetTitle) },
                                    modifier = Modifier.weight(1.2f).heightIn(min = 48.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text("Add Layer", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { onSaveRasterAsset(message.generatedImagePath, assetTitle, true) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    border = BorderStroke(1.dp, StudioOutline),
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text("Save Asset", color = TextPrimary, fontSize = 12.sp)
                                }
                            }
                        } else {
                            Button(
                                onClick = { onSetImageAsBgLayer(message.generatedImagePath) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text("Add Image as BG Layer", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                            }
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
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            border = BorderStroke(1.dp, StudioOutline),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Play", color = TextPrimary, fontSize = 12.sp)
                        }
                        Button(
                            onClick = onExportVideoNow,
                            modifier = Modifier.weight(1.2f).heightIn(min = 48.dp),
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
