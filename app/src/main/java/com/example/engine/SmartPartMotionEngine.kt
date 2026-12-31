package com.example.engine

import com.example.ai.artist.AiArtistAnchorEngine
import com.example.ai.artist.AiArtistSceneLayoutEngine
import com.example.ai.artist.NormalizedBounds
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

enum class SmartMotionCategory(val label: String) {
    CHARACTER("Character"),
    VEHICLE_PROP("Props & Vehicles"),
    NATURE_SKY("Nature & Sky"),
    UNIVERSAL("Universal"),
}

enum class SmartMotionPreset(
    val displayName: String,
    val category: SmartMotionCategory,
    val description: String,
) {
    BLINK_AND_BREATHE("Blink & Breathe", SmartMotionCategory.CHARACTER, "Idle breathing, natural blink & soft hair sway"),
    BLINK("Eye Blink", SmartMotionCategory.CHARACTER, "Smooth looping anime blink"),
    BREATHE("Idle Breathe", SmartMotionCategory.CHARACTER, "Gentle chest rise and head follow-through"),
    TALK_CYCLE("Talk Cycle", SmartMotionCategory.CHARACTER, "Rhythmic mouth movement with subtle head nod"),
    HAIR_SWAY("Hair Breeze", SmartMotionCategory.CHARACTER, "Flowing hair and scarf breeze motion"),
    DRIVE("Drive Cruise", SmartMotionCategory.VEHICLE_PROP, "Spinning wheels, suspension bounce & travel"),
    WHEEL_SPIN("Wheel Spin", SmartMotionCategory.VEHICLE_PROP, "Spin wheels in place with engine hum"),
    LANTERN_SWING("Lantern Swing", SmartMotionCategory.VEHICLE_PROP, "Pendulum swing with warm glow pulse"),
    ROCKET_LAUNCH("Rocket Launch", SmartMotionCategory.VEHICLE_PROP, "Flickering flame, rumble & upward lift"),
    FLY_FLAP("Flap & Glide", SmartMotionCategory.NATURE_SKY, "Symmetric wing flaps with flight bob"),
    WIND_SWAY("Wind Sway", SmartMotionCategory.NATURE_SKY, "Canopy or flower sways from anchored base"),
    CLOUD_DRIFT("Cloud Drift", SmartMotionCategory.NATURE_SKY, "Calm seamless sky drift"),
    CRYSTAL_PULSE("Crystal Pulse", SmartMotionCategory.NATURE_SKY, "Mystic hover with gentle scale pulse"),
    BOUNCE_PHYSICS("Bounce", SmartMotionCategory.UNIVERSAL, "Gravity arc with contact squash & stretch"),
    FLOAT_IDLE("Float", SmartMotionCategory.UNIVERSAL, "Weightless sinusoidal hover"),
    SCALE_PULSE("Pulse", SmartMotionCategory.UNIVERSAL, "Rhythmic breathing swell around base"),
    SHAKE_IMPACT("Shake", SmartMotionCategory.UNIVERSAL, "Energetic decaying tremor"),
    SLIDE_CROSS("Slide Across", SmartMotionCategory.UNIVERSAL, "Eased horizontal glide across frame");

    companion object {
        fun fromToken(raw: String): SmartMotionPreset? {
            val k = raw.trim().uppercase(Locale.US).replace("-", "_").replace(" ", "_")
            return entries.firstOrNull { it.name == k } ?: when {
                "BLINK" in k && "BREATH" in k -> BLINK_AND_BREATHE
                "BLINK" in k -> BLINK
                "BREATH" in k || "IDLE" in k -> BREATHE
                "TALK" in k || "SPEAK" in k || "LIP" in k -> TALK_CYCLE
                "HAIR" in k -> HAIR_SWAY
                "DRIVE" in k || "ROLL" in k || "CAR" in k -> DRIVE
                "WHEEL" in k || "SPIN" in k -> WHEEL_SPIN
                "LANTERN" in k || "SWING" in k || "PENDULUM" in k -> LANTERN_SWING
                "ROCKET" in k || "LAUNCH" in k || "THRUST" in k || "TAKEOFF" in k -> ROCKET_LAUNCH
                "FLAP" in k || "FLY" in k || "WING" in k -> FLY_FLAP
                "SWAY" in k || "WIND" in k -> WIND_SWAY
                "CLOUD" in k || "DRIFT" in k -> CLOUD_DRIFT
                "CRYSTAL" in k || "GLOW" in k -> CRYSTAL_PULSE
                "BOUNCE" in k || "JUMP" in k || "HOP" in k -> BOUNCE_PHYSICS
                "FLOAT" in k || "HOVER" in k -> FLOAT_IDLE
                "PULSE" in k || "THROB" in k -> SCALE_PULSE
                "SHAKE" in k || "VIBRAT" in k || "RUMBLE" in k -> SHAKE_IMPACT
                "SLIDE" in k || "GLIDE" in k || "MOVE" in k -> SLIDE_CROSS
                else -> null
            }
        }
    }
}

