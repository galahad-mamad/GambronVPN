package com.galahad.gambronvpn

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.galahad.gambronvpn.core.EndpointScanner
import com.galahad.gambronvpn.core.MasqueTlsConfig
import com.galahad.gambronvpn.core.WarpRegistrar
import com.galahad.gambronvpn.data.GambronStore
import com.galahad.gambronvpn.service.GambronState
import com.galahad.gambronvpn.service.GambronVpnService
import com.galahad.gambronvpn.service.Phase
import com.galahad.gambronvpn.service.SniTestResult
import com.galahad.gambronvpn.ui.GambronApp
import com.galahad.gambronvpn.ui.GambronTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private lateinit var store: GambronStore
    private var pendingEndpoint: String? = null

    private val vpnPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val endpoint = pendingEndpoint
            pendingEndpoint = null
            if (result.resultCode == RESULT_OK) {
                startTunnel(endpoint)
            } else {
                GambronState.setPhase(Phase.IDLE)
                Toast.makeText(this, "برای اتصال، اجازه ساخت VPN لازم است.", Toast.LENGTH_LONG).show()
            }
        }

    private val notificationLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {

            prepareVpnPermission()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        store = GambronStore(this)
        store.loadAccount()?.let { GambronState.setAccount(it.deviceId, it.createdAt) }
        GambronState.setEndpoints(store.loadEndpoints())
        GambronState.setPreferredEndpoint(store.preferredEndpoint())

        setContent {
            val state by GambronState.runtime.collectAsStateWithLifecycle()
            var settings by remember { mutableStateOf(store.loadSettings()) }

            GambronTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    GambronApp(
                        state = state,
                        settings = settings,
                        onSettingsChange = { updated ->
                            settings = updated
                            store.saveSettings(updated)
                        },
                        onToggleConnection = {
                            when {
                                state.isConnected -> GambronVpnService.disconnect(this)


                                state.isBusy -> Unit
                                else -> requestConnect(null)
                            }
                        },
                        onDismissError = { GambronState.setPhase(Phase.IDLE) },
                        onScan = { GambronVpnService.scan(this) },
                        onScanDepthChange = { depth ->
                            val updated = settings.copy(scanDepth = depth)
                            settings = updated
                            store.saveSettings(updated)
                        },
                        onSelectEndpoint = { endpoint ->
                            val formatted = endpoint.formattedEndpoint()
                            store.setPreferredEndpoint(formatted)
                            GambronState.setPreferredEndpoint(formatted)
                        },
                        onConnectEndpoint = { endpoint ->
                            val formatted = endpoint.formattedEndpoint()
                            store.setPreferredEndpoint(formatted)
                            GambronState.setPreferredEndpoint(formatted)
                            requestConnect(formatted)
                        },
                        onResetAccount = { resetAccount() },
                        onOpenTelegram = { openTelegram() },
                        onTestSni = { sni -> testSni(sni) }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        GambronState.setUiVisible(true)
    }

    override fun onPause() {
        GambronState.setUiVisible(false)
        super.onPause()
    }

    private fun requestConnect(endpoint: String?) {
        pendingEndpoint = endpoint
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                .onFailure { prepareVpnPermission() }
        } else {
            prepareVpnPermission()
        }
    }

    private fun prepareVpnPermission() {
        val prepareIntent = VpnService.prepare(this)
        if (prepareIntent != null) {
            vpnPermissionLauncher.launch(prepareIntent)
        } else {
            val endpoint = pendingEndpoint
            pendingEndpoint = null
            startTunnel(endpoint)
        }
    }

    private fun startTunnel(endpoint: String?) {
        GambronState.setPhase(Phase.PREPARING)
        GambronVpnService.connect(this, endpoint)
    }

    private fun resetAccount() {
        GambronVpnService.disconnect(this)
        store.clearAccount()
        store.setPreferredEndpoint(null)
        GambronState.clearAccountState()
        GambronState.setDisconnected()
        Toast.makeText(this, "هویت دستگاه پاک شد؛ اتصال بعدی حساب تازه می‌سازد.", Toast.LENGTH_LONG).show()
    }

    private fun openTelegram() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/hitlerfortest"))
        runCatching { startActivity(intent) }
            .onFailure { Toast.makeText(this, "برنامهٔ تلگرام نصب نیست.", Toast.LENGTH_LONG).show() }
    }



    private fun testSni(input: String) {
        val manual = MasqueTlsConfig.parseSniList(input)
        val snis = when {
            manual.size > 1 -> manual
            manual.size == 1 -> MasqueTlsConfig.sniCandidates(manual.first()).take(8)
            else -> MasqueTlsConfig.SNI_WHITELIST
        }
        if (snis.isEmpty()) return
        if (GambronState.runtime.value.sniTesting) return
        GambronState.setSniTesting(true)
        GambronState.setSniTestResults(emptyList())
        lifecycleScope.launch {
            try {
                var account = store.loadAccount()
                if (account == null) {
                    account = withContext(Dispatchers.IO) {
                        WarpRegistrar.register().getOrThrow()
                    }
                    store.saveAccount(account)
                    GambronState.setAccount(account.deviceId, account.createdAt)
                }
                val endpoint = store.preferredEndpoint()
                val soFar = java.util.Collections.synchronizedList(mutableListOf<SniTestResult>())
                EndpointScanner.testSnis(account, snis, endpoint) { r ->
                    val item = SniTestResult(r.sni, r.ok, r.message, r.pingMs)
                    soFar.add(item)
                    val sorted = soFar.sortedWith(compareByDescending<SniTestResult> { it.ok }.thenBy { it.pingMs ?: Int.MAX_VALUE })
                    GambronState.setSniTestResults(sorted.toList())
                }
            } catch (t: Throwable) {
                GambronState.setSniTestResults(
                    listOf(SniTestResult(input.ifBlank { MasqueTlsConfig.DEFAULT_MASQUE_SNI }, false, t.message ?: "error"))
                )
            } finally {
                GambronState.setSniTesting(false)
            }
        }
    }
}
