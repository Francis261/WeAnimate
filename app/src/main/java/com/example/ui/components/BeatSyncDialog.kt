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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import com.example.engine.BeatSyncEngine
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun BeatSyncDialog(
    frameCount: Int,
    fps: Int,
    onStampBeats: (bpm: Int, replaceExisting: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var bpm by remember { mutableIntStateOf(120) }
    var replaceExisting by remember { mutableStateOf(false) }
    val tapTimes = remember { mutableStateListOf<Long>() }
    val beatFrames = remember(frameCount, fps, bpm) {
        BeatSyncEngine.computeBeatFrames(frameCount, fps, bpm).toSet()
    }
    val framesPerBeat = remember(bpm, fps) {
        BeatSyncEngine.bpmToFramesPerBeat(bpm, fps)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .studioDialogWidth(maxWidth = 540.dp, horizontalPadding = 16.dp)
                .testTag("beat_sync_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = OnionPrevBlue)
                        Column {
                            Text("BPM Beat Markers", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("Sync bounces, flashes & SFX hits to music", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                // Giant Tap Tempo Pad
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(88.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            val now = System.currentTimeMillis()
                            if (tapTimes.isNotEmpty() && now - tapTimes.last() > 2200L) {
                                tapTimes.clear()
                            }
                            tapTimes.add(now)
                            if (tapTimes.size > 6) tapTimes.removeAt(0)
                            BeatSyncEngine.estimateBpmFromTaps(tapTimes)?.let { estimated ->
                                bpm = estimated
                            }
                        }
                        .testTag("tap_tempo_pad"),
                    shape = RoundedCornerShape(16.dp),
                    color = BrandPink.copy(alpha = 0.16f),
                    border = BorderStroke(1.5.dp, BrandPink.copy(alpha = 0.65f)),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Text(
                            text = "$bpm BPM",
                            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                        Text(
                            text = "TAP TO SET TEMPO · ${"%.1f".format(framesPerBeat)} frames/beat",
                            style = MaterialTheme.typography.labelSmall,
                            color = BrandPink,
                        )
                    }
                }

                Slider(
                    value = bpm.toFloat(),
                    onValueChange = { bpm = it.roundToInt() },
                    valueRange = 40f..220f,
                    colors = SliderDefaults.colors(thumbColor = OnionPrevBlue, activeTrackColor = OnionPrevBlue),
                    modifier = Modifier.testTag("bpm_slider"),
                )

                // Visual Beat Frame Strip
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, StudioOutline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Preview (${beatFrames.size} beat markers across $frameCount frames)",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            for (i in 0 until frameCount.coerceAtMost(48)) {
                                val isBeat = i in beatFrames
                                Box(
                                    modifier = Modifier
                                        .width(24.dp)
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isBeat) OnionPrevBlue.copy(alpha = 0.32f) else Color.White.copy(alpha = 0.05f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (isBeat) "B" else "${i + 1}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontFamily = MonoFontFamily,
                                            fontWeight = if (isBeat) FontWeight.Bold else FontWeight.Normal,
                                        ),
                                        color = if (isBeat) OnionPrevBlue else TextSecondary,
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Replace existing scene markers", style = MaterialTheme.typography.bodySmall, color = Color.White)
                    Switch(
                        checked = replaceExisting,
                        onCheckedChange = { replaceExisting = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = BrandPink),
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = StudioSurfaceHigh, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) { Text("Cancel") }
                    Button(
                        onClick = { onStampBeats(bpm, replaceExisting) },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1.4f).testTag("stamp_beats_button"),
                    ) { Text("Stamp ${beatFrames.size} Beats", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