/**
 * Shared part-aware animation engine used identically by BOTH Native AI Artist (`ANIMATE_PARTS`)
 * and the human Smart Studio sheet. Drives real named blueprint/character/object parts cleanly
 * across timeline frames and gracefully animates arbitrary freehand drawings.
 */
object SmartPartMotionEngine {

    /**
     * Suggests the most relevant motion presets for a layer based on its name and part labels.
     */
    fun suggestPresetsForLayer(layer: LayerData, frameIndex: Int = 0): List<SmartMotionPreset> {
        val els = layer.frames.getOrNull(frameIndex)?.elements.orEmpty()
        val tokens = (listOf(layer.name) + els.mapNotNull { it.label } + els.mapNotNull { it.partId })
            .joinToString(" ").lowercase(Locale.US)
        val picks = linkedSetOf<SmartMotionPreset>()
        when {
            "wheel" in tokens || "car" in tokens || "rim" in tokens -> {
                picks += SmartMotionPreset.DRIVE
                picks += SmartMotionPreset.WHEEL_SPIN
                picks += SmartMotionPreset.BOUNCE_PHYSICS
            }
            "wing" in tokens || "bird" in tokens -> {
                picks += SmartMotionPreset.FLY_FLAP
                picks += SmartMotionPreset.FLOAT_IDLE
                picks += SmartMotionPreset.SLIDE_CROSS
            }
            "eye" in tokens || "iris" in tokens || "hair" in tokens || "hero" in tokens || "knight" in tokens -> {
                picks += SmartMotionPreset.BLINK_AND_BREATHE
                picks += SmartMotionPreset.TALK_CYCLE
                picks += SmartMotionPreset.BLINK
                picks += SmartMotionPreset.HAIR_SWAY
            }
            "lantern" in tokens || "tassel" in tokens || "lamp" in tokens -> {
                picks += SmartMotionPreset.LANTERN_SWING
                picks += SmartMotionPreset.FLOAT_IDLE
            }
            "rocket" in tokens || "exhaust" in tokens -> {
                picks += SmartMotionPreset.ROCKET_LAUNCH
                picks += SmartMotionPreset.SHAKE_IMPACT
            }
            "canopy" in tokens || "pine_tier" in tokens || "petal" in tokens || "tree" in tokens || "flower" in tokens -> {
                picks += SmartMotionPreset.WIND_SWAY
                picks += SmartMotionPreset.SCALE_PULSE
            }
            "cloud" in tokens -> {
                picks += SmartMotionPreset.CLOUD_DRIFT
                picks += SmartMotionPreset.FLOAT_IDLE
            }
            "crystal" in tokens || "shard" in tokens -> {
                picks += SmartMotionPreset.CRYSTAL_PULSE
                picks += SmartMotionPreset.FLOAT_IDLE
            }
        }
        picks += SmartMotionPreset.BOUNCE_PHYSICS
        picks += SmartMotionPreset.FLOAT_IDLE
        picks += SmartMotionPreset.SCALE_PULSE
        return picks.toList()
    }

