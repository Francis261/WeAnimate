package com.example.ai.artist

import com.example.data.model.DrawingTool
import com.example.data.model.ProjectData
import com.example.engine.AnimationQcEngine
import com.example.engine.RigWeightBrushEngine
import com.example.engine.SvgAndGameExportEngine
import org.json.JSONArray
import org.json.JSONObject

data class StudioBridgeRequest(
    val command: String,
    val sessionToken: String,
    val params: JSONObject = JSONObject(),
    val projectId: String? = null,
    val schemaVersion: Int = StudioToolBridge.SUPPORTED_SCHEMA_VERSION,
    val destructiveApproved: Boolean = false,
)

data class StudioBridgeSession(
    val sessionId: String,
    val token: String,
    val projectId: String,
    val allowedCommands: Set<String> = StudioToolBridge.SUPPORTED_COMMANDS.toSet(),
    val createdAtMs: Long = System.currentTimeMillis(),
    val expiresAtMs: Long = System.currentTimeMillis() + StudioToolBridge.DEFAULT_SESSION_TTL_MS,
    val revoked: Boolean = false,
    val cancelled: Boolean = false,
)

data class StudioBridgeResponse(
    val ok: Boolean,
    val command: String,
    val message: String,
    val data: JSONObject = JSONObject(),
    val updatedProject: ProjectData? = null,
    val undoSnapshot: ProjectData? = null,
)

/**
 * Project-scoped local agent tool bridge (Klad MCP-style command protocol, M8 / Phase E2).
 *
 * Security & safety invariants:
 * - Requires an explicit [authorizedToken] when bridge access is enabled.
 * - Strictly scoped to the in-memory [ProjectData] passed in (no arbitrary filesystem paths).
 * - Delegates all canvas/timeline/rig mutations through [AiArtistNativeToolExecutor] so
 *   schema validation, finite-coord guards, idempotency, and undo snapshots stay unified.
 */
object StudioToolBridge {

    const val SUPPORTED_SCHEMA_VERSION = 1
    const val MAX_PAYLOAD_BYTES = 64 * 1024
    const val DEFAULT_SESSION_TTL_MS = 30L * 60L * 1000L // 30 minutes

    val DESTRUCTIVE_COMMANDS: Set<String> = setOf(
        "studio.delete_layer",
        "studio.clear_layer",
    )

    val SUPPORTED_COMMANDS: List<String> = listOf(
        "studio.inspect",
        "studio.read_document",
        "studio.draw_stroke",
        "studio.edit_path",
        "studio.create_layer",
        "studio.add_annotation",
        "studio.resolve_annotation",
        "studio.create_rig",
        "studio.solve_ik",
        "studio.create_clip",
        "studio.analyze_motion",
        "studio.export_svg",
        "studio.export_godot_tres",
        "studio.qc_check",
    )

    fun createSession(
        projectId: String,
        allowedCommands: Set<String> = SUPPORTED_COMMANDS.toSet(),
        ttlMs: Long = DEFAULT_SESSION_TTL_MS,
        nowMs: Long = System.currentTimeMillis(),
    ): StudioBridgeSession {
        val bytes = ByteArray(18)
        java.security.SecureRandom().nextBytes(bytes)
        val token = bytes.joinToString("") { "%02x".format(it) }
        return StudioBridgeSession(
            sessionId = "br_${java.util.UUID.randomUUID().toString().take(10)}",
            token = token,
            projectId = projectId,
            allowedCommands = allowedCommands.intersect(SUPPORTED_COMMANDS.toSet()),
            createdAtMs = nowMs,
            expiresAtMs = nowMs + ttlMs.coerceIn(1_000L, 24L * 60L * 60L * 1000L),
        )
    }

    fun revokeSession(session: StudioBridgeSession): StudioBridgeSession =
        session.copy(revoked = true)

    fun cancelSession(session: StudioBridgeSession): StudioBridgeSession =
        session.copy(cancelled = true)

