package com.example.ai.artist

import com.example.data.model.CharacterIdentity
import com.example.data.model.FrameData
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Severity of a detected artwork defect.
 */
enum class AiDefectSeverity(val label: String) {
    INFO("info"),
    LOW("low"),
    MEDIUM("medium"),
    HIGH("high"),
    CRITICAL("critical");

    val isBlocking: Boolean get() = this == HIGH || this == CRITICAL
}

/**
 * One structured, actionable defect found in the rendered artwork.
 *
 * The shape mirrors the critique contract the model is asked to produce, so a deterministic
 * finding and a model finding can be merged into a single review report.
 */
data class AiArtworkIssue(
    val component: String,
    val severity: AiDefectSeverity,
    val problem: String,
    val suggestedCorrection: String,
    val frameIndex: Int = -1,
    val layerId: String = "",
    /** "DETERMINISTIC_GEOMETRY" or "VISION_MODEL" - never claim a vision review that did not happen. */
    val source: String = SOURCE_DETERMINISTIC,
    /** Exact normalized [0..1] region of the defective element so fixes target only the flaw. */
    val bounds: NormalizedBounds? = null,
) {
    fun formattedBounds(): String = bounds?.let {
        "[x=${"%.2f".format(it.minX)}..${"%.2f".format(it.maxX)}, y=${"%.2f".format(it.minY)}..${"%.2f".format(it.maxY)}]"
    }.orEmpty()

    companion object {
        const val SOURCE_DETERMINISTIC = "DETERMINISTIC_GEOMETRY"
        const val SOURCE_VISION = "VISION_MODEL"
    }
}

/**
 * The structured critique of a single frame.
 */
data class FrameCritique(
    val frameIndex: Int,
    val overallStatus: String,
    val issues: List<AiArtworkIssue>,
    val source: String = AiArtworkIssue.SOURCE_DETERMINISTIC,
) {
    val hasBlockingIssue: Boolean get() = issues.any { it.severity.isBlocking }

    companion object {
        const val STATUS_PASSED = "passed"
        const val STATUS_NEEDS_REVISION = "needs_revision"
        const val STATUS_FAILED = "failed"

        fun statusFor(issues: List<AiArtworkIssue>): String = when {
            issues.any { it.severity == AiDefectSeverity.CRITICAL } -> STATUS_FAILED
            issues.any { it.severity.isBlocking } -> STATUS_NEEDS_REVISION
            issues.isEmpty() -> STATUS_PASSED
            else -> STATUS_NEEDS_REVISION
        }
    }
}

/**
 * Deterministic artwork defect detection over the real [ProjectData].
 *
 * Every check here is reproducible and does not depend on a model being available. It is
 * the floor of the quality gate: a frame can only be accepted when the deterministic
 * checks pass AND the required visual review passed (where vision is available).
 */
object AiArtistDefectDetector {

    /** Part ids that represent limbs and must connect to the torso. */
    private val LIMB_PART_PREFIXES = listOf(
        "arm_", "leg_", "hand_", "boot_", "shoe_", "forearm", "upper_arm", "upper_leg",
        "lower_leg", "wing_", "tail_", "skirt_", "sleeve_",
    )

    /** Part ids that represent the torso / pelvis core of a character. */
    private val TORSO_PART_NAMES = setOf(
        "torso", "waist", "pelvis", "chest", "body", "hip", "spine", "coat_body", "dress_body",
    )

    /** Labels / part ids that identify leftover construction guides. */
    private val GUIDE_TOKENS = listOf(
        "construction", "guide", "sketch_", "rough_", "block_in", "mannequin", "blueprint",
    )

    /** Minimum area (normalized) for an unfilled closed region to count as a real hole. */
    private const val MIN_UNFILLED_AREA = 0.008f

    /** Tolerance used when testing whether a limb touches the torso. */
    private const val CONNECTIVITY_TOLERANCE = 0.035f