    /**
     * Bakes smooth, loopable, 100% editable per-frame [StrokeElement] motion directly onto
     * [layer] across `[startFrame..endFrame]`, always reading the clean pose from [sourceFrame].
     */
    fun animateLayer(
        layer: LayerData,
        preset: SmartMotionPreset,
        startFrame: Int,
        endFrame: Int,
        totalFrames: Int,
        aspectRatio: Float = 16f / 9f,
        intensity: Float = 1.0f,
        cycles: Float = 1.0f,
        travelX: Float = 0f,
        sourceFrame: Int = startFrame,
    ): LayerData {
        val safeTotal = totalFrames.coerceAtLeast(1)
        val fromF = startFrame.coerceIn(0, safeTotal - 1)
        val toF = endFrame.coerceIn(fromF, safeTotal - 1)
        val srcIdx = sourceFrame.coerceIn(0, (layer.frames.size - 1).coerceAtLeast(0))
        val baseEls = layer.frames.getOrNull(srcIdx)?.elements.orEmpty()
        if (baseEls.isEmpty()) return layer

        val safeIntensity = intensity.takeIf { it.isFinite() }?.coerceIn(0.15f, 2.5f) ?: 1.0f
        val safeCycles = cycles.takeIf { it.isFinite() }?.coerceIn(0.5f, 6.0f) ?: 1.0f
        val safeAr = aspectRatio.coerceIn(0.55f, 2.2f)
        val union = AiArtistSceneLayoutEngine.unionBounds(baseEls) ?: return layer
        val span = (toF - fromF).coerceAtLeast(1)

        // Precompute anchor pivots for parts once so every frame pivots cleanly around the same point!
        val leftEyeBox = unionOfMatching(baseEls) { "left_eye" in it || "left_iris" in it || "left_pupil" in it }
        val rightEyeBox = unionOfMatching(baseEls) { "right_eye" in it || "right_iris" in it || "right_pupil" in it }
        val mouthBox = unionOfMatching(baseEls) { "mouth" in it }
        val bodyBox = unionOfMatching(baseEls) { "bird_body" in it || "car_body" in it || "head" in it } ?: union
        val leftWheelBox = unionOfMatching(baseEls) { it == "wheel_left" || it == "rim_left" }
        val rightWheelBox = unionOfMatching(baseEls) { it == "wheel_right" || it == "rim_right" }
        val lanternCapBox = unionOfMatching(baseEls) { "lantern_cap" in it } ?: NormalizedBounds(union.centerX - 0.02f, union.minY, union.centerX + 0.02f, union.minY + 0.02f)

        val frames = layer.frames.toMutableList()
        while (frames.size < safeTotal) frames.add(FrameData())

        for (f in fromF..toF) {
            val u = if (toF == fromF) 0f else (f - fromF).toFloat() / span.toFloat() // 0..1
            val phase = u * safeCycles * 2f * PI.toFloat()
            val wave = sin(phase)
            val cosWave = cos(phase)
            val frameEls = baseEls.map { rawEl ->
                val el = rawEl.copy(id = UUID.randomUUID().toString())
                val key = (el.label ?: el.partId ?: "").lowercase(Locale.US)
                applyPresetToElement(
                    el = el,
                    key = key,
                    preset = preset,
                    u = u,
                    phase = phase,
                    wave = wave,
                    cosWave = cosWave,
                    intensity = safeIntensity,
                    cycles = safeCycles,
                    travelX = travelX,
                    ar = safeAr,
                    union = union,
                    bodyBox = bodyBox,
                    leftEyeBox = leftEyeBox,
                    rightEyeBox = rightEyeBox,
                    mouthBox = mouthBox,
                    leftWheelBox = leftWheelBox,
                    rightWheelBox = rightWheelBox,
                    lanternCapBox = lanternCapBox,
                )
            }
            val existing = frames[f]
            frames[f] = existing.copy(elements = frameEls)
        }
        return layer.copy(frames = frames)
    }

    /**
     * Convenience helper operating directly on a [ProjectData] by layer index or name.
     */
    fun animateProjectLayer(
        project: ProjectData,
        layerIndex: Int,
        preset: SmartMotionPreset,
        startFrame: Int = 0,
        endFrame: Int = (project.frameCount - 1).coerceAtLeast(0),
        intensity: Float = 1.0f,
        cycles: Float = 1.0f,
        travelX: Float = 0f,
        sourceFrame: Int = startFrame,
    ): ProjectData {
        val layer = project.layers.getOrNull(layerIndex) ?: return project
        val updated = animateLayer(
            layer = layer,
            preset = preset,
            startFrame = startFrame,
            endFrame = endFrame,
            totalFrames = project.frameCount,
            aspectRatio = project.aspectRatio,
            intensity = intensity,
            cycles = cycles,
            travelX = travelX,
            sourceFrame = sourceFrame,
        )
        val next = project.layers.toMutableList()
        next[layerIndex] = updated
        return project.copy(layers = next)
    }

