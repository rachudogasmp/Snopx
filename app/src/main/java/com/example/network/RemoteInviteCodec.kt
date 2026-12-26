package com.example.network

import android.util.Base64
import com.example.data.SnopxPorts

data class RemoteInvite(
    val host: String,
    val tcpPort: Int = SnopxPorts.TCP_CONTROL,
    val webPort: Int = SnopxWebPortalServer.DEFAULT_PORT,
    val name: String = ""
)

/**
 * Encodes/decodes compact shareable SnOpX remote room codes (e.g. SNX://...)
 * supporting IPv4, IPv6, DDNS hostnames, Tailscale/ZeroTier IPs, and public port-forwarded hosts.
 */
object RemoteInviteCodec {

    private val HOST_REGEX = Regex("^[a-zA-Z0-9._-]{3,120}$")

    fun isValidHostOrIp(value: String): Boolean {
        val clean = value.trim()
        return NetworkUtils.isValidIpv4(clean) || HOST_REGEX.matches(clean)
    }

    fun encode(invite: RemoteInvite): String {
        val raw = "${invite.host.trim()}|${invite.tcpPort}|${invite.webPort}|${invite.name.trim().take(24)}"
        val b64 = Base64.encodeToString(raw.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        return "SNX://$b64"
    }

    fun decode(input: String): RemoteInvite? {
        val trimmed = input.trim()
        if (trimmed.startsWith("SNX://", ignoreCase = true)) {
            val payload = trimmed.substringAfter("://")
            val decoded = runCatching {
                String(Base64.decode(payload, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8)
            }.getOrNull() ?: return null
            val parts = decoded.split("|")
            val host = parts.getOrNull(0)?.trim().orEmpty()
            if (!isValidHostOrIp(host)) return null
            val tcpPort = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..65535 } ?: SnopxPorts.TCP_CONTROL
            val webPort = parts.getOrNull(2)?.toIntOrNull()?.takeIf { it in 1..65535 } ?: SnopxWebPortalServer.DEFAULT_PORT
            val name = parts.getOrNull(3)?.trim().orEmpty()
            return RemoteInvite(host = host, tcpPort = tcpPort, webPort = webPort, name = name)
        }
        // Fallback: allow pasting plain host or host:port
        val hostPart = trimmed.substringBefore(":").trim()
        val portPart = if (trimmed.contains(":")) trimmed.substringAfter(":").toIntOrNull() else null
        if (isValidHostOrIp(hostPart)) {
            return RemoteInvite(
                host = hostPart,
                tcpPort = portPart?.takeIf { it in 1..65535 } ?: SnopxPorts.TCP_CONTROL,
                name = ""
            )
        }
        return null
    }
}
