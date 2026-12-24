package com.example.data.model

import org.json.JSONArray
import org.json.JSONObject

object AnimationJsonSerializer {

    fun toJson(project: ProjectData): String {
        val root = JSONObject()
        root.put("id", project.id)
        root.put("title", project.title)
        root.put("fps", project.fps)
        root.put("frameCount", project.frameCount)
        root.put("aspectRatio", project.aspectRatio.toDouble())
        root.put("backgroundColorArgb", project.backgroundColorArgb)
        root.put("showGrid", project.showGrid)
        root.put("symmetryMode", project.symmetryMode.name)
        root.put("updatedAt", project.updatedAt)
        root.put("createdAt", project.createdAt)

        // Camera keyframes
        val camArr = JSONArray()
        for (kf in project.cameraKeyframes) {
            val kObj = JSONObject()
            kObj.put("f", kf.frameIndex)
            kObj.put("cx", round4(kf.centerX))
            kObj.put("cy", round4(kf.centerY))
            kObj.put("z", round4(kf.zoom))
            kObj.put("r", round4(kf.rotationDeg))
            camArr.put(kObj)
        }
        root.put("cameraKeyframes", camArr)

        project.audioTrack?.let { audio ->
            val aObj = JSONObject()
            aObj.put("filePath", audio.filePath)
            aObj.put("displayName", audio.displayName)
            aObj.put("durationMs", audio.durationMs)
            aObj.put("volume", audio.volume.toDouble())
            aObj.put("isMuted", audio.isMuted)
            val peaksArr = JSONArray()
            for (pk in audio.waveformPeaks) peaksArr.put(round4(pk))
            aObj.put("peaks", peaksArr)
            root.put("audioTrack", aObj)
        }

        val sfxArr = JSONArray()
        for (sfx in project.sfxClips) {
            sfxArr.put(JSONObject().apply {
                put("id", sfx.id)
                put("fp", sfx.filePath)
                put("dn", sfx.displayName)
                put("f", sfx.frameIndex)
                put("v", sfx.volume.toDouble())
                put("m", sfx.isMuted)
            })
        }
        root.put("sfxClips", sfxArr)

        val onionObj = JSONObject()
        onionObj.put("enabled", project.onionSkin.enabled)
        onionObj.put("prevFrames", project.onionSkin.prevFrames)
        onionObj.put("nextFrames", project.onionSkin.nextFrames)
        onionObj.put("opacity", project.onionSkin.opacity.toDouble())
        onionObj.put("opacityFalloff", project.onionSkin.opacityFalloff.toDouble())
        onionObj.put("prevColorArgb", project.onionSkin.prevColorArgb)
        onionObj.put("nextColorArgb", project.onionSkin.nextColorArgb)
        onionObj.put("drawOnTop", project.onionSkin.drawOnTop)
        root.put("onionSkin", onionObj)

        if (project.loopInFrame != null) root.put("loopInFrame", project.loopInFrame)
        if (project.loopOutFrame != null) root.put("loopOutFrame", project.loopOutFrame)
        if (project.referenceImagePath != null) root.put("referenceImagePath", project.referenceImagePath)

        val markersArr = JSONArray()
        for (m in project.sceneMarkers) {
            markersArr.put(JSONObject().apply {
                put("f", m.frameIndex)
                put("n", m.name)
                put("c", m.colorArgb)
            })
        }
        root.put("sceneMarkers", markersArr)

        val g = project.guideConfig
        root.put("guideConfig", JSONObject().apply {
            put("mode", g.mode.name)
            put("snap", g.snapEnabled)
            put("cx", round4(g.centerX))
            put("cy", round4(g.centerY))
            put("ang", round4(g.angleDeg))
            put("rx", round4(g.radiusX))
            put("ry", round4(g.radiusY))
            put("hy", round4(g.horizonY))
            put("vp1x", round4(g.vp1X))
            put("vp2x", round4(g.vp2X))
        })

        val layersArr = JSONArray()
        for (layer in project.layers) {
            val lObj = JSONObject()
            lObj.put("id", layer.id)
            lObj.put("name", layer.name)
            lObj.put("isVisible", layer.isVisible)
            lObj.put("isLocked", layer.isLocked)
            lObj.put("opacity", layer.opacity.toDouble())
            lObj.put("blendMode", layer.blendMode.name)
            lObj.put("alphaLock", layer.alphaLock)
            if (layer.clipToLayerBelow) lObj.put("clipBelow", true)
            lObj.put("isBackgroundFill", layer.isBackgroundFill)
            if (layer.staticImagePath != null) lObj.put("staticImagePath", layer.staticImagePath)
            if (layer.backgroundGradientTopArgb != null) lObj.put("bgGradTop", layer.backgroundGradientTopArgb)
            if (layer.backgroundGradientBottomArgb != null) lObj.put("bgGradBottom", layer.backgroundGradientBottomArgb)
            if (!layer.effects.isDefault) {
                val fx = layer.effects
                lObj.put("effects", JSONObject().apply {
                    put("br", round4(fx.brightness))
                    put("ct", round4(fx.contrast))
                    put("sa", round4(fx.saturation))
                    put("hu", round4(fx.hueShiftDeg))
                    put("gr", round4(fx.glowRadius))
                    put("gc", fx.glowColorArgb)
                    put("sx", round4(fx.shadowOffsetX))
                    put("sy", round4(fx.shadowOffsetY))
                    put("sb", round4(fx.shadowBlur))
                    put("sc", fx.shadowColorArgb)
                })
            }

            val framesArr = JSONArray()
            for (frame in layer.frames) {
                val fObj = JSONObject()
                fObj.put("id", frame.id)
                fObj.put("holdCount", frame.holdCount.coerceIn(1, 8))
                if (frame.tag != FrameTag.NONE) fObj.put("tag", frame.tag.name)
                if (frame.label.isNotEmpty()) fObj.put("label", frame.label)
                if (frame.backgroundImagePath != null) fObj.put("backgroundImagePath", frame.backgroundImagePath)

                val tObj = JSONObject()
                tObj.put("ox", frame.transform.offsetX.toDouble())
                tObj.put("oy", frame.transform.offsetY.toDouble())
                tObj.put("sc", frame.transform.scale.toDouble())
                tObj.put("rot", frame.transform.rotationDeg.toDouble())
                fObj.put("transform", tObj)

                val elArr = JSONArray()
                for (el in frame.elements) {
                    elArr.put(strokeToJson(el))
                }
                fObj.put("elements", elArr)
                framesArr.put(fObj)
            }
            lObj.put("frames", framesArr)
            layersArr.put(lObj)
        }
        root.put("layers", layersArr)
        return root.toString()
    }

