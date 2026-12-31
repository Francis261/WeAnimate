package com.example.viewmodel

import com.example.ai.artist.AiArtistSceneLayoutEngine
import com.example.ai.artist.AiStudioBlueprintEngine
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.engine.SceneLightingEngine
import com.example.engine.SceneLightingPreset
import com.example.engine.SmartMotionPreset
import com.example.engine.SmartPartMotionEngine
import java.util.UUID

/**
 * Human-facing Smart Studio operations (editable blueprints with auto-staging,
 * part-aware one-tap animation, and unified scene lighting).
 *
 * Uses the exact same engines as Native AI Artist so human artists and the AI
 * collaborate seamlessly on identical vector elements with full Undo/Redo support.
 */
fun EditorViewModel.insertSmartBlueprint(
    preset: String,
    primaryHex: String = "",
    placeRelation: String = "",
    relativeTo: String = "",
    depthPlane: String = "",
    snapToSurface: Boolean = true,
    avoidOverlap: Boolean = true,
    scale: Float = 0.90f,
    features: String = "",
) {
    commitMutation(recordUndo = true) { project ->
        val fi = uiState.value.currentFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
        val bp = AiStudioBlueprintEngine.generateBlueprint(
            presetRaw = preset,
            centerX = 0.50f,
            centerY = 0.56f,
            scale = scale,
            aspectRatio = project.aspectRatio,
            primaryHex = primaryHex,
            hairHex = if (preset == "ANIME_BUST") primaryHex else "",
            features = features,
        )
        val existingNames = project.layers.map { it.name }.toSet()
        val uniqueName = generateUniqueLayerName(bp.displayName, existingNames)
        val staged = AiArtistSceneLayoutEngine.stageElements(
            elements = bp.elements,
            project = project,
            frameIndex = fi,
            layerName = uniqueName,
            placeRelation = placeRelation,
            relativeTo = relativeTo,
            depthPlaneRaw = depthPlane,
            snapToSurface = snapToSurface && bp.preset != "CLOUD" && bp.preset != "BIRD",
            avoidOverlap = avoidOverlap,
            isSkyHint = bp.preset == "CLOUD" || bp.preset == "BIRD",
        )
        val frames = MutableList(project.frameCount.coerceAtLeast(1)) { tIdx ->
            if (bp.isStatic || tIdx == fi) {
                FrameData(elements = staged.elements.map { it.copy(id = UUID.randomUUID().toString()) })
            } else FrameData()
        }
        val newLayer = LayerData(name = uniqueName, frames = frames)
        val baseLayers = project.layers + newLayer
        val orderedLayers = staged.zOrderRefLayerId?.let { refId ->
            AiArtistSceneLayoutEngine.reorderLayerRelative(
                layers = baseLayers,
                movingLayerId = newLayer.id,
                refLayerId = refId,
                insertBelow = staged.insertBelowRef,
            )
        } ?: baseLayers
        project.copy(layers = orderedLayers)
    }
    showStatus("Added editable $preset blueprint")
}

fun EditorViewModel.applySmartMotionToLayer(
    layerId: String,
    preset: SmartMotionPreset,
    intensity: Float = 1.0f,
    cycles: Float = 1.0f,
    allFrames: Boolean = true,
) {
    val curProject = uiState.value.project ?: return
    val idx = curProject.layers.indexOfFirst { it.id == layerId }
    if (idx < 0) return
    val targetLayer = curProject.layers[idx]
    if (targetLayer.isLocked) {
        showStatus("\"${targetLayer.name}\" is locked")
        return
    }
    val curF = uiState.value.currentFrameIndex.coerceIn(0, (curProject.frameCount - 1).coerceAtLeast(0))
    val fromF = if (allFrames) 0 else curF
    val toF = (curProject.frameCount - 1).coerceAtLeast(0)
    commitMutation(recordUndo = true) { project ->
        val layerIdx = project.layers.indexOfFirst { it.id == layerId }
        if (layerIdx < 0) return@commitMutation project
        SmartPartMotionEngine.animateProjectLayer(
            project = project,
            layerIndex = layerIdx,
            preset = preset,
            startFrame = fromF,
            endFrame = toF,
            intensity = intensity,
            cycles = cycles,
            sourceFrame = curF,
        )
    }
    showStatus("Animated \"${targetLayer.name}\" (${preset.displayName})")
}

fun EditorViewModel.applyUnifiedSceneLighting(
    preset: SceneLightingPreset,
    intensity: Float,
    customAngleDeg: Float? = null,
) {
    commitMutation(recordUndo = true) { project ->
        SceneLightingEngine.applySceneLighting(
            project = project,
            preset = preset,
            intensity = intensity,
            customAngleDeg = customAngleDeg,
            targetFrames = (0 until project.frameCount.coerceAtLeast(1)).toList(),
        )
    }
    showStatus("Applied ${preset.displayName} lighting")
}

fun EditorViewModel.clearUnifiedSceneLighting() {
    commitMutation(recordUndo = true) { project ->
        SceneLightingEngine.clearSceneLighting(project)
    }
    showStatus("Cleared scene lighting")
}

private fun generateUniqueLayerName(base: String, existing: Set<String>): String {
    if (base !in existing) return base
    var n = 2
    while ("$base $n" in existing && n < 99) n++
    return "$base $n"
}
