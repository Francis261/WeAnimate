package com.example.ai.artist.director

import com.example.ai.artist.AnimationTaskComponent
import com.example.ai.artist.AnimationTaskManager
import com.example.ai.artist.AnimationTaskStatus
import com.example.ai.artist.ArtistLayerRole
import com.example.ai.artist.ArtistPlanResponse
import com.example.ai.artist.ArtistStage
import com.example.ai.artist.ArtistStageStatus
import com.example.data.model.ProjectData
import java.util.Locale

/**
 * Structured, animation-principle-aware planner that converts natural language requests
 * (and optional LLM plan responses) into a dependency-aware, persistable [AnimationPlan].
 */
object AiAnimationPlanner {

    private val WORD_NUMBERS = mapOf(
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6,
        "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "twelve" to 12,
        "sixteen" to 16, "twenty" to 20, "twenty-four" to 24, "twenty four" to 24,
    )

    private val COLOR_KEYWORDS = mapOf(
        "red" to "#D62828",
        "crimson" to "#B5172D",
        "blue" to "#2563EB",
        "navy" to "#1E294D",
        "green" to "#16A34A",
        "emerald" to "#059669",
        "yellow" to "#EAB308",
        "gold" to "#D4A017",
        "orange" to "#EA580C",
        "purple" to "#7C3AED",
        "pink" to "#EC4899",
        "black" to "#1B1E28",
        "white" to "#F1F5F9",
        "silver" to "#94A3B8",
        "brown" to "#7C4A2D",
        "cyan" to "#06B6D4",
    )

