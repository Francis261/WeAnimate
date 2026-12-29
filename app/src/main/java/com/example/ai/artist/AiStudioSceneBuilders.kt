package com.example.ai.artist

import com.example.data.model.AnimeConstructionGuideEngine
import com.example.data.model.AnimeStyleProfile
import com.example.data.model.BrushStyle
import com.example.data.model.CharacterColorPalette
import com.example.data.model.CharacterIdentity
import com.example.data.model.CharacterProportions
import com.example.data.model.CharacterTurnaroundView
import com.example.data.model.FrameData
import com.example.data.model.GradientStyle
import com.example.data.model.LayerBlendMode
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.ShapeKind
import com.example.data.model.SkeletonData
import com.example.data.model.StrokeElement
import com.example.engine.MotionAnalysisEngine
import com.example.engine.RigWeightBrushEngine
import com.example.engine.SkeletonEngine

/**
 * Reusable pure-Kotlin procedural builders that construct rich, layered, 100% editable
 * native anime scenes using cubic Bézier contours, variable per-point pressure, semantic
 * character/part IDs, cel shading, rim highlights, and hideable construction guides.
 *
 * Used by both studio tooling and the end-to-end Benchmark Suite (Tests A–F).
 */
object AiStudioSceneBuilders {

    fun defaultSilverWarriorIdentity(
        style: AnimeStyleProfile = AnimeStyleProfile.MODERN_ANIME,
    ): CharacterIdentity = CharacterIdentity(
        characterId = "char_silver_warrior",
        name = "Ren (Silver Warrior)",
        description = "Calm swordsman in a high-collar dark combat coat with crimson trim and curved steel katana.",
        styleProfile = style,
        proportions = CharacterProportions(
            headToBodyRatio = style.headToBodyRatio,
            headHeightNorm = 0.11f,
            shoulderWidthRatio = 2.0f,
            hipWidthRatio = 1.42f,
            waistWidthRatio = 1.12f,
            torsoLengthRatio = 2.2f,
            armLengthRatio = 2.55f,
            legLengthRatio = 3.7f,
        ),
        skinPalette = CharacterColorPalette("#F8DEC9", "#D7AE96", "#FFF5EE"),
        hairPalette = CharacterColorPalette("#DCE3EE", "#8A99B5", "#F7FAFF"),
        eyePalette = CharacterColorPalette("#2E8BFF", "#123285", "#CCF3FF"),
        outfitPalette = CharacterColorPalette("#1B1D26", "#0D0E14", "#40455A"),
        accentPalette = CharacterColorPalette("#D62839", "#7F111D", "#FF6B7B"),
        eyeShape = "Sharp almond anime eyes with strong upper lash and dual specular catchlights",
        hairstyle = "Layered spiky silver hair with swept bangs and cheek-framing side locks",
        clothingDescription = "Black high-collar long combat coat with crimson collar, belt, hem trim, and knee-high armored boots",
        accessories = listOf("Curved steel katana with crimson wrapped hilt", "Armored shoulder trim", "Crimson waist belt"),
        distinguishingFeatures = listOf(
            "Layered spiky silver hair with side bangs",
            "Luminous blue anime eyes with dual catchlights",
            "Black high-collar combat coat with crimson trim & belt",
            "Dark armored knee-high boots",
            "Curved steel katana with crimson wrapped hilt",
        ),
    )

