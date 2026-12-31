package com.example.desktop

import org.json.JSONArray
import org.json.JSONObject

/**
 * Versioned wire protocol models for WeAnimate Desktop Connect.
 * Protocol v1 runs JSON text envelopes over RFC 6455 WebSocket (/ws)
 * plus binary canvas preview frames (magic header 0x57 0x41 = "WA").
 */
object DesktopProtocol {
    const val PROTOCOL_VERSION = 1
    const val DEFAULT_PORT = 8765
    const val MAX_PORT_FALLBACK_ATTEMPTS = 20

    // Binary preview frame header:
    // [0..1] magic 'W', 'A'
    // [2]    frameType (1 = canvas JPEG, 2 = canvas PNG)
    // [3]    reserved flags
    // [4..7] frameIndex (big-endian int32)
    // [8..11] revision (big-endian int32)
    // [12..15] width (big-endian int32)
    // [16..19] height (big-endian int32)
    // [20..] image bytes
    const val BINARY_MAGIC_0: Byte = 0x57 // 'W'
    const val BINARY_MAGIC_1: Byte = 0x41 // 'A'
    const val BINARY_FRAME_JPEG: Byte = 1
    const val BINARY_FRAME_PNG: Byte = 2
    const val BINARY_HEADER_SIZE = 20

    const val MAX_JSON_PAYLOAD_BYTES = 2 * 1024 * 1024 // 2 MB
    const val MAX_UPLOAD_BYTES = 12 * 1024 * 1024 // 12 MB
    const val COMMAND_TIMEOUT_MS = 30_000L
    const val MAX_ACTIVE_SESSIONS = 16
}

enum class DesktopServerState {
    STOPPED,
    STARTING,
    RUNNING,
    ERROR,
}

enum class DesktopErrorCode(val code: String) {
    BAD_REQUEST("BAD_REQUEST"),
    UNAUTHORIZED("UNAUTHORIZED"),
    SESSION_EXPIRED("SESSION_EXPIRED"),
    SESSION_REVOKED("SESSION_REVOKED"),
    FORBIDDEN_ORIGIN("FORBIDDEN_ORIGIN"),
    RATE_LIMITED("RATE_LIMITED"),
    PAYLOAD_TOO_LARGE("PAYLOAD_TOO_LARGE"),
    PATH_REJECTED("PATH_REJECTED"),
    UNKNOWN_COMMAND("UNKNOWN_COMMAND"),
    NO_PROJECT("NO_PROJECT"),
    LOCKED_LAYER("LOCKED_LAYER"),
    INVALID_ARGUMENT("INVALID_ARGUMENT"),
    NOT_FOUND("NOT_FOUND"),
    INTERNAL_ERROR("INTERNAL_ERROR"),
}

data class DesktopSessionInfo(
    val sessionId: String,
    val deviceLabel: String,
    val remoteAddress: String,
    val connectedAtMs: Long,
    val lastSeenAtMs: Long,
    val expiresAtMs: Long,
    val revoked: Boolean = false,
    val activeConnections: Int = 0,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("sessionId", sessionId)
        .put("deviceLabel", deviceLabel)
        .put("remoteAddress", remoteAddress)
        .put("connectedAtMs", connectedAtMs)
        .put("lastSeenAtMs", lastSeenAtMs)
        .put("expiresAtMs", expiresAtMs)
        .put("revoked", revoked)
        .put("activeConnections", activeConnections)
}

data class DesktopReachableEndpoint(
    val label: String,
    val interfaceName: String,
    val url: String,
    val isLocalOnly: Boolean = false,
    val isPublic: Boolean = false,
)