    /**
     * P1.1: Full session-authenticated dispatcher enforcing:
     * - active session (not revoked, not cancelled, not expired)
     * - strict project isolation (`request.projectId == session.projectId` and `project.id == session.projectId`)
     * - allowed-commands scope
     * - schema version and payload byte size limits
     * - explicit confirmation for destructive operations
     */
    fun dispatchWithSession(
        project: ProjectData,
        request: StudioBridgeRequest,
        session: StudioBridgeSession?,
        bridgeEnabled: Boolean = true,
        activeFrameIndex: Int = 0,
        activeLayerIndex: Int = 0,
        nowMs: Long = System.currentTimeMillis(),
    ): StudioBridgeResponse {
        val cmd = request.command.trim().lowercase()
        if (!bridgeEnabled) {
            return StudioBridgeResponse(false, cmd, "Local agent bridge is disabled by user setting.")
        }
        if (session == null) {
            return StudioBridgeResponse(false, cmd, "No active bridge session.")
        }
        if (session.revoked) {
            return StudioBridgeResponse(false, cmd, "Bridge session has been revoked.")
        }
        if (session.cancelled) {
            return StudioBridgeResponse(false, cmd, "Bridge session was cancelled.")
        }
        if (nowMs >= session.expiresAtMs) {
            return StudioBridgeResponse(false, cmd, "Bridge session expired.")
        }
        if (request.sessionToken != session.token) {
            return StudioBridgeResponse(false, cmd, "Unauthorized bridge session token.")
        }
        if (request.schemaVersion != SUPPORTED_SCHEMA_VERSION) {
            return StudioBridgeResponse(false, cmd, "Unsupported bridge schema version ${request.schemaVersion} (expected $SUPPORTED_SCHEMA_VERSION).")
        }
        if (project.id != session.projectId || (request.projectId != null && request.projectId != session.projectId)) {
            return StudioBridgeResponse(false, cmd, "Project isolation denied: session is scoped to a different project.")
        }
        val payloadBytes = request.params.toString().toByteArray(Charsets.UTF_8).size
        if (payloadBytes > MAX_PAYLOAD_BYTES) {
            return StudioBridgeResponse(false, cmd, "Payload too large ($payloadBytes bytes; max $MAX_PAYLOAD_BYTES bytes).")
        }
        if (cmd !in session.allowedCommands) {
            return StudioBridgeResponse(false, cmd, "Command \"$cmd\" is not authorized for this session.")
        }
        if (cmd in DESTRUCTIVE_COMMANDS && !request.destructiveApproved) {
            return StudioBridgeResponse(false, cmd, "Destructive command \"$cmd\" requires explicit user approval.")
        }
        return dispatch(
            project = project,
            request = request,
            authorizedToken = session.token,
            bridgeEnabled = bridgeEnabled,
            activeFrameIndex = activeFrameIndex,
            activeLayerIndex = activeLayerIndex,
        )
    }