    fun createPlan(
        userRequest: String,
        project: ProjectData,
        sceneId: String = "scene_001",
    ): AnimationPlan {
        val clean = userRequest.trim()
        val lower = clean.lowercase(Locale.ROOT)
        val action = detectActionKind(lower)
        val requestedFrames = parseFrameCount(lower, project.frameCount)
        val fps = parseFps(lower, project.fps)
        val charSpec = extractCharacterSpec(clean, lower)
        val hasHair = lower.contains("hair") || lower.contains("ponytail")
        val hasClothing = listOf("scarf", "cape", "cloak", "coat", "robe", "dress", "ribbon", "cloth", "outfit").any { it in lower }
        val hasEffects = listOf("effect", "fx", "motion", "speed", "dust", "spark", "trail", "aura", "smoke", "particle", "burst").any { it in lower }
        val hasBg = listOf("background", "bg", "street", "city", "dojo", "forest", "sky", "night", "sunset", "room", "arena").any { it in lower }

        val layerSpecs = mutableListOf<DirectorLayerSpec>()
        val comps = mutableListOf<DirectorComponentSpec>()
        var order = 0

        if (hasBg) {
            val bgId = "ls_bg"
            layerSpecs.add(
                DirectorLayerSpec(
                    specId = bgId,
                    layerName = "Background",
                    purpose = "BACKGROUND",
                    layerRole = ArtistLayerRole.BACKGROUND,
                    orderPriority = order++,
                    requiresIndependentLayer = true,
                    boundLayerId = findExistingId(project, "BACKGROUND", "Background"),
                )
            )
            comps.add(
                DirectorComponentSpec(
                    id = "comp_bg",
                    title = "Background Setup",
                    purpose = "BACKGROUND",
                    layerSpecId = bgId,
                    targetLayerName = "Background",
                    // The background is static environment artwork: it is authored once and
                    // reused on every frame, so it is planned as a single reference frame.
                    frameStart = 0,
                    frameEnd = 0,
                    keyframeIndices = listOf(0),
                    dependencies = emptyList(),
                    parallelSafeGroup = "setup_independent",
                    priority = 0,
                    drawingRequirements = listOf("Establish ground plane and background contrast behind character"),
                    qualityRequirements = listOf("Do not obscure character silhouette"),
                )
            )
        }

        // Character body layer — always created/reused once across ALL frames!
        val bodyLayerName = "${charSpec.name} Body"
        val bodySpecId = "ls_body"
        layerSpecs.add(
            DirectorLayerSpec(
                specId = bodySpecId,
                layerName = bodyLayerName,
                purpose = "BASE_COLOR",
                layerRole = ArtistLayerRole.BASE_COLOR,
                characterId = charSpec.characterId,
                orderPriority = order++,
                requiresIndependentLayer = true,
                boundLayerId = findExistingId(project, "BASE_COLOR", bodyLayerName),
            )
        )
        val bodyPoses = buildPoseSequence(action, requestedFrames, charSpec.name)
        val bodyKeyframes = bodyPoses.filter { it.isKeyframe }.map { it.frameIndex }.ifEmpty { listOf(0, requestedFrames - 1).distinct() }
        val bodyDeps = if (hasBg) listOf("comp_bg") else emptyList()
        comps.add(
            DirectorComponentSpec(
                id = "comp_body",
                title = "${charSpec.name} Body ${action.label}",
                purpose = "BASE_COLOR",
                layerSpecId = bodySpecId,
                targetLayerName = bodyLayerName,
                characterId = charSpec.characterId,
                frameStart = 0,
                frameEnd = requestedFrames - 1,
                keyframeIndices = bodyKeyframes,
                poses = bodyPoses,
                dependencies = bodyDeps,
                priority = 1,
                drawingRequirements = listOf(
                    "Reuse the single \"$bodyLayerName\" layer across all $requestedFrames frames",
                    "Use previous-frame onion-skin reference before drawing frame N",
                    "Maintain consistent head-to-body ratio (${charSpec.headToBodyRatio}) and outfit palette",
                ),
                qualityRequirements = listOf(
                    "Readable silhouette and distinct limb separation",
                    "No sudden position jump, scale drift, or missing frame gap",
                ),
            )
        )

        val secondaryIds = mutableListOf<String>()
        if (hasHair) {
            val hairName = "${charSpec.name} Hair"
            val hairSpecId = "ls_hair"
            layerSpecs.add(
                DirectorLayerSpec(
                    specId = hairSpecId,
                    layerName = hairName,
                    purpose = "SECONDARY_MOTION",
                    layerRole = ArtistLayerRole.DETAILS,
                    characterId = charSpec.characterId,
                    orderPriority = order++,
                    requiresIndependentLayer = true,
                    boundLayerId = findExistingId(project, "SECONDARY_MOTION", hairName),
                )
            )
            val hairCompId = "comp_hair"
            secondaryIds.add(hairCompId)
            comps.add(
                DirectorComponentSpec(
                    id = hairCompId,
                    title = "${charSpec.name} Hair Follow-Through",
                    purpose = "SECONDARY_MOTION",
                    layerSpecId = hairSpecId,
                    targetLayerName = hairName,
                    characterId = charSpec.characterId,
                    frameStart = 0,
                    frameEnd = requestedFrames - 1,
                    keyframeIndices = bodyKeyframes,
                    poses = bodyPoses.map { p ->
                        p.copy(
                            description = "Hair trailing opposite velocity with lag=${"%.2f".format(Locale.ROOT, p.secondaryLagNorm)} relative to ${p.phase.label} head position",
                        )
                    },
                    dependencies = listOf("comp_body"),
                    parallelSafeGroup = "secondary_motion",
                    priority = 2,
                    drawingRequirements = listOf(
                        "Follow-through & overlapping action lagging 1–2 frames behind head bob",
                        "Keep root anchored consistently to skull across all frames",
                    ),
                    qualityRequirements = listOf("Continuous arc with no detached hair strokes"),
                )
            )
        }

        if (hasClothing) {
            val clothLabel = when {
                "scarf" in lower -> "Scarf"
                "cape" in lower -> "Cape"
                "cloak" in lower -> "Cloak"
                "ribbon" in lower -> "Ribbon"
                else -> "Clothing"
            }
            val clothName = "${charSpec.name} $clothLabel"
            val clothSpecId = "ls_clothing"
            layerSpecs.add(
                DirectorLayerSpec(
                    specId = clothSpecId,
                    layerName = clothName,
                    purpose = "SECONDARY_MOTION",
                    layerRole = ArtistLayerRole.DETAILS,
                    characterId = charSpec.characterId,
                    orderPriority = order++,
                    requiresIndependentLayer = true,
                    boundLayerId = findExistingId(project, "SECONDARY_MOTION", clothName),
                )
            )
            val clothCompId = "comp_clothing"
            secondaryIds.add(clothCompId)
            comps.add(
                DirectorComponentSpec(
                    id = clothCompId,
                    title = "${charSpec.name} $clothLabel Follow-Through",
                    purpose = "SECONDARY_MOTION",
                    layerSpecId = clothSpecId,
                    targetLayerName = clothName,
                    characterId = charSpec.characterId,
                    frameStart = 0,
                    frameEnd = requestedFrames - 1,
                    keyframeIndices = bodyKeyframes,
                    poses = bodyPoses.map { p ->
                        p.copy(
                            description = "$clothLabel billow/wave trailing motion (lag=${"%.2f".format(Locale.ROOT, p.secondaryLagNorm)}) for ${p.phase.label}",
                        )
                    },
                    dependencies = listOf("comp_body"),
                    parallelSafeGroup = "secondary_motion",
                    priority = 2,
                    drawingRequirements = listOf(
                        "S-curve wave flow lagging behind torso direction",
                        "Anchor neck/waist attachment solidly to body layer",
                    ),
                    qualityRequirements = listOf("Consistent color and smooth wave transitions"),
                )
            )
        }

        val preReviewDeps = mutableListOf("comp_body").apply { addAll(secondaryIds) }
        if (hasEffects) {
            val fxName = "Motion FX"
            val fxSpecId = "ls_fx"
            layerSpecs.add(
                DirectorLayerSpec(
                    specId = fxSpecId,
                    layerName = fxName,
                    purpose = "FX",
                    layerRole = ArtistLayerRole.FX,
                    orderPriority = order++,
                    requiresIndependentLayer = true,
                    boundLayerId = findExistingId(project, "FX", fxName),
                )
            )
            val fxCompId = "comp_fx"
            comps.add(
                DirectorComponentSpec(
                    id = fxCompId,
                    title = "Motion Effects & Action Lines",
                    purpose = "FX",
                    layerSpecId = fxSpecId,
                    targetLayerName = fxName,
                    frameStart = 0,
                    frameEnd = requestedFrames - 1,
                    keyframeIndices = bodyKeyframes,
                    dependencies = preReviewDeps.toList(),
                    priority = 3,
                    drawingRequirements = listOf(
                        "Speed lines, dust puffs on contact frames, and directional motion trails",
                        "Reuse single \"$fxName\" layer across frames",
                    ),
                    qualityRequirements = listOf("Enhance action readability without obscuring silhouette"),
                )
            )
            preReviewDeps.add(fxCompId)
        }

        // Final mandatory visual continuity & QC review component
        comps.add(
            DirectorComponentSpec(
                id = "comp_review",
                title = "Final Continuity & Quality Review",
                purpose = "POLISH",
                layerSpecId = bodySpecId,
                targetLayerName = bodyLayerName,
                characterId = charSpec.characterId,
                frameStart = 0,
                frameEnd = requestedFrames - 1,
                keyframeIndices = bodyKeyframes,
                dependencies = preReviewDeps.toList(),
                priority = 4,
                requiresIndependentLayer = false,
                drawingRequirements = listOf("Inspect contact sheet, loop seam, and adjacent-frame continuity"),
                qualityRequirements = listOf(
                    "Zero BLOCKER QC or continuity defects",
                    "All planned frames populated with consistent character identity",
                ),
            )
        )

        val palette = (charSpec.outfitColorsHex + listOf("#161922", "#E2E8F0")).distinct().take(6)
        return AnimationPlan(
            projectId = project.id,
            sceneId = sceneId,
            originalRequest = clean,
            objective = clean.take(140).ifBlank { "Create ${action.label.lowercase(Locale.ROOT)} animation" },
            actionKind = action,
            totalFrames = requestedFrames,
            fps = fps,
            styleNotes = buildString {
                append("Action=${action.label}; Frames=${requestedFrames}@${fps}fps")
                if (charSpec.clothingDescription.isNotBlank()) append("; Outfit=${charSpec.clothingDescription}")
                if (charSpec.hairDescription.isNotBlank()) append("; Hair=${charSpec.hairDescription}")
            },
            paletteHexes = palette,
            characters = listOf(charSpec),
            layerSpecs = layerSpecs,
            components = comps,
            continuityRules = listOf(
                "One stable layer ID per logical animation element across all frames",
                "Inspect frame N-1 via onion skin before drawing frame N",
                "Maintain character scale within ±22% and consistent head-to-body ratio",
                "Avoid position jumps beyond natural stride/motion arc per frame",
                "Maintain palette consistency across frames",
            ),
            qualityCriteria = listOf(
                "All planned frames populated on intended layers",
                "No duplicate layers with same purpose/name",
                "Technical QC gate passes with zero BLOCKER findings",
                "Continuity review completed and targeted defects resolved",
            ),
        )
    }

