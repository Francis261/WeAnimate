package com.example.ai.artist

import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Pure, deterministic safeguards that keep the Agentic AI Artist honest, clean, and accurate
 * across both drawing and animation:
 *
 * 1. Prevents construction guides from polluting finished artwork (auto-hides AI-authored
 *    guide layers and guide elements as soon as work advances past blocking/sketching).
 * 2. Prevents foreground props, characters, and construction guides from being dumped onto
 *    the `"BG"` / `"Background"` layer.
 * 3. Detects "say vs. do" mismatches where the model claims it inked/advanced/fixed a stage
 *    while actually drawing unfilled wireframes or zero valid progress.
 * 4. Formats chat updates cleanly on word boundaries without ever truncating mid-word or
 *    labelling future-tense promises as completed `"Fix:"` actions.
 * 5. Analyzes cross-frame animation consistency (volume popping, teleport/jitter, and
 *    static-surface floating/clipping) with actionable keyframe/tween fix hints.
 */
object AiArtistStageIntegrityGuard {

    private val GUIDE_LAYER_TOKENS = listOf(
        "guide", "construction", "mannequin", "block_in", "block-in", "rough sketch",
        "proportion", "underdrawing", "skeleton",
    )

    private val GUIDE_ELEMENT_TOKENS = listOf(
        "construction", "guide", "mannequin", "block_in", "centerline", "axis_line",
        "horizon_guide", "rough_", "sketch_line", "proportion_", "grid_line",
    )

    private val PROP_TOKENS = listOf(
        "table", "desk", "chair", "stool", "shelf", "leg", "apron", "rail", "platform",
        "counter", "bench", "couch", "sofa", "bed", "lamp", "lantern", "bottle", "cup",
        "mug", "book", "vase", "box", "crate", "prop",
    )

    private val SUBJECT_TOKENS = listOf(
        "hero", "character", "head", "face", "eye", "brow", "nose", "mouth", "hair",
        "torso", "chest", "arm", "hand", "finger", "shoulder", "hip", "knee", "foot",
        "boot", "shoe", "wing", "tail", "cape", "scarf", "dress", "coat", "armor",
        "sword", "blade", "katana", "shield", "ball", "bounce", "car", "wheel", "house",
        "tree", "bird", "cat", "dog", "flower", "rocket", "crystal",
    )

    private val BACKDROP_ELEMENT_TOKENS = listOf(
        "sky", "backdrop", "background", "horizon", "cloud", "sun", "moon", "star",
        "mountain", "hill", "gradient", "ambient", "room_bg", "wall_bg", "floor_bg",
        "sunset", "night", "meadow", "ocean", "sea", "city", "forest",
    )

    private val FUTURE_PROMISE_PATTERNS = listOf(
        "will ink", "will draw", "will add", "will create", "will paint", "will refine",
        "will shade", "will fix", "will place", "will replace", "will animate", "will build",
        "going to ink", "going to draw", "going to add", "moving to ", "advancing to ",
        "ready to advance", "next step", "next turn", "proceeding to",
    )

    /**
     * Trims [raw] to at most [maxChars] characters cleanly on a sentence or word boundary
     * so status messages never slice words in half.
     */
    fun trimCleanly(raw: String, maxChars: Int): String {
        val clean = raw.replace(Regex("\\s+"), " ").trim()
        if (maxChars <= 0) return ""
        if (clean.length <= maxChars) return clean
        val hardSlice = clean.substring(0, (maxChars - 1).coerceAtLeast(1))
        val lastSentence = maxOf(
            hardSlice.lastIndexOf(". "),
            hardSlice.lastIndexOf("! "),
            hardSlice.lastIndexOf("? "),
        )
        if (lastSentence >= maxChars * 0.55f) {
            return hardSlice.substring(0, lastSentence + 1).trimEnd()
        }
        val lastSpace = hardSlice.lastIndexOf(' ')
        val cut = if (lastSpace >= maxChars * 0.45f) hardSlice.substring(0, lastSpace) else hardSlice
        return cut.trimEnd(' ', ',', ';', ':', '-', '—', '.') + "…"
    }

