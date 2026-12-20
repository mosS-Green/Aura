package com.aura.aod.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object AuraColors {
    val PureBlack = Color(0xFF000000)
    val SurfaceCard = Color(0xFF0E0E12)
    val SurfaceElevated = Color(0xFF16161C)
    val HairlineBorder = Color(0x1AFFFFFF)
    val AccentIris = Color(0xFFC6A6FF)
    val AccentOnIris = Color(0xFF1E0B3B)
    val StatusOk = Color(0xFF7BE3A6)
    val StatusWarn = Color(0xFFFFC978)
    val StatusError = Color(0xFFFF8F8F)
}

private val AuraFallbackDarkScheme = darkColorScheme(
    primary = AuraColors.AccentIris,
    onPrimary = AuraColors.AccentOnIris,
    primaryContainer = Color(0xFF281A42),
    onPrimaryContainer = Color(0xFFEADDFF),
    secondary = Color(0xFF9AC5FF),
    onSecondary = Color(0xFF00244D),
    background = AuraColors.PureBlack,
    onBackground = Color(0xFFF2F2F7),
    surface = AuraColors.PureBlack,
    onSurface = Color(0xFFF2F2F7),
    surfaceVariant = AuraColors.SurfaceCard,
    onSurfaceVariant = Color(0xFFA6A6B2),
    surfaceContainerLowest = AuraColors.PureBlack,
    surfaceContainerLow = Color(0xFF0A0A0D),
    surfaceContainer = AuraColors.SurfaceCard,
    surfaceContainerHigh = AuraColors.SurfaceElevated,
    surfaceContainerHighest = Color(0xFF1F1F27),
    outline = Color(0xFF3A3A44),
    outlineVariant = Color(0xFF23232B)
)

private val AuraTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Light,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Light,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.2.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 1.2.sp
    )
)

@Composable
fun AuraTheme(
    useDynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val baseScheme = if (useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(context).copy(
            background = AuraColors.PureBlack,
            surface = AuraColors.PureBlack,
            surfaceContainerLowest = AuraColors.PureBlack,
            surfaceContainerLow = Color(0xFF09090C),
            surfaceContainer = AuraColors.SurfaceCard,
            surfaceContainerHigh = AuraColors.SurfaceElevated
        )
    } else {
        AuraFallbackDarkScheme
    }

    MaterialTheme(
        colorScheme = baseScheme,
        typography = AuraTypography,
        content = content
    )
}
