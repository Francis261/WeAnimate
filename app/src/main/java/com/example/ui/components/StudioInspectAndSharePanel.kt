package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.ai.artist.ArtistInspectionRequest
import com.example.ai.artist.ArtistViewportMode
import com.example.ai.artist.AiStudioInspector
import com.example.data.model.ProjectData
import com.example.engine.MotionAnalysisEngine
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Human-facing inspection modes matching the AI Artist's exact vision tools so animators
 * can check readability, motion arcs, multi-frame rhythm, and loop seams directly.
 */
enum class HumanInspectPreset(
    val mode: ArtistViewportMode,
    val label: String,
    val description: String,
    val icon: ImageVector,
) {
    SILHOUETTE(
        mode = ArtistViewportMode.SILHOUETTE,
        label = "Silhouette",
        description = "High-contrast black-on-white pose check to verify clear shape & readability.",
        icon = Icons.Rounded.Contrast,
    ),
    MOTION_PATH(
        mode = ArtistViewportMode.MOTION_PATH,
        label = "Motion Path",
        description = "Draws semantic part trajectories, spacing dots, event diamonds & loop gap.",
        icon = Icons.Rounded.Route,
    ),
    CONTACT_SHEET(
        mode = ArtistViewportMode.CONTACT_SHEET,
        label = "2×2 Sheet",
        description = "Four sampled frames side by side to review key poses and pacing at a glance.",
        icon = Icons.Rounded.GridView,
    ),
    LOOP_SEAM(
        mode = ArtistViewportMode.LOOP_SEAM,
        label = "Loop Seam",
        description = "Compares Frame 1 (left) against the last frame (right) to catch loop pops.",
        icon = Icons.Rounded.Loop,
    ),
    FULL_CANVAS(
        mode = ArtistViewportMode.FULL_CANVAS,
        label = "Full Frame",
        description = "Clean full-frame preview without editor chrome or pinned notes.",
        icon = Icons.Rounded.Visibility,
    ),
}