    /**
     * Merges an LLM-provided [ArtistPlanResponse] into an existing [AnimationPlan] without
     * discarding already-completed components, bound layer IDs, or animation-principle pose specs.
     */
    fun mergeWithModelPlan(existing: AnimationPlan, modelPlan: ArtistPlanResponse): AnimationPlan {
        val mergedPalette = (existing.paletteHexes + modelPlan.paletteHexes).distinct().take(8)
        val mergedCriteria = (existing.qualityCriteria + modelPlan.completionCriteria).distinct().take(10)
        val mergedStyle = listOf(existing.styleNotes, modelPlan.styleNotes).filter { it.isNotBlank() }.distinct().joinToString(" · ").take(240)
        val existingIds = existing.components.map { AnimationTaskManager.normalizeLayerKey(it.targetLayerName) to it }.toMap()
        val updatedComps = existing.components.map { comp ->
            if (comp.status == DirectorCompletionStatus.ACCEPTED || comp.status == DirectorCompletionStatus.VISUALLY_REVIEWED) {
                comp
            } else {
                val matchingStage = modelPlan.stages.firstOrNull {
                    AnimationTaskManager.normalizeLayerKey(it.targetLayerName) == AnimationTaskManager.normalizeLayerKey(comp.targetLayerName)
                }
                if (matchingStage != null && matchingStage.goal.isNotBlank()) {
                    comp.copy(drawingRequirements = (comp.drawingRequirements + matchingStage.goal.take(120)).distinct().take(5))
                } else comp
            }
        }
        val extraComps = mutableListOf<DirectorComponentSpec>()
        val extraLayers = existing.layerSpecs.toMutableList()
        modelPlan.stages.forEachIndexed { idx, st ->
            val key = AnimationTaskManager.normalizeLayerKey(st.targetLayerName)
            if (key.isNotEmpty() && key !in existingIds) {
                val purpose = AnimationTaskManager.inferPurpose(st.targetLayerName, st.layerRole.name)
                if (purpose !in setOf("BACKGROUND", "BASE_COLOR", "SECONDARY_MOTION", "FX", "POLISH")) {
                    val specId = "ls_model_$idx"
                    if (extraLayers.none { AnimationTaskManager.normalizeLayerKey(it.layerName) == key }) {
                        extraLayers.add(
                            DirectorLayerSpec(
                                specId = specId,
                                layerName = st.targetLayerName,
                                purpose = purpose,
                                layerRole = st.layerRole,
                                orderPriority = extraLayers.size,
                                requiresIndependentLayer = purpose in setOf("SHADING", "HIGHLIGHT", "PROP", "LINE_ART"),
                            )
                        )
                    }
                    extraComps.add(
                        DirectorComponentSpec(
                            id = st.id.ifBlank { "comp_model_$idx" },
                            title = st.title,
                            purpose = purpose,
                            layerSpecId = specId,
                            targetLayerName = st.targetLayerName,
                            frameStart = 0,
                            frameEnd = (existing.totalFrames - 1).coerceAtLeast(0),
                            dependencies = listOf("comp_body"),
                            priority = 3,
                            drawingRequirements = listOf(st.goal.take(120)).filter { it.isNotBlank() },
                        )
                    )
                }
            }
        }
        return existing.copy(
            styleNotes = mergedStyle,
            paletteHexes = mergedPalette,
            qualityCriteria = mergedCriteria,
            layerSpecs = extraLayers,
            components = updatedComps + extraComps,
        )
    }

