package com.example.engine

import com.example.data.model.BrushTrackerTag
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement

enum class TagUsageKind(val label: String) {
    STROKE("Stroke"),
    FILL("Paint Fill"),
    SHAPE("Shape"),
    TEXT("Text"),
    IMAGE("Image / Cutout"),
    LAYER("Layer"),
    AUDIO("Audio"),
    VOICEOVER("Voiceover"),
    SFX("SFX"),
    REFERENCE("Reference"),
}

data class TagUsageEntry(
    val id: String,
    val kind: TagUsageKind,
    val displayName: String,
    val layerIndex: Int? = null,
    val frameIndex: Int? = null,
    val elementId: String? = null,
    val sfxId: String? = null,
    val subtitle: String,
)

/**
 * Pure helper engine for Tag Tracker:
 * - Case-insensitive duplicate detection
 * - Unique auto-generated tag naming (Tag-01, Tag-02, ...)
 * - Full project-wide usage discovery across strokes, fills, shapes, text, images, layers, audio, VO, SFX & reference
 * - Case-insensitive search filtering
 */
object TagTrackerEngine {

    val DEFAULT_TAG_PALETTE = listOf(
        0xFF00E5A3L,
        0xFFFF1F71L,
        0xFF3E95FFL,
        0xFFFFB800L,
        0xFF9C6BFFL,
        0xFFFF6E40L,
    )

    fun findDuplicateTag(
        existing: List<BrushTrackerTag>,
        candidateName: String,
        excludeTagId: String? = null,
    ): BrushTrackerTag? {
        val clean = candidateName.trim()
        if (clean.isEmpty()) return null
        return existing.firstOrNull { tag ->
            tag.id != excludeTagId && tag.name.trim().equals(clean, ignoreCase = true)
        }
    }

    fun generateUniqueTagName(
        existing: List<BrushTrackerTag>,
        prefix: String = "Tag",
    ): String {
        val used = existing.mapTo(HashSet()) { it.name.trim().lowercase() }
        var n = 1
        while (true) {
            val candidate = "%s-%02d".format(prefix, n)
            if (candidate.lowercase() !in used) return candidate
            n++
        }
    }

    fun filterTagsByQuery(
        tags: List<BrushTrackerTag>,
        query: String,
    ): List<BrushTrackerTag> {
        val q = query.trim()
        if (q.isEmpty()) return tags
        return tags.filter { it.name.contains(q, ignoreCase = true) }
    }

    fun classifyElementKind(el: StrokeElement): TagUsageKind = when {
        el.textContent != null -> TagUsageKind.TEXT
        el.shapeKind != null -> TagUsageKind.SHAPE
        el.fillBitmapPath != null -> TagUsageKind.IMAGE
        el.fillColorArgb != null -> TagUsageKind.FILL
        else -> TagUsageKind.STROKE
    }

    fun elementShortName(el: StrokeElement, indexOnFrame: Int): String {
        el.label?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        return when {
            el.textContent != null -> "Text: \"${el.textContent.take(18)}\""
            el.shapeKind != null -> "${el.shapeKind.label} #${indexOnFrame + 1}"
            el.fillBitmapPath != null -> "Cutout / Fill #${indexOnFrame + 1}"
            el.fillColorArgb != null -> "Paint Fill #${indexOnFrame + 1}"
            else -> "${el.brushStyle.label} #${indexOnFrame + 1}"
        }
    }

