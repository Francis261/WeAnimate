package com.example.engine

import com.example.data.model.BrushStyle
import com.example.data.model.GradientStyle
import com.example.data.model.ShapeKind
import com.example.data.model.TextEffectKind
import com.example.data.model.TextFontFamily
import com.example.data.model.TextStylePreset
import com.example.engine.AssetDsl.arrow
import com.example.engine.AssetDsl.asset
import com.example.engine.AssetDsl.line
import com.example.engine.AssetDsl.oval
import com.example.engine.AssetDsl.path
import com.example.engine.AssetDsl.rect
import com.example.engine.AssetDsl.shape
import com.example.engine.AssetDsl.star
import com.example.engine.AssetDsl.text
import com.example.engine.AssetDsl.tri

internal object AssetLibraryPacksB {

    private const val INK = 0xFF1D1D28L
    private const val WHITE = 0xFFFFFFFFL

    val items: List<LibraryAssetItem> = listOf(
        // --- FX & EFFECTS ---
        asset("fx_explosion", "Boom Burst", AssetCategory.FX, "impact comic fire", darkPreview = true) {
            listOf(
                star(0.08f, 0.08f, 0.92f, 0.92f, 0xFFFF3D00L),
                star(0.20f, 0.20f, 0.80f, 0.80f, 0xFFFFB703L),
                oval(0.34f, 0.34f, 0.66f, 0.66f, WHITE, opacity = 0.9f),
            )
        },
        asset("fx_lightning", "Lightning", AssetCategory.FX, "bolt electric shock", darkPreview = true) {
            listOf(
                path(listOf(0.58f to 0.10f, 0.32f to 0.50f, 0.54f to 0.50f, 0.38f to 0.90f), 0xFF00D4FFL, width = 0.095f, brush = BrushStyle.GLOW),
                path(listOf(0.58f to 0.10f, 0.32f to 0.50f, 0.54f to 0.50f, 0.38f to 0.90f), 0xFFFFE600L, width = 0.055f),
            )
        },
        asset("fx_sparkles", "Sparkle Burst", AssetCategory.FX, "magic shine glitter", darkPreview = true) {
            listOf(
                star(0.26f, 0.22f, 0.72f, 0.68f, 0xFFFFD166L),
                star(0.64f, 0.12f, 0.86f, 0.34f, WHITE),
                star(0.14f, 0.56f, 0.36f, 0.78f, 0xFF00D4FFL),
                star(0.66f, 0.64f, 0.84f, 0.82f, 0xFFFF4D8DL),
            )
        },
        asset("fx_smoke", "Smoke Puff", AssetCategory.FX, "dust cloud poof", darkPreview = true) {
            listOf(
                oval(0.18f, 0.44f, 0.52f, 0.78f, 0xFFCFD8DCL, opacity = 0.8f),
                oval(0.46f, 0.42f, 0.82f, 0.76f, 0xFFECEFF1L, opacity = 0.85f),
                oval(0.30f, 0.22f, 0.70f, 0.62f, WHITE, opacity = 0.9f),
            )
        },
        asset("fx_splash", "Water Splash", AssetCategory.FX, "liquid drop wave", darkPreview = true) {
            listOf(
                oval(0.26f, 0.44f, 0.74f, 0.82f, 0xFF00A6FFL),
                oval(0.16f, 0.24f, 0.32f, 0.42f, 0xFF90E0EFL),
                oval(0.68f, 0.22f, 0.84f, 0.40f, 0xFF90E0EFL),
                oval(0.44f, 0.14f, 0.58f, 0.30f, 0xFF00D4FFL),
                oval(0.38f, 0.54f, 0.56f, 0.68f, WHITE, opacity = 0.65f),
            )
        },
        asset("fx_fireball", "Fireball", AssetCategory.FX, "flame hot energy", darkPreview = true) {
            listOf(
                oval(0.16f, 0.22f, 0.84f, 0.86f, 0xFFFF3D00L, gradEnd = 0xFFFF9100L, gradStyle = GradientStyle.RADIAL),
                tri(0.24f, 0.10f, 0.76f, 0.56f, 0xFFFF6D00L),
                oval(0.32f, 0.42f, 0.68f, 0.78f, 0xFFFFE600L),
                oval(0.42f, 0.54f, 0.58f, 0.72f, WHITE, opacity = 0.9f),
            )
        },
        asset("fx_speed", "Speed Lines", AssetCategory.FX, "action motion zoom") {
            listOf(
                line(0.08f, 0.18f, 0.42f, 0.38f, INK, width = 0.022f),
                line(0.92f, 0.18f, 0.58f, 0.38f, INK, width = 0.022f),
                line(0.06f, 0.52f, 0.38f, 0.52f, INK, width = 0.024f),
                line(0.94f, 0.52f, 0.62f, 0.52f, INK, width = 0.024f),
                line(0.10f, 0.84f, 0.42f, 0.64f, INK, width = 0.022f),
                line(0.90f, 0.84f, 0.58f, 0.64f, INK, width = 0.022f),
            )
        },

        // --- VEHICLES ---
        asset("veh_car", "Race Car", AssetCategory.VEHICLES, "auto drive road") {
            listOf(
                rect(0.26f, 0.34f, 0.72f, 0.56f, 0xFF90E0EFL),
                rect(0.12f, 0.48f, 0.88f, 0.72f, 0xFFE63946L, gradEnd = 0xFFD62828L),
                oval(0.20f, 0.62f, 0.38f, 0.80f, INK),
                oval(0.62f, 0.62f, 0.80f, 0.80f, INK),
                oval(0.26f, 0.68f, 0.32f, 0.74f, 0xFFCFD8DCL),
                oval(0.68f, 0.68f, 0.74f, 0.74f, 0xFFCFD8DCL),
                rect(0.80f, 0.52f, 0.88f, 0.60f, 0xFFFFE600L),
            )
        },
        asset("veh_rocket", "Rocket Ship", AssetCategory.VEHICLES, "space launch blast", darkPreview = true) {
            listOf(
                tri(0.38f, 0.68f, 0.62f, 0.94f, 0xFFFF5722L),
                tri(0.24f, 0.56f, 0.40f, 0.76f, 0xFFFF1F71L),
                tri(0.60f, 0.56f, 0.76f, 0.76f, 0xFFFF1F71L),
                oval(0.34f, 0.14f, 0.66f, 0.78f, WHITE),
                tri(0.38f, 0.08f, 0.62f, 0.30f, 0xFFFF1F71L),
                oval(0.43f, 0.36f, 0.57f, 0.50f, 0xFF00D4FFL),
            )
        },
        asset("veh_boat", "Sailboat", AssetCategory.VEHICLES, "ship ocean water") {
            listOf(
                line(0.48f, 0.18f, 0.48f, 0.64f, 0xFF5D4037L, width = 0.032f),
                tri(0.48f, 0.18f, 0.80f, 0.58f, WHITE),
                tri(0.24f, 0.30f, 0.46f, 0.58f, 0xFFFF4D8DL),
                rect(0.18f, 0.60f, 0.82f, 0.78f, 0xFF8D6E63L),
                line(0.10f, 0.82f, 0.90f, 0.82f, 0xFF00A6FFL, width = 0.038f),
            )
        },
        asset("veh_ufo", "UFO Saucer", AssetCategory.VEHICLES, "alien sci-fi fly", darkPreview = true) {
            listOf(
                tri(0.24f, 0.56f, 0.76f, 0.92f, 0xFF06D6A0L, opacity = 0.32f),
                oval(0.32f, 0.24f, 0.68f, 0.58f, 0xFF00D4FFL, opacity = 0.85f),
                oval(0.12f, 0.42f, 0.88f, 0.66f, 0xFFB0BEC5L, gradEnd = 0xFF546E7AL),
                oval(0.26f, 0.50f, 0.34f, 0.58f, 0xFFFFE600L),
                oval(0.46f, 0.52f, 0.54f, 0.60f, 0xFFFF1F71L),
                oval(0.66f, 0.50f, 0.74f, 0.58f, 0xFF06D6A0L),
            )
        },

        // --- BUILDINGS ---
        asset("bld_house", "Cozy House", AssetCategory.BUILDINGS, "home cabin roof") {
            listOf(
                rect(0.22f, 0.46f, 0.78f, 0.86f, 0xFFFFF3E0L),
                tri(0.14f, 0.16f, 0.86f, 0.50f, 0xFFE53935L),
                rect(0.44f, 0.62f, 0.58f, 0.86f, 0xFF6D4C41L),
                rect(0.28f, 0.54f, 0.40f, 0.66f, 0xFF90E0EFL),
                rect(0.62f, 0.54f, 0.74f, 0.66f, 0xFF90E0EFL),
                rect(0.64f, 0.22f, 0.74f, 0.38f, 0xFF8D6E63L),
            )
        },
        asset("bld_tower", "Skyscraper", AssetCategory.BUILDINGS, "city building office", darkPreview = true) {
            listOf(
                rect(0.30f, 0.12f, 0.70f, 0.90f, 0xFF37474FL, gradEnd = 0xFF263238L),
                rect(0.36f, 0.20f, 0.46f, 0.30f, 0xFFFFD166L),
                rect(0.54f, 0.20f, 0.64f, 0.30f, 0xFF00D4FFL),
                rect(0.36f, 0.38f, 0.46f, 0.48f, 0xFF00D4FFL),
                rect(0.54f, 0.38f, 0.64f, 0.48f, 0xFFFFD166L),
                rect(0.36f, 0.56f, 0.46f, 0.66f, 0xFFFFD166L),
                rect(0.54f, 0.56f, 0.64f, 0.66f, 0xFF00D4FFL),
                rect(0.44f, 0.74f, 0.56f, 0.90f, 0xFF14141DL),
            )
        },
        asset("bld_castle", "Castle Tower", AssetCategory.BUILDINGS, "fantasy kingdom fort") {
            listOf(
                rect(0.28f, 0.38f, 0.72f, 0.88f, 0xFFCFD8DCL, gradEnd = 0xFF90A4AEL),
                tri(0.22f, 0.12f, 0.78f, 0.42f, 0xFF5E35B1L),
                rect(0.43f, 0.68f, 0.57f, 0.88f, 0xFF4E342EL),
                rect(0.44f, 0.46f, 0.56f, 0.60f, 0xFF263238L),
                line(0.50f, 0.04f, 0.50f, 0.16f, 0xFF5D4037L, width = 0.018f),
                tri(0.50f, 0.04f, 0.66f, 0.12f, 0xFFFF1F71L),
            )
        },
        asset("bld_lighthouse", "Lighthouse", AssetCategory.BUILDINGS, "coast beacon tower") {
            listOf(
                rect(0.36f, 0.30f, 0.64f, 0.88f, WHITE),
                rect(0.36f, 0.46f, 0.64f, 0.58f, 0xFFE53935L),
                rect(0.36f, 0.68f, 0.64f, 0.80f, 0xFFE53935L),
                rect(0.38f, 0.22f, 0.62f, 0.32f, 0xFFFFE600L),
                tri(0.34f, 0.12f, 0.66f, 0.24f, 0xFFE53935L),
            )
        },

        // --- FOOD & DRINKS ---
        asset("food_donut", "Pink Donut", AssetCategory.FOOD, "sweet dessert snack") {
            listOf(
                oval(0.18f, 0.20f, 0.82f, 0.82f, 0xFFD4A373L),
                oval(0.20f, 0.20f, 0.80f, 0.78f, 0xFFFF4D8DL),
                oval(0.38f, 0.38f, 0.62f, 0.62f, 0xFFF7F7FAL),
                line(0.32f, 0.34f, 0.38f, 0.32f, 0xFFFFE600L, width = 0.025f),
                line(0.62f, 0.36f, 0.68f, 0.42f, 0xFF00D4FFL, width = 0.025f),
                line(0.30f, 0.62f, 0.36f, 0.68f, 0xFF06D6A0L, width = 0.025f),
            )
        },
        asset("food_pizza", "Pizza Slice", AssetCategory.FOOD, "cheese food meal") {
            listOf(
                tri(0.18f, 0.84f, 0.82f, 0.18f, 0xFFFFCA28L),
                rect(0.20f, 0.76f, 0.80f, 0.86f, 0xFFD4883FL),
                oval(0.42f, 0.44f, 0.54f, 0.56f, 0xFFE53935L),
                oval(0.34f, 0.60f, 0.46f, 0.72f, 0xFFE53935L),
                oval(0.56f, 0.62f, 0.68f, 0.74f, 0xFFE53935L),
            )
        },
        asset("food_coffee", "Coffee Cup", AssetCategory.FOOD, "drink cafe mug warm") {
            listOf(
                oval(0.64f, 0.44f, 0.84f, 0.68f, 0xFF78909CL, filled = false, width = 0.042f),
                rect(0.24f, 0.38f, 0.72f, 0.82f, WHITE),
                rect(0.24f, 0.38f, 0.72f, 0.82f, 0xFF90A4AEL, filled = false, width = 0.02f),
                rect(0.28f, 0.40f, 0.68f, 0.48f, 0xFF6D4C41L),
                path(listOf(0.38f to 0.30f, 0.34f to 0.22f, 0.40f to 0.14f), 0xFFB0BEC5L, width = 0.022f),
                path(listOf(0.56f to 0.30f, 0.52f to 0.22f, 0.58f to 0.14f), 0xFFB0BEC5L, width = 0.022f),
            )
        },
        asset("food_icecream", "Ice Cream", AssetCategory.FOOD, "cone sweet summer") {
            listOf(
                tri(0.34f, 0.90f, 0.66f, 0.48f, 0xFFD4A373L),
                oval(0.28f, 0.28f, 0.72f, 0.60f, 0xFFFF758FL),
                oval(0.32f, 0.14f, 0.68f, 0.44f, 0xFF90E0EFL),
                oval(0.46f, 0.10f, 0.54f, 0.18f, 0xFFE53935L),
            )
        },

        // --- SPEECH & COMIC ---
        asset("ui_bubble", "Speech Bubble", AssetCategory.UI_COMIC, "talk chat dialogue") {
            listOf(
                oval(0.14f, 0.16f, 0.86f, 0.72f, WHITE),
                tri(0.26f, 0.88f, 0.48f, 0.62f, WHITE),
                oval(0.14f, 0.16f, 0.86f, 0.72f, INK, filled = false, width = 0.028f),
            )
        },
        asset("ui_pow", "POW! Comic", AssetCategory.UI_COMIC, "action sound effect") {
            listOf(
                star(0.08f, 0.08f, 0.92f, 0.92f, 0xFFFFE600L),
                star(0.08f, 0.08f, 0.92f, 0.92f, INK, filled = false, width = 0.026f),
                text("POW!", 0.50f, 0.52f, 0xFFFF1F71L, sizeNorm = 0.22f, font = TextFontFamily.BANGERS, style = TextStylePreset.UPPER_CAPS, effect = TextEffectKind.OUTLINE, effectColor = INK, rotationDeg = -6f),
            )
        },
        asset("ui_arrow", "Bold Arrow", AssetCategory.UI_COMIC, "pointer direction sign") {
            listOf(
                arrow(0.14f, 0.50f, 0.86f, 0.50f, 0xFFFF1F71L, width = 0.075f),
            )
        },
        asset("ui_exclaim", "Alert !", AssetCategory.UI_COMIC, "surprise emotion comic") {
            listOf(
                rect(0.42f, 0.14f, 0.58f, 0.62f, 0xFFFF1F71L),
                oval(0.42f, 0.70f, 0.58f, 0.86f, 0xFFFF1F71L),
                rect(0.42f, 0.14f, 0.58f, 0.62f, INK, filled = false, width = 0.022f),
            )
        },

        // --- WEATHER & SKY ---
        asset("wtr_rainbow", "Rainbow Arc", AssetCategory.WEATHER, "color sky happy") {
            listOf(
                oval(0.10f, 0.24f, 0.90f, 1.04f, 0xFFFF1F71L, filled = false, width = 0.06f),
                oval(0.18f, 0.32f, 0.82f, 1.00f, 0xFFFFB703L, filled = false, width = 0.055f),
                oval(0.26f, 0.40f, 0.74f, 0.96f, 0xFF06D6A0L, filled = false, width = 0.055f),
                oval(0.34f, 0.48f, 0.66f, 0.92f, 0xFF00A6FFL, filled = false, width = 0.055f),
            )
        },
        asset("wtr_raincloud", "Rain Cloud", AssetCategory.WEATHER, "storm weather drops", darkPreview = true) {
            listOf(
                oval(0.16f, 0.28f, 0.48f, 0.58f, 0xFF78909CL),
                oval(0.50f, 0.28f, 0.84f, 0.58f, 0xFF78909CL),
                oval(0.30f, 0.14f, 0.70f, 0.52f, 0xFF90A4AEL),
                line(0.30f, 0.64f, 0.24f, 0.84f, 0xFF00D4FFL, width = 0.03f),
                line(0.50f, 0.64f, 0.44f, 0.84f, 0xFF00D4FFL, width = 0.03f),
                line(0.70f, 0.64f, 0.64f, 0.84f, 0xFF00D4FFL, width = 0.03f),
            )
        },
        asset("wtr_snowflake", "Snowflake", AssetCategory.WEATHER, "winter ice cold", darkPreview = true) {
            listOf(
                path(listOf(0.22f to 0.50f, 0.78f to 0.50f), 0xFF90E0EFL, width = 0.16f, brush = BrushStyle.SNOWFLAKE_STAMP),
            )
        },

        // --- DECOR & BADGES ---
        asset("dec_hearts", "Heart Cluster", AssetCategory.SHAPES_DECOR, "love cute romance") {
            listOf(
                path(listOf(0.22f to 0.52f, 0.50f to 0.34f, 0.78f to 0.58f), 0xFFFF1F71L, width = 0.14f, brush = BrushStyle.HEART_STAMP),
            )
        },
        asset("dec_music", "Melody Notes", AssetCategory.SHAPES_DECOR, "song sound audio") {
            listOf(
                path(listOf(0.18f to 0.60f, 0.50f to 0.38f, 0.82f to 0.54f), 0xFF7B2CBFL, width = 0.12f, brush = BrushStyle.MUSIC_STAMP),
            )
        },
        asset("dec_frame", "Neon Frame", AssetCategory.SHAPES_DECOR, "border title card", darkPreview = true) {
            listOf(
                shape(ShapeKind.RECT, 0.08f, 0.08f, 0.92f, 0.92f, 0xFFFF1F71L, filled = false, width = 0.035f, brush = BrushStyle.GLOW),
                rect(0.14f, 0.14f, 0.86f, 0.86f, 0xFF00D4FFL, filled = false, width = 0.02f),
            )
        },
        asset("dec_ribbon", "Banner Ribbon", AssetCategory.SHAPES_DECOR, "title badge header") {
            listOf(
                tri(0.06f, 0.38f, 0.24f, 0.68f, 0xFFD81B60L),
                tri(0.76f, 0.38f, 0.94f, 0.68f, 0xFFD81B60L),
                rect(0.18f, 0.30f, 0.82f, 0.66f, 0xFFFF1F71L),
                rect(0.18f, 0.30f, 0.82f, 0.66f, 0xFFFFD166L, filled = false, width = 0.02f),
            )
        },
    )
}

object AssetLibraryCatalog {
    val allAssets: List<LibraryAssetItem> = AssetLibraryPacksA.items + AssetLibraryPacksB.items

    fun assetsInCategory(category: AssetCategory): List<LibraryAssetItem> =
        allAssets.filter { it.category == category }
}