data class DesktopServerStatus(
    val state: DesktopServerState = DesktopServerState.STOPPED,
    val hostIp: String? = null,
    val port: Int = DesktopProtocol.DEFAULT_PORT,
    val url: String? = null,
    val pairingUrl: String? = null,
    val pairingCode: String = "",
    val pairingExpiresAtMs: Long = 0L,
    val interfaceName: String? = null,
    val errorMessage: String? = null,
    val sessions: List<DesktopSessionInfo> = emptyList(),
    val activeSocketCount: Int = 0,
    val lastSecurityNotice: String? = null,
    val allowLoopbackFallback: Boolean = false,
    val tlsEnabled: Boolean = false,
    val tlsCertFingerprint: String? = null,
    val keepAliveInBackground: Boolean = true,
    val bindAllInterfaces: Boolean = false,
    val publicBaseUrl: String? = null,
    val reachableUrls: List<DesktopReachableEndpoint> = emptyList(),
) {
    val activeSessionCount: Int
        get() = sessions.count { !it.revoked }
}

data class DesktopCommandRequest(
    val protocolVersion: Int = DesktopProtocol.PROTOCOL_VERSION,
    val id: String,
    val opId: String = "",
    val command: String,
    val params: JSONObject = JSONObject(),
) {
    companion object {
        fun parse(rawJson: String): Result<DesktopCommandRequest> = runCatching {
            val obj = JSONObject(rawJson)
            val version = obj.optInt("v", DesktopProtocol.PROTOCOL_VERSION)
            if (version != DesktopProtocol.PROTOCOL_VERSION) {
                error("Unsupported protocol version $version (expected ${DesktopProtocol.PROTOCOL_VERSION})")
            }
            val cmd = obj.optString("command", "").trim()
            if (cmd.isEmpty()) error("Missing command")
            val id = obj.optString("id", "").trim().ifEmpty { "req_${System.nanoTime()}" }
            val opId = obj.optString("opId", "").trim()
            val params = obj.optJSONObject("params") ?: JSONObject()
            DesktopCommandRequest(
                protocolVersion = version,
                id = id,
                opId = opId,
                command = cmd,
                params = params,
            )
        }
    }
}

data class DesktopCommandResponse(
    val id: String,
    val opId: String = "",
    val command: String,
    val ok: Boolean,
    val message: String = "",
    val data: JSONObject = JSONObject(),
    val errorCode: DesktopErrorCode? = null,
    val revision: Int = 0,
    val deduplicated: Boolean = false,
) {
    fun toJsonString(): String = JSONObject()
        .put("v", DesktopProtocol.PROTOCOL_VERSION)
        .put("type", "response")
        .put("id", id)
        .put("opId", opId)
        .put("command", command)
        .put("ok", ok)
        .put("message", message)
        .put("revision", revision)
        .put("deduplicated", deduplicated)
        .put("data", data)
        .apply {
            if (errorCode != null) put("errorCode", errorCode.code)
        }
        .toString()
}

object DesktopEventBuilder {
    fun event(eventName: String, payload: JSONObject = JSONObject(), revision: Int = 0): String =
        JSONObject()
            .put("v", DesktopProtocol.PROTOCOL_VERSION)
            .put("type", "event")
            .put("event", eventName)
            .put("revision", revision)
            .put("timestampMs", System.currentTimeMillis())
            .put("data", payload)
            .toString()

    fun encodeBinaryFrame(
        imageBytes: ByteArray,
        isPng: Boolean,
        frameIndex: Int,
        revision: Int,
        width: Int,
        height: Int,
    ): ByteArray {
        val out = ByteArray(DesktopProtocol.BINARY_HEADER_SIZE + imageBytes.size)
        out[0] = DesktopProtocol.BINARY_MAGIC_0
        out[1] = DesktopProtocol.BINARY_MAGIC_1
        out[2] = if (isPng) DesktopProtocol.BINARY_FRAME_PNG else DesktopProtocol.BINARY_FRAME_JPEG
        out[3] = 0
        writeIntBE(out, 4, frameIndex)
        writeIntBE(out, 8, revision)
        writeIntBE(out, 12, width)
        writeIntBE(out, 16, height)
        System.arraycopy(imageBytes, 0, out, DesktopProtocol.BINARY_HEADER_SIZE, imageBytes.size)
        return out
    }

    private fun writeIntBE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = ((value ushr 24) and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 16) and 0xFF).toByte()
        buf[offset + 2] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 3] = (value and 0xFF).toByte()
    }
}

internal fun List<String>.toJsonArray(): JSONArray = JSONArray().also { arr -> forEach { arr.put(it) } }