@Composable
internal fun HumanInspectSection(
    project: ProjectData,
    currentFrameIndex: Int,
    showMotionArc: Boolean,
    showRigOverlay: Boolean,
    onToggleMotionArc: () -> Unit,
    onToggleRigOverlay: () -> Unit,
    onCreateBridgeSession: () -> Unit = {},
    onRevokeBridgeSession: () -> Unit = {},
) {
    var selectedPreset by remember { mutableStateOf(HumanInspectPreset.SILHOUETTE) }
    var refreshNonce by remember { mutableIntStateOf(0) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isRendering by remember { mutableStateOf(false) }

    LaunchedEffect(project.updatedAt, currentFrameIndex, selectedPreset, refreshNonce) {
        isRendering = true
        val bmp = withContext(Dispatchers.Default) {
            runCatching {
                AiStudioInspector.renderInspectionBitmap(
                    project = project,
                    frameIndex = currentFrameIndex,
                    request = ArtistInspectionRequest(mode = selectedPreset.mode),
                )
            }.getOrNull()
        }
        previewBitmap = bmp
        isRendering = false
    }

    // Live Canvas Overlay Controls (gives phone users the same switches as tablet sidebars)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = StudioSurfaceHigh,
        border = BorderStroke(1.dp, StudioOutline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Live Canvas Overlays", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Motion Arcs & Loop Seam", color = TextPrimary, fontSize = 12.sp)
                    Text("Trajectories, spacing dots & clip markers", color = TextSecondary, fontSize = 10.sp)
                }
                Switch(
                    checked = showMotionArc,
                    onCheckedChange = { onToggleMotionArc() },
                    modifier = Modifier.testTag("inspect_toggle_motion_arc"),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Skeleton & Rig Overlay", color = TextPrimary, fontSize = 12.sp)
                    Text("Bones, joint pivots & IK reach rings", color = TextSecondary, fontSize = 10.sp)
                }
                Switch(
                    checked = showRigOverlay,
                    onCheckedChange = { onToggleRigOverlay() },
                    modifier = Modifier.testTag("inspect_toggle_rig_overlay"),
                )
            }
        }
    }

    // Inspection View Selector
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = StudioSurfaceHigh,
        border = BorderStroke(1.dp, StudioOutline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Pose & Loop Inspector", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                OutlinedButton(
                    onClick = { refreshNonce++ },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("inspect_refresh_btn"),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh preview", modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Refresh", fontSize = 11.sp)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HumanInspectPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = selectedPreset == preset,
                        onClick = { selectedPreset = preset },
                        label = { Text(preset.label, fontSize = 11.sp) },
                        leadingIcon = { Icon(preset.icon, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BrandPink.copy(alpha = 0.22f),
                            selectedLabelColor = TextPrimary,
                            selectedLeadingIconColor = BrandPink,
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("inspect_mode_${preset.mode.name.lowercase()}"),
                    )
                }
            }

            Text(
                text = selectedPreset.description,
                color = TextSecondary,
                fontSize = 11.sp,
            )

            val ratio = if (selectedPreset == HumanInspectPreset.LOOP_SEAM) {
                (project.aspectRatio.coerceIn(0.45f, 2.25f) * 2f).coerceIn(1.2f, 2.6f)
            } else {
                project.aspectRatio.coerceIn(0.6f, 2.0f)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0E1017)),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = previewBitmap
                if (isRendering) {
                    CircularProgressIndicator(
                        color = BrandPink,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(28.dp),
                    )
                } else if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "${selectedPreset.label} inspection preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("inspect_preview_image"),
                    )
                } else {
                    Text(
                        "Unable to render preview for this frame.",
                        color = TextSecondary,
                        fontSize = 11.sp,
                    )
                }
            }

            Spacer(Modifier.height(2.dp))
            Text(
                text = "Frame ${currentFrameIndex + 1} of ${project.frameCount} · Pinned notes stay visible on canvas only and never appear in exports.",
                color = TextSecondary,
                fontSize = 10.sp,
                fontFamily = MonoFontFamily,
            )
        }
    }

    // Local authenticated agent bridge session card (in-process only, no unauthenticated network listener)
    var bridgeTick by remember { mutableIntStateOf(0) }
    val session = remember(bridgeTick, project.id) { com.example.viewmodel.StudioBridgeRuntime.activeSession }
    val isActive = session != null && !session.revoked && !session.cancelled &&
        session.projectId == project.id && System.currentTimeMillis() < session.expiresAtMs
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = StudioSurfaceHigh,
        border = BorderStroke(1.dp, StudioOutline),
        modifier = Modifier.fillMaxWidth().testTag("bridge_session_card"),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Local Agent Bridge", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = if (isActive) "ACTIVE" else "INACTIVE",
                    color = if (isActive) Color(0xFF00E5A3) else TextSecondary,
                    fontSize = 10.sp,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                text = if (isActive) {
                    "Scoped to this project (${session?.sessionId}) · in-process only, no open network port."
                } else {
                    "Create a project-scoped local session token for in-process StudioToolBridge commands."
                },
                color = TextSecondary,
                fontSize = 10.5.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        onCreateBridgeSession()
                        bridgeTick++
                    },
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("bridge_create_session_btn"),
                ) {
                    Text(if (isActive) "Rotate Token" else "Start Session", fontSize = 11.sp)
                }
                if (isActive) {
                    OutlinedButton(
                        onClick = {
                            onRevokeBridgeSession()
                            bridgeTick++
                        },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("bridge_revoke_session_btn"),
                    ) {
                        Text("Revoke", color = StudioError, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun MotionDiagnosticsCard(
    project: ProjectData,
    activeLayerIndex: Int,
) {
    val report = remember(project.updatedAt, activeLayerIndex) {
        val frames = project.layers.getOrNull(activeLayerIndex)?.frames.orEmpty()
        MotionAnalysisEngine.analyzeMotion(
            frames = frames,
            skeleton = project.skeletons.firstOrNull(),
            looping = true,
        )
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = StudioSurfaceHigh,
        border = BorderStroke(1.dp, StudioOutline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("motion_diagnostics_card"),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Motion Diagnostics", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "Loop gap: ${"%.3f".format(report.loopSeamDistance)}",
                    color = if (report.loopSeamDistance > 0.04f) Color(0xFFFFB800) else Color(0xFF00E5A3),
                    fontSize = 10.5.sp,
                    fontFamily = MonoFontFamily,
                )
            }
            if (report.isClean) {
                Text(
                    text = "Smooth motion on active layer — no sudden pops, slides, or IK reach issues found.",
                    color = Color(0xFF00E5A3),
                    fontSize = 11.sp,
                )
            } else {
                report.issues.take(5).forEach { issue ->
                    val tint = when {
                        issue.severity >= 0.7f -> StudioError
                        issue.severity >= 0.4f -> Color(0xFFFFB800)
                        else -> OnionPrevBlue
                    }
                    Text(
                        text = "• F${issue.frameIndex + 1} [${issue.kind.name}]: ${issue.detail}",
                        color = tint,
                        fontSize = 11.sp,
                    )
                }
            }
        }
    }
}

/**
 * Writes SVG, Godot `.tres`, or Atlas JSON exports into `filesDir/exports/` (covered by
 * `res/xml/file_paths.xml`) and launches the system share sheet via `FileProvider`.
 * Returns the saved [File] on success or `null` on failure.
 */
fun writeExportFile(context: Context, fileName: String, content: String): File? = runCatching {
    val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
    val dir = File(context.filesDir, "exports").apply { mkdirs() }
    val outFile = File(dir, safeName)
    outFile.writeText(content, Charsets.UTF_8)
    outFile
}.getOrNull()

fun shareExportTextFile(
    context: Context,
    fileName: String,
    mimeType: String,
    content: String,
): Boolean {
    val file = writeExportFile(context, fileName, content) ?: return false
    return runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share ${file.name}").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        true
    }.getOrDefault(false)
}