    /**
     * TEST A: Full-body silver-haired anime warrior with blue eyes, black & red combat outfit,
     * boots, katana, cel shading, highlights, hideable construction guides, clean layers,
     * cubic Bézier contours, and variable per-point pressure.
     */
    fun buildAnimeWarriorProject(
        identity: CharacterIdentity = defaultSilverWarriorIdentity(),
        view: CharacterTurnaroundView = CharacterTurnaroundView.FRONT,
        centerX: Float = 0.50f,
        headY: Float = 0.21f,
        scale: Float = 1.0f,
        includeGuides: Boolean = true,
        guidesVisible: Boolean = false,
        title: String = "Anime Warrior Showcase",
    ): ProjectData {
        val style = identity.styleProfile
        val h = identity.proportions.headHeightNorm * scale
        val cid = identity.characterId
        val src = "ai_artist"
        val now = 1_700_000_000_000L

        fun col(hex: String): Long = AiArtistNativeToolExecutor.parseHexColor(hex) ?: 0xFF16161DL
        fun sx(dx: Float): Float = (centerX + dx * scale).coerceIn(0.03f, 0.97f)
        fun sy(dy: Float): Float = (headY + dy * scale).coerceIn(0.03f, 0.97f)
        fun pt(dx: Float, dy: Float, pr: Float = 0.9f, ix: Float? = null, iy: Float? = null, ox: Float? = null, oy: Float? = null) =
            NormalizedPoint(
                x = sx(dx),
                y = sy(dy),
                pressure = pr,
                inHandleX = ix?.let { sx(it) },
                inHandleY = iy?.let { sy(it) },
                outHandleX = ox?.let { sx(it) },
                outHandleY = oy?.let { sy(it) },
            )

        fun flatEl(
            part: String,
            pts: List<NormalizedPoint>,
            colorHex: String,
            gradEndHex: String? = null,
            gradStyle: GradientStyle = GradientStyle.LINEAR,
            opacity: Float = 1f,
            label: String = part,
        ) = StrokeElement(
            id = "${cid}_${view.name.lowercase()}_flat_$part",
            points = pts,
            colorArgb = col(colorHex),
            fillColorArgb = col(colorHex),
            gradientEndColorArgb = gradEndHex?.let { col(it) },
            gradientStyle = if (gradEndHex != null) gradStyle else GradientStyle.NONE,
            strokeWidthNorm = 0.004f * scale,
            opacity = opacity,
            brushStyle = BrushStyle.GOUACHE,
            shapeFilled = true,
            isClosedPath = true,
            label = label,
            characterId = cid,
            partId = part,
            poseRole = view.name.lowercase(),
            creationSource = src,
            createdAtMs = now,
        )

        fun inkEl(
            part: String,
            pts: List<NormalizedPoint>,
            width: Float = 0.0048f,
            closed: Boolean = false,
            colorArgb: Long = style.inkColorArgb,
            label: String = "${part}_ink",
        ) = StrokeElement(
            id = "${cid}_${view.name.lowercase()}_ink_$part",
            points = pts,
            colorArgb = colorArgb,
            strokeWidthNorm = (width * style.lineWidthScale * scale).coerceAtLeast(0.002f),
            opacity = 1f,
            brushStyle = style.primaryInkBrush,
            tapered = true,
            isClosedPath = closed,
            label = label,
            characterId = cid,
            partId = part,
            poseRole = view.name.lowercase(),
            creationSource = src,
            createdAtMs = now,
        )

        val bgEls = listOf(
            StrokeElement(
                id = "bg_sky_grad",
                points = listOf(NormalizedPoint(0.01f, 0.01f), NormalizedPoint(0.99f, 0.99f)),
                colorArgb = 0xFF1E2438L,
                gradientEndColorArgb = 0xFF3E3556L,
                gradientStyle = GradientStyle.LINEAR,
                shapeKind = ShapeKind.RECT,
                shapeFilled = true,
                label = "bg_backdrop",
                creationSource = src,
                createdAtMs = now,
            ),
            StrokeElement(
                id = "bg_ground_shadow",
                points = AnimeConstructionGuideEngine.cubicEllipsePoints(sx(0f), sy(0.675f), 0.14f * scale, 0.022f * scale, 0.8f),
                colorArgb = 0xFF0E0F18L,
                fillColorArgb = 0xFF0E0F18L,
                shapeFilled = true,
                isClosedPath = true,
                opacity = 0.55f,
                brushStyle = BrushStyle.AIRBRUSH_SOFT,
                label = "ground_contact_shadow",
                creationSource = src,
                createdAtMs = now,
            ),
        )

        val guideEls = if (includeGuides) {
            AnimeConstructionGuideEngine.buildCharacterGuides(
                characterId = cid,
                centerX = sx(0f),
                headCenterY = sy(0f),
                headHeight = h,
                proportions = identity.proportions,
                view = view,
            )
        } else emptyList()

        val yawShift = when (view) {
            CharacterTurnaroundView.FRONT -> 0f
            CharacterTurnaroundView.THREE_QUARTER -> 0.015f
            CharacterTurnaroundView.SIDE -> 0.032f
            CharacterTurnaroundView.BACK -> 0f
        }
        val isBack = view == CharacterTurnaroundView.BACK

        val headContour = listOf(
            pt(0f, -0.056f, 0.72f, -0.028f, -0.056f, 0.028f, -0.056f),
            pt(0.046f, -0.008f, 0.96f, 0.048f, -0.036f, 0.044f, 0.022f),
            pt(yawShift * 0.6f, 0.054f, 0.85f, 0.024f, 0.042f, -0.024f, 0.042f),
            pt(-0.046f, -0.008f, 0.96f, -0.044f, 0.022f, -0.048f, -0.036f),
        )
        val coatWidth = when (view) {
            CharacterTurnaroundView.SIDE -> 0.048f
            CharacterTurnaroundView.THREE_QUARTER -> 0.072f
            else -> 0.088f
        }

        val flats = mutableListOf<StrokeElement>()
        val inks = mutableListOf<StrokeElement>()
        val shades = mutableListOf<StrokeElement>()
        val highs = mutableListOf<StrokeElement>()

        // Back hair volume
        val backHair = listOf(
            pt(-0.068f, -0.018f, 0.8f, -0.076f, -0.058f, -0.066f, 0.022f),
            pt(-0.048f, 0.068f, 0.7f, -0.060f, 0.040f, -0.022f, 0.060f),
            pt(0f, 0.074f, 0.65f, -0.020f, 0.062f, 0.020f, 0.062f),
            pt(0.052f, 0.066f, 0.7f, 0.026f, 0.060f, 0.064f, 0.038f),
            pt(0.068f, -0.018f, 0.8f, 0.066f, 0.022f, 0.076f, -0.058f),
            pt(0f, -0.082f, 0.9f, 0.042f, -0.082f, -0.042f, -0.082f),
        )
        flats.add(flatEl("hair_back", backHair, identity.hairPalette.shadowHex))
        inks.add(inkEl("hair_back", backHair, width = 0.0042f, closed = true))

        // Ears (side-aware for turnaround consistency)
        if (view != CharacterTurnaroundView.SIDE) {
            val lEar = AnimeConstructionGuideEngine.cubicEllipsePoints(sx(-0.047f), sy(0.008f), 0.0075f * scale, 0.0145f * scale)
            flats.add(flatEl("ear_left", lEar, identity.skinPalette.shadowHex))
            inks.add(inkEl("ear_left", lEar, width = 0.0028f, closed = true))
        }
        val rEarX = if (view == CharacterTurnaroundView.SIDE) -0.030f else 0.047f
        val rEar = AnimeConstructionGuideEngine.cubicEllipsePoints(sx(rEarX), sy(0.008f), 0.0075f * scale, 0.0145f * scale)
        flats.add(flatEl("ear_right", rEar, identity.skinPalette.shadowHex))
        inks.add(inkEl("ear_right", rEar, width = 0.0028f, closed = true))

        // Neck + head
        val neckPts = listOf(pt(-0.018f, 0.046f), pt(0.018f, 0.046f), pt(0.022f, 0.095f), pt(-0.022f, 0.095f))
        flats.add(flatEl("neck", neckPts, identity.skinPalette.baseHex))
        inks.add(inkEl("neck", listOf(pt(-0.018f, 0.048f), pt(-0.021f, 0.088f)), width = 0.0034f))
        inks.add(inkEl("neck", listOf(pt(0.018f, 0.048f), pt(0.021f, 0.088f)), width = 0.0034f))
        flats.add(flatEl("head", headContour, if (isBack) identity.hairPalette.baseHex else identity.skinPalette.baseHex))
        inks.add(inkEl("head", headContour, width = 0.0046f, closed = true))

        // Torso / black combat coat
        val torsoPts = listOf(
            pt(-coatWidth, 0.105f, 0.9f, -coatWidth * 0.6f, 0.086f, -coatWidth * 1.08f, 0.16f),
            pt(-coatWidth * 0.72f, 0.305f, 0.85f),
            pt(coatWidth * 0.72f, 0.305f, 0.85f),
            pt(coatWidth, 0.105f, 0.9f, coatWidth * 1.08f, 0.16f, coatWidth * 0.6f, 0.086f),
        )
        flats.add(flatEl("torso", torsoPts, identity.outfitPalette.baseHex, identity.outfitPalette.shadowHex))
        inks.add(inkEl("torso", torsoPts, width = 0.0052f, closed = true))

        // Crimson high collar + belt + coat trim
        val collarPts = listOf(pt(-0.046f, 0.082f), pt(0.046f, 0.082f), pt(0.056f, 0.125f), pt(-0.056f, 0.125f))
        flats.add(flatEl("collar", collarPts, identity.accentPalette.baseHex))
        inks.add(inkEl("collar", collarPts, width = 0.004f, closed = true))

        val coatTailPts = listOf(
            pt(-coatWidth * 0.75f, 0.295f),
            pt(coatWidth * 0.75f, 0.295f),
            pt(coatWidth * 1.18f, 0.495f, 0.85f, coatWidth * 0.98f, 0.39f, coatWidth * 0.6f, 0.48f),
            pt(0f, 0.445f, 0.7f),
            pt(-coatWidth * 1.18f, 0.495f, 0.85f, -coatWidth * 0.6f, 0.48f, -coatWidth * 0.98f, 0.39f),
        )
        flats.add(flatEl("coat_tail", coatTailPts, identity.outfitPalette.baseHex, identity.outfitPalette.shadowHex))
        inks.add(inkEl("coat_tail", coatTailPts, width = 0.0048f, closed = true))

        val beltPts = listOf(pt(-coatWidth * 0.78f, 0.292f), pt(coatWidth * 0.78f, 0.292f), pt(coatWidth * 0.78f, 0.314f), pt(-coatWidth * 0.78f, 0.314f))
        flats.add(flatEl("waist", beltPts, identity.accentPalette.baseHex))
        inks.add(inkEl("waist", beltPts, width = 0.0038f, closed = true))

        // Arms + hands with articulated fingers
        val armSpread = if (view == CharacterTurnaroundView.SIDE) 0.03f else coatWidth + 0.015f
        val leftArm = listOf(pt(-coatWidth * 0.88f, 0.115f), pt(-armSpread - 0.016f, 0.24f), pt(-armSpread - 0.004f, 0.355f))
        val rightArm = listOf(pt(coatWidth * 0.88f, 0.115f), pt(armSpread + 0.024f, 0.22f), pt(armSpread + 0.040f, 0.305f))
        flats.add(flatEl("arm_left", leftArm + listOf(pt(-armSpread + 0.022f, 0.355f), pt(-coatWidth * 0.58f, 0.14f)), identity.outfitPalette.baseHex))
        inks.add(inkEl("arm_left", leftArm, width = 0.0046f))
        flats.add(flatEl("arm_right", rightArm + listOf(pt(armSpread + 0.012f, 0.315f), pt(coatWidth * 0.58f, 0.14f)), identity.outfitPalette.baseHex))
        inks.add(inkEl("arm_right", rightArm, width = 0.0046f))

        // Left open hand + fingers
        val lHandX = -armSpread + 0.009f
        val lHandY = 0.366f
        val lHand = AnimeConstructionGuideEngine.cubicEllipsePoints(sx(lHandX), sy(lHandY), 0.014f * scale, 0.018f * scale)
        flats.add(flatEl("hand_left", lHand, identity.skinPalette.baseHex))
        inks.add(inkEl("hand_left", lHand, width = 0.003f, closed = true))
        for (fi in -1..2) {
            val fx = lHandX + fi * 0.0055f
            inks.add(inkEl("hand_left", listOf(pt(fx, lHandY + 0.010f, 0.7f), pt(fx + fi * 0.0012f, lHandY + 0.026f, 0.35f)), width = 0.0022f, label = "finger_l_${fi + 1}"))
        }
        // Right gripping hand + wrapped knuckles on katana hilt
        val rHandX = armSpread + 0.025f
        val rHandY = 0.305f
        val rHand = AnimeConstructionGuideEngine.cubicEllipsePoints(sx(rHandX), sy(rHandY), 0.015f * scale, 0.017f * scale)
        flats.add(flatEl("hand_right", rHand, identity.skinPalette.baseHex))
        inks.add(inkEl("hand_right", rHand, width = 0.0032f, closed = true))
        for (fi in 0..2) {
            val fy = rHandY - 0.007f + fi * 0.0065f
            inks.add(inkEl("hand_right", listOf(pt(rHandX - 0.008f, fy, 0.55f), pt(rHandX + 0.009f, fy + 0.002f, 0.75f)), width = 0.002f, label = "finger_r_$fi"))
        }

        // Legs + boots
        val legX = if (view == CharacterTurnaroundView.SIDE) 0.012f else 0.042f
        val lLeg = listOf(pt(-legX - 0.028f, 0.32f), pt(-legX + 0.022f, 0.32f), pt(-legX + 0.016f, 0.54f), pt(-legX - 0.036f, 0.54f))
        val rLeg = listOf(pt(legX - 0.022f, 0.32f), pt(legX + 0.028f, 0.32f), pt(legX + 0.036f, 0.54f), pt(legX - 0.016f, 0.54f))
        flats.add(flatEl("leg_left", lLeg, identity.outfitPalette.baseHex))
        flats.add(flatEl("leg_right", rLeg, identity.outfitPalette.baseHex))
        val lBoot = listOf(pt(-legX - 0.038f, 0.535f), pt(-legX + 0.018f, 0.535f), pt(-legX + 0.028f, 0.67f), pt(-legX - 0.056f, 0.67f))
        val rBoot = listOf(pt(legX - 0.018f, 0.535f), pt(legX + 0.038f, 0.535f), pt(legX + 0.056f, 0.67f), pt(legX - 0.028f, 0.67f))
        flats.add(flatEl("boot_left", lBoot, "#12131A", "#2C2E3C"))
        flats.add(flatEl("boot_right", rBoot, "#12131A", "#2C2E3C"))
        inks.add(inkEl("boot_left", lBoot, width = 0.0046f, closed = true))
        inks.add(inkEl("boot_right", rBoot, width = 0.0046f, closed = true))

        // Curved steel katana with crimson hilt wrap
        val katanaBlade = listOf(
            pt(armSpread + 0.034f, 0.285f, 0.95f),
            pt(armSpread + 0.14f, 0.16f, 1.05f, armSpread + 0.075f, 0.235f, armSpread + 0.12f, 0.185f),
            pt(armSpread + 0.23f, 0.03f, 0.45f, armSpread + 0.19f, 0.095f, armSpread + 0.22f, 0.048f),
        )
        inks.add(inkEl("weapon", katanaBlade, width = 0.0085f, colorArgb = 0xFFD9E4F2L, label = "katana_blade"))
        inks.add(inkEl("weapon", katanaBlade, width = 0.0028f, colorArgb = 0xFF1F2735L, label = "katana_edge"))
        inks.add(
            inkEl(
                "weapon",
                listOf(pt(armSpread + 0.008f, 0.32f, 1.0f), pt(armSpread + 0.042f, 0.28f, 1.0f)),
                width = 0.009f,
                colorArgb = col(identity.accentPalette.baseHex),
                label = "katana_hilt",
            )
        )

        // Facial features (skipped on back turnaround)
        if (!isBack) {
            val lEyeX = if (view == CharacterTurnaroundView.SIDE) 0.022f else -0.020f + yawShift * 0.55f
            val rEyeX = 0.020f + yawShift * 0.85f
            val eyeRy = 0.0115f * style.eyeScaleMultiplier
            val eyeRx = (if (view == CharacterTurnaroundView.SIDE) 0.0095f else 0.0125f) * style.eyeScaleMultiplier

            fun addAnimeEye(partId: String, ex: Float, flipLash: Boolean) {
                flats.add(flatEl(partId, AnimeConstructionGuideEngine.cubicEllipsePoints(sx(ex), sy(0.004f), eyeRx * scale, eyeRy * scale), "#FFFFFF"))
                flats.add(flatEl(partId, AnimeConstructionGuideEngine.cubicEllipsePoints(sx(ex), sy(0.005f), eyeRx * 0.64f * scale, eyeRy * 0.84f * scale), identity.eyePalette.baseHex, identity.eyePalette.shadowHex, GradientStyle.RADIAL))
                flats.add(flatEl(partId, AnimeConstructionGuideEngine.cubicEllipsePoints(sx(ex), sy(0.006f), eyeRx * 0.28f * scale, eyeRy * 0.42f * scale), "#0C1120", label = "${partId}_pupil"))
                highs.add(flatEl(partId, AnimeConstructionGuideEngine.cubicEllipsePoints(sx(ex - 0.004f), sy(0.0008f), 0.0038f * scale, 0.0042f * scale), "#FFFFFF", label = "${partId}_catchlight"))
                highs.add(flatEl(partId, AnimeConstructionGuideEngine.cubicEllipsePoints(sx(ex + 0.0035f), sy(0.0092f), 0.0020f * scale, 0.0020f * scale), identity.eyePalette.highlightHex, opacity = 0.88f, label = "${partId}_sub_catchlight"))
                val lashPts = if (!flipLash) {
                    listOf(pt(ex - eyeRx, 0.001f, 0.55f), pt(ex, -eyeRy * 0.78f, 1.3f), pt(ex + eyeRx, 0.003f, 0.65f))
                } else {
                    listOf(pt(ex - eyeRx, 0.003f, 0.65f), pt(ex, -eyeRy * 0.78f, 1.3f), pt(ex + eyeRx, 0.001f, 0.55f))
                }
                inks.add(inkEl(partId, lashPts, width = 0.0050f))
                inks.add(inkEl(partId, listOf(pt(ex - eyeRx * 0.6f, eyeRy * 0.78f, 0.35f), pt(ex, eyeRy * 0.92f, 0.55f), pt(ex + eyeRx * 0.6f, eyeRy * 0.76f, 0.35f)), width = 0.0022f, label = "${partId}_lower_lash"))
            }

            addAnimeEye("eye_left", lEyeX, flipLash = false)
            inks.add(inkEl("brows", listOf(pt(lEyeX - 0.014f, -0.012f, 0.5f), pt(lEyeX + 0.012f, -0.008f, 0.95f)), width = 0.0034f, label = "brow_left"))

            if (view != CharacterTurnaroundView.SIDE) {
                addAnimeEye("eye_right", rEyeX, flipLash = true)
                inks.add(inkEl("brows", listOf(pt(rEyeX - 0.012f, -0.008f, 0.95f), pt(rEyeX + 0.014f, -0.012f, 0.5f)), width = 0.0034f, label = "brow_right"))
            }

            inks.add(inkEl("nose", listOf(pt(yawShift * 0.8f, 0.017f, 0.35f), pt(yawShift * 0.8f + 0.003f, 0.024f, 0.72f)), width = 0.0022f))
            inks.add(inkEl("mouth", listOf(pt(-0.012f + yawShift * 0.7f, 0.036f, 0.45f), pt(yawShift * 0.7f, 0.038f, 0.9f), pt(0.014f + yawShift * 0.7f, 0.035f, 0.45f)), width = 0.0026f))
        }

        if (!isBack) {
            // Front spiky silver hair bangs + cheek-framing side locks (cubic Bézier swept locks)
            val bangs = listOf(
                pt(-0.056f, -0.018f, 0.8f, -0.048f, -0.058f, -0.036f, 0.01f),
                pt(-0.028f, -0.006f, 0.4f),
                pt(-0.018f, -0.036f, 0.8f),
                pt(-0.004f, -0.004f, 0.4f),
                pt(0.014f, -0.034f, 0.85f),
                pt(0.032f, -0.002f, 0.4f),
                pt(0.056f, -0.022f, 0.8f, 0.046f, -0.056f, 0.038f, -0.072f),
                pt(0f, -0.078f, 0.95f, 0.028f, -0.082f, -0.028f, -0.082f),
            )
            val lSideLock = listOf(pt(-0.058f, -0.018f, 0.85f), pt(-0.046f, 0.048f, 0.7f, -0.054f, 0.016f, -0.044f, 0.038f), pt(-0.036f, 0.072f, 0.25f))
            val rSideLock = listOf(pt(0.058f, -0.018f, 0.85f), pt(0.046f, 0.048f, 0.7f, 0.054f, 0.016f, 0.044f, 0.038f), pt(0.036f, 0.072f, 0.25f))
            flats.add(flatEl("hair_bangs", bangs, identity.hairPalette.baseHex, identity.hairPalette.shadowHex))
            inks.add(inkEl("hair_bangs", bangs, width = 0.0042f, closed = true))
            inks.add(inkEl("hair_side", lSideLock, width = 0.0036f, label = "hair_side_left"))
            inks.add(inkEl("hair_side", rSideLock, width = 0.0036f, label = "hair_side_right"))
        } else {
            // Back view: layered rear hair crown & tapered nape strands (no front bangs)
            val rearCrown = listOf(
                pt(-0.068f, -0.010f, 0.85f, -0.064f, -0.052f, -0.040f, -0.084f),
                pt(0f, -0.086f, 0.95f, -0.024f, -0.088f, 0.024f, -0.088f),
                pt(0.068f, -0.010f, 0.85f, 0.040f, -0.084f, 0.064f, -0.052f),
                pt(0.056f, 0.052f, 0.75f),
                pt(0.030f, 0.036f, 0.55f),
                pt(0.018f, 0.068f, 0.75f),
                pt(0f, 0.042f, 0.55f),
                pt(-0.020f, 0.068f, 0.75f),
                pt(-0.032f, 0.036f, 0.55f),
                pt(-0.056f, 0.052f, 0.75f),
            )
            flats.add(flatEl("hair_back", rearCrown, identity.hairPalette.baseHex, identity.hairPalette.shadowHex, label = "hair_rear_crown"))
            inks.add(inkEl("hair_back", rearCrown, width = 0.0044f, closed = true, label = "hair_rear_crown_ink"))
            inks.add(inkEl("hair_back", listOf(pt(-0.026f, -0.052f, 0.45f), pt(-0.034f, 0.008f, 0.75f), pt(-0.024f, 0.056f, 0.35f)), width = 0.0028f, label = "hair_back_strand_left"))
            inks.add(inkEl("hair_back", listOf(pt(0.0f, -0.062f, 0.5f), pt(0.002f, 0.004f, 0.8f), pt(-0.002f, 0.042f, 0.35f)), width = 0.0028f, label = "hair_back_strand_center"))
            inks.add(inkEl("hair_back", listOf(pt(0.026f, -0.052f, 0.45f), pt(0.034f, 0.008f, 0.75f), pt(0.024f, 0.056f, 0.35f)), width = 0.0028f, label = "hair_back_strand_right"))
        }

        // Clothing folds & crimson hem accent
        inks.add(inkEl("coat_tail", listOf(pt(-coatWidth * 0.42f, 0.31f, 0.4f), pt(-coatWidth * 0.62f, 0.455f, 0.75f)), width = 0.0028f, label = "coat_fold_left"))
        inks.add(inkEl("coat_tail", listOf(pt(coatWidth * 0.42f, 0.31f, 0.4f), pt(coatWidth * 0.62f, 0.455f, 0.75f)), width = 0.0028f, label = "coat_fold_right"))
        inks.add(inkEl("torso", listOf(pt(-coatWidth * 0.22f, 0.125f, 0.35f), pt(-coatWidth * 0.08f, 0.21f, 0.75f), pt(-coatWidth * 0.14f, 0.29f, 0.4f)), width = 0.0026f, label = "torso_fold_1"))
        inks.add(inkEl("coat_tail", listOf(pt(-coatWidth * 1.15f, 0.486f, 0.85f), pt(0f, 0.436f, 0.9f), pt(coatWidth * 1.15f, 0.486f, 0.85f)), width = 0.0042f, colorArgb = col(identity.accentPalette.baseHex), label = "coat_crimson_trim"))

        // Multi-part cel shadows, ambient occlusion & rim highlights
        shades.add(flatEl("neck", listOf(pt(-0.019f, 0.048f), pt(0.019f, 0.048f), pt(0.020f, 0.072f), pt(-0.016f, 0.068f)), identity.skinPalette.shadowHex, opacity = style.shadowOpacity * 0.78f, label = "neck_ao_shadow"))
        if (!isBack) {
            shades.add(flatEl("head", listOf(pt(0.010f, -0.022f), pt(0.046f, -0.008f), pt(0.036f, 0.032f), pt(0.008f, 0.048f)), identity.skinPalette.shadowHex, opacity = style.shadowOpacity * 0.42f, label = "face_cel_shadow"))
        }
        shades.add(flatEl("torso", listOf(pt(0.01f, 0.11f), pt(coatWidth, 0.11f), pt(coatWidth * 0.72f, 0.30f), pt(0.005f, 0.30f)), identity.outfitPalette.shadowHex, opacity = style.shadowOpacity * 0.58f, label = "torso_cel_shadow"))
        shades.add(flatEl("coat_tail", listOf(pt(0.006f, 0.30f), pt(coatWidth * 0.74f, 0.30f), pt(coatWidth * 1.14f, 0.49f), pt(0.0f, 0.445f)), identity.outfitPalette.shadowHex, opacity = style.shadowOpacity * 0.55f, label = "coat_tail_cel_shadow"))
        shades.add(flatEl("hair_bangs", listOf(pt(0.0f, -0.035f), pt(0.056f, -0.022f), pt(0.044f, -0.062f), pt(0.014f, -0.048f)), identity.hairPalette.shadowHex, opacity = style.shadowOpacity * 0.48f, label = "hair_cel_shadow"))
        shades.add(flatEl("leg_right", listOf(pt(legX - 0.005f, 0.32f), pt(legX + 0.028f, 0.32f), pt(legX + 0.034f, 0.54f), pt(legX + 0.002f, 0.54f)), identity.outfitPalette.shadowHex, opacity = style.shadowOpacity * 0.50f, label = "leg_r_cel_shadow"))

        highs.add(
            StrokeElement(
                id = "${cid}_${view.name.lowercase()}_rim_hair",
                points = listOf(pt(-0.048f, -0.052f, 0.35f), pt(-0.012f, -0.068f, 1.0f), pt(0.036f, -0.056f, 0.35f)),
                colorArgb = col(identity.hairPalette.highlightHex),
                strokeWidthNorm = 0.0055f * scale,
                opacity = style.rimLightOpacity,
                brushStyle = BrushStyle.GLOW,
                tapered = true,
                label = "hair_rim_highlight",
                characterId = cid,
                partId = "hair_bangs",
                creationSource = src,
                createdAtMs = now,
            )
        )
        highs.add(
            StrokeElement(
                id = "${cid}_${view.name.lowercase()}_rim_coat",
                points = listOf(pt(-coatWidth * 0.96f, 0.115f, 0.35f), pt(-coatWidth * 0.86f, 0.28f, 0.85f), pt(-coatWidth * 1.12f, 0.47f, 0.35f)),
                colorArgb = col(identity.accentPalette.highlightHex),
                strokeWidthNorm = 0.0038f * scale,
                opacity = style.rimLightOpacity * 0.65f,
                brushStyle = BrushStyle.GLOW,
                tapered = true,
                label = "coat_rim_highlight",
                characterId = cid,
                partId = "torso",
                creationSource = src,
                createdAtMs = now,
            )
        )
        highs.add(
            StrokeElement(
                id = "${cid}_${view.name.lowercase()}_rim_blade",
                points = listOf(pt(armSpread + 0.08f, 0.22f, 0.3f), pt(armSpread + 0.18f, 0.10f, 1.0f), pt(armSpread + 0.225f, 0.04f, 0.3f)),
                colorArgb = 0xFFFFFFFFL,
                strokeWidthNorm = 0.0035f * scale,
                opacity = 0.85f,
                brushStyle = BrushStyle.GLOW,
                tapered = true,
                label = "katana_specular_glint",
                characterId = cid,
                partId = "weapon",
                creationSource = src,
                createdAtMs = now,
            )
        )

        val layers = mutableListOf(
            LayerData(name = "Background", frames = listOf(FrameData(elements = bgEls))),
            LayerData(name = "Character Base Colors", frames = listOf(FrameData(elements = flats))),
            LayerData(name = "Character Shading", blendMode = LayerBlendMode.MULTIPLY, clipToLayerBelow = true, frames = listOf(FrameData(elements = shades))),
            LayerData(name = "Character Line Art", frames = listOf(FrameData(elements = inks))),
            LayerData(name = "Highlights & Rim Light", blendMode = LayerBlendMode.SCREEN, frames = listOf(FrameData(elements = highs))),
        )
        if (guideEls.isNotEmpty()) {
            layers.add(LayerData(name = "Construction Guides", isVisible = guidesVisible, opacity = 0.45f, frames = listOf(FrameData(elements = guideEls))))
        }

        return ProjectData(
            title = title,
            fps = 12,
            frameCount = 1,
            aspectRatio = 1f,
            backgroundColorArgb = 0xFF1E2438L,
            showGrid = false,
            layers = layers,
            characters = listOf(identity),
        )
    }

