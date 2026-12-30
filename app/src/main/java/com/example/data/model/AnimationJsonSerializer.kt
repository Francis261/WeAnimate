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
            if (audio.trimStartMs > 0L) aObj.put("trimStartMs", audio.trimStartMs)
            if (audio.trimEndMs != null) aObj.put("trimEndMs", audio.trimEndMs)
            if (audio.startFrameOffset > 0) aObj.put("startFrameOffset", audio.startFrameOffset)
            if (!audio.trackerTagId.isNullOrBlank()) aObj.put("tid", audio.trackerTagId)
            val peaksArr = JSONArray()
            for (pk in audio.waveformPeaks) peaksArr.put(round4(pk))
            aObj.put("peaks", peaksArr)
            root.put("audioTrack", aObj)
        }

        project.voiceoverTrack?.let { vo ->
            val vObj = JSONObject()
            vObj.put("filePath", vo.filePath)
            vObj.put("displayName", vo.displayName)
            vObj.put("durationMs", vo.durationMs)
            vObj.put("volume", vo.volume.toDouble())
            vObj.put("isMuted", vo.isMuted)
            if (vo.trimStartMs > 0L) vObj.put("trimStartMs", vo.trimStartMs)
            if (vo.trimEndMs != null) vObj.put("trimEndMs", vo.trimEndMs)
            if (vo.startFrameOffset > 0) vObj.put("startFrameOffset", vo.startFrameOffset)
            if (!vo.trackerTagId.isNullOrBlank()) vObj.put("tid", vo.trackerTagId)
            val peaksArr = JSONArray()
            for (pk in vo.waveformPeaks) peaksArr.put(round4(pk))
            vObj.put("peaks", peaksArr)
            root.put("voiceoverTrack", vObj)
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
                if (!sfx.trackerTagId.isNullOrBlank()) put("tid", sfx.trackerTagId)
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
        if (!project.referenceImageTagId.isNullOrBlank()) root.put("referenceImageTagId", project.referenceImageTagId)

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

        if (project.screenOverlay.mode != ScreenOverlayMode.NONE) {
            root.put("screenOverlay", JSONObject().apply {
                put("mode", project.screenOverlay.mode.name)
                put("int", round4(project.screenOverlay.intensity))
            })
        }
        if (project.modelSheetPreset != ModelSheetPreset.OFF) {
            root.put("modelSheet", project.modelSheetPreset.name)
        }
        if (project.safeZoneMode != SafeZoneMode.OFF) {
            root.put("safeZone", project.safeZoneMode.name)
        }
        if (project.letterboxPreset != LetterboxPreset.OFF) {
            root.put("letterbox", project.letterboxPreset.name)
        }

        val layersArr = layersToJson(project.layers)
        root.put("layers", layersArr)

        if (project.trackerTags.isNotEmpty()) {
            val tagsArr = JSONArray()
            project.trackerTags.forEach { tag ->
                tagsArr.put(JSONObject().apply {
                    put("id", tag.id)
                    put("n", tag.name)
                    put("c", tag.badgeColorArgb)
                    if (tag.skipOnExport) put("skipExp", true)
                })
            }
            root.put("trackerTags", tagsArr)
        }
        if (project.annotations.isNotEmpty()) {
            root.put("annotations", StudioRoadmapJsonSerializer.annotationsToJson(project.annotations))
        }
        if (project.skeletons.isNotEmpty()) {
            root.put("skeletons", StudioRoadmapJsonSerializer.skeletonsToJson(project.skeletons))
        }
        if (project.animationClips.isNotEmpty()) {
            root.put("animationClips", StudioRoadmapJsonSerializer.clipsToJson(project.animationClips))
        }
        if (project.characters.isNotEmpty()) {
            root.put("characters", StudioRoadmapJsonSerializer.charactersToJson(project.characters))
        }

        val normalizedScenes = project.normalizedScenes()
        root.put("activeSceneIndex", project.activeSceneIndex.coerceIn(0, (normalizedScenes.size - 1).coerceAtLeast(0)))
        val scenesArr = JSONArray()
        for (scene in normalizedScenes) {
            scenesArr.put(sceneToJson(scene))
        }
        root.put("scenes", scenesArr)
        return root.toString()
    }

    private fun sceneToJson(scene: SceneData): JSONObject {
        return JSONObject().apply {
            put("id", scene.id)
            put("name", scene.name)
            put("fps", scene.fps)
            put("frameCount", scene.frameCount)
            put("bg", scene.backgroundColorArgb)
            if (scene.loopInFrame != null) put("loopIn", scene.loopInFrame)
            if (scene.loopOutFrame != null) put("loopOut", scene.loopOutFrame)
            if (scene.screenOverlay.mode != ScreenOverlayMode.NONE) {
                put("screenOverlay", JSONObject().apply {
                    put("mode", scene.screenOverlay.mode.name)
                    put("int", round4(scene.screenOverlay.intensity))
                })
            }
            if (scene.letterboxPreset != LetterboxPreset.OFF) put("letterbox", scene.letterboxPreset.name)
            if (scene.safeZoneMode != SafeZoneMode.OFF) put("safeZone", scene.safeZoneMode.name)
            if (scene.transitionOut != SceneTransition.CUT) put("trOut", scene.transitionOut.name)
            if (scene.transitionFrames != 4) put("trFr", scene.transitionFrames)
            if (scene.audioFadeInMs > 0L) put("afIn", scene.audioFadeInMs)
            if (scene.audioFadeOutMs > 0L) put("afOut", scene.audioFadeOutMs)
            if (scene.sfxMasterVolume != 1f) put("sfxVol", round4(scene.sfxMasterVolume))
            val camArr = JSONArray()
            for (kf in scene.cameraKeyframes) {
                camArr.put(JSONObject().apply {
                    put("f", kf.frameIndex)
                    put("cx", round4(kf.centerX))
                    put("cy", round4(kf.centerY))
                    put("z", round4(kf.zoom))
                    put("r", round4(kf.rotationDeg))
                })
            }
            put("cam", camArr)
            val mArr = JSONArray()
            for (m in scene.sceneMarkers) {
                mArr.put(JSONObject().apply {
                    put("f", m.frameIndex)
                    put("n", m.name)
                    put("c", m.colorArgb)
                })
            }
            put("markers", mArr)
            scene.audioTrack?.let { audio ->
                val peaksArr = JSONArray()
                for (pk in audio.waveformPeaks) peaksArr.put(round4(pk))
                put("audio", JSONObject().apply {
                    put("filePath", audio.filePath)
                    put("displayName", audio.displayName)
                    put("durationMs", audio.durationMs)
                    put("volume", audio.volume.toDouble())
                    put("isMuted", audio.isMuted)
                    if (audio.trimStartMs > 0L) put("trimStartMs", audio.trimStartMs)
                    if (audio.trimEndMs != null) put("trimEndMs", audio.trimEndMs)
                    if (audio.startFrameOffset > 0) put("startFrameOffset", audio.startFrameOffset)
                    if (!audio.trackerTagId.isNullOrBlank()) put("tid", audio.trackerTagId)
                    put("peaks", peaksArr)
                })
            }
            scene.voiceoverTrack?.let { vo ->
                val peaksArr = JSONArray()
                for (pk in vo.waveformPeaks) peaksArr.put(round4(pk))
                put("vo", JSONObject().apply {
                    put("filePath", vo.filePath)
                    put("displayName", vo.displayName)
                    put("durationMs", vo.durationMs)
                    put("volume", vo.volume.toDouble())
                    put("isMuted", vo.isMuted)
                    if (vo.trimStartMs > 0L) put("trimStartMs", vo.trimStartMs)
                    if (vo.trimEndMs != null) put("trimEndMs", vo.trimEndMs)
                    if (vo.startFrameOffset > 0) put("startFrameOffset", vo.startFrameOffset)
                    if (!vo.trackerTagId.isNullOrBlank()) put("tid", vo.trackerTagId)
                    put("peaks", peaksArr)
                })
            }
            val sfxArr = JSONArray()
            for (sfx in scene.sfxClips) {
                sfxArr.put(JSONObject().apply {
                    put("id", sfx.id)
                    put("fp", sfx.filePath)
                    put("dn", sfx.displayName)
                    put("f", sfx.frameIndex)
                    put("v", sfx.volume.toDouble())
                    put("m", sfx.isMuted)
                    if (!sfx.trackerTagId.isNullOrBlank()) put("tid", sfx.trackerTagId)
                })
            }
            put("sfx", sfxArr)
            put("layers", layersToJson(scene.layers))
        }
    }

    private fun layersToJson(layers: List<LayerData>): JSONArray {
        val layersArr = JSONArray()
        for (layer in layers) {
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
            if (!layer.trackerTagId.isNullOrBlank()) lObj.put("tid", layer.trackerTagId)
            if (layer.backgroundGradientTopArgb != null) lObj.put("bgGradTop", layer.backgroundGradientTopArgb)
            if (layer.backgroundGradientBottomArgb != null) lObj.put("bgGradBottom", layer.backgroundGradientBottomArgb)
            if (!layer.effects.isDefault) {
                lObj.put("effects", serializeLayerEffects(layer.effects))
            }
            if (layer.effectKeyframes.isNotEmpty()) {
                val fxKeysArr = JSONArray()
                layer.effectKeyframes.sortedBy { it.frameIndex }.forEach { kf ->
                    fxKeysArr.put(
                        JSONObject().apply {
                            put("f", kf.frameIndex)
                            put("e", kf.easing.name)
                            put("fx", serializeLayerEffects(kf.effects))
                        }
                    )
                }
                lObj.put("fxKeys", fxKeysArr)
            }
            if (layer.tagEffectRules.isNotEmpty()) {
                val tagFxArr = JSONArray()
                layer.tagEffectRules.forEach { rule ->
                    if (!rule.effects.isDefault) {
                        tagFxArr.put(
                            JSONObject().apply {
                                put("tid", rule.tagId)
                                put("f", rule.frameIndex)
                                put("fx", serializeLayerEffects(rule.effects))
                            }
                        )
                    }
                }
                if (tagFxArr.length() > 0) lObj.put("tagFx", tagFxArr)
            }
            if (layer.parallaxDepth != 1.0f) {
                lObj.put("pd", round4(layer.parallaxDepth))
            }
            if (layer.parentLayerId != null) {
                lObj.put("parentId", layer.parentLayerId)
            }
            if (layer.trimStartFrame != null) {
                lObj.put("trimStart", layer.trimStartFrame)
            }
            if (layer.trimEndFrame != null) {
                lObj.put("trimEnd", layer.trimEndFrame)
            }
            if (layer.rigConfig.enabled) {
                val r = layer.rigConfig
                lObj.put("rig", JSONObject().apply {
                    put("en", true)
                    put("px", round4(r.pivotX))
                    put("py", round4(r.pivotY))
                    put("jx", round4(r.jointX))
                    put("jy", round4(r.jointY))
                    put("sa", round4(r.swingStartDeg))
                    put("ea", round4(r.swingEndDeg))
                })
            }

            val framesArr = JSONArray()
            for (frame in layer.frames) {
                val fObj = JSONObject()
                fObj.put("id", frame.id)
                fObj.put("holdCount", frame.holdCount.coerceIn(1, 8))
                if (frame.tag != FrameTag.NONE) fObj.put("tag", frame.tag.name)
                if (frame.label.isNotEmpty()) fObj.put("label", frame.label)
                if (frame.keyframeEasing != KeyframeEasing.SMOOTH) fObj.put("kfEase", frame.keyframeEasing.name)
                if (frame.backgroundImagePath != null) fObj.put("backgroundImagePath", frame.backgroundImagePath)

                val tObj = JSONObject()
                tObj.put("ox", frame.transform.offsetX.toDouble())
                tObj.put("oy", frame.transform.offsetY.toDouble())
                tObj.put("sc", frame.transform.scale.toDouble())
                tObj.put("rot", frame.transform.rotationDeg.toDouble())
                if (frame.transform.scaleX != 1f) tObj.put("sx", frame.transform.scaleX.toDouble())
                if (frame.transform.scaleY != 1f) tObj.put("sy", frame.transform.scaleY.toDouble())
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
        return layersArr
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
                trimStartMs = aObj.optLong("trimStartMs", 0L).coerceAtLeast(0L),
                trimEndMs = if (aObj.has("trimEndMs")) aObj.optLong("trimEndMs") else null,
                startFrameOffset = aObj.optInt("startFrameOffset", 0).coerceAtLeast(0),
                trackerTagId = if (aObj.has("tid")) aObj.optString("tid").takeIf { it.isNotBlank() } else null,
            )
        }

        val voiceoverTrack = root.optJSONObject("voiceoverTrack")?.let { vObj ->
            val peaksArr = vObj.optJSONArray("peaks") ?: JSONArray()
            val peaks = List(peaksArr.length()) { i -> peaksArr.optDouble(i, 0.0).toFloat() }
            AudioTrackData(
                filePath = vObj.optString("filePath"),
                displayName = vObj.optString("displayName", "Voiceover"),
                durationMs = vObj.optLong("durationMs", 0L),
                volume = vObj.optDouble("volume", 1.0).toFloat(),
                isMuted = vObj.optBoolean("isMuted", false),
                waveformPeaks = peaks,
                trimStartMs = vObj.optLong("trimStartMs", 0L).coerceAtLeast(0L),
                trimEndMs = if (vObj.has("trimEndMs")) vObj.optLong("trimEndMs") else null,
                startFrameOffset = vObj.optInt("startFrameOffset", 0).coerceAtLeast(0),
                trackerTagId = if (vObj.has("tid")) vObj.optString("tid").takeIf { it.isNotBlank() } else null,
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
                trackerTagId = if (sObj.has("tid")) sObj.optString("tid").takeIf { it.isNotBlank() } else null,
            )
        }

        val symStr = root.optString("symmetryMode", SymmetryMode.OFF.name)
        val symmetry = runCatching { SymmetryMode.valueOf(symStr) }.getOrDefault(SymmetryMode.OFF)

        val layers = layersFromJson(root.optJSONArray("layers") ?: JSONArray())
        val scenesArr = root.optJSONArray("scenes")
        val parsedScenes = if (scenesArr != null && scenesArr.length() > 0) {
            List(scenesArr.length()) { idx -> sceneFromJson(scenesArr.getJSONObject(idx), idx) }
        } else {
            emptyList()
        }
        val activeSceneIdx = if (parsedScenes.isNotEmpty()) {
            root.optInt("activeSceneIndex", 0).coerceIn(0, parsedScenes.lastIndex)
        } else 0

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
            voiceoverTrack = voiceoverTrack,
            sfxClips = sfxClips,
            cameraKeyframes = cameraKeyframes,
            loopInFrame = if (root.has("loopInFrame")) root.optInt("loopInFrame") else null,
            loopOutFrame = if (root.has("loopOutFrame")) root.optInt("loopOutFrame") else null,
            sceneMarkers = sceneMarkers,
            referenceImagePath = if (root.has("referenceImagePath")) root.optString("referenceImagePath") else null,
            referenceImageTagId = if (root.has("referenceImageTagId")) root.optString("referenceImageTagId").takeIf { it.isNotBlank() } else null,
            guideConfig = guideConfig,
            screenOverlay = root.optJSONObject("screenOverlay")?.let { sObj ->
                ScreenOverlayConfig(
                    mode = runCatching { ScreenOverlayMode.valueOf(sObj.optString("mode", ScreenOverlayMode.NONE.name)) }.getOrDefault(ScreenOverlayMode.NONE),
                    intensity = sObj.optDouble("int", 0.45).toFloat().coerceIn(0.1f, 1f),
                )
            } ?: ScreenOverlayConfig(),
            modelSheetPreset = runCatching {
                ModelSheetPreset.valueOf(root.optString("modelSheet", ModelSheetPreset.OFF.name))
            }.getOrDefault(ModelSheetPreset.OFF),
            safeZoneMode = runCatching {
                SafeZoneMode.valueOf(root.optString("safeZone", SafeZoneMode.OFF.name))
            }.getOrDefault(SafeZoneMode.OFF),
            letterboxPreset = runCatching {
                LetterboxPreset.valueOf(root.optString("letterbox", LetterboxPreset.OFF.name))
            }.getOrDefault(LetterboxPreset.OFF),
            scenes = parsedScenes,
            activeSceneIndex = activeSceneIdx,
            transitionOut = parsedScenes.getOrNull(activeSceneIdx)?.transitionOut ?: SceneTransition.CUT,
            transitionFrames = parsedScenes.getOrNull(activeSceneIdx)?.transitionFrames ?: 4,
            audioFadeInMs = parsedScenes.getOrNull(activeSceneIdx)?.audioFadeInMs ?: 0L,
            audioFadeOutMs = parsedScenes.getOrNull(activeSceneIdx)?.audioFadeOutMs ?: 0L,
            sfxMasterVolume = parsedScenes.getOrNull(activeSceneIdx)?.sfxMasterVolume ?: 1f,
            trackerTags = root.optJSONArray("trackerTags")?.let { arr ->
                buildList {
                    for (ti in 0 until arr.length()) {
                        val tObj = arr.optJSONObject(ti) ?: continue
                        val id = tObj.optString("id").trim()
                        val name = tObj.optString("n").trim()
                        if (id.isNotEmpty() && name.isNotEmpty()) {
                            add(
                                BrushTrackerTag(
                                    id = id,
                                    name = name,
                                    badgeColorArgb = tObj.optLong("c", 0xFF00E5A3L),
                                    skipOnExport = tObj.optBoolean("skipExp", false),
                                )
                            )
                        }
                    }
                }
            } ?: emptyList(),
            annotations = StudioRoadmapJsonSerializer.annotationsFromJson(root.optJSONArray("annotations")),
            skeletons = StudioRoadmapJsonSerializer.skeletonsFromJson(root.optJSONArray("skeletons")),
            animationClips = StudioRoadmapJsonSerializer.clipsFromJson(root.optJSONArray("animationClips")),
            characters = StudioRoadmapJsonSerializer.charactersFromJson(root.optJSONArray("characters")),
            updatedAt = root.optLong("updatedAt", System.currentTimeMillis()),
            createdAt = root.optLong("createdAt", System.currentTimeMillis()),
        )
    }

    private fun sceneFromJson(sObj: JSONObject, index: Int): SceneData {
        val camArr = sObj.optJSONArray("cam") ?: JSONArray()
        val camKfs = List(camArr.length()) { i ->
            val k = camArr.getJSONObject(i)
            CameraKeyframe(
                frameIndex = k.optInt("f", 0),
                centerX = k.optDouble("cx", 0.5).toFloat(),
                centerY = k.optDouble("cy", 0.5).toFloat(),
                zoom = k.optDouble("z", 1.0).toFloat(),
                rotationDeg = k.optDouble("r", 0.0).toFloat(),
            )
        }
        val mArr = sObj.optJSONArray("markers") ?: JSONArray()
        val markers = List(mArr.length()) { i ->
            val m = mArr.getJSONObject(i)
            SceneMarker(
                frameIndex = m.optInt("f", 0),
                name = m.optString("n", "Marker"),
                colorArgb = m.optLong("c", 0xFFFFD166),
            )
        }
        val audio = sObj.optJSONObject("audio")?.let { a ->
            val peaksArr = a.optJSONArray("peaks") ?: JSONArray()
            AudioTrackData(
                filePath = a.optString("filePath"),
                displayName = a.optString("displayName", "Audio Track"),
                durationMs = a.optLong("durationMs", 0L),
                volume = a.optDouble("volume", 1.0).toFloat(),
                isMuted = a.optBoolean("isMuted", false),
                waveformPeaks = List(peaksArr.length()) { i -> peaksArr.optDouble(i, 0.0).toFloat() },
                trimStartMs = a.optLong("trimStartMs", 0L).coerceAtLeast(0L),
                trimEndMs = if (a.has("trimEndMs")) a.optLong("trimEndMs") else null,
                startFrameOffset = a.optInt("startFrameOffset", 0).coerceAtLeast(0),
                trackerTagId = if (a.has("tid")) a.optString("tid").takeIf { it.isNotBlank() } else null,
            )
        }
        val voTrack = sObj.optJSONObject("vo")?.let { v ->
            val peaksArr = v.optJSONArray("peaks") ?: JSONArray()
            AudioTrackData(
                filePath = v.optString("filePath"),
                displayName = v.optString("displayName", "Voiceover"),
                durationMs = v.optLong("durationMs", 0L),
                volume = v.optDouble("volume", 1.0).toFloat(),
                isMuted = v.optBoolean("isMuted", false),
                waveformPeaks = List(peaksArr.length()) { i -> peaksArr.optDouble(i, 0.0).toFloat() },
                trimStartMs = v.optLong("trimStartMs", 0L).coerceAtLeast(0L),
                trimEndMs = if (v.has("trimEndMs")) v.optLong("trimEndMs") else null,
                startFrameOffset = v.optInt("startFrameOffset", 0).coerceAtLeast(0),
                trackerTagId = if (v.has("tid")) v.optString("tid").takeIf { it.isNotBlank() } else null,
            )
        }
        val sfxArr = sObj.optJSONArray("sfx") ?: JSONArray()
        val sfx = List(sfxArr.length()) { i ->
            val s = sfxArr.getJSONObject(i)
            SfxClip(
                id = s.optString("id"),
                filePath = s.optString("fp"),
                displayName = s.optString("dn", "SFX"),
                frameIndex = s.optInt("f", 0),
                volume = s.optDouble("v", 1.0).toFloat(),
                isMuted = s.optBoolean("m", false),
                trackerTagId = if (s.has("tid")) s.optString("tid").takeIf { it.isNotBlank() } else null,
            )
        }
        return SceneData(
            id = sObj.optString("id"),
            name = sObj.optString("name", "Scene ${index + 1}"),
            fps = sObj.optInt("fps", 12),
            frameCount = sObj.optInt("frameCount", 8),
            backgroundColorArgb = sObj.optLong("bg", 0xFFFFFFFF),
            layers = layersFromJson(sObj.optJSONArray("layers") ?: JSONArray()),
            cameraKeyframes = camKfs,
            sceneMarkers = markers,
            audioTrack = audio,
            voiceoverTrack = voTrack,
            sfxClips = sfx,
            loopInFrame = if (sObj.has("loopIn")) sObj.optInt("loopIn") else null,
            loopOutFrame = if (sObj.has("loopOut")) sObj.optInt("loopOut") else null,
            screenOverlay = sObj.optJSONObject("screenOverlay")?.let { ov ->
                ScreenOverlayConfig(
                    mode = runCatching { ScreenOverlayMode.valueOf(ov.optString("mode", ScreenOverlayMode.NONE.name)) }.getOrDefault(ScreenOverlayMode.NONE),
                    intensity = ov.optDouble("int", 0.45).toFloat().coerceIn(0.1f, 1f),
                )
            } ?: ScreenOverlayConfig(),
            letterboxPreset = runCatching { LetterboxPreset.valueOf(sObj.optString("letterbox", LetterboxPreset.OFF.name)) }.getOrDefault(LetterboxPreset.OFF),
            safeZoneMode = runCatching { SafeZoneMode.valueOf(sObj.optString("safeZone", SafeZoneMode.OFF.name)) }.getOrDefault(SafeZoneMode.OFF),
            transitionOut = runCatching { SceneTransition.valueOf(sObj.optString("trOut", SceneTransition.CUT.name)) }.getOrDefault(SceneTransition.CUT),
            transitionFrames = sObj.optInt("trFr", 4).coerceIn(2, 12),
            audioFadeInMs = sObj.optLong("afIn", 0L).coerceIn(0L, 4000L),
            audioFadeOutMs = sObj.optLong("afOut", 0L).coerceIn(0L, 4000L),
            sfxMasterVolume = sObj.optDouble("sfxVol", 1.0).toFloat().coerceIn(0f, 1.5f),
        )
    }

    private fun layersFromJson(layersArr: JSONArray): List<LayerData> {
        val layers = mutableListOf<LayerData>()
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
                        scaleX = tObj.optDouble("sx", 1.0).toFloat(),
                        scaleY = tObj.optDouble("sy", 1.0).toFloat(),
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
                        keyframeEasing = runCatching {
                            KeyframeEasing.valueOf(fObj.optString("kfEase", KeyframeEasing.SMOOTH.name))
                        }.getOrDefault(KeyframeEasing.SMOOTH),
                    )
                )
            }
            val fxObj = lObj.optJSONObject("effects")
            val effects = if (fxObj != null) parseLayerEffects(fxObj) else LayerEffectConfig()
            val fxKeysArr = lObj.optJSONArray("fxKeys")
            val effectKeyframes = buildList {
                if (fxKeysArr != null) {
                    for (ki in 0 until fxKeysArr.length()) {
                        val kObj = fxKeysArr.optJSONObject(ki) ?: continue
                        val kFxObj = kObj.optJSONObject("fx") ?: continue
                        val easing = runCatching {
                            KeyframeEasing.valueOf(kObj.optString("e", KeyframeEasing.SMOOTH.name))
                        }.getOrDefault(KeyframeEasing.SMOOTH)
                        add(
                            LayerEffectKeyframe(
                                frameIndex = kObj.optInt("f", 0).coerceAtLeast(0),
                                effects = parseLayerEffects(kFxObj),
                                easing = easing,
                            )
                        )
                    }
                }
            }.sortedBy { it.frameIndex }
            val tagFxArr = lObj.optJSONArray("tagFx")
            val tagEffectRules = buildList {
                if (tagFxArr != null) {
                    for (ti in 0 until tagFxArr.length()) {
                        val tObj = tagFxArr.optJSONObject(ti) ?: continue
                        val tid = tObj.optString("tid").trim()
                        val fxJson = tObj.optJSONObject("fx") ?: continue
                        if (tid.isNotEmpty()) {
                            add(
                                TagEffectRule(
                                    tagId = tid,
                                    frameIndex = tObj.optInt("f", 0).coerceAtLeast(0),
                                    effects = parseLayerEffects(fxJson),
                                )
                            )
                        }
                    }
                }
            }
            val rigObj = lObj.optJSONObject("rig")
            val rigConfig = if (rigObj != null) {
                LayerRigConfig(
                    enabled = rigObj.optBoolean("en", false),
                    pivotX = rigObj.optDouble("px", 0.5).toFloat(),
                    pivotY = rigObj.optDouble("py", 0.65).toFloat(),
                    jointX = rigObj.optDouble("jx", 0.5).toFloat(),
                    jointY = rigObj.optDouble("jy", 0.35).toFloat(),
                    swingStartDeg = rigObj.optDouble("sa", -22.0).toFloat(),
                    swingEndDeg = rigObj.optDouble("ea", 22.0).toFloat(),
                )
            } else LayerRigConfig()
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
                    effectKeyframes = effectKeyframes,
                    tagEffectRules = tagEffectRules,
                    parallaxDepth = lObj.optDouble("pd", 1.0).toFloat().coerceIn(0.2f, 2.0f),
                    rigConfig = rigConfig,
                    parentLayerId = if (lObj.has("parentId")) lObj.optString("parentId").ifBlank { null } else null,
                    trimStartFrame = if (lObj.has("trimStart")) lObj.optInt("trimStart") else null,
                    trimEndFrame = if (lObj.has("trimEnd")) lObj.optInt("trimEnd") else null,
                    trackerTagId = if (lObj.has("tid")) lObj.optString("tid").takeIf { it.isNotBlank() } else null,
                )
            )
        }
        return layers
    }

    fun serializeLayerEffects(fx: LayerEffectConfig): JSONObject = JSONObject().apply {
        put("br", round4(fx.brightness))
        put("ct", round4(fx.contrast))
        if (fx.clarity != 0f) put("cl", round4(fx.clarity))
        put("sa", round4(fx.saturation))
        if (fx.shadows != 0f) put("sh", round4(fx.shadows))
        if (fx.highlights != 0f) put("hi", round4(fx.highlights))
        if (fx.temperature != 0f) put("tp", round4(fx.temperature))
        put("hu", round4(fx.hueShiftDeg))
        if (fx.enhancePreset != EnhancePreset.NONE) {
            put("ep", fx.enhancePreset.name)
            put("es", round4(fx.enhanceStrength))
        }
        put("gr", round4(fx.glowRadius))
        put("gc", fx.glowColorArgb)
        put("sx", round4(fx.shadowOffsetX))
        put("sy", round4(fx.shadowOffsetY))
        put("sb", round4(fx.shadowBlur))
        put("sc", fx.shadowColorArgb)
        if (fx.hasPerspective) {
            put("ptx", round4(fx.perspectiveTiltX))
            put("pty", round4(fx.perspectiveTiltY))
            put("skx", round4(fx.skewXDeg))
            put("sky", round4(fx.skewYDeg))
        }
        if (fx.hasDispersion) {
            put("da", round4(fx.dispersionAmount))
            put("ds", round4(fx.dispersionSpread))
            put("dang", round4(fx.dispersionAngleDeg))
            put("dsz", round4(fx.dispersionSize))
            put("dst", fx.dispersionStyle.name)
        }
        if (fx.reflectionMode != ReflectionMode.OFF) {
            put("rm", fx.reflectionMode.name)
            put("ro", round4(fx.reflectionOpacity))
            put("rf", round4(fx.reflectionFade))
            put("rg", round4(fx.reflectionGap))
            put("rb", round4(fx.reflectionBlur))
            put("rr", round4(fx.reflectionRipple))
        }
        if (fx.vignette > 0.01f) put("vig", round4(fx.vignette))
        if (fx.chromaticShift > 0.01f) put("chr", round4(fx.chromaticShift))
        if (fx.pixelate > 0.01f) put("pix", round4(fx.pixelate))
    }

    fun parseLayerEffects(fxObj: JSONObject): LayerEffectConfig = LayerEffectConfig(
        brightness = fxObj.optDouble("br", 0.0).toFloat(),
        contrast = fxObj.optDouble("ct", 1.0).toFloat(),
        clarity = fxObj.optDouble("cl", 0.0).toFloat(),
        saturation = fxObj.optDouble("sa", 1.0).toFloat(),
        shadows = fxObj.optDouble("sh", 0.0).toFloat(),
        highlights = fxObj.optDouble("hi", 0.0).toFloat(),
        temperature = fxObj.optDouble("tp", 0.0).toFloat(),
        hueShiftDeg = fxObj.optDouble("hu", 0.0).toFloat(),
        enhancePreset = runCatching {
            EnhancePreset.valueOf(fxObj.optString("ep", EnhancePreset.NONE.name))
        }.getOrDefault(EnhancePreset.NONE),
        enhanceStrength = fxObj.optDouble("es", 1.0).toFloat(),
        glowRadius = fxObj.optDouble("gr", 0.0).toFloat(),
        glowColorArgb = fxObj.optLong("gc", 0xFFFF1F71),
        shadowOffsetX = fxObj.optDouble("sx", 0.0).toFloat(),
        shadowOffsetY = fxObj.optDouble("sy", 0.0).toFloat(),
        shadowBlur = fxObj.optDouble("sb", 0.0).toFloat(),
        shadowColorArgb = fxObj.optLong("sc", 0x99000000),
        perspectiveTiltX = fxObj.optDouble("ptx", 0.0).toFloat(),
        perspectiveTiltY = fxObj.optDouble("pty", 0.0).toFloat(),
        skewXDeg = fxObj.optDouble("skx", 0.0).toFloat(),
        skewYDeg = fxObj.optDouble("sky", 0.0).toFloat(),
        dispersionAmount = fxObj.optDouble("da", 0.0).toFloat(),
        dispersionSpread = fxObj.optDouble("ds", 0.55).toFloat(),
        dispersionAngleDeg = fxObj.optDouble("dang", 0.0).toFloat(),
        dispersionSize = fxObj.optDouble("dsz", 1.0).toFloat(),
        dispersionStyle = runCatching {
            DispersionStyle.valueOf(fxObj.optString("dst", DispersionStyle.SHARDS.name))
        }.getOrDefault(DispersionStyle.SHARDS),
        reflectionMode = runCatching {
            ReflectionMode.valueOf(fxObj.optString("rm", ReflectionMode.OFF.name))
        }.getOrDefault(ReflectionMode.OFF),
        reflectionOpacity = fxObj.optDouble("ro", 0.45).toFloat(),
        reflectionFade = fxObj.optDouble("rf", 0.72).toFloat(),
        reflectionGap = fxObj.optDouble("rg", 0.02).toFloat(),
        reflectionBlur = fxObj.optDouble("rb", 3.0).toFloat(),
        reflectionRipple = fxObj.optDouble("rr", 0.0).toFloat(),
        vignette = fxObj.optDouble("vig", 0.0).toFloat(),
        chromaticShift = fxObj.optDouble("chr", 0.0).toFloat(),
        pixelate = fxObj.optDouble("pix", 0.0).toFloat(),
    )

    fun symbolsToJson(symbols: List<SymbolItem>): String {
        val arr = JSONArray()
        for (sym in symbols) {
            val elArr = JSONArray()
            for (el in sym.elements) elArr.put(strokeToJson(el))
            arr.put(JSONObject().apply {
                put("id", sym.id)
                put("name", sym.name)
                put("createdAt", sym.createdAt)
                if (sym.folder.isNotBlank()) put("folder", sym.folder)
                if (sym.tags.isNotBlank()) put("tags", sym.tags)
                if (sym.isPinned) put("pin", true)
                if (!sym.imagePath.isNullOrBlank()) put("imagePath", sym.imagePath)
                put("elements", elArr)
                if (sym.frames.isNotEmpty()) {
                    val fArr = JSONArray()
                    for (f in sym.frames) {
                        val fEls = JSONArray()
                        for (el in f.elements) fEls.put(strokeToJson(el))
                        fArr.put(JSONObject().apply {
                            put("id", f.id)
                            put("holdCount", f.holdCount)
                            if (f.label.isNotBlank()) put("label", f.label)
                            if (!f.backgroundImagePath.isNullOrBlank()) put("backgroundImagePath", f.backgroundImagePath)
                            put("elements", fEls)
                        })
                    }
                    put("frames", fArr)
                    put("fps", sym.fps)
                }
                put("transparentBg", sym.isTransparentBg)
                sym.backgroundColorArgb?.let { put("bgArgb", it) }
                sym.defaultTrackerTagId?.takeIf { it.isNotBlank() }?.let { put("tid", it) }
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
                val framesArr = obj.optJSONArray("frames")
                val parsedFrames = if (framesArr != null) {
                    buildList {
                        for (j in 0 until framesArr.length()) {
                            val fObj = framesArr.optJSONObject(j) ?: continue
                            val fElArr = fObj.optJSONArray("elements") ?: JSONArray()
                            val fEls = List(fElArr.length()) { k -> strokeFromJson(fElArr.getJSONObject(k)) }
                            add(
                                FrameData(
                                    id = fObj.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                                    elements = fEls,
                                    backgroundImagePath = fObj.optString("backgroundImagePath", "").takeIf { it.isNotBlank() },
                                    holdCount = fObj.optInt("holdCount", 1).coerceIn(1, 8),
                                    label = fObj.optString("label", ""),
                                )
                            )
                        }
                    }
                } else emptyList()
                add(
                    SymbolItem(
                        id = obj.optString("id"),
                        name = obj.optString("name", "Symbol"),
                        elements = els,
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        folder = obj.optString("folder", ""),
                        tags = obj.optString("tags", ""),
                        isPinned = obj.optBoolean("pin", false),
                        imagePath = obj.optString("imagePath", "").takeIf { it.isNotBlank() },
                        frames = parsedFrames,
                        fps = obj.optInt("fps", 12).coerceIn(1, 60),
                        isTransparentBg = obj.optBoolean("transparentBg", true),
                        backgroundColorArgb = if (obj.has("bgArgb")) obj.optLong("bgArgb") else null,
                        defaultTrackerTagId = obj.optString("tid", "").takeIf { it.isNotBlank() },
                    )
                )
            }
        }
    }

    fun brushPresetsToJson(presets: List<CustomBrushPreset>): String {
        val arr = JSONArray()
        for (p in presets) {
            val t = p.tuning.clamped()
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("baseStyle", p.baseStyle.name)
                put("createdAt", p.createdAt)
                put("spacing", round4(t.spacing))
                put("jitter", round4(t.jitter))
                put("taper", round4(t.taper))
                put("pressure", round4(t.pressureResponse))
                put("flow", round4(t.flow))
            })
        }
        return arr.toString()
    }

    fun brushPresetsFromJson(json: String): List<CustomBrushPreset> {
        val arr = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val style = runCatching {
                    BrushStyle.valueOf(obj.optString("baseStyle", BrushStyle.PEN.name))
                }.getOrDefault(BrushStyle.PEN)
                val tuning = BrushTuning(
                    spacing = obj.optDouble("spacing", 1.0).toFloat(),
                    jitter = obj.optDouble("jitter", 0.0).toFloat(),
                    taper = obj.optDouble("taper", 0.35).toFloat(),
                    pressureResponse = obj.optDouble("pressure", 1.0).toFloat(),
                    flow = obj.optDouble("flow", 1.0).toFloat(),
                ).clamped()
                add(
                    CustomBrushPreset(
                        id = obj.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                        name = obj.optString("name", style.label).take(28),
                        baseStyle = style,
                        tuning = tuning,
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    )
                )
            }
        }
    }

    fun strokeToJsonPublic(el: StrokeElement): JSONObject = strokeToJson(el)
    fun strokeFromJsonPublic(obj: JSONObject): StrokeElement = strokeFromJson(obj)

    fun paletteSetsToJson(sets: List<PaletteSet>): String {
        val arr = JSONArray()
        for (set in sets) {
            if (set.isBuiltIn) continue
            val cols = JSONArray()
            for (c in set.colors) cols.put(c)
            arr.put(JSONObject().apply {
                put("id", set.id)
                put("name", set.name)
                put("colors", cols)
            })
        }
        return arr.toString()
    }

    fun paletteSetsFromJson(json: String): List<PaletteSet> {
        val arr = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val colsArr = obj.optJSONArray("colors") ?: JSONArray()
                val cols = List(colsArr.length()) { idx -> colsArr.optLong(idx, 0xFFFFFFFF) }
                if (cols.isNotEmpty()) {
                    add(
                        PaletteSet(
                            id = obj.optString("id"),
                            name = obj.optString("name", "Palette"),
                            colors = cols,
                            isBuiltIn = false,
                        )
                    )
                }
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
        if (el.textFont != TextFontFamily.SANS) eObj.put("tf", el.textFont.name)
        if (el.textStyle != TextStylePreset.BOLD) eObj.put("tst", el.textStyle.name)
        if (el.textEffect != TextEffectKind.NONE) eObj.put("te", el.textEffect.name)
        if (el.textEffectColorArgb != null) eObj.put("tec", el.textEffectColorArgb)
        if (el.textAnimation != TextAnimationKind.NONE) eObj.put("ta", el.textAnimation.name)
        if (el.textLetterSpacing != 0f) eObj.put("tls", el.textLetterSpacing.toDouble())
        if (el.textRotationDeg != 0f) eObj.put("tr", el.textRotationDeg.toDouble())
        if (el.fillColorArgb != null) eObj.put("fc", el.fillColorArgb)
        if (el.fillBitmapPath != null) eObj.put("fbp", el.fillBitmapPath)
        if (el.gradientStyle != GradientStyle.NONE) eObj.put("gs", el.gradientStyle.name)
        if (el.gradientEndColorArgb != null) eObj.put("gec", el.gradientEndColorArgb)
        if (el.gradientStops.isNotEmpty()) {
            eObj.put("gst", JSONArray().apply {
                el.gradientStops.forEach { stop ->
                    put(JSONObject().apply {
                        put("o", round4(stop.offset))
                        put("c", stop.colorArgb)
                    })
                }
            })
        }
        if (el.groupId != null) eObj.put("gid", el.groupId)
        if (el.isLocked) eObj.put("lk", true)
        if (el.isHidden) eObj.put("hdn", true)
        if (!el.label.isNullOrBlank()) eObj.put("lbl", el.label)
        if (!el.trackerTagId.isNullOrBlank()) eObj.put("tid", el.trackerTagId)
        if (!el.characterId.isNullOrBlank()) eObj.put("chid", el.characterId)
        if (!el.partId.isNullOrBlank()) eObj.put("ptid", el.partId)
        if (!el.correspondenceGroupId.isNullOrBlank()) eObj.put("cgid", el.correspondenceGroupId)
        if (!el.parentAttachmentId.isNullOrBlank()) eObj.put("paid", el.parentAttachmentId)
        if (!el.poseRole.isNullOrBlank()) eObj.put("prl", el.poseRole)
        if (el.isClosedPath) eObj.put("cls", true)
        if (!el.creationSource.isNullOrBlank()) eObj.put("cs", el.creationSource)
        if (el.createdAtMs > 0L) eObj.put("cat", el.createdAtMs)
        if (el.brushStyle == BrushStyle.BLUR_BRUSH || kotlin.math.abs(el.blurStrength - 0.65f) > 0.01f) {
            eObj.put("blr", round4(el.blurStrength.coerceIn(0.1f, 1f)))
        }
        el.brushTuning?.let { bt ->
            if (!bt.isDefault) {
                val t = bt.clamped()
                eObj.put("bt", JSONObject().apply {
                    put("sp", round4(t.spacing))
                    put("jt", round4(t.jitter))
                    put("tp", round4(t.taper))
                    put("pr", round4(t.pressureResponse))
                    put("fl", round4(t.flow))
                })
            }
        }

        val ptsArr = JSONArray()
        val hasPressure = el.points.any { it.pressure != 1f }
        eObj.put("hp", hasPressure)
        for (pt in el.points) {
            ptsArr.put(round4(pt.x))
            ptsArr.put(round4(pt.y))
            if (hasPressure) ptsArr.put(round4(pt.pressure))
        }
        eObj.put("p", ptsArr)
        if (el.points.any { it.pointId.isNotBlank() }) {
            val pids = JSONArray()
            el.points.forEach { pids.put(it.pointId) }
            eObj.put("pids", pids)
        }
        if (el.points.any { it.hasCubicHandles }) {
            val bih = JSONArray()
            for (pt in el.points) {
                if (pt.hasCubicHandles) {
                    bih.put(JSONArray().apply {
                        put(if (pt.inHandleX != null && pt.inHandleX.isFinite()) round4(pt.inHandleX) else JSONObject.NULL)
                        put(if (pt.inHandleY != null && pt.inHandleY.isFinite()) round4(pt.inHandleY) else JSONObject.NULL)
                        put(if (pt.outHandleX != null && pt.outHandleX.isFinite()) round4(pt.outHandleX) else JSONObject.NULL)
                        put(if (pt.outHandleY != null && pt.outHandleY.isFinite()) round4(pt.outHandleY) else JSONObject.NULL)
                    })
                } else {
                    bih.put(JSONObject.NULL)
                }
            }
            eObj.put("bih", bih)
        }
        return eObj
    }

    private fun strokeFromJson(eObj: JSONObject): StrokeElement {
        val pts = mutableListOf<NormalizedPoint>()
        val ptsArr = eObj.optJSONArray("p") ?: JSONArray()
        val pidsArr = eObj.optJSONArray("pids")
        val bihArr = eObj.optJSONArray("bih")
        val hasPressure = eObj.optBoolean("hp", false)
        var idx = 0
        var ptOrdinal = 0
        val step = if (hasPressure) 3 else 2
        while (idx + 1 < ptsArr.length()) {
            val hArr = if (bihArr != null && ptOrdinal < bihArr.length() && !bihArr.isNull(ptOrdinal)) {
                bihArr.optJSONArray(ptOrdinal)
            } else null
            pts.add(
                NormalizedPoint(
                    x = ptsArr.optDouble(idx, 0.0).toFloat(),
                    y = ptsArr.optDouble(idx + 1, 0.0).toFloat(),
                    pressure = if (hasPressure && idx + 2 < ptsArr.length()) {
                        ptsArr.optDouble(idx + 2, 1.0).toFloat()
                    } else 1f,
                    pointId = pidsArr?.optString(ptOrdinal, "").orEmpty(),
                    inHandleX = if (hArr != null && hArr.length() >= 4 && !hArr.isNull(0)) hArr.optDouble(0).toFloat() else null,
                    inHandleY = if (hArr != null && hArr.length() >= 4 && !hArr.isNull(1)) hArr.optDouble(1).toFloat() else null,
                    outHandleX = if (hArr != null && hArr.length() >= 4 && !hArr.isNull(2)) hArr.optDouble(2).toFloat() else null,
                    outHandleY = if (hArr != null && hArr.length() >= 4 && !hArr.isNull(3)) hArr.optDouble(3).toFloat() else null,
                )
            )
            idx += step
            ptOrdinal++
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
            textFont = runCatching {
                TextFontFamily.valueOf(eObj.optString("tf", TextFontFamily.SANS.name))
            }.getOrDefault(TextFontFamily.SANS),
            textStyle = runCatching {
                TextStylePreset.valueOf(eObj.optString("tst", TextStylePreset.BOLD.name))
            }.getOrDefault(TextStylePreset.BOLD),
            textEffect = runCatching {
                TextEffectKind.valueOf(eObj.optString("te", TextEffectKind.NONE.name))
            }.getOrDefault(TextEffectKind.NONE),
            textEffectColorArgb = if (eObj.has("tec")) eObj.optLong("tec") else null,
            textAnimation = runCatching {
                TextAnimationKind.valueOf(eObj.optString("ta", TextAnimationKind.NONE.name))
            }.getOrDefault(TextAnimationKind.NONE),
            textLetterSpacing = eObj.optDouble("tls", 0.0).toFloat(),
            textRotationDeg = eObj.optDouble("tr", 0.0).toFloat(),
            fillColorArgb = if (eObj.has("fc")) eObj.optLong("fc") else null,
            fillBitmapPath = if (eObj.has("fbp")) eObj.optString("fbp") else null,
            gradientStyle = runCatching {
                GradientStyle.valueOf(eObj.optString("gs", GradientStyle.NONE.name))
            }.getOrDefault(GradientStyle.NONE),
            gradientEndColorArgb = if (eObj.has("gec")) eObj.optLong("gec") else null,
            gradientStops = eObj.optJSONArray("gst")?.let { arr ->
                buildList {
                    for (si in 0 until arr.length()) {
                        val so = arr.optJSONObject(si) ?: continue
                        add(
                            GradientStop(
                                offset = so.optDouble("o", 0.0).toFloat().coerceIn(0f, 1f),
                                colorArgb = so.optLong("c"),
                            )
                        )
                    }
                }
            }.orEmpty(),
            tapered = eObj.optBoolean("tp", false),
            alphaClipped = eObj.optBoolean("ac", false),
            brushTuning = eObj.optJSONObject("bt")?.let { bt ->
                BrushTuning(
                    spacing = bt.optDouble("sp", 1.0).toFloat(),
                    jitter = bt.optDouble("jt", 0.0).toFloat(),
                    taper = bt.optDouble("tp", 0.35).toFloat(),
                    pressureResponse = bt.optDouble("pr", 1.0).toFloat(),
                    flow = bt.optDouble("fl", 1.0).toFloat(),
                ).clamped()
            },
            blurStrength = eObj.optDouble("blr", 0.65).toFloat().coerceIn(0.1f, 1f),
            groupId = if (eObj.has("gid")) eObj.optString("gid").takeIf { it.isNotBlank() } else null,
            isLocked = eObj.optBoolean("lk", false),
            isHidden = eObj.optBoolean("hdn", false),
            label = if (eObj.has("lbl")) eObj.optString("lbl").takeIf { it.isNotBlank() } else null,
            trackerTagId = if (eObj.has("tid")) eObj.optString("tid").takeIf { it.isNotBlank() } else null,
            characterId = if (eObj.has("chid")) eObj.optString("chid").takeIf { it.isNotBlank() } else null,
            partId = if (eObj.has("ptid")) eObj.optString("ptid").takeIf { it.isNotBlank() } else null,
            correspondenceGroupId = if (eObj.has("cgid")) eObj.optString("cgid").takeIf { it.isNotBlank() } else null,
            parentAttachmentId = if (eObj.has("paid")) eObj.optString("paid").takeIf { it.isNotBlank() } else null,
            poseRole = if (eObj.has("prl")) eObj.optString("prl").takeIf { it.isNotBlank() } else null,
            isClosedPath = eObj.optBoolean("cls", false),
            creationSource = if (eObj.has("cs")) eObj.optString("cs").takeIf { it.isNotBlank() } else null,
            createdAtMs = eObj.optLong("cat", 0L),
        )
    }

    private fun round4(v: Float): Double = kotlin.math.round(v * 10000.0) / 10000.0
}
