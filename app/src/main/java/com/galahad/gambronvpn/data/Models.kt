package com.galahad.gambronvpn.data

import com.galahad.gambronvpn.core.MasqueTlsConfig
import com.galahad.gambronvpn.core.WarpEndpoint

data class MasqueAccount(
    val deviceId: String,
    val token: String,
    val privateKeyPkcs8Base64: String,
    val publicKeySpkiBase64: String,
    val peerPublicKeyPem: String,
    val ipv4: String,
    val ipv6: String,
    val endpoint: String,
    val createdAt: String
)

data class ScannedEndpoint(
    val ipAddress: String,
    val port: Int,
    val pingMs: Int,
    val packetLoss: Double = 0.0,
    val speedMbps: Double = 0.0,
    val isOptimal: Boolean = false,
    val protocol: String = "HTTP/2"
) {
    fun formattedEndpoint(): String = WarpEndpoint.formatHostPort(ipAddress, port)
}

enum class ProtocolMode(val label: String) {
    AUTO("خودکار"),
    H3("HTTP/3"),
    H2("HTTP/2");

    companion object {
        fun parse(value: String?): ProtocolMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: AUTO
    }
}

enum class ScanDepth(val label: String) {
    QUICK("سریع"),
    DEEP("عمیق");

    companion object {
        fun parse(value: String?): ScanDepth =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: QUICK
    }
}

data class VpnSettings(
    val protocolMode: ProtocolMode = ProtocolMode.AUTO,
    val scanDepth: ScanDepth = ScanDepth.QUICK,
    val mtu: Int = 1280,
    val enableIpv6: Boolean = true,
    val sni: String = "",
    val autoScanOnConnect: Boolean = true
)
