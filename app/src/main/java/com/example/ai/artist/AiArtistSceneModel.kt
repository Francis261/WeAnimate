package com.example.ai.artist

import com.example.data.model.LayerData
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Depth plane an [SceneObjectIdentity] lives on. Drives z-order expectations and lets the
 * artist reason about "what must stay put" versus "what is allowed to move".
 */
enum class SceneDepthPlane(val label: String) {
    BACKGROUND("background"),
    MIDGROUND("middle ground"),
    FOREGROUND("foreground"),
    OVERLAY("overlay"),
}

/**
 * Semantic kind of a scene object. Determines which validation rules apply to it.
 */
enum class SceneObjectKind(val label: String) {
    CHARACTER("character"),
    PROP("prop"),
    ENVIRONMENT("environment"),
    LIGHTING("lighting"),
    EFFECT("effect"),
}

/**
 * How a scene object is allowed to change between frames.
 *
 * [STATIC] objects must keep identical geometry across every frame of the shot.
 * [ANIMATED] objects are allowed to translate / rotate / scale.
 * [DEFORMING] objects are additionally allowed to change their own shape.
 */
enum class SceneObjectMotion(val label: String) {
    STATIC("static"),
    ANIMATED("animated"),
    DEFORMING("deforming"),
}

/**
 * A stable identity for one drawable thing in the shot.
 *
 * The [objectId] is derived deterministically from the object's semantic key, so the same
 * logical object (the table, the hero's left arm) keeps the same identity across frames,
 * across rebuilds of the scene model, and across process restarts. It is NOT a random UUID:
 * random ids cannot be matched between frames.
 */
data class SceneObjectIdentity(
    val objectId: String,
    val name: String,
    val kind: SceneObjectKind,
    val layerId: String,
    val depthPlane: SceneDepthPlane,
    val characterId: String = "",
    val motion: SceneObjectMotion = SceneObjectMotion.STATIC,
    val semanticKeys: List<String> = emptyList(),
) {
    val isStatic: Boolean get() = motion == SceneObjectMotion.STATIC
}

/**
 * Per-frame presence + content signature of one [SceneObjectIdentity].
 *
 * The [signature] is a deterministic digest of the object's rendered geometry on that frame.
 * Two frames with the same signature are visually identical for that object.
 */
data class SceneObjectFrameState(
    val objectId: String,
    val frameIndex: Int,
    val present: Boolean,
    val elementCount: Int,
    val signature: String,
)

/**
 * A time-ordered motion track for one object: which frames are keys, which are in-betweens.
 */
data class SceneAnimationTrack(
    val trackId: String,
    val objectId: String,
    val label: String,
    val keyFrameIndices: List<Int>,
    val inBetweenFrameIndices: List<Int>,
    val description: String = "",
)

/**
 * Structured description of the shot the AI is producing.
 *
 * The scene model is the authoritative "what does this artwork contain" contract that sits
 * between the raw drawing commands and the language model. It answers, per frame:
 * which objects exist, which of them are allowed to move, what the accepted background is,
 * and which frames are keys versus in-betweens.
 */
