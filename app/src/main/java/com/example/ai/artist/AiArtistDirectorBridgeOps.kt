package com.example.ai.artist

import com.example.data.model.BrushTrackerTag
import com.example.data.model.FrameData
import com.example.data.model.LayerEffectConfig
import com.example.data.model.TagEffectRule
import com.example.engine.MotionSmearEngine
import com.example.engine.TagTrackerEngine
import java.util.UUID

/**
 * Bridges the Native AI Artist & Animation Director directly with WeAnimate's
 * Brush Tracker Tags, non-destructive FX Studio tag-effect rules, and Motion Smear Engine.
 */
object AiArtistDirectorBridgeOps {

    internal fun execute(
        ctx: ArtistExecContext,
        call: ArtistNativeToolCall,
        fi: Int,
        matchesTarget: (com.example.data.model.StrokeElement, ArtistNativeToolCall) -> Boolean,
    ): Boolean {
        when (call.tool) {
            ArtistNativeToolKind.TAG_ELEMENTS_WITH_TRACKER -> {
                val rawName = call.trackerTagName.ifBlank { call.targetLabel }.ifBlank { call.groupTag }.trim()
                val tagName = rawName.ifBlank { TagTrackerEngine.generateUniqueTagName(ctx.project.trackerTags, "AI-Part") }
                val badgeColor = AiArtistNativeToolExecutor.parseHexColor(call.colorHex)
                    ?: TagTrackerEngine.DEFAULT_TAG_PALETTE[ctx.project.trackerTags.size % TagTrackerEngine.DEFAULT_TAG_PALETTE.size]
                val existing = TagTrackerEngine.findDuplicateTag(ctx.project.trackerTags, tagName)
                val tag = existing ?: BrushTrackerTag(
                    id = UUID.randomUUID().toString(),
                    name = tagName,
                    badgeColorArgb = badgeColor,
                    skipOnExport = false,
                )
                if (existing == null) {
                    ctx.project = ctx.project.copy(trackerTags = ctx.project.trackerTags + tag)
                }

                val maxF = (ctx.project.frameCount - 1).coerceAtLeast(0)
                val fStart = if (call.applyToAllFrames) 0 else fi.coerceIn(0, maxF)
                val fEnd = if (call.applyToAllFrames) maxF else (if (call.endFrameIndex >= fStart) call.endFrameIndex else fStart).coerceIn(fStart, maxF)

                val layerIdx = if (call.layerId.isNotBlank() || call.layerName.isNotBlank()) {
                    ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                } else {
                    ctx.activeLayerIdx.coerceIn(0, (ctx.project.layers.size - 1).coerceAtLeast(0))
                }
                val layer = ctx.project.layers.getOrNull(layerIdx) ?: run {
                    ctx.errors.add("No layer found to tag with \"$tagName\"")
                    return true
                }

                val hasElementFilter = call.targetLabel.isNotBlank() || call.groupTag.isNotBlank()
                var taggedCount = 0
                val updatedFrames = layer.frames.mapIndexed { idx, frame ->
                    if (idx !in fStart..fEnd) return@mapIndexed frame
                    val nextEls = frame.elements.map { el ->
                        val shouldTag = if (hasElementFilter) matchesTarget(el, call) else !el.isEraser
                        if (shouldTag && el.trackerTagId != tag.id) {
                            taggedCount++
                            el.copy(trackerTagId = tag.id)
                        } else el
                    }
                    if (nextEls != frame.elements) frame.copy(elements = nextEls) else frame
                }
                val nextLayer = layer.copy(
                    trackerTagId = if (!hasElementFilter) tag.id else layer.trackerTagId,
                    frames = updatedFrames,
                )
                ctx.replaceLayer(layerIdx, nextLayer)
                ctx.activeLayerIdx = layerIdx
                ctx.affectedLayerIds.add(nextLayer.id)
                ctx.affectedFrameIndices.addAll(fStart..fEnd)
                ctx.applied.add("Tagged $taggedCount element(s) on \"${layer.name}\" with tracker \"${tag.name}\" (F${fStart + 1}–F${fEnd + 1})")
                return true
            }

            ArtistNativeToolKind.APPLY_TRACKER_FX_RANGE -> {
                val tagQuery = call.trackerTagName.ifBlank { call.targetLabel }.trim()
                if (tagQuery.isBlank()) {
                    ctx.errors.add("APPLY_TRACKER_FX_RANGE requires trackerTagName")
                    return true
                }
                val tag = TagTrackerEngine.findDuplicateTag(ctx.project.trackerTags, tagQuery)
                    ?: ctx.project.trackerTags.firstOrNull { it.id == tagQuery || it.name.contains(tagQuery, ignoreCase = true) }
                if (tag == null) {
                    ctx.errors.add("Tracker tag \"$tagQuery\" not found; tag elements first with TAG_ELEMENTS_WITH_TRACKER")
                    return true
                }
                val maxF = (ctx.project.frameCount - 1).coerceAtLeast(0)
                val fStart = if (call.applyToAllFrames) 0 else fi.coerceIn(0, maxF)
                val fEnd = if (call.applyToAllFrames) maxF else (if (call.endFrameIndex >= fStart) call.endFrameIndex else maxF).coerceIn(fStart, maxF)
                val fxConfig = resolveTrackerFxConfig(call)

                var layersUpdated = 0
                var rulesWritten = 0
                val nextLayers = ctx.project.layers.map { layer ->
                    val matchesLayer = layer.trackerTagId == tag.id ||
                        (fStart..fEnd).any { idx ->
                            layer.frames.getOrNull(idx)?.elements?.any { it.trackerTagId == tag.id } == true
                        }
                    if (!matchesLayer) return@map layer
                    layersUpdated++
                    val kept = layer.tagEffectRules.filterNot { it.tagId == tag.id && it.frameIndex in fStart..fEnd }
                    val added = (fStart..fEnd).map { frameIdx ->
                        rulesWritten++
                        TagEffectRule(tagId = tag.id, frameIndex = frameIdx, effects = fxConfig)
                    }
                    ctx.affectedLayerIds.add(layer.id)
                    layer.copy(tagEffectRules = kept + added)
                }
                if (layersUpdated == 0) {
                    ctx.errors.add("No layers or elements carry tracker tag \"${tag.name}\" in F${fStart + 1}–F${fEnd + 1}")
                    return true
                }
                ctx.project = ctx.project.copy(layers = nextLayers)
                ctx.affectedFrameIndices.addAll(fStart..fEnd)
                ctx.applied.add("Applied ${call.preset.ifBlank { "FX" }} to tracker \"${tag.name}\" across $layersUpdated layer(s), $rulesWritten frame rule(s) (F${fStart + 1}–F${fEnd + 1})")
                return true
            }

            ArtistNativeToolKind.CREATE_SMEAR_FRAME -> {
                val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                val layer = ctx.project.layers.getOrNull(idx) ?: run {
                    ctx.errors.add("No layer found for CREATE_SMEAR_FRAME")
                    return true
                }
                val fl = layer.frames.toMutableList()
                while (fl.size <= fi) fl.add(FrameData())
                val currFrame = fl[fi]
                val prevFrame = if (fi > 0) fl.getOrNull(fi - 1) else null
                val primaryColor = AiArtistNativeToolExecutor.parseHexColor(call.colorHex) ?: 0xFFFFFFFFL
                val accentColor = AiArtistNativeToolExecutor.parseHexColor(call.secondaryHex) ?: 0xFF38BDF8L
                val trackerId = call.trackerTagName.takeIf { it.isNotBlank() }?.let { tName ->
                    TagTrackerEngine.findDuplicateTag(ctx.project.trackerTags, tName)?.id
                }
                val smears = MotionSmearEngine.generateSmearElements(
                    prevFrame = prevFrame,
                    currFrame = currFrame,
                    colorArgb = primaryColor,
                    accentColorArgb = accentColor,
                    intensity = call.intensity.coerceIn(0.25f, 1.4f),
                    streakCount = call.spriteFrames.coerceIn(3, 9),
                    fallbackDirDeg = call.rotationDeg,
                    trackerTagId = trackerId,
                    creationSource = "ai",
                )
                if (smears.isEmpty()) {
                    ctx.errors.add("Frame F${fi + 1} on \"${layer.name}\" has no elements to generate smear trails from")
                    return true
                }
                ctx.createdElementIds.addAll(smears.map { it.id })
                fl[fi] = currFrame.copy(elements = currFrame.elements + smears)
                val updatedLayer = layer.copy(frames = fl)
                ctx.replaceLayer(idx, updatedLayer)
                ctx.activeLayerIdx = idx
                ctx.elementsAdded += smears.size
                ctx.affectedLayerIds.add(updatedLayer.id)
                ctx.affectedFrameIndices.add(fi)
                ctx.task = ctx.task.copy(aiAuthoredElementIds = ctx.task.aiAuthoredElementIds + smears.map { it.id })
                ctx.task = AnimationTaskManager.recordFrameWork(ctx.task, updatedLayer, listOf(fi), ctx.project.frameCount, call.taskId)
                ctx.applied.add("Added ${smears.size} motion smear stroke(s) to \"${layer.name}\" F${fi + 1}")
                return true
            }

            else -> return false
        }
    }

