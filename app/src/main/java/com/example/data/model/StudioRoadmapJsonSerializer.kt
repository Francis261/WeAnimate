package com.example.data.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * Backward-compatible JSON serialization helpers for M2/M4/M5/M6 roadmap models
 * (`CanvasAnnotation`, `SkeletonData`, `AnimationClip`). Kept separate so
 * `AnimationJsonSerializer.kt` remains concise and readable.
 */
object StudioRoadmapJsonSerializer {

    private fun r4(v: Float): Double =
        if (v.isFinite()) kotlin.math.round(v * 10000.0) / 10000.0 else 0.0

    fun annotationsToJson(list: List<CanvasAnnotation>): JSONArray {
        val arr = JSONArray()
        for (n in list) {
            arr.put(JSONObject().apply {
                put("id", n.id)
                put("tx", n.text)
                put("x", r4(n.x))
                put("y", r4(n.y))
                if (!n.targetLayerId.isNullOrBlank()) put("lid", n.targetLayerId)
                if (!n.targetElementId.isNullOrBlank()) put("eid", n.targetElementId)
                if (n.frameIndex != null) put("f", n.frameIndex)
                if (n.isResolved) put("res", true)
                put("ts", n.createdAtMs)
            })
        }
        return arr
    }

    fun annotationsFromJson(arr: JSONArray?): List<CanvasAnnotation> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").trim()
                val text = o.optString("tx").trim()
                if (id.isNotEmpty() && text.isNotEmpty()) {
                    add(
                        CanvasAnnotation(
                            id = id,
                            text = text,
                            x = o.optDouble("x", 0.5).toFloat().coerceIn(0f, 1f),
                            y = o.optDouble("y", 0.5).toFloat().coerceIn(0f, 1f),
                            targetLayerId = o.optString("lid", "").takeIf { it.isNotBlank() },
                            targetElementId = o.optString("eid", "").takeIf { it.isNotBlank() },
                            frameIndex = if (o.has("f")) o.optInt("f") else null,
                            isResolved = o.optBoolean("res", false),
                            createdAtMs = o.optLong("ts", System.currentTimeMillis()),
                        )
                    )
                }
            }
        }
    }

    fun clipsToJson(list: List<AnimationClip>): JSONArray {
        val arr = JSONArray()
        for (c in list) {
            arr.put(JSONObject().apply {
                put("id", c.id)
                put("n", c.name)
                put("at", c.actionType.name)
                put("sf", c.startFrame)
                put("ef", c.endFrame)
                put("fps", c.fps)
                put("lp", c.loop)
                if (c.keyFrameOffsets.isNotEmpty()) put("kf", JSONArray(c.keyFrameOffsets))
                if (c.breakdownOffsets.isNotEmpty()) put("bd", JSONArray(c.breakdownOffsets))
                put("e", c.easing.name)
                if (c.rootMotionEnabled) put("rm", true)
                if (!c.skeletonId.isNullOrBlank()) put("skid", c.skeletonId)
                if (!c.characterId.isNullOrBlank()) put("cid", c.characterId)
                if (c.events.isNotEmpty()) {
                    val evArr = JSONArray()
                    for (ev in c.events) {
                        evArr.put(JSONObject().apply {
                            put("fo", ev.frameOffset)
                            put("lbl", ev.label)
                            put("k", ev.kind)
                        })
                    }
                    put("ev", evArr)
                }
                if (c.footContacts.isNotEmpty()) {
                    val fcArr = JSONArray()
                    for (fc in c.footContacts) {
                        fcArr.put(JSONObject().apply {
                            put("fid", fc.footId)
                            put("sf", fc.startFrame)
                            put("ef", fc.endFrame)
                            put("tol", r4(fc.toleranceNorm))
                        })
                    }
                    put("fc", fcArr)
                }
            })
        }
        return arr
    }

    fun clipsFromJson(arr: JSONArray?): List<AnimationClip> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").trim()
                val name = o.optString("n").trim()
                if (id.isEmpty() || name.isEmpty()) continue
                val kfArr = o.optJSONArray("kf")
                val kfs = if (kfArr != null) List(kfArr.length()) { kfArr.optInt(it) } else emptyList()
                val bdArr = o.optJSONArray("bd")
                val bds = if (bdArr != null) List(bdArr.length()) { bdArr.optInt(it) } else emptyList()
                val evArr = o.optJSONArray("ev")
                val evs = if (evArr != null) {
                    buildList {
                        for (j in 0 until evArr.length()) {
                            val e = evArr.optJSONObject(j) ?: continue
                            add(
                                ClipEventMarker(
                                    frameOffset = e.optInt("fo", 0),
                                    label = e.optString("lbl", ""),
                                    kind = e.optString("k", "CONTACT"),
                                )
                            )
                        }
                    }
                } else emptyList()
                add(
                    AnimationClip(
                        id = id,
                        name = name,
                        actionType = runCatching { ClipActionType.valueOf(o.optString("at")) }.getOrDefault(ClipActionType.CUSTOM),
                        startFrame = o.optInt("sf", 0),
                        endFrame = o.optInt("ef", 11),
                        fps = o.optInt("fps", 12).coerceIn(1, 60),
                        loop = o.optBoolean("lp", true),
                        keyFrameOffsets = kfs,
                        breakdownOffsets = bds,
                        easing = runCatching { KeyframeEasing.valueOf(o.optString("e")) }.getOrDefault(KeyframeEasing.SMOOTH),
                        rootMotionEnabled = o.optBoolean("rm", false),
                        skeletonId = o.optString("skid", "").takeIf { it.isNotBlank() },
                        characterId = o.optString("cid", "").takeIf { it.isNotBlank() },
                        events = evs,
                        footContacts = o.optJSONArray("fc")?.let { fcArr ->
                            buildList {
                                for (j in 0 until fcArr.length()) {
                                    val f = fcArr.optJSONObject(j) ?: continue
                                    val fid = f.optString("fid").trim()
                                    if (fid.isNotEmpty()) {
                                        add(
                                            FootContactInterval(
                                                footId = fid,
                                                startFrame = f.optInt("sf", 0),
                                                endFrame = f.optInt("ef", 0),
                                                toleranceNorm = f.optDouble("tol", 0.02).toFloat().coerceIn(0.002f, 0.25f),
                                            )
                                        )
                                    }
                                }
                            }
                        } ?: emptyList(),
                    )
                )
            }
        }
    }

    fun skeletonsToJson(list: List<SkeletonData>): JSONArray {
        val arr = JSONArray()
        for (sk in list) {
            arr.put(JSONObject().apply {
                put("id", sk.id)
                put("n", sk.name)
                put("v", sk.version)
                if (!sk.characterId.isNullOrBlank()) put("cid", sk.characterId)
                put("vis", sk.isVisible)
                if (sk.isLocked) put("lk", true)

                val bonesArr = JSONArray()
                for (b in sk.bones) {
                    bonesArr.put(JSONObject().apply {
                        put("id", b.id)
                        put("n", b.name)
                        if (!b.parentBoneId.isNullOrBlank()) put("pid", b.parentBoneId)
                        if (b.childBoneIds.isNotEmpty()) put("ch", JSONArray(b.childBoneIds))
                        put("rt", boneTransformToJson(b.restTransform))
                        put("pt", boneTransformToJson(b.poseTransform))
                        put("len", r4(b.length))
                        put("minA", r4(b.constraint.minRotationDeg))
                        put("maxA", r4(b.constraint.maxRotationDeg))
                        if (b.constraint.lockPosition) put("lp", true)
                        put("c", b.colorArgb)
                        put("vis", b.isVisible)
                        if (b.isLocked) put("lk", true)
                        if (b.boundPartIds.isNotEmpty()) put("bp", JSONArray(b.boundPartIds))
                    })
                }
                put("bones", bonesArr)

                if (sk.ikTargets.isNotEmpty()) {
                    val ikArr = JSONArray()
                    for (t in sk.ikTargets) {
                        ikArr.put(JSONObject().apply {
                            put("id", t.id)
                            put("n", t.name)
                            put("eb", t.endBoneId)
                            put("cl", t.chainLength)
                            put("tx", r4(t.targetX))
                            put("ty", r4(t.targetY))
                            put("px", r4(t.poleX))
                            put("py", r4(t.poleY))
                            put("cw", t.bendClockwise)
                            if (t.preserveEndRotationDeg != null) put("er", r4(t.preserveEndRotationDeg))
                            put("en", t.enabled)
                            if (t.planted) put("pl", true)
                        })
                    }
                    put("ik", ikArr)
                }

                if (sk.skinBindings.isNotEmpty()) {
                    val sbArr = JSONArray()
                    for (sb in sk.skinBindings) {
                        sbArr.put(JSONObject().apply {
                            put("eid", sb.elementId)
                            if (!sb.rigidBoneId.isNullOrBlank()) put("rb", sb.rigidBoneId)
                            if (sb.pointWeights.isNotEmpty()) {
                                val pwArr = JSONArray()
                                for (ptList in sb.pointWeights) {
                                    val wArr = JSONArray()
                                    for (inf in ptList) {
                                        wArr.put(JSONObject().apply {
                                            put("b", inf.boneId)
                                            put("w", r4(inf.weight))
                                        })
                                    }
                                    pwArr.put(wArr)
                                }
                                put("pw", pwArr)
                            }
                        })
                    }
                    put("sb", sbArr)
                }

                if (sk.rigidAttachments.isNotEmpty()) {
                    val raArr = JSONArray()
                    for (ra in sk.rigidAttachments) {
                        raArr.put(JSONObject().apply {
                            put("id", ra.id)
                            put("n", ra.name)
                            put("bid", ra.boneId)
                            if (!ra.elementId.isNullOrBlank()) put("eid", ra.elementId)
                            if (!ra.partId.isNullOrBlank()) put("pid", ra.partId)
                            put("ox", r4(ra.localOffsetX))
                            put("oy", r4(ra.localOffsetY))
                            put("rot", r4(ra.localRotationDeg))
                        })
                    }
                    put("ra", raArr)
                }

                if (sk.poseKeyframes.isNotEmpty()) {
                    val pkArr = JSONArray()
                    for (pk in sk.poseKeyframes) {
                        pkArr.put(JSONObject().apply {
                            put("f", pk.frameIndex)
                            put("e", pk.easing.name)
                            val btObj = JSONObject()
                            pk.boneTransforms.forEach { (bid, tr) -> btObj.put(bid, boneTransformToJson(tr)) }
                            put("bt", btObj)
                            if (pk.ikTargets.isNotEmpty()) {
                                val ikObj = JSONObject()
                                pk.ikTargets.forEach { (tid, xy) ->
                                    ikObj.put(tid, JSONArray().apply {
                                        put(r4(xy.first))
                                        put(r4(xy.second))
                                    })
                                }
                                put("ik", ikObj)
                            }
                        })
                    }
                    put("pk", pkArr)
                }
            })
        }
        return arr
    }

    fun skeletonsFromJson(arr: JSONArray?): List<SkeletonData> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").trim()
                if (id.isEmpty()) continue
                val bonesArr = o.optJSONArray("bones") ?: JSONArray()
                val bones = buildList {
                    for (bi in 0 until bonesArr.length()) {
                        val b = bonesArr.optJSONObject(bi) ?: continue
                        val bid = b.optString("id").trim()
                        if (bid.isEmpty()) continue
                        val chArr = b.optJSONArray("ch")
                        val ch = if (chArr != null) List(chArr.length()) { chArr.optString(it) }.filter { it.isNotBlank() } else emptyList()
                        val bpArr = b.optJSONArray("bp")
                        val bp = if (bpArr != null) List(bpArr.length()) { bpArr.optString(it) }.filter { it.isNotBlank() } else emptyList()
                        add(
                            BoneData(
                                id = bid,
                                name = b.optString("n", "Bone"),
                                parentBoneId = b.optString("pid", "").takeIf { it.isNotBlank() },
                                childBoneIds = ch,
                                restTransform = boneTransformFromJson(b.optJSONObject("rt")),
                                poseTransform = boneTransformFromJson(b.optJSONObject("pt")),
                                length = b.optDouble("len", 0.1).toFloat().coerceIn(0.005f, 1.5f),
                                constraint = JointConstraint(
                                    minRotationDeg = b.optDouble("minA", -180.0).toFloat(),
                                    maxRotationDeg = b.optDouble("maxA", 180.0).toFloat(),
                                    lockPosition = b.optBoolean("lp", false),
                                ),
                                colorArgb = b.optLong("c", 0xFF00D4FFL),
                                isVisible = b.optBoolean("vis", true),
                                isLocked = b.optBoolean("lk", false),
                                boundPartIds = bp,
                            )
                        )
                    }
                }
                val ikArr = o.optJSONArray("ik")
                val iks = if (ikArr != null) {
                    buildList {
                        for (ii in 0 until ikArr.length()) {
                            val t = ikArr.optJSONObject(ii) ?: continue
                            val tid = t.optString("id").trim()
                            val eb = t.optString("eb").trim()
                            if (tid.isEmpty() || eb.isEmpty()) continue
                            add(
                                IkTarget(
                                    id = tid,
                                    name = t.optString("n", "IK Target"),
                                    endBoneId = eb,
                                    chainLength = t.optInt("cl", 2).coerceIn(1, 2),
                                    targetX = t.optDouble("tx", 0.5).toFloat(),
                                    targetY = t.optDouble("ty", 0.5).toFloat(),
                                    poleX = t.optDouble("px", 0.5).toFloat(),
                                    poleY = t.optDouble("py", 0.5).toFloat(),
                                    bendClockwise = t.optBoolean("cw", true),
                                    preserveEndRotationDeg = if (t.has("er")) t.optDouble("er").toFloat() else null,
                                    enabled = t.optBoolean("en", true),
                                    planted = t.optBoolean("pl", false),
                                )
                            )
                        }
                    }
                } else emptyList()

                val sbArr = o.optJSONArray("sb")
                val sbs = if (sbArr != null) {
                    buildList {
                        for (si in 0 until sbArr.length()) {
                            val sb = sbArr.optJSONObject(si) ?: continue
                            val eid = sb.optString("eid").trim()
                            if (eid.isEmpty()) continue
                            val pwArr = sb.optJSONArray("pw")
                            val pws = if (pwArr != null) {
                                buildList {
                                    for (pi in 0 until pwArr.length()) {
                                        val wArr = pwArr.optJSONArray(pi) ?: continue
                                        add(
                                            buildList {
                                                for (wi in 0 until wArr.length()) {
                                                    val wObj = wArr.optJSONObject(wi) ?: continue
                                                    val bid = wObj.optString("b").trim()
                                                    val w = wObj.optDouble("w", 0.0).toFloat()
                                                    if (bid.isNotEmpty() && w.isFinite() && w >= 0f) {
                                                        add(BoneInfluence(bid, w))
                                                    }
                                                }
                                            }
                                        )
                                    }
                                }
                            } else emptyList()
                            add(
                                ElementSkinBinding(
                                    elementId = eid,
                                    pointWeights = pws,
                                    rigidBoneId = sb.optString("rb", "").takeIf { it.isNotBlank() },
                                )
                            )
                        }
                    }
                } else emptyList()

                val raArr = o.optJSONArray("ra")
                val ras = if (raArr != null) {
                    buildList {
                        for (ri in 0 until raArr.length()) {
                            val ra = raArr.optJSONObject(ri) ?: continue
                            val rid = ra.optString("id").trim()
                            val bid = ra.optString("bid").trim()
                            if (rid.isEmpty() || bid.isEmpty()) continue
                            add(
                                RigidAttachment(
                                    id = rid,
                                    name = ra.optString("n", "Attachment"),
                                    boneId = bid,
                                    elementId = ra.optString("eid", "").takeIf { it.isNotBlank() },
                                    partId = ra.optString("pid", "").takeIf { it.isNotBlank() },
                                    localOffsetX = ra.optDouble("ox", 0.0).toFloat(),
                                    localOffsetY = ra.optDouble("oy", 0.0).toFloat(),
                                    localRotationDeg = ra.optDouble("rot", 0.0).toFloat(),
                                )
                            )
                        }
                    }
                } else emptyList()

                val pkArr = o.optJSONArray("pk")
                val pks = if (pkArr != null) {
                    buildList {
                        for (ki in 0 until pkArr.length()) {
                            val pk = pkArr.optJSONObject(ki) ?: continue
                            val btObj = pk.optJSONObject("bt")
                            val btMap = mutableMapOf<String, BoneTransform>()
                            if (btObj != null) {
                                val keys = btObj.keys()
                                while (keys.hasNext()) {
                                    val k = keys.next()
                                    btMap[k] = boneTransformFromJson(btObj.optJSONObject(k))
                                }
                            }
                            val ikObj = pk.optJSONObject("ik")
                            val ikMap = mutableMapOf<String, Pair<Float, Float>>()
                            if (ikObj != null) {
                                val keys = ikObj.keys()
                                while (keys.hasNext()) {
                                    val k = keys.next()
                                    val xy = ikObj.optJSONArray(k) ?: continue
                                    if (xy.length() >= 2) {
                                        ikMap[k] = xy.optDouble(0, 0.5).toFloat() to xy.optDouble(1, 0.5).toFloat()
                                    }
                                }
                            }
                            add(
                                BonePoseKeyframe(
                                    frameIndex = pk.optInt("f", 0),
                                    boneTransforms = btMap,
                                    ikTargets = ikMap,
                                    easing = runCatching { KeyframeEasing.valueOf(pk.optString("e")) }.getOrDefault(KeyframeEasing.SMOOTH),
                                )
                            )
                        }
                    }
                } else emptyList()

                add(
                    SkeletonData(
                        id = id,
                        name = o.optString("n", "Character Rig"),
                        version = o.optInt("v", 1),
                        characterId = o.optString("cid", "").takeIf { it.isNotBlank() },
                        bones = bones,
                        ikTargets = iks,
                        skinBindings = sbs,
                        rigidAttachments = ras,
                        poseKeyframes = pks,
                        isVisible = o.optBoolean("vis", true),
                        isLocked = o.optBoolean("lk", false),
                    )
                )
            }
        }
    }

    private fun boneTransformToJson(t: BoneTransform): JSONObject = JSONObject().apply {
        put("x", r4(t.localX))
        put("y", r4(t.localY))
        put("r", r4(t.localRotationDeg))
        if (t.scaleX != 1f) put("sx", r4(t.scaleX))
        if (t.scaleY != 1f) put("sy", r4(t.scaleY))
    }

    private fun boneTransformFromJson(o: JSONObject?): BoneTransform = if (o == null) {
        BoneTransform()
    } else {
        BoneTransform(
            localX = o.optDouble("x", 0.0).toFloat(),
            localY = o.optDouble("y", 0.0).toFloat(),
            localRotationDeg = o.optDouble("r", 0.0).toFloat(),
            scaleX = o.optDouble("sx", 1.0).toFloat(),
            scaleY = o.optDouble("sy", 1.0).toFloat(),
        )
    }

    fun charactersToJson(list: List<CharacterIdentity>): JSONArray {
        val arr = JSONArray()
        for (c in list) {
            arr.put(JSONObject().apply {
                put("id", c.characterId)
                put("n", c.name)
                if (c.description.isNotBlank()) put("desc", c.description)
                put("sp", c.styleProfile.name)
                put("prop", JSONObject().apply {
                    put("htb", r4(c.proportions.headToBodyRatio))
                    put("hh", r4(c.proportions.headHeightNorm))
                    put("sw", r4(c.proportions.shoulderWidthRatio))
                    put("hw", r4(c.proportions.hipWidthRatio))
                    put("ww", r4(c.proportions.waistWidthRatio))
                    put("tl", r4(c.proportions.torsoLengthRatio))
                    put("al", r4(c.proportions.armLengthRatio))
                    put("ll", r4(c.proportions.legLengthRatio))
                })
                put("skin", paletteToJson(c.skinPalette))
                put("hair", paletteToJson(c.hairPalette))
                put("eye", paletteToJson(c.eyePalette))
                put("outfit", paletteToJson(c.outfitPalette))
                put("accent", paletteToJson(c.accentPalette))
                if (c.eyeShape.isNotBlank()) put("es", c.eyeShape)
                if (c.hairstyle.isNotBlank()) put("hs", c.hairstyle)
                if (c.clothingDescription.isNotBlank()) put("cl", c.clothingDescription)
                if (c.accessories.isNotEmpty()) put("acc", JSONArray(c.accessories))
                if (c.distinguishingFeatures.isNotEmpty()) put("feat", JSONArray(c.distinguishingFeatures))
                put("views", JSONArray(c.supportedViews.map { it.name }))
                put("expr", JSONArray().apply {
                    c.expressionsAndPoses.forEach { ep ->
                        put(JSONObject().apply {
                            put("id", ep.id)
                            put("n", ep.name)
                            put("k", ep.kind)
                            if (ep.description.isNotBlank()) put("d", ep.description)
                        })
                    }
                })
                if (c.partRegistry.isNotEmpty()) put("parts", JSONArray(c.partRegistry))
                if (!c.sceneId.isNullOrBlank()) put("sceneId", c.sceneId)
                if (c.partSpecs.isNotEmpty()) {
                    put("partSpecs", JSONArray().apply {
                        c.partSpecs.forEach { ps ->
                            put(JSONObject().apply {
                                put("id", ps.partId)
                                put("dn", ps.displayName)
                                put("cat", ps.category)
                                if (!ps.parentPartId.isNullOrBlank()) put("parent", ps.parentPartId)
                                put("req", ps.required)
                                if (ps.sceneIds.isNotEmpty()) put("scenes", JSONArray(ps.sceneIds))
                            })
                        }
                    })
                }
                if (c.constructionGuidesVisible) put("gv", true)
            })
        }
        return arr
    }

    fun charactersFromJson(arr: JSONArray?): List<CharacterIdentity> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").trim()
                val name = o.optString("n").trim()
                if (id.isEmpty() || name.isEmpty()) continue
                val p = o.optJSONObject("prop")
                val props = if (p != null) CharacterProportions(
                    headToBodyRatio = p.optDouble("htb", 7.2).toFloat(),
                    headHeightNorm = p.optDouble("hh", 0.11).toFloat(),
                    shoulderWidthRatio = p.optDouble("sw", 2.0).toFloat(),
                    hipWidthRatio = p.optDouble("hw", 1.45).toFloat(),
                    waistWidthRatio = p.optDouble("ww", 1.15).toFloat(),
                    torsoLengthRatio = p.optDouble("tl", 2.25).toFloat(),
                    armLengthRatio = p.optDouble("al", 2.65).toFloat(),
                    legLengthRatio = p.optDouble("ll", 3.85).toFloat(),
                ) else CharacterProportions()
                val accs = o.optJSONArray("acc")?.let { aa -> List(aa.length()) { aa.optString(it) }.filter { it.isNotBlank() } } ?: emptyList()
                val feats = o.optJSONArray("feat")?.let { fa -> List(fa.length()) { fa.optString(it) }.filter { it.isNotBlank() } } ?: emptyList()
                val views = o.optJSONArray("views")?.let { va ->
                    List(va.length()) { runCatching { CharacterTurnaroundView.valueOf(va.optString(it)) }.getOrNull() }.filterNotNull()
                }?.takeIf { it.isNotEmpty() } ?: CharacterTurnaroundView.entries
                val exprs = o.optJSONArray("expr")?.let { ea ->
                    buildList {
                        for (j in 0 until ea.length()) {
                            val eo = ea.optJSONObject(j) ?: continue
                            val eid = eo.optString("id").trim()
                            val en = eo.optString("n").trim()
                            if (eid.isNotEmpty() && en.isNotEmpty()) {
                                add(CharacterExpressionSpec(eid, en, eo.optString("k", "EXPRESSION"), eo.optString("d", "")))
                            }
                        }
                    }
                }?.takeIf { it.isNotEmpty() } ?: CharacterIdentity.defaultExpressionsAndPoses()
                val parts = o.optJSONArray("parts")?.let { pa -> List(pa.length()) { pa.optString(it) }.filter { it.isNotBlank() } }
                    ?.takeIf { it.isNotEmpty() } ?: CharacterIdentity.defaultPartRegistry()
                val sceneScopeId = o.optString("sceneId", "").takeIf { it.isNotBlank() }
                val partSpecs = o.optJSONArray("partSpecs")?.let { psa ->
                    buildList {
                        for (j in 0 until psa.length()) {
                            val po = psa.optJSONObject(j) ?: continue
                            val pid = po.optString("id").trim()
                            if (pid.isEmpty()) continue
                            val sc = po.optJSONArray("scenes")?.let { sa ->
                                List(sa.length()) { sa.optString(it) }.filter { it.isNotBlank() }
                            }.orEmpty()
                            add(
                                CharacterPartSpec(
                                    partId = pid,
                                    displayName = po.optString("dn", pid),
                                    category = po.optString("cat", "BODY"),
                                    parentPartId = po.optString("parent", "").takeIf { it.isNotBlank() },
                                    required = po.optBoolean("req", true),
                                    sceneIds = sc,
                                )
                            )
                        }
                    }
                }.orEmpty()
                add(
                    CharacterIdentity(
                        characterId = id,
                        name = name,
                        description = o.optString("desc", ""),
                        styleProfile = AnimeStyleProfile.resolve(o.optString("sp")),
                        proportions = props,
                        skinPalette = paletteFromJson(o.optJSONObject("skin"), CharacterColorPalette("#F9E1D2", "#DFB39E", "#FFF5EE")),
                        hairPalette = paletteFromJson(o.optJSONObject("hair"), CharacterColorPalette("#D6DCE8", "#8B98B4", "#F4F8FF")),
                        eyePalette = paletteFromJson(o.optJSONObject("eye"), CharacterColorPalette("#3D8BFF", "#193A8A", "#C4F0FF")),
                        outfitPalette = paletteFromJson(o.optJSONObject("outfit"), CharacterColorPalette("#1F2028", "#0F1016", "#4B4E62")),
                        accentPalette = paletteFromJson(o.optJSONObject("accent"), CharacterColorPalette("#D92638", "#821120", "#FF6B7B")),
                        eyeShape = o.optString("es", ""),
                        hairstyle = o.optString("hs", ""),
                        clothingDescription = o.optString("cl", ""),
                        accessories = accs,
                        distinguishingFeatures = feats,
                        supportedViews = views,
                        expressionsAndPoses = exprs,
                        partRegistry = parts,
                        constructionGuidesVisible = o.optBoolean("gv", false),
                        sceneId = sceneScopeId,
                        partSpecs = partSpecs,
                    )
                )
            }
        }
    }

    private fun paletteToJson(p: CharacterColorPalette): JSONObject = JSONObject().apply {
        put("b", p.baseHex)
        put("s", p.shadowHex)
        put("h", p.highlightHex)
    }

    private fun paletteFromJson(o: JSONObject?, fallback: CharacterColorPalette): CharacterColorPalette =
        if (o == null) fallback else CharacterColorPalette(
            baseHex = o.optString("b", fallback.baseHex),
            shadowHex = o.optString("s", fallback.shadowHex),
            highlightHex = o.optString("h", fallback.highlightHex),
        )
}