    /** Closed paths whose semantic name indicates intentional hollow linework (not an uncolored fill). */
    private val INTENTIONAL_HOLLOW_TOKENS = listOf(
        "outline", "lineart", "line_art", "ring", "halo", "glasses", "spectacle",
        "frame", "wire", "rim", "orbit", "ripple", "hoop", "collar_trim",
    )

    /**
     * Builds the full critique of one frame.
     */
    fun critiqueFrame(
        project: ProjectData,
        frameIndex: Int,
        scene: AiArtistSceneModel = AiArtistSceneModel(),
        characters: List<CharacterIdentity> = emptyList(),
        sceneId: String? = scene.sceneId.takeIf { it.isNotBlank() },
    ): FrameCritique {
        val issues = mutableListOf<AiArtworkIssue>()
        issues += detectBackgroundDrift(scene, project)
        issues += detectMissingCharacterParts(project, frameIndex, characters, sceneId)
        issues += detectFloatingLimbs(project, frameIndex)
        issues += detectUnfilledRegions(project, frameIndex)
        issues += detectConstructionGuides(project, frameIndex)
        issues += detectDuplicateObjects(project, frameIndex)
        issues += detectEmptyFrame(project, frameIndex)
        return FrameCritique(
            frameIndex = frameIndex,
            overallStatus = FrameCritique.statusFor(issues),
            issues = issues,
        )
    }

    /**
     * The background of the shot drifted away from the accepted reference.
     */
    fun detectBackgroundDrift(
        scene: AiArtistSceneModel,
        project: ProjectData,
    ): List<AiArtworkIssue> {
        if (!scene.hasAcceptedBackground) return emptyList()
        val drifted = AiArtistSceneBuilder.detectBackgroundDrift(scene, project)
        if (drifted.isEmpty()) return emptyList()
        return drifted.map { frame ->
            AiArtworkIssue(
                component = "background",
                severity = AiDefectSeverity.HIGH,
                problem = "Background artwork changed on F${frame + 1}; it must stay identical to the accepted background.",
                suggestedCorrection = "Restore the accepted background frame content on F${frame + 1} and never redraw the background layer.",
                frameIndex = frame,
                layerId = scene.backgroundLayerId,
            )
        }
    }

    /**
     * Parts declared in a character's registry that are absent from the frame.
     */
    fun detectMissingCharacterParts(
        project: ProjectData,
        frameIndex: Int,
        characters: List<CharacterIdentity>,
        sceneId: String? = null,
    ): List<AiArtworkIssue> {
        if (characters.isEmpty()) return emptyList()
        val issues = mutableListOf<AiArtworkIssue>()
        characters.forEach { character ->
            if (!character.appliesToScene(sceneId)) return@forEach
            val partSpecs = character.resolvedPartsForScene(sceneId)
            val parts = partSpecs.filter { it.required }.map { it.partId }.ifEmpty { partSpecs.map { it.partId } }
            if (parts.isEmpty()) return@forEach
            val present = project.layers
                .flatMap { it.frames.getOrNull(frameIndex)?.elements.orEmpty() }
                .filter { it.characterId == character.characterId || (it.characterId.isNullOrBlank() && it.partId != null) }
                .mapNotNull { it.partId }
                .map { it.lowercase() }
                .toSet()
            if (present.isEmpty()) return@forEach
            // Only report missing parts when the frame is substantially drawn. A frame
            // that is still under construction must not be reported as a broken character.
            if (present.size < maxOf(2, parts.size / 3)) return@forEach
            val missing = parts
                .map { it.lowercase() }
                .filter { part -> present.none { p -> p == part || p.contains(part) || part.contains(p) } }
                .take(6)
            missing.forEach { part ->
                val spec = partSpecs.firstOrNull { it.partId.equals(part, ignoreCase = true) }
                val parentHint = spec?.parentPartId?.let { " and attach it to '$it'" } ?: " and keep it connected to the body"
                issues.add(
                    AiArtworkIssue(
                        component = "${character.name}:$part",
                        severity = AiDefectSeverity.HIGH,
                        problem = "Character part '$part' is missing from the frame.",
                        suggestedCorrection = "Draw the missing '$part' for ${character.name}$parentHint.",
                        frameIndex = frameIndex,
                    ),
                )
            }
        }
        return issues
    }

