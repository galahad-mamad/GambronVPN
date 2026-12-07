
package com.galahad.gambronvpn.core

import android.net.ssl.SSLSockets
import android.os.Build
import tech.kwik.agent15.TlsConstants
import tech.kwik.core.QuicClientConnection
import java.security.KeyPairGenerator
import java.util.Locale
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket

object MasqueTlsConfig {


    const val DEFAULT_MASQUE_SNI = "stackoverflow.com"

    val PREFERRED_SNI_FALLBACKS: List<String> = listOf(
        "stackoverflow.com",
        "chess.com",
        "covered.ir"
    )

    val SNI_WHITELIST: List<String> = listOf(
        "stackoverflow.com",
        "chess.com",
        "covered.ir",
        "www.speedtest.net",
        "www.python.org",
        "www.debian.org",
        "www.kernel.org",
        "www.gitlab.com",
        "www.w3.org",
        "www.doi.org",
        "substack.com",
        "researchgate.net",
        "notion.com",
        "patreon.com",
        "ipify.org",
        "hcaptcha.com",
        "perplexity.ai",
        "serverfault.com",
        "superuser.com",
        "npmjs.com",
        "pnpm.io",
        "tailwindcss.com",
        "rust-lang.org",
        "www.cloudflare.com",
        "cdnjs.cloudflare.com",
        "developers.cloudflare.com",
        "one.one.one.one",
        "www.medium.com",
        "medium.com",
        "gitlab.com",
        "github.com",
        "www.github.com",
        "raw.githubusercontent.com",
        "www.udemy.com",
        "udemy.com",
        "www.coursera.org",
        "coursera.org",
        "www.canva.com",
        "canva.com",
        "www.figma.com",
        "figma.com",
        "www.shopify.com",
        "shopify.com",
        "www.zendesk.com",
        "zendesk.com",
        "discord.com",
        "www.discord.com",
        "www.reddit.com",
        "reddit.com",
        "www.quora.com",
        "quora.com",
        "www.atlassian.com",
        "atlassian.com",
        "bitbucket.org",
        "www.bitbucket.org",
        "trello.com",
        "www.trello.com",
        "slack.com",
        "www.slack.com",
        "openai.com",
        "www.openai.com",
        "api.openai.com",
        "claude.ai",
        "www.anthropic.com",
        "anthropic.com",
        "www.digitalocean.com",
        "digitalocean.com",
        "www.linode.com",
        "linode.com",
        "vultr.com",
        "www.vultr.com",
        "www.ibm.com",
        "ibm.com",
        "www.crunchbase.com",
        "crunchbase.com",
        "www.ycombinator.com",
        "news.ycombinator.com",
        "ycombinator.com",
        "www.producthunt.com",
        "producthunt.com",
        "www.notion.so",
        "notion.so",
        "radar.cloudflare.com"
    )


    val SNI_CANDIDATES: List<String> = SNI_WHITELIST + listOf(
        "consumer-masque.cloudflareclient.com",
        "cloudflareaccess.com"
    )


    @Deprecated("Use DEFAULT_MASQUE_SNI; the official MASQUE SNI is now the default")
    const val LEGACY_CONNECT_SNI = DEFAULT_MASQUE_SNI


    const val MASQUE_AUTHORITY = "cloudflareaccess.com"
    const val MASQUE_PATH = "/"


    val MASQUE_PIN_HEX_LIST: List<String> = listOf(
        "eb591b36ab26ba617e98371918c10bcdeae3742db6e76543f94be524dce1d555",
        "2a38b69b256696c09a11fbf1474fe3902363633ab00dd9c297b2de649b72d72e",
        "3fbb1d7452d32b3881eb4b5d48421445b6b9d8f5225959f033532d502637b040"
    )

    val MASQUE_SPKI_PINS_SHA256: List<ByteArray> = MASQUE_PIN_HEX_LIST.map(::hexToBytes)


    val CHROME_TLS13_CIPHERS: List<String> = listOf(
        "TLS_AES_128_GCM_SHA256",
        "TLS_AES_256_GCM_SHA384",
        "TLS_CHACHA20_POLY1305_SHA256"
    )


    val CHROME_TLS12_CIPHERS: List<String> = listOf(
        "TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256",
        "TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256",
        "TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384",
        "TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384",
        "TLS_ECDHE_ECDSA_WITH_CHACHA20_POLY1305_SHA256",
        "TLS_ECDHE_RSA_WITH_CHACHA20_POLY1305_SHA256",
        "TLS_ECDHE_RSA_WITH_AES_128_CBC_SHA",
        "TLS_ECDHE_RSA_WITH_AES_256_CBC_SHA",
        "TLS_RSA_WITH_AES_128_GCM_SHA256",
        "TLS_RSA_WITH_AES_256_GCM_SHA384",
        "TLS_RSA_WITH_AES_128_CBC_SHA",
        "TLS_RSA_WITH_AES_256_CBC_SHA"
    )


    const val ANDROID_GREASE_LIMITATION_NOTE =
        "Android Conscrypt SSLSocket and Kwik agent15 do not expose BoringSSL hooks for GREASE " +
            "signature algorithms (SSL_CTX_set_grease_sigalgs_enabled), GREASE extensions/groups/ciphers, " +
            "ML-DSA sigalgs, X25519MLKEM768 key exchange, ALPS (0x44cd), Brotli cert compression, " +
            "trust_anchors (0xca34), server_padding (6000), ECH GREASE, or extension permutation " +
            "without bundling native BoringSSL (libaether.so). Pure-Kotlin alignment configures " +
            "Chrome's TLS 1.3/1.2 cipher order, ALPN (h2, http/1.1), the official MASQUE SNI " +
            "(consumer-masque.cloudflareclient.com), session tickets, and available X25519/P-256/P-384 " +
            "groups without unsafe native/dlopen hooks."


