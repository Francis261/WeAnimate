package com.example.viewmodel

import com.example.data.model.BrushTrackerTag
import com.example.data.model.DrawingTool
import com.example.data.model.SelectMode
import com.example.engine.FxIsolationEngine
import com.example.engine.TagTrackerEngine
import com.example.engine.TagUsageEntry
import com.example.engine.TagUsageKind
import kotlinx.coroutines.flow.update

internal val trackerBadgePalette = TagTrackerEngine.DEFAULT_TAG_PALETTE

internal fun EditorViewModel.setActiveBrushTagImpl(tagId: String?) {
    _uiState.update { it.copy(activeBrushTagId = tagId) }
    val tagName = _uiState.value.project?.trackerTags?.firstOrNull { it.id == tagId }?.name
    showStatus(if (tagName != null) "Tag Tracker: $tagName" else "Tag Tracker: Off")
}

internal fun EditorViewModel.generateUniqueTrackerTagNameImpl(prefix: String = "Tag"): String {
    val existing = _uiState.value.project?.trackerTags.orEmpty()
    return TagTrackerEngine.generateUniqueTagName(existing, prefix)
}

internal fun EditorViewModel.createTrackerTagImpl(name: String, badgeColorArgb: Long? = null): String? {
    val clean = name.trim().take(24)
    if (clean.isEmpty()) return null
    val project = _uiState.value.project ?: return null
    val existing = TagTrackerEngine.findDuplicateTag(project.trackerTags, clean)
    if (existing != null) {
        showStatus("Tag \"${existing.name}\" already exists")
        return null
    }
    val color = badgeColorArgb ?: trackerBadgePalette[project.trackerTags.size % trackerBadgePalette.size]
    val tag = BrushTrackerTag(name = clean, badgeColorArgb = color)
    commitMutation(recordUndo = true, historyLabel = "Add Tag") { p ->
        p.copy(trackerTags = p.trackerTags + tag)
    }
    _uiState.update { it.copy(activeBrushTagId = tag.id) }
    showStatus("Created tag \"${tag.name}\" (active)")
    return tag.id
}

internal fun EditorViewModel.renameTrackerTagImpl(tagId: String, newName: String): Boolean {
    val clean = newName.trim().take(24)
    if (clean.isEmpty()) return false
    val project = _uiState.value.project ?: return false
    val duplicate = TagTrackerEngine.findDuplicateTag(
        existing = project.trackerTags,
        candidateName = clean,
        excludeTagId = tagId,
    )
    if (duplicate != null) {
        showStatus("Tag \"${duplicate.name}\" already exists")
        return false
    }
    commitMutation(recordUndo = true, historyLabel = "Rename Tag") { p ->
        p.copy(trackerTags = p.trackerTags.map { if (it.id == tagId) it.copy(name = clean) else it })
    }
    showStatus("Renamed tag to \"$clean\"")
    return true
}

internal fun EditorViewModel.updateTrackerTagColorImpl(tagId: String, badgeColorArgb: Long) {
    val normalized = (badgeColorArgb and 0x00FFFFFFL) or 0xFF000000L
    commitMutation(recordUndo = true, historyLabel = "Change Tag Color") { p ->
        p.copy(trackerTags = p.trackerTags.map { if (it.id == tagId) it.copy(badgeColorArgb = normalized) else it })
    }
}

internal fun EditorViewModel.assignFrameElementTagImpl(
    layerIndex: Int,
    frameIndex: Int,
    elementId: String,
    tagId: String?,
) {
    val cleanTagId = tagId?.takeIf { it.isNotBlank() }
    commitMutation(recordUndo = true, historyLabel = if (cleanTagId == null) "Remove Tag" else "Change Tag") { p ->
        val layer = p.layers.getOrNull(layerIndex) ?: return@commitMutation p
        val frame = layer.frames.getOrNull(frameIndex) ?: return@commitMutation p
        val updatedElements = frame.elements.map { el ->
            if (el.id == elementId) el.copy(trackerTagId = cleanTagId) else el
        }
        val updatedFrames = layer.frames.toMutableList().apply {
            set(frameIndex, frame.copy(elements = updatedElements))
        }
        val updatedLayers = p.layers.toMutableList().apply {
            set(layerIndex, layer.copy(frames = updatedFrames))
        }
        p.copy(layers = updatedLayers)
    }
    val tagName = cleanTagId?.let { tid -> _uiState.value.project?.trackerTags?.firstOrNull { it.id == tid }?.name }
    showStatus(if (tagName != null) "Tagged as \"$tagName\"" else "Removed tag from item")
}