    /**
     * TEST B: Character Model Sheet featuring Front, 3/4, Side, and Back turnaround views
     * sharing one persistent [CharacterIdentity].
     */
    fun buildCharacterModelSheet(
        identity: CharacterIdentity = defaultSilverWarriorIdentity(),
    ): ProjectData {
        val views = listOf(
            CharacterTurnaroundView.FRONT to 0.14f,
            CharacterTurnaroundView.THREE_QUARTER to 0.38f,
            CharacterTurnaroundView.SIDE to 0.62f,
            CharacterTurnaroundView.BACK to 0.86f,
        )
        val baseLayerEls = mutableListOf<StrokeElement>()
        val lineLayerEls = mutableListOf<StrokeElement>()
        val guideLayerEls = mutableListOf<StrokeElement>()
        val labelEls = mutableListOf<StrokeElement>()

        views.forEach { (view, cx) ->
            val p = buildAnimeWarriorProject(identity, view = view, centerX = cx, headY = 0.25f, scale = 0.68f, includeGuides = true, guidesVisible = false)
            p.layers.firstOrNull { it.name == "Character Base Colors" }?.frames?.firstOrNull()?.elements?.let { baseLayerEls.addAll(it) }
            p.layers.firstOrNull { it.name == "Character Line Art" }?.frames?.firstOrNull()?.elements?.let { lineLayerEls.addAll(it) }
            p.layers.firstOrNull { it.name == "Construction Guides" }?.frames?.firstOrNull()?.elements?.let { guideLayerEls.addAll(it) }
            labelEls.add(
                StrokeElement(
                    id = "sheet_label_${view.name.lowercase()}",
                    points = listOf(NormalizedPoint(cx, 0.80f)),
                    colorArgb = 0xFF1F2433L,
                    textContent = view.label,
                    textSizeNorm = 0.042f,
                    label = "label_${view.name.lowercase()}",
                    creationSource = "model_sheet",
                )
            )
        }

        // Horizontal alignment proportion guide lines across all 4 turnaround views
        listOf(0.21f, 0.32f, 0.46f, 0.71f).forEachIndexed { idx, y ->
            guideLayerEls.add(
                StrokeElement(
                    id = "sheet_align_$idx",
                    points = listOf(NormalizedPoint(0.04f, y), NormalizedPoint(0.96f, y)),
                    colorArgb = 0xFF38BDF8L,
                    strokeWidthNorm = 0.002f,
                    opacity = 0.35f,
                    poseRole = AnimeConstructionGuideEngine.GUIDE_ROLE,
                    creationSource = AnimeConstructionGuideEngine.CONSTRUCTION_SOURCE,
                )
            )
        }

        return ProjectData(
            title = "${identity.name} — Model Sheet",
            fps = 12,
            frameCount = 1,
            aspectRatio = 1.6f,
            backgroundColorArgb = 0xFFF5F6FAL,
            showGrid = false,
            layers = listOf(
                LayerData(name = "Model Sheet Base Colors", frames = listOf(FrameData(elements = baseLayerEls))),
                LayerData(name = "Model Sheet Line Art", frames = listOf(FrameData(elements = lineLayerEls))),
                LayerData(name = "Model Sheet Labels", frames = listOf(FrameData(elements = labelEls))),
                LayerData(name = "Construction Guides", isVisible = false, frames = listOf(FrameData(elements = guideLayerEls))),
            ),
            characters = listOf(identity),
        )
    }

