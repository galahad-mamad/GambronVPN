package com.galahad.gambronvpn

import com.galahad.gambronvpn.core.Certificates
import com.galahad.gambronvpn.core.DataPlaneProbe
import com.galahad.gambronvpn.core.HpackSupport
import com.galahad.gambronvpn.core.Http2Tunnel
import com.galahad.gambronvpn.core.Http3Tunnel
import com.galahad.gambronvpn.core.MasqueTlsConfig
import com.galahad.gambronvpn.core.MasqueTunnel
import com.galahad.gambronvpn.core.WarpEndpoint
import com.galahad.gambronvpn.data.MasqueAccount
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.security.KeyPair
import java.util.Properties


class LiveMasqueTest {

    private fun loadAccount(): MasqueAccount? {
        val path = System.getenv("GAMBRON_LIVE_ACCOUNT")
            ?: File(System.getProperty("java.io.tmpdir"), "gambron-account.properties").absolutePath
        val file = File(path)
        if (!file.exists()) return null
        val props = Properties().apply { file.inputStream().use { load(it) } }
        return MasqueAccount(
            deviceId = props.getProperty("deviceId", ""),
            token = props.getProperty("token", ""),
            privateKeyPkcs8Base64 = props.getProperty("privateKey", ""),
            publicKeySpkiBase64 = props.getProperty("publicKey", ""),
            peerPublicKeyPem = props.getProperty("peerPublicKeyPem", ""),
            ipv4 = props.getProperty("ipv4", "172.16.0.2"),
            ipv6 = props.getProperty("ipv6", ""),
            endpoint = props.getProperty("endpoint", "162.159.198.2:443"),
            createdAt = ""
        ).takeIf { it.privateKeyPkcs8Base64.isNotBlank() && it.peerPublicKeyPem.isNotBlank() }
    }

    @Test
    fun http2TunnelCarriesIpPackets() {
        val loaded = loadAccount()
        assumeTrue("live WARP account file not found; skipping", loaded != null)
        val account = loaded!!
        runBlocking {
            val parsed = WarpEndpoint.parse(account.endpoint)
            assertNotNull("account endpoint must parse", parsed)
            val privateKey = Certificates.decodePrivateKey(account.privateKeyPkcs8Base64)
            val publicKey = Certificates.decodePublicKey(account.publicKeySpkiBase64)
            val certificate = Certificates.generateSelfSignedX509(KeyPair(publicKey, privateKey))
            val peerKey = Certificates.parsePemPublicKey(account.peerPublicKeyPem.replace("\\n", "\n"))
            val packets = Channel<ByteArray>(128)

            val tunnel = Http2Tunnel(
                endpointIp = parsed!!.host,
                endpointPort = parsed.port,
                clientCertificate = certificate,
                clientPrivateKey = privateKey,
                peerPublicKey = peerKey,
                sni = MasqueTlsConfig.DEFAULT_MASQUE_SNI,
                connectTimeoutMs = 12_000L,
                protectSocket = { true }
            )
            val started = System.currentTimeMillis()
            tunnel.connect(
                onPacketReceived = { packets.trySend(it) },
                onDisconnected = { packets.close() }
            )
            println("H2 tunnel established in ${System.currentTimeMillis() - started} ms to ${account.endpoint}")
            verifyDataPlane(tunnel, account, packets, "HTTP/2")
            tunnel.close()
        }
    }

    @Test
    fun http3TunnelCarriesIpPackets() {
        val loaded = loadAccount()
        assumeTrue("live WARP account file not found; skipping", loaded != null)
        val account = loaded!!
        runBlocking {
            val parsed = WarpEndpoint.parse(account.endpoint)
            assertNotNull("account endpoint must parse", parsed)
            val privateKey = Certificates.decodePrivateKey(account.privateKeyPkcs8Base64)
            val publicKey = Certificates.decodePublicKey(account.publicKeySpkiBase64)
            val certificate = Certificates.generateSelfSignedX509(KeyPair(publicKey, privateKey))
            val peerKey = Certificates.parsePemPublicKey(account.peerPublicKeyPem.replace("\\n", "\n"))
            val packets = Channel<ByteArray>(128)

            val tunnel = Http3Tunnel(
                endpointIp = parsed!!.host,
                endpointPort = parsed.port,
                clientCertificate = certificate,
                clientPrivateKey = privateKey,
                peerPublicKey = peerKey,
                sni = MasqueTlsConfig.DEFAULT_MASQUE_SNI,
                connectTimeoutMs = 12_000L,
                protectDatagramSocket = { true }
            )
            val started = System.currentTimeMillis()
            tunnel.connect(
                onPacketReceived = { packets.trySend(it) },
                onDisconnected = { packets.close() }
            )
            println("H3 tunnel established in ${System.currentTimeMillis() - started} ms to ${account.endpoint}")
            verifyDataPlane(tunnel, account, packets, "HTTP/3")
            tunnel.close()
        }
    }

    private suspend fun verifyDataPlane(
        tunnel: MasqueTunnel,
        account: MasqueAccount,
        packets: Channel<ByteArray>,
        label: String
    ) {
        val probe = DataPlaneProbe.buildDnsProbePacket(DataPlaneProbe.parseIpv4Bytes(account.ipv4))
        tunnel.sendPacket(probe, probe.size)

        val received = withTimeoutOrNull(6_000L) {
            while (true) {
                val packet = packets.receiveCatching().getOrNull() ?: return@withTimeoutOrNull null
                if (HpackSupport.looksLikeIpPacket(packet)) return@withTimeoutOrNull packet
            }
            @Suppress("UNREACHABLE_CODE")
            null
        }

        assertNotNull("$label tunnel returned no IP packets for the DNS probe", received)
        val version = (received!![0].toInt() ushr 4) and 0x0F
        println("$label data plane OK: inbound IPv$version packet of ${received.size} bytes")
        assertTrue(version == 4 || version == 6)
    }
}