    fun masqueSniOf(raw: String?): Result<String> {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return Result.success(DEFAULT_MASQUE_SNI)
        val normalized = if (trimmed.endsWith('.')) trimmed.dropLast(1) else trimmed
        if (normalized.isEmpty() || normalized.endsWith('.') ||
            WarpEndpoint.isIpLiteral(normalized) || !isValidDomain(normalized)
        ) {
            return Result.failure(IllegalArgumentException("--masque-sni: $trimmed is no domain name"))
        }
        return Result.success(normalized.lowercase(Locale.ROOT))
    }

    fun masqueSniOrDefault(raw: String?): String =
        masqueSniOf(raw).getOrDefault(DEFAULT_MASQUE_SNI)


    fun sniCandidates(preferred: String? = null): List<String> {
        val manual = parseSniList(preferred)
        val result = LinkedHashSet<String>(SNI_CANDIDATES.size + manual.size + 8)
        result.addAll(manual)
        result.addAll(PREFERRED_SNI_FALLBACKS)
        result.addAll(SNI_CANDIDATES)
        return result.toList()
    }

    fun parseSniList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(',', '\n', ';', ' ')
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .mapNotNull { masqueSniOf(it).getOrNull() }
            .distinct()
    }

    fun buildSniCandidatesFromList(userList: List<String>, fallback: List<String> = SNI_CANDIDATES): List<String> {
        val result = LinkedHashSet<String>(userList.size + fallback.size)
        result.addAll(userList)
        result.addAll(PREFERRED_SNI_FALLBACKS)
        result.addAll(fallback)
        return result.toList()
    }

    internal fun isValidDomain(domain: String): Boolean {
        if (domain.length !in 1..253 || '.' !in domain) return false
        val labels = domain.split('.')
        if (labels.any { it.isEmpty() || it.length > 63 }) return false
        return labels.all { label ->
            val first = label.first()
            val last = label.last()
            first.isLetterOrDigit() && last.isLetterOrDigit() &&
                label.all { ch -> ch.isLetterOrDigit() || ch == '-' || ch == '_' }
        }
    }

    fun selectChromeOrderedCiphers(supported: Array<String>): Array<String> {
        val supportedSet = supported.toHashSet()
        val ordered = mutableListOf<String>()
        for (suite in CHROME_TLS13_CIPHERS + CHROME_TLS12_CIPHERS) {
            if (suite in supportedSet && suite !in ordered) {
                ordered.add(suite)
            }
        }
        return if (ordered.isNotEmpty()) ordered.toTypedArray() else supported
    }

    fun applyChromeH2TlsProfile(
        sslSocket: SSLSocket,
        sni: String,
        alpn: Array<String> = arrayOf("h2", "http/1.1")
    ) {
        val supportedProtocols = sslSocket.supportedProtocols.toSet()
        val wantedProtocols = listOf("TLSv1.3", "TLSv1.2").filter { it in supportedProtocols }
        if (wantedProtocols.isNotEmpty()) {
            sslSocket.enabledProtocols = wantedProtocols.toTypedArray()
        }

        sslSocket.enabledCipherSuites = selectChromeOrderedCiphers(sslSocket.supportedCipherSuites)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                if (SSLSockets.isSupportedSocket(sslSocket)) {
                    SSLSockets.setUseSessionTickets(sslSocket, true)
                }
            }
        }

        val resolvedSni = masqueSniOrDefault(sni)
        sslSocket.sslParameters = sslSocket.sslParameters.apply {
            serverNames = listOf(SNIHostName(resolvedSni))
            applicationProtocols = alpn
        }
    }

    fun applyChromeH3Profile(builder: QuicClientConnection.Builder): QuicClientConnection.Builder {
        builder
            .cipherSuite(TlsConstants.CipherSuite.TLS_AES_128_GCM_SHA256)
            .cipherSuite(TlsConstants.CipherSuite.TLS_AES_256_GCM_SHA384)
            .cipherSuite(TlsConstants.CipherSuite.TLS_CHACHA20_POLY1305_SHA256)

        val x25519Supported = isX25519JcaSupported()
        val supported = if (x25519Supported) {
            listOf(
                TlsConstants.NamedGroup.x25519,
                TlsConstants.NamedGroup.secp256r1,
                TlsConstants.NamedGroup.secp384r1
            )
        } else {
            listOf(
                TlsConstants.NamedGroup.secp256r1,
                TlsConstants.NamedGroup.secp384r1
            )
        }
        val keyShares = if (x25519Supported) {
            listOf(TlsConstants.NamedGroup.x25519)
        } else {
            listOf(TlsConstants.NamedGroup.secp256r1)
        }
        return builder
            .supportedGroups(supported)
            .preferredGroups(keyShares)
    }

    fun isX25519JcaSupported(): Boolean = runCatching {
        KeyPairGenerator.getInstance("X25519")
        true
    }.getOrDefault(false)

    private fun hexToBytes(hex: String): ByteArray {
        val len = hex.length / 2
        return ByteArray(len) { i ->
            hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }
}