    /**
     * Limbs that are not connected to the torso core.
     */
    fun detectFloatingLimbs(project: ProjectData, frameIndex: Int): List<AiArtworkIssue> {
        val issues = mutableListOf<AiArtworkIssue>()
        project.layers.forEach { layer ->
            val elements = layer.frames.getOrNull(frameIndex)?.elements.orEmpty()
                .filter { !it.isHidden && !it.isEraser && it.points.isNotEmpty() }
            val torsoBounds = elements
                .filter { el -> isTorsoPart(el.partId) }
                .map { boundsOf(it) }
                .takeIf { it.isNotEmpty() }
                ?: return@forEach
            val merged = mergeBounds(torsoBounds)
            elements.filter { el -> isLimbPart(el.partId) }.forEach { limb ->
                val b = boundsOf(limb)
                val touches = boundsOverlap(b, merged, CONNECTIVITY_TOLERANCE)
                if (!touches) {
                    val limbBounds = NormalizedBounds(b[0], b[1], b[2], b[3])
                    val torsoCenter = NormalizedBounds(merged[0], merged[1], merged[2], merged[3])
                    val dx = torsoCenter.centerX - limbBounds.centerX
                    val dy = torsoCenter.centerY - limbBounds.centerY
                    val dirHint = "Shift or extend by about (dx=${"%.2f".format(dx)}, dy=${"%.2f".format(dy)}) toward torso core [x=${"%.2f".format(merged[0])}..${"%.2f".format(merged[2])}, y=${"%.2f".format(merged[1])}..${"%.2f".format(merged[3])}]."
                    issues.add(
                        AiArtworkIssue(
                            component = limb.partId ?: limb.label ?: "limb",
                            severity = AiDefectSeverity.HIGH,
                            problem = "Limb at ${limbBounds.let { "[x=${"%.2f".format(it.minX)}..${"%.2f".format(it.maxX)}, y=${"%.2f".format(it.minY)}..${"%.2f".format(it.maxY)}]" }} is disconnected from the torso.",
                            suggestedCorrection = "Use TRANSFORM_ELEMENTS or EDIT_PATH_POINTS on '${limb.label ?: limb.partId ?: "limb"}'. $dirHint",
                            frameIndex = frameIndex,
                            layerId = layer.id,
                            bounds = limbBounds,
                        ),
                    )
                }
            }
        }
        return issues
    }

    /**
     * Closed regions that were never filled - the classic "unfinished shape" artefact.
     */
    fun detectUnfilledRegions(project: ProjectData, frameIndex: Int): List<AiArtworkIssue> {
        val issues = mutableListOf<AiArtworkIssue>()
        project.layers.forEach { layer ->
            val elements = layer.frames.getOrNull(frameIndex)?.elements.orEmpty()
            elements.filter { !it.isHidden && !it.isEraser }.forEach { el ->
                if (el.shapeKind != null) return@forEach
                if (el.points.size < 3) return@forEach
                if (!el.isClosedPath) return@forEach
                if (el.fillColorArgb != null) return@forEach
                if (el.shapeFilled) return@forEach
                val semantic = "${el.label.orEmpty()} ${el.partId.orEmpty()}".lowercase()
                if (INTENTIONAL_HOLLOW_TOKENS.any { it in semantic }) return@forEach
                val b = boundsOf(el)
                val area = (b[2] - b[0]) * (b[3] - b[1])
                if (area >= MIN_UNFILLED_AREA) {
                    val nb = NormalizedBounds(b[0], b[1], b[2], b[3])
                    val target = el.label ?: el.partId ?: "unfilled_region"
                    issues.add(
                        AiArtworkIssue(
                            component = target,
                            severity = AiDefectSeverity.MEDIUM,
                            problem = "Closed contour '$target' at [x=${"%.2f".format(nb.minX)}..${"%.2f".format(nb.maxX)}, y=${"%.2f".format(nb.minY)}..${"%.2f".format(nb.maxY)}] was left unfilled.",
                            suggestedCorrection = "Fill '$target' via FLOOD_FILL at (${"%.2f".format(nb.centerX)}, ${"%.2f".format(nb.centerY)}) or replace it with fillHex+filled=true.",
                            frameIndex = frameIndex,
                            layerId = layer.id,
                            bounds = nb,
                        ),
                    )
                }
            }
        }
        return issues
    }

