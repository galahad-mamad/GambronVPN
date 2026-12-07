package com.galahad.gambronvpn.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.galahad.gambronvpn.service.GambronUiState
import com.galahad.gambronvpn.service.Phase
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
fun HomeScreen(
    state: GambronUiState,
    preferredEndpoint: String?,
    onToggleConnection: () -> Unit,
    onOpenEndpoints: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.connectedAtMs, state.isConnected) {
        while (isActive && state.isConnected) {
            now = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    val uptime = if (state.isConnected && state.connectedAtMs > 0L) {
        now - state.connectedAtMs
    } else {
        0L
    }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 10.dp, bottom = 26.dp)
    ) {
        Header(state)
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            GambronOrb(
                connected = state.isConnected,
                busy = state.isBusy,
                onToggle = onToggleConnection
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            phaseTitle(state),
            modifier = Modifier.fillMaxWidth(),
            color = GambronColors.TextPrimary,
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            phaseSubtitle(state),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            color = GambronColors.TextSecondary,
            fontSize = 12.5.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center
        )

        if (state.scanning || state.phase == Phase.SCANNING) {
            Spacer(Modifier.height(16.dp))
            ScanProgress(state)
        }

        Spacer(Modifier.height(22.dp))
        StatsCard(state, uptime)
        Spacer(Modifier.height(12.dp))
        TrafficCard(state)

        if (state.error != null) {
            Spacer(Modifier.height(12.dp))
            ErrorCard(state.error, onDismissError)
        }

        Spacer(Modifier.height(12.dp))
        ServerCard(state, preferredEndpoint, onOpenEndpoints)
    }
}

@Composable
private fun Header(state: GambronUiState) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "GAMBRON",
                color = GambronColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 3.sp
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "تونل امن MASQUE",
                color = GambronColors.TextMuted,
                fontSize = 11.sp,
                letterSpacing = 0.6.sp
            )
        }
        when {
            state.isConnected -> GambronPill(
                text = if (state.pingMs > 0) "متصل • ${state.pingMs}ms" else "متصل",
                color = GambronColors.Mint,
                filled = true
            )
            state.isBusy || state.scanning -> GambronPill(
                text = "در حال کار…",
                color = GambronColors.Warning,
                filled = true
            )
            else -> GambronPill(text = "آماده", color = GambronColors.TextSecondary)
        }
    }
}