    /**
     * Renders a connected, filled anime silhouette (head, hair tuft, coat torso, scarf, tapered
     * limbs, boots) from an evaluated [SkeletonData] pose so walk & fight benchmarks display
     * readable character forms rather than bare stick lines.
     */
    internal fun renderCharacterSilhouetteForPose(
        sk: SkeletonData,
        frameIndex: Int,
        prefix: String,
        bodyColor: Long,
        accentColor: Long,
        hairColor: Long,
        skinColor: Long,
    ): List<StrokeElement> {
        val wp = SkeletonEngine.evaluateWorldPoses(SkeletonEngine.evaluateSkeletonAtFrame(sk, frameIndex))
        val els = mutableListOf<StrokeElement>()
        val cid = sk.characterId ?: prefix

        fun boneWidth(id: String): Float = when {
            id.contains("spine") || id.contains("torso") -> 0.040f
            id.contains("hip") -> 0.034f
            id.contains("thigh") -> 0.022f
            id.contains("shin") -> 0.016f
            id.contains("upper_arm") -> 0.016f
            id.contains("forearm") -> 0.013f
            id.contains("foot") -> 0.018f
            else -> 0.014f
        }

        fun boneColor(id: String): Long = when {
            id.contains("upper_arm") || id.contains("forearm") -> accentColor
            id.contains("foot") -> 0xFF141620L
            else -> bodyColor
        }

        // Draw limbs back-to-front so head and torso read cleanly
        val order = wp.values.sortedBy { bp ->
            when {
                bp.boneId.startsWith("l_") -> 0
                bp.boneId.contains("thigh") || bp.boneId.contains("shin") || bp.boneId.contains("foot") -> 1
                bp.boneId.contains("hip") || bp.boneId.contains("spine") -> 2
                bp.boneId.contains("head") -> 4
                else -> 3
            }
        }
        order.forEach { bp ->
            if (bp.boneId.contains("head")) {
                val hx = ((bp.startX + bp.endX) * 0.5f).coerceIn(0.05f, 0.95f)
                val hy = ((bp.startY + bp.endY) * 0.5f).coerceIn(0.05f, 0.95f)
                val headR = (bp.length * 0.62f).coerceIn(0.025f, 0.055f)
                val headPts = AnimeConstructionGuideEngine.cubicEllipsePoints(hx, hy, headR, headR * 1.12f)
                val hairPts = AnimeConstructionGuideEngine.cubicEllipsePoints(hx - headR * 0.08f, hy - headR * 0.35f, headR * 1.16f, headR * 0.85f)
                els.add(
                    StrokeElement(
                        id = "${prefix}_head_skin_f$frameIndex",
                        points = headPts,
                        colorArgb = skinColor,
                        fillColorArgb = skinColor,
                        shapeFilled = true,
                        isClosedPath = true,
                        brushStyle = BrushStyle.GOUACHE,
                        characterId = cid,
                        partId = "head",
                        creationSource = "ai_artist",
                    )
                )
                els.add(
                    StrokeElement(
                        id = "${prefix}_hair_f$frameIndex",
                        points = hairPts,
                        colorArgb = hairColor,
                        fillColorArgb = hairColor,
                        shapeFilled = true,
                        isClosedPath = true,
                        brushStyle = BrushStyle.GOUACHE,
                        characterId = cid,
                        partId = "hair_bangs",
                        creationSource = "ai_artist",
                    )
                )
            } else {
                els.add(
                    StrokeElement(
                        id = "${prefix}_${bp.boneId}_f$frameIndex",
                        points = listOf(
                            NormalizedPoint(bp.startX.coerceIn(0.03f, 0.97f), bp.startY.coerceIn(0.03f, 0.97f), 0.95f),
                            NormalizedPoint(bp.endX.coerceIn(0.03f, 0.97f), bp.endY.coerceIn(0.03f, 0.97f), 0.78f),
                        ),
                        colorArgb = boneColor(bp.boneId),
                        strokeWidthNorm = boneWidth(bp.boneId),
                        brushStyle = BrushStyle.G_PEN,
                        tapered = true,
                        characterId = cid,
                        partId = bp.boneId,
                        creationSource = "ai_artist",
                    )
                )
            }
        }
        // Bridge left/right shoulder roots and left/right hip roots so limbs stay visually attached
        val upperArms = wp.values.filter { it.boneId.contains("upper_arm") }
        if (upperArms.size == 2) {
            els.add(
                0,
                StrokeElement(
                    id = "${prefix}_shoulder_bridge_f$frameIndex",
                    points = listOf(
                        NormalizedPoint(upperArms[0].startX.coerceIn(0.03f, 0.97f), upperArms[0].startY.coerceIn(0.03f, 0.97f), 0.9f),
                        NormalizedPoint(upperArms[1].startX.coerceIn(0.03f, 0.97f), upperArms[1].startY.coerceIn(0.03f, 0.97f), 0.9f),
                    ),
                    colorArgb = bodyColor,
                    strokeWidthNorm = 0.022f,
                    brushStyle = BrushStyle.G_PEN,
                    tapered = false,
                    characterId = cid,
                    partId = "shoulders",
                    creationSource = "ai_artist",
                ),
            )
        }
        val thighs = wp.values.filter { it.boneId.contains("thigh") }
        if (thighs.size == 2) {
            els.add(
                0,
                StrokeElement(
                    id = "${prefix}_hip_bridge_f$frameIndex",
                    points = listOf(
                        NormalizedPoint(thighs[0].startX.coerceIn(0.03f, 0.97f), thighs[0].startY.coerceIn(0.03f, 0.97f), 0.9f),
                        NormalizedPoint(thighs[1].startX.coerceIn(0.03f, 0.97f), thighs[1].startY.coerceIn(0.03f, 0.97f), 0.9f),
                    ),
                    colorArgb = bodyColor,
                    strokeWidthNorm = 0.024f,
                    brushStyle = BrushStyle.G_PEN,
                    tapered = false,
                    characterId = cid,
                    partId = "pelvis",
                    creationSource = "ai_artist",
                ),
            )
        }
        return els
    }

