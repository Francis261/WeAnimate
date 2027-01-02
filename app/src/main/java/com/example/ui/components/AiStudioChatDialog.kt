package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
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
import com.example.ai.AiToolCallStatus
import com.example.ai.artist.AiArtistRunMode
import com.example.ai.artist.AiArtistUiState
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioBlack
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.StudioSurfaceHighest
import com.example.ui.theme.StudioWarning
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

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
    activeModelSupportsVision: Boolean = true,
    aiMemory: AiLongTermMemory = AiLongTermMemory(),
    onOpenProviderSettings: () -> Unit = {},
    onSelectChatMode: (AiChatMode) -> Unit = {},
    onSelectModel: (AiStudioModelOption) -> Unit = {},
    onSelectImageModel: (AiImageModelOption) -> Unit = {},
    onCompactMemoryNow: () -> Unit = {},
    onClearMemory: () -> Unit = {},
    onExecutePlan: (AiPlanCardData) -> Unit = {},
    onAnswerQuestion: (AiChatMessage, String) -> Unit = { _, _ -> },
    onRetryMessage: (AiChatMessage, Boolean) -> Unit = { _, _ -> },
    onSendMessage: (prompt: String, attachFrame: Boolean) -> Unit,
    onStopGeneration: () -> Unit = {},
    onMinimize: () -> Unit = {},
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
    onRetryResumeAiArtist: () -> Unit = onPauseResumeAiArtist,
    onRollbackAiTask: () -> Unit = {},
    availableLayers: List<com.example.ai.artist.ArtistLayerChoice> = emptyList(),
    onAcceptAiStage: (String) -> Unit = {},
    onSkipAiStage: (String) -> Unit = {},
    onReassignAiStageLayer: (String, String?, String?) -> Unit = { _, _, _ -> },
    onDismiss: () -> Unit,
) {
    var isFullscreen by remember { mutableStateOf(true) }

    Dialog(
        onDismissRequest = onMinimize,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(
            modifier = if (isFullscreen) {
                Modifier
                    .fillMaxSize()
                    .background(StudioBlack)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .testTag("ai_chat_dialog")
            } else {
                Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth(0.95f)
                    .fillMaxHeight(0.86f)
                    .imePadding()
                    .testTag("ai_chat_dialog")
            },
            shape = if (isFullscreen) RoundedCornerShape(0.dp) else RoundedCornerShape(18.dp),
            color = StudioBlack,
            border = if (isFullscreen) null else BorderStroke(1.dp, StudioOutline),
            shadowElevation = if (isFullscreen) 0.dp else 16.dp,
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
                activeModelSupportsVision = activeModelSupportsVision,
                aiMemory = aiMemory,
                onOpenProviderSettings = onOpenProviderSettings,
                onSelectChatMode = onSelectChatMode,
                onSelectModel = onSelectModel,
                onSelectImageModel = onSelectImageModel,
                onCompactMemoryNow = onCompactMemoryNow,
                onClearMemory = onClearMemory,
                onExecutePlan = onExecutePlan,
                onAnswerQuestion = onAnswerQuestion,
                onRetryMessage = onRetryMessage,
                onSendMessage = onSendMessage,
                onStopGeneration = onStopGeneration,
                onMinimize = onMinimize,
                isFullscreen = isFullscreen,
                onToggleFullscreen = { isFullscreen = !isFullscreen },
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
                onRetryResumeAiArtist = onRetryResumeAiArtist,
                onRollbackAiTask = onRollbackAiTask,
                availableLayers = availableLayers,
                onAcceptAiStage = onAcceptAiStage,
                onSkipAiStage = onSkipAiStage,
                onReassignAiStageLayer = onReassignAiStageLayer,
                onClose = onMinimize,
                isDocked = false,
            )
        }
    }
}

/**
 * Compact floating status pill shown over the canvas when the AI chat window is minimized
 * so generation continues uninterrupted in the background.
 */
