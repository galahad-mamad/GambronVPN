package com.galahad.gambronvpn.core

import com.galahad.gambronvpn.data.MasqueAccount
import com.galahad.gambronvpn.data.ProtocolMode
import com.galahad.gambronvpn.data.ScanDepth
import com.galahad.gambronvpn.data.ScannedEndpoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.IOException
import java.security.KeyPair
import java.security.PrivateKey
import java.security.PublicKey
import java.security.cert.X509Certificate
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt


object EndpointScanner {

    data class Progress(
        val probed: Int,
        val total: Int,
        val found: Int,
        val bestPingMs: Int? = null
    )

    data class SniProbeResult(
        val sni: String,
        val ok: Boolean,
        val message: String,
        val pingMs: Int? = null
    )

    private data class Identity(
        val certificate: X509Certificate,
        val privateKey: PrivateKey,
        val peerPublicKey: PublicKey?,
        val localIpv4: ByteArray
    )

    suspend fun scan(
        account: MasqueAccount?,
        depth: ScanDepth,
        protocolMode: ProtocolMode = ProtocolMode.AUTO,
        sni: String? = null,
        onProgress: (Progress) -> Unit = {}
    ): List<ScannedEndpoint> = withContext(Dispatchers.IO) {
        val candidates = candidates(depth)
        if (candidates.isEmpty()) return@withContext emptyList()

        val useH3 = protocolMode == ProtocolMode.H3
        val identity = identityOf(account)
        val sniCandidates = MasqueTlsConfig.sniCandidates(sni)
        val timeoutMs = if (depth == ScanDepth.QUICK) 3_500L else 5_500L
        val target = if (depth == ScanDepth.QUICK) 8 else 10
        val concurrency = if (depth == ScanDepth.QUICK) 14 else 12
        val overallMs = if (depth == ScanDepth.QUICK) 22_000L else 35_000L

        val queue = Channel<Pair<String, Int>>(Channel.UNLIMITED)
        candidates.forEach { queue.trySend(it) }
        queue.close()

        val results = Channel<ScannedEndpoint>(Channel.UNLIMITED)
        val resultsList = mutableListOf<ScannedEndpoint>()
        val probed = AtomicInteger(0)
        val successes = AtomicInteger(0)
        val bestPing = AtomicInteger(Int.MAX_VALUE)
        val workerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val callbackExec = if (useH3 || protocolMode == ProtocolMode.AUTO) {
            Executors.newFixedThreadPool(4)
        } else null
        val datagramExec = if (useH3 || protocolMode == ProtocolMode.AUTO) {
            Executors.newFixedThreadPool(4)
        } else null

        val workers = List(concurrency.coerceAtMost(candidates.size)) {
            workerScope.launch {
                for ((ip, port) in queue) {
                    if (!isActive || successes.get() >= target) break
                    val endpoint = probe(
                        ip = ip,
                        port = port,
                        identity = identity,
                        useH3 = useH3,
                        deepDataCheck = depth == ScanDepth.DEEP,
                        timeoutMs = timeoutMs,
                        sniCandidates = sniCandidates,
                        callbackExec = callbackExec,
                        datagramExec = datagramExec
                    )
                    val done = probed.incrementAndGet()
                    if (endpoint != null) {
                        successes.incrementAndGet()
                        bestPing.accumulateAndGet(endpoint.pingMs) { a, b -> minOf(a, b) }
                        results.trySend(endpoint)
                    }
                    onProgress(
                        Progress(
                            probed = done,
                            total = candidates.size,
                            found = successes.get(),
                            bestPingMs = bestPing.get().takeIf { it != Int.MAX_VALUE }
                        )
                    )
                }
            }
        }

        val collector = workerScope.launch {
            for (e in results) resultsList.add(e)
        }
        val closer = workerScope.launch {
            workers.forEach { it.join() }
            results.close()
        }

        try {
            withTimeoutOrNull(overallMs) { closer.join() }
        } finally {
            workerScope.coroutineContext[Job]?.cancel()
            runCatching { callbackExec?.shutdownNow() }
            runCatching { datagramExec?.shutdownNow() }
            runCatching { results.close() }
        }

        collector.cancel()
        resultsList
            .distinctBy { it.formattedEndpoint() }
            .sortedWith(compareBy<ScannedEndpoint> { it.pingMs }.thenBy { it.packetLoss })
            .let { sorted ->
                val best = sorted.firstOrNull()?.pingMs ?: 0
                sorted.mapIndexed { index, e ->
                    e.copy(isOptimal = index == 0 || (index < 3 && e.pingMs <= best + 25))
                }
            }
    }