    private fun applyPresetToElement(
        el: StrokeElement,
        key: String,
        preset: SmartMotionPreset,
        u: Float,
        phase: Float,
        wave: Float,
        cosWave: Float,
        intensity: Float,
        cycles: Float,
        travelX: Float,
        ar: Float,
        union: NormalizedBounds,
        bodyBox: NormalizedBounds,
        leftEyeBox: NormalizedBounds?,
        rightEyeBox: NormalizedBounds?,
        mouthBox: NormalizedBounds?,
        leftWheelBox: NormalizedBounds?,
        rightWheelBox: NormalizedBounds?,
        lanternCapBox: NormalizedBounds,
    ): StrokeElement = when (preset) {
        SmartMotionPreset.BLINK -> applyBlink(el, key, u, intensity, leftEyeBox, rightEyeBox)
        SmartMotionPreset.BREATHE -> applyBreathe(el, key, wave, intensity, union)
        SmartMotionPreset.BLINK_AND_BREATHE -> {
            val b = applyBreathe(el, key, wave, intensity, union)
            val s = applyHairSway(b, key, wave, intensity * 0.65f, union)
            applyBlink(s, key, u, intensity, leftEyeBox, rightEyeBox)
        }
        SmartMotionPreset.TALK_CYCLE -> {
            var cur = applyBreathe(el, key, wave, intensity * 0.5f, union)
            if ("mouth" in key && mouthBox != null) {
                val open = (0.5f + 0.5f * sin(phase * 2.5f)).pow(0.8f) * intensity
                val sy = (0.65f + open * 1.15f).coerceIn(0.35f, 2.4f)
                cur = scaleXY(cur, mouthBox.centerX, mouthBox.centerY, 1.0f, sy)
            } else if (isHeadPart(key)) {
                cur = translate(cur, 0f, wave * 0.004f * intensity)
            }
            cur
        }
        SmartMotionPreset.HAIR_SWAY -> applyHairSway(el, key, wave, intensity, union)
        SmartMotionPreset.DRIVE -> {
            val dx = if (abs(travelX) > 0.001f) (u * travelX) else (sin(phase * 0.5f) * 0.14f * intensity)
            val chassisBounce = abs(sin(phase * 2f)) * -0.009f * intensity
            var cur = el
            when {
                "wheel_left" in key || "rim_left" in key -> {
                    val wc = leftWheelBox ?: AiArtistAnchorEngine.elementBounds(el) ?: union
                    cur = rotateAspectSafe(cur, wc.centerX, wc.centerY, u * cycles * 360f, ar)
                }
                "wheel_right" in key || "rim_right" in key -> {
                    val wc = rightWheelBox ?: AiArtistAnchorEngine.elementBounds(el) ?: union
                    cur = rotateAspectSafe(cur, wc.centerX, wc.centerY, u * cycles * 360f, ar)
                }
                "shadow" !in key -> {
                    cur = translate(cur, 0f, chassisBounce)
                }
            }
            translate(cur, dx, 0f)
        }
        SmartMotionPreset.WHEEL_SPIN -> {
            val rumble = sin(phase * 4f) * -0.003f * intensity
            when {
                "wheel_left" in key || "rim_left" in key -> {
                    val wc = leftWheelBox ?: AiArtistAnchorEngine.elementBounds(el) ?: union
                    rotateAspectSafe(el, wc.centerX, wc.centerY, u * cycles * 360f, ar)
                }
                "wheel_right" in key || "rim_right" in key -> {
                    val wc = rightWheelBox ?: AiArtistAnchorEngine.elementBounds(el) ?: union
                    rotateAspectSafe(el, wc.centerX, wc.centerY, u * cycles * 360f, ar)
                }
                "shadow" !in key -> translate(el, 0f, rumble)
                else -> el
            }
        }
        SmartMotionPreset.FLY_FLAP -> {
            val flapDeg = wave * 28f * intensity
            val bobY = cosWave * 0.024f * intensity
            val cur = when {
                "left_wing" in key -> rotateAspectSafe(el, bodyBox.minX, bodyBox.centerY, -flapDeg, ar)
                "right_wing" in key -> rotateAspectSafe(el, bodyBox.maxX, bodyBox.centerY, flapDeg, ar)
                else -> el
            }
            translate(cur, 0f, bobY)
        }
        SmartMotionPreset.WIND_SWAY -> {
            if ("shadow" in key || "trunk" in key) {
                el
            } else {
                val swayDeg = wave * 6.5f * intensity
                rotateAspectSafe(el, union.centerX, union.maxY, swayDeg, ar)
            }
        }
        SmartMotionPreset.LANTERN_SWING -> {
            val swingDeg = wave * 12f * intensity
            val swung = rotateAspectSafe(el, lanternCapBox.centerX, lanternCapBox.minY, swingDeg, ar)
            if ("glow" in key) {
                val glowMul = (0.78f + 0.35f * (0.5f + 0.5f * cosWave)).coerceIn(0.45f, 1.35f)
                val b = AiArtistAnchorEngine.elementBounds(swung)
                val pulsed = b?.let { scaleXY(swung, it.centerX, it.centerY, 1f + 0.08f * cosWave, 1f + 0.08f * cosWave) } ?: swung
                pulsed.copy(opacity = (pulsed.opacity * glowMul).coerceIn(0.12f, 0.85f))
            } else swung
        }
        SmartMotionPreset.ROCKET_LAUNCH -> {
            val lift = -(u * u) * 0.28f * intensity
            val jitterX = sin(phase * 6f) * 0.004f * intensity
            val cur = if ("flame" in key || "exhaust" in key) {
                val flicker = 0.82f + 0.45f * (0.5f + 0.5f * sin(phase * 5f))
                val fb = AiArtistAnchorEngine.elementBounds(el) ?: union
                scaleXY(el, fb.centerX, fb.minY, 0.92f + 0.16f * flicker, flicker)
            } else el
            translate(cur, jitterX, lift)
        }
        SmartMotionPreset.CLOUD_DRIFT -> {
            val dx = if (abs(travelX) > 0.001f) u * travelX else sin(phase) * 0.06f * intensity
            translate(el, dx, sin(phase * 0.5f) * 0.006f * intensity)
        }
        SmartMotionPreset.CRYSTAL_PULSE -> {
            val bobY = sin(phase) * 0.018f * intensity
            val pulse = 1f + sin(phase * 2f) * 0.055f * intensity
            val cur = scaleXY(el, union.centerX, union.centerY, pulse, pulse)
            val opacity = if ("glint" in key) (0.45f + 0.50f * (0.5f + 0.5f * cosWave)).coerceIn(0.2f, 1f) else cur.opacity
            translate(cur.copy(opacity = opacity), 0f, bobY)
        }
        SmartMotionPreset.BOUNCE_PHYSICS -> {
            // Smooth parabolic bounce: t = fraction within each bounce cycle (0..1)
            val t = (u * cycles) % 1f
            val arc = 4f * t * (1f - t) // 0 at ground, 1 at apex
            val jumpHeight = (union.height * 0.65f).coerceIn(0.06f, 0.26f) * intensity
            val dy = -arc * jumpHeight
            val contactProximity = (1f - arc).pow(4f)
            val sx = 1f + contactProximity * 0.18f * intensity - arc * 0.07f * intensity
            val sy = 1f - contactProximity * 0.16f * intensity + arc * 0.08f * intensity
            val squashed = if ("shadow" in key) {
                scaleXY(el, union.centerX, union.maxY, 1f - arc * 0.28f, 1f - arc * 0.2f)
            } else {
                translate(scaleXY(el, union.centerX, union.maxY, sx, sy), 0f, dy)
            }
            squashed
        }
        SmartMotionPreset.FLOAT_IDLE -> {
            val bobY = wave * 0.022f * intensity
            if ("shadow" in key) scaleXY(el, union.centerX, union.maxY, 1f - wave * 0.10f, 1f)
            else translate(el, 0f, bobY)
        }
        SmartMotionPreset.SCALE_PULSE -> {
            val s = 1f + wave * 0.075f * intensity
            scaleXY(el, union.centerX, union.maxY, s, s)
        }
        SmartMotionPreset.SHAKE_IMPACT -> {
            val decay = (1f - u * 0.65f).coerceIn(0.2f, 1f)
            val dx = sin(phase * 5f) * 0.015f * intensity * decay
            val dy = cos(phase * 4f) * 0.008f * intensity * decay
            translate(el, dx, dy)
        }
        SmartMotionPreset.SLIDE_CROSS -> {
            val eased = u * u * (3f - 2f * u) // smoothstep
            val dx = (if (abs(travelX) > 0.001f) travelX else 0.26f * intensity) * (eased - 0.5f)
            translate(el, dx, 0f)
        }
    }

