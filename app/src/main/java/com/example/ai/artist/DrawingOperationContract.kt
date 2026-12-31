package com.example.ai.artist

import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.ProjectData
import java.util.UUID

const val DRAWING_OP_SCHEMA_VERSION = 1
const val MAX_ELEMENTS_PER_OP = 64
const val MAX_POINTS_PER_ELEMENT = 512

enum class DrawingOpStatus {
    SUCCEEDED,
    SKIPPED_DUPLICATE,
    VALIDATION_ERROR,
    NEEDS_CONFIRMATION,
    CANCELLED,
    FAILED,
}

/**
 * Versioned, structured result emitted for every native AI drawing/animation operation.
 * Ensures the agent never invents internal IDs and always receives explicit validation feedback.
 */
data class DrawingOpResult(
    val schemaVersion: Int = DRAWING_OP_SCHEMA_VERSION,
    val operationId: String,
    val tool: ArtistNativeToolKind,
    val status: DrawingOpStatus,
    val coordinateSpace: String = "NORMALIZED_0_1",
    val affectedLayerIds: List<String> = emptyList(),
    val affectedElementIds: List<String> = emptyList(),
    val affectedFrameIndices: List<Int> = emptyList(),
    val summary: String = "",
    val warnings: List<String> = emptyList(),
    val errors: List<String> = emptyList(),
    val recommendedNextInspection: ArtistViewportMode? = null,
)

/**
 * Named reversible AI transaction tracking exactly what the AI created/modified so
 * rolling back can undo an AI step cleanly while preserving subsequent user edits.
 */
data class DrawingTransaction(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val beforeSnapshot: ProjectData,
    val affectedLayerIds: Set<String> = emptySet(),
    val createdLayerIds: Set<String> = emptySet(),
    val createdElementIds: Set<String> = emptySet(),
    val affectedFrameIndices: Set<Int> = emptySet(),
    val opResults: List<DrawingOpResult> = emptyList(),
    val createdAtMs: Long = System.currentTimeMillis(),
)

data class ProgressiveExecutionConfig(
    val enabled: Boolean = true,
    /** Small UI-friendly yield between grouped drawing commits; not an API request delay. */
    val pacingDelayMs: Long = 0L,
    /** Group related elements to avoid a project commit for every individual stroke. */
    val maxElementsPerBatch: Int = 8,
)

data class ValidationOutcome(
    val isValid: Boolean,
    val errors: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
)

/**
 * Validates coordinates, payload bounds, and numeric ranges before any AI tool mutates the document.
 */
object DrawingOpValidator {

    fun validateCall(call: ArtistNativeToolCall, project: ProjectData): ValidationOutcome {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (!call.regionLeft.isFinite() || !call.regionTop.isFinite() ||
            !call.regionRight.isFinite() || !call.regionBottom.isFinite()
        ) {
            errors.add("Region coordinates must be finite numbers.")
        }
        if (!call.offsetX.isFinite() || !call.offsetY.isFinite() ||
            !call.scaleX.isFinite() || !call.scaleY.isFinite() || !call.rotationDeg.isFinite()
        ) {
            errors.add("Transform parameters must be finite numbers.")
        }
        if (!call.cameraCenterX.isFinite() || !call.cameraCenterY.isFinite() || !call.cameraZoom.isFinite()) {
            errors.add("Camera parameters must be finite numbers.")
        }
        if (!call.rigPivotX.isFinite() || !call.rigPivotY.isFinite() ||
            !call.rigJointX.isFinite() || !call.rigJointY.isFinite() ||
            !call.rigSwingStartDeg.isFinite() || !call.rigSwingEndDeg.isFinite()
        ) {
            errors.add("Rig parameters must be finite numbers.")
        }

        if (call.gridResolution.isNotBlank() &&
            com.example.ai.artist.spatial.SpatialGridResolution.fromToken(call.gridResolution) == null
        ) {
            errors.add("Unknown gridResolution \"${call.gridResolution}\". Valid: COARSE, MEDIUM, FINE, EXTRA_FINE.")
        }
        val callResolution = com.example.ai.artist.spatial.SpatialGridResolution.fromToken(call.gridResolution)
            ?: com.example.ai.artist.spatial.SpatialGridResolution.MEDIUM
        val callSpec = com.example.ai.artist.spatial.SpatialGridEngine.specFor(
            callResolution,
            (project.aspectRatio * 1000f).toInt().coerceAtLeast(100),
            1000,
        )
        if (call.regionCells.isNotEmpty()) {
            val cellCheck = com.example.ai.artist.spatial.SpatialGridEngine.validateCellIds(callSpec, call.regionCells)
            errors.addAll(cellCheck.errors)
            warnings.addAll(cellCheck.warnings)
        }
        if (call.centerX != null || call.centerY != null) {
            val cx = call.centerX
            val cy = call.centerY
            if (cx == null || cy == null || !cx.isFinite() || !cy.isFinite()) {
                errors.add("Tool centerX/centerY must both be finite numbers when specified.")
            } else if (cx < 0f || cx > 1f || cy < 0f || cy > 1f) {
                errors.add("Tool center ($cx, $cy) is outside normalized [0..1] canvas bounds.")
            }
        }
        if (call.radius != null && (!call.radius.isFinite() || call.radius <= 0f || call.radius > 1f)) {
            errors.add("Tool radius ${call.radius} must be finite and in (0..1].")
        }

        if (call.tool == ArtistNativeToolKind.DRAW_ELEMENTS) {
            if (call.elements.isEmpty()) {
                warnings.add("DRAW_ELEMENTS called with empty elements list.")
            } else if (call.elements.size > MAX_ELEMENTS_PER_OP) {
                errors.add("Element batch size ${call.elements.size} exceeds max $MAX_ELEMENTS_PER_OP.")
            }
            call.elements.forEachIndexed { idx, spec ->
                val elCheck = validateElementSpec(
                    spec = spec,
                    index = idx,
                    fallbackResolution = callResolution,
                    canvasWidth = (project.aspectRatio * 1000f).toInt().coerceAtLeast(100),
                    canvasHeight = 1000,
                    fallbackRegionCells = call.regionCells,
                    fallbackCenterX = call.centerX,
                    fallbackCenterY = call.centerY,
                    fallbackAttachTo = call.attachTo,
                )
                errors.addAll(elCheck.errors)
                warnings.addAll(elCheck.warnings)
            }
        }

        if (call.frameIndex >= 0 && call.frameIndex >= project.frameCount.coerceAtLeast(1) &&
            call.tool != ArtistNativeToolKind.SET_FRAME_SETTINGS
        ) {
            warnings.add("frameIndex ${call.frameIndex} clamped to valid range 0..${(project.frameCount - 1).coerceAtLeast(0)}.")
        }

        return ValidationOutcome(isValid = errors.isEmpty(), errors = errors, warnings = warnings)
    }

