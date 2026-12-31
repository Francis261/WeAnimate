package com.example.desktop

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Backend contract injected into [DesktopConnectServer] so networking stays decoupled
 * from Android UI / ViewModels and can be unit-tested cleanly on JVM.
 */
interface DesktopServerBackend {
    /** Reads a static asset relative to `assets/desktop/`, returning null if not found. */
    fun loadStaticAsset(relativePath: String): Pair<String, ByteArray>?

    /** Executes an authenticated JSON command against the authoritative editor engine. */
    suspend fun handleCommand(
        request: DesktopCommandRequest,
        session: DesktopSessionInfo,
    ): DesktopCommandResponse

    /** Returns initial full editor + project state payload sent right after WS auth succeeds. */
    suspend fun buildInitialState(session: DesktopSessionInfo): JSONObject

    /** Resolves an authorized exported file inside the app's exports directory. */
    fun resolveExportFile(fileName: String): File? = null

    /** Resolves an authorized project thumbnail file inside the app's thumbs directory. */
    fun resolveProjectThumbnail(projectId: String): File? = null

    /** Handles a validated binary image upload (PNG/JPEG/WEBP) from an authenticated desktop client. */
    suspend fun handleImageUpload(
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        session: DesktopSessionInfo,
    ): DesktopCommandResponse = DesktopCommandResponse(
        id = "upload",
        command = "asset.upload_image",
        ok = false,
        message = "Image upload is not enabled.",
        errorCode = DesktopErrorCode.NOT_FOUND,
    )

    /** Invoked on server state/session changes so Android UI updates reactively. */
    fun onStatusChanged() {}

    /** Invoked when a client successfully authenticates on WebSocket (e.g., to push live frame preview). */
    fun onClientAuthenticated(clientId: String, session: DesktopSessionInfo) {}
}

/**
 * Zero-dependency embedded HTTP/1.1 + RFC 6455 WebSocket server for WeAnimate Desktop Connect.
 *
 * Security invariants:
 * - Binds specifically to the discovered private LAN IP (or 127.0.0.1 in loopback test mode).
 * - Session tokens are carried in `Authorization: Bearer` headers or WS post-connect `auth` frame
 *   (never placed in URL query strings).
 * - Rejects cross-origin browser requests (no wildcard CORS on authenticated endpoints).
 * - Rate-limits HTTP requests and WS commands per IP/session.
 * - Confines all static, export, and thumbnail lookups to canonical base directories.
 * - Uses per-socket write locks so JSON events and binary canvas frames never interleave.
 */