    private fun applyBlink(
        el: StrokeElement,
        key: String,
        u: Float,
        intensity: Float,
        leftEyeBox: NormalizedBounds?,
        rightEyeBox: NormalizedBounds?,
    ): StrokeElement {
        // Quick natural anime blink peaking cleanly at u = 0.50
        val distFromMid = abs(u - 0.50f)
        val blinkFactor = if (distFromMid < 0.14f) {
            (1f - distFromMid / 0.14f).pow(1.4f) * intensity.coerceAtMost(1f)
        } else 0f
        if (blinkFactor <= 0.01f) return el
        val sy = (1f - blinkFactor * 0.88f).coerceAtLeast(0.10f)
        return when {
            "left_eye" in key || "left_iris" in key || "left_pupil" in key || "left_catchlight" in key -> {
                val b = leftEyeBox ?: AiArtistAnchorEngine.elementBounds(el) ?: return el
                scaleXY(el, b.centerX, b.centerY, 1f, sy)
            }
            "right_eye" in key || "right_iris" in key || "right_pupil" in key || "right_catchlight" in key -> {
                val b = rightEyeBox ?: AiArtistAnchorEngine.elementBounds(el) ?: return el
                scaleXY(el, b.centerX, b.centerY, 1f, sy)
            }
            "left_lash" in key -> {
                val b = leftEyeBox ?: return el
                translate(el, 0f, b.height * 0.42f * blinkFactor)
            }
            "right_lash" in key -> {
                val b = rightEyeBox ?: return el
                translate(el, 0f, b.height * 0.42f * blinkFactor)
            }
            else -> el
        }
    }