    /**
     * Converts an [AnimationPlan] directly into Native AI Artist [ArtistStage] + [AnimationTaskComponent]
     * records so there is zero competing task storage between Director and Executor.
     */
    fun toArtistStages(plan: AnimationPlan): List<ArtistStage> =
        plan.components.mapIndexed { idx, c ->
            val role = plan.layerSpecs.firstOrNull { it.specId == c.layerSpecId }?.layerRole
                ?: runCatching { ArtistLayerRole.valueOf(c.purpose) }.getOrDefault(ArtistLayerRole.DETAILS)
            ArtistStage(
                id = c.id,
                title = c.title,
                layerRole = role,
                targetLayerName = c.targetLayerName,
                goal = buildString {
                    append(c.drawingRequirements.firstOrNull().orEmpty().ifBlank { "Complete ${c.title}" })
                    if (c.poses.isNotEmpty()) {
                        append(" | Key poses: ")
                        append(c.poses.filter { it.isKeyframe }.take(4).joinToString(", ") { "F${it.frameIndex + 1}:${it.phase.label}" })
                    }
                }.take(240),
                status = if (idx == 0) ArtistStageStatus.IN_PROGRESS else ArtistStageStatus.PENDING,
                maxAttempts = c.maxAttempts,
            )
        }

    fun toAnimationTaskComponents(plan: AnimationPlan, project: ProjectData): List<AnimationTaskComponent> {
        val maxFrame = (project.frameCount - 1).coerceAtLeast(0)
        return plan.components.map { c ->
            val boundId = plan.layerSpecs.firstOrNull { it.specId == c.layerSpecId }?.boundLayerId.orEmpty()
                .ifBlank { findExistingId(project, c.purpose, c.targetLayerName) }
            val liveLayer = boundId.takeIf { it.isNotBlank() }?.let { id -> project.layers.firstOrNull { it.id == id } }
            val completed = liveLayer?.let(AnimationTaskManager::populatedFrameIndices).orEmpty()
            AnimationTaskComponent(
                id = c.id,
                title = c.title,
                layerId = boundId,
                layerName = liveLayer?.name ?: c.targetLayerName,
                purpose = c.purpose,
                characterOrObject = c.characterId,
                frameStart = c.frameStart.coerceIn(0, maxFrame),
                frameEnd = c.frameEnd.coerceIn(0, maxFrame),
                keyFrames = c.keyframeIndices.filter { it in 0..maxFrame },
                completedFrames = completed,
                dependencies = c.dependencies,
                requiresIndependentLayer = c.requiresIndependentLayer,
                status = mapToTaskStatus(c.status),
                outstandingCorrections = c.outstandingCorrections,
            )
        }
    }