    fun validateElementSpec(
        spec: ArtistElementSpec,
        index: Int = 0,
        fallbackResolution: com.example.ai.artist.spatial.SpatialGridResolution = com.example.ai.artist.spatial.SpatialGridResolution.MEDIUM,
        canvasWidth: Int = 1000,
        canvasHeight: Int = 1000,
        fallbackRegionCells: List<Int> = emptyList(),
        fallbackCenterX: Float? = null,
        fallbackCenterY: Float? = null,
        fallbackAttachTo: String = "",
    ): ValidationOutcome {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (spec.gridResolution.isNotBlank() &&
            com.example.ai.artist.spatial.SpatialGridResolution.fromToken(spec.gridResolution) == null
        ) {
            errors.add("Element[$index] has unknown gridResolution \"${spec.gridResolution}\".")
        }
        val res = com.example.ai.artist.spatial.SpatialGridResolution.fromToken(spec.gridResolution) ?: fallbackResolution
        val gridSpec = com.example.ai.artist.spatial.SpatialGridEngine.specFor(res, canvasWidth, canvasHeight)

        // Only inherit tool-level center when the element provides neither center axis,
        // so partial malformed coordinates (e.g. centerX without centerY) are rejected.
        val hasElPartialCenter = (spec.centerX != null) != (spec.centerY != null)
        val effCells = spec.regionCells.ifEmpty { fallbackRegionCells }
        val effCenterX = if (spec.centerX == null && spec.centerY == null) fallbackCenterX else spec.centerX
        val effCenterY = if (spec.centerX == null && spec.centerY == null) fallbackCenterY else spec.centerY
        val effAttachTo = spec.attachTo.ifBlank { fallbackAttachTo }
        val hasSpatialAnchor = effCells.isNotEmpty() || (effCenterX != null && effCenterY != null) || effAttachTo.isNotBlank()
        if (hasElPartialCenter) {
            errors.add("Element[$index] must provide both centerX and centerY together.")
        } else if (spec.regionCells.isNotEmpty() || spec.centerX != null || spec.centerY != null) {
            val (_, hybridCheck) = com.example.ai.artist.spatial.SpatialGridEngine.resolveHybridPoint(
                spec = gridSpec,
                regionCells = effCells,
                explicitX = effCenterX,
                explicitY = effCenterY,
            )
            errors.addAll(hybridCheck.errors.map { "Element[$index] $it" })
            warnings.addAll(hybridCheck.warnings.map { "Element[$index] $it" })
        }
        if (spec.radius != null && (!spec.radius.isFinite() || spec.radius <= 0f || spec.radius > 1f)) {
            errors.add("Element[$index] radius ${spec.radius} must be finite and in (0..1].")
        }

        if (spec.points.isEmpty() && !hasSpatialAnchor) {
            errors.add("Element[$index] has no points (or spatial regionCells/center/attachTo).")
            return ValidationOutcome(false, errors, warnings)
        }
        if (spec.points.size > MAX_POINTS_PER_ELEMENT) {
            errors.add("Element[$index] has ${spec.points.size} points (max $MAX_POINTS_PER_ELEMENT).")
        }
        if (spec.points.isNotEmpty()) {
            val badPt = spec.points.indexOfFirst { !it.x.isFinite() || !it.y.isFinite() }
            if (badPt >= 0) {
                errors.add("Element[$index] point[$badPt] has non-finite coordinate (NaN/Infinity).")
            } else {
                val maxAbs = spec.points.maxOf { maxOf(kotlin.math.abs(it.x), kotlin.math.abs(it.y)) }
                if (maxAbs > 1.5f) {
                    warnings.add(
                        "Element[$index] coordinates are outside the normalized [0..1] space (max=$maxAbs). " +
                            "Use normalized 0..1 coordinates; the value will be rescaled.",
                    )
                }
            }
        }
        if (!spec.strokeWidth.isFinite() || spec.strokeWidth <= 0f) {
            warnings.add("Element[$index] strokeWidth invalid; clamping to safe range.")
        }
        if (!spec.opacity.isFinite()) {
            errors.add("Element[$index] opacity is non-finite.")
        }
        return ValidationOutcome(isValid = errors.isEmpty(), errors = errors, warnings = warnings)
    }

