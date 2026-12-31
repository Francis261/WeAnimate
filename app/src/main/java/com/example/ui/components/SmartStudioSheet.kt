package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.FilterVintage
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.LayerData
import com.example.engine.SceneLightingEngine
import com.example.engine.SceneLightingPreset
import com.example.engine.SmartMotionPreset
import com.example.engine.SmartPartMotionEngine
import kotlin.math.roundToInt

private data class BlueprintOption(
    val preset: String,
    val label: String,
    val icon: ImageVector,
)

private val BLUEPRINT_OPTIONS = listOf(
    BlueprintOption("ANIME_BUST", "Character", Icons.Rounded.Face),
    BlueprintOption("CAR", "Car", Icons.Rounded.DirectionsCar),
    BlueprintOption("HOUSE", "House", Icons.Rounded.Home),
    BlueprintOption("TREE", "Tree", Icons.Rounded.Park),
    BlueprintOption("PINE_TREE", "Pine", Icons.Rounded.Forest),
    BlueprintOption("ROCKET", "Rocket", Icons.Rounded.RocketLaunch),
    BlueprintOption("SWORD", "Sword", Icons.Rounded.AutoAwesome),
    BlueprintOption("LANTERN", "Lantern", Icons.Rounded.LocalFireDepartment),
    BlueprintOption("CLOUD", "Cloud", Icons.Rounded.Cloud),
    BlueprintOption("BIRD", "Bird", Icons.Rounded.Pets),
    BlueprintOption("FLOWER", "Flower", Icons.Rounded.FilterVintage),
    BlueprintOption("CRYSTAL", "Crystal", Icons.Rounded.Diamond),
)

private val COLOR_SWATCHES = listOf(
    "" to Color(0xFF64748B),
    "#E63946" to Color(0xFFE63946),
    "#3E4C8A" to Color(0xFF3E4C8A),
    "#38BDF8" to Color(0xFF38BDF8),
    "#52B788" to Color(0xFF52B788),
    "#FFB703" to Color(0xFFFFB703),
    "#F472B6" to Color(0xFFF472B6),
    "#F8FAFC" to Color(0xFFF8FAFC),
)

private val RELATION_OPTIONS = listOf(
    "" to "Auto",
    "CENTER_STAGE" to "Center",
    "LEFT_OF" to "Left of",
    "RIGHT_OF" to "Right of",
    "BEHIND" to "Behind",
    "IN_FRONT_OF" to "In front",
    "SKY_CENTER" to "Sky",
)

private val DEPTH_OPTIONS = listOf(
    "MIDGROUND" to "Mid",
    "FAR" to "Far",
    "FOREGROUND" to "Front",
    "SKY" to "Sky",
)