    private fun applyBreathe(
        el: StrokeElement,
        key: String,
        wave: Float,
        intensity: Float,
        union: NormalizedBounds,
    ): StrokeElement = when {
        "shoulder" in key || "collar" in key || "torso" in key -> {
            scaleXY(el, union.centerX, union.maxY, 1f + wave * 0.012f * intensity, 1f + wave * 0.028f * intensity)
        }
        isHeadPart(key) -> translate(el, 0f, -wave * 0.009f * intensity)
        "neck" in key -> translate(el, 0f, -wave * 0.005f * intensity)
        else -> el
    }

    private fun applyHairSway(
        el: StrokeElement,
        key: String,
        wave: Float,
        intensity: Float,
        union: NormalizedBounds,
    ): StrokeElement {
        if ("hair" in key || "scarf" in key || "cape" in key || "ribbon" in key) {
            return translate(el, wave * 0.007f * intensity, 0f)
        }
        return el
    }

    private fun isHeadPart(key: String): Boolean =
        "head" in key || "hair" in key || "eye" in key || "iris" in key || "pupil" in key ||
            "catchlight" in key || "lash" in key || "brow" in key || "ear" in key ||
            "nose" in key || "mouth" in key || "blush" in key

    private fun unionOfMatching(
        els: List<StrokeElement>,
        pred: (String) -> Boolean,
    ): NormalizedBounds? {
        val matches = els.filter { el ->
            val k = (el.label ?: el.partId ?: "").lowercase(Locale.US)
            pred(k)
        }
        return if (matches.isEmpty()) null else AiArtistSceneLayoutEngine.unionBounds(matches)
    }

    private fun translate(el: StrokeElement, dx: Float, dy: Float): StrokeElement =
        AiArtistAnchorEngine.translateElement(el, dx, dy)

    private fun scaleXY(
        el: StrokeElement,
        pivotX: Float,
        pivotY: Float,
        sx: Float,
        sy: Float,
    ): StrokeElement {
        if (abs(sx - 1f) < 0.002f && abs(sy - 1f) < 0.002f) return el
        val pts = el.points.map { p ->
            p.copy(
                x = (pivotX + (p.x - pivotX) * sx).coerceIn(0f, 1f),
                y = (pivotY + (p.y - pivotY) * sy).coerceIn(0f, 1f),
                inHandleX = p.inHandleX?.let { pivotX + (it - pivotX) * sx },
                inHandleY = p.inHandleY?.let { pivotY + (it - pivotY) * sy },
                outHandleX = p.outHandleX?.let { pivotX + (it - pivotX) * sx },
                outHandleY = p.outHandleY?.let { pivotY + (it - pivotY) * sy },
            )
        }
        return el.copy(points = pts)
    }

