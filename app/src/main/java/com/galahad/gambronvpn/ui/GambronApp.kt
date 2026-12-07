package com.galahad.gambronvpn.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.galahad.gambronvpn.data.ScanDepth
import com.galahad.gambronvpn.data.ScannedEndpoint
import com.galahad.gambronvpn.data.VpnSettings
import com.galahad.gambronvpn.service.GambronUiState

private data class TabItem(val label: String, val icon: ImageVector)

private val tabs = listOf(
    TabItem("خانه", Icons.Filled.Home),
    TabItem("سرورها", Icons.AutoMirrored.Filled.List),
    TabItem("تنظیمات", Icons.Filled.Settings)
)

@Composable
fun GambronApp(
    state: GambronUiState,
    settings: VpnSettings,
    onSettingsChange: (VpnSettings) -> Unit,
    onToggleConnection: () -> Unit,
    onDismissError: () -> Unit,
    onScan: () -> Unit,
    onScanDepthChange: (ScanDepth) -> Unit,
    onSelectEndpoint: (ScannedEndpoint) -> Unit,
    onConnectEndpoint: (ScannedEndpoint) -> Unit,
    onResetAccount: () -> Unit,
    onOpenTelegram: () -> Unit,
    onTestSni: (String) -> Unit
) {
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }

    GambronBackground {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            Crossfade(
                targetState = tabIndex,
                animationSpec = tween(220),
                modifier = Modifier.weight(1f),
                label = "tab"
            ) { tab ->
                when (tab) {
                    0 -> HomeScreen(
                        state = state,
                        preferredEndpoint = state.preferredEndpoint,
                        onToggleConnection = onToggleConnection,
                        onOpenEndpoints = { tabIndex = 1 },
                        onDismissError = onDismissError
                    )
                    1 -> EndpointsScreen(
                        state = state,
                        preferredEndpoint = state.preferredEndpoint,
                        scanning = state.scanning,
                        scanDepth = settings.scanDepth,
                        onDepthChange = onScanDepthChange,
                        onScan = onScan,
                        onSelect = onSelectEndpoint,
                        onConnect = onConnectEndpoint
                    )
                    else -> SettingsScreen(
                        state = state,
                        settings = settings,
                        onSettingsChange = onSettingsChange,
                        onResetAccount = onResetAccount,
                        onDisconnect = onToggleConnection,
                        onOpenTelegram = onOpenTelegram,
                        onTestSni = onTestSni
                    )
                }
            }
            GambronBottomBar(
                selected = tabIndex,
                onSelect = { tabIndex = it }
            )
        }
    }
}

@Composable
private fun GambronBottomBar(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF0B1127).copy(alpha = 0.94f))
            .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(24.dp))
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        tabs.forEachIndexed { index, tab ->
            val active = index == selected
            Row(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .then(
                        if (active) {
                            Modifier.background(
                                Brush.horizontalGradient(
                                    listOf(
                                        GambronColors.Mint.copy(alpha = 0.92f),
                                        GambronColors.Cyan.copy(alpha = 0.86f)
                                    )
                                )
                            )
                        } else {
                            Modifier
                        }
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onSelect(index) }
                    )
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.label,
                    tint = if (active) GambronColors.Night else GambronColors.TextMuted,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(Modifier.size(6.dp))
                Text(
                    tab.label,
                    color = if (active) GambronColors.Night else GambronColors.TextMuted,
                    fontSize = 11.5.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
                if (index == 0 && active) {
                    Spacer(Modifier.size(5.dp))
                    Box(
                        Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(GambronColors.Night.copy(alpha = 0.5f))
                    )
                }
            }
        }
    }
}
