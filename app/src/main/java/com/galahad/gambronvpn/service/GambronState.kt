package com.galahad.gambronvpn.service

import com.galahad.gambronvpn.data.ScannedEndpoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

enum class Phase {
    IDLE,
    PREPARING,
    REGISTERING,
    SCANNING,
    CONNECTING,
    CONNECTED,
    DISCONNECTING,
    ERROR
}

data class SniTestResult(
    val sni: String,
    val ok: Boolean,
    val message: String,
    val pingMs: Int? = null
)

data class GambronUiState(
    val phase: Phase = Phase.IDLE,
    val message: String = "",
    val endpoint: String = "",
    val protocol: String = "",
    val pingMs: Int = 0,
    val rxBytes: Long = 0L,
    val txBytes: Long = 0L,
    val connectedAtMs: Long = 0L,
    val error: String? = null,
    val scanProbed: Int = 0,
    val scanTotal: Int = 0,
    val scanFound: Int = 0,
    val scanBestPingMs: Int? = null,
    val scanning: Boolean = false,
    val endpoints: List<ScannedEndpoint> = emptyList(),
    val preferredEndpoint: String? = null,
    val accountDeviceId: String = "",
    val accountCreatedAt: String = "",
    val sniTesting: Boolean = false,
    val sniTestResults: List<SniTestResult> = emptyList()
) {
    val isBusy: Boolean
        get() = phase == Phase.PREPARING || phase == Phase.REGISTERING ||
            phase == Phase.SCANNING || phase == Phase.CONNECTING
    val isConnected: Boolean get() = phase == Phase.CONNECTED
}

object GambronState {

    private val _runtime = MutableStateFlow(GambronUiState())
    val runtime: StateFlow<GambronUiState> = _runtime.asStateFlow()

    private val _uiVisible = MutableStateFlow(false)
    val isUiVisible: StateFlow<Boolean> = _uiVisible.asStateFlow()

    private val rxCounter = AtomicLong(0L)
    private val txCounter = AtomicLong(0L)

    fun setUiVisible(visible: Boolean) {
        _uiVisible.value = visible
        if (visible) flushBytes()
    }

    fun setPhase(phase: Phase, message: String = "") {
        _runtime.update { it.copy(phase = phase, message = message, error = if (phase == Phase.ERROR) it.error else null) }
    }

    fun setAccount(deviceId: String, createdAt: String) {
        _runtime.update { it.copy(accountDeviceId = deviceId, accountCreatedAt = createdAt) }
    }

    fun setEndpoints(endpoints: List<ScannedEndpoint>) {
        _runtime.update { it.copy(endpoints = endpoints) }
    }

    fun setPreferredEndpoint(endpoint: String?) {
        _runtime.update { it.copy(preferredEndpoint = endpoint?.takeIf { value -> value.isNotBlank() }) }
    }

    fun clearAccountState() {
        _runtime.update {
            it.copy(
                accountDeviceId = "",
                accountCreatedAt = "",
                endpoints = emptyList(),
                preferredEndpoint = null
            )
        }
    }

    fun setScanning(scanning: Boolean) {
        _runtime.update {
            it.copy(
                scanning = scanning,
                scanProbed = if (scanning) 0 else it.scanProbed,
                scanTotal = if (scanning) 0 else it.scanTotal,
                scanFound = if (scanning) 0 else it.scanFound,
                scanBestPingMs = if (scanning) null else it.scanBestPingMs
            )
        }
    }

    fun updateScan(probed: Int, total: Int, found: Int, best: Int?) {
        _runtime.update {
            it.copy(
                scanProbed = probed,
                scanTotal = total,
                scanFound = found,
                scanBestPingMs = best
            )
        }
    }

    fun setConnected(protocol: String, endpoint: String, initialPingMs: Int) {
        rxCounter.set(0L)
        txCounter.set(0L)
        _runtime.update {
            it.copy(
                phase = Phase.CONNECTED,
                message = "",
                protocol = protocol,
                endpoint = endpoint,
                pingMs = initialPingMs,
                rxBytes = 0L,
                txBytes = 0L,
                connectedAtMs = System.currentTimeMillis(),
                error = null
            )
        }
    }

    fun setError(message: String) {
        _runtime.update { it.copy(phase = Phase.ERROR, message = message, error = message) }
    }

    fun setDisconnected() {
        rxCounter.set(0L)
        txCounter.set(0L)
        _runtime.update {
            GambronUiState(
                endpoints = it.endpoints,
                preferredEndpoint = it.preferredEndpoint,
                accountDeviceId = it.accountDeviceId,
                accountCreatedAt = it.accountCreatedAt,
                scanProbed = it.scanProbed,
                scanTotal = it.scanTotal,
                scanFound = it.scanFound,
                scanBestPingMs = it.scanBestPingMs,
                sniTestResults = it.sniTestResults
            )
        }
    }

    fun setSniTesting(testing: Boolean) {
        _runtime.update { it.copy(sniTesting = testing, sniTestResults = if (testing) emptyList() else it.sniTestResults) }
    }

    fun setSniTestResults(results: List<SniTestResult>) {
        _runtime.update { it.copy(sniTestResults = results) }
    }

    fun addRxBytes(bytes: Long) {
        rxCounter.addAndGet(bytes)
    }

    fun addTxBytes(bytes: Long) {
        txCounter.addAndGet(bytes)
    }

    fun flushBytes() {
        val rx = rxCounter.get()
        val tx = txCounter.get()
        _runtime.update {
            if (it.rxBytes == rx && it.txBytes == tx) it else it.copy(rxBytes = rx, txBytes = tx)
        }
    }

    fun updatePing(pingMs: Int) {
        if (pingMs > 0) _runtime.update { it.copy(pingMs = pingMs) }
    }
}