    private suspend fun probe(
        ip: String,
        port: Int,
        identity: Identity,
        useH3: Boolean,
        deepDataCheck: Boolean,
        timeoutMs: Long,
        sniCandidates: List<String>,
        callbackExec: java.util.concurrent.ExecutorService?,
        datagramExec: java.util.concurrent.ExecutorService?
    ): ScannedEndpoint? {
        for (sni in sniCandidates) {
            val result = probeOnce(
                ip = ip,
                port = port,
                identity = identity,
                useH3 = useH3,
                deepDataCheck = deepDataCheck,
                timeoutMs = timeoutMs,
                sni = sni,
                callbackExec = callbackExec,
                datagramExec = datagramExec
            )
            if (result != null) return result
        }
        return null
    }

    private suspend fun probeOnce(
        ip: String,
        port: Int,
        identity: Identity,
        useH3: Boolean,
        deepDataCheck: Boolean,
        timeoutMs: Long,
        sni: String,
        callbackExec: java.util.concurrent.ExecutorService?,
        datagramExec: java.util.concurrent.ExecutorService?
    ): ScannedEndpoint? = coroutineScope {
        val packets = Channel<ByteArray>(capacity = 24)
        val tunnel: MasqueTunnel = if (useH3) {
            Http3Tunnel(
                endpointIp = ip,
                endpointPort = port,
                clientCertificate = identity.certificate,
                clientPrivateKey = identity.privateKey,
                peerPublicKey = identity.peerPublicKey,
                sni = sni,
                connectTimeoutMs = timeoutMs,
                sharedCallbackExecutor = callbackExec,
                sharedDatagramExecutor = datagramExec,
                protectDatagramSocket = { true }
            )
        } else {
            Http2Tunnel(
                endpointIp = ip,
                endpointPort = port,
                clientCertificate = identity.certificate,
                clientPrivateKey = identity.privateKey,
                peerPublicKey = identity.peerPublicKey,
                sni = sni,
                connectTimeoutMs = timeoutMs,
                protectSocket = { true }
            )
        }

        val started = System.nanoTime()
        try {
            withTimeoutOrNull(timeoutMs) {
                tunnel.connect(
                    onPacketReceived = { packets.trySend(it) },
                    onDisconnected = { packets.close() }
                )
                if (deepDataCheck) {
                    val verified = withTimeoutOrNull(7_500L) {
                        DataPlaneProbe.verifyBulkData(
                            localIpv4 = identity.localIpv4,
                            sendPacket = { pkt -> tunnel.sendPacket(pkt, pkt.size) },
                            incomingPackets = packets,
                            timeoutMs = 6_500L
                        )
                    }
                    if (verified == null) throw IOException("CONNECT-IP bulk probe failed")
                }
            } ?: return@coroutineScope null

            val elapsed = ((System.nanoTime() - started) / 1_000_000L).toInt().coerceAtLeast(1)
            val estimated = ((1_000.0 / elapsed.coerceAtLeast(18)) * if (useH3) 24.0 else 20.0)
            ScannedEndpoint(
                ipAddress = ip,
                port = port,
                pingMs = elapsed,
                packetLoss = 0.0,
                speedMbps = (estimated * 10).roundToInt() / 10.0,
                isOptimal = false,
                protocol = if (useH3) "HTTP/3" else "HTTP/2"
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            android.util.Log.w("GambronSni", "probe $sni via $ip:$port failed: ${t.message}")
            null
        } finally {
            runCatching { packets.close() }
            runCatching { tunnel.close() }
        }
    }

    private fun identityOf(account: MasqueAccount?): Identity {
        if (account != null &&
            account.privateKeyPkcs8Base64.isNotBlank() &&
            account.publicKeySpkiBase64.isNotBlank()
        ) {
            runCatching {
                val privateKey = Certificates.decodePrivateKey(account.privateKeyPkcs8Base64)
                val publicKey = Certificates.decodePublicKey(account.publicKeySpkiBase64)
                val cert = Certificates.generateSelfSignedX509(KeyPair(publicKey, privateKey))
                val peer = runCatching {
                    account.peerPublicKeyPem.takeIf { it.isNotBlank() }?.let(Certificates::parsePemPublicKey)
                }.getOrNull()
                return Identity(cert, privateKey, peer, DataPlaneProbe.parseIpv4Bytes(account.ipv4))
            }
        }
        val kp = Certificates.generateEcP256KeyPair()
        return Identity(
            certificate = Certificates.generateSelfSignedX509(kp),
            privateKey = kp.private,
            peerPublicKey = null,
            localIpv4 = byteArrayOf(172.toByte(), 16, 0, 2)
        )
    }


    suspend fun findWorkingSnis(
        account: MasqueAccount?,
        snis: List<String>,
        endpointHint: String? = null,
        limit: Int = 3
    ): List<SniProbeResult> {
        val results = testSnis(account, snis, endpointHint)
        return results.filter { it.ok }.sortedBy { it.pingMs ?: Int.MAX_VALUE }.take(limit)
    }

    suspend fun testSnis(
        account: MasqueAccount?,
        snis: List<String>,
        endpointHint: String? = null,
        onResult: ((SniProbeResult) -> Unit)? = null
    ): List<SniProbeResult> = withContext(Dispatchers.IO) {
        val identity = identityOf(account)
        val endpoints = buildList {
            endpointHint?.let { h -> WarpEndpoint.parse(h)?.let { add(it.host to it.port) } }
            addAll(candidates(ScanDepth.QUICK).take(2))
        }.distinct().take(2)
        if (endpoints.isEmpty()) {
            val all = snis.map { SniProbeResult(it, false, "سرور آزمایشی پیدا نشد") }
            all.forEach { onResult?.invoke(it) }
            return@withContext all
        }

        val sem = Semaphore(10)
        coroutineScope {
            snis.map { sni ->
                async {
                    sem.withPermit {
                        var lastError: String? = null
                        var ok: SniProbeResult? = null
                        for ((ip, port) in endpoints) {
                            val res = withTimeoutOrNull(15_000L) {
                                probeOnce(
                                    ip = ip,
                                    port = port,
                                    identity = identity,
                                    useH3 = false,
                                    deepDataCheck = true,
                                    timeoutMs = 7_000L,
                                    sni = sni,
                                    callbackExec = null,
                                    datagramExec = null
                                ) ?: probeOnce(
                                    ip = ip,
                                    port = port,
                                    identity = identity,
                                    useH3 = true,
                                    deepDataCheck = true,
                                    timeoutMs = 7_000L,
                                    sni = sni,
                                    callbackExec = null,
                                    datagramExec = null
                                )
                            }
                            if (res != null) {
                                ok = SniProbeResult(sni, true, "دانلود واقعی داده", res.pingMs)
                                break
                            } else {
                                lastError = "بدون پاسخ واقعی"
                            }
                        }
                        val result = ok ?: SniProbeResult(sni, false, lastError ?: "بدون پاسخ واقعی")
                        android.util.Log.i("GambronSni", "sni=$sni ok=${result.ok} ping=${result.pingMs} msg=${result.message}")
                        onResult?.invoke(result)
                        result
                    }
                }
            }.awaitAll()
        }
    }

    private fun candidates(depth: ScanDepth): List<Pair<String, Int>> {
        val seen = LinkedHashSet<Pair<String, Int>>()
        val seeds = (WarpGateways.MASQUE_VERIFIED_GATEWAYS + WarpGateways.MASQUE_SEEDS)
            .distinct()
        val altPorts = WarpGateways.MASQUE_ALT_PORTS


        seeds.forEach { seen.add(it to 443) }
        val pool = WarpGateways.MASQUE_GATEWAYS_V4
        val take = if (depth == ScanDepth.QUICK) 34 else 96
        pool.take(take).forEach { seen.add(it to 443) }
        if (depth == ScanDepth.DEEP) {
            pool.drop(take).take(36).forEach { seen.add(it to 443) }
        }
        altPorts.forEach { port ->
            seeds.take(if (depth == ScanDepth.QUICK) 2 else 5).forEach { seen.add(it to port) }
        }
        if (depth == ScanDepth.DEEP) {
            WarpGateways.MASQUE_SEEDS.forEach { ip ->
                seen.add(ip to 4443)
                seen.add(ip to 8443)
            }
        }
        return seen.toList()
    }
}