internal fun EditorViewModel.assignTagToUsageImpl(entry: TagUsageEntry, newTagId: String?) {
    val cleanTagId = newTagId?.takeIf { it.isNotBlank() }
    when (entry.kind) {
        TagUsageKind.STROKE,
        TagUsageKind.FILL,
        TagUsageKind.SHAPE,
        TagUsageKind.TEXT,
        TagUsageKind.IMAGE -> {
            val lIdx = entry.layerIndex ?: return
            val fIdx = entry.frameIndex ?: return
            val elId = entry.elementId ?: return
            assignFrameElementTag(lIdx, fIdx, elId, cleanTagId)
        }
        TagUsageKind.LAYER -> {
            val lIdx = entry.layerIndex ?: return
            commitMutation(recordUndo = true, historyLabel = if (cleanTagId == null) "Remove Layer Tag" else "Change Layer Tag") { p ->
                val layer = p.layers.getOrNull(lIdx) ?: return@commitMutation p
                val updatedLayers = p.layers.toMutableList().apply {
                    set(lIdx, layer.copy(trackerTagId = cleanTagId))
                }
                p.copy(layers = updatedLayers)
            }
        }
        TagUsageKind.AUDIO -> {
            commitMutation(recordUndo = true, historyLabel = "Update Audio Tag") { p ->
                p.copy(audioTrack = p.audioTrack?.copy(trackerTagId = cleanTagId))
            }
        }
        TagUsageKind.VOICEOVER -> {
            commitMutation(recordUndo = true, historyLabel = "Update Voiceover Tag") { p ->
                p.copy(voiceoverTrack = p.voiceoverTrack?.copy(trackerTagId = cleanTagId))
            }
        }
        TagUsageKind.SFX -> {
            val sfxId = entry.sfxId ?: return
            commitMutation(recordUndo = true, historyLabel = "Update SFX Tag") { p ->
                p.copy(sfxClips = p.sfxClips.map { if (it.id == sfxId) it.copy(trackerTagId = cleanTagId) else it })
            }
        }
        TagUsageKind.REFERENCE -> {
            commitMutation(recordUndo = true, historyLabel = "Update Reference Tag") { p ->
                p.copy(referenceImageTagId = cleanTagId)
            }
        }
    }
}

internal fun EditorViewModel.jumpToTagUsageImpl(entry: TagUsageEntry) {
    val project = _uiState.value.project ?: return
    val maxF = (project.frameCount - 1).coerceAtLeast(0)
    val lIdx = entry.layerIndex?.coerceIn(0, project.layers.lastIndex.coerceAtLeast(0))
    val fIdx = entry.frameIndex?.coerceIn(0, maxF)
    if (entry.elementId != null && lIdx != null && fIdx != null) {
        selectFrameElementOnCanvas(lIdx, fIdx, entry.elementId)
        return
    }
    _uiState.update { state ->
        state.copy(
            activeLayerIndex = lIdx ?: state.activeLayerIndex,
            currentFrameIndex = fIdx ?: state.currentFrameIndex,
        )
    }
    showStatus("Jumped to ${entry.displayName}")
}

internal fun EditorViewModel.deleteTrackerTagImpl(tagId: String) {
    commitMutation(recordUndo = true, historyLabel = "Remove Tag") { p ->
        val nextTags = p.trackerTags.filterNot { it.id == tagId }
        val nextLayers = p.layers.map { l ->
            l.copy(
                trackerTagId = if (l.trackerTagId == tagId) null else l.trackerTagId,
                tagEffectRules = l.tagEffectRules.filterNot { it.tagId == tagId },
                frames = l.frames.map { fr ->
                    if (fr.elements.any { it.trackerTagId == tagId }) {
                        fr.copy(elements = fr.elements.map { el -> if (el.trackerTagId == tagId) el.copy(trackerTagId = null) else el })
                    } else fr
                },
            )
        }
        p.copy(
            trackerTags = nextTags,
            layers = nextLayers,
            audioTrack = p.audioTrack?.let { if (it.trackerTagId == tagId) it.copy(trackerTagId = null) else it },
            voiceoverTrack = p.voiceoverTrack?.let { if (it.trackerTagId == tagId) it.copy(trackerTagId = null) else it },
            sfxClips = p.sfxClips.map { if (it.trackerTagId == tagId) it.copy(trackerTagId = null) else it },
            referenceImageTagId = if (p.referenceImageTagId == tagId) null else p.referenceImageTagId,
        )
    }
    _uiState.update { if (it.activeBrushTagId == tagId) it.copy(activeBrushTagId = null) else it }
    showStatus("Deleted tag")
}

