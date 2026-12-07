package com.galahad.gambronvpn.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.galahad.gambronvpn.MainActivity
import com.galahad.gambronvpn.R
import com.galahad.gambronvpn.core.Certificates
import com.galahad.gambronvpn.core.DataPlaneProbe
import com.galahad.gambronvpn.core.EndpointScanner
import com.galahad.gambronvpn.core.Http2Tunnel
import com.galahad.gambronvpn.core.Http3Tunnel
import com.galahad.gambronvpn.core.MasqueTlsConfig
import com.galahad.gambronvpn.core.MasqueTunnel
import com.galahad.gambronvpn.core.WarpEndpoint
import com.galahad.gambronvpn.core.WarpRegistrar
import com.galahad.gambronvpn.data.GambronStore
import com.galahad.gambronvpn.data.MasqueAccount
import com.galahad.gambronvpn.data.ProtocolMode
import com.galahad.gambronvpn.data.ScannedEndpoint
import com.galahad.gambronvpn.data.VpnSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.KeyPair
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

class GambronVpnService : VpnService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var connectJob: Job? = null
    private var metricsJob: Job? = null
    private var scanJob: Job? = null

    @Volatile
    private var tunnel: MasqueTunnel? = null

    @Volatile
    private var activeSni: String? = null

    private val stalledSnis = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    @Volatile
    private var probeChannel: Channel<ByteArray>? = null

    @Volatile
    private var probeActive = false

    @Volatile
    private var tunInterface: ParcelFileDescriptor? = null
    private var tunReader: Thread? = null
    private val tearingDown = AtomicBoolean(false)
    private val store by lazy { GambronStore(applicationContext) }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CONNECT -> {
                val endpoint = intent.getStringExtra(EXTRA_ENDPOINT)
                startForegroundWithNotification("Gambron", "در حال آماده‌سازی…")
                startSession(endpoint)
                return START_STICKY
            }
            ACTION_DISCONNECT -> {
                disconnect()
                return START_NOT_STICKY
            }
            ACTION_SCAN -> {
                startForegroundWithNotification("Gambron", "اسکن سرورهای WARP…")
                startScanOnly()
                return START_STICKY
            }
            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    private fun startSession(endpointOverride: String?) {
        connectJob?.cancel()
        metricsJob?.cancel()
        scanJob?.cancel()
        cleanupTunnel()
        tearingDown.set(false)

        connectJob = scope.launch {
            try {
                val settings = store.loadSettings()
                GambronState.setPhase(Phase.PREPARING, "بررسی حساب دستگاه…")
                updateNotification("Gambron", "در حال آماده‌سازی…")

                var account = store.loadAccount()
                if (account == null) {
                    GambronState.setPhase(Phase.REGISTERING, "ثبت دستگاه در Cloudflare…")
                    updateNotification("Gambron", "ثبت دستگاه…")
                    account = WarpRegistrar.register(endpointOverride).getOrElse { err ->
                        throw IOException("ثبت دستگاه ناموفق بود: ${err.message}", err)
                    }
                    store.saveAccount(account)
                }
                GambronState.setAccount(account.deviceId, account.createdAt)

                var endpoints = store.loadEndpoints()
                GambronState.setEndpoints(endpoints)
                val preferred = endpointOverride ?: store.preferredEndpoint()

                suspend fun scanOnce(): List<ScannedEndpoint> {
                    GambronState.setPhase(Phase.SCANNING, "جستجوی سرورهای با کمترین پینگ…")
                    GambronState.setScanning(true)
                    updateNotification("Gambron", "اسکن سریع سرورهای WARP…")
                    return try {
                        EndpointScanner.scan(
                            account = account,
                            depth = settings.scanDepth,
                            protocolMode = settings.protocolMode,
                            sni = settings.sni
                        ) { p ->
                            GambronState.updateScan(p.probed, p.total, p.found, p.bestPingMs)
                        }.also { found ->
                            if (found.isNotEmpty()) {
                                endpoints = found
                                store.saveEndpoints(found)
                                GambronState.setEndpoints(found)
                            }
                        }
                    } finally {
                        GambronState.setScanning(false)
                    }
                }

                suspend fun tryCandidates(list: List<String>): Pair<MasqueTunnel, String>? {
                    for (candidate in list) {
                        GambronState.setPhase(Phase.CONNECTING, "اتصال به $candidate…")
                        updateNotification("Gambron", "اتصال به $candidate…")
                        try {
                            val connected = connectTunnel(candidate, account, settings)
                            return connected to candidate
                        } catch (t: Throwable) {
                            Log.w(TAG, "MASQUE connect failed on $candidate: ${t.message}")
                        }
                    }
                    return null
                }


                var result = tryCandidates(buildCandidates(account, preferred, endpoints).take(2))


                if (result == null && (settings.autoScanOnConnect || endpoints.isEmpty())) {
                    scanOnce()
                    result = tryCandidates(buildCandidates(account, null, endpoints))
                }

                if (result == null) {
                    throw IOException("اتصال MASQUE برقرار نشد")
                }
                val (active, activeEndpoint) = result
                tunnel = active
                store.setPreferredEndpoint(activeEndpoint)
                GambronState.setPreferredEndpoint(activeEndpoint)

                GambronState.setPhase(Phase.CONNECTING, "ساخت رابط شبکه…")
                val pfd = establishTun(account, settings)
                    ?: throw IOException("ساخت رابط TUN ناموفق بود")
                tunInterface = pfd

                val matched = endpoints.firstOrNull { it.formattedEndpoint() == activeEndpoint }
                val initialPing = matched?.pingMs ?: runCatching {
                    withTimeoutOrNull(2_500L) { active.measurePingMs() }
                }.getOrNull() ?: 0

                GambronState.setConnected(active.protocolName, activeEndpoint, initialPing)
                updateNotification("Gambron", "${active.protocolName} • $activeEndpoint")
                startTunReader(pfd, active, settings.mtu)
                startMetrics(active)
                val probe = Channel<ByteArray>(capacity = 64)
                probeChannel = probe
                probeActive = true
                scope.launch {
                    val sniAtConnect = activeSni
                    val verified = runCatching {
                        withTimeoutOrNull(9_000L) {
                            DataPlaneProbe.verifyBulkData(
                                localIpv4 = DataPlaneProbe.parseIpv4Bytes(account.ipv4),
                                sendPacket = { pkt -> active.sendPacket(pkt, pkt.size) },
                                incomingPackets = probe,
                                timeoutMs = 8_000L
                            )
                        }
                    }.getOrNull() != null
                    probeActive = false
                    if (probeChannel === probe) probeChannel = null
                    if (tunnel !== active || tearingDown.get()) return@launch
                    if (!verified && sniAtConnect != null) {
                        Log.w(TAG, "No real end-to-end data on $sniAtConnect, rotating SNI")
                        stalledSnis.add(sniAtConnect)
                        GambronState.setPhase(Phase.CONNECTING, "دادهٔ واقعی برقرار نشد؛ تلاش با دامنهٔ دیگر…")
                        startSession(null)
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.e(TAG, "Gambron session failed", t)
                GambronState.setError(friendlyError(t))
                teardown(keepState = true)
            }
        }
    }

    private fun startScanOnly() {
        if (scanJob?.isActive == true) return
        if (connectJob?.isActive == true) return
        scanJob = scope.launch {
            val wasConnected = GambronState.runtime.value.phase == Phase.CONNECTED
            GambronState.setScanning(true)
            try {
                val settings = store.loadSettings()
                var account = store.loadAccount()
                if (account == null) {
                    if (!wasConnected) GambronState.setPhase(Phase.REGISTERING, "ثبت دستگاه در Cloudflare…")
                    updateNotification("Gambron", "ثبت دستگاه…")
                    account = WarpRegistrar.register().getOrElse { err ->
                        throw IOException("ثبت دستگاه ناموفق بود: ${err.message}", err)
                    }
                    store.saveAccount(account)
                    GambronState.setAccount(account.deviceId, account.createdAt)
                }
                GambronState.setPreferredEndpoint(store.preferredEndpoint())
                if (!wasConnected) {
                    GambronState.setPhase(Phase.SCANNING, "جستجوی سرورهای با کمترین پینگ…")
                }
                updateNotification("Gambron", "اسکن سرورهای WARP…")
                val found = EndpointScanner.scan(
                    account = account,
                    depth = settings.scanDepth,
                    protocolMode = settings.protocolMode,
                    sni = settings.sni
                ) { p ->
                    GambronState.updateScan(p.probed, p.total, p.found, p.bestPingMs)
                }
                if (found.isNotEmpty()) {
                    store.saveEndpoints(found)
                    GambronState.setEndpoints(found)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.e(TAG, "Standalone scan failed", t)
                if (wasConnected) {
                    GambronState.setError(friendlyError(t))
                } else {

                    GambronState.setPhase(Phase.IDLE, "اسکن ناموفق بود؛ دوباره تلاش کنید.")
                }
            } finally {
                GambronState.setScanning(false)
                val now = GambronState.runtime.value
                val connecting = connectJob?.isActive == true
                when {
                    now.isConnected -> updateNotification(
                        "Gambron",
                        "${now.protocol} • ${now.endpoint}"
                    )
                    connecting -> Unit
                    else -> {
                        if (now.phase != Phase.ERROR) GambronState.setPhase(Phase.IDLE)
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
            }
        }
    }

    private suspend fun connectTunnel(
        endpoint: String,
        account: MasqueAccount,
        settings: VpnSettings
    ): MasqueTunnel {
        val parsed = WarpEndpoint.parse(endpoint)
            ?: throw IllegalArgumentException("پوینت نامعتبر: $endpoint")
        val privateKey = Certificates.decodePrivateKey(account.privateKeyPkcs8Base64)
        val publicKey = Certificates.decodePublicKey(account.publicKeySpkiBase64)
        val cert = Certificates.generateSelfSignedX509(KeyPair(publicKey, privateKey))
        val peerKey = runCatching {
            account.peerPublicKeyPem.takeIf { it.isNotBlank() }?.let(Certificates::parsePemPublicKey)
        }.getOrNull()

        suspend fun h3(sni: String, timeout: Long): MasqueTunnel {
            val t = Http3Tunnel(
                endpointIp = parsed.host,
                endpointPort = parsed.port,
                clientCertificate = cert,
                clientPrivateKey = privateKey,
                peerPublicKey = peerKey,
                sni = sni,
                connectTimeoutMs = timeout,
                protectDatagramSocket = { socket -> protect(socket) }
            )
            try {
                t.connect({ onPacketFromTunnel(it) }, { err -> onTunnelLost(t, err) })
            } catch (t2: Throwable) {
                runCatching { t.close() }
                throw t2
            }
            return t
        }

        suspend fun h2(sni: String, timeout: Long): MasqueTunnel {
            val t = Http2Tunnel(
                endpointIp = parsed.host,
                endpointPort = parsed.port,
                clientCertificate = cert,
                clientPrivateKey = privateKey,
                peerPublicKey = peerKey,
                sni = sni,
                connectTimeoutMs = timeout,
                protectSocket = { socket -> protect(socket) }
            )
            try {
                t.connect({ onPacketFromTunnel(it) }, { err -> onTunnelLost(t, err) })
            } catch (t2: Throwable) {
                runCatching { t.close() }
                throw t2
            }
            return t
        }


        var lastError: Throwable? = null
        val base = MasqueTlsConfig.sniCandidates(settings.sni).take(10).toMutableList()
        val bad = stalledSnis.toSet()
        val good = base.filter { it !in bad }
        val badOnes = base.filter { it in bad }
        val candidates = (good + badOnes).take(10)
        for ((index, sni) in candidates.withIndex()) {
            Log.i(TAG, "Trying SNI $sni ($index) on $endpoint")
            val h2Timeout = if (index == 0) 6_000L else 4_000L
            val h3Timeout = if (index == 0) 5_000L else 3_500L
            try {
                val connectedTunnel = when (settings.protocolMode) {
                    ProtocolMode.H3 -> h3(sni, h3Timeout)
                    ProtocolMode.H2 -> h2(sni, h2Timeout)
                    ProtocolMode.AUTO -> try {
                        h2(sni, h2Timeout)
                    } catch (t: Throwable) {
                        Log.w(TAG, "HTTP/2 failed on $sni, trying HTTP/3: ${t.message}")
                        h3(sni, h3Timeout)
                    }
                }
                activeSni = sni
                return connectedTunnel
            } catch (t: Throwable) {
                Log.w(TAG, "MASQUE connect failed on $sni: ${t.message}")
                lastError = t
            }
        }

        Log.w(TAG, "Primary SNI candidates failed, scanning SNI list...")
        val scanPool = MasqueTlsConfig.sniCandidates(settings.sni).distinct()
        val healthy = runCatching {
            EndpointScanner.findWorkingSnis(
                account = account,
                snis = scanPool,
                endpointHint = endpoint,
                limit = 3
            )
        }.getOrDefault(emptyList())
        for (r in healthy) {
            val sni = r.sni
            try {
                val connectedTunnel = when (settings.protocolMode) {
                    ProtocolMode.H3 -> h3(sni, 4_000L)
                    ProtocolMode.H2 -> h2(sni, 5_000L)
                    ProtocolMode.AUTO -> try {
                        h2(sni, 5_000L)
                    } catch (t: Throwable) {
                        Log.w(TAG, "HTTP/2 failed on $sni, trying HTTP/3: ${t.message}")
                        h3(sni, 4_000L)
                    }
                }
                activeSni = sni
                stalledSnis.clear()
                return connectedTunnel
            } catch (t: Throwable) {
                Log.w(TAG, "MASQUE connect failed on scanned SNI $sni: ${t.message}")
                lastError = t
            }
        }

        throw IOException("MASQUE connect failed: ${lastError?.message ?: "no route"}", lastError)
    }

    private val tunOutput = AtomicReference<FileOutputStream?>(null)
    private val tunWriteLock = Any()

    private fun onPacketFromTunnel(packet: ByteArray) {
        val probe = probeChannel
        if (probe != null) {
            probe.trySend(packet)
            if (probeActive) return
        }
        val out = tunOutput.get() ?: return
        if (!isValidIpPacket(packet)) return
        try {
            synchronized(tunWriteLock) { out.write(packet) }
            GambronState.addRxBytes(packet.size.toLong())
        } catch (_: Throwable) {

        }
    }

    private fun onTunnelLost(source: MasqueTunnel, err: Throwable?) {
        if (tearingDown.get()) return
        if (tunnel !== source) return
        Log.w(TAG, "Tunnel lost: ${err?.message}")
        scope.launch {
            GambronState.setError(err?.message?.let { "Connection lost: $it" } ?: "Connection lost")
            teardown(keepState = true)
        }
    }

    private fun startTunReader(pfd: ParcelFileDescriptor, tunnel: MasqueTunnel, mtu: Int) {
        val output = FileOutputStream(pfd.fileDescriptor)
        tunOutput.set(output)
        tunReader = thread(start = true, isDaemon = true, name = "gambron-tun-reader") {
            val buffer = ByteArray(maxOf(mtu + 512, 4096))
            val input = FileInputStream(pfd.fileDescriptor)
            try {
                while (!tearingDown.get()) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (read > 0) {
                        tunnel.sendPacket(buffer, read)
                        GambronState.addTxBytes(read.toLong())
                    }
                }
            } catch (_: Throwable) {

            }
        }
    }

    private fun startMetrics(active: MasqueTunnel) {
        metricsJob = scope.launch {
            val power = getSystemService(PowerManager::class.java)
            GambronState.isUiVisible.collectLatest { visible ->
                if (!visible) return@collectLatest
                var sincePing = PING_INTERVAL_MS
                while (isActive && !tearingDown.get()) {
                    if (power?.isInteractive != false) {
                        GambronState.flushBytes()
                        if (sincePing >= PING_INTERVAL_MS) {
                            sincePing = 0L
                            val ping = runCatching {
                                withTimeoutOrNull(3_000L) { active.measurePingMs() }
                            }.getOrNull()
                            if (ping != null && ping > 0) GambronState.updatePing(ping)
                        }
                        delay(METRICS_INTERVAL_MS)
                        sincePing += METRICS_INTERVAL_MS
                    } else {
                        delay(SCREEN_OFF_POLL_MS)
                    }
                }
            }
        }
    }

    private fun establishTun(account: MasqueAccount, settings: VpnSettings): ParcelFileDescriptor? {
        fun builder(withIpv6: Boolean): Builder {
            val b = Builder()
                .setSession("GambronVPN")
                .setMtu(settings.mtu)
                .setBlocking(true)
                .addAddress(account.ipv4.ifBlank { "172.16.0.2" }, 32)
                .addRoute("0.0.0.0", 0)
                .addDnsServer("1.1.1.1")
                .addDnsServer("1.0.0.1")
            if (withIpv6 && account.ipv6.isNotBlank()) {
                b.addAddress(account.ipv6, 128)
                    .addRoute("::", 0)
                    .addDnsServer("2606:4700:4700::1111")
            }
            runCatching { b.addDisallowedApplication(packageName) }
            return b
        }

        if (settings.enableIpv6 && account.ipv6.isNotBlank()) {
            runCatching { builder(true).establish() }.getOrNull()?.let { return it }
            Log.w(TAG, "IPv6 TUN failed, using IPv4 only")
        }
        return builder(false).establish()
    }

    private fun buildCandidates(
        account: MasqueAccount,
        preferred: String?,
        endpoints: List<ScannedEndpoint>
    ): List<String> {
        val raw = buildList {
            preferred?.let(::add)
            endpoints.take(4).forEach { add(it.formattedEndpoint()) }
            add(account.endpoint)
            add(GambronStore.DEFAULT_ENDPOINT)
            endpoints.drop(4).take(4).forEach { add(it.formattedEndpoint()) }
            add("162.159.199.2:443")
        }
        return raw.mapNotNull { WarpEndpoint.parse(it)?.toString() }.distinct().take(4)
    }

    private fun isValidIpPacket(packet: ByteArray): Boolean {
        if (packet.isEmpty()) return false
        val version = (packet[0].toInt() ushr 4) and 0x0F
        return (version == 4 && packet.size >= 20) || (version == 6 && packet.size >= 40)
    }

    private fun friendlyError(t: Throwable): String {
        val m = t.message.orEmpty()
        return when {
            m.contains("register", true) || m.contains("ثبت", true) -> m
            m.contains("timeout", true) -> "زمان اتصال به پوینت به پایان رسید. شبکه را بررسی کنید."
            m.contains("rejected", true) || m.contains("401", true) -> "Cloudflare درخواست را رد کرد. حساب دستگاه را دوباره ثبت کنید."
            m.contains("TUN", true) -> "ساخت رابط VPN ناموفق بود."
            m.isBlank() -> "اتصال ناموفق بود."
            else -> m
        }
    }

    private fun disconnect() {
        if (!tearingDown.compareAndSet(false, true)) return
        connectJob?.cancel()
        metricsJob?.cancel()
        scanJob?.cancel()
        cleanupTunnel()
        GambronState.setDisconnected()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun teardown(keepState: Boolean) {
        if (!tearingDown.compareAndSet(false, true)) return
        connectJob?.cancel()
        metricsJob?.cancel()
        scanJob?.cancel()
        cleanupTunnel()
        if (!keepState) GambronState.setDisconnected()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun cleanupTunnel() {
        probeChannel = null
        probeActive = false
        runCatching { tunnel?.close() }
        tunnel = null
        tunOutput.set(null)
        runCatching { tunInterface?.close() }
        tunInterface = null
        runCatching { tunReader?.interrupt() }
        tunReader = null
    }

    override fun onRevoke() {
        disconnect()
        super.onRevoke()
    }

    override fun onDestroy() {
        tearingDown.set(true)
        connectJob?.cancel()
        metricsJob?.cancel()
        scanJob?.cancel()
        cleanupTunnel()
        scope.cancel()
        super.onDestroy()
    }

    private fun startForegroundWithNotification(title: String, content: String) {
        ensureChannel()
        val notification = buildNotification(title, content)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(title: String, content: String) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        runCatching { nm.notify(NOTIFICATION_ID, buildNotification(title, content)) }
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "تونل Gambron", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "وضعیت اتصال امن Gambron"
                    setShowBadge(false)
                }
            )
        }
    }

    private fun buildNotification(title: String, content: String): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, GambronVpnService::class.java).apply { action = ACTION_DISCONNECT },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(content)
            .setSmallIcon(R.drawable.ic_stat_gambron)
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, getString(R.string.disconnect), stop)
            .build()
    }

    companion object {
        private const val TAG = "GambronVpnService"
        private const val CHANNEL_ID = "gambron_vpn"
        private const val NOTIFICATION_ID = 1201
        private const val METRICS_INTERVAL_MS = 1_000L
        private const val PING_INTERVAL_MS = 20_000L
        private const val SCREEN_OFF_POLL_MS = 5_000L

        const val ACTION_CONNECT = "com.galahad.gambronvpn.action.CONNECT"
        const val ACTION_DISCONNECT = "com.galahad.gambronvpn.action.DISCONNECT"
        const val ACTION_SCAN = "com.galahad.gambronvpn.action.SCAN"
        const val EXTRA_ENDPOINT = "extra_endpoint"

        fun connect(context: Context, endpoint: String? = null) {
            val intent = Intent(context, GambronVpnService::class.java).apply {
                action = ACTION_CONNECT
                if (!endpoint.isNullOrBlank()) putExtra(EXTRA_ENDPOINT, endpoint)
            }
            context.startForegroundService(intent)
        }

        fun scan(context: Context) {
            val intent = Intent(context, GambronVpnService::class.java).apply {
                action = ACTION_SCAN
            }
            runCatching { context.startForegroundService(intent) }
        }

        fun disconnect(context: Context) {
            val intent = Intent(context, GambronVpnService::class.java).apply {
                action = ACTION_DISCONNECT
            }
            runCatching { context.startService(intent) }
        }
    }
}
