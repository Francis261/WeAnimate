package com.example.ui.components

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Width-based screen form factor buckets so WeAnimate adapts cleanly across
 * phones, foldables, tablets, desktop windows, and Android TV displays.
 */
enum class ScreenFormFactor {
    COMPACT,    // < 600.dp: Phone portrait stacked studio
    MEDIUM,     // 600..959.dp: Foldable / small tablet split rail + sidebar
    EXPANDED,   // 960..1279.dp: Tablet landscape dual docked sidebars
    TV_DESKTOP; // >= 1280.dp: Desktop / TV wide pro studio workspace

    val isWideScreen: Boolean
        get() = this != COMPACT

    val showLabeledLeftRail: Boolean
        get() = this == EXPANDED || this == TV_DESKTOP

    val rightInspectorWidth: Dp
        get() = when (this) {
            COMPACT -> 0.dp
            MEDIUM -> 276.dp
            EXPANDED -> 320.dp
            TV_DESKTOP -> 360.dp
        }
}

fun classifyFormFactor(maxWidth: Dp): ScreenFormFactor = when {
    maxWidth >= 1280.dp -> ScreenFormFactor.TV_DESKTOP
    maxWidth >= 960.dp -> ScreenFormFactor.EXPANDED
    maxWidth >= 600.dp -> ScreenFormFactor.MEDIUM
    else -> ScreenFormFactor.COMPACT
}

enum class WideInspectorTab(val label: String) {
    TOOLS("Tools"),
    LAYERS("Layers"),
    SCENES("Scenes"),
    AI("AI"),
}