    fun dispatch(
        project: ProjectData,
        request: StudioBridgeRequest,
        authorizedToken: String?,
        bridgeEnabled: Boolean = true,
        activeFrameIndex: Int = 0,
        activeLayerIndex: Int = 0,
    ): StudioBridgeResponse {
        val cmd = request.command.trim().lowercase()
        if (!bridgeEnabled) {
            return StudioBridgeResponse(
                ok = false,
                command = cmd,
                message = "Local agent bridge is disabled by user setting.",
            )
        }
        if (authorizedToken.isNullOrBlank() || request.sessionToken != authorizedToken) {
            return StudioBridgeResponse(
                ok = false,
                command = cmd,
                message = "Unauthorized bridge session token.",
            )
        }
        if (cmd !in SUPPORTED_COMMANDS) {
            return StudioBridgeResponse(
                ok = false,
                command = cmd,
                message = "Unsupported command \"$cmd\".",
                data = JSONObject().put("supported", JSONArray(SUPPORTED_COMMANDS)),
            )
        }

        // Guard against arbitrary filesystem path arguments & path traversal
        for (forbiddenKey in listOf("path", "filePath", "outputPath", "dir", "directory")) {
            if (request.params.has(forbiddenKey)) {
                return StudioBridgeResponse(
                    ok = false,
                    command = cmd,
                    message = "Rejected \"$forbiddenKey\": bridge commands are strictly project-scoped.",
                )
            }
        }
        val rawParams = request.params.toString()
        if (rawParams.toByteArray(Charsets.UTF_8).size > MAX_PAYLOAD_BYTES) {
            return StudioBridgeResponse(false, cmd, "Payload exceeds max size ($MAX_PAYLOAD_BYTES bytes).")
        }
        if (rawParams.contains("../") || rawParams.contains("..\\")) {
            return StudioBridgeResponse(false, cmd, "Rejected path traversal sequence in parameters.")
        }

        return when (cmd) {
            "studio.inspect" -> {
                val snap = AiStudioInspector.buildStudioSnapshot(
                    project = project,
                    currentFrameIndex = activeFrameIndex,
                    activeLayerIndex = activeLayerIndex,
                    activeTool = DrawingTool.DRAW,
                    brushColorArgb = 0xFF16161DL,
                    brushSizeNorm = 0.012f,
                    selectedElementCount = 0,
                    symbols = emptyList(),
                )
                StudioBridgeResponse(
                    ok = true,
                    command = cmd,
                    message = "Inspected \"${project.title}\".",
                    data = JSONObject()
                        .put("title", project.title)
                        .put("frameCount", project.frameCount)
                        .put("layerCount", project.layers.size)
                        .put("skeletonCount", project.skeletons.size)
                        .put("clipCount", project.animationClips.size)
                        .put("activeAnnotations", JSONArray(snap.activeAnnotations))
                        .put("skeletonSummary", snap.skeletonSummary)
                        .put("clipSummary", snap.clipSummary),
                )
            }

            "studio.read_document" -> {
                val layersArr = JSONArray()
                project.layers.forEach { layer ->
                    val frameCounts = JSONArray()
                    layer.frames.forEach { frameCounts.put(it.elements.size) }
                    layersArr.put(
                        JSONObject()
                            .put("id", layer.id)
                            .put("name", layer.name)
                            .put("visible", layer.isVisible)
                            .put("locked", layer.isLocked)
                            .put("frameElementCounts", frameCounts)
                    )
                }
                val (cw, ch) = SvgAndGameExportEngine.resolveCanvasDims(project)
                StudioBridgeResponse(
                    ok = true,
                    command = cmd,
                    message = "Read document structure.",
                    data = JSONObject()
                        .put("title", project.title)
                        .put("width", cw)
                        .put("height", ch)
                        .put("fps", project.fps)
                        .put("layers", layersArr),
                )
            }

            "studio.draw_stroke" -> {
                val ptsArr = request.params.optJSONArray("points")
                if (ptsArr == null || ptsArr.length() < 2) {
                    return StudioBridgeResponse(false, cmd, "Provide at least 2 points in \"points\".")
                }
                val pts = mutableListOf<ArtistPoint>()
                for (i in 0 until ptsArr.length()) {
                    val p = ptsArr.optJSONObject(i) ?: return StudioBridgeResponse(false, cmd, "Invalid point at index $i.")
                    val x = p.optDouble("x", Double.NaN).toFloat()
                    val y = p.optDouble("y", Double.NaN).toFloat()
                    if (!x.isFinite() || !y.isFinite() || x !in 0f..1f || y !in 0f..1f) {
                        return StudioBridgeResponse(false, cmd, "Point $i out of normalized [0..1] bounds.")
                    }
                    pts.add(ArtistPoint(x, y))
                }
                val call = ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                    operationId = request.params.optString("operationId", "").trim(),
                    layerName = request.params.optString("layerName", "").trim(),
                    frameIndex = request.params.optInt("frameIndex", activeFrameIndex),
                    elements = listOf(
                        ArtistElementSpec(
                            shape = "PATH",
                            points = pts,
                            colorHex = request.params.optString("colorHex", "#16161D"),
                            strokeWidth = request.params.optDouble("strokeWidthNorm", 0.012).toFloat(),
                            label = request.params.optString("label", "Bridge Stroke"),
                            partId = request.params.optString("partId", ""),
                            characterId = request.params.optString("characterId", ""),
                        )
                    ),
                )
                executeViaNative(project, cmd, call, activeFrameIndex, activeLayerIndex)
            }

            "studio.edit_path" -> {
                val call = ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.EDIT_PATH_POINTS,
                    layerName = request.params.optString("layerName", "").trim(),
                    frameIndex = request.params.optInt("frameIndex", activeFrameIndex),
                    targetLabel = request.params.optString("targetLabel", "").trim(),
                    pathEditMode = request.params.optString("mode", "SMOOTH").trim(),
                    pointIndex = request.params.optInt("pointIndex", 0),
                    targetX = request.params.optDouble("x", 0.5).toFloat(),
                    targetY = request.params.optDouble("y", 0.5).toFloat(),
                    tolerance = request.params.optDouble("tolerance", 0.004).toFloat(),
                )
                executeViaNative(project, cmd, call, activeFrameIndex, activeLayerIndex)
            }