    /**
     * Construction guides that would ship as final artwork.
     */
    fun detectConstructionGuides(project: ProjectData, frameIndex: Int): List<AiArtworkIssue> {
        val issues = mutableListOf<AiArtworkIssue>()
        project.layers.forEach { layer ->
            val elements = layer.frames.getOrNull(frameIndex)?.elements.orEmpty()
            elements.filter { !it.isHidden }.forEach { el ->
                val isGuide = el.creationSource == "construction_guide" ||
                    el.poseRole == "construction_guide" ||
                    GUIDE_TOKENS.any { tok ->
                        (el.label ?: "").lowercase().contains(tok) ||
                            (el.partId ?: "").lowercase().contains(tok)
                    }
                if (isGuide) {
                    val b = boundsOf(el)
                    val nb = NormalizedBounds(b[0], b[1], b[2], b[3])
                    val target = el.label ?: el.partId ?: "construction_guide"
                    issues.add(
                        AiArtworkIssue(
                            component = target,
                            severity = AiDefectSeverity.MEDIUM,
                            problem = "Construction guide '$target' at [x=${"%.2f".format(nb.minX)}..${"%.2f".format(nb.maxX)}, y=${"%.2f".format(nb.minY)}..${"%.2f".format(nb.maxY)}] is still visible.",
                            suggestedCorrection = "Hide the guide layer or call DELETE_ELEMENTS for targetLabel='$target' on layerId='${layer.id}'.",
                            frameIndex = frameIndex,
                            layerId = layer.id,
                            bounds = nb,
                        ),
                    )
                }
            }
        }
        return issues
    }

    /**
     * The same semantic part drawn twice in one frame.
     */
    fun detectDuplicateObjects(project: ProjectData, frameIndex: Int): List<AiArtworkIssue> {
        val issues = mutableListOf<AiArtworkIssue>()
        project.layers.forEach { layer ->
            val elements = layer.frames.getOrNull(frameIndex)?.elements.orEmpty()
                .filter { !it.isHidden && !it.isEraser }
            val byKey = elements
                .filter { !it.partId.isNullOrBlank() || !it.label.isNullOrBlank() }
                .groupBy { el -> (el.characterId ?: "") + "|" + (el.partId ?: el.label ?: "") }
            byKey.forEach { (key, group) ->
                if (group.size > 1) {
                    val u = mergeBounds(group.map { boundsOf(it) })
                    val nb = NormalizedBounds(u[0], u[1], u[2], u[3])
                    val comp = key.substringAfter('|')
                    issues.add(
                        AiArtworkIssue(
                            component = comp,
                            severity = AiDefectSeverity.MEDIUM,
                            problem = "Duplicate artwork for '$key' (${group.size} copies in one frame at [x=${"%.2f".format(nb.minX)}..${"%.2f".format(nb.maxX)}, y=${"%.2f".format(nb.minY)}..${"%.2f".format(nb.maxY)}]).",
                            suggestedCorrection = "Call DELETE_ELEMENTS for duplicate '$comp' in that region on layerId='${layer.id}' and keep one clean instance.",
                            frameIndex = frameIndex,
                            layerId = layer.id,
                            bounds = nb,
                        ),
                    )
                }
            }
        }
        return issues
    }

    /**
     * A planned frame that contains no artwork at all.
     */
    fun detectEmptyFrame(project: ProjectData, frameIndex: Int): List<AiArtworkIssue> {
        val hasArtwork = project.layers.any { layer ->
            layer.isVisible && layer.frames.getOrNull(frameIndex)?.elements?.any { !it.isHidden && !it.isEraser && it.points.isNotEmpty() } == true
        }
        if (hasArtwork) return emptyList()
        return listOf(
            AiArtworkIssue(
                component = "frame",
                severity = AiDefectSeverity.CRITICAL,
                problem = "F${frameIndex + 1} contains no visible artwork.",
                suggestedCorrection = "Draw the missing frame using the previous frame and the next keyframe as references.",
                frameIndex = frameIndex,
            ),
        )
    }