    fun fromJson(json: String): ProjectData {
        val root = JSONObject(json)
        val onionObj = root.optJSONObject("onionSkin")
        val onionSkin = if (onionObj != null) {
            OnionSkinConfig(
                enabled = onionObj.optBoolean("enabled", true),
                prevFrames = onionObj.optInt("prevFrames", 2),
                nextFrames = onionObj.optInt("nextFrames", 1),
                opacity = onionObj.optDouble("opacity", 0.32).toFloat(),
                opacityFalloff = onionObj.optDouble("opacityFalloff", 0.35).toFloat(),
                prevColorArgb = onionObj.optLong("prevColorArgb", 0xFF00A6FF),
                nextColorArgb = onionObj.optLong("nextColorArgb", 0xFF00C96E),
                drawOnTop = onionObj.optBoolean("drawOnTop", false),
            )
        } else OnionSkinConfig()

        val markersArr = root.optJSONArray("sceneMarkers") ?: JSONArray()
        val sceneMarkers = List(markersArr.length()) { i ->
            val mObj = markersArr.getJSONObject(i)
            SceneMarker(
                frameIndex = mObj.optInt("f", 0),
                name = mObj.optString("n", "Marker"),
                colorArgb = mObj.optLong("c", 0xFFFFD166),
            )
        }

        val guideObj = root.optJSONObject("guideConfig")
        val guideConfig = if (guideObj != null) {
            GuideConfig(
                mode = runCatching { GuideMode.valueOf(guideObj.optString("mode", GuideMode.OFF.name)) }.getOrDefault(GuideMode.OFF),
                snapEnabled = guideObj.optBoolean("snap", true),
                centerX = guideObj.optDouble("cx", 0.5).toFloat(),
                centerY = guideObj.optDouble("cy", 0.5).toFloat(),
                angleDeg = guideObj.optDouble("ang", 0.0).toFloat(),
                radiusX = guideObj.optDouble("rx", 0.28).toFloat(),
                radiusY = guideObj.optDouble("ry", 0.16).toFloat(),
                horizonY = guideObj.optDouble("hy", 0.45).toFloat(),
                vp1X = guideObj.optDouble("vp1x", 0.5).toFloat(),
                vp2X = guideObj.optDouble("vp2x", 0.88).toFloat(),
            )
        } else GuideConfig()

        val camArr = root.optJSONArray("cameraKeyframes") ?: JSONArray()
        val cameraKeyframes = List(camArr.length()) { i ->
            val kObj = camArr.getJSONObject(i)
            CameraKeyframe(
                frameIndex = kObj.optInt("f", 0),
                centerX = kObj.optDouble("cx", 0.5).toFloat(),
                centerY = kObj.optDouble("cy", 0.5).toFloat(),
                zoom = kObj.optDouble("z", 1.0).toFloat(),
                rotationDeg = kObj.optDouble("r", 0.0).toFloat(),
            )
        }

        val audioTrack = root.optJSONObject("audioTrack")?.let { aObj ->
            val peaksArr = aObj.optJSONArray("peaks") ?: JSONArray()
            val peaks = List(peaksArr.length()) { i -> peaksArr.optDouble(i, 0.0).toFloat() }
            AudioTrackData(
                filePath = aObj.optString("filePath"),
                displayName = aObj.optString("displayName", "Audio Track"),
                durationMs = aObj.optLong("durationMs", 0L),
                volume = aObj.optDouble("volume", 1.0).toFloat(),
                isMuted = aObj.optBoolean("isMuted", false),
                waveformPeaks = peaks,
            )
        }

        val sfxArr = root.optJSONArray("sfxClips") ?: JSONArray()
        val sfxClips = List(sfxArr.length()) { i ->
            val sObj = sfxArr.getJSONObject(i)
            SfxClip(
                id = sObj.optString("id"),
                filePath = sObj.optString("fp"),
                displayName = sObj.optString("dn", "SFX"),
                frameIndex = sObj.optInt("f", 0),
                volume = sObj.optDouble("v", 1.0).toFloat(),
                isMuted = sObj.optBoolean("m", false),
            )
        }

        val symStr = root.optString("symmetryMode", SymmetryMode.OFF.name)
        val symmetry = runCatching { SymmetryMode.valueOf(symStr) }.getOrDefault(SymmetryMode.OFF)

        val layers = mutableListOf<LayerData>()
        val layersArr = root.optJSONArray("layers") ?: JSONArray()
        for (i in 0 until layersArr.length()) {
            val lObj = layersArr.getJSONObject(i)
            val frames = mutableListOf<FrameData>()
            val framesArr = lObj.optJSONArray("frames") ?: JSONArray()
            for (j in 0 until framesArr.length()) {
                val fObj = framesArr.getJSONObject(j)
                val tObj = fObj.optJSONObject("transform")
                val transform = if (tObj != null) {
                    LayerTransform(
                        offsetX = tObj.optDouble("ox", 0.0).toFloat(),
                        offsetY = tObj.optDouble("oy", 0.0).toFloat(),
                        scale = tObj.optDouble("sc", 1.0).toFloat(),
                        rotationDeg = tObj.optDouble("rot", 0.0).toFloat(),
                    )
                } else LayerTransform()
                val elements = mutableListOf<StrokeElement>()
                val elArr = fObj.optJSONArray("elements") ?: JSONArray()
                for (k in 0 until elArr.length()) {
                    elements.add(strokeFromJson(elArr.getJSONObject(k)))
                }
                val tagStr = fObj.optString("tag", FrameTag.NONE.name)
                frames.add(
                    FrameData(
                        id = fObj.optString("id"),
                        elements = elements,
                        transform = transform,
                        backgroundImagePath = if (fObj.has("backgroundImagePath")) fObj.optString("backgroundImagePath") else null,
                        holdCount = fObj.optInt("holdCount", 1).coerceIn(1, 8),
                        tag = runCatching { FrameTag.valueOf(tagStr) }.getOrDefault(FrameTag.NONE),
                        label = fObj.optString("label", ""),
                    )
                )
            }
            val fxObj = lObj.optJSONObject("effects")
            val effects = if (fxObj != null) {
                LayerEffectConfig(
                    brightness = fxObj.optDouble("br", 0.0).toFloat(),
                    contrast = fxObj.optDouble("ct", 1.0).toFloat(),
                    saturation = fxObj.optDouble("sa", 1.0).toFloat(),
                    hueShiftDeg = fxObj.optDouble("hu", 0.0).toFloat(),
                    glowRadius = fxObj.optDouble("gr", 0.0).toFloat(),
                    glowColorArgb = fxObj.optLong("gc", 0xFFFF1F71),
                    shadowOffsetX = fxObj.optDouble("sx", 0.0).toFloat(),
                    shadowOffsetY = fxObj.optDouble("sy", 0.0).toFloat(),
                    shadowBlur = fxObj.optDouble("sb", 0.0).toFloat(),
                    shadowColorArgb = fxObj.optLong("sc", 0x99000000),
                )
            } else LayerEffectConfig()
            val bmStr = lObj.optString("blendMode", LayerBlendMode.NORMAL.name)
            layers.add(
                LayerData(
                    id = lObj.optString("id"),
                    name = lObj.optString("name", "Layer ${i + 1}"),
                    isVisible = lObj.optBoolean("isVisible", true),
                    isLocked = lObj.optBoolean("isLocked", false),
                    opacity = lObj.optDouble("opacity", 1.0).toFloat(),
                    blendMode = runCatching { LayerBlendMode.valueOf(bmStr) }.getOrDefault(LayerBlendMode.NORMAL),
                    alphaLock = lObj.optBoolean("alphaLock", false),
                    clipToLayerBelow = lObj.optBoolean("clipBelow", false),
                    frames = frames,
                    staticImagePath = if (lObj.has("staticImagePath")) lObj.optString("staticImagePath") else null,
                    isBackgroundFill = lObj.optBoolean("isBackgroundFill", false),
                    backgroundGradientTopArgb = if (lObj.has("bgGradTop")) lObj.optLong("bgGradTop") else null,
                    backgroundGradientBottomArgb = if (lObj.has("bgGradBottom")) lObj.optLong("bgGradBottom") else null,
                    effects = effects,
                )
            )
        }

        return ProjectData(
            id = root.optString("id"),
            title = root.optString("title", "Untitled"),
            fps = root.optInt("fps", 12),
            frameCount = root.optInt("frameCount", 8),
            aspectRatio = root.optDouble("aspectRatio", 1.0).toFloat(),
            backgroundColorArgb = root.optLong("backgroundColorArgb", 0xFFFFFFFF),
            showGrid = root.optBoolean("showGrid", true),
            layers = layers,
            onionSkin = onionSkin,
            symmetryMode = symmetry,
            audioTrack = audioTrack,
            sfxClips = sfxClips,
            cameraKeyframes = cameraKeyframes,
            loopInFrame = if (root.has("loopInFrame")) root.optInt("loopInFrame") else null,
            loopOutFrame = if (root.has("loopOutFrame")) root.optInt("loopOutFrame") else null,
            sceneMarkers = sceneMarkers,
            referenceImagePath = if (root.has("referenceImagePath")) root.optString("referenceImagePath") else null,
            guideConfig = guideConfig,
            updatedAt = root.optLong("updatedAt", System.currentTimeMillis()),
            createdAt = root.optLong("createdAt", System.currentTimeMillis()),
        )
    }

