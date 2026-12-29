package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ClipActionType
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import com.example.engine.AnimationQcEngine
import com.example.engine.PathEditEngine
import com.example.engine.QcSeverity
import com.example.engine.SkeletonEngine
import com.example.engine.SvgAndGameExportEngine
import com.example.engine.WeightBrushMode
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.addCanvasAnnotation
import com.example.viewmodel.applyPathEditToSelected
import com.example.viewmodel.applySemanticTweenFromCurrentFrame
import com.example.viewmodel.autoWeightSelectedElement
import com.example.viewmodel.createClipPreset
import com.example.viewmodel.createLocalBridgeSession
import com.example.viewmodel.createRigPreset
import com.example.viewmodel.deleteAnimationClip
import com.example.viewmodel.deleteCanvasAnnotation
import com.example.viewmodel.deleteSkeleton
import com.example.viewmodel.paintWeightBrushOnSelectedElement
import com.example.viewmodel.resetSkeletonRestPose
import com.example.viewmodel.revokeLocalBridgeSession
import com.example.viewmodel.rigidAttachSelectedElement
import com.example.viewmodel.saveSkeletonPoseKeyframe
import com.example.viewmodel.toggleCanvasAnnotationResolved
import com.example.viewmodel.updateBoneRotation
import com.example.viewmodel.updateIkTargetAndSolve
import com.example.viewmodel.updateSelectedElementSemantics

enum class StudioRoadmapTab(val label: String, val icon: ImageVector) {
    RIG("Rig", Icons.Rounded.AccessibilityNew),
    PATH("Path", Icons.Rounded.Gesture),
    NOTES("Notes", Icons.Rounded.EditNote),
    INSPECT("Inspect", Icons.Rounded.Visibility),
    CLIPS("Clips & QC", Icons.Rounded.MovieFilter),
}

/**
 * Thin host composable wired to [com.example.viewmodel.EditorViewModel] so callers
 * (like `EditorScreen`) stay compact and well under JVM method-size limits.
 */
@Composable
fun StudioAnimationLabHost(
    viewModel: com.example.viewmodel.EditorViewModel,
    project: ProjectData,
    currentFrameIndex: Int,
    activeLayerIndex: Int,
    selectedElementId: String?,
    initialTab: StudioRoadmapTab,
    onDismiss: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    StudioRoadmapHubDialog(
        project = project,
        currentFrameIndex = currentFrameIndex,
        activeLayerIndex = activeLayerIndex,
        selectedElementId = selectedElementId,
        initialTab = initialTab,
        showMotionArc = uiState.showMotionArc,
        showRigOverlay = uiState.showRigOverlay,
        onToggleMotionArc = { viewModel.toggleMotionArc() },
        onToggleRigOverlay = { viewModel.toggleRigOverlay() },
        onJumpToFrame = { idx -> viewModel.selectFrame(idx) },
        onCreateRigPreset = { viewModel.createRigPreset(it) },
        onDeleteSkeleton = { id -> with(viewModel) { deleteSkeleton(id) } },
        onUpdateBoneRotation = { skId, bId, rot -> with(viewModel) { updateBoneRotation(skId, bId, rot) } },
        onUpdateIkTarget = { skId, tId, x, y, cw, en -> with(viewModel) { updateIkTargetAndSolve(skId, tId, x, y, cw, en) } },
        onUpdatePoleVector = { skId, tId, px, py -> with(viewModel) { updateIkTargetAndSolve(skId, tId, poleX = px, poleY = py, enabled = true) } },
        onAutoWeightSelected = { skId -> with(viewModel) { autoWeightSelectedElement(skId) } },
        onPaintWeightSelected = { skId, bId, mode, strength, cx, cy ->
            with(viewModel) { paintWeightBrushOnSelectedElement(skId, bId, mode, strength, cx, cy) }
        },
        onRigidAttachSelected = { skId, bId -> with(viewModel) { rigidAttachSelectedElement(skId, bId) } },
        onResetRestPose = { skId -> with(viewModel) { resetSkeletonRestPose(skId) } },
        onSavePoseKeyframe = { skId -> with(viewModel) { saveSkeletonPoseKeyframe(skId) } },
        onAddAnnotation = { txt, scoped, px, py -> with(viewModel) { addCanvasAnnotation(txt, scoped, px, py) } },
        onToggleAnnotationResolved = { id -> with(viewModel) { toggleCanvasAnnotationResolved(id) } },
        onDeleteAnnotation = { id -> with(viewModel) { deleteCanvasAnnotation(id) } },
        onApplyPathEdit = { label, transform -> with(viewModel) { applyPathEditToSelected(label, transform) } },
        onUpdateSemantics = { c, p, r -> with(viewModel) { updateSelectedElementSemantics(c, p, r) } },
        onCreateClipPreset = { act -> with(viewModel) { createClipPreset(act) } },
        onDeleteClip = { id -> with(viewModel) { deleteAnimationClip(id) } },
        onSemanticTween = { with(viewModel) { applySemanticTweenFromCurrentFrame(1) } },
        onCreateBridgeSession = { with(viewModel) { createLocalBridgeSession() } },
        onRevokeBridgeSession = { with(viewModel) { revokeLocalBridgeSession() } },
        onDismiss = onDismiss,
    )
}