data class AiArtistSceneModel(
    val sceneId: String = "",
    val environment: String = "",
    val cameraDescription: String = "",
    val lighting: String = "",
    val paletteHexes: List<String> = emptyList(),
    val horizonY: Float? = null,
    val objects: List<SceneObjectIdentity> = emptyList(),
    val frameStates: List<SceneObjectFrameState> = emptyList(),
    val tracks: List<SceneAnimationTrack> = emptyList(),
    /** Layer id holding the accepted, immutable environment artwork. */
    val backgroundLayerId: String = "",
    /** Frame whose background artwork was inspected and accepted as the reference. */
    val backgroundAcceptedFrame: Int = -1,
    /** Content signature of the accepted background frame. */
    val backgroundSignature: String = "",
    val updatedAtMs: Long = System.currentTimeMillis(),
) {
    val hasAcceptedBackground: Boolean
        get() = backgroundLayerId.isNotBlank() && backgroundAcceptedFrame >= 0 && backgroundSignature.isNotBlank()

    fun objectById(objectId: String): SceneObjectIdentity? =
        objects.firstOrNull { it.objectId == objectId }

    fun objectForLayer(layerId: String): SceneObjectIdentity? =
        objects.firstOrNull { it.layerId == layerId }

    fun statesFor(objectId: String): List<SceneObjectFrameState> =
        frameStates.filter { it.objectId == objectId }.sortedBy { it.frameIndex }

    fun trackFor(objectId: String): SceneAnimationTrack? =
        tracks.firstOrNull { it.objectId == objectId }

    val staticObjectIds: List<String>
        get() = objects.filter { it.isStatic }.map { it.objectId }

    /**
     * Renders the scene as a compact, model-readable block for the step prompt.
     * This is what lets the AI think about the shot as artwork instead of a stroke log.
     */
    fun toPromptLines(maxObjects: Int = 24): List<String> {
        val lines = mutableListOf<String>()
        lines.add("SCENE " + sceneId.ifBlank { "(unnamed)" })
        if (environment.isNotBlank()) lines.add("  ENVIRONMENT: " + environment)
        if (cameraDescription.isNotBlank()) lines.add("  CAMERA: " + cameraDescription)
        if (lighting.isNotBlank()) lines.add("  LIGHTING: " + lighting)
        horizonY?.let { lines.add("  HORIZON_Y: %.3f".format(Locale.US, it)) }
        if (paletteHexes.isNotEmpty()) lines.add("  PALETTE: " + paletteHexes.joinToString(", "))
        lines.add("  OBJECTS (stable objectId - reuse it every frame):")
        objects.take(maxObjects).forEach { o ->
            val states = statesFor(o.objectId)
            val present = states.count { it.present }
            val parts = if (o.semanticKeys.isEmpty()) "" else " keys=" + o.semanticKeys.take(6).joinToString("/")
            lines.add(
                "    - id=" + o.objectId + " \"" + o.name + "\" [" + o.kind.label + "/" +
                    o.depthPlane.label + "/" + o.motion.label + "]" +
                    " layer=" + o.layerId + " present=" + present + "/" + states.size + parts,
            )
        }
        if (objects.size > maxObjects) {
            lines.add("    - ... " + (objects.size - maxObjects) + " more objects (see LAYER_REGISTRY)")
        }
        if (hasAcceptedBackground) {
            lines.add(
                "  BACKGROUND_LOCKED: layer=" + backgroundLayerId + " acceptedAt=F" + (backgroundAcceptedFrame + 1) +
                    " sig=" + backgroundSignature.take(12) +
                    " - DO NOT redraw or recolor this layer on any other frame; reuse it unchanged.",
            )
        }
        val trackLines = tracks.filter { it.keyFrameIndices.isNotEmpty() || it.inBetweenFrameIndices.isNotEmpty() }
        if (trackLines.isNotEmpty()) {
            lines.add("  ANIMATION_TRACKS:")
            trackLines.take(maxObjects).forEach { t ->
                val keys = t.keyFrameIndices.joinToString(",") { "F" + (it + 1) }
                val ins = t.inBetweenFrameIndices.joinToString(",") { "F" + (it + 1) }
                lines.add("    - " + t.label + " (object=" + t.objectId + ") keys=[" + keys + "] inbetween=[" + ins + "]")
            }
        }
        return lines
    }

    // --------------------------------------------------------------------------------------
    // Persistence (JSON). Backward compatible: every field is optional on read.
    // --------------------------------------------------------------------------------------

    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("sceneId", sceneId)
        o.put("environment", environment)
        o.put("cameraDescription", cameraDescription)
        o.put("lighting", lighting)
        o.put("paletteHexes", JSONArray(paletteHexes))
        if (horizonY != null) o.put("horizonY", horizonY.toDouble())
        o.put("objects", JSONArray().also { arr ->
            objects.forEach { obj ->
                arr.put(JSONObject().apply {
                    put("objectId", obj.objectId)
                    put("name", obj.name)
                    put("kind", obj.kind.name)
                    put("layerId", obj.layerId)
                    put("depthPlane", obj.depthPlane.name)
                    put("characterId", obj.characterId)
                    put("motion", obj.motion.name)
                    put("semanticKeys", JSONArray(obj.semanticKeys))
                })
            }
        })
        o.put("frameStates", JSONArray().also { arr ->
            frameStates.forEach { st ->
                arr.put(JSONObject().apply {
                    put("objectId", st.objectId)
                    put("frameIndex", st.frameIndex)
                    put("present", st.present)
                    put("elementCount", st.elementCount)
                    put("signature", st.signature)
                })
            }
        })
        o.put("tracks", JSONArray().also { arr ->
            tracks.forEach { t ->
                arr.put(JSONObject().apply {
                    put("trackId", t.trackId)
                    put("objectId", t.objectId)
                    put("label", t.label)
                    put("keyFrameIndices", JSONArray(t.keyFrameIndices))
                    put("inBetweenFrameIndices", JSONArray(t.inBetweenFrameIndices))
                    put("description", t.description)
                })
            }
        })
        o.put("backgroundLayerId", backgroundLayerId)
        o.put("backgroundAcceptedFrame", backgroundAcceptedFrame)
        o.put("backgroundSignature", backgroundSignature)
        o.put("updatedAtMs", updatedAtMs)
        return o
    }

    companion object {
        fun fromJson(o: JSONObject?): AiArtistSceneModel {
            if (o == null) return AiArtistSceneModel()
            val objects = mutableListOf<SceneObjectIdentity>()
            o.optJSONArray("objects")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val e = arr.optJSONObject(i) ?: continue
                    objects.add(
                        SceneObjectIdentity(
                            objectId = e.optString("objectId"),
                            name = e.optString("name"),
                            kind = runCatching { SceneObjectKind.valueOf(e.optString("kind")) }
                                .getOrDefault(SceneObjectKind.PROP),
                            layerId = e.optString("layerId"),
                            depthPlane = runCatching { SceneDepthPlane.valueOf(e.optString("depthPlane")) }
                                .getOrDefault(SceneDepthPlane.MIDGROUND),
                            characterId = e.optString("characterId"),
                            motion = runCatching { SceneObjectMotion.valueOf(e.optString("motion")) }
                                .getOrDefault(SceneObjectMotion.STATIC),
                            semanticKeys = e.optJSONArray("semanticKeys")?.toStringList().orEmpty(),
                        ),
                    )
                }
            }
            val states = mutableListOf<SceneObjectFrameState>()
            o.optJSONArray("frameStates")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val e = arr.optJSONObject(i) ?: continue
                    states.add(
                        SceneObjectFrameState(
                            objectId = e.optString("objectId"),
                            frameIndex = e.optInt("frameIndex", -1),
                            present = e.optBoolean("present", false),
                            elementCount = e.optInt("elementCount", 0),
                            signature = e.optString("signature"),
                        ),
                    )
                }
            }
            val tracks = mutableListOf<SceneAnimationTrack>()
            o.optJSONArray("tracks")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val e = arr.optJSONObject(i) ?: continue
                    tracks.add(
                        SceneAnimationTrack(
                            trackId = e.optString("trackId"),
                            objectId = e.optString("objectId"),
                            label = e.optString("label"),
                            keyFrameIndices = e.optJSONArray("keyFrameIndices")?.toIntList().orEmpty(),
                            inBetweenFrameIndices = e.optJSONArray("inBetweenFrameIndices")?.toIntList().orEmpty(),
                            description = e.optString("description"),
                        ),
                    )
                }
            }
            return AiArtistSceneModel(
                sceneId = o.optString("sceneId"),
                environment = o.optString("environment"),
                cameraDescription = o.optString("cameraDescription"),
                lighting = o.optString("lighting"),
                paletteHexes = o.optJSONArray("paletteHexes")?.toStringList().orEmpty(),
                horizonY = if (o.has("horizonY")) o.optDouble("horizonY", 0.5).toFloat() else null,
                objects = objects,
                frameStates = states,
                tracks = tracks,
                backgroundLayerId = o.optString("backgroundLayerId"),
                backgroundAcceptedFrame = o.optInt("backgroundAcceptedFrame", -1),
                backgroundSignature = o.optString("backgroundSignature"),
                updatedAtMs = o.optLong("updatedAtMs", 0L),
            )
        }
    }
}