    /**
     * TEST C: Complete looping walk cycle project powered by [SkeletonEngine] + [MotionAnalysisEngine],
     * rendering a connected anime character silhouette deformed by the skeleton rig.
     */
    fun buildLoopingWalkCycleProject(frameCount: Int = 12): ProjectData {
        val baseSk = RigWeightBrushEngine.createHumanoidRig(name = "Warrior Walk Rig", hipX = 0.50f, hipY = 0.50f)
            .copy(characterId = "char_silver_warrior")
        val clip = MotionAnalysisEngine.createWalkCycleClip(name = "Loop Walk", startFrame = 0, frameCount = frameCount, fps = 12, skeletonId = baseSk.id, characterId = "char_silver_warrior")
        val keys = MotionAnalysisEngine.generateWalkCyclePoseKeyframes(baseSk, startFrame = 0, frameCount = frameCount)
        val sk = baseSk.copy(poseKeyframes = keys)

        val frames = List(frameCount) { fi ->
            FrameData(
                elements = renderCharacterSilhouetteForPose(
                    sk = sk,
                    frameIndex = fi,
                    prefix = "walk",
                    bodyColor = 0xFF1B1D26L,
                    accentColor = 0xFFD62839L,
                    hairColor = 0xFFDCE3EEL,
                    skinColor = 0xFFF8DEC9L,
                )
            )
        }

        return ProjectData(
            title = "Looping Walk Cycle",
            fps = 12,
            frameCount = frameCount,
            aspectRatio = 1f,
            backgroundColorArgb = 0xFFF3F5F9L,
            layers = listOf(LayerData(name = "Walk Character", frames = frames)),
            skeletons = listOf(sk),
            animationClips = listOf(clip),
            characters = listOf(defaultSilverWarriorIdentity()),
        )
    }