    /**
     * Returns true when a model's `correctionsNote` reads like a future plan/promise rather
     * than a completed edit.
     */
    fun isFuturePromiseNote(note: String): Boolean {
        val lower = note.trim().lowercase()
        if (lower.isEmpty()) return false
        return FUTURE_PROMISE_PATTERNS.any { it in lower }
    }

    /**
     * Redirects foreground props, characters, or construction guides away from a backdrop
     * layer (`"BG"`, `"Background"`, etc.) so the background stays clean and guides stay hideable.
     * Actual backdrop/sky/wall quads remain on the backdrop layer untouched.
     */
    fun resolveSafeDrawLayerName(
        requestedLayerName: String,
        elements: List<ArtistElementSpec>,
        stageTitle: String = "",
        stageRole: ArtistLayerRole? = null,
    ): Pair<String, String?> {
        val cleanName = requestedLayerName.trim()
        if (cleanName.isEmpty() || elements.isEmpty()) return cleanName to null
        if (!AiArtistQualityPolicy.isBackdropLayerName(cleanName)) return cleanName to null
        if (stageRole == ArtistLayerRole.BACKGROUND) {
            val allGuides = elements.all { isGuideSpec(it) }
            if (!allGuides) return cleanName to null
        }

        val allGuides = elements.all { isGuideSpec(it) }
        val anyGuide = elements.any { isGuideSpec(it) }
        val allBackdrop = elements.all { isBackdropSpec(it) }
        if (allBackdrop && !anyGuide) return cleanName to null

        val isFullBleed = elements.any { el ->
            if (el.points.size < 3) return@any false
            val xs = el.points.map { it.x }
            val ys = el.points.map { it.y }
            ((xs.maxOrNull() ?: 0f) - (xs.minOrNull() ?: 0f)) >= 0.85f &&
                ((ys.maxOrNull() ?: 0f) - (ys.minOrNull() ?: 0f)) >= 0.85f
        }
        if (isFullBleed && !anyGuide) return cleanName to null

        val propHit = elements.firstOrNull { isPropSpec(it) }
        val subjectHit = elements.firstOrNull { isSubjectSpec(it) }
        val combinedLabels = elements.joinToString(" ") { "${it.label} ${it.partId} ${it.groupTag}".lowercase() }

        return when {
            allGuides || (anyGuide && propHit == null && subjectHit == null) ->
                "Guides" to "Redirected construction guides off \"$cleanName\" onto hideable layer \"Guides\"."
            propHit != null -> {
                val target = when {
                    "table" in combinedLabels || "desk" in combinedLabels -> "Table"
                    "chair" in combinedLabels || "stool" in combinedLabels -> "Chair"
                    "shelf" in combinedLabels -> "Shelf"
                    "platform" in combinedLabels -> "Platform"
                    else -> "Props"
                }
                target to "Redirected prop artwork off \"$cleanName\" onto dedicated layer \"$target\"."
            }
            subjectHit != null -> {
                val target = when (stageRole) {
                    ArtistLayerRole.LINE_ART -> "AI Line Art"
                    ArtistLayerRole.SHADING -> "AI Shading"
                    ArtistLayerRole.HIGHLIGHTS -> "AI Highlights"
                    else -> if ("line" in stageTitle.lowercase()) "AI Line Art" else "Hero"
                }
                target to "Redirected subject artwork off \"$cleanName\" onto \"$target\"."
            }
            stageRole == ArtistLayerRole.LINE_ART || stageRole == ArtistLayerRole.SHADING || stageRole == ArtistLayerRole.HIGHLIGHTS -> {
                val target = when (stageRole) {
                    ArtistLayerRole.LINE_ART -> "AI Line Art"
                    ArtistLayerRole.SHADING -> "AI Shading"
                    else -> "AI Highlights"
                }
                target to "Redirected non-backdrop strokes off \"$cleanName\" onto \"$target\"."
            }
            else -> cleanName to null
        }
    }

    private fun isGuideSpec(spec: ArtistElementSpec): Boolean {
        val text = "${spec.label} ${spec.partId} ${spec.groupTag} ${spec.poseRole}".lowercase()
        return GUIDE_ELEMENT_TOKENS.any { it in text }
    }

    private fun isPropSpec(spec: ArtistElementSpec): Boolean {
        val text = "${spec.label} ${spec.partId} ${spec.groupTag}".lowercase()
        return PROP_TOKENS.any { it in text }
    }