    fun symbolsToJson(symbols: List<SymbolItem>): String {
        val arr = JSONArray()
        for (sym in symbols) {
            val elArr = JSONArray()
            for (el in sym.elements) elArr.put(strokeToJson(el))
            arr.put(JSONObject().apply {
                put("id", sym.id)
                put("name", sym.name)
                put("createdAt", sym.createdAt)
                put("elements", elArr)
            })
        }
        return arr.toString()
    }

    fun symbolsFromJson(json: String): List<SymbolItem> {
        val arr = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val elArr = obj.optJSONArray("elements") ?: JSONArray()
                val els = List(elArr.length()) { k -> strokeFromJson(elArr.getJSONObject(k)) }
                add(
                    SymbolItem(
                        id = obj.optString("id"),
                        name = obj.optString("name", "Symbol"),
                        elements = els,
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    )
                )
            }
        }
    }

    private fun strokeToJson(el: StrokeElement): JSONObject {
        val eObj = JSONObject()
        eObj.put("id", el.id)
        eObj.put("c", el.colorArgb)
        eObj.put("w", el.strokeWidthNorm.toDouble())
        eObj.put("o", el.opacity.toDouble())
        eObj.put("bs", el.brushStyle.name)
        eObj.put("er", el.isEraser)
        eObj.put("tp", el.tapered)
        if (el.alphaClipped) eObj.put("ac", true)
        if (el.shapeKind != null) eObj.put("sk", el.shapeKind.name)
        eObj.put("sf", el.shapeFilled)
        if (el.textContent != null) eObj.put("tx", el.textContent)
        eObj.put("ts", el.textSizeNorm.toDouble())
        if (el.fillColorArgb != null) eObj.put("fc", el.fillColorArgb)
        if (el.fillBitmapPath != null) eObj.put("fbp", el.fillBitmapPath)
        if (el.gradientStyle != GradientStyle.NONE) eObj.put("gs", el.gradientStyle.name)
        if (el.gradientEndColorArgb != null) eObj.put("gec", el.gradientEndColorArgb)

        val ptsArr = JSONArray()
        val hasPressure = el.points.any { it.pressure != 1f }
        eObj.put("hp", hasPressure)
        for (pt in el.points) {
            ptsArr.put(round4(pt.x))
            ptsArr.put(round4(pt.y))
            if (hasPressure) ptsArr.put(round4(pt.pressure))
        }
        eObj.put("p", ptsArr)
        return eObj
    }

    private fun strokeFromJson(eObj: JSONObject): StrokeElement {
        val pts = mutableListOf<NormalizedPoint>()
        val ptsArr = eObj.optJSONArray("p") ?: JSONArray()
        val hasPressure = eObj.optBoolean("hp", false)
        var idx = 0
        val step = if (hasPressure) 3 else 2
        while (idx + 1 < ptsArr.length()) {
            pts.add(
                NormalizedPoint(
                    x = ptsArr.optDouble(idx, 0.0).toFloat(),
                    y = ptsArr.optDouble(idx + 1, 0.0).toFloat(),
                    pressure = if (hasPressure && idx + 2 < ptsArr.length()) {
                        ptsArr.optDouble(idx + 2, 1.0).toFloat()
                    } else 1f,
                )
            )
            idx += step
        }
        val shapeStr = if (eObj.has("sk")) eObj.optString("sk") else null
        val bsStr = eObj.optString("bs", BrushStyle.PEN.name)
        return StrokeElement(
            id = eObj.optString("id"),
            points = pts,
            colorArgb = eObj.optLong("c", 0xFF16161D),
            strokeWidthNorm = eObj.optDouble("w", 0.012).toFloat(),
            opacity = eObj.optDouble("o", 1.0).toFloat(),
            brushStyle = runCatching { BrushStyle.valueOf(bsStr) }.getOrDefault(BrushStyle.PEN),
            isEraser = eObj.optBoolean("er", false),
            shapeKind = shapeStr?.let { runCatching { ShapeKind.valueOf(it) }.getOrNull() },
            shapeFilled = eObj.optBoolean("sf", false),
            textContent = if (eObj.has("tx")) eObj.optString("tx") else null,
            textSizeNorm = eObj.optDouble("ts", 0.08).toFloat(),
            fillColorArgb = if (eObj.has("fc")) eObj.optLong("fc") else null,
            fillBitmapPath = if (eObj.has("fbp")) eObj.optString("fbp") else null,
            gradientStyle = runCatching {
                GradientStyle.valueOf(eObj.optString("gs", GradientStyle.NONE.name))
            }.getOrDefault(GradientStyle.NONE),
            gradientEndColorArgb = if (eObj.has("gec")) eObj.optLong("gec") else null,
            tapered = eObj.optBoolean("tp", false),
            alphaClipped = eObj.optBoolean("ac", false),
        )
    }

    private fun round4(v: Float): Double = kotlin.math.round(v * 10000.0) / 10000.0
}