    /**
     * TEST D: Two-character fighting sequence across all 7 beats:
     * Stance → Anticipation → Attack (punch/kick) → Impact → Reaction (dodge/recoil) → Recovery → Stance.
     */
    fun buildTwoCharacterFightProject(frameCount: Int = 14): ProjectData {
        val atkBase = RigWeightBrushEngine.createHumanoidRig(name = "Fighter A (Attacker)", hipX = 0.36f, hipY = 0.50f).copy(characterId = "char_attacker")
        val defBase = RigWeightBrushEngine.createHumanoidRig(name = "Fighter B (Defender)", hipX = 0.64f, hipY = 0.50f).copy(characterId = "char_defender")
        val atkKeys = MotionAnalysisEngine.generateFightSequencePoseKeyframes(atkBase, 0, frameCount, isAttacker = true, facingDir = 1f)
        val defKeys = MotionAnalysisEngine.generateFightSequencePoseKeyframes(defBase, 0, frameCount, isAttacker = false, facingDir = 1f)
        val atkSk = atkBase.copy(poseKeyframes = atkKeys)
        val defSk = defBase.copy(poseKeyframes = defKeys)
        val clip = MotionAnalysisEngine.createFightSequenceClip("Katana Clash", 0, frameCount, 12, atkSk.id, "char_attacker")

        val atkFrames = List(frameCount) { fi ->
            FrameData(
                elements = renderCharacterSilhouetteForPose(
                    sk = atkSk, frameIndex = fi, prefix = "atk",
                    bodyColor = 0xFF1F3B63L, accentColor = 0xFF38BDF8L, hairColor = 0xFFDCE3EEL, skinColor = 0xFFF8DEC9L,
                )
            )
        }
        val defFrames = List(frameCount) { fi ->
            FrameData(
                elements = renderCharacterSilhouetteForPose(
                    sk = defSk, frameIndex = fi, prefix = "def",
                    bodyColor = 0xFF3D2234L, accentColor = 0xFFFF5C77L, hairColor = 0xFF282B3CL, skinColor = 0xFFF2D4C0L,
                )
            )
        }

        val attackFrame = kotlin.math.round(MotionAnalysisEngine.FightBeat.ATTACK.fraction * (frameCount - 1)).toInt()
        val impactFrame = kotlin.math.round(MotionAnalysisEngine.FightBeat.IMPACT.fraction * (frameCount - 1)).toInt()
        val fxFrames = List(frameCount) { fi ->
            when (fi) {
                attackFrame -> FrameData(
                    elements = listOf(
                        StrokeElement(
                            id = "fight_slash_arc",
                            points = listOf(
                                NormalizedPoint(0.36f, 0.30f, 0.25f),
                                NormalizedPoint(0.50f, 0.36f, 1.15f),
                                NormalizedPoint(0.56f, 0.48f, 0.25f),
                            ),
                            colorArgb = 0xFF7DD3FCL,
                            strokeWidthNorm = 0.016f,
                            brushStyle = BrushStyle.GLOW,
                            tapered = true,
                            label = "slash_arc",
                            creationSource = "ai_artist",
                        )
                    )
                )
                impactFrame -> FrameData(
                    elements = listOf(
                        StrokeElement(
                            id = "fight_impact_flash",
                            points = listOf(NormalizedPoint(0.45f, 0.34f), NormalizedPoint(0.58f, 0.48f)),
                            colorArgb = 0xFFFFD166L,
                            shapeKind = ShapeKind.STAR,
                            shapeFilled = true,
                            brushStyle = BrushStyle.GLOW,
                            label = "impact_spark",
                            creationSource = "ai_artist",
                        ),
                        StrokeElement(
                            id = "fight_impact_ring",
                            points = AnimeConstructionGuideEngine.cubicEllipsePoints(0.515f, 0.41f, 0.075f, 0.095f),
                            colorArgb = 0xFFFFFFFFL,
                            strokeWidthNorm = 0.006f,
                            isClosedPath = true,
                            brushStyle = BrushStyle.GLOW,
                            label = "impact_shockwave",
                            creationSource = "ai_artist",
                        ),
                    )
                )
                else -> FrameData()
            }
        }

        return ProjectData(
            title = "Two-Character Fight Sequence",
            fps = 12,
            frameCount = frameCount,
            aspectRatio = 1.6f,
            backgroundColorArgb = 0xFF1A1E2EL,
            layers = listOf(
                LayerData(name = "Attacker", frames = atkFrames),
                LayerData(name = "Defender", frames = defFrames),
                LayerData(name = "Impact FX", blendMode = LayerBlendMode.ADD, frames = fxFrames),
            ),
            skeletons = listOf(atkSk, defSk),
            animationClips = listOf(clip),
        )
    }