            "studio.create_layer" -> {
                val name = request.params.optString("name", "Bridge Layer").trim().ifBlank { "Bridge Layer" }
                val call = ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.CREATE_LAYER,
                    layerName = name,
                )
                executeViaNative(project, cmd, call, activeFrameIndex, activeLayerIndex)
            }

            "studio.add_annotation" -> {
                val call = ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.ADD_ANNOTATION,
                    annotationText = request.params.optString("text", ""),
                    targetX = request.params.optDouble("x", 0.5).toFloat(),
                    targetY = request.params.optDouble("y", 0.5).toFloat(),
                    frameIndex = request.params.optInt("frameIndex", -1),
                    layerName = request.params.optString("layerName", ""),
                )
                executeViaNative(project, cmd, call, activeFrameIndex, activeLayerIndex)
            }

            "studio.resolve_annotation" -> {
                val call = ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.RESOLVE_ANNOTATION,
                    annotationId = request.params.optString("id", ""),
                    annotationText = request.params.optString("text", ""),
                )
                executeViaNative(project, cmd, call, activeFrameIndex, activeLayerIndex)
            }

            "studio.create_rig" -> {
                val preset = request.params.optString("preset", "ARM").uppercase()
                val rigName = request.params.optString("name", if (preset == "HUMANOID") "Humanoid Rig" else "Arm Rig")
                val rig = if (preset == "HUMANOID") {
                    RigWeightBrushEngine.createHumanoidRig(rigName)
                } else {
                    RigWeightBrushEngine.createArmRig(rigName)
                }
                val updated = project.copy(skeletons = project.skeletons + rig)
                StudioBridgeResponse(
                    ok = true,
                    command = cmd,
                    message = "Created $preset rig \"${rig.name}\" (${rig.bones.size} bones).",
                    data = JSONObject().put("skeletonId", rig.id).put("boneCount", rig.bones.size),
                    updatedProject = updated,
                    undoSnapshot = project,
                )
            }

            "studio.solve_ik" -> {
                val call = ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.SOLVE_IK,
                    skeletonName = request.params.optString("skeletonName", ""),
                    ikTargetName = request.params.optString("ikTargetName", ""),
                    targetX = request.params.optDouble("x", 0.5).toFloat(),
                    targetY = request.params.optDouble("y", 0.5).toFloat(),
                )
                executeViaNative(project, cmd, call, activeFrameIndex, activeLayerIndex)
            }

            "studio.create_clip" -> {
                val call = ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.CREATE_ANIMATION_CLIP,
                    clipName = request.params.optString("name", "Walk Cycle"),
                    clipActionType = request.params.optString("actionType", "WALK"),
                    frameIndex = request.params.optInt("startFrame", activeFrameIndex),
                    frameCount = request.params.optInt("frameCount", project.frameCount),
                    fps = request.params.optInt("fps", project.fps),
                )
                executeViaNative(project, cmd, call, activeFrameIndex, activeLayerIndex)
            }

            "studio.analyze_motion" -> {
                val call = ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.ANALYZE_MOTION,
                    layerName = request.params.optString("layerName", ""),
                    targetLabel = request.params.optString("partId", ""),
                )
                executeViaNative(project, cmd, call, activeFrameIndex, activeLayerIndex)
            }

            "studio.export_svg" -> {
                val fi = request.params.optInt("frameIndex", activeFrameIndex)
                val svg = SvgAndGameExportEngine.exportFrameToSvg(project, fi)
                StudioBridgeResponse(
                    ok = true,
                    command = cmd,
                    message = "Generated vector SVG for frame ${fi + 1}.",
                    data = JSONObject().put("svg", svg).put("frameIndex", fi),
                )
            }

            "studio.export_godot_tres" -> {
                val tres = SvgAndGameExportEngine.exportGodotSpriteFramesTres(project)
                val atlasJson = SvgAndGameExportEngine.exportAtlasMetadataJson(project)
                StudioBridgeResponse(
                    ok = true,
                    command = cmd,
                    message = "Generated Godot SpriteFrames resource and atlas metadata.",
                    data = JSONObject().put("tres", tres).put("atlasJson", atlasJson),
                )
            }

            "studio.qc_check" -> {
                val fi = request.params.optInt("frameIndex", activeFrameIndex)
                val report = AnimationQcEngine.evaluateProject(
                    project = project,
                    focusFrameIndex = fi,
                    partIdToTrack = request.params.optString("partId", "").ifBlank { null },
                )
                val findingsArr = JSONArray()
                report.findings.forEach { f ->
                    findingsArr.put(
                        JSONObject()
                            .put("category", f.category.name)
                            .put("severity", f.severity.name)
                            .put("message", f.message)
                            .put("suggestedFix", f.suggestedFix)
                    )
                }
                StudioBridgeResponse(
                    ok = true,
                    command = cmd,
                    message = "QC score ${report.score}/100 (${if (report.passedGate) "PASS" else "NEEDS FIX"}).",
                    data = JSONObject()
                        .put("score", report.score)
                        .put("passedGate", report.passedGate)
                        .put("findings", findingsArr),
                )
            }

            else -> StudioBridgeResponse(false, cmd, "Unhandled command.")
        }
    }

    private fun executeViaNative(
        project: ProjectData,
        command: String,
        call: ArtistNativeToolCall,
        activeFrameIndex: Int,
        activeLayerIndex: Int,
    ): StudioBridgeResponse {
        val result = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = ArtistTaskState(
                originalRequest = "Bridge: $command",
                mainObjective = "Execute project-scoped bridge command $command",
            ),
            frameIndex = activeFrameIndex,
            initialActiveLayerIndex = activeLayerIndex,
            calls = listOf(call),
        )
        val ok = result.errors.isEmpty()
        val msg = if (ok) result.appliedOps.joinToString("; ").ifBlank { "OK" } else result.errors.joinToString("; ")
        return StudioBridgeResponse(
            ok = ok,
            command = command,
            message = msg,
            data = JSONObject()
                .put("applied", JSONArray(result.appliedOps))
                .put("errors", JSONArray(result.errors)),
            updatedProject = if (ok) result.updatedProject else null,
            undoSnapshot = if (ok) project else null,
        )
    }
}
