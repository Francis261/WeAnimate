package com.example.engine

import com.example.data.model.BrushStyle
import com.example.data.model.GradientStyle
import com.example.engine.AssetDsl.asset
import com.example.engine.AssetDsl.bg
import com.example.engine.AssetDsl.line
import com.example.engine.AssetDsl.oval
import com.example.engine.AssetDsl.path
import com.example.engine.AssetDsl.rect
import com.example.engine.AssetDsl.star
import com.example.engine.AssetDsl.tri

internal object AssetLibraryPacksA {

    private const val INK = 0xFF1D1D28L
    private const val WHITE = 0xFFFFFFFFL

    val items: List<LibraryAssetItem> = listOf(
        // --- OBJECTS & PROPS ---
        asset("obj_sword", "Hero Sword", AssetCategory.OBJECTS, "weapon blade fantasy") {
            listOf(
                line(0.28f, 0.72f, 0.78f, 0.22f, 0xFFCFD8DCL, width = 0.085f),
                line(0.28f, 0.72f, 0.78f, 0.22f, WHITE, width = 0.025f, opacity = 0.85f),
                line(0.32f, 0.56f, 0.44f, 0.68f, 0xFFFFB703L, width = 0.065f),
                line(0.20f, 0.80f, 0.36f, 0.64f, 0xFF6D4C41L, width = 0.055f),
                oval(0.15f, 0.77f, 0.25f, 0.87f, 0xFFFFB703L),
                star(0.70f, 0.14f, 0.86f, 0.30f, 0xFFFFF59DL, opacity = 0.9f),
            )
        },
        asset("obj_shield", "Shield", AssetCategory.OBJECTS, "armor guard defense") {
            listOf(
                rect(0.24f, 0.18f, 0.76f, 0.64f, 0xFF1976D2L, gradEnd = 0xFF0D47A1L),
                tri(0.24f, 0.84f, 0.76f, 0.58f, 0xFF0D47A1L),
                rect(0.24f, 0.18f, 0.76f, 0.64f, 0xFFFFB703L, filled = false, width = 0.036f),
                line(0.50f, 0.22f, 0.50f, 0.76f, 0xFFFFD166L, width = 0.036f),
                line(0.28f, 0.44f, 0.72f, 0.44f, 0xFFFFD166L, width = 0.036f),
                star(0.41f, 0.35f, 0.59f, 0.53f, WHITE),
            )
        },
        asset("obj_crown", "Gold Crown", AssetCategory.OBJECTS, "royal king queen") {
            listOf(
                rect(0.18f, 0.56f, 0.82f, 0.78f, 0xFFFFB703L, gradEnd = 0xFFFB8500L),
                tri(0.18f, 0.28f, 0.44f, 0.60f, 0xFFFFD166L),
                tri(0.36f, 0.20f, 0.64f, 0.60f, 0xFFFFB703L),
                tri(0.56f, 0.28f, 0.82f, 0.60f, 0xFFFFD166L),
                oval(0.28f, 0.62f, 0.36f, 0.70f, 0xFFFF1F71L),
                oval(0.46f, 0.62f, 0.54f, 0.70f, 0xFF00D4FFL),
                oval(0.64f, 0.62f, 0.72f, 0.70f, 0xFF06D6A0L),
                oval(0.46f, 0.16f, 0.54f, 0.24f, 0xFFFFF59DL),
            )
        },
        asset("obj_potion", "Magic Potion", AssetCategory.OBJECTS, "flask bottle alchemy") {
            listOf(
                rect(0.41f, 0.16f, 0.59f, 0.26f, 0xFF8D6E63L),
                rect(0.43f, 0.25f, 0.57f, 0.42f, 0xFFE1F5FEL, opacity = 0.85f),
                oval(0.24f, 0.38f, 0.76f, 0.88f, 0xFFE1F5FEL, opacity = 0.85f),
                oval(0.28f, 0.48f, 0.72f, 0.84f, 0xFFFF1F71L, gradEnd = 0xFF7B2CBFL, gradStyle = GradientStyle.RADIAL),
                oval(0.38f, 0.54f, 0.46f, 0.62f, WHITE, opacity = 0.75f),
                oval(0.54f, 0.60f, 0.60f, 0.66f, 0xFFFFD166L, opacity = 0.9f),
                oval(0.24f, 0.38f, 0.76f, 0.88f, 0xFF455A64L, filled = false, width = 0.022f),
            )
        },
        asset("obj_gift", "Gift Box", AssetCategory.OBJECTS, "present birthday party") {
            listOf(
                rect(0.22f, 0.40f, 0.78f, 0.86f, 0xFFFF1F71L, gradEnd = 0xFFD81B60L),
                rect(0.18f, 0.30f, 0.82f, 0.44f, 0xFFFF4D8DL),
                rect(0.45f, 0.30f, 0.55f, 0.86f, 0xFFFFD166L),
                oval(0.30f, 0.16f, 0.50f, 0.32f, 0xFFFFD166L, filled = false, width = 0.04f),
                oval(0.50f, 0.16f, 0.70f, 0.32f, 0xFFFFD166L, filled = false, width = 0.04f),
            )
        },
        asset("obj_book", "Spell Book", AssetCategory.OBJECTS, "journal library magic") {
            listOf(
                rect(0.22f, 0.16f, 0.78f, 0.84f, 0xFF5E35B1L, gradEnd = 0xFF311B92L),
                rect(0.22f, 0.16f, 0.32f, 0.84f, 0xFF4527A0L),
                rect(0.28f, 0.76f, 0.76f, 0.82f, 0xFFFFF8E1L),
                star(0.42f, 0.34f, 0.68f, 0.60f, 0xFFFFD166L),
                line(0.38f, 0.66f, 0.68f, 0.66f, 0xFFFFD166L, width = 0.022f),
            )
        },
        asset("obj_key", "Golden Key", AssetCategory.OBJECTS, "lock treasure mystery") {
            listOf(
                line(0.42f, 0.50f, 0.84f, 0.50f, 0xFFFFB703L, width = 0.068f),
                line(0.70f, 0.50f, 0.70f, 0.64f, 0xFFFB8500L, width = 0.055f),
                line(0.80f, 0.50f, 0.80f, 0.60f, 0xFFFB8500L, width = 0.055f),
                oval(0.16f, 0.32f, 0.48f, 0.68f, 0xFFFFD166L),
                oval(0.25f, 0.41f, 0.39f, 0.59f, 0xFF282834L),
            )
        },
        asset("obj_ball", "Bounce Ball", AssetCategory.OBJECTS, "toy sport sphere") {
            listOf(
                oval(0.20f, 0.20f, 0.80f, 0.80f, 0xFFFF4D8DL, gradEnd = 0xFFB5179EL, gradStyle = GradientStyle.RADIAL),
                oval(0.32f, 0.30f, 0.48f, 0.42f, WHITE, opacity = 0.72f),
                oval(0.20f, 0.20f, 0.80f, 0.80f, INK, filled = false, width = 0.022f),
            )
        },
        asset("obj_trophy", "Trophy Cup", AssetCategory.OBJECTS, "win award gold") {
            listOf(
                oval(0.20f, 0.22f, 0.38f, 0.48f, 0xFFFFB703L, filled = false, width = 0.036f),
                oval(0.62f, 0.22f, 0.80f, 0.48f, 0xFFFFB703L, filled = false, width = 0.036f),
                oval(0.28f, 0.16f, 0.72f, 0.60f, 0xFFFFD166L, gradEnd = 0xFFFB8500L),
                rect(0.44f, 0.56f, 0.56f, 0.74f, 0xFFFB8500L),
                rect(0.30f, 0.74f, 0.70f, 0.86f, 0xFF5D4037L),
                star(0.42f, 0.28f, 0.58f, 0.44f, WHITE, opacity = 0.9f),
            )
        },
        asset("obj_lantern", "Camp Lantern", AssetCategory.OBJECTS, "light glow camp", darkPreview = true) {
            listOf(
                oval(0.24f, 0.24f, 0.76f, 0.76f, 0xFFFFD166L, opacity = 0.28f, gradEnd = 0x00FFD166L, gradStyle = GradientStyle.RADIAL),
                rect(0.34f, 0.28f, 0.66f, 0.72f, 0xFFFFF176L, gradEnd = 0xFFFF9800L),
                rect(0.30f, 0.20f, 0.70f, 0.30f, 0xFF37474FL),
                rect(0.30f, 0.70f, 0.70f, 0.80f, 0xFF37474FL),
                oval(0.38f, 0.08f, 0.62f, 0.24f, 0xFF78909CL, filled = false, width = 0.025f),
            )
        },

        // --- NATURE ---
        asset("nat_pine", "Pine Tree", AssetCategory.NATURE, "forest evergreen wood") {
            listOf(
                rect(0.43f, 0.68f, 0.57f, 0.90f, 0xFF6D4C41L),
                tri(0.18f, 0.40f, 0.82f, 0.74f, 0xFF1B5E20L),
                tri(0.23f, 0.26f, 0.77f, 0.58f, 0xFF2E7D32L),
                tri(0.29f, 0.12f, 0.71f, 0.42f, 0xFF43A047L),
            )
        },
        asset("nat_oak", "Oak Tree", AssetCategory.NATURE, "park leaf summer") {
            listOf(
                rect(0.43f, 0.58f, 0.57f, 0.90f, 0xFF795548L),
                oval(0.18f, 0.28f, 0.56f, 0.64f, 0xFF2E7D32L),
                oval(0.44f, 0.28f, 0.82f, 0.64f, 0xFF388E3CL),
                oval(0.28f, 0.12f, 0.72f, 0.54f, 0xFF66BB6AL),
                oval(0.36f, 0.20f, 0.52f, 0.34f, 0xFFA5D6A7L, opacity = 0.55f),
            )
        },
        asset("nat_cloud", "Fluffy Cloud", AssetCategory.NATURE, "sky soft white", darkPreview = true) {
            listOf(
                oval(0.14f, 0.44f, 0.46f, 0.74f, 0xFFE3F2FDL),
                oval(0.52f, 0.44f, 0.86f, 0.74f, 0xFFE3F2FDL),
                oval(0.28f, 0.24f, 0.68f, 0.66f, WHITE),
                rect(0.26f, 0.52f, 0.74f, 0.74f, WHITE),
            )
        },
        asset("nat_sun", "Bright Sun", AssetCategory.NATURE, "warm day sky glow") {
            listOf(
                oval(0.16f, 0.16f, 0.84f, 0.84f, 0xFFFFD166L, opacity = 0.35f, gradEnd = 0x00FFD166L, gradStyle = GradientStyle.RADIAL),
                star(0.12f, 0.12f, 0.88f, 0.88f, 0xFFFFB703L),
                oval(0.28f, 0.28f, 0.72f, 0.72f, 0xFFFFE600L, gradEnd = 0xFFFB8500L, gradStyle = GradientStyle.RADIAL),
            )
        },
        asset("nat_moon", "Crescent Moon", AssetCategory.NATURE, "night sleep stars", darkPreview = true) {
            listOf(
                oval(0.22f, 0.18f, 0.78f, 0.82f, 0xFFFFF59DL),
                oval(0.36f, 0.14f, 0.88f, 0.74f, 0xFF14141DL),
                star(0.64f, 0.22f, 0.80f, 0.38f, 0xFFFFD166L),
                star(0.74f, 0.46f, 0.86f, 0.58f, WHITE),
            )
        },
        asset("nat_mountain", "Snow Peak", AssetCategory.NATURE, "hill alpine landscape") {
            listOf(
                tri(0.08f, 0.24f, 0.68f, 0.86f, 0xFF546E7AL),
                tri(0.32f, 0.14f, 0.94f, 0.86f, 0xFF37474FL),
                tri(0.50f, 0.14f, 0.76f, 0.44f, WHITE),
                tri(0.28f, 0.24f, 0.48f, 0.46f, 0xFFECEFF1L),
            )
        },
        asset("nat_flower", "Bloom Flower", AssetCategory.NATURE, "garden petal spring") {
            listOf(
                line(0.50f, 0.54f, 0.50f, 0.88f, 0xFF2E7D32L, width = 0.045f),
                oval(0.30f, 0.68f, 0.52f, 0.80f, 0xFF43A047L),
                oval(0.36f, 0.14f, 0.64f, 0.42f, 0xFFFF4D8DL),
                oval(0.36f, 0.40f, 0.64f, 0.68f, 0xFFFF4D8DL),
                oval(0.22f, 0.27f, 0.50f, 0.55f, 0xFFFF758FL),
                oval(0.50f, 0.27f, 0.78f, 0.55f, 0xFFFF758FL),
                oval(0.40f, 0.31f, 0.60f, 0.51f, 0xFFFFD166L),
            )
        },
        asset("nat_mushroom", "Toadstool", AssetCategory.NATURE, "forest fairy fungi") {
            listOf(
                rect(0.40f, 0.52f, 0.60f, 0.86f, 0xFFFFF3E0L),
                oval(0.18f, 0.20f, 0.82f, 0.62f, 0xFFE53935L, gradEnd = 0xFFB71C1CL),
                oval(0.30f, 0.30f, 0.42f, 0.42f, WHITE),
                oval(0.54f, 0.26f, 0.64f, 0.36f, WHITE),
                oval(0.62f, 0.42f, 0.72f, 0.52f, WHITE),
            )
        },
        asset("nat_bush", "Berry Bush", AssetCategory.NATURE, "hedge shrub green") {
            listOf(
                oval(0.14f, 0.44f, 0.48f, 0.78f, 0xFF2E7D32L),
                oval(0.52f, 0.44f, 0.86f, 0.78f, 0xFF2E7D32L),
                oval(0.28f, 0.26f, 0.72f, 0.76f, 0xFF43A047L),
                oval(0.30f, 0.54f, 0.37f, 0.61f, 0xFFFF1F71L),
                oval(0.58f, 0.48f, 0.65f, 0.55f, 0xFFFF1F71L),
                oval(0.46f, 0.38f, 0.53f, 0.45f, 0xFFFF1F71L),
            )
        },

        // --- FURNITURE ---
        asset("furn_chair", "Cozy Chair", AssetCategory.FURNITURE, "seat room wood") {
            listOf(
                rect(0.28f, 0.16f, 0.72f, 0.54f, 0xFF8D6E63L),
                rect(0.24f, 0.50f, 0.76f, 0.60f, 0xFF6D4C41L),
                line(0.30f, 0.60f, 0.30f, 0.88f, 0xFF4E342EL, width = 0.055f),
                line(0.70f, 0.60f, 0.70f, 0.88f, 0xFF4E342EL, width = 0.055f),
                rect(0.32f, 0.46f, 0.68f, 0.54f, 0xFFFF7043L),
            )
        },
        asset("furn_couch", "Sofa Couch", AssetCategory.FURNITURE, "living room lounge") {
            listOf(
                rect(0.14f, 0.34f, 0.86f, 0.66f, 0xFF3F51B5L),
                rect(0.10f, 0.50f, 0.90f, 0.74f, 0xFF5C6BC0L),
                rect(0.08f, 0.46f, 0.20f, 0.76f, 0xFF303F9FL),
                rect(0.80f, 0.46f, 0.92f, 0.76f, 0xFF303F9FL),
                line(0.20f, 0.76f, 0.20f, 0.86f, 0xFF4E342EL, width = 0.045f),
                line(0.80f, 0.76f, 0.80f, 0.86f, 0xFF4E342EL, width = 0.045f),
                rect(0.24f, 0.42f, 0.42f, 0.58f, 0xFFFFD166L),
            )
        },
        asset("furn_lamp", "Floor Lamp", AssetCategory.FURNITURE, "lighting studio", darkPreview = true) {
            listOf(
                oval(0.22f, 0.14f, 0.78f, 0.62f, 0xFFFFE082L, opacity = 0.25f, gradEnd = 0x00FFE082L, gradStyle = GradientStyle.RADIAL),
                line(0.50f, 0.34f, 0.50f, 0.84f, 0xFFB0BEC5L, width = 0.036f),
                rect(0.32f, 0.80f, 0.68f, 0.88f, 0xFF78909CL),
                tri(0.24f, 0.14f, 0.76f, 0.40f, 0xFFFFD166L, gradEnd = 0xFFFFA726L),
            )
        },
        asset("furn_desk", "Study Desk", AssetCategory.FURNITURE, "office table interior") {
            listOf(
                rect(0.10f, 0.44f, 0.90f, 0.54f, 0xFF8D6E63L),
                rect(0.14f, 0.54f, 0.36f, 0.84f, 0xFF6D4C41L),
                line(0.82f, 0.54f, 0.82f, 0.84f, 0xFF5D4037L, width = 0.05f),
                rect(0.20f, 0.62f, 0.30f, 0.65f, 0xFFFFD166L),
                rect(0.46f, 0.22f, 0.76f, 0.42f, 0xFF263238L),
                rect(0.49f, 0.25f, 0.73f, 0.39f, 0xFF00D4FFL, opacity = 0.75f),
            )
        },
        asset("furn_plant", "Potted Plant", AssetCategory.FURNITURE, "decor indoor green") {
            listOf(
                oval(0.24f, 0.20f, 0.52f, 0.54f, 0xFF2E7D32L),
                oval(0.48f, 0.20f, 0.76f, 0.54f, 0xFF43A047L),
                oval(0.36f, 0.12f, 0.64f, 0.52f, 0xFF66BB6AL),
                rect(0.30f, 0.54f, 0.70f, 0.86f, 0xFFD84315L, gradEnd = 0xFFBF360CL),
                rect(0.26f, 0.50f, 0.74f, 0.60f, 0xFFE64A19L),
            )
        },
        asset("furn_bed", "Cozy Bed", AssetCategory.FURNITURE, "bedroom sleep pillow") {
            listOf(
                rect(0.12f, 0.26f, 0.22f, 0.82f, 0xFF5D4037L),
                rect(0.78f, 0.44f, 0.88f, 0.82f, 0xFF5D4037L),
                rect(0.18f, 0.48f, 0.82f, 0.72f, 0xFFFFF8E1L),
                rect(0.22f, 0.38f, 0.40f, 0.52f, 0xFFFFD166L),
                rect(0.38f, 0.46f, 0.82f, 0.70f, 0xFF00A6FFL, gradEnd = 0xFF0288D1L),
            )
        },

        // --- TEXTURES ---
        asset("tex_halftone", "Halftone Dots", AssetCategory.TEXTURES, "comic manga shade") {
            listOf(
                path(listOf(0.15f to 0.3f, 0.85f to 0.3f), 0xFF1E1E2CL, width = 0.10f, brush = BrushStyle.HALFTONE_DOT),
                path(listOf(0.15f to 0.5f, 0.85f to 0.5f), 0xFF1E1E2CL, width = 0.10f, brush = BrushStyle.HALFTONE_DOT),
                path(listOf(0.15f to 0.7f, 0.85f to 0.7f), 0xFF1E1E2CL, width = 0.10f, brush = BrushStyle.HALFTONE_DOT),
            )
        },
        asset("tex_crosshatch", "Crosshatch", AssetCategory.TEXTURES, "sketch shadow ink") {
            listOf(
                path(listOf(0.12f to 0.28f, 0.88f to 0.28f), 0xFF263238L, width = 0.08f, brush = BrushStyle.CROSSHATCH),
                path(listOf(0.12f to 0.50f, 0.88f to 0.50f), 0xFF263238L, width = 0.08f, brush = BrushStyle.CROSSHATCH),
                path(listOf(0.12f to 0.72f, 0.88f to 0.72f), 0xFF263238L, width = 0.08f, brush = BrushStyle.CROSSHATCH),
            )
        },
        asset("tex_brick", "Brick Wall", AssetCategory.TEXTURES, "urban pattern red") {
            listOf(
                rect(0.08f, 0.16f, 0.48f, 0.36f, 0xFFC62828L),
                rect(0.52f, 0.16f, 0.92f, 0.36f, 0xFFB71C1CL),
                rect(0.26f, 0.40f, 0.72f, 0.60f, 0xFFD32F2FL),
                rect(0.08f, 0.40f, 0.22f, 0.60f, 0xFFB71C1CL),
                rect(0.76f, 0.40f, 0.92f, 0.60f, 0xFFC62828L),
                rect(0.08f, 0.64f, 0.48f, 0.84f, 0xFFB71C1CL),
                rect(0.52f, 0.64f, 0.92f, 0.84f, 0xFFD32F2FL),
            )
        },
        asset("tex_wood", "Wood Planks", AssetCategory.TEXTURES, "grain floor cabin") {
            listOf(
                rect(0.08f, 0.14f, 0.92f, 0.34f, 0xFF8D6E63L, gradEnd = 0xFF6D4C41L),
                rect(0.08f, 0.38f, 0.92f, 0.58f, 0xFFA1887FL, gradEnd = 0xFF795548L),
                rect(0.08f, 0.62f, 0.92f, 0.82f, 0xFF8D6E63L, gradEnd = 0xFF5D4037L),
                line(0.18f, 0.24f, 0.78f, 0.24f, 0xFF4E342EL, width = 0.012f, opacity = 0.45f),
                line(0.24f, 0.48f, 0.82f, 0.48f, 0xFF4E342EL, width = 0.012f, opacity = 0.45f),
            )
        },
        asset("tex_noise", "Grain Spray", AssetCategory.TEXTURES, "retro grit film") {
            listOf(
                path(listOf(0.18f to 0.28f, 0.82f to 0.32f), 0xFF455A64L, width = 0.09f, brush = BrushStyle.SAND_BRUSH),
                path(listOf(0.18f to 0.52f, 0.82f to 0.50f), 0xFF37474FL, width = 0.09f, brush = BrushStyle.NOISE_BRUSH),
                path(listOf(0.18f to 0.74f, 0.82f to 0.72f), 0xFF546E7AL, width = 0.09f, brush = BrushStyle.SAND_BRUSH),
            )
        },

        // --- BACKGROUNDS ---
        asset("bg_sunset", "Sunset Sky", AssetCategory.BACKGROUNDS, "warm orange dusk", darkPreview = true) {
            listOf(
                bg(0xFF2B1055L, 0xFFFF758FL),
                oval(0.32f, 0.42f, 0.68f, 0.78f, 0xFFFFE600L, gradEnd = 0xFFFF5722L, gradStyle = GradientStyle.RADIAL),
                rect(0f, 0.72f, 1f, 1f, 0xFF1A0933L),
            )
        },
        asset("bg_night_city", "Night City", AssetCategory.BACKGROUNDS, "urban skyline neon", darkPreview = true) {
            listOf(
                bg(0xFF0B132BL, 0xFF1C2541L),
                star(0.18f, 0.14f, 0.26f, 0.22f, 0xFFFFF59DL),
                star(0.76f, 0.18f, 0.84f, 0.26f, WHITE),
                rect(0.06f, 0.46f, 0.26f, 1f, 0xFF0F172AL),
                rect(0.28f, 0.32f, 0.52f, 1f, 0xFF111827L),
                rect(0.54f, 0.42f, 0.74f, 1f, 0xFF0F172AL),
                rect(0.76f, 0.36f, 0.96f, 1f, 0xFF111827L),
                rect(0.34f, 0.42f, 0.40f, 0.48f, 0xFFFFD166L),
                rect(0.42f, 0.54f, 0.48f, 0.60f, 0xFF00D4FFL),
                rect(0.60f, 0.52f, 0.66f, 0.58f, 0xFFFF1F71L),
            )
        },
        asset("bg_meadow", "Sunny Meadow", AssetCategory.BACKGROUNDS, "grass hills day") {
            listOf(
                bg(0xFF4CC9F0L, 0xFFE0F7FAL),
                oval(0.70f, 0.10f, 0.88f, 0.28f, 0xFFFFE600L),
                oval(-0.15f, 0.62f, 0.72f, 1.15f, 0xFF52B788L),
                oval(0.32f, 0.68f, 1.15f, 1.18f, 0xFF2D6A4FL),
            )
        },
        asset("bg_ocean", "Ocean Horizon", AssetCategory.BACKGROUNDS, "sea beach wave", darkPreview = true) {
            listOf(
                bg(0xFF0077B6L, 0xFF90E0EFL),
                oval(0.36f, 0.32f, 0.64f, 0.60f, 0xFFFFD166L),
                rect(0f, 0.58f, 1f, 1f, 0xFF023E8AL, gradEnd = 0xFF0096C7L),
                line(0.14f, 0.72f, 0.46f, 0.72f, WHITE, width = 0.018f, opacity = 0.65f),
                line(0.52f, 0.80f, 0.86f, 0.80f, WHITE, width = 0.018f, opacity = 0.55f),
            )
        },
        asset("bg_space", "Space Nebula", AssetCategory.BACKGROUNDS, "galaxy cosmos sci-fi", darkPreview = true) {
            listOf(
                bg(0xFF070714L, 0xFF2A0A4AL),
                oval(0.14f, 0.18f, 0.86f, 0.82f, 0xFF7B2CBFL, opacity = 0.32f, gradEnd = 0x00FF1F71L, gradStyle = GradientStyle.RADIAL),
                star(0.18f, 0.22f, 0.28f, 0.32f, WHITE),
                star(0.72f, 0.26f, 0.84f, 0.38f, 0xFFFFD166L),
                oval(0.38f, 0.40f, 0.64f, 0.66f, 0xFF00D4FFL, gradEnd = 0xFF3A0CA3L, gradStyle = GradientStyle.RADIAL),
            )
        },
        asset("bg_candy", "Candy Sky", AssetCategory.BACKGROUNDS, "pastel pink aesthetic") {
            listOf(
                bg(0xFFFF85A1L, 0xFF80ED99L),
                oval(0.18f, 0.18f, 0.52f, 0.42f, WHITE, opacity = 0.65f),
                oval(0.54f, 0.56f, 0.88f, 0.78f, WHITE, opacity = 0.55f),
            )
        },

        // --- CHARACTERS ---
        asset("char_chibi", "Chibi Head", AssetCategory.CHARACTERS, "face anime avatar") {
            listOf(
                oval(0.24f, 0.18f, 0.76f, 0.78f, 0xFFFFE0BDL),
                oval(0.22f, 0.14f, 0.78f, 0.46f, 0xFF3A243BL),
                oval(0.34f, 0.46f, 0.44f, 0.60f, INK),
                oval(0.56f, 0.46f, 0.66f, 0.60f, INK),
                oval(0.36f, 0.48f, 0.40f, 0.53f, WHITE),
                oval(0.58f, 0.48f, 0.62f, 0.53f, WHITE),
                oval(0.28f, 0.58f, 0.36f, 0.64f, 0xFFFF758FL, opacity = 0.7f),
                oval(0.64f, 0.58f, 0.72f, 0.64f, 0xFFFF758FL, opacity = 0.7f),
                path(listOf(0.45f to 0.66f, 0.50f to 0.70f, 0.55f to 0.66f), INK, width = 0.018f),
            )
        },
        asset("char_runner", "Stick Runner", AssetCategory.CHARACTERS, "action pose figure") {
            listOf(
                oval(0.42f, 0.12f, 0.62f, 0.32f, INK),
                line(0.50f, 0.32f, 0.44f, 0.58f, INK, width = 0.04f),
                line(0.48f, 0.38f, 0.70f, 0.44f, INK, width = 0.036f),
                line(0.48f, 0.38f, 0.26f, 0.48f, INK, width = 0.036f),
                line(0.44f, 0.58f, 0.68f, 0.76f, INK, width = 0.038f),
                line(0.44f, 0.58f, 0.24f, 0.82f, INK, width = 0.038f),
            )
        },
        asset("char_robot", "Cute Bot", AssetCategory.CHARACTERS, "mech sci-fi droid") {
            listOf(
                line(0.50f, 0.14f, 0.50f, 0.28f, 0xFF78909CL, width = 0.025f),
                oval(0.45f, 0.08f, 0.55f, 0.18f, 0xFFFF1F71L),
                rect(0.24f, 0.26f, 0.76f, 0.74f, 0xFFB0BEC5L, gradEnd = 0xFF78909CL),
                rect(0.30f, 0.36f, 0.70f, 0.58f, 0xFF14141DL),
                oval(0.36f, 0.41f, 0.46f, 0.52f, 0xFF00D4FFL),
                oval(0.54f, 0.41f, 0.64f, 0.52f, 0xFF00D4FFL),
                line(0.40f, 0.65f, 0.60f, 0.65f, 0xFF37474FL, width = 0.024f),
            )
        },
        asset("char_ghost", "Ghost Buddy", AssetCategory.CHARACTERS, "spooky halloween cute", darkPreview = true) {
            listOf(
                oval(0.24f, 0.16f, 0.76f, 0.68f, WHITE),
                rect(0.24f, 0.42f, 0.76f, 0.82f, WHITE),
                oval(0.24f, 0.74f, 0.42f, 0.88f, WHITE),
                oval(0.41f, 0.74f, 0.59f, 0.88f, WHITE),
                oval(0.58f, 0.74f, 0.76f, 0.88f, WHITE),
                oval(0.36f, 0.38f, 0.45f, 0.50f, INK),
                oval(0.55f, 0.38f, 0.64f, 0.50f, INK),
                oval(0.46f, 0.54f, 0.54f, 0.63f, 0xFFFF4D8DL),
            )
        },
        asset("char_alien", "Mini Alien", AssetCategory.CHARACTERS, "ufo space green") {
            listOf(
                oval(0.24f, 0.16f, 0.76f, 0.76f, 0xFF06D6A0L, gradEnd = 0xFF00A896L),
                oval(0.30f, 0.40f, 0.46f, 0.60f, INK),
                oval(0.54f, 0.40f, 0.70f, 0.60f, INK),
                oval(0.34f, 0.44f, 0.39f, 0.50f, WHITE),
                oval(0.58f, 0.44f, 0.63f, 0.50f, WHITE),
            )
        },

        // --- ANIMALS ---
        asset("ani_cat", "Cute Cat", AssetCategory.ANIMALS, "kitty pet meow") {
            listOf(
                tri(0.22f, 0.14f, 0.44f, 0.42f, 0xFFFFB74DL),
                tri(0.56f, 0.14f, 0.78f, 0.42f, 0xFFFFB74DL),
                oval(0.22f, 0.28f, 0.78f, 0.82f, 0xFFFFCC80L),
                oval(0.35f, 0.46f, 0.43f, 0.56f, INK),
                oval(0.57f, 0.46f, 0.65f, 0.56f, INK),
                tri(0.46f, 0.60f, 0.54f, 0.54f, 0xFFFF4D8DL),
                line(0.14f, 0.56f, 0.32f, 0.58f, INK, width = 0.015f),
                line(0.68f, 0.58f, 0.86f, 0.56f, INK, width = 0.015f),
            )
        },
        asset("ani_bunny", "Bunny", AssetCategory.ANIMALS, "rabbit easter cute") {
            listOf(
                oval(0.30f, 0.08f, 0.44f, 0.42f, WHITE),
                oval(0.56f, 0.08f, 0.70f, 0.42f, WHITE),
                oval(0.34f, 0.14f, 0.40f, 0.36f, 0xFFFFB3C6L),
                oval(0.60f, 0.14f, 0.66f, 0.36f, 0xFFFFB3C6L),
                oval(0.24f, 0.34f, 0.76f, 0.86f, WHITE),
                oval(0.36f, 0.52f, 0.44f, 0.62f, INK),
                oval(0.56f, 0.52f, 0.64f, 0.62f, INK),
                oval(0.47f, 0.64f, 0.53f, 0.70f, 0xFFFF4D8DL),
                oval(0.24f, 0.34f, 0.76f, 0.86f, 0xFFCFD8DCL, filled = false, width = 0.018f),
            )
        },
        asset("ani_bird", "Blue Bird", AssetCategory.ANIMALS, "wing sky chirp") {
            listOf(
                tri(0.70f, 0.40f, 0.88f, 0.50f, 0xFFFFB703L),
                oval(0.20f, 0.28f, 0.76f, 0.76f, 0xFF00A6FFL, gradEnd = 0xFF0288D1L),
                oval(0.32f, 0.46f, 0.58f, 0.68f, 0xFF90E0EFL),
                oval(0.56f, 0.38f, 0.64f, 0.46f, INK),
                oval(0.58f, 0.40f, 0.61f, 0.43f, WHITE),
                tri(0.10f, 0.42f, 0.26f, 0.62f, 0xFF0077B6L),
            )
        },
        asset("ani_fish", "Gold Fish", AssetCategory.ANIMALS, "ocean swim water") {
            listOf(
                tri(0.10f, 0.30f, 0.34f, 0.70f, 0xFFFF7043L),
                oval(0.26f, 0.28f, 0.82f, 0.72f, 0xFFFFB703L, gradEnd = 0xFFFB8500L),
                oval(0.64f, 0.42f, 0.72f, 0.50f, INK),
                oval(0.66f, 0.44f, 0.69f, 0.47f, WHITE),
                tri(0.42f, 0.18f, 0.58f, 0.32f, 0xFFFF7043L),
            )
        },
        asset("ani_butterfly", "Butterfly", AssetCategory.ANIMALS, "insect wing nature") {
            listOf(
                oval(0.16f, 0.20f, 0.48f, 0.54f, 0xFFFF4D8DL),
                oval(0.52f, 0.20f, 0.84f, 0.54f, 0xFFFF4D8DL),
                oval(0.22f, 0.50f, 0.48f, 0.78f, 0xFF7B2CBFL),
                oval(0.52f, 0.50f, 0.78f, 0.78f, 0xFF7B2CBFL),
                rect(0.47f, 0.26f, 0.53f, 0.76f, INK),
                oval(0.26f, 0.30f, 0.36f, 0.40f, 0xFFFFD166L),
                oval(0.64f, 0.30f, 0.74f, 0.40f, 0xFFFFD166L),
            )
        },
        asset("ani_frog", "Happy Frog", AssetCategory.ANIMALS, "amphibian green pond") {
            listOf(
                oval(0.22f, 0.20f, 0.42f, 0.42f, 0xFF43A047L),
                oval(0.58f, 0.20f, 0.78f, 0.42f, 0xFF43A047L),
                oval(0.26f, 0.24f, 0.38f, 0.36f, WHITE),
                oval(0.62f, 0.24f, 0.74f, 0.36f, WHITE),
                oval(0.30f, 0.28f, 0.35f, 0.33f, INK),
                oval(0.66f, 0.28f, 0.71f, 0.33f, INK),
                oval(0.18f, 0.32f, 0.82f, 0.82f, 0xFF66BB6AL),
                path(listOf(0.34f to 0.62f, 0.50f to 0.70f, 0.66f to 0.62f), INK, width = 0.02f),
            )
        },
    )
}