    private fun isSubjectSpec(spec: ArtistElementSpec): Boolean {
        val text = "${spec.label} ${spec.partId} ${spec.groupTag}".lowercase()
        return SUBJECT_TOKENS.any { it in text }
    }

    private fun isBackdropSpec(spec: ArtistElementSpec): Boolean {
        val text = "${spec.label} ${spec.partId} ${spec.groupTag}".lowercase()
        return BACKDROP_ELEMENT_TOKENS.any { it in text }
    }

    /**
     * Automatically hides AI-authored construction guide layers and guide elements when a
     * stage advances beyond sketching/guides. Human-authored layers and elements are never touched.
     */
    fun autoHideLeftoverGuides(
        project: ProjectData,
        aiAuthoredLayerIds: Set<String>,
        aiAuthoredElementIds: Set<String>,
    ): Pair<ProjectData, Int> {
        var hiddenCount = 0
        var changed = false
        val updatedLayers = project.layers.map { layer ->
            val layerLower = layer.name.trim().lowercase()
            val isAiLayer = layer.id in aiAuthoredLayerIds
            val isGuideLayer = isAiLayer && GUIDE_LAYER_TOKENS.any { it in layerLower }
            if (isGuideLayer && layer.isVisible) {
                hiddenCount++
                changed = true
                return@map layer.copy(isVisible = false)
            }
            var layerFramesChanged = false
            val nextFrames = layer.frames.map { frame ->
                var frameChanged = false
                val nextEls = frame.elements.map { el ->
                    val isAiEl = el.id in aiAuthoredElementIds ||
                        el.creationSource == "ai_artist" ||
                        el.creationSource == "construction_guide"
                    val elText = "${el.label.orEmpty()} ${el.partId.orEmpty()} ${el.poseRole.orEmpty()}".lowercase()
                    val isGuideEl = el.creationSource == "construction_guide" ||
                        el.poseRole == "construction_guide" ||
                        (isAiEl && GUIDE_ELEMENT_TOKENS.any { it in elText })
                    if (!el.isHidden && isGuideEl) {
                        hiddenCount++
                        frameChanged = true
                        layerFramesChanged = true
                        changed = true
                        el.copy(isHidden = true)
                    } else {
                        el
                    }
                }
                if (frameChanged) frame.copy(elements = nextEls) else frame
            }
            if (layerFramesChanged) layer.copy(frames = nextFrames) else layer
        }
        return if (changed) project.copy(layers = updatedLayers) to hiddenCount else project to 0
    }

    /**
     * Checks whether the AI claimed progress, inking, or stage completion that its actual tool
     * calls did not execute, returning a concrete corrective note if a mismatch is detected.
     */
    fun detectStageSayVsDoMismatch(
        stepResp: ArtistStepResponse,
        exec: NativeArtistExecOutcome,
        stageTitle: String,
    ): String? {
        val claimedText = "${stepResp.reply} ${stepResp.correctionsNote} ${stepResp.decisionNote}".lowercase()
        val drewOnBgDuringNonBg = stepResp.toolCalls.any { call ->
            call.tool == ArtistNativeToolKind.DRAW_ELEMENTS &&
                AiArtistQualityPolicy.isBackdropLayerName(call.layerName) &&
                call.elements.isNotEmpty() &&
                call.elements.all { !it.filled && it.fillHex.isBlank() } &&
                !AiArtistQualityPolicy.isBackdropLayerName(stageTitle)
        }
        if (drewOnBgDuringNonBg) {
            return "Say-vs-do mismatch: you drew unfilled wireframes onto BG instead of solid artwork on its own layer. " +
                "Use PLACE_STUDIO_PROP for tables/chairs/platforms, PLACE_OBJECT_BLUEPRINT for characters/objects, " +
                "or filled DRAW_ELEMENTS on a dedicated layer (never raw wireframes on BG)."
        }

        val claimsAction = ("ink" in claimedText || "drew" in claimedText || "created" in claimedText ||
            "replaced" in claimedText || "filled" in claimedText || "fixed" in claimedText || "placed" in claimedText)
        val noActualAction = exec.appliedOps.isEmpty() && exec.elementsAddedCount == 0
        if ((stepResp.stageComplete || claimsAction) && noActualAction && !stepResp.taskFinished) {
            return "Say-vs-do mismatch: your status described changes that were not executed by any tool call. " +
                "Actually emit the required tool calls (PLACE_STUDIO_PROP / PLACE_OBJECT_BLUEPRINT / DRAW_ELEMENTS / SET_LAYER_PROPS) before advancing."
        }
        return null
    }