@Composable
fun AiChatMinimizedPill(
    isRunning: Boolean,
    statusText: String,
    modelLabel: String,
    onRestore: () -> Unit,
    onStop: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = StudioSurfaceHigh,
        border = BorderStroke(1.dp, if (isRunning) OnionPrevBlue.copy(alpha = 0.55f) else StudioOutline),
        shadowElevation = 10.dp,
        modifier = modifier
            .widthIn(max = 360.dp)
            .clickable(onClick = onRestore)
            .testTag("ai_chat_minimized_pill"),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (isRunning) {
                CircularProgressIndicator(
                    color = OnionPrevBlue,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(StudioSuccess),
                )
            }
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = if (isRunning) statusText.ifBlank { "Generating response…" } else "Assistant minimized",
                    color = TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$modelLabel · Tap to expand",
                    color = TextSecondary,
                    fontSize = 10.sp,
                    fontFamily = MonoFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isRunning) {
                IconButton(
                    onClick = onStop,
                    modifier = Modifier.testTag("ai_minimized_stop_btn"),
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioError.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = "Stop AI",
                            tint = StudioError,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            IconButton(
                onClick = onRestore,
                modifier = Modifier.testTag("ai_minimized_expand_btn"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.OpenInFull,
                    contentDescription = "Maximize AI chat",
                    tint = TextPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
            if (!isRunning) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("ai_minimized_dismiss_btn"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss indicator",
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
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
    activeModelSupportsVision: Boolean = true,
    aiMemory: AiLongTermMemory = AiLongTermMemory(),
    onOpenProviderSettings: () -> Unit = {},
    onSelectChatMode: (AiChatMode) -> Unit = {},
    onSelectModel: (AiStudioModelOption) -> Unit = {},
    onSelectImageModel: (AiImageModelOption) -> Unit = {},
    onCompactMemoryNow: () -> Unit = {},
    onClearMemory: () -> Unit = {},
    onExecutePlan: (AiPlanCardData) -> Unit = {},
    onAnswerQuestion: (AiChatMessage, String) -> Unit = { _, _ -> },
    onRetryMessage: (AiChatMessage, Boolean) -> Unit = { _, _ -> },
    onSendMessage: (prompt: String, attachFrame: Boolean) -> Unit,
    onStopGeneration: () -> Unit = {},
    onMinimize: (() -> Unit)? = null,
    isFullscreen: Boolean = false,
    onToggleFullscreen: (() -> Unit)? = null,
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
    onRetryResumeAiArtist: () -> Unit = onPauseResumeAiArtist,
    onRollbackAiTask: () -> Unit = {},
    availableLayers: List<com.example.ai.artist.ArtistLayerChoice> = emptyList(),
    onAcceptAiStage: (String) -> Unit = {},
    onSkipAiStage: (String) -> Unit = {},
    onReassignAiStageLayer: (String, String?, String?) -> Unit = { _, _, _ -> },
    onClose: (() -> Unit)? = null,
    isDocked: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var inputText by remember { mutableStateOf("") }
    var attachFrame by remember { mutableStateOf(false) }
    var showQuickTools by remember { mutableStateOf(false) }
    var showAnimaticBuilder by remember { mutableStateOf(false) }
    var showModelPicker by remember { mutableStateOf(false) }
    var showMemorySheet by remember { mutableStateOf(false) }
    var showDirectorPanel by remember(artistState.directorSummary?.hasUnfinishedResume) {
        mutableStateOf(artistState.directorSummary?.hasUnfinishedResume == true)
    }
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
    val isBusy = isThinking || artistState.isRunning
    val effectiveAttachFrame = attachFrame && activeModelSupportsVision
    val displayedModel = remember(activeModelShortLabel, selectedModel) {
        com.example.ai.formatShortModelLabel(activeModelShortLabel ?: selectedModel.shortName)
    }

    LaunchedEffect(activeModelSupportsVision) {
        if (!activeModelSupportsVision) attachFrame = false
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.toolBlocks?.size, isThinking) {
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

    Column(modifier = modifier.fillMaxSize().background(StudioBlack)) {
        // --- Clean Studio Top Bar ---
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioSurface),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioSurfaceHighest),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (activeChatMode == AiChatMode.PLAN) Icons.Rounded.Route else Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = TextPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Assistant",
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "$projectTitle · F${currentFrameIndex + 1}/$frameCount · ${layerCount}L · ${fps}fps",
                            color = TextTertiary,
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onMinimize != null && !isDocked) {
                        IconButton(
                            onClick = onMinimize,
                            modifier = Modifier.testTag("ai_chat_minimize_btn"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Remove,
                                contentDescription = "Minimize chat",
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    if (onToggleFullscreen != null && !isDocked) {
                        IconButton(
                            onClick = onToggleFullscreen,
                            modifier = Modifier.testTag("ai_chat_maximize_btn"),
                        ) {
                            Icon(
                                imageVector = if (isFullscreen) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
                                contentDescription = if (isFullscreen) "Exit full screen" else "Expand full screen",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenProviderSettings,
                        modifier = Modifier.testTag("ai_chat_settings_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "AI provider settings",
                            tint = TextSecondary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    if (messages.isNotEmpty()) {
                        IconButton(
                            onClick = onClearChat,
                            modifier = Modifier.testTag("ai_chat_clear"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Clear conversation",
                                tint = TextSecondary,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    if (onClose != null) {
                        IconButton(
                            onClick = onMinimize ?: onClose,
                            modifier = Modifier.testTag("ai_chat_close"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Minimize",
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            // --- Sleek Compact Control Strip: Mode + Readable Model + Memory ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AiModeSegmentedTabs(
                    activeMode = activeChatMode,
                    onSelectMode = onSelectChatMode,
                    modifier = Modifier.width(94.dp),
                    showSubtitle = false,
                    compact = true,
                )

                Surface(
                    onClick = {
                        if (activeProviderLabel.equals("Gemini", ignoreCase = true)) showModelPicker = true
                        else onOpenProviderSettings()
                    },
                    shape = RoundedCornerShape(9.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, StudioOutlineSubtle),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .height(34.dp)
                        .testTag("ai_model_picker_chip"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (isBusy) OnionPrevBlue else StudioSuccess),
                        )
                        Text(
                            text = displayedModel,
                            color = TextPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = "Change model",
                            tint = TextSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }

                Surface(
                    onClick = { showMemorySheet = true },
                    shape = RoundedCornerShape(9.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, if (aiMemory.hasContent) OnionPrevBlue.copy(alpha = 0.4f) else StudioOutlineSubtle),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(34.dp)
                        .testTag("ai_memory_chip"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Memory,
                            contentDescription = "Studio memory",
                            tint = if (approachingLimit) StudioWarning else if (aiMemory.hasContent) OnionPrevBlue else TextTertiary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "${estimatedTokens}t",
                            color = if (approachingLimit) StudioWarning else TextSecondary,
                            fontSize = 10.sp,
                            fontFamily = MonoFontFamily,
                            maxLines = 1,
                        )
                    }
                }
                // Full-permission indicator: the user granted the AI the right to run
                // destructive actions, so no approval prompt will appear above the input.
                if (artistState.autoApproveDestructive) {
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = Color(0xFFFFD166).copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, Color(0xFFFFD166).copy(alpha = 0.6f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(34.dp)
                            .testTag("ai_full_permission_chip"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = "AI has full permission",
                                tint = Color(0xFFFFD166),
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "Full perm",
                                color = Color(0xFFFFD166),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = StudioOutlineSubtle, thickness = 1.dp)
        }

        // Collapsible AI Animation Director / Artist Activity Panel (auto-opens on resume-ready task)
        val activeArtistTask = artistState.task
        if (activeArtistTask != null) {
            val dirSum = artistState.directorSummary
            Surface(
                onClick = { showDirectorPanel = !showDirectorPanel },
                color = StudioSurfaceHigh,
                border = BorderStroke(
                    1.dp,
                    when {
                        dirSum?.hasUnfinishedResume == true -> OnionPrevBlue.copy(alpha = 0.55f)
                        dirSum != null && dirSum.continuityDefectCount > 0 -> Color(0xFFFFD166).copy(alpha = 0.55f)
                        else -> BrandPink.copy(alpha = 0.38f)
                    },
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("ai_director_toggle_chip"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = buildString {
                            append(if (dirSum?.hasUnfinishedResume == true) "Resume Task" else "Director")
                            append(" · ")
                            append("${activeArtistTask.progressPercent}%")
                            if (dirSum != null && dirSum.overallStatusLabel.isNotBlank()) append(" · ${dirSum.overallStatusLabel}")
                        },
                        color = if (dirSum?.hasUnfinishedResume == true) OnionPrevBlue else TextPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (dirSum != null && dirSum.checkpointCount > 0) {
                        Text(
                            text = "${dirSum.checkpointCount} cp",
                            color = TextSecondary,
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                        )
                    }
                    val dirCanRetry = !artistState.isRunning && !activeArtistTask.isCompleted && (
                        activeArtistTask.isPaused ||
                            activeArtistTask.isStopped ||
                            dirSum?.overallStatusLabel?.equals("Blocked", ignoreCase = true) == true
                        )
                    if (dirCanRetry) {
                        Surface(
                            onClick = onRetryResumeAiArtist,
                            shape = RoundedCornerShape(6.dp),
                            color = BrandPink,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("ai_director_bar_retry_btn"),
                        ) {
                            Text(
                                text = "Retry",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                    Text(
                        text = if (showDirectorPanel) "Hide" else "Manage",
                        color = BrandPink,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            AnimatedVisibility(visible = showDirectorPanel) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 440.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    AiArtistActivityPanel(
                        state = artistState,
                        onSelectRunMode = onSelectArtistRunMode,
                        onStartArtist = onStartAiArtist,
                        onPauseToggle = onPauseResumeAiArtist,
                        onStop = onStopAiArtist,
                        onUndoLastStage = onUndoAiArtistStep,
                        onSendSteering = onSendAiArtistSteering,
                        onDismissTask = onDismissAiArtist,
                        onCollapse = { showDirectorPanel = false },
                        onRetryResume = onRetryResumeAiArtist,
                        onRollbackAiTask = onRollbackAiTask,
                        availableLayers = availableLayers,
                        onAcceptStage = onAcceptAiStage,
                        onSkipStage = onSkipAiStage,
                        onReassignStageLayer = onReassignAiStageLayer,
                    )
                }
            }
        }

        // Expandable Script-to-Multi-Scene Animatic builder
        AnimatedVisibility(visible = showAnimaticBuilder) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, StudioOutline),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Multi-Scene Animatic Builder", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("$animaticScenes scenes", color = TextTertiary, fontFamily = MonoFontFamily, fontSize = 11.sp)
                        }
                        OutlinedTextField(
                            value = animaticPremise,
                            onValueChange = { animaticPremise = it.take(180) },
                            placeholder = { Text("Describe the story premise…", color = TextTertiary, fontSize = 13.sp) },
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
                                    color = if (animaticScenes == count) StudioSurfaceHighest else StudioSurface,
                                    border = BorderStroke(1.dp, if (animaticScenes == count) OnionPrevBlue else StudioOutlineSubtle),
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                        Text("${count}S", color = if (animaticScenes == count) TextPrimary else TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                            Surface(
                                onClick = { animaticGenBgs = !animaticGenBgs },
                                shape = RoundedCornerShape(8.dp),
                                color = if (animaticGenBgs) StudioSurfaceHighest else StudioSurface,
                                border = BorderStroke(1.dp, if (animaticGenBgs) BrandPink.copy(alpha = 0.7f) else StudioOutlineSubtle),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                    Text(if (animaticGenBgs) "BG On" else "BG Off", color = if (animaticGenBgs) TextPrimary else TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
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
                                colors = ButtonDefaults.buttonColors(containerColor = TextPrimary),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("generate_animatic_btn"),
                            ) {
                                Text("Generate", color = StudioBlack, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                            }
                        }
                    }
                }
            }
        }

        // --- Full-Height Editorial Conversation Stream ---
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (messages.isEmpty()) {
                item(key = "welcome_card") {
                    Box(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                        AiWelcomeCard(
                            mode = activeChatMode,
                            providerLabel = activeProviderLabel,
                            modelLabel = displayedModel,
                            supportsVision = activeModelSupportsVision,
                            memory = aiMemory,
                            onPickPrompt = { prompt, withFrame ->
                                if (isBusy) return@AiWelcomeCard
                                attachFrame = withFrame && activeModelSupportsVision
                                inputText = prompt
                            },
                            onOpenMemory = { showMemorySheet = true },
                        )
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                    AiMessageBubble(
                        message = msg,
                        isBusy = isBusy,
                        onExecutePlan = onExecutePlan,
                        onAnswerQuestion = { answer -> onAnswerQuestion(msg, answer) },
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
            }

            val hasLiveRunningTool = messages.lastOrNull()?.toolBlocks?.any {
                it.status == AiToolCallStatus.RUNNING
            } == true
            val isPacingOrRetrying = thinkingLabel.contains("Retrying", ignoreCase = true) ||
                thinkingLabel.contains("Spacing", ignoreCase = true)
            if (isThinking && (!hasLiveRunningTool || isPacingOrRetrying)) {
                item(key = "thinking_bubble") {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            color = if (isPacingOrRetrying) StudioWarning else OnionPrevBlue,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = thinkingLabel.ifBlank {
                                if (activeChatMode == AiChatMode.PLAN) "Reviewing project context and drafting plan…"
                                else "Analyzing canvas and preparing actions…"
                            },
                            color = if (isPacingOrRetrying) StudioWarning else TextSecondary,
                            fontSize = 12.5.sp,
                            fontFamily = MonoFontFamily,
                        )
                    }
                }
            }
        }

        // --- Professional Docked Composer ---
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioSurface),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HorizontalDivider(color = StudioOutlineSubtle, thickness = 1.dp)

            AnimatedVisibility(
                visible = showQuickTools,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AI_QUICK_TOOL_PROMPTS.forEach { tool ->
                        Surface(
                            onClick = {
                                if (isBusy) return@Surface
                                if (tool.id == "animatic") {
                                    showAnimaticBuilder = !showAnimaticBuilder
                                } else {
                                    attachFrame = tool.attachFrame && activeModelSupportsVision
                                    inputText = tool.prefillPrompt
                                }
                                showQuickTools = false
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = StudioSurfaceHigh,
                            border = BorderStroke(1.dp, StudioOutlineSubtle),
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
                                    color = TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (effectiveAttachFrame) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(StudioSurfaceHigh)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(Icons.Rounded.Visibility, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(13.dp))
                        Text(
                            text = "Frame F${currentFrameIndex + 1} attached",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            fontFamily = MonoFontFamily,
                        )
                    }
                }

                // Destructive-action approval.
                //
                // This must be impossible to miss: the task pauses until the user answers, so
                // the prompt is anchored directly above the input area (always visible, never
                // buried in the chat log) instead of hiding inside the collapsible artist panel.
                val pendingApproval = artistState.task?.awaitingConfirmation
                AnimatedVisibility(
                    visible = pendingApproval != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    pendingApproval?.let { approval ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFFFD166).copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, Color(0xFFFFD166).copy(alpha = 0.8f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_approval_prompt"),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = Color(0xFFFFD166),
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = "Approval needed",
                                        color = Color(0xFFFFD166),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = MonoFontFamily,
                                    )
                                }
                                Text(
                                    text = approval.title,
                                    color = TextPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = approval.detail,
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onResolveAiArtistConfirm(false) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("ai_approval_reject"),
                                        shape = RoundedCornerShape(10.dp),
                                    ) {
                                        Text("Decline (Skip)", color = TextPrimary, fontSize = 12.sp)
                                    }
                                    Button(
                                        onClick = { onResolveAiArtistConfirm(true) },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD166)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("ai_approval_approve"),
                                        shape = RoundedCornerShape(10.dp),
                                    ) {
                                        Text(
                                            "Approve",
                                            color = Color(0xFF1A1404),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, if (isBusy) OnionPrevBlue.copy(alpha = 0.45f) else StudioOutline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 38.dp, max = 132.dp)
                                .padding(end = 8.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (inputText.isEmpty()) {
                                Text(
                                    text = when {
                                        isBusy -> "Steer the agent while it works…"
                                        activeChatMode == AiChatMode.PLAN -> "Describe what to plan…"
                                        else -> "Ask Assistant to draw, edit, or animate…"
                                    },
                                    color = TextTertiary,
                                    fontSize = 14.sp,
                                )
                            }
                            BasicTextField(
                                value = inputText,
                                onValueChange = { inputText = it },
                                textStyle = TextStyle(
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                ),
                                cursorBrush = SolidColor(TextPrimary),
                                maxLines = 5,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_chat_input"),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = { showQuickTools = !showQuickTools },
                                modifier = Modifier.testTag("ai_quick_tools_toggle"),
                            ) {
                                Icon(
                                    imageVector = if (showQuickTools) Icons.Rounded.Close else Icons.Rounded.Add,
                                    contentDescription = "Quick prompts",
                                    tint = if (showQuickTools) TextPrimary else TextSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }

                            IconButton(
                                onClick = {
                                    if (activeModelSupportsVision) attachFrame = !attachFrame
                                },
                                enabled = activeModelSupportsVision,
                                modifier = Modifier.testTag("ai_attach_frame_btn"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Image,
                                    contentDescription = if (activeModelSupportsVision) "Attach current frame" else "Frame attachment unavailable for text-only model",
                                    tint = when {
                                        !activeModelSupportsVision -> TextTertiary.copy(alpha = 0.45f)
                                        effectiveAttachFrame -> OnionPrevBlue
                                        else -> TextSecondary
                                    },
                                    modifier = Modifier.size(19.dp),
                                )
                            }

                            if (!activeModelSupportsVision) {
                                Text(
                                    text = "Text-only",
                                    color = TextTertiary,
                                    fontSize = 10.sp,
                                    fontFamily = MonoFontFamily,
                                )
                            }

                            Spacer(Modifier.weight(1f))

                            val canSend = inputText.isNotBlank()
                            if (isBusy && canSend) {
                                IconButton(
                                    onClick = {
                                        val msg = inputText.trim()
                                        if (msg.isNotEmpty()) {
                                            if (artistState.isRunning) onSendAiArtistSteering(msg)
                                            else onSendMessage(msg, false)
                                            inputText = ""
                                        }
                                    },
                                    modifier = Modifier.testTag("ai_chat_steer_btn"),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(TextPrimary),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowUpward,
                                            contentDescription = "Send steering note",
                                            tint = StudioBlack,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }

                            AnimatedContent(
                                targetState = isBusy,
                                transitionSpec = { fadeIn() togetherWith fadeOut() },
                                label = "send_stop_swap",
                            ) { running ->
                                if (running) {
                                    IconButton(
                                        onClick = {
                                            if (artistState.isRunning) onStopAiArtist()
                                            onStopGeneration()
                                        },
                                        modifier = Modifier.testTag("ai_chat_stop_btn"),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(StudioError),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Stop,
                                                contentDescription = "Stop generation",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                } else {
                                    IconButton(
                                        onClick = {
                                            val msg = inputText.trim()
                                            if (msg.isNotEmpty()) {
                                                onSendMessage(msg, effectiveAttachFrame)
                                                inputText = ""
                                                showQuickTools = false
                                            }
                                        },
                                        enabled = canSend,
                                        modifier = Modifier.testTag("ai_chat_send_btn"),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (canSend) TextPrimary else StudioSurfaceHighest),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ArrowUpward,
                                                contentDescription = "Send",
                                                tint = if (canSend) StudioBlack else TextTertiary,
                                                modifier = Modifier.size(18.dp),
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

@Composable
private fun AiWelcomeCard(
    mode: AiChatMode,
    providerLabel: String,
    modelLabel: String,
    supportsVision: Boolean,
    memory: AiLongTermMemory,
    onPickPrompt: (prompt: String, attachFrame: Boolean) -> Unit,
    onOpenMemory: () -> Unit,
) {
    val starters = if (mode == AiChatMode.PLAN) {
        listOf(
            Triple("Check my current canvas and plan a layered character illustration with lighting, palette, and line art", true, "Plan a character illustration"),
            Triple("Plan a 4-stage atmospheric background with depth, parallax layers, and subtle lighting", false, "Plan a background scene"),
            Triple("Plan a 12-frame jump animation with anticipation, squash and stretch, and secondary motion", false, "Plan a jump animation"),
            Triple("Review what exists in the project and recommend the highest-impact polish steps", true, "Audit scene and suggest next steps"),
        )
    } else {
        listOf(
            Triple("Inspect the canvas, outline the steps, and draw a layered 2D character with shading", false, "Draw a layered character"),
            Triple("Create a 6-frame cel-shaded running cycle animation clip with transparent background", false, "Generate an animation clip"),
            Triple("Generate a transparent cutout prop asset ready to composite on the canvas", false, "Create a cutout asset"),
            Triple("Restyle the current frame into clean cel-shaded production artwork keeping the pose", true, "Restyle current frame"),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 28.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(StudioSurfaceHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (mode == AiChatMode.PLAN) Icons.Rounded.Route else Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                text = if (mode == AiChatMode.PLAN) "Plan your next sequence" else "How can I help with this scene?",
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 19.sp,
            )
            Text(
                text = if (mode == AiChatMode.PLAN) {
                    "Read-only planning using $providerLabel · $modelLabel"
                } else {
                    "Inspects existing layers first · $providerLabel · $modelLabel" + if (!supportsVision) " (text-only)" else ""
                },
                color = TextSecondary,
                fontSize = 12.5.sp,
            )
        }

        if (memory.hasContent) {
            Surface(
                onClick = onOpenMemory,
                shape = RoundedCornerShape(10.dp),
                color = StudioSurface,
                border = BorderStroke(1.dp, StudioOutlineSubtle),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Memory, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(16.dp))
                    Text(
                        text = "Project memory active · ${memory.achievedItems.size} completed · ${memory.nextSteps.size} queued",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text("Inspect", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            starters.forEach { (prompt, withFrame, title) ->
                Surface(
                    onClick = { onPickPrompt(prompt, withFrame) },
                    shape = RoundedCornerShape(12.dp),
                    color = StudioSurface,
                    border = BorderStroke(1.dp, StudioOutlineSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(title, color = TextPrimary, fontWeight = FontWeight.Medium, fontSize = 13.5.sp)
                            Text(prompt, color = TextTertiary, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = TextTertiary,
                            modifier = Modifier.size(16.dp),
                        )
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
    onAnswerQuestion: (String) -> Unit,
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
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HorizontalDivider(color = StudioOutlineSubtle, modifier = Modifier.weight(1f))
            Surface(
                onClick = onOpenMemory,
                shape = RoundedCornerShape(8.dp),
                color = StudioSurface,
                border = BorderStroke(1.dp, StudioOutlineSubtle),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(Icons.Rounded.Compress, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(13.dp))
                    Text(message.text, color = TextSecondary, fontSize = 11.sp, fontFamily = MonoFontFamily)
                }
            }
            HorizontalDivider(color = StudioOutlineSubtle, modifier = Modifier.weight(1f))
        }
        return
    }

    val isUser = message.role == AiChatRole.USER
    val toolBlocks = message.toolBlocks

    if (isUser) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Surface(
                shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 14.dp, bottomEnd = 4.dp),
                color = StudioSurfaceHigh,
                border = BorderStroke(1.dp, StudioOutline),
                modifier = Modifier.widthIn(max = 520.dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (message.attachedFrameLabel != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Rounded.Visibility, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(12.dp))
                            Text(
                                text = message.attachedFrameLabel,
                                color = TextSecondary,
                                fontSize = 10.sp,
                                fontFamily = MonoFontFamily,
                            )
                        }
                    }
                    Text(
                        text = message.text,
                        color = TextPrimary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    )
                }
            }
        }
        return
    }

    // Editorial full-width assistant response directly on dark studio backdrop
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            message.isError -> StudioError
                            message.mode == AiChatMode.PLAN -> OnionPrevBlue
                            else -> BrandPink
                        }
                    ),
            )
            Text(
                text = if (message.mode == AiChatMode.PLAN) "Assistant · Plan" else "Assistant",
                color = TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (message.modelLabel.isNotBlank()) {
                Text(
                    text = message.modelLabel,
                    color = TextTertiary,
                    fontSize = 10.5.sp,
                    fontFamily = MonoFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
                        .height(124.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(StudioSurface),
                ) {
                    Image(
                        bitmap = vBmp.asImageBitmap(),
                        contentDescription = "Canvas inspection preview",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = StudioBlack.copy(alpha = 0.72f),
                        modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                    ) {
                        Text(
                            text = "Canvas frame",
                            color = TextPrimary,
                            fontSize = 10.sp,
                            fontFamily = MonoFontFamily,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }

        // Collapsible think-first reasoning trace
        if (message.thought.isNotBlank()) {
            AiThoughtStrip(thought = message.thought)
        }

        // Rich expandable tool-call execution log
        if (toolBlocks.isNotEmpty()) {
            AiToolCallsBlockCard(
                blocks = toolBlocks,
                initiallyExpanded = toolBlocks.size <= 3,
            )
        }

        // Message prose or refined error banner
        if (message.isError) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = StudioError.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, StudioError.copy(alpha = 0.38f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = StudioError, modifier = Modifier.size(16.dp))
                        Text(
                            text = message.text,
                            color = TextPrimary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                        )
                    }
                    AiErrorActionRow(
                        isMaxTokenError = message.isMaxTokenError,
                        canRetry = message.canRetry,
                        onRetry = { onRetry(false) },
                        onCompactAndRetry = { onRetry(true) },
                    )
                }
            }
        } else {
            Text(
                text = message.text,
                color = TextPrimary,
                fontSize = 14.sp,
                lineHeight = 21.sp,
            )
            if (message.isResumeTaskRetry && message.canRetry) {
                Button(
                    onClick = { onRetry(false) },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("ai_msg_retry_resume_btn"),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Retry & Continue Where Stopped", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                }
            }
        }

        // Structured Plan Card
        if (message.planCard != null) {
            AiPlanCardView(
                plan = message.planCard,
                isBusy = isBusy,
                onExecutePlan = onExecutePlan,
            )
        }

        // Interactive Clarifying Question Card (e.g. Anime vs Cartoon)
        if (message.questionCard != null) {
            AiQuestionCardView(
                question = message.questionCard,
                isBusy = isBusy,
                onSelectOption = onAnswerQuestion,
            )
        }

        // Generated Animated Clip or Raster Image Preview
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
                        .height(180.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (message.generatedIsCutout) Color(0xFF1D202A) else Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Generated AI asset",
                        modifier = Modifier.fillMaxSize().padding(if (message.generatedIsCutout) 8.dp else 0.dp),
                        contentScale = if (message.generatedIsCutout) ContentScale.Fit else ContentScale.Crop,
                    )
                }
                if (message.generatedIsCutout) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { onAddRasterAssetLayer(message.generatedImagePath, assetTitle) },
                            modifier = Modifier.weight(1.2f).heightIn(min = 48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = TextPrimary),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text("Add Layer", color = StudioBlack, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                        }
                        OutlinedButton(
                            onClick = { onSaveRasterAsset(message.generatedImagePath, assetTitle, true) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            border = BorderStroke(1.dp, StudioOutline),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text("Save Asset", color = TextPrimary, fontSize = 12.5.sp)
                        }
                    }
                } else {
                    Button(
                        onClick = { onSetImageAsBgLayer(message.generatedImagePath) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TextPrimary),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text("Add as Background Layer", color = StudioBlack, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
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
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Preview", color = TextPrimary, fontSize = 12.5.sp)
                }
                Button(
                    onClick = onExportVideoNow,
                    modifier = Modifier.weight(1.2f).heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = StudioSurfaceHighest),
                    border = BorderStroke(1.dp, StudioOutline),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Icon(Icons.Rounded.Movie, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Export MP4", color = TextPrimary, fontWeight = FontWeight.Medium, fontSize = 12.5.sp)
                }
            }
        }
    }
}
