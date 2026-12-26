package com.example.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Modifier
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
            MEDIUM -> 284.dp
            EXPANDED -> 328.dp
            TV_DESKTOP -> 368.dp
        }
}

fun classifyFormFactor(maxWidth: Dp): ScreenFormFactor = when {
    maxWidth >= 1280.dp -> ScreenFormFactor.TV_DESKTOP
    maxWidth >= 960.dp -> ScreenFormFactor.EXPANDED
    maxWidth >= 600.dp -> ScreenFormFactor.MEDIUM
    else -> ScreenFormFactor.COMPACT
}

/**
 * Caps custom `usePlatformDefaultWidth = false` dialogs to a balanced readable width on
 * tablets, foldables, desktops, and TVs while retaining comfortable phone margins.
 */
fun Modifier.studioDialogWidth(
    maxWidth: Dp = 560.dp,
    horizontalPadding: Dp = 18.dp,
): Modifier = this
    .widthIn(max = maxWidth)
    .fillMaxWidth()
    .padding(horizontal = horizontalPadding)

/**
 * Caps both width and height of tall dialogs so they never stretch edge-to-edge or clip on
 * short landscape windows.
 */
fun Modifier.studioDialogSize(
    maxWidth: Dp = 560.dp,
    maxHeight: Dp = 760.dp,
    horizontalPadding: Dp = 18.dp,
): Modifier = this
    .widthIn(max = maxWidth)
    .fillMaxWidth()
    .heightIn(max = maxHeight)
    .padding(horizontal = horizontalPadding, vertical = 16.dp)

enum class WideInspectorTab(val label: String) {
    TOOLS("Tools"),
    LAYERS("Layers"),
    SCENES("Scenes"),
    STUDIO("Studio"),
    AI("AI"),
}