    /**
     * Builds an honest, readable, word-boundary-safe chat message grounded strictly in
     * verified tool outcomes — never slicing mid-word and never labelling future promises as `"Fix:"`.
     */
    fun buildHonestStepSummary(
        stepResp: ArtistStepResponse,
        exec: NativeArtistExecOutcome,
        curStageIndex: Int,
        totalStages: Int,
        stageTitle: String,
        autoHiddenGuides: Int = 0,
        sayVsDoMismatch: String? = null,
        pauseForManualReview: Boolean = false,
        pauseReason: String = "",
    ): String = buildString {
        val rawReply = stepResp.reply.trim()
        if (rawReply.isNotBlank() && !rawReply.startsWith("{")) {
            append(trimCleanly(rawReply, 260))
        } else {
            append("Stage ${curStageIndex + 1}/$totalStages: $stageTitle")
            if (stepResp.observation.isNotBlank()) {
                append(" — ")
                append(trimCleanly(stepResp.observation, 200))
            }
        }

        val doneParts = mutableListOf<String>()
        if (exec.elementsAddedCount > 0) {
            doneParts.add("added ${exec.elementsAddedCount} element(s)")
        } else if (exec.appliedOps.isNotEmpty()) {
            doneParts.add(trimCleanly(exec.appliedOps.first(), 100))
        }
        if (autoHiddenGuides > 0) {
            doneParts.add("hid $autoHiddenGuides guide(s)")
        }
        if (doneParts.isNotEmpty()) {
            append("\nDone: ")
            append(doneParts.joinToString(" · "))
        }

        val note = stepResp.correctionsNote.trim()
        if (note.isNotBlank()) {
            val label = if (isFuturePromiseNote(note)) "Planned" else "Fix"
            append("\n$label: ")
            append(trimCleanly(note, 180))
        }

        if (!sayVsDoMismatch.isNullOrBlank()) {
            append("\nCheck: ")
            append(trimCleanly(sayVsDoMismatch, 180))
        }

        if (pauseForManualReview && pauseReason.isNotBlank()) {
            append("\nPaused: ")
            append(trimCleanly(pauseReason, 200))
        }
    }