/**
 * Builds and maintains the [AiArtistSceneModel] against the live [ProjectData].
 *
 * All object ids are deterministic so the identity of an object survives:
 *  - frame-to-frame changes inside one run,
 *  - rebuilds of the scene model after every drawing step,
 *  - persistence of the task to disk and restoration on app restart.
 */
object AiArtistSceneBuilder {

    private const val FNV_OFFSET = -3750763034362895579L
    private const val FNV_PRIME = 1099511628211L

    /** Deterministic, stable id for a logical object. */
    fun objectIdFor(kind: SceneObjectKind, layerId: String, characterId: String, name: String): String {
        val key = kind.name + "|" + layerId + "|" + characterId + "|" + name.trim().lowercase(Locale.ROOT)
        return "obj_" + fnv1a(key)
    }

    private fun fnv1a(input: String): String {
        var hash = FNV_OFFSET
        for (ch in input) {
            hash = hash xor ch.code.toLong()
            hash *= FNV_PRIME
        }
        return java.lang.Long.toHexString(hash).padStart(16, '0')
    }

    /**
     * Builds (or refreshes) the scene model from the live project + task layer registry.
     *
     * Existing objects keep their identity; new layers produce new objects; layers that
     * disappeared are dropped. Static/moving classification comes from
     * [AiArtistQualityPolicy.classifyLayerMotion] so it stays consistent with the executor.
     */
    fun sync(
        existing: AiArtistSceneModel,
        project: ProjectData,
        layerPurposes: Map<String, String> = emptyMap(),
        characterIds: Map<String, String> = emptyMap(),
        layerRoles: Map<String, String> = emptyMap(),
    ): AiArtistSceneModel {
        val frameCount = project.frameCount.coerceAtLeast(1)
        val objects = mutableListOf<SceneObjectIdentity>()
        val frameStates = mutableListOf<SceneObjectFrameState>()

        for (layer in project.layers) {
            val purpose = layerPurposes[layer.id].orEmpty()
            val characterId = characterIds[layer.id].orEmpty()
            val kind = classifyKind(layer, purpose, characterId)
            val depth = classifyDepth(layer, purpose, kind)
            val motion = AiArtistQualityPolicy.classifyLayerMotion(layer.name, purpose, layerRoles[layer.id].orEmpty())
            val objectId = objectIdFor(kind, layer.id, characterId, layer.name)
            val semanticKeys = buildSemanticKeys(layer, characterId)
            objects.add(
                SceneObjectIdentity(
                    objectId = objectId,
                    name = layer.name,
                    kind = kind,
                    layerId = layer.id,
                    depthPlane = depth,
                    characterId = characterId,
                    motion = motion,
                    semanticKeys = semanticKeys,
                ),
            )
            for (f in 0 until frameCount) {
                val els = layer.frames.getOrNull(f)?.elements?.filter { !it.isHidden && !it.isEraser }.orEmpty()
                frameStates.add(
                    SceneObjectFrameState(
                        objectId = objectId,
                        frameIndex = f,
                        present = els.isNotEmpty(),
                        elementCount = els.size,
                        signature = contentSignature(els),
                    ),
                )
            }
        }

        // Preserve previously accepted background anchor if its layer still exists.
        val bgLayerId = existing.backgroundLayerId
        val bgAcceptedFrame = existing.backgroundAcceptedFrame
        val bgSignature = existing.backgroundSignature
        val keepBackground = bgLayerId.isNotBlank() && objects.any { it.layerId == bgLayerId }

        return existing.copy(
            objects = objects,
            frameStates = frameStates,
            paletteHexes = existing.paletteHexes.ifEmpty { defaultPaletteOf(project) },
            backgroundLayerId = if (keepBackground) bgLayerId else "",
            backgroundAcceptedFrame = if (keepBackground) bgAcceptedFrame else -1,
            backgroundSignature = if (keepBackground) bgSignature else "",
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    private fun defaultPaletteOf(project: ProjectData): List<String> {
        val argb = project.backgroundColorArgb
        return listOf(String.format(Locale.US, "#%06X", (argb.toInt() and 0xFFFFFF)))
    }

    private fun classifyKind(layer: LayerData, purpose: String, characterId: String): SceneObjectKind {
        if (characterId.isNotBlank()) return SceneObjectKind.CHARACTER
        val key = (purpose + " " + layer.name).lowercase(Locale.ROOT)
        return when {
            key.contains("character") || key.contains("hero") || key.contains("actor") -> SceneObjectKind.CHARACTER
            key.contains("fx") || key.contains("effect") || key.contains("particle") || key.contains("glow") -> SceneObjectKind.EFFECT
            key.contains("light") -> SceneObjectKind.LIGHTING
            AiArtistQualityPolicy.isBackdropLayerName(layer.name) -> SceneObjectKind.ENVIRONMENT
            else -> SceneObjectKind.PROP
        }
    }

    private fun classifyDepth(layer: LayerData, purpose: String, kind: SceneObjectKind): SceneDepthPlane {
        if (kind == SceneObjectKind.EFFECT || kind == SceneObjectKind.LIGHTING) return SceneDepthPlane.OVERLAY
        if (kind == SceneObjectKind.ENVIRONMENT || AiArtistQualityPolicy.isBackdropLayerName(layer.name)) {
            return SceneDepthPlane.BACKGROUND
        }
        // Foreground props sit above characters; everything else is middle ground.
        val key = (purpose + " " + layer.name).lowercase(Locale.ROOT)
        val foregroundTokens = listOf("foreground", "fg ", "near ", "front")
        if (foregroundTokens.any { key.contains(it) }) return SceneDepthPlane.FOREGROUND
        if (layer.parallaxDepth >= 1.2f) return SceneDepthPlane.FOREGROUND
        if (layer.parallaxDepth <= 0.8f) return SceneDepthPlane.BACKGROUND
        return SceneDepthPlane.MIDGROUND
    }

    private fun buildSemanticKeys(layer: LayerData, characterId: String): List<String> {
        val keys = linkedSetOf<String>()
        if (characterId.isNotBlank()) keys.add(characterId)
        layer.frames.asSequence()
            .flatMap { it.elements.asSequence() }
            .forEach { el ->
                el.partId?.takeIf { it.isNotBlank() }?.let { keys.add(it) }
                el.label?.takeIf { it.isNotBlank() }?.let { keys.add(it) }
            }
        return keys.take(12).toList()
    }

    /**
     * Deterministic content digest of a set of rendered elements.
     *
     * Two frames with the same digest contain visually equivalent artwork for that object,
     * which is what makes "the background changed" a checkable fact rather than a guess.
     */
    fun contentSignature(elements: List<StrokeElement>): String {
        if (elements.isEmpty()) return ""
        // The digest is built from per-element descriptors and then SORTED, so it measures
        // the artwork itself. Sorting the elements by id instead would make the signature
        // depend on random UUIDs and report false "the background changed" defects.
        val descriptors = mutableListOf<String>()
        elements.forEach { el ->
            val sb = StringBuilder()
            sb.append(el.shapeKind?.name ?: "PATH")
            sb.append('|').append(el.colorArgb)
            sb.append('|').append(el.fillColorArgb ?: -1L)
            sb.append('|').append(el.strokeWidthNorm)
            sb.append('|').append(el.gradientStyle.name)
            sb.append('|').append(el.points.size)
            sb.append('|').append(el.isClosedPath)
            sb.append('|').append(el.label ?: "")
            sb.append('|').append(el.partId ?: "")
            sb.append('|').append(el.characterId ?: "")
            val b = boundsOf(el)
            sb.append('|').append((b[0] * 1000).roundToInt())
            sb.append(',').append((b[1] * 1000).roundToInt())
            sb.append(',').append((b[2] * 1000).roundToInt())
            sb.append(',').append((b[3] * 1000).roundToInt())
            sb.append(';')
            descriptors.add(sb.toString())
        }
        return fnv1a(descriptors.sorted().joinToString(""))
    }

    private fun boundsOf(el: StrokeElement): FloatArray {
        if (el.points.isEmpty()) return floatArrayOf(0f, 0f, 0f, 0f)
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
        return floatArrayOf(minX, minY, maxX, maxY)
    }

    /**
     * Marks the environment artwork on [frameIndex] as the accepted background reference.
     * Only a layer classified as environment/backdrop may be accepted.
     */
    fun acceptBackground(
        scene: AiArtistSceneModel,
        project: ProjectData,
        frameIndex: Int,
    ): AiArtistSceneModel {
        val candidate = scene.objects.firstOrNull { it.kind == SceneObjectKind.ENVIRONMENT }
            ?: scene.objects.firstOrNull { it.depthPlane == SceneDepthPlane.BACKGROUND }
            ?: return scene
        val layer = project.layers.firstOrNull { it.id == candidate.layerId } ?: return scene
        val els = layer.frames.getOrNull(frameIndex)?.elements?.filter { !it.isHidden && !it.isEraser }.orEmpty()
        if (els.isEmpty()) return scene
        val sig = contentSignature(els)
        return scene.copy(
            backgroundLayerId = candidate.layerId,
            backgroundAcceptedFrame = frameIndex,
            backgroundSignature = sig,
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    /**
     * Compares every frame of the accepted background layer against the accepted reference.
     *
     * Returns the list of frames whose background artwork drifted away from the accepted
     * signature. An empty list means the environment stayed put.
     */
    fun detectBackgroundDrift(
        scene: AiArtistSceneModel,
        project: ProjectData,
    ): List<Int> {
        if (!scene.hasAcceptedBackground) return emptyList()
        val layer = project.layers.firstOrNull { it.id == scene.backgroundLayerId } ?: return emptyList()
        val frameCount = project.frameCount.coerceAtLeast(1)
        val drifted = mutableListOf<Int>()
        for (f in 0 until frameCount) {
            if (f == scene.backgroundAcceptedFrame) continue
            val els = layer.frames.getOrNull(f)?.elements?.filter { !it.isHidden && !it.isEraser }.orEmpty()
            if (els.isEmpty()) {
                drifted.add(f) // background vanished on this frame
                continue
            }
            if (contentSignature(els) != scene.backgroundSignature) drifted.add(f)
        }
        return drifted
    }

    /**
     * Restores drifted background frames from the accepted reference frame.
     * Returns the updated project and the list of repaired frame indices.
     */
    fun restoreAcceptedBackground(
        scene: AiArtistSceneModel,
        project: ProjectData,
    ): Pair<ProjectData, List<Int>> {
        if (!scene.hasAcceptedBackground) return project to emptyList()
        val li = project.layers.indexOfFirst { it.id == scene.backgroundLayerId }
        if (li < 0) return project to emptyList()
        val layer = project.layers[li]
        val acceptedFrame = layer.frames.getOrNull(scene.backgroundAcceptedFrame) ?: return project to emptyList()
        val repaired = mutableListOf<Int>()
        val frames = layer.frames.toMutableList()
        for (f in frames.indices) {
            if (f == scene.backgroundAcceptedFrame) continue
            val cur = frames.getOrNull(f) ?: continue
            val els = cur.elements.filter { !it.isHidden && !it.isEraser }
            if (els.isEmpty() || contentSignature(els) != scene.backgroundSignature) {
                frames[f] = cur.copy(elements = acceptedFrame.elements)
                repaired.add(f)
            }
        }
        if (repaired.isEmpty()) return project to emptyList()
        val updatedLayers = project.layers.toMutableList()
        updatedLayers[li] = layer.copy(frames = frames)
        return project.copy(layers = updatedLayers) to repaired
    }

    /**
     * Frames where a declared object is missing even though it exists on other frames.
     * This catches "the arm disappeared between F3 and F4".
     */
    fun detectMissingObjectFrames(scene: AiArtistSceneModel): Map<String, List<Int>> {
        val result = mutableMapOf<String, List<Int>>()
        scene.objects.forEach { obj ->
            val states = scene.statesFor(obj.objectId)
            if (states.size < 2) return@forEach
            val present = states.filter { it.present }
            if (present.isEmpty() || present.size == states.size) return@forEach
            val missing = states.filter { !it.present }.map { it.frameIndex }
            if (missing.isNotEmpty()) result[obj.objectId] = missing
        }
        return result
    }
}

private fun JSONArray.toStringList(): List<String> {
    val out = mutableListOf<String>()
    for (i in 0 until length()) {
        optString(i).takeIf { it.isNotBlank() }?.let { out.add(it) }
    }
    return out
}

private fun JSONArray.toIntList(): List<Int> {
    val out = mutableListOf<Int>()
    for (i in 0 until length()) out.add(optInt(i))
    return out
}