    fun buildPoseSequence(action: DirectorActionKind, totalFrames: Int, charName: String): List<DirectorPoseSpec> {
        val count = totalFrames.coerceAtLeast(1)
        return when (action) {
            DirectorActionKind.RUN -> {
                val pattern = listOf(
                    Triple(AnimationPosePhase.CONTACT, 0.0f, 18f) to true,
                    Triple(AnimationPosePhase.DOWN, 0.035f, 22f) to false,
                    Triple(AnimationPosePhase.PASSING, -0.01f, 20f) to true,
                    Triple(AnimationPosePhase.UP, -0.045f, 24f) to false,
                    Triple(AnimationPosePhase.OPPOSITE_CONTACT, 0.0f, 18f) to true,
                    Triple(AnimationPosePhase.DOWN, 0.035f, 22f) to false,
                    Triple(AnimationPosePhase.PASSING, -0.01f, 20f) to true,
                    Triple(AnimationPosePhase.UP, -0.045f, 24f) to false,
                )
                List(count) { i ->
                    val (triple, planted) = pattern[(i * pattern.size) / count.coerceAtLeast(1)]
                    val (phase, bob, lean) = triple
                    val armSign = if (i < count / 2) 1f else -1f
                    val lag = if (phase == AnimationPosePhase.UP) 0.09f else if (phase == AnimationPosePhase.DOWN) 0.03f else 0.06f
                    DirectorPoseSpec(
                        frameIndex = i,
                        phase = phase,
                        description = "$charName ${phase.label}: lean ${lean.toInt()}°, bob=${"%.3f".format(Locale.ROOT, bob)}, opposite arm drive",
                        hipOffsetY = bob,
                        torsoLeanDeg = lean,
                        armSwingNorm = armSign * if (phase == AnimationPosePhase.CONTACT || phase == AnimationPosePhase.OPPOSITE_CONTACT) 1f else 0.55f,
                        secondaryLagNorm = lag,
                        footPlanted = planted && (phase == AnimationPosePhase.CONTACT || phase == AnimationPosePhase.OPPOSITE_CONTACT),
                        isKeyframe = phase in setOf(AnimationPosePhase.CONTACT, AnimationPosePhase.PASSING, AnimationPosePhase.OPPOSITE_CONTACT),
                    )
                }
            }
            DirectorActionKind.WALK -> {
                val pattern = listOf(
                    Triple(AnimationPosePhase.CONTACT, 0.0f, 6f),
                    Triple(AnimationPosePhase.DOWN, 0.025f, 8f),
                    Triple(AnimationPosePhase.PASSING, -0.01f, 6f),
                    Triple(AnimationPosePhase.UP, -0.03f, 7f),
                    Triple(AnimationPosePhase.OPPOSITE_CONTACT, 0.0f, 6f),
                    Triple(AnimationPosePhase.DOWN, 0.025f, 8f),
                    Triple(AnimationPosePhase.PASSING, -0.01f, 6f),
                    Triple(AnimationPosePhase.UP, -0.03f, 7f),
                )
                List(count) { i ->
                    val (phase, bob, lean) = pattern[(i * pattern.size) / count.coerceAtLeast(1)]
                    DirectorPoseSpec(
                        frameIndex = i,
                        phase = phase,
                        description = "$charName walk ${phase.label}: counter-swing arms, level stride",
                        hipOffsetY = bob,
                        torsoLeanDeg = lean,
                        armSwingNorm = if (i < count / 2) 0.65f else -0.65f,
                        secondaryLagNorm = 0.03f,
                        footPlanted = phase == AnimationPosePhase.CONTACT || phase == AnimationPosePhase.OPPOSITE_CONTACT,
                        isKeyframe = phase in setOf(AnimationPosePhase.CONTACT, AnimationPosePhase.PASSING, AnimationPosePhase.OPPOSITE_CONTACT),
                    )
                }
            }
            DirectorActionKind.ATTACK -> {
                val pattern = listOf(
                    AnimationPosePhase.ANTICIPATION,
                    AnimationPosePhase.STRIKE,
                    AnimationPosePhase.IMPACT,
                    AnimationPosePhase.FOLLOW_THROUGH,
                    AnimationPosePhase.RECOVERY,
                )
                List(count) { i ->
                    val phase = pattern[(i * pattern.size) / count.coerceAtLeast(1)]
                    DirectorPoseSpec(
                        frameIndex = i,
                        phase = phase,
                        description = "$charName attack ${phase.label}",
                        hipOffsetY = if (phase == AnimationPosePhase.ANTICIPATION || phase == AnimationPosePhase.IMPACT) 0.02f else 0f,
                        torsoLeanDeg = when (phase) {
                            AnimationPosePhase.ANTICIPATION -> -16f
                            AnimationPosePhase.STRIKE -> 22f
                            AnimationPosePhase.IMPACT -> 28f
                            AnimationPosePhase.FOLLOW_THROUGH -> 18f
                            else -> 0f
                        },
                        secondaryLagNorm = if (phase == AnimationPosePhase.IMPACT || phase == AnimationPosePhase.FOLLOW_THROUGH) 0.1f else 0.04f,
                        footPlanted = true,
                        isKeyframe = phase != AnimationPosePhase.FOLLOW_THROUGH,
                    )
                }
            }
            DirectorActionKind.JUMP -> {
                val pattern = listOf(
                    AnimationPosePhase.ANTICIPATION to 0.04f,
                    AnimationPosePhase.UP to -0.10f,
                    AnimationPosePhase.PASSING to -0.18f,
                    AnimationPosePhase.DOWN to -0.06f,
                    AnimationPosePhase.IMPACT to 0.04f,
                    AnimationPosePhase.RECOVERY to 0.0f,
                )
                List(count) { i ->
                    val (phase, bob) = pattern[(i * pattern.size) / count.coerceAtLeast(1)]
                    DirectorPoseSpec(
                        frameIndex = i,
                        phase = phase,
                        description = "$charName jump ${phase.label}",
                        hipOffsetY = bob,
                        footPlanted = phase == AnimationPosePhase.ANTICIPATION || phase == AnimationPosePhase.IMPACT || phase == AnimationPosePhase.RECOVERY,
                        isKeyframe = true,
                    )
                }
            }
            else -> List(count) { i ->
                DirectorPoseSpec(
                    frameIndex = i,
                    phase = if (i == 0 || i == count - 1) AnimationPosePhase.IDLE else AnimationPosePhase.CUSTOM,
                    description = "$charName pose F${i + 1}/$count",
                    isKeyframe = i == 0 || i == count - 1 || i == count / 2,
                )
            }
        }
    }

