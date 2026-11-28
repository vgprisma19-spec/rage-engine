package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

object RageColors {
    val Background = Color(0xFF10151B)
    val TopBar = Color(0xFF151B22)
    val Surface = Color(0xFF171E25)
    val SurfaceElevated = Color(0xFF1D282F)
    val SurfaceModal = Color(0xFF182128)
    val InputBg = Color(0xFF11181D)
    val Border = Color(0xFF2B333C)
    val BorderActive = Color(0xFF526B4F)
    val AccentLime = Color(0xFFA4DF79)
    val AccentMint = Color(0xFFD0F5B5)
    val AccentMutedGreen = Color(0xFF34473B)
    val AccentPanelGreen = Color(0xFF263B31)
    val TextPrimary = Color(0xFFE7EDF3)
    val TextSecondary = Color(0xFF9AAAB0)
    val TextMuted = Color(0xFF778791)
    val Danger = Color(0xFFE59A87)
    val DangerBg = Color(0xFF382522)
    val DangerBorder = Color(0xFF634039)
    val PlayAmber = Color(0xFFF4CE91)
    val PlayAmberBg = Color(0xFF5C4930)
}

val ManropeFontFamily = FontFamily(
    Font(R.font.manrope, FontWeight.Normal),
    Font(R.font.manrope, FontWeight.Medium),
    Font(R.font.manrope, FontWeight.SemiBold),
    Font(R.font.manrope, FontWeight.Bold)
)

val DmMonoFontFamily = FontFamily(
    Font(R.font.dm_mono, FontWeight.Normal),
    Font(R.font.dm_mono, FontWeight.Medium)
)

private val RageDarkColorScheme = darkColorScheme(
    primary = RageColors.AccentLime,
    onPrimary = Color(0xFF111A13),
    primaryContainer = RageColors.AccentMutedGreen,
    onPrimaryContainer = RageColors.AccentMint,
    secondary = Color(0xFF9DDE6D),
    onSecondary = Color(0xFF172116),
    background = RageColors.Background,
    onBackground = RageColors.TextPrimary,
    surface = RageColors.Surface,
    onSurface = RageColors.TextPrimary,
    surfaceVariant = RageColors.SurfaceElevated,
    onSurfaceVariant = RageColors.TextSecondary,
    outline = RageColors.Border,
    error = RageColors.Danger,
    onError = Color(0xFF2B120E)
)

val RageTypography = Typography(
    titleMedium = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    titleSmall = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    bodySmall = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 15.sp
    ),
    labelMedium = TextStyle(
        fontFamily = DmMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        letterSpacing = 1.sp
    ),
    labelSmall = TextStyle(
        fontFamily = DmMonoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 9.sp,
        letterSpacing = 0.8.sp
    )
)

@Composable
fun RageTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RageDarkColorScheme,
        typography = RageTypography,
        content = content
    )
}