    /**
     * Colour flicker between adjacent frames of one layer.
     */
    fun detectFlicker(
        project: ProjectData,
        layerId: String,
        maxColorDistance: Int = 120,
    ): List<AiArtworkIssue> {
        val layer = project.layers.firstOrNull { it.id == layerId } ?: return emptyList()
        val issues = mutableListOf<AiArtworkIssue>()
        var prev: List<Long> = emptyList()
        layer.frames.forEachIndexed { index, frame ->
            val colors = frame.elements
                .filter { !it.isHidden && !it.isEraser }
                .map { it.colorArgb }
                .distinct()
            if (prev.isNotEmpty() && colors.isNotEmpty()) {
                val distance = paletteDistance(prev, colors)
                if (distance > maxColorDistance) {
                    issues.add(
                        AiArtworkIssue(
                            component = layer.name,
                            severity = AiDefectSeverity.MEDIUM,
                            problem = "Palette shifts noticeably on F${index + 1} (distance $distance).",
                            suggestedCorrection = "Reuse the established palette for this layer; avoid new colours mid-shot.",
                            frameIndex = index,
                            layerId = layerId,
                        ),
                    )
                }
            }
            if (colors.isNotEmpty()) prev = colors
        }
        return issues
    }

    // ------------------------------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------------------------------

    private fun isTorsoPart(partId: String?): Boolean {
        val p = partId?.lowercase()?.trim() ?: return false
        return TORSO_PART_NAMES.any { p == it || p.startsWith(it) || p.endsWith(it) }
    }

    private fun isLimbPart(partId: String?): Boolean {
        val p = partId?.lowercase()?.trim() ?: return false
        return LIMB_PART_PREFIXES.any { p.startsWith(it) || p.contains(it) }
    }

    private fun boundsOf(el: StrokeElement): FloatArray {
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        el.points.forEach { p ->
            if (p.x < minX) minX = p.x
            if (p.y < minY) minY = p.y
            if (p.x > maxX) maxX = p.x
            if (p.y > maxY) maxY = p.y
        }
        if (minX > maxX) return floatArrayOf(0f, 0f, 0f, 0f)
        return floatArrayOf(minX, minY, maxX, maxY)
    }

    private fun mergeBounds(list: List<FloatArray>): FloatArray {
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        list.forEach { b ->
            minX = min(minX, b[0])
            minY = min(minY, b[1])
            maxX = max(maxX, b[2])
            maxY = max(maxY, b[3])
        }
        return floatArrayOf(minX, minY, maxX, maxY)
    }

    private fun boundsOverlap(a: FloatArray, b: FloatArray, tolerance: Float): Boolean {
        val overlapX = min(a[2], b[2]) - max(a[0], b[0])
        val overlapY = min(a[3], b[3]) - max(a[1], b[1])
        return overlapX >= -tolerance && overlapY >= -tolerance
    }

    private fun paletteDistance(a: List<Long>, b: List<Long>): Int {
        if (a.isEmpty() || b.isEmpty()) return 0
        var best = Int.MAX_VALUE
        a.forEach { ca ->
            var local = Int.MAX_VALUE
            b.forEach { cb ->
                val dr = abs(((ca.toInt() shr 16) and 0xFF) - ((cb.toInt() shr 16) and 0xFF))
                val dg = abs(((ca.toInt() shr 8) and 0xFF) - ((cb.toInt() shr 8) and 0xFF))
                val db = abs((ca.toInt() and 0xFF) - (cb.toInt() and 0xFF))
                local = min(local, dr + dg + db)
            }
            best = min(best, local)
        }
        return if (best == Int.MAX_VALUE) 0 else best
    }
}