    /**
     * Returns all components whose dependencies are ACCEPTED/VISUALLY_REVIEWED/TECHNICALLY_COMPLETE,
     * prioritizing already IN_PROGRESS components so the director finishes active work before switching.
     */
    fun getRunnableComponents(plan: AnimationPlan): List<DirectorComponentSpec> {
        val satisfiedIds = plan.components
            .filter {
                it.status == DirectorCompletionStatus.ACCEPTED ||
                    it.status == DirectorCompletionStatus.VISUALLY_REVIEWED ||
                    (it.purpose != "POLISH" && it.status == DirectorCompletionStatus.TECHNICALLY_COMPLETE)
            }
            .map { it.id }
            .toSet()

        val runnable = plan.components.filter { comp ->
            comp.status != DirectorCompletionStatus.ACCEPTED &&
                comp.status != DirectorCompletionStatus.BLOCKED &&
                comp.status != DirectorCompletionStatus.TECHNICALLY_COMPLETE &&
                comp.dependencies.all { dep -> dep in satisfiedIds }
        }
        return runnable.sortedWith(
            compareBy<DirectorComponentSpec> {
                when (it.status) {
                    DirectorCompletionStatus.IN_PROGRESS -> 0
                    DirectorCompletionStatus.NEEDS_REVIEW -> 1
                    DirectorCompletionStatus.VISUALLY_REVIEWED -> 2
                    else -> 3
                }
            }.thenBy { it.priority }
        )
    }

