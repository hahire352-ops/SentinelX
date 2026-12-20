package com.sentinelx.app

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings
import java.util.UUID

enum class ConnectionType(val label: String) {
    WIFI("Wi-Fi"),
    CELLULAR("Cellular"),
    ETHERNET("Ethernet"),
    OTHER("Connected"),
    OFFLINE("Offline")
}

enum class NetworkAlertSeverity(val label: String, val rank: Int) {
    CRITICAL("Critical", 0),
    HIGH("High", 1),
    MEDIUM("Medium", 2),
    WARNING("Warning", 2),
    INFO("Low", 3)
}

data class NetworkAlert(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val detail: String,
    val severity: NetworkAlertSeverity,
    val host: String = "",
    val timestampMillis: Long = System.currentTimeMillis(),
    val resolved: Boolean = false
)

enum class DnsProviderPreset(
    val label: String,
    val hostname: String,
    val summary: String
) {
    CLOUDFLARE(
        label = "Cloudflare",
        hostname = "1dot1dot1dot1.cloudflare-dns.com",
        summary = "Fast privacy-focused encrypted DNS."
    ),
    QUAD9(
        label = "Quad9",
        hostname = "dns.quad9.net",
        summary = "Blocks known malicious domains at DNS level."
    ),
    GOOGLE(
        label = "Google",
        hostname = "dns.google",
        summary = "Widely available encrypted DNS resolver."
    ),
    ADGUARD(
        label = "AdGuard",
        hostname = "dns.adguard-dns.com",
        summary = "Encrypted DNS with tracker and ad blocking."
    ),
    ISP_DEFAULT(
        label = "Automatic",
        hostname = "",
        summary = "Uses your network's default DNS configuration."
    ),
    CUSTOM(
        label = "Custom",
        hostname = "",
        summary = "Record your own Private DNS provider hostname."
    );

    companion object {
        fun fromId(id: String): DnsProviderPreset =
            entries.firstOrNull { it.name.equals(id, ignoreCase = true) } ?: CLOUDFLARE
    }
}

data class NetworkStatus(
    val connectionType: ConnectionType,
    val isConnected: Boolean,
    val isValidated: Boolean,
    val isMetered: Boolean,
    val isVpnTransportActive: Boolean,
    val advisory: String
)

/**
 * Inspects real Android network transport flags via ConnectivityManager.
 * Does NOT inspect packet payloads, DNS packets, or intercept private traffic.
 */
object NetworkInspector {
    fun inspect(context: Context): NetworkStatus {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching offlineStatus()
            val network = cm.activeNetwork ?: return@runCatching offlineStatus()
            val caps = cm.getNetworkCapabilities(network) ?: return@runCatching offlineStatus()

            val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            val isMetered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            val isVpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)

            val type = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> ConnectionType.WIFI
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> ConnectionType.CELLULAR
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> ConnectionType.ETHERNET
                hasInternet -> ConnectionType.OTHER
                else -> ConnectionType.OFFLINE
            }

            val advisory = when {
                type == ConnectionType.OFFLINE ->
                    "Device appears offline. Offline checks and your encrypted vault remain available."
                type == ConnectionType.WIFI && !isVpn ->
                    "Connected to Wi-Fi without an active VPN. Avoid sensitive banking on public hotspots."
                type == ConnectionType.WIFI && isVpn ->
                    "Wi-Fi connected with an active OS VPN transport."
                type == ConnectionType.CELLULAR ->
                    "Connected over cellular data. Generally safer than open public Wi-Fi."
                else ->
                    "Network transport active. Always confirm HTTPS before signing into accounts."
            }

            NetworkStatus(
                connectionType = type,
                isConnected = hasInternet,
                isValidated = isValidated,
                isMetered = isMetered,
                isVpnTransportActive = isVpn,
                advisory = advisory
            )
        }.getOrElse { offlineStatus() }
    }

    fun upgradeHttpToHttps(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (!trimmed.lowercase().startsWith("http://")) return null
        return "https://" + trimmed.substring(7)
    }

    fun openPrivateDnsSettings(context: Context): Boolean {
        val wireless = Intent(Settings.ACTION_WIRELESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(wireless)
            true
        }.getOrElse {
            val fallback = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                context.startActivity(fallback)
                true
            }.getOrDefault(false)
        }
    }

    private fun offlineStatus() = NetworkStatus(
        connectionType = ConnectionType.OFFLINE,
        isConnected = false,
        isValidated = false,
        isMetered = false,
        isVpnTransportActive = false,
        advisory = "No active network detected. All SentinelX checks work offline."
    )
}

