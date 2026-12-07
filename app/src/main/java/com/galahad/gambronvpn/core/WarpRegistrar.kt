package com.galahad.gambronvpn.core

import com.galahad.gambronvpn.data.MasqueAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.net.ssl.HttpsURLConnection


object WarpRegistrar {

    private const val REG_URL = "https://api.devices.cloudflare.com/v0a4471/reg"
    private const val REG_FALLBACK_URL = "https://api.cloudflareclient.com/v0a4471/reg"
    private const val USER_AGENT = "WARP for Android"
    private const val CLIENT_VERSION = "a-6.35-4471"

    suspend fun register(preferredEndpoint: String? = null): Result<MasqueAccount> =
        withContext(Dispatchers.IO) {
            runCatching {
                val rng = SecureRandom()
                val dummyKey = ByteArray(32).also(rng::nextBytes)
                val serial = ByteArray(8).also(rng::nextBytes)

                val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.format(Date())

                val postBody = JSONObject()
                    .put("key", Base64.getEncoder().encodeToString(dummyKey))
                    .put("key_type", "curve25519")
                    .put("tunnel_type", "wireguard")
                    .put("install_id", "")
                    .put("fcm_token", "")
                    .put("tos", iso)
                    .put("model", "Android")
                    .put("serial_number", Base64.getEncoder().encodeToString(serial))
                    .put("os_version", "10")
                    .put("locale", "en_US")
                    .toString()

                val (baseUrl, postText) = runCatching {
                    REG_URL to request(REG_URL, "POST", postBody, null)
                }.getOrElse {
                    REG_FALLBACK_URL to request(REG_FALLBACK_URL, "POST", postBody, null)
                }

                val post = JSONObject(postText)
                val deviceId = post.optString("id")
                val token = post.optString("token")
                require(deviceId.isNotBlank() && token.isNotBlank()) {
                    "Cloudflare registration did not return a device id/token"
                }

                val keyPair = Certificates.generateEcP256KeyPair()
                val publicSpki = Certificates.encodePublicKeyBase64(keyPair.public)
                val privatePkcs8 = Certificates.encodePrivateKeyBase64(keyPair.private)

                val patchBody = JSONObject()
                    .put("key", publicSpki)
                    .put("key_type", "secp256r1")
                    .put("tunnel_type", "masque")
                    .put("name", "gambron-vpn")
                    .toString()

                val patchText = request("$baseUrl/$deviceId", "PATCH", patchBody, token)
                val patch = JSONObject(patchText)
                val config = patch.optJSONObject("config") ?: JSONObject()

                val peers = config.optJSONArray("peers")
                val firstPeer = if (peers != null && peers.length() > 0) peers.optJSONObject(0) else null
                val peerKey = firstPeer?.optString("public_key").orEmpty()
                val endpointObj = firstPeer?.optJSONObject("endpoint")
                val port = endpointObj?.optJSONArray("ports")?.let { ports ->
                    if (ports.length() > 0) ports.optInt(0, 443) else 443
                } ?: 443
                val apiV4 = endpointObj?.optString("v4").orEmpty().substringBefore(':')
                val apiV6 = endpointObj?.optString("v6").orEmpty()
                    .substringBeforeLast(':')
                    .removeSurrounding("[", "]")
                val apiEndpoint = WarpEndpoint.of(apiV4, port.toString())?.toString()
                    ?: WarpEndpoint.of(apiV6, port.toString())?.toString()
                    ?: "162.159.198.2:443"

                val iface = config.optJSONObject("interface")
                val addresses = iface?.optJSONObject("addresses")
                val ipv4 = addresses?.optString("v4").orEmpty().substringBefore('/').ifBlank { "172.16.0.2" }
                val ipv6 = addresses?.optString("v6").orEmpty().substringBefore('/')

                require(peerKey.isNotBlank()) {
                    "Cloudflare MASQUE enrollment did not return the peer public key"
                }

                val label = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
                val endpoint = preferredEndpoint?.let { WarpEndpoint.parse(it)?.toString() } ?: apiEndpoint

                MasqueAccount(
                    deviceId = deviceId,
                    token = token,
                    privateKeyPkcs8Base64 = privatePkcs8,
                    publicKeySpkiBase64 = publicSpki,
                    peerPublicKeyPem = peerKey,
                    ipv4 = ipv4,
                    ipv6 = ipv6,
                    endpoint = endpoint,
                    createdAt = label
                )
            }
        }

    private fun request(url: String, method: String, body: String, bearer: String?): String {
        val conn = (URL(url).openConnection() as HttpsURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 15_000
            doInput = true
            doOutput = true
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("CF-Client-Version", CLIENT_VERSION)
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            if (!bearer.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $bearer")
            }
        }
        try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(body)
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val text = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            if (code !in 200..299) {
                throw IllegalStateException("Cloudflare $method $code: ${text.take(300)}")
            }
            return text
        } finally {
            conn.disconnect()
        }
    }
}