    fun getParallelReadyIds(plan: AnimationPlan, primary: DirectorComponentSpec): List<String> {
        if (primary.parallelSafeGroup.isBlank()) return emptyList()
        return getRunnableComponents(plan)
            .filter { it.id != primary.id && it.parallelSafeGroup == primary.parallelSafeGroup }
            .map { it.id }
    }

    private fun detectActionKind(lower: String): DirectorActionKind = when {
        listOf("running", "sprint", "run ").any { it in lower } || lower.endsWith("run") -> DirectorActionKind.RUN
        listOf("walking", "walk").any { it in lower } -> DirectorActionKind.WALK
        listOf("jumping", "jump", "leap").any { it in lower } -> DirectorActionKind.JUMP
        listOf("attack", "slash", "strike", "punch", "kick", "fight", "swing").any { it in lower } -> DirectorActionKind.ATTACK
        listOf("turn around", "turning", "turn").any { it in lower } -> DirectorActionKind.TURN
        listOf("falling", "fall", "collapse", "trip").any { it in lower } -> DirectorActionKind.FALL
        listOf("idle", "breathing", "standing").any { it in lower } -> DirectorActionKind.IDLE
        else -> DirectorActionKind.SCENE
    }

    private fun parseFrameCount(lower: String, fallback: Int): Int {
        Regex("(\\d{1,3})[-\\s]*frames?").find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
            return it.coerceIn(1, 120)
        }
        for ((word, n) in WORD_NUMBERS) {
            if (lower.contains("$word-frame") || lower.contains("$word frame")) return n
        }
        return fallback.coerceAtLeast(1)
    }

    private fun parseFps(lower: String, fallback: Int): Int =
        Regex("(\\d{1,2})\\s*fps").find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(4, 60)
            ?: fallback.coerceIn(4, 60)

    private fun extractCharacterSpec(clean: String, lower: String): DirectorCharacterSpec {
        val name = when {
            "ninja" in lower -> "Ninja"
            "viking" in lower -> "Viking"
            "knight" in lower -> "Knight"
            "wizard" in lower || "mage" in lower -> "Mage"
            "cat" in lower -> "Cat"
            "dog" in lower -> "Dog"
            "robot" in lower -> "Robot"
            "warrior" in lower -> "Warrior"
            "samurai" in lower -> "Samurai"
            "hero" in lower -> "Hero"
            else -> "Character"
        }
        val colors = COLOR_KEYWORDS.entries.filter { (kw, _) -> Regex("\\b$kw\\b").containsMatchIn(lower) }.map { it.value }.distinct()
        val hair = if ("hair" in lower) "flowing hair" else ""
        val outfit = listOf("red outfit", "scarf", "cape", "cloak", "armor", "robe", "hoodie", "outfit").firstOrNull { it in lower }.orEmpty()
        return DirectorCharacterSpec(
            characterId = "char_${name.lowercase(Locale.ROOT)}",
            name = name,
            description = clean.take(120),
            outfitColorsHex = colors.ifEmpty { listOf("#D62828", "#1B1E28") },
            hairDescription = hair,
            clothingDescription = outfit,
        )
    }

    private fun findExistingId(project: ProjectData, purpose: String, targetName: String): String {
        val norm = AnimationTaskManager.normalizeLayerKey(targetName)
        return project.layers.firstOrNull { it.name.equals(targetName, ignoreCase = true) }?.id
            ?: project.layers.firstOrNull { norm.isNotEmpty() && AnimationTaskManager.normalizeLayerKey(it.name) == norm }?.id
            ?: if (purpose == "BACKGROUND") project.layers.firstOrNull { it.isBackgroundFill }?.id.orEmpty() else ""
    }

    private fun mapToTaskStatus(status: DirectorCompletionStatus): AnimationTaskStatus = when (status) {
        DirectorCompletionStatus.NOT_STARTED -> AnimationTaskStatus.NOT_STARTED
        DirectorCompletionStatus.IN_PROGRESS -> AnimationTaskStatus.IN_PROGRESS
        DirectorCompletionStatus.BLOCKED -> AnimationTaskStatus.BLOCKED
        DirectorCompletionStatus.NEEDS_REVIEW -> AnimationTaskStatus.NEEDS_REVIEW
        DirectorCompletionStatus.TECHNICALLY_COMPLETE,
        DirectorCompletionStatus.VISUALLY_REVIEWED,
        DirectorCompletionStatus.ACCEPTED -> AnimationTaskStatus.COMPLETED
    }
}