    /**
     * TEST E: Detailed rainy Japanese night street background with distinct FG/MG/BG depth layers,
     * one-point perspective buildings, glowing neon signs, wet pavement reflections, and rain streaks.
     */
    fun buildRainyTokyoStreetBackground(): ProjectData {
        val src = "ai_artist"
        fun rect(id: String, x1: Float, y1: Float, x2: Float, y2: Float, col: Long, gradEnd: Long? = null, alpha: Float = 1f) =
            StrokeElement(
                id = id,
                points = listOf(NormalizedPoint(x1, y1), NormalizedPoint(x2, y2)),
                colorArgb = col,
                gradientEndColorArgb = gradEnd,
                gradientStyle = if (gradEnd != null) GradientStyle.LINEAR else GradientStyle.NONE,
                shapeKind = ShapeKind.RECT,
                shapeFilled = true,
                opacity = alpha,
                label = id,
                creationSource = src,
            )

        val bg = listOf(
            rect("night_sky", 0.01f, 0.01f, 0.99f, 0.62f, 0xFF0A1026L, 0xFF28204AL),
            rect("horizon_mist", 0.32f, 0.44f, 0.68f, 0.60f, 0xFF3D2E5CL, 0xFF0A1026L, alpha = 0.50f),
            rect("distant_tower_l", 0.36f, 0.22f, 0.48f, 0.56f, 0xFF161D38L),
            rect("distant_tower_r", 0.52f, 0.18f, 0.64f, 0.56f, 0xFF121830L),
            rect("distant_window_1", 0.40f, 0.28f, 0.42f, 0.30f, 0xFFFFD180L, alpha = 0.65f),
            rect("distant_window_2", 0.44f, 0.34f, 0.46f, 0.36f, 0xFF8BE9FDL, alpha = 0.60f),
            rect("distant_window_3", 0.56f, 0.24f, 0.58f, 0.26f, 0xFFFFD180L, alpha = 0.70f),
            rect("distant_window_4", 0.59f, 0.36f, 0.61f, 0.38f, 0xFFFF79C6L, alpha = 0.55f),
            rect("wet_street_base", 0.01f, 0.56f, 0.99f, 0.99f, 0xFF121524L, 0xFF090B14L),
            rect("wet_road_centerline", 0.488f, 0.58f, 0.512f, 0.96f, 0xFF2B324EL, 0xFF121524L, alpha = 0.55f),
        )

        val mg = listOf(
            StrokeElement(
                id = "left_buildings",
                points = listOf(NormalizedPoint(0.01f, 0.08f), NormalizedPoint(0.36f, 0.38f), NormalizedPoint(0.36f, 0.56f), NormalizedPoint(0.01f, 0.86f)),
                colorArgb = 0xFF1B1F36L, fillColorArgb = 0xFF1B1F36L, shapeFilled = true, isClosedPath = true, label = "left_buildings", creationSource = src,
            ),
            StrokeElement(
                id = "right_buildings",
                points = listOf(NormalizedPoint(0.99f, 0.06f), NormalizedPoint(0.64f, 0.38f), NormalizedPoint(0.64f, 0.56f), NormalizedPoint(0.99f, 0.86f)),
                colorArgb = 0xFF171B30L, fillColorArgb = 0xFF171B30L, shapeFilled = true, isClosedPath = true, label = "right_buildings", creationSource = src,
            ),
            rect("left_awning", 0.14f, 0.54f, 0.34f, 0.58f, 0xFF3E1C2EL),
            rect("right_awning", 0.66f, 0.52f, 0.86f, 0.56f, 0xFF143542L),
            rect("left_win_a", 0.11f, 0.32f, 0.16f, 0.40f, 0xFFFFCF70L, alpha = 0.82f),
            rect("left_win_b", 0.11f, 0.44f, 0.16f, 0.51f, 0xFF4CC9F0L, alpha = 0.55f),
            rect("right_win_a", 0.84f, 0.28f, 0.89f, 0.36f, 0xFFFFCF70L, alpha = 0.78f),
            rect("neon_sign_ramen", 0.20f, 0.28f, 0.30f, 0.40f, 0xFFFF2E63L),
            rect("neon_sign_cyan", 0.69f, 0.24f, 0.79f, 0.36f, 0xFF08D9D6L),
            rect("lantern_warm", 0.28f, 0.44f, 0.33f, 0.49f, 0xFFFFBE55L),
            rect("wet_reflection_pink", 0.16f, 0.64f, 0.31f, 0.92f, 0xFFFF2E63L, 0xFF121524L, alpha = 0.34f),
            rect("wet_reflection_cyan", 0.68f, 0.62f, 0.84f, 0.92f, 0xFF08D9D6L, 0xFF121524L, alpha = 0.32f),
            rect("wet_reflection_lantern", 0.27f, 0.60f, 0.34f, 0.78f, 0xFFFFBE55L, 0xFF121524L, alpha = 0.26f),
            StrokeElement(
                id = "puddle_specular_l",
                points = AnimeConstructionGuideEngine.cubicEllipsePoints(0.24f, 0.80f, 0.10f, 0.022f),
                colorArgb = 0xFFFF88A8L, fillColorArgb = 0xFFFF88A8L, shapeFilled = true, isClosedPath = true, opacity = 0.28f, creationSource = src,
            ),
            StrokeElement(
                id = "puddle_specular_r",
                points = AnimeConstructionGuideEngine.cubicEllipsePoints(0.75f, 0.82f, 0.11f, 0.024f),
                colorArgb = 0xFF72EFEEL, fillColorArgb = 0xFF72EFEEL, shapeFilled = true, isClosedPath = true, opacity = 0.26f, creationSource = src,
            ),
        )

        val rain = (0 until 18).map { i ->
            val x = 0.06f + (i * 0.052f)
            val y = 0.04f + ((i * 37) % 100) / 145f
            StrokeElement(
                id = "rain_streak_$i",
                points = listOf(NormalizedPoint(x, y, 0.22f), NormalizedPoint((x - 0.032f).coerceIn(0.01f, 0.99f), (y + 0.15f).coerceIn(0.01f, 0.99f), 0.78f)),
                colorArgb = 0xFF9EDBFFL,
                strokeWidthNorm = 0.0026f,
                opacity = 0.45f,
                brushStyle = BrushStyle.RAIN_STREAK,
                tapered = true,
                creationSource = src,
            )
        }

        val fg = listOf(
            rect("power_pole_fg", 0.05f, 0.02f, 0.085f, 0.96f, 0xFF080A12L),
            rect("power_pole_crossbar", 0.02f, 0.11f, 0.15f, 0.128f, 0xFF0A0C16L),
            StrokeElement(
                id = "perspective_wire_1",
                points = listOf(NormalizedPoint(0.06f, 0.12f, 0.8f), NormalizedPoint(0.50f, 0.24f, 0.5f), NormalizedPoint(0.94f, 0.10f, 0.8f)),
                colorArgb = 0xFF090B13L, strokeWidthNorm = 0.003f, creationSource = src,
            ),
            StrokeElement(
                id = "perspective_wire_2",
                points = listOf(NormalizedPoint(0.11f, 0.12f, 0.75f), NormalizedPoint(0.52f, 0.28f, 0.45f), NormalizedPoint(0.96f, 0.14f, 0.75f)),
                colorArgb = 0xFF090B13L, strokeWidthNorm = 0.0024f, creationSource = src,
            ),
        )

        return ProjectData(
            title = "Rainy Tokyo Night Street",
            fps = 12,
            frameCount = 1,
            aspectRatio = 16f / 9f,
            backgroundColorArgb = 0xFF0A1026L,
            layers = listOf(
                LayerData(name = "BG Sky & Horizon", parallaxDepth = 0.25f, frames = listOf(FrameData(elements = bg))),
                LayerData(name = "MG Buildings & Neon", parallaxDepth = 0.7f, frames = listOf(FrameData(elements = mg))),
                LayerData(name = "FX Rain & Mist", blendMode = LayerBlendMode.SCREEN, parallaxDepth = 1.1f, frames = listOf(FrameData(elements = rain))),
                LayerData(name = "FG Pole & Wires", parallaxDepth = 1.35f, frames = listOf(FrameData(elements = fg))),
            ),
        )
    }
}