    /**
     * Aspect-ratio safe rotation so spinning wheels or swinging props never stretch into ovals
     * on non-square (e.g. 16:9 or 9:16) canvases!
     */
    fun rotateAspectSafe(
        el: StrokeElement,
        pivotX: Float,
        pivotY: Float,
        angleDeg: Float,
        aspectRatio: Float,
    ): StrokeElement {
        if (abs(angleDeg) < 0.05f) return el
        val baseEl = materializeForRotation(el)
        val rad = Math.toRadians(angleDeg.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        val ar = aspectRatio.coerceIn(0.55f, 2.2f)
        fun rotX(x: Float, y: Float): Float {
            val dx = (x - pivotX) * ar
            val dy = y - pivotY
            return (pivotX + (dx * c - dy * s) / ar).coerceIn(0f, 1f)
        }
        fun rotY(x: Float, y: Float): Float {
            val dx = (x - pivotX) * ar
            val dy = y - pivotY
            return (pivotY + (dx * s + dy * c)).coerceIn(0f, 1f)
        }
        val pts = baseEl.points.map { p ->
            p.copy(
                x = rotX(p.x, p.y),
                y = rotY(p.x, p.y),
                inHandleX = if (p.inHandleX != null && p.inHandleY != null) rotX(p.inHandleX, p.inHandleY) else p.inHandleX,
                inHandleY = if (p.inHandleX != null && p.inHandleY != null) rotY(p.inHandleX, p.inHandleY) else p.inHandleY,
                outHandleX = if (p.outHandleX != null && p.outHandleY != null) rotX(p.outHandleX, p.outHandleY) else p.outHandleX,
                outHandleY = if (p.outHandleX != null && p.outHandleY != null) rotY(p.outHandleX, p.outHandleY) else p.outHandleY,
            )
        }
        return baseEl.copy(points = pts)
    }

    /**
     * Converts 2-point bounding-box primitives (OVAL / RECT / ROUNDED_RECT) into smooth closed
     * polygons so rotating them around an external or internal pivot never collapses their width/height.
     */
    private fun materializeForRotation(el: StrokeElement): StrokeElement {
        val kind = el.shapeKind ?: return el
        if (el.points.size != 2) return el
        if (kind == com.example.data.model.ShapeKind.LINE || kind == com.example.data.model.ShapeKind.ARROW) return el
        val p0 = el.points[0]
        val p1 = el.points[1]
        val minX = minOf(p0.x, p1.x)
        val maxX = maxOf(p0.x, p1.x)
        val minY = minOf(p0.y, p1.y)
        val maxY = maxOf(p0.y, p1.y)
        val cx = (minX + maxX) * 0.5f
        val cy = (minY + maxY) * 0.5f
        val rx = ((maxX - minX) * 0.5f).coerceAtLeast(0.001f)
        val ry = ((maxY - minY) * 0.5f).coerceAtLeast(0.001f)
        val pressure = p0.pressure
        val poly = when (kind) {
            com.example.data.model.ShapeKind.OVAL -> {
                val segs = 24
                List(segs) { i ->
                    val a = (2.0 * Math.PI * i / segs)
                    com.example.data.model.NormalizedPoint(
                        x = (cx + cos(a).toFloat() * rx).coerceIn(0f, 1f),
                        y = (cy + sin(a).toFloat() * ry).coerceIn(0f, 1f),
                        pressure = pressure,
                    )
                }
            }
            com.example.data.model.ShapeKind.RECT -> listOf(
                com.example.data.model.NormalizedPoint(minX, minY, pressure),
                com.example.data.model.NormalizedPoint(maxX, minY, pressure),
                com.example.data.model.NormalizedPoint(maxX, maxY, pressure),
                com.example.data.model.NormalizedPoint(minX, maxY, pressure),
            )
            com.example.data.model.ShapeKind.TRIANGLE -> listOf(
                com.example.data.model.NormalizedPoint(cx, minY, pressure),
                com.example.data.model.NormalizedPoint(maxX, maxY, pressure),
                com.example.data.model.NormalizedPoint(minX, maxY, pressure),
            )
            else -> return el
        }
        return el.copy(
            shapeKind = null,
            isClosedPath = true,
            points = poly,
        )
    }
}
