package com.example.desktop

import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket

/**
 * Discovers the active private LAN IPv4 address for WeAnimate Desktop Connect
 * and selects an available local port with automatic fallback probing.
 */
object LocalNetworkDiscovery {

    data class LanEndpoint(
        val ipAddress: String,
        val interfaceName: String,
        val isPrivateLan: Boolean,
        val isLoopback: Boolean,
    )

    fun discoverBestLanAddress(allowLoopbackFallback: Boolean = false): LanEndpoint? {
        val candidates = mutableListOf<Pair<Int, LanEndpoint>>()
        val interfaces = runCatching { NetworkInterface.getNetworkInterfaces() }.getOrNull()
        if (interfaces != null) {
            while (interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                val isUp = runCatching { nif.isUp }.getOrDefault(false)
                val isLoopback = runCatching { nif.isLoopback }.getOrDefault(false)
                val isVirtual = runCatching { nif.isVirtual }.getOrDefault(false)
                if (!isUp || isVirtual) continue
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr !is Inet4Address) continue
                    val ip = addr.hostAddress ?: continue
                    val isPriv = isPrivateLanIpv4(addr)
                    val score = scoreInterface(nif.name.orEmpty(), isPriv, isLoopback)
                    if (score > 0 || (allowLoopbackFallback && isLoopback)) {
                        candidates += score to LanEndpoint(
                            ipAddress = ip,
                            interfaceName = nif.displayName ?: nif.name ?: "network",
                            isPrivateLan = isPriv,
                            isLoopback = isLoopback,
                        )
                    }
                }
            }
        }
        val best = candidates.maxByOrNull { it.first }?.second
        if (best != null) return best
        return if (allowLoopbackFallback) {
            LanEndpoint(
                ipAddress = "127.0.0.1",
                interfaceName = "loopback",
                isPrivateLan = false,
                isLoopback = true,
            )
        } else {
            null
        }
    }

    /**
     * Opens a ServerSocket bound specifically to [bindHost] (or private LAN interface),
     * trying [preferredPort] first and probing subsequent ports if already occupied.
     */
    fun bindAvailableSocket(
        bindHost: String,
        preferredPort: Int = DesktopProtocol.DEFAULT_PORT,
        maxAttempts: Int = DesktopProtocol.MAX_PORT_FALLBACK_ATTEMPTS,
        serverSocketFactory: ((Int, InetAddress) -> ServerSocket)? = null,
    ): ServerSocket {
        val bindAddr = InetAddress.getByName(bindHost)
        val create: (Int) -> ServerSocket = { p ->
            (serverSocketFactory?.invoke(p, bindAddr) ?: ServerSocket(p, 32, bindAddr)).apply {
                reuseAddress = true
            }
        }
        val startPort = if (preferredPort == 0) 0 else preferredPort.coerceIn(1024, 65535)
        if (startPort == 0) {
            return create(0)
        }
        var lastError: Throwable? = null
        for (offset in 0 until maxAttempts.coerceAtLeast(1)) {
            val port = startPort + offset
            if (port > 65535) break
            try {
                return create(port)
            } catch (t: Throwable) {
                lastError = t
            }
        }
        throw IllegalStateException(
            "Could not bind local server port starting at $startPort on $bindHost: ${lastError?.message}",
            lastError,
        )
    }

    fun isPrivateLanIpv4(addr: Inet4Address): Boolean {
        val b = addr.address
        if (b.size != 4) return false
        val a0 = b[0].toInt() and 0xFF
        val a1 = b[1].toInt() and 0xFF
        return a0 == 10 ||
            (a0 == 172 && a1 in 16..31) ||
            (a0 == 192 && a1 == 168)
    }

    private fun scoreInterface(name: String, isPrivateLan: Boolean, isLoopback: Boolean): Int {
        if (isLoopback) return 0
        if (!isPrivateLan) return 0
        val lower = name.lowercase()
        return when {
            lower.startsWith("wlan") || lower.startsWith("wifi") || lower.startsWith("wl") -> 100
            lower.startsWith("eth") || lower.startsWith("en") -> 90
            lower.startsWith("ap") || lower.startsWith("swlan") -> 85 // Hotspot AP
            lower.startsWith("rndis") || lower.startsWith("usb") -> 75 // USB tethering
            lower.startsWith("tun") || lower.startsWith("ppp") -> 20
            else -> 50
        }
    }
}
