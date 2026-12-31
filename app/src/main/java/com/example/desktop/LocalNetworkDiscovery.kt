package com.example.desktop

import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket

/**
 * Discovers reachable IPv4 network endpoints for WeAnimate Desktop Connect
 * (Wi-Fi, Ethernet, Hotspot, USB/Bluetooth tethering, VPN/Mesh, Mobile Data,
 * and loopback for local tunnels or ADB reverse) and binds available ports.
 */
object LocalNetworkDiscovery {

    const val WILDCARD_IPV4 = "0.0.0.0"

    data class LanEndpoint(
        val ipAddress: String,
        val interfaceName: String,
        val isPrivateLan: Boolean,
        val isLoopback: Boolean,
        val kindLabel: String = if (isLoopback) "Localhost (Tunnel)" else if (isPrivateLan) "Local Network" else "Network",
    )

    fun discoverAllReachableAddresses(includeLoopback: Boolean = true): List<LanEndpoint> {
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
                    if (ip == WILDCARD_IPV4) continue
                    val isPriv = isPrivateLanIpv4(addr)
                    val isLinkLocal = addr.isLinkLocalAddress
                    if (isLinkLocal) continue
                    val name = nif.name.orEmpty()
                    val (score, kindLabel) = classifyInterface(name, isPriv, isLoopback)
                    if (score > 0 && (!isLoopback || includeLoopback)) {
                        candidates += score to LanEndpoint(
                            ipAddress = ip,
                            interfaceName = nif.displayName ?: nif.name ?: "network",
                            isPrivateLan = isPriv,
                            isLoopback = isLoopback,
                            kindLabel = kindLabel,
                        )
                    }
                }
            }
        }
        val sorted = candidates
            .sortedByDescending { it.first }
            .map { it.second }
            .distinctBy { it.ipAddress }
            .toMutableList()

        if (includeLoopback && sorted.none { it.isLoopback }) {
            sorted += LanEndpoint(
                ipAddress = "127.0.0.1",
                interfaceName = "loopback",
                isPrivateLan = false,
                isLoopback = true,
                kindLabel = "Localhost (Tunnel)",
            )
        }
        return sorted
    }

    fun discoverBestLanAddress(allowLoopbackFallback: Boolean = false): LanEndpoint? {
        val all = discoverAllReachableAddresses(includeLoopback = allowLoopbackFallback)
        return all.firstOrNull { !it.isLoopback } ?: if (allowLoopbackFallback) {
            all.firstOrNull { it.isLoopback } ?: LanEndpoint(
                ipAddress = "127.0.0.1",
                interfaceName = "loopback",
                isPrivateLan = false,
                isLoopback = true,
                kindLabel = "Localhost (Tunnel)",
            )
        } else {
            null
        }
    }

    /**
     * Opens a ServerSocket bound to [bindHost] (`0.0.0.0` listens on every active
     * interface: Wi-Fi, Hotspot, VPN, Mobile Data, and localhost tunnels simultaneously),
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
            "Could not bind server port starting at $startPort on $bindHost: ${lastError?.message}",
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

    fun isLoopbackAddress(rawIp: String?): Boolean {
        val clean = rawIp?.trim()?.lowercase().orEmpty()
        return clean == "127.0.0.1" ||
            clean == "::1" ||
            clean == "0:0:0:0:0:0:0:1" ||
            clean == "localhost"
    }

    private fun classifyInterface(
        name: String,
        isPrivateLan: Boolean,
        isLoopback: Boolean,
    ): Pair<Int, String> {
        if (isLoopback) return 5 to "Localhost (Tunnel)"
        val lower = name.lowercase()
        val isWifi = lower.startsWith("wlan") || lower.startsWith("wifi") || lower.startsWith("wl")
        val isEth = lower.startsWith("eth") || lower.startsWith("en")
        val isHotspot = lower.startsWith("ap") || lower.startsWith("swlan") || lower.startsWith("softap")
        val isUsbOrBt = lower.startsWith("rndis") || lower.startsWith("usb") ||
            lower.startsWith("bnep") || lower.startsWith("bt-pan") || lower.startsWith("ncm")
        val isVpn = lower.startsWith("tun") || lower.startsWith("ppp") ||
            lower.startsWith("wg") || lower.startsWith("tailscale") || lower.startsWith("zt")
        val isCellular = lower.startsWith("rmnet") || lower.startsWith("ccmni") ||
            lower.startsWith("pdp") || lower.startsWith("wwan") || lower.startsWith("seth")

        return when {
            isWifi && isPrivateLan -> 100 to "Wi-Fi"
            isEth && isPrivateLan -> 95 to "Ethernet"
            isHotspot && isPrivateLan -> 90 to "Hotspot"
            isUsbOrBt && isPrivateLan -> 85 to "USB / BT Tether"
            isVpn -> (if (isPrivateLan) 70 else 65) to "VPN / Mesh"
            isHotspot -> 60 to "Hotspot"
            isWifi -> 58 to "Wi-Fi"
            isEth -> 55 to "Ethernet"
            isUsbOrBt -> 50 to "USB / BT Tether"
            isPrivateLan -> 45 to "Local Network"
            isCellular -> 25 to "Mobile Data"
            else -> 20 to "Network"
        }
    }
}