    /**
     * Deterministic cross-frame animation consistency analyzer:
     * detects volume popping, sudden teleport/jitter jumps, and static-surface floating/clipping
     * so animated shots stay physically grounded and smooth without redraw drift.
     */
    fun analyzeCrossFrameAnimationConsistency(
        project: ProjectData,
        staticSurfaceLayerId: String? = null,
    ): List<AiArtworkIssue> {
        val issues = mutableListOf<AiArtworkIssue>()
        val surfaceLayer = staticSurfaceLayerId?.let { id -> project.layers.firstOrNull { it.id == id } }
            ?: project.layers.firstOrNull { l ->
                val lower = l.name.lowercase()
                l.isVisible &&
                    !AiArtistQualityPolicy.isBackdropLayerName(l.name) &&
                    ("table" in lower || "desk" in lower || "platform" in lower || "floor" in lower || "ground" in lower)
            }
        val surfaceTopY: Float? = surfaceLayer?.frames?.firstOrNull()?.let { f ->
            computeBounds(f.elements)?.minY
        }

        project.layers.forEach { layer ->
            if (!layer.isVisible) return@forEach
            if (AiArtistQualityPolicy.isStaticPropOrBackdropLayer(layer.name)) return@forEach
            if (GUIDE_LAYER_TOKENS.any { it in layer.name.lowercase() }) return@forEach

            val populated = layer.frames.mapIndexedNotNull { idx, frame ->
                val b = computeBounds(frame.elements) ?: return@mapIndexedNotNull null
                idx to b
            }
            if (populated.size < 2) return@forEach

            var prevIdx = populated.first().first
            var prevB = populated.first().second
            var maxBottomY = prevB.maxY

            for (i in 1 until populated.size) {
                val (fIdx, b) = populated[i]
                if (b.maxY > maxBottomY) maxBottomY = b.maxY

                val prevArea = (prevB.width * prevB.height).coerceAtLeast(1e-5f)
                val curArea = (b.width * b.height).coerceAtLeast(1e-5f)
                if (prevArea >= 0.002f && curArea >= 0.002f && fIdx == prevIdx + 1) {
                    val ratio = max(curArea / prevArea, prevArea / curArea)
                    if (ratio > 1.48f) {
                        val pct = ((ratio - 1f) * 100f).toInt()
                        issues.add(
                            AiArtworkIssue(
                                component = layer.name,
                                severity = AiDefectSeverity.MEDIUM,
                                problem = "Volume jumped by ~$pct% between F${prevIdx + 1} and F${fIdx + 1} on \"${layer.name}\".",
                                suggestedCorrection = "Keep consistent silhouette size or use TWEEN_FRAMES / TRANSFORM_LAYER_FRAMES on F${fIdx + 1}.",
                                frameIndex = fIdx,
                                layerId = layer.id,
                                bounds = b,
                            ),
                        )
                    }
                    val dist = hypot(b.centerX - prevB.centerX, b.centerY - prevB.centerY)
                    if (dist > 0.32f) {
                        issues.add(
                            AiArtworkIssue(
                                component = layer.name,
                                severity = AiDefectSeverity.MEDIUM,
                                problem = "Large motion jump (${"%.2f".format(dist)}) between F${prevIdx + 1} and F${fIdx + 1} on \"${layer.name}\".",
                                suggestedCorrection = "Add intermediate breakdown poses with TWEEN_FRAMES between F${prevIdx + 1} and F${fIdx + 1} for a smooth arc.",
                                frameIndex = fIdx,
                                layerId = layer.id,
                                bounds = b,
                            ),
                        )
                    }
                }
                prevIdx = fIdx
                prevB = b
            }

            if (surfaceTopY != null && surfaceLayer != null && layer.id != surfaceLayer.id) {
                val delta = maxBottomY - surfaceTopY
                if (delta > 0.09f) {
                    issues.add(
                        AiArtworkIssue(
                            component = layer.name,
                            severity = AiDefectSeverity.HIGH,
                            problem = "Animated layer \"${layer.name}\" clips ~${"%.2f".format(delta)} below \"${surfaceLayer.name}\" surface (y=${"%.2f".format(surfaceTopY)}).",
                            suggestedCorrection = "Use TRANSFORM_LAYER_FRAMES with targetSurfaceY=${"%.2f".format(surfaceTopY)} to seat \"${layer.name}\" cleanly on top.",
                            frameIndex = populated.maxByOrNull { it.second.maxY }?.first ?: 0,
                            layerId = layer.id,
                        ),
                    )
                } else if (delta < -0.10f) {
                    issues.add(
                        AiArtworkIssue(
                            component = layer.name,
                            severity = AiDefectSeverity.MEDIUM,
                            problem = "Animated layer \"${layer.name}\" never reaches \"${surfaceLayer.name}\" surface (gap ~${"%.2f".format(abs(delta))}).",
                            suggestedCorrection = "Use TRANSFORM_LAYER_FRAMES with targetSurfaceY=${"%.2f".format(surfaceTopY)} or lower the contact keyframe to y=${"%.2f".format(surfaceTopY)}.",
                            frameIndex = populated.maxByOrNull { it.second.maxY }?.first ?: 0,
                            layerId = layer.id,
                        ),
                    )
                }
            }
        }
        return issues
    }

    private fun computeBounds(elements: List<StrokeElement>): NormalizedBounds? {
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var found = false
        for (el in elements) {
            if (el.isHidden || el.isEraser || el.points.isEmpty()) continue
            for (p in el.points) {
                if (p.x < minX) minX = p.x
                if (p.y < minY) minY = p.y
                if (p.x > maxX) maxX = p.x
                if (p.y > maxY) maxY = p.y
                found = true
            }
        }
        return if (found) NormalizedBounds(minX, minY, maxX, maxY) else null
    }
}