    fun collectTagUsages(
        project: ProjectData,
        tagId: String,
    ): List<TagUsageEntry> {
        if (tagId.isBlank()) return emptyList()
        val out = mutableListOf<TagUsageEntry>()

        // Project-level reference image
        if (project.referenceImagePath != null && project.referenceImageTagId == tagId) {
            out += TagUsageEntry(
                id = "ref_${project.id}",
                kind = TagUsageKind.REFERENCE,
                displayName = "Reference Image",
                subtitle = "Project reference overlay",
            )
        }

        // Audio & Voiceover tracks
        project.audioTrack?.let { audio ->
            if (audio.trackerTagId == tagId) {
                out += TagUsageEntry(
                    id = "audio_main",
                    kind = TagUsageKind.AUDIO,
                    displayName = audio.displayName.ifBlank { "Audio Track" },
                    frameIndex = audio.effectiveStartFrameOffset,
                    subtitle = "Starts at F${audio.effectiveStartFrameOffset + 1}",
                )
            }
        }
        project.voiceoverTrack?.let { vo ->
            if (vo.trackerTagId == tagId) {
                out += TagUsageEntry(
                    id = "audio_vo",
                    kind = TagUsageKind.VOICEOVER,
                    displayName = vo.displayName.ifBlank { "Voiceover" },
                    frameIndex = vo.effectiveStartFrameOffset,
                    subtitle = "Starts at F${vo.effectiveStartFrameOffset + 1}",
                )
            }
        }

        // SFX clips
        project.sfxClips.forEach { sfx ->
            if (sfx.trackerTagId == tagId) {
                out += TagUsageEntry(
                    id = "sfx_${sfx.id}",
                    kind = TagUsageKind.SFX,
                    displayName = sfx.displayName.ifBlank { "SFX Clip" },
                    frameIndex = sfx.frameIndex,
                    sfxId = sfx.id,
                    subtitle = "SFX at F${sfx.frameIndex + 1}",
                )
            }
        }

        // Layers & Frame elements
        project.layers.forEachIndexed { layerIdx, layer ->
            if (layer.trackerTagId == tagId) {
                out += TagUsageEntry(
                    id = "layer_${layer.id}",
                    kind = TagUsageKind.LAYER,
                    displayName = layer.name,
                    layerIndex = layerIdx,
                    subtitle = if (layer.staticImagePath != null) "Image Layer" else "Layer (${layer.frames.size}f)",
                )
            }
            layer.frames.forEachIndexed { frameIdx, frame ->
                frame.elements.forEachIndexed { elIdx, el ->
                    if (el.trackerTagId == tagId) {
                        val kind = classifyElementKind(el)
                        out += TagUsageEntry(
                            id = "el_${layer.id}_${frameIdx}_${el.id}",
                            kind = kind,
                            displayName = elementShortName(el, elIdx),
                            layerIndex = layerIdx,
                            frameIndex = frameIdx,
                            elementId = el.id,
                            subtitle = "${layer.name} · F${frameIdx + 1} · ${kind.label}",
                        )
                    }
                }
            }
        }

        return out
    }

    fun countAllTagUsages(project: ProjectData): Map<String, Int> {
        val counts = mutableMapOf<String, Int>()
        fun bump(tid: String?) {
            if (!tid.isNullOrBlank()) counts[tid] = (counts[tid] ?: 0) + 1
        }
        if (project.referenceImagePath != null) bump(project.referenceImageTagId)
        bump(project.audioTrack?.trackerTagId)
        bump(project.voiceoverTrack?.trackerTagId)
        project.sfxClips.forEach { bump(it.trackerTagId) }
        project.layers.forEach { layer ->
            bump(layer.trackerTagId)
            layer.frames.forEach { frame ->
                frame.elements.forEach { bump(it.trackerTagId) }
            }
        }
        return counts
    }

    /**
     * Bulk recolors all non-eraser elements matching [tagId] across every layer and frame.
     * Preserves original RGB override for fills as well. Returns updated project and count changed.
     */
    fun recolorByTag(
        project: ProjectData,
        tagId: String,
        newColorArgb: Long,
    ): Pair<ProjectData, Int> {
        val opaqueColor = (newColorArgb and 0x00FFFFFFL) or 0xFF000000L
        var changed = 0
        val nextLayers = project.layers.map { layer ->
            var layerChanged = false
            val nextFrames = layer.frames.map { frame ->
                var frameChanged = false
                val nextElements = frame.elements.map { el ->
                    if (!el.isEraser && el.trackerTagId == tagId) {
                        frameChanged = true
                        layerChanged = true
                        changed++
                        el.copy(
                            colorArgb = opaqueColor,
                            fillColorArgb = el.fillColorArgb?.let { opaqueColor },
                        )
                    } else el
                }
                if (frameChanged) frame.copy(elements = nextElements) else frame
            }
            if (layerChanged) layer.copy(frames = nextFrames) else layer
        }
        return if (changed > 0) project.copy(layers = nextLayers) to changed else project to 0
    }

    /**
     * Bulk hides or shows all layers and frame elements matching [tagId].
     */
    fun setHiddenByTag(
        project: ProjectData,
        tagId: String,
        hidden: Boolean,
    ): Pair<ProjectData, Int> {
        var changed = 0
        val nextLayers = project.layers.map { layer ->
            var updatedLayer = layer
            if (layer.trackerTagId == tagId && layer.isVisible == hidden) {
                updatedLayer = updatedLayer.copy(isVisible = !hidden)
                changed++
            }
            var layerFramesChanged = false
            val nextFrames = updatedLayer.frames.map { frame ->
                var frameChanged = false
                val nextElements = frame.elements.map { el ->
                    if (el.trackerTagId == tagId && el.isHidden != hidden) {
                        frameChanged = true
                        layerFramesChanged = true
                        changed++
                        el.copy(isHidden = hidden)
                    } else el
                }
                if (frameChanged) frame.copy(elements = nextElements) else frame
            }
            if (layerFramesChanged) updatedLayer.copy(frames = nextFrames) else updatedLayer
        }
        return if (changed > 0) project.copy(layers = nextLayers) to changed else project to 0
    }