    fun isDocumentStale(expectedRevision: Long, currentRevision: Long): Boolean =
        expectedRevision != currentRevision

    /**
     * Deterministic lightweight document fingerprint used to detect concurrent user edits
     * between AI inspection and AI commit.
     */
    fun computeDocumentFingerprint(project: ProjectData, frameIndex: Int): Long {
        var h = 1469598103934665603L
        fun mix(v: Long) {
            h = (h xor v) * 1099511628211L
        }
        mix(project.id.hashCode().toLong())
        mix(project.frameCount.toLong())
        mix(project.layers.size.toLong())
        project.layers.forEach { layer ->
            mix(layer.id.hashCode().toLong())
            val frame = layer.frames.getOrNull(frameIndex)
            mix((frame?.elements?.size ?: 0).toLong())
            frame?.elements?.forEach { el ->
                mix(el.id.hashCode().toLong())
                mix(el.points.size.toLong())
            }
        }
        return h
    }
}

/**
 * Safe transaction rollback that undoes AI-authored layers/elements without erasing
 * unrelated user edits performed after the AI transaction ran.
 */
object TransactionUndoHelper {

    fun rollbackPreservingLaterEdits(
        currentProject: ProjectData,
        transaction: DrawingTransaction,
    ): ProjectData {
        // If no elements/layers were specifically tracked (e.g. transform/recolor/delete/settings),
        // restore only if current layers match untouched state; otherwise safely restore snapshot.
        val hasTrackedCreates = transaction.createdElementIds.isNotEmpty() || transaction.createdLayerIds.isNotEmpty()
        if (!hasTrackedCreates) {
            return transaction.beforeSnapshot
        }

        // Check if current project contains any brand-new elements added AFTER this transaction
        val beforeElementIds = transaction.beforeSnapshot.layers
            .flatMap { l -> l.frames.flatMap { f -> f.elements.map { it.id } } }
            .toSet()
        val knownIds = beforeElementIds + transaction.createdElementIds
        val hasLaterUserElements = currentProject.layers.any { layer ->
            layer.frames.any { frame ->
                frame.elements.any { it.id !in knownIds }
            }
        }

        if (!hasLaterUserElements) {
            return transaction.beforeSnapshot
        }

        // Selective rollback: remove only the layers and elements introduced by this AI transaction
        val filteredLayers = currentProject.layers
            .filterNot { it.id in transaction.createdLayerIds }
            .map { layer ->
                if (layer.id !in transaction.affectedLayerIds) {
                    layer
                } else {
                    val nextFrames: List<FrameData> = layer.frames.mapIndexed { fIdx, frame ->
                        if (transaction.affectedFrameIndices.isNotEmpty() && fIdx !in transaction.affectedFrameIndices) {
                            frame
                        } else {
                            frame.copy(elements = frame.elements.filterNot { it.id in transaction.createdElementIds })
                        }
                    }
                    layer.copy(frames = nextFrames)
                }
            }

        val finalLayers: List<LayerData> = filteredLayers.ifEmpty { transaction.beforeSnapshot.layers }
        return currentProject.copy(layers = finalLayers)
    }

    fun formatSummary(transaction: DrawingTransaction): String {
        val parts = buildList {
            if (transaction.createdElementIds.isNotEmpty()) add("${transaction.createdElementIds.size} element(s)")
            if (transaction.createdLayerIds.isNotEmpty()) add("${transaction.createdLayerIds.size} layer(s)")
            if (transaction.affectedFrameIndices.isNotEmpty()) {
                val sorted = transaction.affectedFrameIndices.sorted().map { "F${it + 1}" }
                add(if (sorted.size <= 3) sorted.joinToString(",") else "${sorted.first()}–${sorted.last()}")
            }
        }
        return if (parts.isEmpty()) transaction.name else "${transaction.name} (${parts.joinToString(" · ")})"
    }
}
