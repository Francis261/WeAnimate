package com.example.desktop

import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Security guard for WeAnimate Desktop Connect:
 * - CSPRNG pairing codes with TTL and constant-time comparison
 * - CSPRNG 256-bit session bearer tokens (never stored in URLs after pairing)
 * - Per-IP and per-session token-bucket rate limiting
 * - Same-origin enforcement (no wildcard CORS on authenticated routes)
 * - Canonical file-path confinement & payload size caps
 * - Idempotent opId response cache (prevents duplicate mutations on reconnect)
 */
class DesktopSecurityManager(
    private val pairingTtlMs: Long = DEFAULT_PAIRING_TTL_MS,
    private val sessionTtlMs: Long = DEFAULT_SESSION_TTL_MS,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val rng = SecureRandom()

    private class InternalSession(
        val sessionId: String,
        val tokenHashHex: String,
        val deviceLabel: String,
        val remoteAddress: String,
        val connectedAtMs: Long,
        @Volatile var lastSeenAtMs: Long,
        val expiresAtMs: Long,
        @Volatile var revoked: Boolean = false,
        @Volatile var activeConnections: Int = 0,
    ) {
        fun toPublicInfo(): DesktopSessionInfo = DesktopSessionInfo(
            sessionId = sessionId,
            deviceLabel = deviceLabel,
            remoteAddress = remoteAddress,
            connectedAtMs = connectedAtMs,
            lastSeenAtMs = lastSeenAtMs,
            expiresAtMs = expiresAtMs,
            revoked = revoked,
            activeConnections = activeConnections,
        )
    }

    private class RateBucket(
        @Volatile var tokens: Double,
        @Volatile var lastRefillMs: Long,
    )

    private val lock = Any()
    private var currentPairingCodeHash: String = ""
    @Volatile
    private var currentPairingCodePlain: String = ""
    @Volatile
    private var pairingExpiresAtMs: Long = 0L
    @Volatile
    private var allowedPublicOrigin: String? = null

    private val sessionsById = ConcurrentHashMap<String, InternalSession>()
    private val sessionIdByTokenHash = ConcurrentHashMap<String, String>()
    private val ipBuckets = ConcurrentHashMap<String, RateBucket>()
    private val pairFailBuckets = ConcurrentHashMap<String, RateBucket>()
    private val sessionBuckets = ConcurrentHashMap<String, RateBucket>()
    private val opIdCache = object : LinkedHashMap<String, String>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
            size > MAX_OP_ID_CACHE_ENTRIES
    }

    init {
        regeneratePairingCode()
    }

    fun pairingCode(): String {
        val now = clock()
        if (currentPairingCodePlain.isEmpty() || now >= pairingExpiresAtMs) {
            return regeneratePairingCode()
        }
        return currentPairingCodePlain
    }

    fun pairingExpiryMs(): Long = pairingExpiresAtMs

    fun regeneratePairingCode(): String = synchronized(lock) {
        val code = buildString(PAIRING_CODE_LENGTH) {
            repeat(PAIRING_CODE_LENGTH) {
                append(PAIRING_ALPHABET[rng.nextInt(PAIRING_ALPHABET.length)])
            }
        }
        currentPairingCodePlain = code
        currentPairingCodeHash = sha256Hex(code)
        pairingExpiresAtMs = clock() + pairingTtlMs
        code
    }

    data class PairingResult(
        val ok: Boolean,
        val sessionToken: String? = null,
        val sessionInfo: DesktopSessionInfo? = null,
        val errorCode: DesktopErrorCode? = null,
        val message: String = "",
    )

    fun exchangePairingCode(
        submittedCode: String,
        deviceLabel: String,
        remoteAddress: String,
    ): PairingResult {
        val now = clock()
        if (!consumeRateToken(pairFailBuckets, remoteAddress, capacity = 8.0, refillPerSec = 0.25, nowMs = now)) {
            return PairingResult(
                ok = false,
                errorCode = DesktopErrorCode.RATE_LIMITED,
                message = "Too many pairing attempts. Wait a moment and try again.",
            )
        }
        val normalized = submittedCode.trim().uppercase().replace("-", "").replace(" ", "")
        if (normalized.length != PAIRING_CODE_LENGTH) {
            return PairingResult(
                ok = false,
                errorCode = DesktopErrorCode.UNAUTHORIZED,
                message = "Invalid pairing code format.",
            )
        }
        val valid = synchronized(lock) {
            if (currentPairingCodeHash.isEmpty() || now >= pairingExpiresAtMs) {
                false
            } else {
                constantTimeEqualsHex(sha256Hex(normalized), currentPairingCodeHash)
            }
        }
        if (!valid) {
            return PairingResult(
                ok = false,
                errorCode = DesktopErrorCode.UNAUTHORIZED,
                message = "Incorrect or expired pairing code.",
            )
        }

        pruneExpiredSessionsLocked(now)
        val activeCount = sessionsById.values.count { !it.revoked && now < it.expiresAtMs }
        if (activeCount >= DesktopProtocol.MAX_ACTIVE_SESSIONS) {
            return PairingResult(
                ok = false,
                errorCode = DesktopErrorCode.RATE_LIMITED,
                message = "Maximum connected desktops reached. Disconnect an old session on Android.",
            )
        }

        val tokenBytes = ByteArray(32)
        rng.nextBytes(tokenBytes)
        val rawToken = tokenBytes.joinToString("") { "%02x".format(it) }
        val tokenHash = sha256Hex(rawToken)
        val safeLabel = deviceLabel.trim().replace(Regex("[\\r\\n<>\"']"), "").take(48).ifEmpty { "Desktop Browser" }
        val sessionId = "ds_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val session = InternalSession(
            sessionId = sessionId,
            tokenHashHex = tokenHash,
            deviceLabel = safeLabel,
            remoteAddress = remoteAddress,
            connectedAtMs = now,
            lastSeenAtMs = now,
            expiresAtMs = now + sessionTtlMs,
        )
        sessionsById[sessionId] = session
        sessionIdByTokenHash[tokenHash] = sessionId
        // Rotate pairing code after successful pairing to prevent replay
        regeneratePairingCode()
        return PairingResult(
            ok = true,
            sessionToken = rawToken,
            sessionInfo = session.toPublicInfo(),
            message = "Paired successfully.",
        )
    }

    private fun pruneExpiredSessionsLocked(nowMs: Long) {
        val expired = sessionsById.values.filter { it.revoked || nowMs >= it.expiresAtMs }
        if (expired.size > 32) {
            expired.forEach { s ->
                sessionsById.remove(s.sessionId)
                sessionIdByTokenHash.remove(s.tokenHashHex)
            }
        }
    }

    sealed interface AuthResult {
        data class Valid(val session: DesktopSessionInfo) : AuthResult
        data class Invalid(val errorCode: DesktopErrorCode, val message: String) : AuthResult
    }

    fun validateToken(rawToken: String?): AuthResult {
        if (rawToken.isNullOrBlank()) {
            return AuthResult.Invalid(DesktopErrorCode.UNAUTHORIZED, "Missing session token.")
        }
        val tokenHash = sha256Hex(rawToken.trim())
        val sid = sessionIdByTokenHash[tokenHash]
            ?: return AuthResult.Invalid(DesktopErrorCode.UNAUTHORIZED, "Invalid session token.")
        val session = sessionsById[sid]
            ?: return AuthResult.Invalid(DesktopErrorCode.UNAUTHORIZED, "Session not found.")
        val now = clock()
        if (session.revoked) {
            return AuthResult.Invalid(DesktopErrorCode.SESSION_REVOKED, "Session has been revoked on Android.")
        }
        if (now >= session.expiresAtMs) {
            return AuthResult.Invalid(DesktopErrorCode.SESSION_EXPIRED, "Session expired. Please pair again.")
        }
        session.lastSeenAtMs = now
        return AuthResult.Valid(session.toPublicInfo())
    }

    fun onSocketConnected(sessionId: String) {
        sessionsById[sessionId]?.let { s ->
            synchronized(s) {
                s.activeConnections += 1
                s.lastSeenAtMs = clock()
            }
        }
    }

    fun onSocketDisconnected(sessionId: String) {
        sessionsById[sessionId]?.let { s ->
            synchronized(s) {
                s.activeConnections = (s.activeConnections - 1).coerceAtLeast(0)
                s.lastSeenAtMs = clock()
            }
        }
    }

    fun revokeSession(sessionId: String): Boolean {
        val s = sessionsById[sessionId] ?: return false
        s.revoked = true
        return true
    }

    fun revokeAllSessions() {
        sessionsById.values.forEach { it.revoked = true }
    }

    fun clearSessions() {
        sessionsById.clear()
        sessionIdByTokenHash.clear()
        synchronized(opIdCache) { opIdCache.clear() }
    }

    fun listSessions(): List<DesktopSessionInfo> =
        sessionsById.values
            .sortedByDescending { it.lastSeenAtMs }
            .map { it.toPublicInfo() }

    fun getActiveSession(sessionId: String): AuthResult {
        val session = sessionsById[sessionId]
            ?: return AuthResult.Invalid(DesktopErrorCode.UNAUTHORIZED, "Session not found.")
        val now = clock()
        if (session.revoked) {
            return AuthResult.Invalid(DesktopErrorCode.SESSION_REVOKED, "Session has been revoked on Android.")
        }
        if (now >= session.expiresAtMs) {
            return AuthResult.Invalid(DesktopErrorCode.SESSION_EXPIRED, "Session expired. Please pair again.")
        }
        session.lastSeenAtMs = now
        return AuthResult.Valid(session.toPublicInfo())
    }

    fun checkHttpRateLimit(remoteAddress: String): Boolean =
        consumeRateToken(ipBuckets, remoteAddress, capacity = 60.0, refillPerSec = 25.0, nowMs = clock())

    fun checkCommandRateLimit(sessionId: String): Boolean =
        consumeRateToken(sessionBuckets, sessionId, capacity = 120.0, refillPerSec = 60.0, nowMs = clock())

    fun lookupCachedOpResponse(opId: String, sessionId: String = ""): String? {
        if (opId.isBlank()) return null
        val key = if (sessionId.isBlank()) opId else "$sessionId:$opId"
        return synchronized(opIdCache) { opIdCache[key] }
    }

    fun cacheOpResponse(opId: String, responseJson: String, sessionId: String = "") {
        if (opId.isBlank()) return
        val key = if (sessionId.isBlank()) opId else "$sessionId:$opId"
        synchronized(opIdCache) { opIdCache[key] = responseJson }
    }

    fun setAllowedPublicOrigin(publicBaseUrl: String?) {
        allowedPublicOrigin = publicBaseUrl?.let { normalizePublicBaseUrl(it) }
    }

    /**
     * Uses `X-Forwarded-For` ONLY when the direct TCP peer is loopback (e.g., a local tunnel
     * such as cloudflared, ngrok, SSH -R, or adb reverse) so external callers cannot spoof
     * rate-limit identities directly.
     */
    fun resolveClientIp(socketIp: String, forwardedForHeader: String?): String {
        if (!LocalNetworkDiscovery.isLoopbackAddress(socketIp)) return socketIp
        val first = forwardedForHeader
            ?.split(',')
            ?.firstOrNull()
            ?.trim()
            ?.trim('[', ']')
            .orEmpty()
        if (first.length in 3..45 && first.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' || it == '.' || it == ':' }) {
            return first
        }
        return socketIp
    }

    fun isAllowedOrigin(originHeader: String?, hostHeader: String?): Boolean {
        if (originHeader.isNullOrBlank()) return true // Same-origin or non-browser client
        val trimmedOrigin = originHeader.trim()
        if (trimmedOrigin == "null") return false
        val lower = trimmedOrigin.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        val originAuthority = lower
            .substringAfter("://", "")
            .substringBefore("/")
        if (originAuthority.isEmpty()) return false
        val expectedHost = hostHeader?.trim()?.lowercase().orEmpty()
        if (expectedHost.isNotEmpty() && originAuthority == expectedHost) return true
        // Exact match against user-configured public/tunnel origin (handles proxies that rewrite Host)
        val configuredOrigin = allowedPublicOrigin
        if (configuredOrigin != null) {
            val normalizedIncoming = normalizePublicBaseUrl(trimmedOrigin)
            if (normalizedIncoming != null && normalizedIncoming == configuredOrigin) return true
        }
        // Allow localhost loopback variants matching the same port for local testing
        val originPort = originAuthority.substringAfter(":", "")
        val expectedPort = expectedHost.substringAfter(":", "")
        val originName = originAuthority.substringBefore(":")
        if (originPort == expectedPort && originName in setOf("localhost", "127.0.0.1")) {
            val expectedName = expectedHost.substringBefore(":")
            if (expectedName in setOf("localhost", "127.0.0.1")) return true
        }
        return false
    }

    companion object {
        const val DEFAULT_PAIRING_TTL_MS = 10L * 60L * 1000L // 10 minutes
        const val DEFAULT_SESSION_TTL_MS = 12L * 60L * 60L * 1000L // 12 hours
        private const val PAIRING_CODE_LENGTH = 8
        private const val MAX_OP_ID_CACHE_ENTRIES = 512
        private const val MAX_RATE_BUCKETS = 512
        private const val RATE_BUCKET_STALE_MS = 60L * 60L * 1000L // 1 hour
        // Ambiguity-free alphabet (no 0/O, 1/I/L)
        private const val PAIRING_ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"

        /**
         * Canonical path confinement rejecting traversal, null bytes, and prefix escapes.
         */
        fun resolveSafeChild(baseDir: File, relativeName: String): File? {
            if (relativeName.isEmpty() || relativeName.contains('\u0000')) return null
            if (relativeName.contains("..") || relativeName.startsWith("/") || relativeName.contains("\\")) {
                return null
            }
            val cleaned = relativeName.trimStart('/')
            if (cleaned.isEmpty()) return null
            val canonicalBase = runCatching { baseDir.canonicalFile }.getOrNull() ?: return null
            val candidate = runCatching { File(canonicalBase, cleaned).canonicalFile }.getOrNull() ?: return null
            val basePrefix = canonicalBase.path.let { if (it.endsWith(File.separator)) it else it + File.separator }
            return if (candidate.path.startsWith(basePrefix)) candidate else null
        }

        /**
         * Validates that a request path for bundled static assets is strictly confined inside [assetPrefix].
         */
        fun sanitizeStaticAssetPath(rawPath: String): String? {
            val noQuery = rawPath.substringBefore('?').substringBefore('#')
            if (noQuery.contains('\u0000') || noQuery.contains('\\')) return null
            val decoded = runCatching {
                java.net.URLDecoder.decode(noQuery, Charsets.UTF_8.name())
            }.getOrNull() ?: return null
            if (decoded.contains('\u0000') || decoded.contains("..") || decoded.contains('\\')) return null
            val trimmed = decoded.trimStart('/')
            if (trimmed.isEmpty()) return "index.html"
            if (trimmed.any { it.code < 0x20 }) return null
            // Allow only clean relative asset names
            val segments = trimmed.split('/')
            if (segments.any { it.isEmpty() || it == "." || it == ".." }) return null
            return trimmed
        }

        /**
         * Validates and normalizes an optional user-supplied public/tunnel/port-forward URL
         * to a root origin (`http://host[:port]` or `https://host[:port]`).
         * Rejects non-HTTP schemes, userinfo, query strings, fragments, spaces, and extra paths.
         */
        fun normalizePublicBaseUrl(rawUrl: String): String? {
            val trimmed = rawUrl.trim().trimEnd('/')
            if (trimmed.isEmpty() || trimmed.length > 256) return null
            if (trimmed.any { it.code <= 0x20 || it == '\\' }) return null
            if (trimmed.contains('?') || trimmed.contains('#') || trimmed.contains('@')) return null
            val uri = runCatching { java.net.URI(trimmed) }.getOrNull() ?: return null
            val scheme = uri.scheme?.lowercase() ?: return null
            if (scheme != "http" && scheme != "https") return null
            val host = uri.host?.lowercase()?.takeIf { it.isNotBlank() } ?: return null
            if (uri.path.orEmpty().isNotEmpty() && uri.path != "/") return null
            val port = uri.port
            if (port != -1 && port !in 1..65535) return null
            val isDefaultPort = (scheme == "http" && port == 80) || (scheme == "https" && port == 443)
            val hostPart = if (host.contains(':') && !host.startsWith("[")) "[$host]" else host
            return if (port == -1 || isDefaultPort) {
                "$scheme://$hostPart"
            } else {
                "$scheme://$hostPart:$port"
            }
        }

        fun formatPairingCodeForDisplay(code: String): String {
            val clean = code.trim().uppercase()
            return if (clean.length == 8) "${clean.substring(0, 4)}-${clean.substring(4)}" else clean
        }

        private fun sha256Hex(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        private fun constantTimeEqualsHex(a: String, b: String): Boolean {
            if (a.length != b.length) return false
            var diff = 0
            for (i in a.indices) {
                diff = diff or (a[i].code xor b[i].code)
            }
            return diff == 0
        }
    }

    private fun consumeRateToken(
        map: ConcurrentHashMap<String, RateBucket>,
        key: String,
        capacity: Double,
        refillPerSec: Double,
        nowMs: Long,
    ): Boolean {
        if (map.size > MAX_RATE_BUCKETS) {
            val cutoff = nowMs - RATE_BUCKET_STALE_MS
            map.entries.removeIf { it.value.lastRefillMs < cutoff }
        }
        val bucket = map.computeIfAbsent(key) { RateBucket(capacity, nowMs) }
        synchronized(bucket) {
            val elapsedSec = ((nowMs - bucket.lastRefillMs).coerceAtLeast(0L)) / 1000.0
            bucket.tokens = (bucket.tokens + elapsedSec * refillPerSec).coerceAtMost(capacity)
            bucket.lastRefillMs = nowMs
            return if (bucket.tokens >= 1.0) {
                bucket.tokens -= 1.0
                true
            } else {
                false
            }
        }
    }
}