class DesktopConnectServer(
    val security: DesktopSecurityManager,
    private val backend: DesktopServerBackend,
    private val preferredPort: Int = DesktopProtocol.DEFAULT_PORT,
    private val allowLoopbackFallback: Boolean = false,
    private val bindHostOverride: String? = null,
    private val useTls: Boolean = false,
    private val unauthTimeoutMs: Long = 10_000L,
    private val idleClientTimeoutMs: Long = 300_000L,
    private val heartbeatIntervalMs: Long = 20_000L,
    private val allowAnyInterface: Boolean = false,
    initialPublicBaseUrl: String? = null,
) {
    private val tag = "WeAnimateDesktopSrv"
    private var scope: CoroutineScope? = null
    private var acceptJob: Job? = null
    private var heartbeatJob: Job? = null
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var state: DesktopServerState = DesktopServerState.STOPPED

    @Volatile
    private var hostIp: String? = null

    @Volatile
    private var boundAllInterfaces: Boolean = false

    @Volatile
    private var publicBaseUrl: String? = initialPublicBaseUrl?.let { DesktopSecurityManager.normalizePublicBaseUrl(it) }

    @Volatile
    private var interfaceName: String? = null

    @Volatile
    private var boundPort: Int = preferredPort

    @Volatile
    private var errorMessage: String? = null

    @Volatile
    private var lastSecurityNotice: String? = null

    @Volatile
    private var tlsFingerprint: String? = null

    init {
        security.setAllowedPublicOrigin(publicBaseUrl)
    }

    fun setPublicBaseUrl(rawUrl: String?): Boolean {
        if (rawUrl.isNullOrBlank()) {
            publicBaseUrl = null
            security.setAllowedPublicOrigin(null)
            backend.onStatusChanged()
            return true
        }
        val normalized = DesktopSecurityManager.normalizePublicBaseUrl(rawUrl) ?: return false
        publicBaseUrl = normalized
        security.setAllowedPublicOrigin(normalized)
        backend.onStatusChanged()
        return true
    }

    private val clientSeq = AtomicInteger(1)
    private val clients = ConcurrentHashMap<String, WsClient>()
    private val inFlightOps = ConcurrentHashMap<String, CompletableDeferred<String>>()

    inner class WsClient(
        val clientId: String,
        val socket: Socket,
        private val out: OutputStream,
        @Volatile var session: DesktopSessionInfo? = null,
        val connectedAtMs: Long = System.currentTimeMillis(),
        @Volatile var lastActivityMs: Long = System.currentTimeMillis(),
    ) {
        private val writeLock = Any()

        @Volatile
        var closed: Boolean = false

        fun touch() {
            lastActivityMs = System.currentTimeMillis()
        }

        fun sendText(text: String): Boolean = sendFrame(opcode = 0x1, payload = text.toByteArray(Charsets.UTF_8))

        fun sendBinary(bytes: ByteArray): Boolean = sendFrame(opcode = 0x2, payload = bytes)

        fun sendPing(): Boolean = sendFrame(opcode = 0x9, payload = ByteArray(0))

        fun sendPong(payload: ByteArray): Boolean = sendFrame(opcode = 0xA, payload = payload)

        fun sendClose(code: Int = 1000, reason: String = "") {
            val reasonBytes = reason.toByteArray(Charsets.UTF_8).take(120).toByteArray()
            val body = ByteArray(2 + reasonBytes.size)
            body[0] = ((code ushr 8) and 0xFF).toByte()
            body[1] = (code and 0xFF).toByte()
            System.arraycopy(reasonBytes, 0, body, 2, reasonBytes.size)
            sendFrame(opcode = 0x8, payload = body)
            closeSilently()
        }

        private fun sendFrame(opcode: Int, payload: ByteArray): Boolean {
            if (closed || socket.isClosed) return false
            return try {
                synchronized(writeLock) {
                    if (closed || socket.isClosed) return false
                    out.write(0x80 or (opcode and 0x0F))
                    val len = payload.size
                    when {
                        len <= 125 -> out.write(len)
                        len <= 65535 -> {
                            out.write(126)
                            out.write((len ushr 8) and 0xFF)
                            out.write(len and 0xFF)
                        }
                        else -> {
                            out.write(127)
                            val l = len.toLong()
                            for (shift in 56 downTo 0 step 8) {
                                out.write(((l ushr shift) and 0xFFL).toInt())
                            }
                        }
                    }
                    if (len > 0) out.write(payload)
                    out.flush()
                }
                true
            } catch (t: Throwable) {
                if (!closed && state == DesktopServerState.RUNNING) {
                    Log.w(tag, "WS send failed for $clientId (opcode=$opcode): ${t.javaClass.simpleName}: ${t.message}")
                }
                closeSilently()
                false
            }
        }

        fun closeSilently() {
            if (closed) return
            closed = true
            runCatching { socket.close() }
        }
    }

    fun start(): Result<DesktopServerStatus> = synchronized(this) {
        if (state == DesktopServerState.RUNNING) {
            return Result.success(currentStatus())
        }
        state = DesktopServerState.STARTING
        errorMessage = null
        val allEndpoints = LocalNetworkDiscovery.discoverAllReachableAddresses(includeLoopback = true)
        val bindAddress: String
        val displayEndpoint: LocalNetworkDiscovery.LanEndpoint?
        val bindAll: Boolean

        if (!bindHostOverride.isNullOrBlank()) {
            bindAddress = bindHostOverride
            bindAll = bindHostOverride == LocalNetworkDiscovery.WILDCARD_IPV4
            displayEndpoint = if (bindAll) {
                allEndpoints.firstOrNull { !it.isLoopback } ?: allEndpoints.firstOrNull()
            } else {
                LocalNetworkDiscovery.LanEndpoint(
                    ipAddress = bindHostOverride,
                    interfaceName = if (bindHostOverride == "127.0.0.1") "loopback" else "custom",
                    isPrivateLan = bindHostOverride.startsWith("10.") || bindHostOverride.startsWith("192.168.") || bindHostOverride.startsWith("172."),
                    isLoopback = bindHostOverride == "127.0.0.1",
                )
            }
        } else if (allowAnyInterface) {
            bindAddress = LocalNetworkDiscovery.WILDCARD_IPV4
            bindAll = true
            displayEndpoint = allEndpoints.firstOrNull { !it.isLoopback } ?: LocalNetworkDiscovery.LanEndpoint(
                ipAddress = "127.0.0.1",
                interfaceName = "loopback",
                isPrivateLan = false,
                isLoopback = true,
                kindLabel = "Localhost (Tunnel)",
            )
        } else {
            val best = LocalNetworkDiscovery.discoverBestLanAddress(allowLoopbackFallback = allowLoopbackFallback)
            bindAddress = best?.ipAddress.orEmpty()
            bindAll = false
            displayEndpoint = best
        }

        if (displayEndpoint == null || bindAddress.isEmpty()) {
            state = DesktopServerState.ERROR
            errorMessage = "No active network interface detected. Enable Wi-Fi, Hotspot, Mobile Data, VPN, or allow all-interface tunnel hosting."
            backend.onStatusChanged()
            return Result.failure(IllegalStateException(errorMessage))
        }

        return try {
            val extraSanIps = allEndpoints.map { it.ipAddress }.filter { !LocalNetworkDiscovery.isLoopbackAddress(it) }
            val sslBundle = if (useTls) {
                DesktopTlsGenerator.createSslBundle(displayEndpoint.ipAddress, extraIps = extraSanIps)
            } else {
                null
            }
            val ss = LocalNetworkDiscovery.bindAvailableSocket(
                bindHost = bindAddress,
                preferredPort = preferredPort,
                serverSocketFactory = sslBundle?.let { bundle ->
                    { port, addr ->
                        val sslSock = bundle.sslContext.serverSocketFactory.createServerSocket(port, 32, addr)
                            as javax.net.ssl.SSLServerSocket
                        val preferred = sslSock.supportedProtocols.filter { it == "TLSv1.3" || it == "TLSv1.2" }
                        if (preferred.isNotEmpty()) {
                            sslSock.enabledProtocols = preferred.toTypedArray()
                        }
                        sslSock
                    }
                },
            )
            serverSocket = ss
            hostIp = displayEndpoint.ipAddress
            boundAllInterfaces = bindAll
            interfaceName = if (bindAll && displayEndpoint.isLoopback) {
                "All Interfaces (Tunnel Ready)"
            } else if (bindAll) {
                "${displayEndpoint.kindLabel} + All"
            } else {
                displayEndpoint.interfaceName
            }
            boundPort = ss.localPort
            tlsFingerprint = sslBundle?.certSha256Fingerprint
            security.regeneratePairingCode()
            state = DesktopServerState.RUNNING
            errorMessage = null
            lastSecurityNotice = null

            val newScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            scope = newScope
            acceptJob = newScope.launch { runAcceptLoop(ss, newScope) }
            heartbeatJob = newScope.launch {
                val stepMs = minOf(heartbeatIntervalMs, unauthTimeoutMs.coerceAtLeast(200L), 5_000L)
                var lastPingAt = System.currentTimeMillis()
                while (isActive && state == DesktopServerState.RUNNING) {
                    kotlinx.coroutines.delay(stepMs)
                    val now = System.currentTimeMillis()
                    val shouldPing = now - lastPingAt >= heartbeatIntervalMs
                    if (shouldPing) lastPingAt = now
                    clients.values.toList().forEach { c ->
                        if (c.session == null && now - c.connectedAtMs > unauthTimeoutMs) {
                            runCatching { c.sendClose(4408, "Authentication timeout") }
                            removeClient(c)
                        } else if (c.session != null && now - c.lastActivityMs > idleClientTimeoutMs) {
                            runCatching { c.sendClose(1001, "Idle timeout") }
                            removeClient(c)
                        } else if (shouldPing && !c.sendPing()) {
                            removeClient(c)
                        }
                    }
                }
            }
            backend.onStatusChanged()
            Result.success(currentStatus())
        } catch (t: Throwable) {
            state = DesktopServerState.ERROR
            errorMessage = t.message ?: "Failed to start Desktop Connect server."
            tlsFingerprint = null
            runCatching { serverSocket?.close() }
            serverSocket = null
            backend.onStatusChanged()
            Result.failure(t)
        }
    }

    fun stop() {
        synchronized(this) {
            if (state == DesktopServerState.STOPPED) return
            state = DesktopServerState.STOPPED
            errorMessage = null
            val activeClients = clients.values.toList()
            clients.clear()
            activeClients.forEach { c ->
                c.session?.let { security.onSocketDisconnected(it.sessionId) }
                runCatching { c.sendClose(1001, "Server stopped") }
                c.closeSilently()
            }
            inFlightOps.values.forEach { it.cancel() }
            inFlightOps.clear()
            runCatching { serverSocket?.close() }
            serverSocket = null
            heartbeatJob?.cancel()
            heartbeatJob = null
            acceptJob?.cancel()
            acceptJob = null
            scope?.cancel()
            scope = null
            backend.onStatusChanged()
        }
    }

    fun regeneratePairingCode(): String {
        val code = security.regeneratePairingCode()
        backend.onStatusChanged()
        return code
    }

    fun revokeSession(sessionId: String): Boolean {
        val ok = security.revokeSession(sessionId)
        if (ok) {
            lastSecurityNotice = "Disconnected desktop session."
            val targets = clients.values.filter { it.session?.sessionId == sessionId }
            targets.forEach { c ->
                c.sendText(
                    DesktopEventBuilder.event(
                        "session.revoked",
                        JSONObject().put("message", "Session was disconnected from Android."),
                    )
                )
                c.sendClose(4403, "Session revoked")
                removeClient(c)
            }
            backend.onStatusChanged()
        }
        return ok
    }

    fun revokeAllSessions() {
        security.revokeAllSessions()
        lastSecurityNotice = "All desktop sessions disconnected."
        clients.values.toList().forEach { c ->
            c.sendText(
                DesktopEventBuilder.event(
                    "session.revoked",
                    JSONObject().put("message", "All sessions were disconnected from Android."),
                )
            )
            c.sendClose(4403, "Session revoked")
            removeClient(c)
        }
        backend.onStatusChanged()
    }

    fun currentStatus(): DesktopServerStatus {
        val scheme = if (useTls) "https" else "http"
        val isRunning = state == DesktopServerState.RUNNING
        val configuredPublic = publicBaseUrl
        val reachable = mutableListOf<DesktopReachableEndpoint>()
        if (isRunning) {
            if (!configuredPublic.isNullOrBlank()) {
                reachable += DesktopReachableEndpoint(
                    label = "Public / Tunnel",
                    interfaceName = "public",
                    url = configuredPublic,
                    isLocalOnly = false,
                    isPublic = true,
                )
            }
            if (boundAllInterfaces) {
                LocalNetworkDiscovery.discoverAllReachableAddresses(includeLoopback = true).forEach { ep ->
                    reachable += DesktopReachableEndpoint(
                        label = ep.kindLabel,
                        interfaceName = ep.interfaceName,
                        url = "$scheme://${ep.ipAddress}:$boundPort",
                        isLocalOnly = ep.isLoopback,
                        isPublic = !ep.isPrivateLan && !ep.isLoopback,
                    )
                }
            } else if (hostIp != null) {
                val isLoop = LocalNetworkDiscovery.isLoopbackAddress(hostIp)
                reachable += DesktopReachableEndpoint(
                    label = if (isLoop) "Localhost (Tunnel)" else "Local Network",
                    interfaceName = interfaceName ?: "network",
                    url = "$scheme://$hostIp:$boundPort",
                    isLocalOnly = isLoop,
                    isPublic = false,
                )
            }
        }
        val activeUrl = if (isRunning) {
            configuredPublic ?: reachable.firstOrNull { !it.isLocalOnly }?.url
                ?: hostIp?.let { "$scheme://$it:$boundPort" }
        } else null
        val code = if (isRunning) security.pairingCode() else ""
        val pairUrl = if (activeUrl != null && code.isNotEmpty()) "$activeUrl/?pair=$code" else null
        return DesktopServerStatus(
            state = state,
            hostIp = hostIp,
            port = boundPort,
            url = activeUrl,
            pairingUrl = pairUrl,
            pairingCode = code,
            pairingExpiresAtMs = if (isRunning) security.pairingExpiryMs() else 0L,
            interfaceName = interfaceName,
            errorMessage = errorMessage,
            sessions = security.listSessions(),
            activeSocketCount = clients.values.count { it.session != null && !it.closed },
            lastSecurityNotice = lastSecurityNotice,
            allowLoopbackFallback = allowLoopbackFallback,
            tlsEnabled = useTls,
            tlsCertFingerprint = tlsFingerprint,
            bindAllInterfaces = boundAllInterfaces,
            publicBaseUrl = configuredPublic,
            reachableUrls = reachable,
        )
    }

    fun broadcastEvent(eventName: String, payload: JSONObject, revision: Int = 0) {
        val msg = DesktopEventBuilder.event(eventName, payload, revision)
        clients.values.forEach { c ->
            if (c.session != null && !c.closed) {
                if (!c.sendText(msg)) removeClient(c)
            }
        }
    }

    fun broadcastBinaryFrame(binaryPacket: ByteArray) {
        clients.values.forEach { c ->
            if (c.session != null && !c.closed) {
                if (!c.sendBinary(binaryPacket)) removeClient(c)
            }
        }
    }

    fun sendBinaryToClient(clientId: String, binaryPacket: ByteArray) {
        val c = clients[clientId] ?: return
        if (c.session != null && !c.closed) {
            if (!c.sendBinary(binaryPacket)) removeClient(c)
        }
    }

    fun hasAuthenticatedClients(): Boolean = clients.values.any { it.session != null && !it.closed }

    private suspend fun runAcceptLoop(ss: ServerSocket, ownerScope: CoroutineScope) {
        while (ownerScope.isActive && !ss.isClosed && state == DesktopServerState.RUNNING) {
            val socket = try {
                ss.accept()
            } catch (_: SocketException) {
                break
            } catch (t: Throwable) {
                if (state == DesktopServerState.RUNNING) {
                    Log.w(tag, "Accept error: ${t.message}")
                }
                break
            }
            socket.tcpNoDelay = true
            socket.soTimeout = 60_000
            ownerScope.launch { handleConnection(socket) }
        }
    }

    private suspend fun handleConnection(socket: Socket) {
        val socketIp = socket.inetAddress?.hostAddress ?: "unknown"
        try {
            val input = BufferedInputStream(socket.getInputStream(), 16 * 1024)
            val headerData = readHttpHeaders(input) ?: run {
                socket.close()
                return
            }
            val (method, rawTarget, headers) = headerData
            val remoteIp = security.resolveClientIp(socketIp, headers["x-forwarded-for"])
            if (!security.checkHttpRateLimit(remoteIp)) {
                writeHttpJson(
                    socket.getOutputStream(),
                    status = "429 Too Many Requests",
                    body = JSONObject()
                        .put("ok", false)
                        .put("errorCode", DesktopErrorCode.RATE_LIMITED.code)
                        .put("message", "Rate limit exceeded."),
                )
                socket.close()
                return
            }
            val path = rawTarget.substringBefore('?')
            val hostHeader = headers["host"]
            val originHeader = headers["origin"]

            if (!security.isAllowedOrigin(originHeader, hostHeader)) {
                lastSecurityNotice = "Blocked cross-origin request from $remoteIp."
                writeHttpJson(
                    socket.getOutputStream(),
                    status = "403 Forbidden",
                    body = JSONObject()
                        .put("ok", false)
                        .put("errorCode", DesktopErrorCode.FORBIDDEN_ORIGIN.code)
                        .put("message", "Cross-origin requests are not permitted."),
                )
                socket.close()
                return
            }

            // WebSocket upgrade check
            val upgrade = headers["upgrade"]?.lowercase()
            if (path == "/ws" && upgrade == "websocket") {
                handleWebSocketUpgrade(socket, input, headers)
                return
            }

            val out = socket.getOutputStream()
            when {
                method == "GET" && path == "/api/status" -> {
                    val bearer = extractBearerToken(headers["authorization"])
                    val auth = if (bearer != null) security.validateToken(bearer) else null
                    val body = JSONObject()
                        .put("ok", true)
                        .put("protocolVersion", DesktopProtocol.PROTOCOL_VERSION)
                        .put("appName", "WeAnimate")
                        .put("requiresPairing", auth !is DesktopSecurityManager.AuthResult.Valid)
                    if (auth is DesktopSecurityManager.AuthResult.Valid) {
                        body.put("session", auth.session.toJson())
                    }
                    writeHttpJson(out, "200 OK", body)
                }

                method == "POST" && path == "/api/pair" -> {
                    if (headers["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true) {
                        writeHttpJson(
                            out,
                            "411 Length Required",
                            JSONObject().put("ok", false).put("errorCode", DesktopErrorCode.BAD_REQUEST.code)
                                .put("message", "Content-Length required."),
                        )
                        socket.close()
                        return
                    }
                    val len = headers["content-length"]?.toIntOrNull() ?: 0
                    if (len !in 0..4096) {
                        writeHttpJson(
                            out,
                            "413 Payload Too Large",
                            JSONObject().put("ok", false).put("errorCode", DesktopErrorCode.PAYLOAD_TOO_LARGE.code),
                        )
                        socket.close()
                        return
                    }
                    val reqBytes = readExact(input, len)
                    val json = runCatching { JSONObject(String(reqBytes, Charsets.UTF_8)) }.getOrNull()
                    if (json == null) {
                        writeHttpJson(
                            out,
                            "400 Bad Request",
                            JSONObject().put("ok", false).put("errorCode", DesktopErrorCode.BAD_REQUEST.code).put("message", "Invalid JSON."),
                        )
                        socket.close()
                        return
                    }
                    val pairRes = security.exchangePairingCode(
                        submittedCode = json.optString("code", ""),
                        deviceLabel = json.optString("deviceLabel", headers["user-agent"]?.take(36) ?: "Desktop Browser"),
                        remoteAddress = remoteIp,
                    )
                    if (pairRes.ok && pairRes.sessionToken != null && pairRes.sessionInfo != null) {
                        writeHttpJson(
                            out,
                            "200 OK",
                            JSONObject()
                                .put("ok", true)
                                .put("token", pairRes.sessionToken)
                                .put("session", pairRes.sessionInfo.toJson())
                                .put("message", pairRes.message),
                        )
                        backend.onStatusChanged()
                    } else {
                        val status = if (pairRes.errorCode == DesktopErrorCode.RATE_LIMITED) "429 Too Many Requests" else "401 Unauthorized"
                        writeHttpJson(
                            out,
                            status,
                            JSONObject()
                                .put("ok", false)
                                .put("errorCode", (pairRes.errorCode ?: DesktopErrorCode.UNAUTHORIZED).code)
                                .put("message", pairRes.message),
                        )
                    }
                }

                method == "GET" && path.startsWith("/api/export/") -> {
                    val auth = security.validateToken(extractBearerToken(headers["authorization"]))
                    if (auth !is DesktopSecurityManager.AuthResult.Valid) {
                        writeAuthFailure(out, auth as DesktopSecurityManager.AuthResult.Invalid)
                        socket.close()
                        return
                    }
                    val rawName = path.removePrefix("/api/export/")
                    val decoded = runCatching { java.net.URLDecoder.decode(rawName, Charsets.UTF_8.name()) }.getOrNull().orEmpty()
                    if (decoded.isEmpty() || decoded.contains("..") || decoded.contains("/") || decoded.contains("\\")) {
                        writeHttpJson(
                            out,
                            "400 Bad Request",
                            JSONObject().put("ok", false).put("errorCode", DesktopErrorCode.PATH_REJECTED.code).put("message", "Invalid file name."),
                        )
                        socket.close()
                        return
                    }
                    val file = backend.resolveExportFile(decoded)
                    if (file == null || !file.exists() || !file.isFile) {
                        writeHttpJson(
                            out,
                            "404 Not Found",
                            JSONObject().put("ok", false).put("errorCode", DesktopErrorCode.NOT_FOUND.code).put("message", "Export not found."),
                        )
                        socket.close()
                        return
                    }
                    val contentType = guessMimeType(file.name)
                    writeHttpBytes(
                        out = out,
                        status = "200 OK",
                        contentType = contentType,
                        bytes = file.readBytes(),
                        extraHeaders = mapOf("Content-Disposition" to "attachment; filename=\"${file.name.replace("\"", "")}\""),
                    )
                }

                method == "GET" && path.startsWith("/api/project-thumb/") -> {
                    val auth = security.validateToken(extractBearerToken(headers["authorization"]))
                    if (auth !is DesktopSecurityManager.AuthResult.Valid) {
                        writeAuthFailure(out, auth as DesktopSecurityManager.AuthResult.Invalid)
                        socket.close()
                        return
                    }
                    val pid = path.removePrefix("/api/project-thumb/")
                    if (!pid.matches(Regex("^[a-zA-Z0-9_-]{1,80}$"))) {
                        writeHttpJson(
                            out,
                            "400 Bad Request",
                            JSONObject().put("ok", false).put("errorCode", DesktopErrorCode.PATH_REJECTED.code),
                        )
                        socket.close()
                        return
                    }
                    val file = backend.resolveProjectThumbnail(pid)
                    if (file == null || !file.exists() || !file.isFile) {
                        writeHttpJson(out, "404 Not Found", JSONObject().put("ok", false))
                        socket.close()
                        return
                    }
                    writeHttpBytes(out, "200 OK", "image/png", file.readBytes())
                }

                method == "POST" && path == "/api/upload" -> {
                    val auth = security.validateToken(extractBearerToken(headers["authorization"]))
                    if (auth !is DesktopSecurityManager.AuthResult.Valid) {
                        writeAuthFailure(out, auth as DesktopSecurityManager.AuthResult.Invalid)
                        socket.close()
                        return
                    }
                    if (headers["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true || !headers.containsKey("content-length")) {
                        writeHttpJson(
                            out,
                            "411 Length Required",
                            JSONObject()
                                .put("ok", false)
                                .put("errorCode", DesktopErrorCode.BAD_REQUEST.code)
                                .put("message", "Content-Length header is required for uploads."),
                        )
                        socket.close()
                        return
                    }
                    val len = headers["content-length"]?.toIntOrNull() ?: -1
                    if (len <= 0 || len > DesktopProtocol.MAX_UPLOAD_BYTES) {
                        writeHttpJson(
                            out,
                            "413 Payload Too Large",
                            JSONObject()
                                .put("ok", false)
                                .put("errorCode", DesktopErrorCode.PAYLOAD_TOO_LARGE.code)
                                .put("message", "Upload must be between 1 byte and 12 MB."),
                        )
                        socket.close()
                        return
                    }
                    val rawName = headers["x-file-name"]?.let {
                        runCatching { java.net.URLDecoder.decode(it, Charsets.UTF_8.name()) }.getOrNull()
                    }.orEmpty().ifBlank { "upload.png" }
                    val safeName = rawName.substringAfterLast('/').substringAfterLast('\\')
                        .replace(Regex("[^a-zA-Z0-9._-]"), "_").take(64).ifBlank { "upload.png" }
                    val bodyBytes = readExact(input, len)
                    val mime = sniffImageMime(bodyBytes)
                    if (mime == null) {
                        writeHttpJson(
                            out,
                            "415 Unsupported Media Type",
                            JSONObject().put("ok", false).put("errorCode", DesktopErrorCode.INVALID_ARGUMENT.code)
                                .put("message", "Only PNG, JPEG, or WebP images are supported."),
                        )
                        socket.close()
                        return
                    }
                    val res = backend.handleImageUpload(safeName, mime, bodyBytes, auth.session)
                    writeHttpJson(
                        out,
                        if (res.ok) "200 OK" else "400 Bad Request",
                        JSONObject(res.toJsonString()),
                    )
                }

                method == "GET" -> {
                    val safePath = DesktopSecurityManager.sanitizeStaticAssetPath(path)
                    if (safePath == null) {
                        writeHttpJson(
                            out,
                            "400 Bad Request",
                            JSONObject().put("ok", false).put("errorCode", DesktopErrorCode.PATH_REJECTED.code).put("message", "Rejected path."),
                        )
                        socket.close()
                        return
                    }
                    val asset = backend.loadStaticAsset(safePath)
                    if (asset == null) {
                        writeHttpJson(
                            out,
                            "404 Not Found",
                            JSONObject().put("ok", false).put("errorCode", DesktopErrorCode.NOT_FOUND.code).put("message", "Not found."),
                        )
                        socket.close()
                        return
                    }
                    writeHttpBytes(
                        out = out,
                        status = "200 OK",
                        contentType = asset.first,
                        bytes = asset.second,
                        extraHeaders = if (safePath.endsWith(".html")) {
                            mapOf("Cache-Control" to "no-store")
                        } else {
                            mapOf("Cache-Control" to "no-cache")
                        },
                    )
                }

                else -> {
                    writeHttpJson(
                        out,
                        "405 Method Not Allowed",
                        JSONObject().put("ok", false).put("errorCode", DesktopErrorCode.BAD_REQUEST.code),
                    )
                }
            }
            socket.close()
        } catch (t: Throwable) {
            if (t !is SocketException && state == DesktopServerState.RUNNING) {
                Log.w(tag, "Connection error from $socketIp: ${t.javaClass.simpleName}: ${t.message}")
            }
            runCatching { socket.close() }
        }
    }

    private suspend fun handleWebSocketUpgrade(
        socket: Socket,
        input: BufferedInputStream,
        headers: Map<String, String>,
    ) {
        val wsKey = headers["sec-websocket-key"]?.trim()
        if (wsKey.isNullOrBlank()) {
            socket.close()
            return
        }
        val accept = encodeBase64(
            MessageDigest.getInstance("SHA-1")
                .digest((wsKey + WS_GUID).toByteArray(Charsets.UTF_8))
        )
        val out = socket.getOutputStream()
        val handshake = buildString {
            append("HTTP/1.1 101 Switching Protocols\r\n")
            append("Upgrade: websocket\r\n")
            append("Connection: Upgrade\r\n")
            append("Sec-WebSocket-Accept: ").append(accept).append("\r\n")
            append("\r\n")
        }
        out.write(handshake.toByteArray(Charsets.ISO_8859_1))
        out.flush()

        val clientId = "wsc_${clientSeq.getAndIncrement()}"
        val client = WsClient(clientId = clientId, socket = socket, out = out)
        clients[clientId] = client
        socket.soTimeout = 0 // Long-lived WS connection; heartbeat handles liveness

        val fragBuffer = ByteArrayOutputStream()
        var fragOpcode = 0
        try {
            while (!client.closed && !socket.isClosed && state == DesktopServerState.RUNNING) {
                val frame = readWsFrame(input) ?: break
                client.touch()
                when (frame.opcode) {
                    0x8 -> { // Close
                        client.sendClose(1000, "Bye")
                        break
                    }
                    0x9 -> { // Ping
                        client.sendPong(frame.payload)
                    }
                    0xA -> { // Pong
                        // Alive (touch already recorded)
                    }
                    0x0 -> { // Continuation
                        if (fragOpcode == 0) continue
                        if (fragBuffer.size() + frame.payload.size > DesktopProtocol.MAX_JSON_PAYLOAD_BYTES) {
                            client.sendClose(1009, "Message too large")
                            break
                        }
                        fragBuffer.write(frame.payload)
                        if (frame.fin) {
                            val text = String(fragBuffer.toByteArray(), Charsets.UTF_8)
                            fragBuffer.reset()
                            fragOpcode = 0
                            handleWsTextMessage(client, text)
                        }
                    }
                    0x1 -> { // Text
                        if (!frame.fin) {
                            fragOpcode = 0x1
                            fragBuffer.reset()
                            fragBuffer.write(frame.payload)
                        } else {
                            handleWsTextMessage(client, String(frame.payload, Charsets.UTF_8))
                        }
                    }
                    else -> {
                        client.sendClose(1003, "Unsupported frame type")
                        break
                    }
                }
            }
        } catch (_: Throwable) {
            // Connection dropped cleanly
        } finally {
            removeClient(client)
        }
    }

    private suspend fun handleWsTextMessage(client: WsClient, rawText: String) {
        val obj = runCatching { JSONObject(rawText) }.getOrNull()
        if (obj == null) {
            client.sendText(
                DesktopCommandResponse(
                    id = "err",
                    command = "",
                    ok = false,
                    message = "Malformed JSON payload.",
                    errorCode = DesktopErrorCode.BAD_REQUEST,
                ).toJsonString()
            )
            return
        }

        // Handle post-connect authentication frame (keeps token out of WS URL!)
        val msgType = obj.optString("type", "")
        if (msgType == "auth") {
            val token = obj.optString("token", "")
            when (val auth = security.validateToken(token)) {
                is DesktopSecurityManager.AuthResult.Valid -> {
                    val prev = client.session
                    if (prev != null && prev.sessionId != auth.session.sessionId) {
                        security.onSocketDisconnected(prev.sessionId)
                    }
                    client.session = auth.session
                    security.onSocketConnected(auth.session.sessionId)
                    val initial = runCatching { backend.buildInitialState(auth.session) }
                        .getOrElse { JSONObject() }
                    client.sendText(
                        JSONObject()
                            .put("v", DesktopProtocol.PROTOCOL_VERSION)
                            .put("type", "auth_ok")
                            .put("clientId", client.clientId)
                            .put("session", auth.session.toJson())
                            .put("state", initial)
                            .toString()
                    )
                    backend.onStatusChanged()
                    backend.onClientAuthenticated(client.clientId, auth.session)
                }
                is DesktopSecurityManager.AuthResult.Invalid -> {
                    client.sendText(
                        JSONObject()
                            .put("v", DesktopProtocol.PROTOCOL_VERSION)
                            .put("type", "auth_error")
                            .put("errorCode", auth.errorCode.code)
                            .put("message", auth.message)
                            .toString()
                    )
                    val closeCode = when (auth.errorCode) {
                        DesktopErrorCode.SESSION_REVOKED -> 4403
                        DesktopErrorCode.SESSION_EXPIRED -> 4408
                        else -> 4401
                    }
                    client.sendClose(closeCode, auth.message)
                    removeClient(client)
                }
            }
            return
        }

        if (msgType == "ping") {
            client.sendText(
                JSONObject()
                    .put("v", DesktopProtocol.PROTOCOL_VERSION)
                    .put("type", "pong")
                    .put("timestampMs", System.currentTimeMillis())
                    .toString()
            )
            return
        }

        // All editor commands require a valid, non-revoked, non-expired session
        val currentSession = client.session
        if (currentSession == null) {
            client.sendText(
                DesktopCommandResponse(
                    id = obj.optString("id", "unauth"),
                    command = obj.optString("command", ""),
                    ok = false,
                    message = "Authentication required.",
                    errorCode = DesktopErrorCode.UNAUTHORIZED,
                ).toJsonString()
            )
            return
        }

        // Re-verify session hasn't expired or been revoked since WS connected (O(1))
        val freshSession = when (val active = security.getActiveSession(currentSession.sessionId)) {
            is DesktopSecurityManager.AuthResult.Valid -> active.session
            is DesktopSecurityManager.AuthResult.Invalid -> {
                client.sendText(
                    DesktopCommandResponse(
                        id = obj.optString("id", "exp"),
                        command = obj.optString("command", ""),
                        ok = false,
                        message = active.message,
                        errorCode = active.errorCode,
                    ).toJsonString()
                )
                client.sendClose(if (active.errorCode == DesktopErrorCode.SESSION_REVOKED) 4403 else 4408, "Session ended")
                removeClient(client)
                return
            }
        }

        if (!security.checkCommandRateLimit(freshSession.sessionId)) {
            client.sendText(
                DesktopCommandResponse(
                    id = obj.optString("id", "rl"),
                    command = obj.optString("command", ""),
                    ok = false,
                    message = "Command rate limit exceeded.",
                    errorCode = DesktopErrorCode.RATE_LIMITED,
                ).toJsonString()
            )
            return
        }

        val parsed = DesktopCommandRequest.parse(rawText)
        if (parsed.isFailure) {
            client.sendText(
                DesktopCommandResponse(
                    id = obj.optString("id", "bad"),
                    command = obj.optString("command", ""),
                    ok = false,
                    message = parsed.exceptionOrNull()?.message ?: "Invalid command request.",
                    errorCode = DesktopErrorCode.BAD_REQUEST,
                ).toJsonString()
            )
            return
        }
        val request = parsed.getOrThrow()

        // Session-scoped idempotent opId deduplication (completed + concurrent in-flight)
        val opKey = if (request.opId.isNotBlank()) "${freshSession.sessionId}:${request.opId}" else ""
        if (opKey.isNotEmpty()) {
            val cached = security.lookupCachedOpResponse(request.opId, freshSession.sessionId)
            if (cached != null) {
                val dupJson = runCatching {
                    JSONObject(cached).put("id", request.id).put("deduplicated", true).toString()
                }.getOrDefault(cached)
                client.sendText(dupJson)
                return
            }
            val newDeferred = CompletableDeferred<String>()
            val existing = inFlightOps.putIfAbsent(opKey, newDeferred)
            if (existing != null) {
                val waitedJson = runCatching { existing.await() }.getOrNull()
                if (waitedJson != null) {
                    val dupJson = runCatching {
                        JSONObject(waitedJson).put("id", request.id).put("deduplicated", true).toString()
                    }.getOrDefault(waitedJson)
                    client.sendText(dupJson)
                    return
                }
            }
            try {
                val response = executeCommandWithTimeout(request, freshSession)
                val responseJson = response.toJsonString()
                if (response.ok) {
                    security.cacheOpResponse(request.opId, responseJson, freshSession.sessionId)
                }
                newDeferred.complete(responseJson)
                client.sendText(responseJson)
            } catch (ce: CancellationException) {
                newDeferred.cancel(ce)
                throw ce
            } finally {
                inFlightOps.remove(opKey, newDeferred)
            }
            return
        }

        val response = executeCommandWithTimeout(request, freshSession)
        client.sendText(response.toJsonString())
    }

    private suspend fun executeCommandWithTimeout(
        request: DesktopCommandRequest,
        session: DesktopSessionInfo,
    ): DesktopCommandResponse = try {
        withTimeout(DesktopProtocol.COMMAND_TIMEOUT_MS) {
            backend.handleCommand(request, session)
        }
    } catch (_: TimeoutCancellationException) {
        DesktopCommandResponse(
            id = request.id,
            opId = request.opId,
            command = request.command,
            ok = false,
            message = "Command timed out after ${DesktopProtocol.COMMAND_TIMEOUT_MS / 1000}s.",
            errorCode = DesktopErrorCode.INTERNAL_ERROR,
        )
    } catch (ce: CancellationException) {
        throw ce
    } catch (t: Throwable) {
        Log.e(tag, "Command failed: ${request.command}", t)
        DesktopCommandResponse(
            id = request.id,
            opId = request.opId,
            command = request.command,
            ok = false,
            message = t.message ?: "Command execution failed.",
            errorCode = DesktopErrorCode.INTERNAL_ERROR,
        )
    }

    private fun removeClient(client: WsClient) {
        if (clients.remove(client.clientId) != null) {
            client.session?.let { security.onSocketDisconnected(it.sessionId) }
            client.closeSilently()
            backend.onStatusChanged()
        } else {
            client.closeSilently()
        }
    }

    private data class WsFrame(val fin: Boolean, val opcode: Int, val payload: ByteArray)

    private fun readWsFrame(input: InputStream): WsFrame? {
        val b0 = input.read()
        if (b0 < 0) return null
        val b1 = input.read()
        if (b1 < 0) return null
        val fin = (b0 and 0x80) != 0
        val opcode = b0 and 0x0F
        val masked = (b1 and 0x80) != 0
        var length = (b1 and 0x7F).toLong()
        if (length == 126L) {
            val hi = input.read()
            val lo = input.read()
            if (hi < 0 || lo < 0) return null
            length = ((hi shl 8) or lo).toLong()
        } else if (length == 127L) {
            var v = 0L
            for (i in 0 until 8) {
                val next = input.read()
                if (next < 0) return null
                v = (v shl 8) or next.toLong()
            }
            length = v
        }
        if (length < 0 || length > DesktopProtocol.MAX_JSON_PAYLOAD_BYTES.toLong()) {
            throw IllegalStateException("WebSocket frame exceeds max allowed size")
        }
        val maskKey = if (masked) readExact(input, 4) else null
        val payload = readExact(input, length.toInt())
        if (maskKey != null) {
            for (i in payload.indices) {
                payload[i] = (payload[i].toInt() xor maskKey[i and 3].toInt()).toByte()
            }
        }
        return WsFrame(fin, opcode, payload)
    }

    private data class HttpHeaderData(
        val method: String,
        val target: String,
        val headers: Map<String, String>,
    )

    private fun readHttpHeaders(input: InputStream): HttpHeaderData? {
        val buf = ByteArrayOutputStream()
        var stateMatch = 0
        while (buf.size() < 16 * 1024) {
            val c = input.read()
            if (c < 0) return null
            buf.write(c)
            stateMatch = when {
                stateMatch == 0 && c == '\r'.code -> 1
                stateMatch == 1 && c == '\n'.code -> 2
                stateMatch == 2 && c == '\r'.code -> 3
                stateMatch == 3 && c == '\n'.code -> 4
                c == '\r'.code -> 1
                else -> 0
            }
            if (stateMatch == 4) break
        }
        val raw = String(buf.toByteArray(), Charsets.ISO_8859_1)
        val lines = raw.split("\r\n").filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null
        val reqParts = lines[0].split(" ")
        if (reqParts.size < 2) return null
        val headers = HashMap<String, String>()
        for (i in 1 until lines.size) {
            val line = lines[i]
            val idx = line.indexOf(':')
            if (idx > 0) {
                headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
            }
        }
        return HttpHeaderData(reqParts[0].uppercase(), reqParts[1], headers)
    }

    private fun readExact(input: InputStream, count: Int): ByteArray {
        val buf = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val n = input.read(buf, offset, count - offset)
            if (n < 0) throw IllegalStateException("Unexpected EOF")
            offset += n
        }
        return buf
    }

    private fun extractBearerToken(authHeader: String?): String? {
        if (authHeader.isNullOrBlank()) return null
        val parts = authHeader.trim().split(" ", limit = 2)
        if (parts.size == 2 && parts[0].equals("Bearer", ignoreCase = true)) {
            return parts[1].trim().takeIf { it.isNotEmpty() }
        }
        return null
    }

    private fun writeAuthFailure(out: OutputStream, invalid: DesktopSecurityManager.AuthResult.Invalid) {
        writeHttpJson(
            out,
            "401 Unauthorized",
            JSONObject()
                .put("ok", false)
                .put("errorCode", invalid.errorCode.code)
                .put("message", invalid.message),
        )
    }

    private fun writeHttpJson(out: OutputStream, status: String, body: JSONObject) {
        writeHttpBytes(out, status, "application/json; charset=utf-8", body.toString().toByteArray(Charsets.UTF_8))
    }

    private fun writeHttpBytes(
        out: OutputStream,
        status: String,
        contentType: String,
        bytes: ByteArray,
        extraHeaders: Map<String, String> = emptyMap(),
    ) {
        val header = buildString {
            append("HTTP/1.1 ").append(status).append("\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            append("Content-Length: ").append(bytes.size).append("\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Referrer-Policy: no-referrer\r\n")
            append("X-Frame-Options: DENY\r\n")
            append("Content-Security-Policy: default-src 'self'; img-src 'self' blob: data:; style-src 'self' 'unsafe-inline'; script-src 'self'; connect-src 'self' ws: wss:;\r\n")
            append("Connection: close\r\n")
            extraHeaders.forEach { (k, v) ->
                append(k).append(": ").append(v).append("\r\n")
            }
            append("\r\n")
        }
        out.write(header.toByteArray(Charsets.ISO_8859_1))
        out.write(bytes)
        out.flush()
    }

    companion object {
        private const val WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"

        fun guessMimeType(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
            "html" -> "text/html; charset=utf-8"
            "css" -> "text/css; charset=utf-8"
            "js", "mjs" -> "application/javascript; charset=utf-8"
            "json" -> "application/json; charset=utf-8"
            "svg" -> "image/svg+xml"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "mp4" -> "video/mp4"
            "woff2" -> "font/woff2"
            else -> "application/octet-stream"
        }

        fun sniffImageMime(bytes: ByteArray): String? {
            if (bytes.size < 12) return null
            // PNG
            if (bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()) {
                return "image/png"
            }
            // JPEG
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) {
                return "image/jpeg"
            }
            // WebP (RIFF....WEBP)
            if (bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
                bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
                bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
            ) {
                return "image/webp"
            }
            return null
        }

        private const val BASE64_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

        internal fun encodeBase64(bytes: ByteArray): String {
            if (bytes.isEmpty()) return ""
            val out = StringBuilder(((bytes.size + 2) / 3) * 4)
            var i = 0
            while (i < bytes.size) {
                val b0 = bytes[i].toInt() and 0xFF
                val hasB1 = i + 1 < bytes.size
                val hasB2 = i + 2 < bytes.size
                val b1 = if (hasB1) bytes[i + 1].toInt() and 0xFF else 0
                val b2 = if (hasB2) bytes[i + 2].toInt() and 0xFF else 0
                val triple = (b0 shl 16) or (b1 shl 8) or b2
                out.append(BASE64_CHARS[(triple ushr 18) and 0x3F])
                out.append(BASE64_CHARS[(triple ushr 12) and 0x3F])
                out.append(if (hasB1) BASE64_CHARS[(triple ushr 6) and 0x3F] else '=')
                out.append(if (hasB2) BASE64_CHARS[triple and 0x3F] else '=')
                i += 3
            }
            return out.toString()
        }
    }
}