/**
 * Unified dark-studio dialog exposing Klad-inspired rigging/weight-brush tools,
 * non-destructive path control-point editing, pinned canvas annotations,
 * reusable animation clips, live Motion QC, and SVG / Godot SpriteFrames export.
 */
@Composable
fun StudioRoadmapHubDialog(
    project: ProjectData,
    currentFrameIndex: Int,
    activeLayerIndex: Int,
    selectedElementId: String?,
    initialTab: StudioRoadmapTab = StudioRoadmapTab.RIG,
    showMotionArc: Boolean = true,
    showRigOverlay: Boolean = false,
    onToggleMotionArc: () -> Unit = {},
    onToggleRigOverlay: () -> Unit = {},
    onJumpToFrame: (Int) -> Unit = {},
    onCreateRigPreset: (humanoid: Boolean) -> Unit,
    onDeleteSkeleton: (String) -> Unit,
    onUpdateBoneRotation: (skeletonId: String, boneId: String, rotationDeg: Float) -> Unit,
    onUpdateIkTarget: (skeletonId: String, targetId: String, x: Float?, y: Float?, bendCw: Boolean?, enabled: Boolean?) -> Unit,
    onUpdatePoleVector: (skeletonId: String, targetId: String, poleX: Float, poleY: Float) -> Unit = { _, _, _, _ -> },
    onAutoWeightSelected: (skeletonId: String) -> Unit,
    onPaintWeightSelected: (skeletonId: String, boneId: String, mode: WeightBrushMode, strength: Float, cx: Float, cy: Float) -> Unit,
    onRigidAttachSelected: (skeletonId: String, boneId: String) -> Unit,
    onResetRestPose: (skeletonId: String) -> Unit,
    onSavePoseKeyframe: (skeletonId: String) -> Unit,
    onAddAnnotation: (text: String, frameScoped: Boolean, x: Float, y: Float) -> Unit,
    onToggleAnnotationResolved: (String) -> Unit,
    onDeleteAnnotation: (String) -> Unit,
    onApplyPathEdit: (label: String, transform: (StrokeElement) -> List<StrokeElement>) -> Unit,
    onUpdateSemantics: (characterId: String?, partId: String?, poseRole: String?) -> Unit,
    onCreateClipPreset: (ClipActionType) -> Unit,
    onDeleteClip: (String) -> Unit,
    onSemanticTween: () -> Unit = {},
    onCreateBridgeSession: () -> Unit = {},
    onRevokeBridgeSession: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    var activeTab by remember { mutableStateOf(initialTab) }
    val selectedElement = remember(project, currentFrameIndex, activeLayerIndex, selectedElementId) {
        if (selectedElementId == null) null
        else project.layers.getOrNull(activeLayerIndex)?.frames?.getOrNull(currentFrameIndex)
            ?.elements?.firstOrNull { it.id == selectedElementId }
            ?: project.layers.firstNotNullOfOrNull { l ->
                l.frames.getOrNull(currentFrameIndex)?.elements?.firstOrNull { it.id == selectedElementId }
            }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 680.dp)
                .testTag("studio_roadmap_hub_dialog"),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Animation Lab",
                            color = TextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Rigging, Weight Brush, Paths, Notes & Game Export",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("roadmap_hub_close_btn"),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close Animation Lab", tint = TextPrimary)
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Tabs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    StudioRoadmapTab.entries.forEach { tab ->
                        FilterChip(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            label = { Text(tab.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                            leadingIcon = {
                                Icon(tab.icon, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BrandPink.copy(alpha = 0.22f),
                                selectedLabelColor = TextPrimary,
                                selectedLeadingIconColor = BrandPink,
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("roadmap_tab_${tab.name.lowercase()}"),
                        )
                    }
                }

                HorizontalDivider(color = StudioOutline, modifier = Modifier.padding(vertical = 8.dp))

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when (activeTab) {
                        StudioRoadmapTab.RIG -> RigWorkspaceSection(
                            project = project,
                            currentFrameIndex = currentFrameIndex,
                            selectedElement = selectedElement,
                            onCreateRigPreset = onCreateRigPreset,
                            onDeleteSkeleton = onDeleteSkeleton,
                            onUpdateBoneRotation = onUpdateBoneRotation,
                            onUpdateIkTarget = onUpdateIkTarget,
                            onUpdatePoleVector = onUpdatePoleVector,
                            onAutoWeightSelected = onAutoWeightSelected,
                            onPaintWeightSelected = onPaintWeightSelected,
                            onRigidAttachSelected = onRigidAttachSelected,
                            onResetRestPose = onResetRestPose,
                            onSavePoseKeyframe = onSavePoseKeyframe,
                        )

                        StudioRoadmapTab.PATH -> PathEditSection(
                            project = project,
                            currentFrameIndex = currentFrameIndex,
                            element = selectedElement,
                            onApplyPathEdit = onApplyPathEdit,
                            onUpdateSemantics = onUpdateSemantics,
                        )

                        StudioRoadmapTab.NOTES -> AnnotationsSection(
                            project = project,
                            currentFrameIndex = currentFrameIndex,
                            onAddAnnotation = onAddAnnotation,
                            onToggleAnnotationResolved = onToggleAnnotationResolved,
                            onDeleteAnnotation = onDeleteAnnotation,
                        )

                        StudioRoadmapTab.INSPECT -> HumanInspectSection(
                            project = project,
                            currentFrameIndex = currentFrameIndex,
                            showMotionArc = showMotionArc,
                            showRigOverlay = showRigOverlay,
                            onToggleMotionArc = onToggleMotionArc,
                            onToggleRigOverlay = onToggleRigOverlay,
                            onCreateBridgeSession = onCreateBridgeSession,
                            onRevokeBridgeSession = onRevokeBridgeSession,
                        )

                        StudioRoadmapTab.CLIPS -> ClipsAndQcSection(
                            project = project,
                            currentFrameIndex = currentFrameIndex,
                            activeLayerIndex = activeLayerIndex,
                            onJumpToFrame = onJumpToFrame,
                            onCreateClipPreset = onCreateClipPreset,
                            onDeleteClip = onDeleteClip,
                            onSemanticTween = onSemanticTween,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RigWorkspaceSection(
    project: ProjectData,
    currentFrameIndex: Int,
    selectedElement: StrokeElement?,
    onCreateRigPreset: (Boolean) -> Unit,
    onDeleteSkeleton: (String) -> Unit,
    onUpdateBoneRotation: (String, String, Float) -> Unit,
    onUpdateIkTarget: (String, String, Float?, Float?, Boolean?, Boolean?) -> Unit,
    onUpdatePoleVector: (String, String, Float, Float) -> Unit,
    onAutoWeightSelected: (String) -> Unit,
    onPaintWeightSelected: (String, String, WeightBrushMode, Float, Float, Float) -> Unit,
    onRigidAttachSelected: (String, String) -> Unit,
    onResetRestPose: (String) -> Unit,
    onSavePoseKeyframe: (String) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = { onCreateRigPreset(false) },
            colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("rig_create_arm_btn"),
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Arm Rig", fontSize = 12.sp)
        }
        OutlinedButton(
            onClick = { onCreateRigPreset(true) },
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("rig_create_humanoid_btn"),
        ) {
            Icon(Icons.Rounded.AccessibilityNew, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Humanoid", fontSize = 12.sp)
        }
    }

    if (project.skeletons.isEmpty()) {
        InfoBanner("No rig yet. Create an Arm or full Humanoid skeleton to pose limbs with FK/IK and paint skin weights.")
        return
    }

    var selectedSkIdx by remember(project.skeletons.size) { mutableIntStateOf(0) }
    val sk = project.skeletons.getOrNull(selectedSkIdx.coerceIn(0, project.skeletons.lastIndex)) ?: return
    var selectedBoneId by remember(sk.id) { mutableStateOf(sk.bones.firstOrNull()?.id ?: "") }
    var brushMode by remember { mutableStateOf(WeightBrushMode.ADD) }
    var brushStrength by remember { mutableFloatStateOf(0.45f) }
    val (_, ikReach) = remember(sk) { SkeletonEngine.applyIkTargets(sk) }

    // Skeleton selector
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        project.skeletons.forEachIndexed { idx, s ->
            FilterChip(
                selected = idx == selectedSkIdx,
                onClick = { selectedSkIdx = idx },
                label = { Text("${s.name} (${s.bones.size})", fontSize = 11.sp) },
                modifier = Modifier.minimumInteractiveComponentSize(),
            )
        }
        IconButton(
            onClick = { onDeleteSkeleton(sk.id) },
            modifier = Modifier.testTag("rig_delete_skeleton_btn"),
        ) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete rig", tint = StudioError)
        }
    }

    // Rig action strip
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(
            onClick = { onResetRestPose(sk.id) },
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("rig_reset_rest_btn"),
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text("Rest Pose", fontSize = 11.sp)
        }
        Button(
            onClick = { onSavePoseKeyframe(sk.id) },
            colors = ButtonDefaults.buttonColors(containerColor = OnionPrevBlue),
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("rig_save_pose_kf_btn"),
        ) {
            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text("Key Pose (${sk.poseKeyframes.size})", fontSize = 11.sp)
        }
    }

    // Direct touch/stylus IK dragging & weight brush stage
    CardBox("Interactive Rig & Weight Stage") {
        InteractiveRigTouchStage(
            project = project,
            currentFrameIndex = currentFrameIndex,
            skeleton = sk,
            selectedBoneId = selectedBoneId,
            selectedElement = selectedElement,
            brushMode = brushMode,
            brushStrength = brushStrength,
            onDragIkTarget = { targetId, x, y ->
                onUpdateIkTarget(sk.id, targetId, x, y, null, true)
            },
            onDragPoleVector = { targetId, px, py ->
                onUpdatePoleVector(sk.id, targetId, px, py)
            },
            onPaintWeightAt = { cx, cy ->
                if (selectedBoneId.isNotBlank()) {
                    onPaintWeightSelected(sk.id, selectedBoneId, brushMode, brushStrength, cx, cy)
                }
            },
        )
    }

    // Bone list + FK Rotation
    CardBox("Bones (FK Rotation)") {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            sk.bones.forEach { bone ->
                FilterChip(
                    selected = bone.id == selectedBoneId,
                    onClick = { selectedBoneId = bone.id },
                    label = { Text(bone.name, fontSize = 11.sp) },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                )
            }
        }
        val activeBone = sk.bones.firstOrNull { it.id == selectedBoneId } ?: sk.bones.firstOrNull()
        if (activeBone != null) {
            Text(
                text = "${activeBone.name}: ${"%.0f".format(activeBone.poseTransform.localRotationDeg)}° " +
                    "(limit ${activeBone.constraint.minRotationDeg.toInt()}°..${activeBone.constraint.maxRotationDeg.toInt()}°)",
                color = TextSecondary,
                fontSize = 11.sp,
                fontFamily = MonoFontFamily,
            )
            Slider(
                value = activeBone.poseTransform.localRotationDeg.coerceIn(
                    activeBone.constraint.minRotationDeg,
                    activeBone.constraint.maxRotationDeg,
                ),
                onValueChange = { onUpdateBoneRotation(sk.id, activeBone.id, it) },
                valueRange = activeBone.constraint.minRotationDeg..activeBone.constraint.maxRotationDeg,
                colors = SliderDefaults.colors(thumbColor = BrandPink, activeTrackColor = BrandPink),
                modifier = Modifier.testTag("rig_fk_rotation_slider"),
            )
        }
    }

    // Klad-style Skinning Weight Brush
    CardBox("Weight Brush & Attachment") {
        if (selectedElement == null) {
            Text(
                "Select a stroke or shape on canvas first to bind skin weights or attach a rigid prop.",
                color = TextSecondary,
                fontSize = 11.sp,
            )
        } else {
            val activeBone = sk.bones.firstOrNull { it.id == selectedBoneId } ?: sk.bones.firstOrNull()
            Text(
                "Target: ${selectedElement.label ?: selectedElement.partId ?: "Stroke"} (${selectedElement.points.size} pts)",
                color = TextPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WeightBrushMode.entries.forEach { mode ->
                    FilterChip(
                        selected = brushMode == mode,
                        onClick = { brushMode = mode },
                        label = { Text(mode.label, fontSize = 11.sp) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("weight_brush_${mode.name.lowercase()}"),
                    )
                }
            }
            Text(
                "Strength: ${(brushStrength * 100).toInt()}%",
                color = TextSecondary,
                fontSize = 11.sp,
                fontFamily = MonoFontFamily,
            )
            Slider(
                value = brushStrength,
                onValueChange = { brushStrength = it },
                valueRange = 0.05f..1f,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { onAutoWeightSelected(sk.id) },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("rig_auto_weight_btn"),
                ) {
                    Text("Auto-Weight", fontSize = 11.sp)
                }
                if (activeBone != null) {
                    Button(
                        onClick = {
                            val cx = selectedElement.points.map { it.x }.average().toFloat()
                            val cy = selectedElement.points.map { it.y }.average().toFloat()
                            onPaintWeightSelected(sk.id, activeBone.id, brushMode, brushStrength, cx, cy)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5A3), contentColor = Color(0xFF0B1416)),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("rig_apply_weight_brush_btn"),
                    ) {
                        Icon(Icons.Rounded.Brush, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Paint", fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { onRigidAttachSelected(sk.id, activeBone.id) },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("rig_rigid_attach_btn"),
                    ) {
                        Text("Rigid", fontSize = 11.sp)
                    }
                }
            }
        }
    }

    // 2-Bone IK Targets
    if (sk.ikTargets.isNotEmpty()) {
        CardBox("2-Bone IK Targets") {
            sk.ikTargets.forEach { target ->
                val reachable = ikReach[target.id] ?: true
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(target.name, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        if (target.enabled && !reachable) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = StudioError.copy(alpha = 0.22f),
                            ) {
                                Text(
                                    "Clamped",
                                    color = StudioError,
                                    fontSize = 10.sp,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    Switch(
                        checked = target.enabled,
                        onCheckedChange = { onUpdateIkTarget(sk.id, target.id, null, null, null, it) },
                    )
                }
                if (target.enabled) {
                    Text(
                        "X=${"%.2f".format(target.targetX)}  Y=${"%.2f".format(target.targetY)}",
                        color = TextSecondary,
                        fontSize = 10.5.sp,
                        fontFamily = MonoFontFamily,
                    )
                    Slider(
                        value = target.targetX,
                        onValueChange = { onUpdateIkTarget(sk.id, target.id, it, target.targetY, null, true) },
                        valueRange = 0.05f..0.95f,
                    )
                    Slider(
                        value = target.targetY,
                        onValueChange = { onUpdateIkTarget(sk.id, target.id, target.targetX, it, null, true) },
                        valueRange = 0.05f..0.95f,
                    )
                    OutlinedButton(
                        onClick = { onUpdateIkTarget(sk.id, target.id, null, null, !target.bendClockwise, true) },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Text(if (target.bendClockwise) "Bend: Clockwise" else "Bend: Counter-CW", fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PathEditSection(
    project: ProjectData,
    currentFrameIndex: Int,
    element: StrokeElement?,
    onApplyPathEdit: (String, (StrokeElement) -> List<StrokeElement>) -> Unit,
    onUpdateSemantics: (String?, String?, String?) -> Unit,
) {
    if (element == null) {
        InfoBanner("Select a stroke or line on the canvas with the Select tool to edit control points, simplify, taper, split, or tag semantic part IDs.")
        return
    }
    var pointIdx by remember(element.id, element.points.size) { mutableIntStateOf(0) }
    val safeIdx = pointIdx.coerceIn(0, (element.points.size - 1).coerceAtLeast(0))
    val activePt = element.points.getOrNull(safeIdx)
    var charId by remember(element.id, element.characterId) { mutableStateOf(element.characterId.orEmpty()) }
    var partId by remember(element.id, element.partId) { mutableStateOf(element.partId.orEmpty()) }
    var poseRole by remember(element.id, element.poseRole) { mutableStateOf(element.poseRole.orEmpty()) }

    CardBox("Path Control Points (${element.points.size})") {
        if (element.points.size >= 2) {
            InteractivePathTouchStage(
                project = project,
                currentFrameIndex = currentFrameIndex,
                element = element,
                selectedPointIndex = safeIdx,
                onSelectPoint = { pointIdx = it },
                onDragPoint = { idx, nx, ny ->
                    pointIdx = idx
                    onApplyPathEdit("Move point") { listOf(PathEditEngine.movePoint(it, idx, nx, ny)) }
                },
            )
        }
        if (activePt != null && element.points.size >= 2) {
            Text(
                "Point #${safeIdx + 1}: (${"%.3f".format(activePt.x)}, ${"%.3f".format(activePt.y)})  p=${"%.2f".format(activePt.pressure)}",
                color = TextSecondary,
                fontSize = 11.sp,
                fontFamily = MonoFontFamily,
            )
            Slider(
                value = safeIdx.toFloat(),
                onValueChange = { pointIdx = it.toInt() },
                valueRange = 0f..element.points.lastIndex.toFloat().coerceAtLeast(1f),
            )
            Text("Move Point X", color = TextSecondary, fontSize = 10.sp)
            Slider(
                value = activePt.x,
                onValueChange = { nx ->
                    onApplyPathEdit("Move point") { listOf(PathEditEngine.movePoint(it, safeIdx, nx, activePt.y)) }
                },
                valueRange = 0f..1f,
            )
            Text("Move Point Y", color = TextSecondary, fontSize = 10.sp)
            Slider(
                value = activePt.y,
                onValueChange = { ny ->
                    onApplyPathEdit("Move point") { listOf(PathEditEngine.movePoint(it, safeIdx, activePt.x, ny)) }
                },
                valueRange = 0f..1f,
            )
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedButton(
                onClick = { onApplyPathEdit("Insert point") { listOf(PathEditEngine.insertPoint(it, safeIdx)) } },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("path_insert_btn"),
            ) { Text("Insert", fontSize = 11.sp) }
            OutlinedButton(
                onClick = { onApplyPathEdit("Delete point") { listOf(PathEditEngine.deletePoint(it, safeIdx)) } },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("path_delete_btn"),
            ) { Text("Delete", fontSize = 11.sp) }
            OutlinedButton(
                onClick = { onApplyPathEdit("Smooth path") { listOf(PathEditEngine.smoothPoints(it, passes = 2)) } },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("path_smooth_btn"),
            ) { Text("Smooth", fontSize = 11.sp) }
            OutlinedButton(
                onClick = { onApplyPathEdit("Simplify path") { listOf(PathEditEngine.simplifyPoints(it, 0.006f)) } },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("path_simplify_btn"),
            ) { Text("Simplify", fontSize = 11.sp) }
            OutlinedButton(
                onClick = { onApplyPathEdit("Taper stroke") { listOf(PathEditEngine.applyTaperProfile(it)) } },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("path_taper_btn"),
            ) { Text("Taper", fontSize = 11.sp) }
            OutlinedButton(
                onClick = {
                    onApplyPathEdit("Split path") { el ->
                        val split = PathEditEngine.splitPath(el, (el.points.size / 2).coerceAtLeast(1))
                        if (split != null) listOf(split.first, split.second) else listOf(el)
                    }
                },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("path_split_btn"),
            ) { Text("Split", fontSize = 11.sp) }
        }
    }

    CardBox("Semantic Correspondence IDs") {
        OutlinedTextField(
            value = charId,
            onValueChange = { charId = it },
            label = { Text("Character ID (e.g. hero)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = partId,
            onValueChange = { partId = it },
            label = { Text("Part ID (e.g. left_arm, beard)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = poseRole,
            onValueChange = { poseRole = it },
            label = { Text("Pose Role (e.g. contact, weapon)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { onUpdateSemantics(charId, partId, poseRole) },
            colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("path_save_semantics_btn"),
        ) {
            Text("Save Semantic IDs")
        }
    }
}

@Composable
private fun AnnotationsSection(
    project: ProjectData,
    currentFrameIndex: Int,
    onAddAnnotation: (String, Boolean, Float, Float) -> Unit,
    onToggleAnnotationResolved: (String) -> Unit,
    onDeleteAnnotation: (String) -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    var frameScoped by remember { mutableStateOf(true) }
    var showResolved by remember { mutableStateOf(false) }
    var pinX by remember { mutableFloatStateOf(0.5f) }
    var pinY by remember { mutableFloatStateOf(0.5f) }

    CardBox("Add Pinned Note (Never Exported)") {
        InteractiveNotePinStage(
            project = project,
            currentFrameIndex = currentFrameIndex,
            pinX = pinX,
            pinY = pinY,
            onMovePin = { x, y ->
                pinX = x
                pinY = y
            },
        )
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            label = { Text("Note for AI / Animator…") },
            modifier = Modifier.fillMaxWidth().testTag("annotation_input"),
            maxLines = 2,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Switch(checked = frameScoped, onCheckedChange = { frameScoped = it })
                Text(if (frameScoped) "Pin to F${currentFrameIndex + 1}" else "All frames", color = TextSecondary, fontSize = 11.sp)
            }
            Button(
                onClick = {
                    if (draft.isNotBlank()) {
                        onAddAnnotation(draft, frameScoped, pinX, pinY)
                        draft = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                modifier = Modifier.minimumInteractiveComponentSize().testTag("annotation_add_btn"),
            ) {
                Text("Add Note")
            }
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(
            selected = !showResolved,
            onClick = { showResolved = false },
            label = { Text("Active (${project.annotations.count { !it.isResolved }})", fontSize = 11.sp) },
            modifier = Modifier.minimumInteractiveComponentSize(),
        )
        FilterChip(
            selected = showResolved,
            onClick = { showResolved = true },
            label = { Text("Resolved (${project.annotations.count { it.isResolved }})", fontSize = 11.sp) },
            modifier = Modifier.minimumInteractiveComponentSize(),
        )
    }

    val filtered = project.annotations.filter { if (showResolved) it.isResolved else !it.isResolved }
    if (filtered.isEmpty()) {
        InfoBanner(if (showResolved) "No resolved notes yet." else "No active pinned notes.")
    } else {
        filtered.forEach { note ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = StudioSurfaceHigh,
                border = BorderStroke(1.dp, StudioOutline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(note.text, color = TextPrimary, fontSize = 12.sp)
                        Text(
                            text = if (note.frameIndex != null) "Frame ${note.frameIndex + 1}" else "All frames",
                            color = TextSecondary,
                            fontSize = 10.sp,
                            fontFamily = MonoFontFamily,
                        )
                    }
                    IconButton(onClick = { onToggleAnnotationResolved(note.id) }) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = if (note.isResolved) "Reopen note" else "Resolve note",
                            tint = if (note.isResolved) Color(0xFF00E5A3) else TextSecondary,
                        )
                    }
                    IconButton(onClick = { onDeleteAnnotation(note.id) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete note", tint = StudioError)
                    }
                }
            }
        }
    }
}

@Composable
private fun ClipsAndQcSection(
    project: ProjectData,
    currentFrameIndex: Int,
    activeLayerIndex: Int,
    onJumpToFrame: (Int) -> Unit,
    onCreateClipPreset: (ClipActionType) -> Unit,
    onDeleteClip: (String) -> Unit,
    onSemanticTween: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var qcReport by remember(project.updatedAt, currentFrameIndex) {
        mutableStateOf(AnimationQcEngine.evaluateProject(project, currentFrameIndex))
    }
    var exportPreviewTitle by remember { mutableStateOf<String?>(null) }
    var exportPreviewBody by remember { mutableStateOf("") }
    var exportFileName by remember { mutableStateOf("export.txt") }
    var exportMimeType by remember { mutableStateOf("text/plain") }

    // Direct M3 Semantic Tween trigger for humans
    if (project.frameCount >= 2 && currentFrameIndex < project.frameCount - 1) {
        CardBox("Semantic In-Between (Part IDs)") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Matches character/part IDs between F${currentFrameIndex + 1} and F${currentFrameIndex + 2}.",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onSemanticTween,
                    colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("semantic_tween_insert_btn"),
                ) {
                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tween", fontSize = 11.sp)
                }
            }
        }
    }

    // Clips creation
    CardBox("Reusable Animation Clips") {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(ClipActionType.WALK, ClipActionType.IDLE, ClipActionType.RUN, ClipActionType.JUMP, ClipActionType.ATTACK).forEach { act ->
                OutlinedButton(
                    onClick = { onCreateClipPreset(act) },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("clip_add_${act.name.lowercase()}"),
                ) {
                    Text("+ ${act.label}", fontSize = 11.sp)
                }
            }
        }
        if (project.animationClips.isEmpty()) {
            Text("No clips yet. Create a Walk Cycle or action clip with contact/passing markers.", color = TextSecondary, fontSize = 11.sp)
        } else {
            project.animationClips.forEach { clip ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(clip.name, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "F${clip.startFrame + 1}–F${clip.endFrame + 1} · ${clip.fps} FPS · ${if (clip.loop) "Loop" else "One-shot"} · ${clip.events.size} markers",
                                color = TextSecondary,
                                fontSize = 10.sp,
                                fontFamily = MonoFontFamily,
                            )
                        }
                        IconButton(
                            onClick = { onJumpToFrame(clip.startFrame.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))) },
                            modifier = Modifier.testTag("clip_jump_${clip.id}"),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Jump to clip start frame", tint = Color(0xFF00E5A3))
                        }
                        IconButton(onClick = { onDeleteClip(clip.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete clip", tint = StudioError)
                        }
                    }
                    if (clip.events.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            clip.events.forEach { ev ->
                                val evFrame = (ev.frameOffset + clip.startFrame).coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
                                FilterChip(
                                    selected = evFrame == currentFrameIndex,
                                    onClick = { onJumpToFrame(evFrame) },
                                    label = {
                                        Text(
                                            text = "F${evFrame + 1} ${ev.kind}",
                                            fontSize = 9.5.sp,
                                            fontFamily = MonoFontFamily,
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = OnionPrevBlue.copy(alpha = 0.28f),
                                        selectedLabelColor = TextPrimary,
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("clip_event_${clip.id}_$evFrame"),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // M6 Live Motion Diagnostics for human animators
    MotionDiagnosticsCard(project = project, activeLayerIndex = activeLayerIndex)

    // M7 Animation QC Report
    CardBox("Animation QC Gate") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    if (qcReport.passedGate) Icons.Rounded.Verified else Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = if (qcReport.passedGate) Color(0xFF00E5A3) else Color(0xFFFFB800),
                )
                Text(
                    "Score: ${qcReport.score}/100  (${if (qcReport.passedGate) "PASS" else "NEEDS FIX"})",
                    color = TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            OutlinedButton(
                onClick = { qcReport = AnimationQcEngine.evaluateProject(project, currentFrameIndex) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("qc_rerun_btn"),
            ) {
                Text("Re-check", fontSize = 11.sp)
            }
        }
        if (qcReport.findings.isEmpty()) {
            Text("All framing, rig, attachment, and motion checks passed cleanly.", color = Color(0xFF00E5A3), fontSize = 11.sp)
        } else {
            qcReport.findings.take(6).forEach { f ->
                val tint = when (f.severity) {
                    QcSeverity.BLOCKER -> StudioError
                    QcSeverity.WARNING -> Color(0xFFFFB800)
                    QcSeverity.INFO -> OnionPrevBlue
                }
                Text("• [${f.category.label}] ${f.message}", color = tint, fontSize = 11.sp)
            }
        }
    }

    // Klad-style Vector SVG & Godot SpriteFrames Export
    CardBox("Vector SVG & Game Engine Export") {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(
                onClick = {
                    exportPreviewTitle = "SVG Frame ${currentFrameIndex + 1}"
                    exportFileName = "frame_${currentFrameIndex + 1}.svg"
                    exportMimeType = "image/svg+xml"
                    exportPreviewBody = SvgAndGameExportEngine.exportFrameToSvg(project, currentFrameIndex)
                },
                colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("export_svg_btn"),
            ) {
                Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("SVG", fontSize = 11.sp)
            }
            Button(
                onClick = {
                    exportPreviewTitle = "Godot SpriteFrames (.tres)"
                    exportFileName = "sprite_frames.tres"
                    exportMimeType = "text/plain"
                    exportPreviewBody = SvgAndGameExportEngine.exportGodotSpriteFramesTres(project)
                },
                colors = ButtonDefaults.buttonColors(containerColor = OnionPrevBlue),
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("export_godot_tres_btn"),
            ) {
                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Godot .tres", fontSize = 11.sp)
            }
            OutlinedButton(
                onClick = {
                    exportPreviewTitle = "Atlas JSON Metadata"
                    exportFileName = "atlas_metadata.json"
                    exportMimeType = "application/json"
                    exportPreviewBody = SvgAndGameExportEngine.exportAtlasMetadataJson(project)
                },
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("export_atlas_json_btn"),
            ) {
                Text("Atlas JSON", fontSize = 11.sp)
            }
        }
        exportPreviewTitle?.let { title ->
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(
                        onClick = { clipboard.setText(AnnotatedString(exportPreviewBody)) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("export_copy_clipboard_btn"),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy export", modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy", fontSize = 11.sp)
                    }
                    Button(
                        onClick = {
                            shareExportTextFile(
                                context = context,
                                fileName = exportFileName,
                                mimeType = exportMimeType,
                                content = exportPreviewBody,
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5A3), contentColor = Color(0xFF0B1416)),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("export_share_file_btn"),
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share export file", modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share", fontSize = 11.sp)
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 150.dp)
                    .background(Color(0xFF0E1017), RoundedCornerShape(8.dp))
                    .padding(8.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = exportPreviewBody,
                    color = Color(0xFFD0D8E8),
                    fontSize = 10.sp,
                    fontFamily = MonoFontFamily,
                )
            }
        }
    }
}

@Composable
private fun CardBox(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = StudioSurfaceHigh,
        border = BorderStroke(1.dp, StudioOutline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(title, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun InfoBanner(text: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = StudioSurfaceHigh.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, StudioOutline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            color = TextSecondary,
            fontSize = 12.sp,
            modifier = Modifier.padding(12.dp),
        )
    }
}