internal fun EditorViewModel.selectElementsByTrackerTagImpl(tagId: String) {
    val state = _uiState.value
    val project = state.project ?: return
    val layer = project.layers.getOrNull(state.activeLayerIndex) ?: return
    val frame = layer.frames.getOrNull(state.currentFrameIndex) ?: return
    val matches = FxIsolationEngine.findElementsByTag(frame, tagId)
    val tagName = project.trackerTags.firstOrNull { it.id == tagId }?.name ?: "Tag"
    if (matches.isEmpty()) {
        showStatus("No \"$tagName\" strokes on F${state.currentFrameIndex + 1}")
        return
    }
    _uiState.update {
        it.copy(
            activeTool = DrawingTool.SELECT,
            selectMode = SelectMode.LASSO,
            selectedElementId = null,
            selectedElementIds = matches,
            selectedLassoPolygon = emptyList(),
        )
    }
    showStatus("Selected ${matches.size} \"$tagName\" item${if (matches.size == 1) "" else "s"}")
}

internal fun EditorViewModel.assignLayerTrackerTagImpl(layerIndex: Int, tagId: String?) {
    val clean = tagId?.takeIf { it.isNotBlank() }
    commitMutation(recordUndo = true, historyLabel = if (clean == null) "Remove Layer Tag" else "Tag Layer") { p ->
        val layer = p.layers.getOrNull(layerIndex) ?: return@commitMutation p
        val updated = p.layers.toMutableList().apply { set(layerIndex, layer.copy(trackerTagId = clean)) }
        p.copy(layers = updated)
    }
    val tagName = clean?.let { tid -> _uiState.value.project?.trackerTags?.firstOrNull { it.id == tid }?.name }
    showStatus(if (tagName != null) "Layer tagged \"$tagName\"" else "Removed layer tag")
}

internal fun EditorViewModel.assignAudioTrackerTagImpl(tagId: String?) {
    val clean = tagId?.takeIf { it.isNotBlank() }
    commitMutation(recordUndo = true, historyLabel = if (clean == null) "Remove Audio Tag" else "Tag Audio") { p ->
        p.copy(audioTrack = p.audioTrack?.copy(trackerTagId = clean))
    }
    val tagName = clean?.let { tid -> _uiState.value.project?.trackerTags?.firstOrNull { it.id == tid }?.name }
    showStatus(if (tagName != null) "Audio tagged \"$tagName\"" else "Removed audio tag")
}

internal fun EditorViewModel.assignVoiceoverTrackerTagImpl(tagId: String?) {
    val clean = tagId?.takeIf { it.isNotBlank() }
    commitMutation(recordUndo = true, historyLabel = if (clean == null) "Remove Voiceover Tag" else "Tag Voiceover") { p ->
        p.copy(voiceoverTrack = p.voiceoverTrack?.copy(trackerTagId = clean))
    }
    val tagName = clean?.let { tid -> _uiState.value.project?.trackerTags?.firstOrNull { it.id == tid }?.name }
    showStatus(if (tagName != null) "Voiceover tagged \"$tagName\"" else "Removed voiceover tag")
}

internal fun EditorViewModel.assignReferenceTrackerTagImpl(tagId: String?) {
    val clean = tagId?.takeIf { it.isNotBlank() }
    commitMutation(recordUndo = true, historyLabel = if (clean == null) "Remove Reference Tag" else "Tag Reference") { p ->
        p.copy(referenceImageTagId = clean)
    }
    val tagName = clean?.let { tid -> _uiState.value.project?.trackerTags?.firstOrNull { it.id == tid }?.name }
    showStatus(if (tagName != null) "Reference tagged \"$tagName\"" else "Removed reference tag")
}

internal fun EditorViewModel.toggleTrackerTagSkipOnExportImpl(tagId: String) {
    var nextSkip = false
    var tagName = "Tag"
    commitMutation(recordUndo = true, historyLabel = "Toggle Skip on Export") { p ->
        p.copy(
            trackerTags = p.trackerTags.map { t ->
                if (t.id == tagId) {
                    nextSkip = !t.skipOnExport
                    tagName = t.name
                    t.copy(skipOnExport = nextSkip)
                } else t
            }
        )
    }
    showStatus(if (nextSkip) "\"$tagName\" will be skipped on export" else "\"$tagName\" included on export")
}