    private fun resolveTrackerFxConfig(call: ArtistNativeToolCall): LayerEffectConfig {
        val strength = call.intensity.coerceIn(0.1f, 1.5f)
        val presetName = call.preset.trim().uppercase()
        val fx = call.fx
        if (fx != null) {
            return LayerEffectConfig(
                brightness = fx.brightness.coerceIn(-100f, 100f),
                contrast = fx.contrast.coerceIn(0.2f, 2.2f),
                clarity = fx.clarity.coerceIn(-100f, 100f),
                saturation = fx.saturation.coerceIn(0f, 2.2f),
                shadows = fx.shadows.coerceIn(-100f, 100f),
                highlights = fx.highlights.coerceIn(-100f, 100f),
                temperature = fx.temperature.coerceIn(-100f, 100f),
                hueShiftDeg = fx.hueShiftDeg.coerceIn(-180f, 180f),
                glowRadius = fx.glowRadius.coerceIn(0f, 24f),
                shadowBlur = fx.shadowBlur.coerceIn(0f, 24f),
                vignette = fx.vignette.coerceIn(0f, 1f),
                chromaticShift = fx.chromaticShift.coerceIn(0f, 12f),
                pixelate = fx.pixelate.coerceIn(0f, 1f),
            )
        }
        return when (presetName) {
            "GLOW", "NEON", "MAGIC" -> LayerEffectConfig(
                glowRadius = (12f * strength).coerceIn(4f, 24f),
                saturation = 1.25f,
                contrast = 1.12f,
            )
            "SHADOW", "DARK", "MOOD" -> LayerEffectConfig(
                brightness = (-24f * strength).coerceIn(-60f, 0f),
                contrast = 1.22f,
                temperature = -18f,
            )
            "FLASH", "HIT", "IMPACT" -> LayerEffectConfig(
                brightness = (42f * strength).coerceIn(10f, 80f),
                contrast = 1.35f,
                glowRadius = (10f * strength).coerceIn(4f, 20f),
            )
            "SPEED_BLUR", "BLUR", "MOTION" -> LayerEffectConfig(
                clarity = (-38f * strength).coerceIn(-100f, 0f),
                shadowBlur = (6f * strength).coerceIn(2f, 16f),
                chromaticShift = (3f * strength).coerceIn(0f, 8f),
            )
            "WARM", "SUNSET", "GOLD" -> LayerEffectConfig(
                temperature = (40f * strength).coerceIn(10f, 80f),
                saturation = 1.18f,
                highlights = 14f,
            )
            "COOL", "ICE", "NIGHT" -> LayerEffectConfig(
                temperature = (-38f * strength).coerceIn(-80f, -10f),
                brightness = -8f,
                contrast = 1.12f,
            )
            else -> LayerEffectConfig(
                glowRadius = (8f * strength).coerceIn(0f, 20f),
                contrast = 1.08f,
                saturation = 1.1f,
            )
        }
    }
}
