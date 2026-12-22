package com.aura.aod.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object AuraColors {
    val PureBlack = Color(0xFF000000)
    val SurfaceCard = Color(0xFF121218)
    val SurfaceElevated = Color(0xFF1B1B24)
    val HairlineBorder = Color(0x1CFFFFFF)
    val AccentIris = Color(0xFFCBB0FF)
    val AccentOnIris = Color(0xFF220E42)
    val StatusOk = Color(0xFF7BE3A6)
    val StatusWarn = Color(0xFFFFC978)
    val StatusError = Color(0xFFFF8F8F)
}

private val AuraFallbackDarkScheme = darkColorScheme(
    primary = AuraColors.AccentIris,
    onPrimary = AuraColors.AccentOnIris,
    primaryContainer = Color(0xFF311F52),
    onPrimaryContainer = Color(0xFFEDE2FF),
    secondary = Color(0xFFA2C9FF),
    onSecondary = Color(0xFF002652),
    background = AuraColors.PureBlack,
    onBackground = Color(0xFFF5F5FA),
    surface = AuraColors.PureBlack,
    onSurface = Color(0xFFF5F5FA),
    surfaceVariant = AuraColors.SurfaceCard,
    onSurfaceVariant = Color(0xFFB4B4C2),
    surfaceContainerLowest = AuraColors.PureBlack,
    surfaceContainerLow = Color(0xFF0C0C10),
    surfaceContainer = AuraColors.SurfaceCard,
    surfaceContainerHigh = AuraColors.SurfaceElevated,
    surfaceContainerHighest = Color(0xFF252530),
    outline = Color(0xFF454552),
    outlineVariant = Color(0xFF282833)
)

/**
 * Material 3 Expressive type scale — generous sizes & clear hierarchy.
 */
private val AuraTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.25).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 28.sp,
        lineHeight = 36.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 24.sp,
        lineHeight = 32.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 21.sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.5.sp,
        lineHeight = 23.sp,
        letterSpacing = 0.05.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.5.sp,
        lineHeight = 21.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.9.sp
    )
)

private val AuraShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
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
            surfaceContainerLow = Color(0xFF0B0B0F),
            surfaceContainer = AuraColors.SurfaceCard,
            surfaceContainerHigh = AuraColors.SurfaceElevated
        )
    } else {
        AuraFallbackDarkScheme
    }

    MaterialTheme(
        colorScheme = baseScheme,
        typography = AuraTypography,
        shapes = AuraShapes,
        content = content
    )
}