internal fun EditorViewModel.recolorAllByTrackerTagImpl(tagId: String, colorArgb: Long) {
    var updatedCount = 0
    val tagName = _uiState.value.project?.trackerTags?.firstOrNull { it.id == tagId }?.name ?: "Tag"
    commitMutation(recordUndo = true, historyLabel = "Recolor Tag \"$tagName\"") { p ->
        val (next, count) = TagTrackerEngine.recolorByTag(p, tagId, colorArgb)
        updatedCount = count
        next
    }
    showStatus(
        if (updatedCount > 0) "Recolored $updatedCount \"$tagName\" item${if (updatedCount == 1) "" else "s"}"
        else "No drawable \"$tagName\" items to recolor"
    )
}

internal fun EditorViewModel.setHiddenAllByTrackerTagImpl(tagId: String, hidden: Boolean) {
    var updatedCount = 0
    val tagName = _uiState.value.project?.trackerTags?.firstOrNull { it.id == tagId }?.name ?: "Tag"
    commitMutation(recordUndo = true, historyLabel = if (hidden) "Hide Tag \"$tagName\"" else "Show Tag \"$tagName\"") { p ->
        val (next, count) = TagTrackerEngine.setHiddenByTag(p, tagId, hidden)
        updatedCount = count
        next
    }
    showStatus(
        if (updatedCount > 0) {
            val verb = if (hidden) "Hid" else "Showed"
            "$verb $updatedCount \"$tagName\" item${if (updatedCount == 1) "" else "s"}"
        } else {
            val stateLabel = if (hidden) "hidden" else "visible"
            "All \"$tagName\" items already $stateLabel"
        }
    )
}

internal fun EditorViewModel.setMutedAllByTrackerTagImpl(tagId: String, muted: Boolean) {
    var updatedCount = 0
    val tagName = _uiState.value.project?.trackerTags?.firstOrNull { it.id == tagId }?.name ?: "Tag"
    commitMutation(recordUndo = true, historyLabel = if (muted) "Mute Tag \"$tagName\"" else "Unmute Tag \"$tagName\"") { p ->
        val (next, count) = TagTrackerEngine.setMutedByTag(p, tagId, muted)
        updatedCount = count
        next
    }
    showStatus(
        if (updatedCount > 0) "${if (muted) "Muted" else "Unmuted"} $updatedCount \"$tagName\" track${if (updatedCount == 1) "" else "s"}"
        else "No audio/SFX tracks tagged \"$tagName\" changed"
    )
}

internal fun EditorViewModel.prepareSelectionForTagFxStudioImpl(tagId: String): Boolean {
    val state = _uiState.value
    val project = state.project ?: return false
    val tagName = project.trackerTags.firstOrNull { it.id == tagId }?.name ?: "Tag"
    val curLayer = project.layers.getOrNull(state.activeLayerIndex)
    val curMatches = curLayer?.frames?.getOrNull(state.currentFrameIndex)?.let {
        FxIsolationEngine.findElementsByTag(it, tagId)
    }.orEmpty()
    if (curMatches.isNotEmpty()) {
        _uiState.update {
            it.copy(
                activeTool = DrawingTool.SELECT,
                selectedElementId = null,
                selectedElementIds = curMatches,
                selectedLassoPolygon = emptyList(),
            )
        }
        return true
    }
    project.layers.forEachIndexed { lIdx, layer ->
        layer.frames.forEachIndexed { fIdx, frame ->
            val matches = FxIsolationEngine.findElementsByTag(frame, tagId)
            if (matches.isNotEmpty()) {
                _uiState.update {
                    it.copy(
                        activeLayerIndex = lIdx,
                        currentFrameIndex = fIdx,
                        activeTool = DrawingTool.SELECT,
                        selectedElementId = null,
                        selectedElementIds = matches,
                        selectedLassoPolygon = emptyList(),
                    )
                }
                return true
            }
        }
        if (layer.trackerTagId == tagId) {
            _uiState.update {
                it.copy(
                    activeLayerIndex = lIdx,
                    selectedElementId = null,
                    selectedElementIds = emptySet(),
                    selectedLassoPolygon = emptyList(),
                )
            }
            return true
        }
    }
    showStatus("No layers or drawings tagged \"$tagName\" yet")
    return false
}
