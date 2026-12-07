package com.galahad.gambronvpn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.galahad.gambronvpn.core.MasqueTlsConfig
import com.galahad.gambronvpn.data.ProtocolMode
import com.galahad.gambronvpn.data.ScanDepth
import com.galahad.gambronvpn.data.VpnSettings
import com.galahad.gambronvpn.service.GambronUiState
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    state: GambronUiState,
    settings: VpnSettings,
    onSettingsChange: (VpnSettings) -> Unit,
    onResetAccount: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenTelegram: () -> Unit,
    onTestSni: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        contentPadding = PaddingValues(bottom = 26.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(Modifier.padding(top = 10.dp, bottom = 4.dp)) {
                Text(
                    "تنظیمات",
                    color = GambronColors.TextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    "رفتار تونل و اسکن سرورها را شخصی‌سازی کنید",
                    color = GambronColors.TextMuted,
                    fontSize = 12.sp
                )
            }
        }

        item {
            SectionLabel("پروتکل تونل")
            GlassCard(Modifier.fillMaxWidth()) {
                SegmentedChoice(
                    options = listOf(
                        ProtocolMode.AUTO.name to "خودکار",
                        ProtocolMode.H3.name to "HTTP/3",
                        ProtocolMode.H2.name to "HTTP/2"
                    ),
                    selected = settings.protocolMode.name,
                    onSelected = { key ->
                        ProtocolMode.entries.firstOrNull { it.name == key }?.let {
                            onSettingsChange(settings.copy(protocolMode = it))
                        }
                    }
                )
                Spacer(Modifier.height(9.dp))
                Text(
                    "حالت خودکار ابتدا HTTP/2 را امتحان می‌کند و در صورت نیاز به HTTP/3 برمی‌گردد.",
                    color = GambronColors.TextMuted,
                    fontSize = 11.sp,
                    lineHeight = 18.sp
                )
            }
        }

        item {
            SectionLabel("اسکن سرور")
            GlassCard(Modifier.fillMaxWidth()) {
                SegmentedChoice(
                    options = listOf(
                        ScanDepth.QUICK.name to "سریع",
                        ScanDepth.DEEP.name to "عمیق"
                    ),
                    selected = settings.scanDepth.name,
                    onSelected = { key ->
                        ScanDepth.entries.firstOrNull { it.name == key }?.let {
                            onSettingsChange(settings.copy(scanDepth = it))
                        }
                    }
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (settings.scanDepth == ScanDepth.DEEP) {
                        "تعداد بیشتری گیت‌وی بررسی می‌شود؛ دقت بالاتر، زمان بیشتر."
                    } else {
                        "چند گیت‌وی برتر به‌سرعت بررسی می‌شوند؛ مناسب استفاده روزمره."
                    },
                    color = GambronColors.TextMuted,
                    fontSize = 11.sp,
                    lineHeight = 18.sp
                )
                Spacer(Modifier.height(14.dp))
                DividerLine()
                Spacer(Modifier.height(14.dp))
                SettingRow(
                    title = "اسکن خودکار در صورت شکست",
                    subtitle = "اگر اتصال برقرار نشد، یک‌بار اسکن و دوباره تلاش می‌شود"
                ) {
                    GambronSwitch(
                        checked = settings.autoScanOnConnect,
                        onCheckedChange = { onSettingsChange(settings.copy(autoScanOnConnect = it)) }
                    )
                }
            }
        }

        item {
            SectionLabel("شبکه")
            GlassCard(Modifier.fillMaxWidth()) {
                SettingRow(
                    title = "پشتیبانی IPv6",
                    subtitle = "در صورت پشتیبانی شبکه، آدرس IPv6 هم مسیریابی می‌شود"
                ) {
                    GambronSwitch(
                        checked = settings.enableIpv6,
                        onCheckedChange = { onSettingsChange(settings.copy(enableIpv6 = it)) }
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "اندازه MTU",
                        color = GambronColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${settings.mtu}",
                        color = GambronColors.Mint,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = settings.mtu.toFloat(),
                    onValueChange = {
                        val mtu = (it / 10f).roundToInt() * 10
                        if (mtu != settings.mtu) onSettingsChange(settings.copy(mtu = mtu))
                    },
                    valueRange = 1100f..1420f,
                    steps = 31,
                    colors = SliderDefaults.colors(
                        thumbColor = GambronColors.Mint,
                        activeTrackColor = GambronColors.Mint,
                        inactiveTrackColor = Color.White.copy(alpha = 0.10f)
                    )
                )
                Text(
                    "مقدار پیشنهادی ۱۲۸۰ است؛ تغییر آن فقط برای کاربران پیشرفته.",
                    color = GambronColors.TextMuted,
                    fontSize = 11.sp,
                    lineHeight = 18.sp
                )
                Spacer(Modifier.height(16.dp))
                DividerLine()
                Spacer(Modifier.height(16.dp))
                SniField(settings, state, onSettingsChange, onTestSni)
            }
        }

        item {
            SectionLabel("حساب دستگاه")
            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (state.accountDeviceId.isBlank()) "دستگاه ثبت نشده" else "دستگاه ثبت شده",
                            color = GambronColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (state.accountDeviceId.isBlank()) {
                                "در نخستین اتصال، به‌صورت خودکار یک هویت MASQUE ساخته می‌شود."
                            } else {
                                shortDeviceId(state.accountDeviceId)
                            },
                            color = GambronColors.TextMuted,
                            fontSize = 11.sp,
                            fontFamily = if (state.accountDeviceId.isBlank()) FontFamily.Default else FontFamily.Monospace
                        )
                        if (state.accountCreatedAt.isNotBlank()) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "تاریخ ثبت: ${state.accountCreatedAt}",
                                color = GambronColors.TextMuted,
                                fontSize = 10.5.sp
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton(
                        text = "ثبت مجدد",
                        onClick = onResetAccount,
                        color = GambronColors.Warning,
                        borderColor = GambronColors.Warning.copy(alpha = 0.30f),
                        modifier = Modifier.weight(1f)
                    )
                    if (state.isConnected) {
                        GhostButton(
                            text = "قطع اتصال",
                            onClick = onDisconnect,
                            color = GambronColors.Danger,
                            borderColor = GambronColors.Danger.copy(alpha = 0.30f),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "ثبت مجدد هویت فعلی را حذف می‌کند و در اتصال بعدی هویت تازه‌ای ساخته می‌شود.",
                    color = GambronColors.TextMuted,
                    fontSize = 10.5.sp,
                    lineHeight = 17.sp
                )
            }
        }

        item {
            SectionLabel("گزارش مشکل")
            GlassCard(Modifier.fillMaxWidth()) {
                Text(
                    "اگر خطایی دیدید یا اتصال برقرار نشد، این موارد را برایمان بفرستید:",
                    color = GambronColors.TextPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "• مدل گوشی و نسخهٔ اندروید\n• متن خطای نمایش‌داده‌شده\n• آخرین سروری که انتخاب کرده بودید",
                    color = GambronColors.TextMuted,
                    fontSize = 11.sp,
                    lineHeight = 19.sp
                )
                Spacer(Modifier.height(12.dp))
                GhostButton(
                    text = "ارسال پیام در تلگرام",
                    onClick = onOpenTelegram,
                    color = GambronColors.Mint,
                    borderColor = GambronColors.Mint.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "شناسهٔ تلگرام: @hitlerfortest",
                    color = GambronColors.TextMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        item {
            SectionLabel("درباره")
            GlassCard(Modifier.fillMaxWidth()) {
                SettingRow(title = "نسخه برنامه", subtitle = "GambronVPN 1.0.0")
                Spacer(Modifier.height(12.dp))
                SettingRow(title = "پروتکل", subtitle = "MASQUE (CONNECT-IP) روی HTTP/3 و HTTP/2")
                Spacer(Modifier.height(12.dp))
                SettingRow(title = "زیرساخت", subtitle = "گیت‌وی‌های عمومی Cloudflare WARP، بدون سرور شخصی")
                Spacer(Modifier.height(14.dp))
                DividerLine()
                Spacer(Modifier.height(12.dp))
                Text(
                    "Gambron هیچ ترافیکی را ذخیره نمی‌کند. اتصال تنها از طریق شبکه عمومی Cloudflare برقرار می‌شود.",
                    color = GambronColors.TextMuted,
                    fontSize = 10.5.sp,
                    lineHeight = 17.sp
                )
            }
        }
    }
}

@Composable
private fun SniField(
    settings: VpnSettings,
    state: GambronUiState,
    onSettingsChange: (VpnSettings) -> Unit,
    onTestSni: (String) -> Unit
) {
    var text by remember(settings.sni) { mutableStateOf(settings.sni) }
    Text(
        "دامنهٔ SNI سفارشی",
        color = GambronColors.TextPrimary,
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium
    )
    Spacer(Modifier.height(3.dp))
    Text(
        "به‌صورت پیش‌فرض فهرست داخلی امن استفاده می‌شود و در صورت قطع، خودکار به گزینهٔ بعدی سوئیچ می‌شود. در حالت پیش‌فرض نیازی به وارد کردن چیزی نیست.",
        color = GambronColors.TextMuted,
        fontSize = 11.sp,
        lineHeight = 18.sp
    )
    Spacer(Modifier.height(9.dp))
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            onSettingsChange(settings.copy(sni = it.trim()))
        },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = { Text("خودکار (پیشنهادی)", color = GambronColors.TextMuted, fontSize = 12.sp) },
        textStyle = androidx.compose.ui.text.TextStyle(
            fontSize = 13.sp,
            color = GambronColors.TextPrimary,
            fontFamily = FontFamily.Monospace
        ),
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = GambronColors.Mint.copy(alpha = 0.6f),
            unfocusedBorderColor = Color.White.copy(alpha = 0.10f),
            focusedContainerColor = Color.White.copy(alpha = 0.03f),
            unfocusedContainerColor = Color.White.copy(alpha = 0.03f),
            cursorColor = GambronColors.Mint
        )
    )
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GhostButton(
            text = if (state.sniTesting) "در حال تست…" else "تست SNI",
            onClick = { onTestSni(text) },
            color = GambronColors.Mint,
            borderColor = GambronColors.Mint.copy(alpha = 0.35f),
            modifier = Modifier.weight(1f)
        )
        GhostButton(
            text = "حالت خودکار",
            onClick = {
                text = ""
                onSettingsChange(settings.copy(sni = ""))
            },
            color = GambronColors.TextSecondary,
            borderColor = Color.White.copy(alpha = 0.14f),
            modifier = Modifier.weight(1f)
        )
    }
    if (state.sniTestResults.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        val manualMode = text.isNotBlank()
        state.sniTestResults.forEachIndexed { index, r ->
            val color = if (r.ok) GambronColors.Success else GambronColors.Danger
            val label = if (manualMode) r.sni else "گزینهٔ ${index + 1}"
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(color.copy(alpha = 0.08f))
                    .border(1.dp, color.copy(alpha = 0.18f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (r.ok) "سالم" else "خطا",
                    color = color,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(42.dp)
                )
                Spacer(Modifier.width(6.dp))
                Column(Modifier.weight(1f)) {
                    Text(label, color = GambronColors.TextPrimary, fontSize = 11.sp, fontFamily = if (manualMode) FontFamily.Monospace else FontFamily.Default)
                    Text(
                        if (r.pingMs != null) "${r.message} • ${r.pingMs}ms" else r.message,
                        color = GambronColors.TextMuted,
                        fontSize = 10.sp
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    Text(
        "تست واقعی است: اتصال MASQUE و دریافت دیتای DNS بررسی می‌شود؛ فقط «وصل شد» کافی نیست.",
        color = GambronColors.TextMuted,
        fontSize = 10.sp,
        lineHeight = 16.sp
    )
}

@Composable
private fun GambronSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = GambronColors.Night,
            checkedTrackColor = GambronColors.Mint,
            checkedBorderColor = GambronColors.Mint,
            uncheckedThumbColor = GambronColors.TextSecondary,
            uncheckedTrackColor = Color.White.copy(alpha = 0.08f),
            uncheckedBorderColor = Color.White.copy(alpha = 0.14f)
        )
    )
}

@Composable
private fun DividerLine() {
    Spacer(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Color.White.copy(alpha = 0.06f))
    )
}

private fun shortDeviceId(id: String): String {
    if (id.length <= 14) return id
    return id.take(8) + "…" + id.takeLast(6)
}