    /**
     * Bulk mutes or unmutes audio, voiceover, and SFX tracks tagged with [tagId].
     */
    fun setMutedByTag(
        project: ProjectData,
        tagId: String,
        muted: Boolean,
    ): Pair<ProjectData, Int> {
        var changed = 0
        val nextAudio = project.audioTrack?.let { a ->
            if (a.trackerTagId == tagId && a.isMuted != muted) {
                changed++
                a.copy(isMuted = muted)
            } else a
        }
        val nextVo = project.voiceoverTrack?.let { v ->
            if (v.trackerTagId == tagId && v.isMuted != muted) {
                changed++
                v.copy(isMuted = muted)
            } else v
        }
        val nextSfx = project.sfxClips.map { s ->
            if (s.trackerTagId == tagId && s.isMuted != muted) {
                changed++
                s.copy(isMuted = muted)
            } else s
        }
        return if (changed > 0) {
            project.copy(audioTrack = nextAudio, voiceoverTrack = nextVo, sfxClips = nextSfx) to changed
        } else project to 0
    }

    /**
     * Returns a copy of [project] with every layer, element, audio track, voiceover, SFX clip,
     * and reference image whose assigned tag has [BrushTrackerTag.skipOnExport] == true excluded/muted.
     */
    fun filterProjectForExport(project: ProjectData): ProjectData {
        val skippedIds = project.trackerTags
            .filter { it.skipOnExport }
            .mapTo(HashSet()) { it.id }
        if (skippedIds.isEmpty()) return project

        val nextLayers = project.layers.map { layer ->
            if (layer.trackerTagId in skippedIds) {
                layer.copy(isVisible = false)
            } else {
                val nextFrames = layer.frames.map { frame ->
                    if (frame.elements.any { it.trackerTagId in skippedIds && !it.isHidden }) {
                        frame.copy(
                            elements = frame.elements.map { el ->
                                if (el.trackerTagId in skippedIds) el.copy(isHidden = true) else el
                            }
                        )
                    } else frame
                }
                if (nextFrames !== layer.frames) layer.copy(frames = nextFrames) else layer
            }
        }
        return project.copy(
            layers = nextLayers,
            audioTrack = project.audioTrack?.let { if (it.trackerTagId in skippedIds) it.copy(isMuted = true) else it },
            voiceoverTrack = project.voiceoverTrack?.let { if (it.trackerTagId in skippedIds) it.copy(isMuted = true) else it },
            sfxClips = project.sfxClips.map { if (it.trackerTagId in skippedIds) it.copy(isMuted = true) else it },
            referenceImagePath = if (project.referenceImageTagId in skippedIds) null else project.referenceImagePath,
        )
    }

    data class ExportSkipSummary(
        val skippedTagNames: List<String> = emptyList(),
        val layerCount: Int = 0,
        val elementCount: Int = 0,
        val audioMutedCount: Int = 0,
        val referenceSkipped: Boolean = false,
    ) {
        val totalSkipped: Int
            get() = layerCount + elementCount + audioMutedCount + (if (referenceSkipped) 1 else 0)
        val hasSkippedItems: Boolean get() = totalSkipped > 0 || skippedTagNames.isNotEmpty()
    }

    fun countSkippedForExport(project: ProjectData): ExportSkipSummary {
        val skippedTags = project.trackerTags.filter { it.skipOnExport }
        if (skippedTags.isEmpty()) return ExportSkipSummary()
        val skippedIds = skippedTags.mapTo(HashSet()) { it.id }
        var layers = 0
        var elements = 0
        project.layers.forEach { layer ->
            if (layer.trackerTagId in skippedIds) {
                layers++
            } else {
                layer.frames.forEach { frame ->
                    elements += frame.elements.count { it.trackerTagId in skippedIds }
                }
            }
        }
        var audio = 0
        if (project.audioTrack?.trackerTagId in skippedIds) audio++
        if (project.voiceoverTrack?.trackerTagId in skippedIds) audio++
        audio += project.sfxClips.count { it.trackerTagId in skippedIds }
        val refSkip = project.referenceImagePath != null && project.referenceImageTagId in skippedIds
        return ExportSkipSummary(
            skippedTagNames = skippedTags.map { it.name },
            layerCount = layers,
            elementCount = elements,
            audioMutedCount = audio,
            referenceSkipped = refSkip,
        )
    }
}
