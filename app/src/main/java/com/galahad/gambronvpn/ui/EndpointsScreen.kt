package com.galahad.gambronvpn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.galahad.gambronvpn.data.ScanDepth
import com.galahad.gambronvpn.data.ScannedEndpoint
import com.galahad.gambronvpn.service.GambronUiState

@Composable
fun EndpointsScreen(
    state: GambronUiState,
    preferredEndpoint: String?,
    scanning: Boolean,
    scanDepth: ScanDepth,
    onDepthChange: (ScanDepth) -> Unit,
    onScan: () -> Unit,
    onSelect: (ScannedEndpoint) -> Unit,
    onConnect: (ScannedEndpoint) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(10.dp))
        Text(
            "سرورها",
            color = GambronColors.TextPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(3.dp))
        Text(
            "گیت‌وی‌های عمومی Cloudflare WARP با تأیید واقعی تونل",
            color = GambronColors.TextMuted,
            fontSize = 12.sp
        )
        Spacer(Modifier.height(16.dp))

        GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(14.dp)) {
            SegmentedChoice(
                options = listOf(
                    ScanDepth.QUICK.name to "اسکن سریع",
                    ScanDepth.DEEP.name to "اسکن عمیق"
                ),
                selected = scanDepth.name,
                onSelected = { key ->
                    ScanDepth.entries.firstOrNull { it.name == key }?.let(onDepthChange)
                }
            )
            Spacer(Modifier.height(10.dp))
            GradientButton(
                text = if (scanning) "در حال اسکن…" else "اسکن سرورها",
                icon = Icons.Filled.Refresh,
                loading = scanning,
                enabled = !scanning,
                onClick = onScan
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "اسکن سریع حدود ۵۰ گیت‌وی را با تأیید واقعی تونل بررسی می‌کند و نتایج را برای اتصال‌های بعدی ذخیره می‌کند.",
                color = GambronColors.TextMuted,
                fontSize = 10.5.sp,
                lineHeight = 17.sp
            )
            if (scanning || (state.scanTotal > 0 && state.scanProbed < state.scanTotal)) {
                Spacer(Modifier.height(12.dp))
                val fraction = if (state.scanTotal > 0) {
                    state.scanProbed.toFloat() / state.scanTotal.toFloat()
                } else {
                    0f
                }
                ProgressTrack(fraction)
                Spacer(Modifier.height(7.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (state.scanTotal > 0) {
                            "${state.scanProbed} از ${state.scanTotal} بررسی شد"
                        } else {
                            "در حال آماده‌سازی اسکن…"
                        },
                        color = GambronColors.TextSecondary,
                        fontSize = 11.sp,
                        modifier = Modifier.weight(1f)
                    )
                    if (state.scanFound > 0) {
                        Text(
                            "${state.scanFound} سالم",
                            color = GambronColors.Success,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "نتایج",
                color = GambronColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            if (state.endpoints.isNotEmpty()) {
                Text(
                    "${state.endpoints.size} سرور",
                    color = GambronColors.TextMuted,
                    fontSize = 11.sp
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        if (state.endpoints.isEmpty()) {
            EmptyEndpoints(scanning)
        } else {
            LazyColumn(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(bottom = 22.dp)
            ) {
                items(state.endpoints, key = { it.formattedEndpoint() }) { endpoint ->
                    EndpointRow(
                        endpoint = endpoint,
                        selected = preferredEndpoint == endpoint.formattedEndpoint(),
                        onSelect = { onSelect(endpoint) },
                        onConnect = { onConnect(endpoint) }
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyEndpoints(scanning: Boolean) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.04f))
                .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text("◎", color = GambronColors.Mint, fontSize = 30.sp)
        }
        Spacer(Modifier.height(14.dp))
        Text(
            if (scanning) "در حال جستجوی گیت‌وی‌ها…" else "هنوز سروری ذخیره نشده",
            color = GambronColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "با لمس «اسکن سرورها»، پوینت‌های کم‌پینگ WARP پیدا و آزمایش می‌شوند.",
            color = GambronColors.TextMuted,
            fontSize = 11.5.sp,
            lineHeight = 19.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun EndpointRow(
    endpoint: ScannedEndpoint,
    selected: Boolean,
    onSelect: () -> Unit,
    onConnect: () -> Unit
) {
    val accent = if (selected) GambronColors.Mint else GambronColors.TextMuted
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (selected) {
                    Brush.horizontalGradient(
                        listOf(
                            GambronColors.Mint.copy(alpha = 0.13f),
                            Color.White.copy(alpha = 0.03f)
                        )
                    )
                } else {
                    Brush.horizontalGradient(
                        listOf(Color.White.copy(alpha = 0.055f), Color.White.copy(alpha = 0.025f))
                    )
                }
            )
            .border(
                1.dp,
                if (selected) GambronColors.Mint.copy(alpha = 0.32f) else Color.White.copy(alpha = 0.07f),
                RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onSelect)
            .padding(horizontal = 13.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(pingColor(endpoint.pingMs).copy(alpha = 0.12f))
                .border(1.dp, pingColor(endpoint.pingMs).copy(alpha = 0.24f), RoundedCornerShape(13.dp)),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "${endpoint.pingMs}",
                    color = pingColor(endpoint.pingMs),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text("ms", color = pingColor(endpoint.pingMs).copy(alpha = 0.75f), fontSize = 8.5.sp)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    endpoint.formattedEndpoint(),
                    color = GambronColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                if (endpoint.isOptimal) {
                    Spacer(Modifier.width(6.dp))
                    GambronPill(text = "بهینه", color = GambronColors.Success)
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                GambronPill(
                    text = endpoint.protocol,
                    color = if (endpoint.protocol.contains("3")) GambronColors.Cyan else GambronColors.Violet
                )
                if (endpoint.speedMbps > 0.0) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "~${endpoint.speedMbps} Mbps",
                        color = GambronColors.TextMuted,
                        fontSize = 10.sp
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = "انتخاب شده",
                tint = GambronColors.Mint,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
        }
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(GambronColors.Accent))
                .clickable(onClick = onConnect),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.PlayArrow,
                contentDescription = "اتصال",
                tint = GambronColors.Night,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