@Composable
private fun GambronOrb(
    connected: Boolean,
    busy: Boolean,
    onToggle: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "orb")
    val pulse by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (connected) 1.055f else if (busy) 1.025f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1_700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbPulse"
    )
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (busy) 3_200 else 9_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbSpin"
    )
    val glow by transition.animateFloat(
        initialValue = if (connected) 0.55f else 0.28f,
        targetValue = if (connected) 0.85f else 0.42f,
        animationSpec = infiniteRepeatable(
            animation = tween(2_200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbGlow"
    )

    Box(
        Modifier
            .size(270.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onToggle
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = size.minDimension / 2f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                (if (connected) GambronColors.Mint else GambronColors.Violet).copy(alpha = glow),
                                Color.Transparent
                            ),
                            center = center,
                            radius = radius
                        ),
                        radius = radius,
                        center = center
                    )
                }
        )

        Box(
            Modifier
                .size(246.dp)
                .rotate(spin)
                .border(
                    width = 1.6.dp,
                    brush = Brush.sweepGradient(
                        listOf(
                            Color.Transparent,
                            GambronColors.Mint.copy(alpha = 0.05f),
                            GambronColors.Cyan.copy(alpha = 0.75f),
                            GambronColors.Violet.copy(alpha = 0.85f),
                            Color.Transparent
                        )
                    ),
                    shape = CircleShape
                )
        )

        Box(
            Modifier
                .size(230.dp)
                .border(1.dp, Color.White.copy(alpha = 0.07f), CircleShape)
        )

        Box(
            Modifier
                .size(190.dp)
                .scale(pulse)
                .clip(CircleShape)
                .background(
                    if (connected) {
                        Brush.linearGradient(
                            colors = listOf(
                                GambronColors.Mint,
                                GambronColors.Cyan,
                                Color(0xFF60A5FA)
                            )
                        )
                    } else {
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF1C2547), Color(0xFF111735))
                        )
                    }
                )
                .border(
                    width = 1.dp,
                    color = if (connected) Color.White.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.09f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = if (connected) GambronColors.Night else GambronColors.Mint,
                    modifier = Modifier.size(42.dp)
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = when {
                        connected -> "قطع اتصال"
                        busy -> "لطفاً صبر کنید"
                        else -> "اتصال"
                    },
                    color = if (connected) GambronColors.Night else GambronColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ScanProgress(state: GambronUiState) {
    val fraction = if (state.scanTotal > 0) {
        state.scanProbed.toFloat() / state.scanTotal.toFloat()
    } else {
        0f
    }
    GlassCard(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "اسکن سرورها",
                color = GambronColors.TextPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Text(
                if (state.scanTotal > 0) "${state.scanProbed} / ${state.scanTotal}" else "شروع…",
                color = GambronColors.TextMuted,
                fontSize = 11.5.sp
            )
        }
        Spacer(Modifier.height(10.dp))
        ProgressTrack(fraction)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (state.scanFound > 0) "${state.scanFound} سرور سالم پیدا شد" else "در حال بررسی گیت‌وی‌ها…",
                color = GambronColors.TextSecondary,
                fontSize = 11.sp,
                modifier = Modifier.weight(1f)
            )
            val best = state.scanBestPingMs
            if (best != null) {
                Text(
                    "بهترین ${best}ms",
                    color = pingColor(best),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun StatsCard(state: GambronUiState, uptime: Long) {
    GlassCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatCell(
                label = "پروتکل",
                value = when {
                    state.isConnected && state.protocol.isNotBlank() -> state.protocol
                    else -> "خودکار"
                },
                valueColor = if (state.isConnected) GambronColors.Mint else GambronColors.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            VerticalDivider()
            StatCell(
                label = "پینگ",
                value = when {
                    state.isConnected && state.pingMs > 0 -> "${state.pingMs} ms"
                    state.scanBestPingMs != null -> "${state.scanBestPingMs} ms"
                    else -> "—"
                },
                valueColor = if (state.pingMs > 0) pingColor(state.pingMs) else GambronColors.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            VerticalDivider()
            StatCell(
                label = "مدت اتصال",
                value = if (state.isConnected) formatDuration(uptime) else "—",
                valueColor = if (state.isConnected) GambronColors.TextPrimary else GambronColors.TextMuted,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TrafficCard(state: GambronUiState) {
    GlassCard(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TrafficCell(
                label = "دریافت",
                value = formatBytes(state.rxBytes),
                color = GambronColors.Mint,
                modifier = Modifier.weight(1f)
            )
            Box(
                Modifier
                    .width(1.dp)
                    .height(30.dp)
                    .background(Color.White.copy(alpha = 0.07f))
            )
            TrafficCell(
                label = "ارسال",
                value = formatBytes(state.txBytes),
                color = GambronColors.Cyan,
                modifier = Modifier.weight(1f),
                alignEnd = true
            )
        }
    }
}

@Composable
private fun TrafficCell(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = false
) {
    Column(
        modifier,
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(6.dp))
            Text(label, color = GambronColors.TextMuted, fontSize = 11.sp)
        }
        Spacer(Modifier.height(4.dp))
        Text(value, color = GambronColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ErrorCard(message: String, onDismiss: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(GambronColors.Danger.copy(alpha = 0.10f))
            .border(1.dp, GambronColors.Danger.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            message,
            color = Color(0xFFFECDD3),
            fontSize = 12.sp,
            lineHeight = 19.sp,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .size(26.dp)
                .clip(CircleShape)
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "بستن",
                tint = Color(0xFFFDA4AF),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun ServerCard(
    state: GambronUiState,
    preferredEndpoint: String?,
    onOpenEndpoints: () -> Unit
) {
    val endpoint = when {
        state.isConnected && state.endpoint.isNotBlank() -> state.endpoint
        preferredEndpoint != null -> preferredEndpoint
        else -> "انتخاب خودکار"
    }
    GlassCard(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                GambronColors.Violet.copy(alpha = 0.30f),
                                GambronColors.Cyan.copy(alpha = 0.16f)
                            )
                        )
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text("◎", color = GambronColors.Mint, fontSize = 19.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (state.isConnected) "سرور فعال" else "سرور ترجیحی",
                    color = GambronColors.TextMuted,
                    fontSize = 10.5.sp
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    endpoint,
                    color = GambronColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
            GhostButton(text = "تغییر", onClick = onOpenEndpoints, color = GambronColors.Mint)
        }
    }
}

@Composable
private fun VerticalDivider() {
    Box(
        Modifier
            .width(1.dp)
            .height(34.dp)
            .background(Color.White.copy(alpha = 0.07f))
    )
}

private fun phaseTitle(state: GambronUiState): String = when (state.phase) {
    Phase.IDLE -> if (state.endpoints.isNotEmpty()) "آماده اتصال" else "به Gambron خوش آمدید"
    Phase.PREPARING -> "آماده‌سازی تونل…"
    Phase.REGISTERING -> "ثبت دستگاه…"
    Phase.SCANNING -> "جستجوی بهترین سرور…"
    Phase.CONNECTING -> "در حال اتصال…"
    Phase.CONNECTED -> "اتصال امن برقرار است"
    Phase.DISCONNECTING -> "در حال قطع اتصال…"
    Phase.ERROR -> "اتصال ناموفق بود"
}

private fun phaseSubtitle(state: GambronUiState): String = when (state.phase) {
    Phase.IDLE -> if (state.endpoints.isNotEmpty()) {
        "${state.endpoints.size} سرور سالم ذخیره شده است؛ برای اتصال لمس کنید"
    } else {
        "برای ثبت خودکار و اتصال، هسته مرکزی را لمس کنید"
    }
    Phase.PREPARING -> state.message.ifBlank { "بررسی حساب دستگاه…" }
    Phase.REGISTERING -> state.message.ifBlank { "ثبت خودکار دستگاه در Cloudflare…" }
    Phase.SCANNING -> state.message.ifBlank { "گیت‌وی‌های عمومی WARP بررسی می‌شوند…" }
    Phase.CONNECTING -> state.message.ifBlank { "در حال برقراری تونل MASQUE…" }
    Phase.CONNECTED -> {
        val proto = state.protocol.ifBlank { "MASQUE" }
        if (state.endpoint.isBlank()) proto else "$proto • ${state.endpoint}"
    }
    Phase.DISCONNECTING -> "لطفاً صبر کنید…"
    Phase.ERROR -> state.error ?: "لطفاً دوباره تلاش کنید"
}
