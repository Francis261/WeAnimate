package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.ViewTimeline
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ai.AiPaletteResult
import com.example.ai.AiStoryboardResult
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

sealed interface AiStudioUiState {
    data object Idle : AiStudioUiState
    data object Loading : AiStudioUiState
    data class Streaming(val text: String) : AiStudioUiState
    data class CritiqueReady(val text: String) : AiStudioUiState
    data class StoryboardReady(val result: AiStoryboardResult) : AiStudioUiState
    data class PaletteReady(val result: AiPaletteResult) : AiStudioUiState
    data class Error(val message: String) : AiStudioUiState
}

@Composable
fun AiStudioDialog(
    frameCount: Int,
    currentFrameIndex: Int,
    fps: Int,
    aiState: AiStudioUiState,
    onGenerateStoryboard: (idea: String) -> Unit,
    onApplyStoryboardMarkers: (AiStoryboardResult) -> Unit,
    onCritiqueCurrentFrame: (question: String) -> Unit,
    onGeneratePalette: (mood: String) -> Unit,
    onApplyGeneratedPalette: (AiPaletteResult) -> Unit,
    onClearState: () -> Unit,
    onDismiss: () -> Unit,
) {
    var activeTab by remember { mutableIntStateOf(0) } // 0=Storyboard, 1=Critique, 2=Palette
    var ideaInput by remember { mutableStateOf("") }
    var critiqueQuestion by remember { mutableStateOf("") }
    var moodInput by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .studioDialogWidth(maxWidth = 640.dp, horizontalPadding = 16.dp)
                .heightIn(max = 660.dp)
                .testTag("ai_studio_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(BrandPink.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = BrandPink,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("AI Studio Assistant", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text("F${currentFrameIndex + 1}/$frameCount · $fps FPS", color = TextSecondary, fontSize = 12.sp)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                // Tab bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        Triple(0, "Storyboard", Icons.Rounded.ViewTimeline),
                        Triple(1, "Critique", Icons.Rounded.RateReview),
                        Triple(2, "Palette", Icons.Rounded.Palette),
                    ).forEach { (id, label, icon) ->
                        val selected = activeTab == id
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) BrandPink.copy(alpha = 0.22f) else StudioSurfaceHigh)
                                .clickable {
                                    activeTab = id
                                    onClearState()
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp)
                                .testTag("ai_tab_$id"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (selected) BrandPink else TextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = label,
                                color = if (selected) BrandPink else TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }

                val isBusy = aiState is AiStudioUiState.Loading || aiState is AiStudioUiState.Streaming

                when (activeTab) {
                    0 -> {
                        OutlinedTextField(
                            value = ideaInput,
                            onValueChange = { ideaInput = it },
                            label = { Text("One-line animation idea") },
                            placeholder = { Text("e.g. A cat leaps onto a windowsill in the rain") },
                            modifier = Modifier.fillMaxWidth().testTag("ai_storyboard_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BrandPink,
                                unfocusedBorderColor = StudioOutline,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedLabelColor = BrandPink,
                                unfocusedLabelColor = TextSecondary,
                            ),
                            maxLines = 3,
                        )
                        Button(
                            onClick = { onGenerateStoryboard(ideaInput.trim()) },
                            enabled = ideaInput.isNotBlank() && !isBusy,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ai_storyboard_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Plan $frameCount-Frame Shot Breakdown", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                    1 -> {
                        Text(
                            text = "Analyzes your live canvas frame (F${currentFrameIndex + 1}) for staging, silhouettes, contrast, and motion tips.",
                            color = TextSecondary,
                            fontSize = 12.5.sp,
                        )
                        OutlinedTextField(
                            value = critiqueQuestion,
                            onValueChange = { critiqueQuestion = it },
                            label = { Text("Optional focus question") },
                            placeholder = { Text("e.g. How can I make this jump punchier?") },
                            modifier = Modifier.fillMaxWidth().testTag("ai_critique_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BrandPink,
                                unfocusedBorderColor = StudioOutline,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedLabelColor = BrandPink,
                                unfocusedLabelColor = TextSecondary,
                            ),
                            maxLines = 2,
                        )
                        Button(
                            onClick = { onCritiqueCurrentFrame(critiqueQuestion) },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ai_critique_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Critique Frame F${currentFrameIndex + 1}", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                    2 -> {
                        OutlinedTextField(
                            value = moodInput,
                            onValueChange = { moodInput = it },
                            label = { Text("Mood, scene, or style") },
                            placeholder = { Text("e.g. Sunset cyberpunk rooftop, cozy bakery") },
                            modifier = Modifier.fillMaxWidth().testTag("ai_palette_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BrandPink,
                                unfocusedBorderColor = StudioOutline,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedLabelColor = BrandPink,
                                unfocusedLabelColor = TextSecondary,
                            ),
                            maxLines = 2,
                        )
                        Button(
                            onClick = { onGeneratePalette(moodInput.trim()) },
                            enabled = moodInput.isNotBlank() && !isBusy,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ai_palette_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Generate 5-Color Palette", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Result / Status Surface
                when (aiState) {
                    AiStudioUiState.Idle -> Unit
                    AiStudioUiState.Loading -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = StudioSurfaceHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                CircularProgressIndicator(color = BrandPink, strokeWidth = 2.5.dp, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(10.dp))
                                Text("Thinking...", color = TextSecondary, fontSize = 13.sp)
                            }
                        }
                    }
                    is AiStudioUiState.Streaming -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = StudioSurfaceHigh,
                            border = BorderStroke(1.dp, BrandPink.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(color = BrandPink, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Live feedback...", color = BrandPink, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                                Text(aiState.text, color = TextPrimary, fontSize = 13.sp, lineHeight = 19.sp)
                            }
                        }
                    }
                    is AiStudioUiState.CritiqueReady -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = StudioSurfaceHigh,
                            border = BorderStroke(1.dp, OnionPrevBlue.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Director's Feedback", color = OnionPrevBlue, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                Text(aiState.text, color = TextPrimary, fontSize = 13.sp, lineHeight = 19.sp)
                            }
                        }
                    }
                    is AiStudioUiState.StoryboardReady -> {
                        val res = aiState.result
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = StudioSurfaceHigh,
                            border = BorderStroke(1.dp, StudioSuccess.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(res.summary, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                res.beats.forEach { beat ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(BrandPink.copy(alpha = 0.22f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                "F${beat.frameNumber}",
                                                color = BrandPink,
                                                fontFamily = MonoFontFamily,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text(beat.label, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                            if (beat.note.isNotBlank()) {
                                                Text(beat.note, color = TextSecondary, fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                                Button(
                                    onClick = { onApplyStoryboardMarkers(res) },
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ai_apply_markers_btn"),
                                    colors = ButtonDefaults.buttonColors(containerColor = StudioSuccess),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text("Add ${res.beats.size} Markers to Timeline", color = Color(0xFF0A140F), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    is AiStudioUiState.PaletteReady -> {
                        val pal = aiState.result
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = StudioSurfaceHigh,
                            border = BorderStroke(1.dp, StudioSuccess.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(pal.name, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                if (pal.moodNote.isNotBlank()) {
                                    Text(pal.moodNote, color = TextSecondary, fontSize = 12.sp)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    pal.colorsArgb.forEach { argb ->
                                        val hex = String.format("#%06X", (0xFFFFFF and argb.toInt()))
                                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(argb)),
                                            )
                                            Text(hex, color = TextSecondary, fontFamily = MonoFontFamily, fontSize = 9.5.sp)
                                        }
                                    }
                                }
                                Button(
                                    onClick = { onApplyGeneratedPalette(pal) },
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ai_apply_palette_btn"),
                                    colors = ButtonDefaults.buttonColors(containerColor = StudioSuccess),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text("Save & Apply Palette", color = Color(0xFF0A140F), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    is AiStudioUiState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = StudioError.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, StudioError.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth().testTag("ai_error_card"),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = StudioError, modifier = Modifier.size(18.dp))
                                Text(aiState.message, color = TextPrimary, fontSize = 12.5.sp)
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    border = BorderStroke(1.dp, StudioOutline),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Close", color = TextPrimary)
                }
            }
        }
    }
}