/**
 * Human-facing Smart Studio bottom sheet uniting editable blueprints, relative auto-staging,
 * part-aware one-tap animation, and unified scene lighting on the exact same engines used
 * by Native AI Artist.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SmartStudioSheet(
    layers: List<LayerData>,
    activeLayerIndex: Int,
    frameCount: Int,
    onInsertBlueprint: (
        preset: String,
        primaryHex: String,
        placeRelation: String,
        relativeTo: String,
        depthPlane: String,
        snapToSurface: Boolean,
        avoidOverlap: Boolean,
        scale: Float,
    ) -> Unit,
    onAnimateLayer: (
        layerId: String,
        preset: SmartMotionPreset,
        intensity: Float,
        cycles: Float,
        allFrames: Boolean,
    ) -> Unit,
    onApplyLighting: (
        preset: SceneLightingPreset,
        intensity: Float,
        angleDeg: Float,
    ) -> Unit,
    onClearLighting: () -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val selectableLayers = remember(layers) {
        layers.filter { it.isVisible && !it.isLocked && it.name != SceneLightingEngine.LIGHTING_LAYER_NAME }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = "Smart Studio",
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Smart Studio",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Editable blueprints, part animation & unified lighting",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Objects") },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("smart_studio_tab_objects"),
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Animate") },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("smart_studio_tab_animate"),
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Lighting") },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("smart_studio_tab_lighting"),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (selectedTab) {
                    0 -> ObjectsTabContent(
                        layers = selectableLayers,
                        onInsertBlueprint = onInsertBlueprint,
                    )
                    1 -> AnimateTabContent(
                        layers = selectableLayers,
                        activeLayerId = layers.getOrNull(activeLayerIndex)?.id,
                        frameCount = frameCount,
                        onAnimateLayer = onAnimateLayer,
                    )
                    2 -> LightingTabContent(
                        onApplyLighting = onApplyLighting,
                        onClearLighting = onClearLighting,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ObjectsTabContent(
    layers: List<LayerData>,
    onInsertBlueprint: (String, String, String, String, String, Boolean, Boolean, Float) -> Unit,
) {
    var selectedPreset by remember { mutableStateOf("ANIME_BUST") }
    var selectedHex by remember { mutableStateOf("") }
    var selectedRelation by remember { mutableStateOf("") }
    var relativeTo by remember { mutableStateOf(layers.lastOrNull()?.name.orEmpty()) }
    var selectedDepth by remember { mutableStateOf("MIDGROUND") }
    var snapToGround by remember { mutableStateOf(true) }
    var avoidOverlap by remember { mutableStateOf(true) }
    var scale by remember { mutableFloatStateOf(0.88f) }

    Text("Editable Blueprint", style = MaterialTheme.typography.labelLarge)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BLUEPRINT_OPTIONS.forEach { opt ->
            FilterChip(
                selected = selectedPreset == opt.preset,
                onClick = { selectedPreset = opt.preset },
                label = { Text(opt.label) },
                leadingIcon = { Icon(opt.icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("smart_bp_${opt.preset.lowercase()}"),
            )
        }
    }

    Text("Color Accent", style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        COLOR_SWATCHES.forEach { (hex, color) ->
            val selected = selectedHex == hex
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(
                        width = if (selected) 3.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        shape = CircleShape,
                    )
                    .clickable { selectedHex = hex }
                    .testTag("smart_color_${if (hex.isBlank()) "default" else hex.removePrefix("#")}"),
            )
        }
    }

    Text("Placement", style = MaterialTheme.typography.labelLarge)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RELATION_OPTIONS.forEach { (rel, label) ->
            FilterChip(
                selected = selectedRelation == rel,
                onClick = { selectedRelation = rel },
                label = { Text(label) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }

    if (selectedRelation in setOf("LEFT_OF", "RIGHT_OF", "BEHIND", "IN_FRONT_OF") && layers.isNotEmpty()) {
        Text("Relative To", style = MaterialTheme.typography.labelLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            layers.forEach { layer ->
                FilterChip(
                    selected = relativeTo == layer.name,
                    onClick = { relativeTo = layer.name },
                    label = { Text(layer.name) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
    }

    Text("Depth Plane", style = MaterialTheme.typography.labelLarge)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DEPTH_OPTIONS.forEach { (key, label) ->
            FilterChip(
                selected = selectedDepth == key,
                onClick = { selectedDepth = key },
                label = { Text(label) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }

    Text("Size: ${(scale * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
    Slider(value = scale, onValueChange = { scale = it }, valueRange = 0.45f..1.40f)

    SwitchOptionRow("Snap bottom flush to ground", snapToGround) { snapToGround = it }
    SwitchOptionRow("Avoid overlapping sibling objects", avoidOverlap) { avoidOverlap = it }

    Button(
        onClick = {
            onInsertBlueprint(
                selectedPreset,
                selectedHex,
                selectedRelation,
                relativeTo,
                selectedDepth,
                snapToGround,
                avoidOverlap,
                scale,
            )
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("smart_studio_insert_blueprint_btn"),
    ) {
        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Add to Canvas")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnimateTabContent(
    layers: List<LayerData>,
    activeLayerId: String?,
    frameCount: Int,
    onAnimateLayer: (String, SmartMotionPreset, Float, Float, Boolean) -> Unit,
) {
    if (layers.isEmpty()) {
        Text(
            text = "Draw or add an object layer first to animate its parts.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    var selectedLayerId by remember(layers, activeLayerId) {
        mutableStateOf(
            layers.firstOrNull { it.id == activeLayerId }?.id ?: layers.last().id
        )
    }
    val selectedLayer = layers.firstOrNull { it.id == selectedLayerId } ?: layers.last()
    val suggested = remember(selectedLayer.id, selectedLayer.frames.firstOrNull()?.elements?.size) {
        SmartPartMotionEngine.suggestPresetsForLayer(selectedLayer)
    }
    var selectedPreset by remember(selectedLayer.id) { mutableStateOf(suggested.first()) }
    var intensity by remember { mutableFloatStateOf(1.0f) }
    var cycles by remember { mutableFloatStateOf(1.0f) }
    var allFrames by remember { mutableStateOf(true) }

    Text("Target Layer", style = MaterialTheme.typography.labelLarge)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        layers.forEach { layer ->
            FilterChip(
                selected = selectedLayerId == layer.id,
                onClick = { selectedLayerId = layer.id },
                label = { Text(layer.name) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }

    Text("Recommended Motion", style = MaterialTheme.typography.labelLarge)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        suggested.take(4).forEach { preset ->
            FilterChip(
                selected = selectedPreset == preset,
                onClick = { selectedPreset = preset },
                label = { Text(preset.displayName) },
                leadingIcon = { Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("smart_motion_${preset.name.lowercase()}"),
            )
        }
    }

    Text("All Presets", style = MaterialTheme.typography.labelLarge)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SmartMotionPreset.entries.forEach { preset ->
            FilterChip(
                selected = selectedPreset == preset,
                onClick = { selectedPreset = preset },
                label = { Text(preset.displayName) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }

    Text(
        text = selectedPreset.description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Text("Intensity: ${(intensity * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
    Slider(value = intensity, onValueChange = { intensity = it }, valueRange = 0.25f..2.0f)

    Text("Loops across timeline: ${cycles.roundToInt()}", style = MaterialTheme.typography.labelMedium)
    Slider(value = cycles, onValueChange = { cycles = it }, valueRange = 1f..4f, steps = 2)

    SwitchOptionRow("Bake across all $frameCount frames", allFrames) { allFrames = it }

    Button(
        onClick = { onAnimateLayer(selectedLayer.id, selectedPreset, intensity, cycles.roundToInt().toFloat(), allFrames) },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("smart_studio_apply_motion_btn"),
    ) {
        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text("Animate \"${selectedLayer.name}\"")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LightingTabContent(
    onApplyLighting: (SceneLightingPreset, Float, Float) -> Unit,
    onClearLighting: () -> Unit,
) {
    var selectedPreset by remember { mutableStateOf(SceneLightingPreset.GOLDEN_SUNSET) }
    var intensity by remember(selectedPreset) { mutableFloatStateOf(selectedPreset.defaultIntensity) }
    var angleDeg by remember(selectedPreset) { mutableFloatStateOf(selectedPreset.angleDeg) }

    Text("Shared Scene Light", style = MaterialTheme.typography.labelLarge)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SceneLightingPreset.entries.forEach { preset ->
            FilterChip(
                selected = selectedPreset == preset,
                onClick = { selectedPreset = preset },
                label = { Text(preset.displayName) },
                leadingIcon = { Icon(Icons.Rounded.WbSunny, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("smart_light_${preset.name.lowercase()}"),
            )
        }
    }

    Text(
        text = "Casts matching directional shadows, sun-facing rim highlights, and mood tint across every visible subject.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Text("Light Strength: ${(intensity * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
    Slider(value = intensity, onValueChange = { intensity = it }, valueRange = 0.15f..1.0f)

    Text("Light Angle: ${angleDeg.roundToInt()}° (${if (angleDeg < -10f) "Left" else if (angleDeg > 10f) "Right" else "Overhead"})", style = MaterialTheme.typography.labelMedium)
    Slider(value = angleDeg, onValueChange = { angleDeg = it }, valueRange = -80f..80f)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedButton(
            onClick = onClearLighting,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("smart_studio_clear_light_btn"),
        ) {
            Text("Clear")
        }
        Button(
            onClick = { onApplyLighting(selectedPreset, intensity, angleDeg) },
            modifier = Modifier
                .weight(1.4f)
                .heightIn(min = 48.dp)
                .testTag("smart_studio_apply_light_btn"),
        ) {
            Icon(Icons.Rounded.LightMode, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Apply Light")
        }
    }
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun SwitchOptionRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
