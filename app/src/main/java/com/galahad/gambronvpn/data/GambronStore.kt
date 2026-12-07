package com.galahad.gambronvpn.data

import android.content.Context
import android.content.SharedPreferences
import com.galahad.gambronvpn.core.MasqueTlsConfig
import org.json.JSONArray
import org.json.JSONObject

class GambronStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("gambron_store", Context.MODE_PRIVATE)

    fun loadAccount(): MasqueAccount? = runCatching {
        val raw = prefs.getString(KEY_ACCOUNT, null) ?: return null
        val o = JSONObject(raw)
        MasqueAccount(
            deviceId = o.optString("deviceId"),
            token = o.optString("token"),
            privateKeyPkcs8Base64 = o.optString("privateKey"),
            publicKeySpkiBase64 = o.optString("publicKey"),
            peerPublicKeyPem = o.optString("peerPublicKey"),
            ipv4 = o.optString("ipv4", "172.16.0.2"),
            ipv6 = o.optString("ipv6"),
            endpoint = o.optString("endpoint", DEFAULT_ENDPOINT),
            createdAt = o.optString("createdAt")
        ).takeIf { it.deviceId.isNotBlank() && it.privateKeyPkcs8Base64.isNotBlank() }
    }.getOrNull()

    fun saveAccount(account: MasqueAccount) {
        val o = JSONObject()
            .put("deviceId", account.deviceId)
            .put("token", account.token)
            .put("privateKey", account.privateKeyPkcs8Base64)
            .put("publicKey", account.publicKeySpkiBase64)
            .put("peerPublicKey", account.peerPublicKeyPem)
            .put("ipv4", account.ipv4)
            .put("ipv6", account.ipv6)
            .put("endpoint", account.endpoint)
            .put("createdAt", account.createdAt)
        prefs.edit().putString(KEY_ACCOUNT, o.toString()).apply()
    }

    fun clearAccount() {
        prefs.edit().remove(KEY_ACCOUNT).remove(KEY_ENDPOINTS).remove(KEY_SCAN_TIME).remove(KEY_PREFERRED).apply()
    }

    fun loadSettings(): VpnSettings {
        val p = prefs.getString(KEY_PROTOCOL, null)?.let(ProtocolMode::parse) ?: ProtocolMode.AUTO
        val d = prefs.getString(KEY_SCAN_DEPTH, null)?.let(ScanDepth::parse) ?: ScanDepth.QUICK
        return VpnSettings(
            protocolMode = p,
            scanDepth = d,
            mtu = prefs.getInt(KEY_MTU, 1280).coerceIn(1100, 1420),
            enableIpv6 = prefs.getBoolean(KEY_IPV6, true),

            sni = prefs.getString(KEY_SNI, "")?.trim().orEmpty().let { v ->
                val oldDefaults = setOf(
                    "consumer-masque.cloudflareclient.com",
                    "www.cloudflare.com",
                    "cloudflareaccess.com",
                    "www.python.org"
                )
                if (v in oldDefaults) "" else v
            },
            autoScanOnConnect = prefs.getBoolean(KEY_AUTO_SCAN, true)
        )
    }

    fun saveSettings(settings: VpnSettings) {
        prefs.edit()
            .putString(KEY_PROTOCOL, settings.protocolMode.name)
            .putString(KEY_SCAN_DEPTH, settings.scanDepth.name)
            .putInt(KEY_MTU, settings.mtu)
            .putBoolean(KEY_IPV6, settings.enableIpv6)
            .putString(KEY_SNI, settings.sni)
            .putBoolean(KEY_AUTO_SCAN, settings.autoScanOnConnect)
            .apply()
    }

    fun loadEndpoints(): List<ScannedEndpoint> = runCatching {
        val raw = prefs.getString(KEY_ENDPOINTS, null) ?: return emptyList()
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val host = o.optString("ip")
                val port = o.optInt("port", 443)
                if (host.isBlank()) continue
                add(
                    ScannedEndpoint(
                        ipAddress = host,
                        port = port,
                        pingMs = o.optInt("ping", 0).coerceAtLeast(1),
                        packetLoss = o.optDouble("loss", 0.0),
                        speedMbps = o.optDouble("speed", 0.0),
                        isOptimal = o.optBoolean("optimal", false),
                        protocol = o.optString("protocol", "HTTP/2")
                    )
                )
            }
        }
    }.getOrElse { emptyList() }

    fun saveEndpoints(endpoints: List<ScannedEndpoint>) {
        val arr = JSONArray()
        for (e in endpoints) {
            arr.put(
                JSONObject()
                    .put("ip", e.ipAddress)
                    .put("port", e.port)
                    .put("ping", e.pingMs)
                    .put("loss", e.packetLoss)
                    .put("speed", e.speedMbps)
                    .put("optimal", e.isOptimal)
                    .put("protocol", e.protocol)
            )
        }
        prefs.edit()
            .putString(KEY_ENDPOINTS, arr.toString())
            .putLong(KEY_SCAN_TIME, System.currentTimeMillis())
            .apply()
    }

    fun lastScanAt(): Long = prefs.getLong(KEY_SCAN_TIME, 0L)

    fun preferredEndpoint(): String? = prefs.getString(KEY_PREFERRED, null)?.takeIf { it.isNotBlank() }

    fun setPreferredEndpoint(endpoint: String?) {
        prefs.edit().apply {
            if (endpoint.isNullOrBlank()) remove(KEY_PREFERRED) else putString(KEY_PREFERRED, endpoint)
        }.apply()
    }

    companion object {
        const val DEFAULT_ENDPOINT = "162.159.198.2:443"
        private const val KEY_ACCOUNT = "account"
        private const val KEY_ENDPOINTS = "endpoints"
        private const val KEY_SCAN_TIME = "scan_time"
        private const val KEY_PREFERRED = "preferred_endpoint"
        private const val KEY_PROTOCOL = "protocol"
        private const val KEY_SCAN_DEPTH = "scan_depth"
        private const val KEY_MTU = "mtu"
        private const val KEY_IPV6 = "ipv6"
        private const val KEY_SNI = "sni"
        private const val KEY_AUTO_SCAN = "auto_scan"
    }
}
