package com.galahad.gambronvpn.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object GambronColors {
    val Night = Color(0xFF05070F)
    val Deep = Color(0xFF0A0F24)
    val Dusk = Color(0xFF0D1330)
    val Card = Color(0xFF101731)
    val CardSoft = Color(0xFF141C3A)
    val Mint = Color(0xFF5EEAD4)
    val Cyan = Color(0xFF38BDF8)
    val Violet = Color(0xFF8B5CF6)
    val Pink = Color(0xFFF472B6)
    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF9AA8C0)
    val TextMuted = Color(0xFF64748B)
    val Danger = Color(0xFFFB7185)
    val Warning = Color(0xFFFBBF24)
    val Success = Color(0xFF34D399)

    val Accent = listOf(Mint, Cyan, Violet)
    val AccentFull = listOf(Mint, Cyan, Violet, Pink)
    val ConnectedGlow = listOf(Color(0xFF5EEAD4), Color(0xFF22D3EE))
}

private val GambronTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 30.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 23.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 21.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun GambronTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = GambronColors.Mint,
            onPrimary = GambronColors.Night,
            primaryContainer = GambronColors.Violet,
            onPrimaryContainer = Color.White,
            secondary = GambronColors.Cyan,
            onSecondary = GambronColors.Night,
            tertiary = GambronColors.Pink,
            background = GambronColors.Night,
            onBackground = GambronColors.TextPrimary,
            surface = GambronColors.Card,
            onSurface = GambronColors.TextPrimary,
            surfaceVariant = GambronColors.CardSoft,
            onSurfaceVariant = GambronColors.TextSecondary,
            outline = Color.White.copy(alpha = 0.16f),
            error = GambronColors.Danger,
            onError = GambronColors.Night
        ),
        typography = GambronTypography,
        content = content
    )
}
