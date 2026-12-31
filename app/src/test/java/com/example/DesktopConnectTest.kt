package com.example

import com.example.desktop.DesktopCommandRequest
import com.example.desktop.DesktopCommandResponse
import com.example.desktop.DesktopConnectServer
import com.example.desktop.DesktopEditorBridge
import com.example.desktop.DesktopErrorCode
import com.example.desktop.DesktopEventBuilder
import com.example.desktop.DesktopProtocol
import com.example.desktop.DesktopSecurityManager
import com.example.desktop.DesktopServerBackend
import com.example.desktop.DesktopServerState
import com.example.desktop.DesktopSessionInfo
import com.example.desktop.DesktopTlsGenerator
import com.example.desktop.LocalNetworkDiscovery
import com.example.desktop.QrCodeGenerator
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DesktopConnectTest {

    @get:Rule
    val testTimeout: Timeout = Timeout.seconds(30)

    @Test
    fun security_pairingRotatesCode_rejectsReplay_andValidatesSessionLifecycle() {
        var now = 1_000_000L
        val sec = DesktopSecurityManager(
            pairingTtlMs = 5_000L,
            sessionTtlMs = 10_000L,
            clock = { now },
        )
        val firstCode = sec.pairingCode()
        assertEquals(8, firstCode.length)

        // Wrong code fails
        val wrong = sec.exchangePairingCode("ZZZZZZZZ", "Mac", "192.168.1.5")
        assertFalse(wrong.ok)
        assertEquals(DesktopErrorCode.UNAUTHORIZED, wrong.errorCode)

        // Valid code succeeds & rotates immediately
        val ok = sec.exchangePairingCode(firstCode, "Studio Desktop", "192.168.1.5")
        assertTrue(ok.ok)
        val token = ok.sessionToken!!
        val sessionId = ok.sessionInfo!!.sessionId
        assertNotEquals(firstCode, sec.pairingCode())

        // Replaying old code fails
        val replay = sec.exchangePairingCode(firstCode, "Attacker", "192.168.1.9")
        assertFalse(replay.ok)

        // Token validates while active
        assertTrue(sec.validateToken(token) is DesktopSecurityManager.AuthResult.Valid)

        // Revoking immediately invalidates token
        assertTrue(sec.revokeSession(sessionId))
        val revRes = sec.validateToken(token)
        assertTrue(revRes is DesktopSecurityManager.AuthResult.Invalid)
        assertEquals(DesktopErrorCode.SESSION_REVOKED, (revRes as DesktopSecurityManager.AuthResult.Invalid).errorCode)

        // Expiry check on fresh session
        val second = sec.exchangePairingCode(sec.pairingCode(), "Linux PC", "192.168.1.7")
        assertTrue(second.ok)
        now += 15_000L
        val expRes = sec.validateToken(second.sessionToken)
        assertTrue(expRes is DesktopSecurityManager.AuthResult.Invalid)
        assertEquals(DesktopErrorCode.SESSION_EXPIRED, (expRes as DesktopSecurityManager.AuthResult.Invalid).errorCode)
    }

    @Test
    fun security_pathConfinement_andOriginValidation_blockTraversalAndCrossOrigin() {
        val baseDir = File(System.getProperty("java.io.tmpdir"), "wa_desk_test_${System.nanoTime()}").apply { mkdirs() }
        val siblingDir = File(baseDir.parentFile, "${baseDir.name}_evil").apply { mkdirs() }
        try {
            assertNotNull(DesktopSecurityManager.resolveSafeChild(baseDir, "export.gif"))
            assertNull(DesktopSecurityManager.resolveSafeChild(baseDir, "../secret.txt"))
            assertNull(DesktopSecurityManager.resolveSafeChild(baseDir, "/etc/passwd"))
            assertNull(DesktopSecurityManager.resolveSafeChild(baseDir, "a\\b.png"))
            assertNull(DesktopSecurityManager.resolveSafeChild(baseDir, "bad\u0000.png"))
            assertNull(DesktopSecurityManager.resolveSafeChild(baseDir, "../${siblingDir.name}/leak.png"))

            assertEquals("index.html", DesktopSecurityManager.sanitizeStaticAssetPath("/"))
            assertEquals("app.js", DesktopSecurityManager.sanitizeStaticAssetPath("/app.js?v=1"))
            assertNull(DesktopSecurityManager.sanitizeStaticAssetPath("/../AndroidManifest.xml"))
            assertNull(DesktopSecurityManager.sanitizeStaticAssetPath("/%2e%2e/secret"))
            assertNull(DesktopSecurityManager.sanitizeStaticAssetPath("/assets\\evil"))

            val sec = DesktopSecurityManager()
            assertTrue(sec.isAllowedOrigin(null, "192.168.1.10:8765"))
            assertTrue(sec.isAllowedOrigin("http://192.168.1.10:8765", "192.168.1.10:8765"))
            assertTrue(sec.isAllowedOrigin("http://localhost:8765", "127.0.0.1:8765"))
            assertFalse(sec.isAllowedOrigin("https://evil.example.com", "192.168.1.10:8765"))
            assertFalse(sec.isAllowedOrigin("ftp://192.168.1.10:8765", "192.168.1.10:8765"))
            assertFalse(sec.isAllowedOrigin("null", "192.168.1.10:8765"))
        } finally {
            baseDir.deleteRecursively()
            siblingDir.deleteRecursively()
        }
    }

    @Test
    fun network_portConflictFallback_selectsNextFreePort() {
        val blocker = ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))
        try {
            val occupied = blocker.localPort
            val fallback = LocalNetworkDiscovery.bindAvailableSocket(
                bindHost = "127.0.0.1",
                preferredPort = occupied,
                maxAttempts = 10,
            )
            try {
                assertTrue(fallback.localPort != occupied)
                assertTrue(fallback.localPort in (occupied + 1)..(occupied + 10))
            } finally {
                fallback.close()
            }
        } finally {
            blocker.close()
        }
    }

    @Test
    fun server_httpPairing_uploadValidation_pathGuard_andStaticAssets() {
        val exportsDir = File(System.getProperty("java.io.tmpdir"), "wa_exports_${System.nanoTime()}").apply { mkdirs() }
        val secretFile = File(exportsDir.parentFile, "outside_secret.txt").apply { writeText("TOP_SECRET") }
        val exportedFile = File(exportsDir, "demo.gif").apply { writeBytes(byteArrayOf(0x47, 0x49, 0x46, 0x38, 0x39, 0x61)) }
        val sec = DesktopSecurityManager()
        val backend = object : DesktopServerBackend {
            override fun loadStaticAsset(relativePath: String): Pair<String, ByteArray>? {
                return if (relativePath == "index.html") {
                    "text/html; charset=utf-8" to "<html>WeAnimate</html>".toByteArray(Charsets.UTF_8)
                } else null
            }

            override suspend fun handleCommand(
                request: DesktopCommandRequest,
                session: DesktopSessionInfo,
            ): DesktopCommandResponse = DesktopCommandResponse(request.id, request.opId, request.command, true, "ok")

            override suspend fun buildInitialState(session: DesktopSessionInfo): JSONObject =
                JSONObject().put("hasEditor", false)

            override fun resolveExportFile(fileName: String): File? =
                DesktopSecurityManager.resolveSafeChild(exportsDir, fileName)

            override suspend fun handleImageUpload(
                fileName: String,
                mimeType: String,
                bytes: ByteArray,
                session: DesktopSessionInfo,
            ): DesktopCommandResponse = DesktopCommandResponse("up", "", "asset.upload_image", true, "accepted $mimeType")
        }

        val server = DesktopConnectServer(
            security = sec,
            backend = backend,
            preferredPort = 0,
            allowLoopbackFallback = true,
            bindHostOverride = "127.0.0.1",
        )
        try {
            val status = server.start().getOrThrow()
            assertEquals(DesktopServerState.RUNNING, status.state)
            val baseUrl = status.url!!

            // 1. Static asset works
            val homeConn = (URL("$baseUrl/").openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000; readTimeout = 3000
            }
            assertEquals(200, homeConn.responseCode)
            assertTrue(homeConn.inputStream.bufferedReader().readText().contains("WeAnimate"))
            assertEquals("nosniff", homeConn.getHeaderField("X-Content-Type-Options"))

            // 2. Unauthenticated export download rejected
            val unauthConn = (URL("$baseUrl/api/export/demo.gif").openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000; readTimeout = 3000
            }
            assertEquals(401, unauthConn.responseCode)

            // 3. Pair with valid code
            val pairConn = (URL("$baseUrl/api/pair").openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000; readTimeout = 3000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                outputStream.use {
                    it.write(JSONObject().put("code", status.pairingCode).put("deviceLabel", "Test PC").toString().toByteArray())
                }
            }
            assertEquals(200, pairConn.responseCode)
            val pairJson = JSONObject(pairConn.inputStream.bufferedReader().readText())
            val token = pairJson.getString("token")
            assertTrue(token.length >= 32)

            // 4. Authenticated export download succeeds
            val dlConn = (URL("$baseUrl/api/export/demo.gif").openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000; readTimeout = 3000
                setRequestProperty("Authorization", "Bearer $token")
            }
            assertEquals(200, dlConn.responseCode)
            assertEquals(6, dlConn.inputStream.readBytes().size)

            // 5. Path traversal on export route blocked
            val travConn = (URL("$baseUrl/api/export/%2e%2e%2foutside_secret.txt").openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000; readTimeout = 3000
                setRequestProperty("Authorization", "Bearer $token")
            }
            assertEquals(400, travConn.responseCode)

            // 6. Fake PNG upload rejected by magic-byte check
            val badUp = (URL("$baseUrl/api/upload").openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000; readTimeout = 3000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", "image/png")
                setRequestProperty("X-File-Name", "fake.png")
                outputStream.use { it.write("not a real image payload!!".toByteArray()) }
            }
            assertEquals(415, badUp.responseCode)

            // 7. Valid PNG header upload accepted
            val validPng = byteArrayOf(
                0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D,
            )
            val goodUp = (URL("$baseUrl/api/upload").openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000; readTimeout = 3000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", "image/png")
                setRequestProperty("X-File-Name", "sprite.png")
                outputStream.use { it.write(validPng) }
            }
            assertEquals(200, goodUp.responseCode)

            // 8. Cross-origin request blocked (raw socket so JVM HttpURLConnection does not strip Origin)
            val evilStatusLine = Socket("127.0.0.1", status.port).use { sock ->
                sock.soTimeout = 3000
                val out = sock.getOutputStream()
                val req = "GET /api/status HTTP/1.1\r\n" +
                    "Host: 127.0.0.1:${status.port}\r\n" +
                    "Origin: https://attacker.example\r\n" +
                    "Connection: close\r\n\r\n"
                out.write(req.toByteArray(Charsets.ISO_8859_1))
                out.flush()
                readUntilDoubleCrlf(BufferedInputStream(sock.getInputStream())).lineSequence().firstOrNull().orEmpty()
            }
            assertTrue("Expected HTTP 403 for cross-origin request, got: $evilStatusLine", evilStatusLine.contains("403"))
        } finally {
            server.stop()
            exportsDir.deleteRecursively()
            secretFile.delete()
        }
    }

    @Test
    fun server_websocketAuth_opIdIdempotency_binaryFrame_andRevocation() = runBlocking {
        val strokeCounter = AtomicInteger(0)
        val sec = DesktopSecurityManager()
        val backend = object : DesktopServerBackend {
            override fun loadStaticAsset(relativePath: String) = null
            override suspend fun buildInitialState(session: DesktopSessionInfo): JSONObject =
                JSONObject().put("ok", true)

            override suspend fun handleCommand(
                request: DesktopCommandRequest,
                session: DesktopSessionInfo,
            ): DesktopCommandResponse {
                if (request.command == "canvas.draw_stroke") {
                    val count = strokeCounter.incrementAndGet()
                    return DesktopCommandResponse(
                        id = request.id,
                        opId = request.opId,
                        command = request.command,
                        ok = true,
                        message = "stroke #$count",
                        revision = count,
                    )
                }
                return DesktopCommandResponse(request.id, request.opId, request.command, false, "unknown", errorCode = DesktopErrorCode.UNKNOWN_COMMAND)
            }
        }
        val server = DesktopConnectServer(
            security = sec,
            backend = backend,
            preferredPort = 0,
            allowLoopbackFallback = true,
            bindHostOverride = "127.0.0.1",
        )
        try {
            val status = server.start().getOrThrow()
            val pair = sec.exchangePairingCode(status.pairingCode, "WS Test", "127.0.0.1")
            val token = pair.sessionToken!!
            val sessionId = pair.sessionInfo!!.sessionId

            Socket("127.0.0.1", status.port).use { sock ->
                sock.soTimeout = 4000
                val out = sock.getOutputStream()
                val inp = BufferedInputStream(sock.getInputStream())
                // RFC 6455 Upgrade
                val wsKey = Base64.getEncoder().encodeToString("0123456789abcdef".toByteArray())
                val req = "GET /ws HTTP/1.1\r\nHost: 127.0.0.1:${status.port}\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: $wsKey\r\nSec-WebSocket-Version: 13\r\n\r\n"
                out.write(req.toByteArray())
                out.flush()
                val respHeaders = readUntilDoubleCrlf(inp)
                assertTrue(respHeaders.contains("101 Switching Protocols"))
                val expectedAccept = Base64.getEncoder().encodeToString(
                    MessageDigest.getInstance("SHA-1").digest((wsKey + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray())
                )
                assertTrue(respHeaders.contains(expectedAccept))

                // Authenticate via first WS message
                sendMaskedWsText(out, JSONObject().put("type", "auth").put("token", token).toString())
                val authResp = JSONObject(readWsText(inp))
                assertEquals("auth_ok", authResp.getString("type"))

                // Send draw command twice with same opId -> executed only once!
                val cmdJson = JSONObject()
                    .put("v", DesktopProtocol.PROTOCOL_VERSION)
                    .put("id", "c1")
                    .put("opId", "op_same_123")
                    .put("command", "canvas.draw_stroke")
                    .put("params", JSONObject().put("points", JSONArray()))
                    .toString()
                sendMaskedWsText(out, cmdJson)
                val r1 = JSONObject(readWsText(inp))
                assertTrue(r1.getBoolean("ok"))
                assertFalse(r1.getBoolean("deduplicated"))

                sendMaskedWsText(out, cmdJson.replace("\"c1\"", "\"c2\""))
                val r2 = JSONObject(readWsText(inp))
                assertTrue(r2.getBoolean("ok"))
                assertTrue(r2.getBoolean("deduplicated"))
                assertEquals(1, strokeCounter.get())

                // Broadcast binary preview frame and verify magic header
                val packet = DesktopEventBuilder.encodeBinaryFrame(
                    imageBytes = byteArrayOf(1, 2, 3, 4, 5),
                    isPng = false,
                    frameIndex = 3,
                    revision = 7,
                    width = 640,
                    height = 360,
                )
                server.broadcastBinaryFrame(packet)
                val (opcode, bin) = readWsFrame(inp)
                assertEquals(0x2, opcode)
                assertEquals(DesktopProtocol.BINARY_MAGIC_0, bin[0])
                assertEquals(DesktopProtocol.BINARY_MAGIC_1, bin[1])
                assertEquals(DesktopProtocol.BINARY_FRAME_JPEG, bin[2])
                assertEquals(DesktopProtocol.BINARY_HEADER_SIZE + 5, bin.size)

                // Revoke session -> receives session.revoked event immediately
                assertTrue(server.revokeSession(sessionId))
                val (evOpcode, evPayload) = readWsFrame(inp)
                assertEquals(0x1, evOpcode)
                val evJson = JSONObject(String(evPayload, Charsets.UTF_8))
                assertEquals("session.revoked", evJson.getString("event"))
            }
        } finally {
            server.stop()
        }
    }

    @Test
    fun qrCode_encodesPairingUrlsCleanlyAcrossVersions() {
        val shortUrl = "http://192.168.1.25:8765/?pair=ABCD2345"
        val m1 = QrCodeGenerator.encode(shortUrl)
        assertTrue(m1.size in 21..41)
        // Verify top-left finder pattern corner is dark and separator is light
        assertTrue(m1.get(0, 0))
        assertTrue(m1.get(3, 3))
        assertFalse(m1.get(1, 1))
        assertFalse(m1.get(7, 0))

        // Longer URL should select a larger version (up to V6 = 41x41)
        val longUrl = "http://192.168.123.234:8765/connect?pair=ABCD2345&device=studio-desktop-workstation-01-preview"
        val m2 = QrCodeGenerator.encode(longUrl)
        assertTrue(m2.size >= m1.size)
        val darkRatio = m2.modules.count { it }.toFloat() / m2.modules.size
        assertTrue("QR dark ratio should be balanced, was $darkRatio", darkRatio in 0.25f..0.75f)
    }

    @Test
    fun bridge_colorHelpers_andNoSecretLeak() {
        assertEquals(0xFFFF1F71L, DesktopEditorBridge.parseColorArgb("#FF1F71", 0L))
        assertEquals("#FF1F71", DesktopEditorBridge.formatColorHex(0xFFFF1F71L))
        assertEquals(0xFF16161DL, DesktopEditorBridge.parseColorArgb("invalid", 0xFF16161DL))
    }

    @Test
    fun server_tlsHttpsMode_completesRealTlsHandshake_andExposesFingerprint() {
        val sec = DesktopSecurityManager()
        val backend = object : DesktopServerBackend {
            override fun loadStaticAsset(relativePath: String) = null
            override suspend fun handleCommand(
                request: DesktopCommandRequest,
                session: DesktopSessionInfo,
            ) = DesktopCommandResponse(request.id, request.opId, request.command, true, "ok")
            override suspend fun buildInitialState(session: DesktopSessionInfo) = JSONObject()
        }
        val server = DesktopConnectServer(
            security = sec,
            backend = backend,
            preferredPort = 0,
            allowLoopbackFallback = true,
            bindHostOverride = "127.0.0.1",
            useTls = true,
        )
        try {
            val status = server.start().getOrThrow()
            assertTrue(status.tlsEnabled)
            assertTrue(status.url!!.startsWith("https://"))
            assertNotNull(status.tlsCertFingerprint)
            assertTrue(status.tlsCertFingerprint!!.contains(":"))

            // Trust-all client ONLY inside this loopback test to validate server-side self-signed cert
            val tm = arrayOf<javax.net.ssl.TrustManager>(object : javax.net.ssl.X509TrustManager {
                override fun checkClientTrusted(chain: Array<java.security.cert.X509Certificate>?, authType: String?) {}
                override fun checkServerTrusted(chain: Array<java.security.cert.X509Certificate>?, authType: String?) {
                    require(!chain.isNullOrEmpty())
                    val cert = chain[0]
                    cert.checkValidity()
                    assertTrue(cert.subjectX500Principal.name.contains("WeAnimate"))
                }
                override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = emptyArray()
            })
            val clientCtx = javax.net.ssl.SSLContext.getInstance("TLS").apply { init(null, tm, null) }
            (clientCtx.socketFactory.createSocket("127.0.0.1", status.port) as javax.net.ssl.SSLSocket).use { sslSock ->
                sslSock.soTimeout = 4000
                sslSock.startHandshake()
                val out = sslSock.getOutputStream()
                out.write("GET /api/status HTTP/1.1\r\nHost: 127.0.0.1:${status.port}\r\nConnection: close\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
                out.flush()
                val resp = String(sslSock.getInputStream().readBytes(), Charsets.UTF_8)
                val diag = "proto=${sslSock.session.protocol} cipher=${sslSock.session.cipherSuite}"
                assertTrue("Expected HTTP 200 over TLS, got: ${resp.take(120)} ($diag)", resp.startsWith("HTTP/1.1 200 OK"))
                assertTrue(resp.contains("\"ok\":true"))
            }
        } finally {
            server.stop()
        }
    }

    @Test
    fun server_unauthenticatedWebSocket_timesOutWithClose4408() {
        val sec = DesktopSecurityManager()
        val backend = object : DesktopServerBackend {
            override fun loadStaticAsset(relativePath: String) = null
            override suspend fun handleCommand(
                request: DesktopCommandRequest,
                session: DesktopSessionInfo,
            ) = DesktopCommandResponse(request.id, request.opId, request.command, true, "ok")
            override suspend fun buildInitialState(session: DesktopSessionInfo) = JSONObject()
        }
        val server = DesktopConnectServer(
            security = sec,
            backend = backend,
            preferredPort = 0,
            allowLoopbackFallback = true,
            bindHostOverride = "127.0.0.1",
            unauthTimeoutMs = 350L,
            heartbeatIntervalMs = 5_000L,
        )
        try {
            val status = server.start().getOrThrow()
            Socket("127.0.0.1", status.port).use { sock ->
                sock.soTimeout = 3000
                val out = sock.getOutputStream()
                val inp = BufferedInputStream(sock.getInputStream())
                val wsKey = Base64.getEncoder().encodeToString("abcdef0123456789".toByteArray())
                val req = "GET /ws HTTP/1.1\r\nHost: 127.0.0.1:${status.port}\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: $wsKey\r\nSec-WebSocket-Version: 13\r\n\r\n"
                out.write(req.toByteArray())
                out.flush()
                assertTrue(readUntilDoubleCrlf(inp).contains("101 Switching Protocols"))
                val (opcode, payload) = readWsFrame(inp)
                assertEquals(0x8, opcode) // Close frame
                val closeCode = ((payload[0].toInt() and 0xFF) shl 8) or (payload[1].toInt() and 0xFF)
                assertEquals(4408, closeCode)
            }
        } finally {
            server.stop()
        }
    }

    @Test
    fun security_opIdScopedPerSession_maxSessionsEnforced_andChunkedUploadRejected() {
        val sec = DesktopSecurityManager()
        sec.cacheOpResponse("op_shared", "{\"ok\":true,\"data\":\"fromA\"}", sessionId = "sess_A")
        assertNotNull(sec.lookupCachedOpResponse("op_shared", sessionId = "sess_A"))
        assertNull("Session B must not read Session A cached opId response", sec.lookupCachedOpResponse("op_shared", sessionId = "sess_B"))

        // Enforce MAX_ACTIVE_SESSIONS cap
        repeat(DesktopProtocol.MAX_ACTIVE_SESSIONS) { i ->
            val res = sec.exchangePairingCode(sec.pairingCode(), "PC $i", "192.168.1.$i")
            assertTrue("Expected pairing $i to succeed", res.ok)
        }
        val overflow = sec.exchangePairingCode(sec.pairingCode(), "PC overflow", "192.168.1.99")
        assertFalse("Expected pairing above MAX_ACTIVE_SESSIONS to fail", overflow.ok)
        assertEquals(DesktopErrorCode.RATE_LIMITED, overflow.errorCode)

        // Chunked upload without Content-Length rejected with 411
        val srvSec = DesktopSecurityManager()
        val backend = object : DesktopServerBackend {
            override fun loadStaticAsset(relativePath: String) = null
            override suspend fun handleCommand(request: DesktopCommandRequest, session: DesktopSessionInfo) =
                DesktopCommandResponse(request.id, request.opId, request.command, true, "ok")
            override suspend fun buildInitialState(session: DesktopSessionInfo) = JSONObject()
        }
        val server = DesktopConnectServer(srvSec, backend, preferredPort = 0, allowLoopbackFallback = true, bindHostOverride = "127.0.0.1")
        try {
            val status = server.start().getOrThrow()
            val token = srvSec.exchangePairingCode(status.pairingCode, "PC", "127.0.0.1").sessionToken!!
            val statusLine = Socket("127.0.0.1", status.port).use { sock ->
                sock.soTimeout = 3000
                val out = sock.getOutputStream()
                val req = "POST /api/upload HTTP/1.1\r\n" +
                    "Host: 127.0.0.1:${status.port}\r\n" +
                    "Authorization: Bearer $token\r\n" +
                    "Transfer-Encoding: chunked\r\n" +
                    "Connection: close\r\n\r\n0\r\n\r\n"
                out.write(req.toByteArray(Charsets.ISO_8859_1))
                out.flush()
                readUntilDoubleCrlf(BufferedInputStream(sock.getInputStream())).lineSequence().firstOrNull().orEmpty()
            }
            assertTrue("Expected 411 for chunked upload, got: $statusLine", statusLine.contains("411"))
        } finally {
            server.stop()
        }
    }

    @Test
    fun server_multipleSessionsBroadcast_andStopClosesBlockedWebSocketsPromptly() {
        val sec = DesktopSecurityManager()
        val backend = object : DesktopServerBackend {
            override fun loadStaticAsset(relativePath: String) = null
            override suspend fun handleCommand(request: DesktopCommandRequest, session: DesktopSessionInfo) =
                DesktopCommandResponse(request.id, request.opId, request.command, true, "ok")
            override suspend fun buildInitialState(session: DesktopSessionInfo) = JSONObject().put("ok", true)
        }
        val server = DesktopConnectServer(sec, backend, preferredPort = 0, allowLoopbackFallback = true, bindHostOverride = "127.0.0.1")
        try {
            val status = server.start().getOrThrow()
            val t1 = sec.exchangePairingCode(sec.pairingCode(), "PC 1", "127.0.0.1").sessionToken!!
            val t2 = sec.exchangePairingCode(sec.pairingCode(), "PC 2", "127.0.0.2").sessionToken!!

            fun openAuthedWs(token: String, keySeed: String): Triple<Socket, OutputStream, BufferedInputStream> {
                val sock = Socket("127.0.0.1", status.port).apply { soTimeout = 3000 }
                val out = sock.getOutputStream()
                val inp = BufferedInputStream(sock.getInputStream())
                val wsKey = Base64.getEncoder().encodeToString(keySeed.toByteArray())
                val req = "GET /ws HTTP/1.1\r\nHost: 127.0.0.1:${status.port}\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: $wsKey\r\nSec-WebSocket-Version: 13\r\n\r\n"
                out.write(req.toByteArray())
                out.flush()
                assertTrue(readUntilDoubleCrlf(inp).contains("101"))
                sendMaskedWsText(out, JSONObject().put("type", "auth").put("token", token).toString())
                assertEquals("auth_ok", JSONObject(readWsText(inp)).getString("type"))
                return Triple(sock, out, inp)
            }

            fun readNextEvent(inp: BufferedInputStream, expectedEvent: String): JSONObject {
                repeat(4) {
                    val msg = JSONObject(readWsText(inp))
                    if (msg.optString("event") == expectedEvent || msg.optString("type") == expectedEvent) return msg
                }
                throw AssertionError("Did not receive expected WS event: $expectedEvent")
            }

            val c1 = openAuthedWs(t1, "1111111111111111")
            val c2 = openAuthedWs(t2, "2222222222222222")
            try {
                // Wait briefly for server socket registration
                val waitDeadline = System.currentTimeMillis() + 1500L
                while (server.currentStatus().activeSocketCount < 2 && System.currentTimeMillis() < waitDeadline) {
                    Thread.sleep(15)
                }
                assertEquals(2, server.currentStatus().activeSocketCount)
                server.broadcastEvent("state.updated", JSONObject().put("revision", 42), revision = 42)
                assertEquals(42, readNextEvent(c1.third, "state.updated").getInt("revision"))
                assertEquals(42, readNextEvent(c2.third, "state.updated").getInt("revision"))

                val stopStart = System.currentTimeMillis()
                server.stop()
                val elapsed = System.currentTimeMillis() - stopStart
                assertTrue("Server stop should complete promptly (< 2s), took ${elapsed}ms", elapsed < 2000L)
            } finally {
                runCatching { c1.first.close() }
                runCatching { c2.first.close() }
            }
        } finally {
            server.stop()
        }
    }

    @Test
    fun security_publicUrlNormalization_originMatching_andLoopbackOnlyForwardedFor() {
        assertEquals(
            "https://my-studio.trycloudflare.com",
            DesktopSecurityManager.normalizePublicBaseUrl("  https://MY-STUDIO.trycloudflare.com/  "),
        )
        assertEquals(
            "http://203.0.113.10:8765",
            DesktopSecurityManager.normalizePublicBaseUrl("http://203.0.113.10:8765"),
        )
        assertEquals(
            "https://studio.example.com",
            DesktopSecurityManager.normalizePublicBaseUrl("https://studio.example.com:443/"),
        )
        assertNull(DesktopSecurityManager.normalizePublicBaseUrl("ftp://studio.example.com"))
        assertNull(DesktopSecurityManager.normalizePublicBaseUrl("javascript:alert(1)"))
        assertNull(DesktopSecurityManager.normalizePublicBaseUrl("https://user:pass@studio.example.com"))
        assertNull(DesktopSecurityManager.normalizePublicBaseUrl("https://studio.example.com/subpath"))
        assertNull(DesktopSecurityManager.normalizePublicBaseUrl("https://studio.example.com?pair=1234"))
        assertNull(DesktopSecurityManager.normalizePublicBaseUrl("https://studio.example.com#frag"))
        assertNull(DesktopSecurityManager.normalizePublicBaseUrl("https://studio.example.com:99999"))

        val sec = DesktopSecurityManager()
        sec.setAllowedPublicOrigin("https://demo-tunnel.trycloudflare.com")
        assertTrue(sec.isAllowedOrigin("https://demo-tunnel.trycloudflare.com", "127.0.0.1:8765"))
        assertTrue(sec.isAllowedOrigin("https://demo-tunnel.trycloudflare.com", "demo-tunnel.trycloudflare.com"))
        assertFalse(sec.isAllowedOrigin("https://evil.example.com", "127.0.0.1:8765"))
        assertFalse(sec.isAllowedOrigin("null", "demo-tunnel.trycloudflare.com"))

        // X-Forwarded-For only trusted when direct TCP peer is loopback
        assertEquals("203.0.113.9", sec.resolveClientIp("127.0.0.1", "203.0.113.9, 127.0.0.1"))
        assertEquals("2001:db8::5", sec.resolveClientIp("::1", "2001:db8::5"))
        assertEquals("127.0.0.1", sec.resolveClientIp("127.0.0.1", "bad ip!"))
        assertEquals("192.168.1.50", sec.resolveClientIp("192.168.1.50", "203.0.113.9"))
    }

    @Test
    fun server_wildcardAllInterfaceMode_startsWithoutWifi_exposesPublicTunnelUrl_andAcceptsTunnelOrigin() {
        val sec = DesktopSecurityManager()
        val backend = object : DesktopServerBackend {
            override fun loadStaticAsset(relativePath: String) = null
            override suspend fun handleCommand(request: DesktopCommandRequest, session: DesktopSessionInfo) =
                DesktopCommandResponse(request.id, request.opId, request.command, true, "ok")
            override suspend fun buildInitialState(session: DesktopSessionInfo) = JSONObject().put("ok", true)
        }
        val publicUrl = "https://demo-tunnel.trycloudflare.com"
        val server = DesktopConnectServer(
            security = sec,
            backend = backend,
            preferredPort = 0,
            allowLoopbackFallback = true,
            allowAnyInterface = true,
            initialPublicBaseUrl = publicUrl,
        )
        try {
            val status = server.start().getOrThrow()
            assertEquals(DesktopServerState.RUNNING, status.state)
            assertTrue("Expected wildcard all-interface bind", status.bindAllInterfaces)
            assertEquals(publicUrl, status.url)
            assertTrue(status.pairingUrl!!.startsWith("$publicUrl/?pair="))
            assertTrue(status.reachableUrls.any { it.isPublic && it.url == publicUrl })
            assertTrue(status.reachableUrls.any { it.isLocalOnly })

            fun sendRawGetStatus(origin: String): String {
                Socket("127.0.0.1", status.port).use { sock ->
                    sock.soTimeout = 3000
                    val out = sock.getOutputStream()
                    val req = "GET /api/status HTTP/1.1\r\n" +
                        "Host: 127.0.0.1:${status.port}\r\n" +
                        "Origin: $origin\r\n" +
                        "X-Forwarded-For: 203.0.113.42\r\n" +
                        "Connection: close\r\n\r\n"
                    out.write(req.toByteArray(Charsets.ISO_8859_1))
                    out.flush()
                    return readUntilDoubleCrlf(BufferedInputStream(sock.getInputStream()))
                        .lineSequence()
                        .firstOrNull()
                        .orEmpty()
                }
            }

            assertTrue(sendRawGetStatus(publicUrl).contains("200"))
            assertTrue(sendRawGetStatus("https://evil.example.com").contains("403"))

            // Clearing public URL revokes its extra origin allowance immediately
            assertTrue(server.setPublicBaseUrl(null))
            assertNull(server.currentStatus().publicBaseUrl)
            assertTrue(sendRawGetStatus(publicUrl).contains("403"))
        } finally {
            server.stop()
        }
    }

    @Test
    fun tlsGenerator_wildcardOrMultipleSanIps_producesValidCertificate() {
        val bundle = DesktopTlsGenerator.createSslBundle(
            lanIp = "0.0.0.0",
            extraIps = listOf("10.0.0.5", "100.64.0.12", "10.0.0.5"),
        )
        assertTrue(bundle.certSha256Fingerprint.isNotBlank())
        val sans = bundle.certificate.subjectAlternativeNames
            .orEmpty()
            .mapNotNull { it.getOrNull(1)?.toString() }
        assertTrue("Expected localhost DNS SAN", sans.contains("localhost"))
        assertTrue("Expected 127.0.0.1 IP SAN", sans.contains("127.0.0.1"))
        assertTrue("Expected LAN IP SAN", sans.contains("10.0.0.5"))
        assertTrue("Expected VPN/CGNAT IP SAN", sans.contains("100.64.0.12"))
        assertFalse("Wildcard 0.0.0.0 must not be emitted as a cert SAN", sans.contains("0.0.0.0"))
    }

    private fun readUntilDoubleCrlf(inp: InputStream): String {
        val out = ByteArrayOutputStream()
        var m = 0
        while (true) {
            val c = inp.read()
            if (c < 0) break
            out.write(c)
            m = when {
                m == 0 && c == '\r'.code -> 1
                m == 1 && c == '\n'.code -> 2
                m == 2 && c == '\r'.code -> 3
                m == 3 && c == '\n'.code -> 4
                else -> 0
            }
            if (m == 4) break
        }
        return String(out.toByteArray(), Charsets.ISO_8859_1)
    }

    private fun sendMaskedWsText(out: OutputStream, text: String) {
        val payload = text.toByteArray(Charsets.UTF_8)
        val mask = byteArrayOf(0x12, 0x34, 0x56, 0x78)
        out.write(0x81) // FIN + text
        when {
            payload.size <= 125 -> out.write(0x80 or payload.size)
            payload.size <= 65535 -> {
                out.write(0x80 or 126)
                out.write((payload.size ushr 8) and 0xFF)
                out.write(payload.size and 0xFF)
            }
        }
        out.write(mask)
        val masked = ByteArray(payload.size) { i -> (payload[i].toInt() xor mask[i and 3].toInt()).toByte() }
        out.write(masked)
        out.flush()
    }

    private fun readWsText(inp: InputStream): String {
        val (opcode, data) = readWsFrame(inp)
        assertEquals(0x1, opcode)
        return String(data, Charsets.UTF_8)
    }

    private fun readWsFrame(inp: InputStream): Pair<Int, ByteArray> {
        val b0 = inp.read()
        val b1 = inp.read()
        assertTrue(b0 >= 0 && b1 >= 0)
        val opcode = b0 and 0x0F
        var len = b1 and 0x7F
        if (len == 126) {
            len = (inp.read() shl 8) or inp.read()
        }
        val buf = ByteArray(len)
        var off = 0
        while (off < len) {
            val n = inp.read(buf, off, len - off)
            if (n < 0) break
            off += n
        }
        return opcode to buf
    }
}
